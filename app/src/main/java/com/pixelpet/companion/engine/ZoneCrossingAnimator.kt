package com.pixelpet.companion.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/** One way of changing sides through/around the camera hole, plus the optional extras. */
data class ZoneCrossingPlan(
    val variant: ZoneCrossingVariant,
    /** Peek into the hole, turn away, turn back before going. */
    val hesitate: Boolean = false,
    /** Mornings: the first jump is too short, the pet lands where it started and tries again. */
    val sleepyShortJump: Boolean = false,
    /** Rare: a ladybug crawls out of the hole first and the pet startles. */
    val ladybugFirst: Boolean = false
) {
    companion object {
        /** Everything the calibration test button can play, one by one. */
        val TEST_PLANS: List<Pair<String, ZoneCrossingPlan>> = listOf(
            "Tunnel" to ZoneCrossingPlan(ZoneCrossingVariant.TUNNEL),
            "Tür" to ZoneCrossingPlan(ZoneCrossingVariant.DOOR),
            "Untendurch" to ZoneCrossingPlan(ZoneCrossingVariant.UNDER),
            "Drübersprung" to ZoneCrossingPlan(ZoneCrossingVariant.JUMP),
            "Tunnel mit Zögern" to ZoneCrossingPlan(ZoneCrossingVariant.TUNNEL, hesitate = true),
            "Drübersprung verschlafen" to ZoneCrossingPlan(ZoneCrossingVariant.JUMP, sleepyShortJump = true),
            "Marienkäfer-Schreck" to ZoneCrossingPlan(ZoneCrossingVariant.TUNNEL, ladybugFirst = true),
            "Kamera-Portal (alt)" to ZoneCrossingPlan(ZoneCrossingVariant.PORTAL)
        )
    }
}

/**
 * Weighted random choice of the crossing (roadmap point 3): tunnel is the main variant, nights prefer
 * the door, rain prefers the tunnel, mornings sometimes make the jump too short, rarely a ladybug.
 */
object ZoneCrossingPlanner {

    fun pick(random: Random, hour: Int, weather: WeatherCondition): ZoneCrossingPlan {
        val night = hour >= 22 || hour < 6
        val morning = hour in 6..9
        val rainy = weather == WeatherCondition.RAIN || weather == WeatherCondition.THUNDERSTORM
        val weights = linkedMapOf(
            ZoneCrossingVariant.TUNNEL to 45f * (if (rainy) 2f else 1f),
            ZoneCrossingVariant.DOOR to 20f * (if (night) 3f else 1f),
            ZoneCrossingVariant.UNDER to 15f,
            ZoneCrossingVariant.JUMP to 20f * (if (rainy) 0.5f else 1f)
        )
        var roll = random.nextFloat() * weights.values.sum()
        var variant = ZoneCrossingVariant.TUNNEL
        for ((v, w) in weights) {
            roll -= w
            if (roll <= 0f) {
                variant = v
                break
            }
        }
        val walksIn = variant != ZoneCrossingVariant.JUMP
        return ZoneCrossingPlan(
            variant = variant,
            hesitate = walksIn && random.nextFloat() < HESITATE_CHANCE,
            sleepyShortJump = variant == ZoneCrossingVariant.JUMP && morning && random.nextFloat() < SLEEPY_JUMP_CHANCE,
            ladybugFirst = walksIn && random.nextFloat() < LADYBUG_CHANCE
        )
    }

    const val HESITATE_CHANCE = 0.18f
    const val SLEEPY_JUMP_CHANCE = 0.6f
    const val LADYBUG_CHANCE = 0.04f
}

/** Screen pixels the crossing needs: start/end x beside the (calibrated) camera hole. */
data class CrossingGeometry(
    val fromX: Float,
    val toX: Float,
    val anchorY: Float,
    val floorY: Float,
    val holeLeft: Float,
    val holeRight: Float,
    val holeBottom: Float,
    val petSize: Float,
    val density: Float
)

