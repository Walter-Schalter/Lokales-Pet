package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.PetAppearance
import com.pixelpet.companion.engine.PetEmote
import com.pixelpet.companion.engine.PetEmotion
import com.pixelpet.companion.engine.PetPose
import com.pixelpet.companion.engine.VisitorFrame
import com.pixelpet.companion.engine.VisitorKind
import com.pixelpet.companion.engine.ZoneVisitorSnapshot
import kotlin.math.abs
import kotlin.random.Random

/**
 * Occasional Mini-Visitor controller (very rare, max 1x/day, 45-90 seconds total):
 * Alternates between a tiny honey-yellow Chick and a slate/cream Kitten.
 * Emerges from the camera portal -> greeted with ♥ -> follows companion in zone ->
 * takes a brief joint mini-nap (zZ) -> waves goodbye and returns into the camera portal.
 */
class MiniVisitorController(
    private val random: Random = Random.Default
) {
    enum class Phase {
        NONE,
        EMERGE,
        FOLLOW_1,
        JOINT_NAP,
        FOLLOW_2,
        FAREWELL
    }

    var isActive: Boolean = false
        private set
    var kind: VisitorKind = VisitorKind.CHICK
        private set
    var phase: Phase = Phase.NONE
        private set

    private var startedAtMs: Long = 0L
    private var totalDurationMs: Long = 0L
    private var visitorX: Float = 0f
    private var facingRight: Boolean = true
    private var isMovingNow: Boolean = false

    fun start(
        kind: VisitorKind,
        nowMs: Long,
        cameraMinX: Float,
        durationMsOverride: Long? = null
    ) {
        val duration = (durationMsOverride ?: (MIN_DURATION_MS + random.nextLong(MAX_DURATION_MS - MIN_DURATION_MS + 1L)))
            .coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)
        this.kind = kind
        this.startedAtMs = nowMs
        this.totalDurationMs = duration
        this.visitorX = cameraMinX
        this.facingRight = true
        this.phase = Phase.EMERGE
        this.isActive = true
        this.isMovingNow = false
    }

    fun abort() {
        isActive = false
        phase = Phase.NONE
        isMovingNow = false
    }

    fun update(
        nowMs: Long,
        dtSec: Float,
        companionX: Float,
        minZoneX: Float,
        maxZoneX: Float,
        petSizePx: Int,
        density: Float,
        /** Camera is right of the zone (pet at home): the visitor emerges and leaves on that side. */
        cameraOnRight: Boolean = false
    ) {
        if (!isActive) return
        val elapsed = (nowMs - startedAtMs).coerceAtLeast(0L)
        if (elapsed >= totalDurationMs) {
            abort()
            return
        }

        val visitorSizePx = (petSizePx * 7f) / 24f
        val maxVisX = (maxZoneX + petSizePx - visitorSizePx).coerceAtLeast(minZoneX)
        val gapPx = (petSizePx * 0.85f).coerceAtLeast(8f * density)
        val cameraSideX = if (cameraOnRight) maxVisX else minZoneX

        val napStart = (totalDurationMs * 0.36f).toLong()
        val napEnd = (totalDurationMs * 0.56f).toLong()
        val farewellStart = totalDurationMs - FAREWELL_DURATION_MS

        phase = when {
            elapsed < EMERGE_DURATION_MS -> Phase.EMERGE
            elapsed < napStart -> Phase.FOLLOW_1
            elapsed < napEnd -> Phase.JOINT_NAP
            elapsed < farewellStart -> Phase.FOLLOW_2
            else -> Phase.FAREWELL
        }

        val targetX: Float = when (phase) {
            Phase.EMERGE -> if (cameraOnRight) {
                (maxVisX - 4f * density).coerceAtLeast(minZoneX)
            } else {
                (minZoneX + 4f * density).coerceAtMost(maxVisX)
            }
            Phase.JOINT_NAP -> {
                val besideRight = companionX + petSizePx + 2f * density
                if (besideRight <= maxVisX) besideRight else (companionX - visitorSizePx - 2f * density).coerceAtLeast(minZoneX)
            }
            Phase.FAREWELL -> {
                val fareElapsed = elapsed - farewellStart
                if (fareElapsed < FAREWELL_WAVE_MS) {
                    visitorX
                } else {
                    cameraSideX
                }
            }
            Phase.FOLLOW_1, Phase.FOLLOW_2 -> {
                val leftSpot = companionX - gapPx
                if (leftSpot >= minZoneX) {
                    leftSpot.coerceAtMost(maxVisX)
                } else {
                    (companionX + petSizePx + 4f * density).coerceAtMost(maxVisX)
                }
            }
            Phase.NONE -> cameraSideX
        }

        val dx = targetX - visitorX
        val speedPxSec = VISITOR_SPEED_DP_SEC * density
        val step = speedPxSec * dtSec.coerceIn(0f, 0.06f)
        if (abs(dx) > 2f && dtSec > 0f) {
            isMovingNow = true
            facingRight = dx >= 0f
            visitorX = if (abs(dx) <= step) targetX else visitorX + (if (dx > 0f) step else -step)
            visitorX = visitorX.coerceIn(minZoneX, maxVisX)
        } else {
            isMovingNow = false
            if (phase == Phase.FOLLOW_1 || phase == Phase.FOLLOW_2 || phase == Phase.JOINT_NAP) {
                facingRight = companionX >= visitorX
            }
        }
    }

    fun isVisitorMoving(): Boolean = isActive && isMovingNow

    fun shouldPortalFlash(nowMs: Long): Boolean {
        if (!isActive) return false
        val elapsed = (nowMs - startedAtMs).coerceAtLeast(0L)
        return when (phase) {
            Phase.EMERGE -> elapsed < 450L
            Phase.FAREWELL -> (totalDurationMs - elapsed) <= 450L
            else -> false
        }
    }

    fun companionAppearanceOverride(nowMs: Long): PetAppearance? {
        if (!isActive) return null
        return when (phase) {
            Phase.EMERGE -> PetAppearance(
                pose = PetPose.WAVE_BOTH,
                emotion = PetEmotion.HEART_EYES,
                emote = PetEmote.HEART
            )
            Phase.JOINT_NAP -> PetAppearance(
                pose = PetPose.SLEEP,
                emotion = PetEmotion.SLEEPY,
                emote = PetEmote.ZZZ
            )
            Phase.FAREWELL -> {
                val fareRemaining = (startedAtMs + totalDurationMs) - nowMs
                if (fareRemaining > FAREWELL_RETURN_MS) {
                    PetAppearance(
                        pose = PetPose.WAVE_BOTH,
                        emotion = PetEmotion.HAPPY,
                        emote = PetEmote.HEART
                    )
                } else {
                    PetAppearance(
                        pose = PetPose.IDLE,
                        emotion = PetEmotion.HAPPY,
                        emote = PetEmote.HEART
                    )
                }
            }
            else -> null
        }
    }

    fun buildOverlaySnapshot(nowMs: Long, floorYPx: Float): ZoneVisitorSnapshot? {
        if (!isActive) return null
        val animTick = ((nowMs / 180L) % 2L).toInt()
        val frame = when (phase) {
            Phase.EMERGE -> if (animTick == 0) VisitorFrame.WAVE else VisitorFrame.IDLE
            Phase.JOINT_NAP -> VisitorFrame.SLEEP
            Phase.FAREWELL -> if (isMovingNow) {
                if (animTick == 0) VisitorFrame.MOVE_A else VisitorFrame.MOVE_B
            } else {
                VisitorFrame.WAVE
            }
            Phase.FOLLOW_1, Phase.FOLLOW_2 -> if (isMovingNow) {
                if (animTick == 0) VisitorFrame.MOVE_A else VisitorFrame.MOVE_B
            } else {
                VisitorFrame.IDLE
            }
            Phase.NONE -> VisitorFrame.IDLE
        }
        val emote = when (phase) {
            Phase.EMERGE -> PetEmote.HEART
            Phase.JOINT_NAP -> PetEmote.ZZZ
            Phase.FAREWELL -> PetEmote.HEART
            else -> PetEmote.NONE
        }
        return ZoneVisitorSnapshot(
            kind = kind,
            frame = frame,
            xPx = visitorX,
            yPx = floorYPx,
            facingRight = facingRight,
            emote = emote
        )
    }

    companion object {
        const val MIN_DURATION_MS = 45_000L
        const val MAX_DURATION_MS = 90_000L
        private const val EMERGE_DURATION_MS = 2_200L
        private const val FAREWELL_WAVE_MS = 1_500L
        private const val FAREWELL_RETURN_MS = 1_700L
        private const val FAREWELL_DURATION_MS = FAREWELL_WAVE_MS + FAREWELL_RETURN_MS
        private const val VISITOR_SPEED_DP_SEC = 58f
    }
}