/** One rendered moment of a crossing. [clip] is never null: the hole is always masked out. */
data class CrossingFrame(
    val x: Float,
    val y: Float,
    val pose: PetPose,
    val emotion: PetEmotion,
    val direction: PetDirection,
    val clip: CameraClip,
    val emote: PetEmote = PetEmote.NONE,
    val visible: Boolean = true,
    val rotationDeg: Float = 0f,
    val shadowScale: Float = 1f,
    val door: ZoneDoor? = null,
    val glowEyes: ZoneGlowEyes? = null,
    val ladybug: ZoneLadybug? = null
)

data class DustCue(val centerX: Float, val floorY: Float, val count: Int, val dirSign: Float)

/**
 * Keyframe timeline of one side change (tunnel, door, crawl under, jump over). Pure Kotlin.
 *
 * Camera hole safety: every frame carries a [CameraClip]. At least the calibrated hole rectangle is
 * masked; tunnel and door additionally hide everything past the near camera edge while entering and
 * everything before the far edge while coming out, so the pet looks cut off at the camera edges.
 */
class ZoneCrossingAnimator(
    val plan: ZoneCrossingPlan,
    private val g: CrossingGeometry,
    private val startMs: Long
) {
    private class Step(val ms: Long, val dust: DustCue? = null, val render: (t: Float, localMs: Long) -> CrossingFrame)

    private val s = if (g.toX >= g.fromX) 1f else -1f
    private val toward = if (s > 0f) PetDirection.RIGHT else PetDirection.LEFT
    private val away = if (s > 0f) PetDirection.LEFT else PetDirection.RIGHT
    private val nearEdge = if (s > 0f) g.holeLeft else g.holeRight
    private val farEdge = if (s > 0f) g.holeRight else g.holeLeft
    private val dp = g.density.coerceAtLeast(0.5f)
    private val unit = g.petSize / 24f

    val holeClip = CameraClip(g.holeLeft, g.holeRight, g.holeBottom)

    /** Entering: everything past the near camera edge is inside the tunnel. */
    val enterClip = if (s > 0f) CameraClip(g.holeLeft, BIG, BIG) else CameraClip(-BIG, g.holeRight, BIG)

    /** Coming out: everything before the far camera edge is still inside. */
    val exitClip = if (s > 0f) CameraClip(-BIG, g.holeRight, BIG) else CameraClip(g.holeLeft, BIG, BIG)

    /** x where the pet is completely inside (entering) / still completely inside (exiting). */
    private val enterEndX = if (s > 0f) g.holeLeft else g.holeRight - g.petSize
    private val exitStartX = if (s > 0f) g.holeRight - g.petSize else g.holeLeft

    private val steps: List<Step> = buildSteps()
    val totalMs: Long = steps.sumOf { it.ms }
    private var dustEmittedUpTo = -1

    fun isDone(nowMs: Long): Boolean = nowMs - startMs >= totalMs

    fun frame(nowMs: Long): CrossingFrame {
        var local = (nowMs - startMs).coerceAtLeast(0L)
        for (step in steps) {
            if (local < step.ms) return step.render((local.toFloat() / step.ms).coerceIn(0f, 1f), local)
            local -= step.ms
        }
        val last = steps.last()
        return last.render(1f, last.ms)
    }

    /** Dust bursts whose step has started since the last call (each returned once). */
    fun takeDustCues(nowMs: Long): List<DustCue> {
        val elapsed = nowMs - startMs
        val out = ArrayList<DustCue>(2)
        var begin = 0L
        steps.forEachIndexed { i, step ->
            if (i > dustEmittedUpTo && elapsed >= begin) {
                step.dust?.let { out.add(it) }
                dustEmittedUpTo = i
            }
            begin += step.ms
        }
        return out
    }

    // ------------------------------------------------------------------ building blocks

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
    private fun bump(t: Float) = sin(t * PI.toFloat())
    private fun walkPose(localMs: Long) = if ((localMs / 140L) % 2L == 0L) PetPose.WALK_A else PetPose.WALK_B
    private fun petCenter(x: Float) = x + g.petSize * 0.5f

    private fun frameAt(
        x: Float,
        pose: PetPose = PetPose.IDLE,
        emotion: PetEmotion = PetEmotion.NEUTRAL,
        y: Float = g.anchorY,
        direction: PetDirection = toward,
        clip: CameraClip = holeClip,
        emote: PetEmote = PetEmote.NONE,
        visible: Boolean = true,
        rotationDeg: Float = 0f,
        shadowScale: Float = 1f,
        door: ZoneDoor? = null,
        glowEyes: ZoneGlowEyes? = null,
        ladybug: ZoneLadybug? = null
    ) = CrossingFrame(x, y, pose, emotion, direction, clip, emote, visible, rotationDeg, shadowScale, door, glowEyes, ladybug)

    private fun buildSteps(): List<Step> {
        val list = ArrayList<Step>()
        if (plan.ladybugFirst && plan.variant != ZoneCrossingVariant.JUMP) addLadybug(list)
        if (plan.hesitate && plan.variant != ZoneCrossingVariant.JUMP) addHesitation(list)
        when (plan.variant) {
            ZoneCrossingVariant.TUNNEL, ZoneCrossingVariant.PORTAL -> addTunnel(list)
            ZoneCrossingVariant.DOOR -> addDoor(list)
            ZoneCrossingVariant.UNDER -> addUnder(list)
            ZoneCrossingVariant.JUMP -> addJump(list)
        }
        return list
    }

    private fun addLadybug(list: MutableList<Step>) {
        val bugStart = nearEdge - s * 2f * unit
        val petFront = if (s > 0f) g.fromX + g.petSize else g.fromX
        val bugStop = lerp(bugStart, petFront, 0.55f)
        val bugY = g.floorY - unit
        list += Step(1_300L) { t, ms ->
            frameAt(
                g.fromX,
                emotion = PetEmotion.CURIOUS,
                emote = if (ms > 600L) PetEmote.QUESTION else PetEmote.NONE,
                ladybug = ZoneLadybug(lerp(bugStart, bugStop, t), bugY)
            )
        }
        list += Step(700L) { t, _ ->
            frameAt(
                g.fromX - s * 6f * dp * bump(t),
                pose = PetPose.DUCK_DODGE,
                emotion = PetEmotion.SHOCKED,
                y = g.anchorY - bump(t) * 4f * dp,
                emote = PetEmote.EXCLAMATION,
                shadowScale = 1f - 0.5f * bump(t),
                ladybug = ZoneLadybug(lerp(bugStop, bugStart, t), bugY - bump(t) * 5f * unit, hopping = true)
            )
        }
        list += Step(500L) { _, _ -> frameAt(g.fromX, emotion = PetEmotion.HAPPY) }
    }

    private fun addHesitation(list: MutableList<Step>) {
        // Leans into the hole: the part over the hole is masked by the hole clip.
        list += Step(700L) { t, _ ->
            frameAt(g.fromX + s * 8f * dp * bump(t), pose = PetPose.PEEK_PORTAL, emotion = PetEmotion.CURIOUS)
        }
        list += Step(450L) { _, _ -> frameAt(g.fromX, direction = away, emote = PetEmote.DOTS) }
        list += Step(300L) { _, _ -> frameAt(g.fromX, pose = PetPose.IDLE_SQUISH, emotion = PetEmotion.ATTENTIVE) }
    }

    private fun addTunnel(list: MutableList<Step>) {
        list += Step(350L) { _, _ -> frameAt(g.fromX, pose = PetPose.IDLE_SQUISH, emotion = PetEmotion.CURIOUS) }
        list += Step(850L) { t, ms ->
            frameAt(lerp(g.fromX, enterEndX, t), pose = walkPose(ms), emotion = PetEmotion.CURIOUS, clip = enterClip)
        }
        // Inside: only two glowing eyes travel along under the hole's lower edge.
        val eyesY = g.holeBottom + 2f * dp
        list += Step(1_200L) { t, ms ->
            // Still fully behind the far edge: the exit clip hides the whole sprite (the view stays
            // "visible" so the render loop keeps running).
            frameAt(
                exitStartX,
                clip = exitClip,
                glowEyes = ZoneGlowEyes(
                    xPx = lerp(nearEdge + s * 4f * dp, farEdge - s * 4f * dp, t),
                    yPx = eyesY,
                    blink = (ms / 300L) % 4L == 3L
                )
            )
        }
        list += Step(650L, dust = DustCue(farEdge + s * g.petSize * 0.5f, g.floorY, 3, s)) { t, ms ->
            val x = lerp(exitStartX, g.toX, t)
            frameAt(
                x,
                pose = if (t < 0.4f) PetPose.HOP_STRETCH else walkPose(ms),
                emotion = PetEmotion.EXCITED,
                y = g.anchorY - bump(t) * 3f * dp,
                clip = exitClip
            )
        }
        list += Step(450L) { t, _ ->
            frameAt(g.toX, pose = if (t < 0.4f) PetPose.IDLE_SQUISH else PetPose.IDLE, emotion = PetEmotion.HAPPY)
        }
    }

    private fun addDoor(list: MutableList<Step>) {
        // Two leaves: the entry leaf (side the pet comes from) opens, closes behind it while the exit leaf on
        // the other side of the camera opens, and the exit leaf closes once the pet is out.
        val enterFromLeft = g.fromX < g.holeLeft
        fun door(entry: Float, exit: Float, scale: Float) = ZoneDoor(
            g.holeLeft, g.holeRight, g.floorY,
            leftOpenness = if (enterFromLeft) entry else exit,
            rightOpenness = if (enterFromLeft) exit else entry,
            scale = scale
        )
        list += Step(350L) { t, _ -> frameAt(g.fromX, emotion = PetEmotion.CURIOUS, door = door(0f, 0f, t)) }
        list += Step(550L) { _, ms ->
            frameAt(g.fromX, pose = if ((ms / 140L) % 2L == 0L) PetPose.KNOCK_GLASS else PetPose.IDLE, door = door(0f, 0f, 1f))
        }
        list += Step(250L) { t, _ -> frameAt(g.fromX, emotion = PetEmotion.HAPPY, door = door(t, 0f, 1f)) }
        list += Step(750L) { t, ms ->
            frameAt(lerp(g.fromX, enterEndX, t), pose = walkPose(ms), emotion = PetEmotion.HAPPY, clip = enterClip, door = door(1f, 0f, 1f))
        }
        list += Step(450L) { t, _ -> frameAt(exitStartX, clip = exitClip, door = door(1f - t, t, 1f)) }
        list += Step(750L) { t, ms ->
            frameAt(lerp(exitStartX, g.toX, t), pose = walkPose(ms), emotion = PetEmotion.HAPPY, clip = exitClip, door = door(0f, 1f, 1f))
        }
        list += Step(250L) { t, _ -> frameAt(g.toX, direction = away, door = door(0f, 1f - t, 1f)) }
        list += Step(450L, dust = DustCue((g.holeLeft + g.holeRight) * 0.5f, g.floorY, 4, 0f)) { t, _ ->
            frameAt(g.toX, emotion = PetEmotion.HAPPY, direction = away, door = door(0f, 0f, 1f - t))
        }
    }

    private fun addUnder(list: MutableList<Step>) {
        val underY = g.anchorY + g.petSize * 0.42f
        val crawlMs = (abs(g.toX - g.fromX) / (45f * dp) * 1_000f).toLong().coerceIn(1_300L, 3_500L)
        list += Step(350L) { t, _ ->
            frameAt(g.fromX, pose = PetPose.LYING_BELLY, emotion = PetEmotion.ATTENTIVE, y = lerp(g.anchorY, underY, t))
        }
        list += Step(crawlMs) { t, ms ->
            frameAt(
                lerp(g.fromX, g.toX, t),
                pose = if ((ms / 220L) % 2L == 0L) PetPose.LYING_BELLY else PetPose.LYING_BELLY_KICK,
                emotion = PetEmotion.ATTENTIVE,
                y = underY,
                shadowScale = 0.6f
            )
        }
        list += Step(350L, dust = DustCue(petCenter(g.toX), g.floorY, 2, s)) { t, _ ->
            frameAt(g.toX, pose = PetPose.IDLE_SQUISH, emotion = PetEmotion.HAPPY, y = lerp(underY, g.anchorY, t))
        }
        list += Step(450L) { t, _ ->
            frameAt(g.toX, emotion = PetEmotion.HAPPY, rotationDeg = 6f * sin(t * 4f * PI.toFloat()) * (1f - t))
        }
    }

    private fun addJump(list: MutableList<Step>) {
        val backX = g.fromX - s * 10f * dp
        fun runUp(backMs: Long, runMs: Long) {
            list += Step(backMs) { t, ms -> frameAt(lerp(g.fromX, backX, t), pose = walkPose(ms), direction = away) }
            list += Step(200L) { _, _ -> frameAt(backX, pose = PetPose.IDLE_SQUISH, emotion = PetEmotion.EXCITED) }
            list += Step(runMs) { t, ms -> frameAt(lerp(backX, g.fromX, t), pose = walkPose(ms / 2L), emotion = PetEmotion.EXCITED) }
            list += Step(120L) { _, _ -> frameAt(g.fromX, pose = PetPose.IDLE_SQUISH, emotion = PetEmotion.EXCITED) }
        }
        if (plan.sleepyShortJump) {
            runUp(450L, 300L)
            // Too short: barely leaves the ground and lands where it started.
            list += Step(450L) { t, _ ->
                frameAt(
                    g.fromX + s * 3f * dp * bump(t),
                    pose = PetPose.HOP_STRETCH,
                    emotion = PetEmotion.SLEEPY,
                    y = g.anchorY - bump(t) * 3f * dp,
                    shadowScale = 1f - 0.4f * bump(t)
                )
            }
            list += Step(1_000L, dust = DustCue(petCenter(g.fromX), g.floorY, 2, 0f)) { t, _ ->
                frameAt(
                    g.fromX,
                    emotion = PetEmotion.DIZZY,
                    emote = PetEmote.ZZZ,
                    rotationDeg = 7f * sin(t * 3f * PI.toFloat()) * (1f - t)
                )
            }
        }
        runUp(450L, 250L)
        // Over the camera: the part in front of the hole is masked, it passes "behind" the camera.
        list += Step(750L) { t, _ ->
            frameAt(
                lerp(g.fromX, g.toX, t),
                pose = PetPose.HOP_STRETCH,
                emotion = PetEmotion.EXCITED,
                y = g.anchorY - bump(t) * 10f * dp,
                shadowScale = 1f - 0.8f * bump(t)
            )
        }
        list += Step(150L, dust = DustCue(petCenter(g.toX), g.floorY, 3, s)) { _, _ ->
            frameAt(g.toX, pose = PetPose.IDLE_SQUISH, emotion = PetEmotion.HAPPY)
        }
        list += Step(600L) { t, _ ->
            frameAt(g.toX, emotion = PetEmotion.HAPPY, rotationDeg = 9f * sin(t * 4f * PI.toFloat()) * (1f - t))
        }
    }

    companion object {
        private const val BIG = 1_000_000f
    }
}
