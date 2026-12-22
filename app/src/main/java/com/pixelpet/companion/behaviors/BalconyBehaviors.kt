package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.BehaviorCategory
import com.pixelpet.companion.engine.BehaviorRooms
import com.pixelpet.companion.engine.EyeLookDirection
import com.pixelpet.companion.engine.PetAppearance
import com.pixelpet.companion.engine.PetEmote
import com.pixelpet.companion.engine.PetEmotion
import com.pixelpet.companion.engine.PetPose
import com.pixelpet.companion.engine.PetProp
import com.pixelpet.companion.engine.PetState
import com.pixelpet.companion.engine.PigeonVisit
import kotlin.random.Random

/**
 * Idea 10: what the pet does on the balcony right of the camera, above all while it has to stay there (music, call,
 * timer, navigation, too many icons). Started by the engine ([pick]), never by the general idle pool.
 */
object BalconyBehaviors {
    const val LEAN = "balcony_lean"
    const val GAZE = "balcony_gaze"
    const val SIT = "balcony_sit"
    const val COFFEE = "balcony_coffee"
    const val SWAY = "balcony_sway"
    const val RAIN_WATCH = "balcony_rain_watch"
    const val RAIN_SWAY = "balcony_rain_sway"
    const val SMOKE = "balcony_smoke"
    /** In the morning with a coffee, in the rain with an umbrella. */
    const val SMOKE_COFFEE = "balcony_smoke_coffee"
    const val SMOKE_RAIN = "balcony_smoke_rain"
    /** Only coffee, but it rains. */
    const val COFFEE_RAIN = "balcony_coffee_rain"
    /** A notification came: quickly puts the cigarette out. */
    const val STUB_OUT = "balcony_stub_out"

    /** Looks over to the pigeon on the rail. */
    const val PIGEON = "balcony_pigeon"
    /** New Year: looks up into the fireworks. */
    const val WATCH_SKY = "balcony_watch_sky"

    val SMOKE_IDS: Set<String> = setOf(SMOKE, SMOKE_COFFEE, SMOKE_RAIN)

    /** The one break every 30 to 60 minutes. */
    fun breakFor(cigarette: Boolean, raining: Boolean, hour: Int): String = when {
        raining -> if (cigarette) SMOKE_RAIN else COFFEE_RAIN
        !cigarette -> COFFEE
        hour in 5..10 -> SMOKE_COFFEE
        else -> SMOKE
    }

    private fun kf(
        pose: PetPose,
        emotion: PetEmotion,
        durationMs: Long,
        prop: PetProp = PetProp.NONE,
        second: PetProp = PetProp.NONE,
        look: EyeLookDirection = EyeLookDirection.CENTER,
        emote: PetEmote = PetEmote.NONE,
        dx: Int = 0,
    ) = BehaviorKeyframe(
        appearance = PetAppearance(
            pose = pose, emotion = emotion, prop = prop, secondaryProp = second, emote = emote, eyeLook = look, offsetXpx = dx
        ),
        durationMs = durationMs
    )

    private fun def(
        id: String,
        minMs: Long,
        maxMs: Long,
        frameMs: Long,
        vararg frames: BehaviorKeyframe,
        loop: Boolean = true,
    ) = BehaviorDefinition(
        id = id,
        category = BehaviorCategory.ZONE_LIFE,
        targetState = PetState.LIVING_ROOM_ACTIVITY,
        minDurationMs = minMs,
        maxDurationMs = maxMs,
        cooldownMs = 0L,
        frameIntervalMs = frameMs,
        loopKeyframes = loop,
        keyframes = frames.toList()
    )

    /** Plays its frames exactly once. */
    private fun once(id: String, frames: List<BehaviorKeyframe>): BehaviorDefinition {
        val total = frames.sumOf { it.durationMs }
        return def(id, total, total, 400L, *frames.toTypedArray(), loop = false)
    }

    private val A = PetProp.CIGARETTE_A
    private val B = PetProp.CIGARETTE_B

    private val PUT_OUT = listOf(
        kf(PetPose.IDLE, PetEmotion.ATTENTIVE, 900L, PetProp.CIGARETTE_OUT, look = EyeLookDirection.DOWN),
        kf(PetPose.IDLE, PetEmotion.HAPPY, 900L)
    )

    /** One draw: the tip glows, then it blows the smoke out and looks around. */
    private fun puff(pose: PetPose, look: EyeLookDirection) = listOf(
        kf(pose, PetEmotion.RELAXED_CLOSED, 1_300L, B),
        kf(pose, PetEmotion.RELAXED_CLOSED, 900L, A),
        kf(pose, PetEmotion.NEUTRAL, 1_000L, B, look = look),
        kf(pose, PetEmotion.NEUTRAL, 900L, A, look = look),
    )

    private fun rainPuff(look: EyeLookDirection) = listOf(
        kf(PetPose.IDLE, PetEmotion.RELAXED_CLOSED, 1_300L, PetProp.UMBRELLA_BLUE, B),
        kf(PetPose.IDLE, PetEmotion.RELAXED_CLOSED, 900L, PetProp.UMBRELLA_BLUE, A),
        kf(PetPose.IDLE, PetEmotion.NEUTRAL, 1_000L, PetProp.UMBRELLA_BLUE, B, look = look),
        kf(PetPose.IDLE, PetEmotion.NEUTRAL, 900L, PetProp.UMBRELLA_BLUE, A, look = look),
    )

    private val BREAKS: List<BehaviorDefinition> = listOf(
        once(
            SMOKE,
            puff(PetPose.LEAN_CAMERA, EyeLookDirection.RIGHT) + puff(PetPose.LEAN_CAMERA, EyeLookDirection.UP) +
                puff(PetPose.IDLE, EyeLookDirection.RIGHT) + puff(PetPose.LEAN_CAMERA, EyeLookDirection.RIGHT) + PUT_OUT
        ),
        once(
            SMOKE_COFFEE,
            puff(PetPose.IDLE, EyeLookDirection.RIGHT).map { it.copy(appearance = it.appearance.copy(secondaryProp = PetProp.COFFEE_CUP)) } +
                kf(PetPose.DRINKING, PetEmotion.HAPPY, 1_500L, PetProp.COFFEE_CUP, PetProp.COFFEE_STEAM) +
                puff(PetPose.IDLE, EyeLookDirection.UP).map { it.copy(appearance = it.appearance.copy(secondaryProp = PetProp.COFFEE_CUP)) } +
                kf(PetPose.DRINKING, PetEmotion.RELAXED_CLOSED, 1_500L, PetProp.COFFEE_CUP, PetProp.COFFEE_STEAM) + PUT_OUT
        ),
        once(
            SMOKE_RAIN,
            rainPuff(EyeLookDirection.UP) + rainPuff(EyeLookDirection.RIGHT) + rainPuff(EyeLookDirection.UP) +
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, 900L, PetProp.UMBRELLA_BLUE, PetProp.CIGARETTE_OUT, look = EyeLookDirection.DOWN) +
                kf(PetPose.IDLE, PetEmotion.HAPPY, 900L, PetProp.UMBRELLA_BLUE)
        ),
        def(
            COFFEE_RAIN, 11_000L, 16_000L, 400L,
            kf(PetPose.IDLE, PetEmotion.HAPPY, 1_900L, PetProp.UMBRELLA_BLUE, PetProp.COFFEE_CUP),
            kf(PetPose.DRINKING, PetEmotion.RELAXED_CLOSED, 1_400L, PetProp.UMBRELLA_BLUE, PetProp.COFFEE_CUP),
            kf(PetPose.IDLE, PetEmotion.NEUTRAL, 1_900L, PetProp.UMBRELLA_BLUE, PetProp.COFFEE_CUP, look = EyeLookDirection.UP),
        ),
        once(
            STUB_OUT,
            listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, 500L, A, emote = PetEmote.EXCLAMATION),
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, 900L, PetProp.CIGARETTE_OUT, look = EyeLookDirection.DOWN),
                kf(PetPose.IDLE, PetEmotion.HAPPY, 400L)
            )
        ),
    )

    val ALL: List<BehaviorDefinition> = BREAKS + listOf(
        once(
            PIGEON,
            listOf(
                kf(PetPose.IDLE, PetEmotion.NEUTRAL, PigeonVisit.ARRIVES_AFTER_MS, look = EyeLookDirection.RIGHT),
                kf(PetPose.IDLE, PetEmotion.CURIOUS, 1_400L, look = EyeLookDirection.UP, emote = PetEmote.EXCLAMATION),
                kf(PetPose.IDLE, PetEmotion.CURIOUS, 2_600L, look = EyeLookDirection.RIGHT),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, 1_800L),
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, 2_400L, look = EyeLookDirection.RIGHT),
                kf(PetPose.IDLE, PetEmotion.HAPPY, 2_000L, emote = PetEmote.HEART),
                kf(PetPose.IDLE, PetEmotion.NEUTRAL, PigeonVisit.WATCH_MS - 14_100L, look = EyeLookDirection.RIGHT),
                kf(PetPose.IDLE, PetEmotion.CURIOUS, 1_400L, look = EyeLookDirection.UP),
            )
        ),
        def(
            WATCH_SKY, 6_000L, 9_000L, 300L,
            kf(PetPose.IDLE, PetEmotion.STAR_EYES, 1_300L, look = EyeLookDirection.UP),
            kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, 600L),
            kf(PetPose.IDLE, PetEmotion.ATTENTIVE, 1_500L, look = EyeLookDirection.UP),
        ),
        def(
            LEAN, 11_000L, 18_000L, 400L,
            kf(PetPose.LEAN_CAMERA, PetEmotion.RELAXED_CLOSED, 2_600L),
            kf(PetPose.LEAN_CAMERA, PetEmotion.HAPPY, 1_800L),
            kf(PetPose.LEAN_CAMERA, PetEmotion.NEUTRAL, 1_900L, look = EyeLookDirection.RIGHT),
            kf(PetPose.LEAN_CAMERA, PetEmotion.RELAXED_CLOSED, 2_200L),
            kf(PetPose.LEAN_CAMERA, PetEmotion.NEUTRAL, 1_500L, look = EyeLookDirection.UP),
        ),
        def(
            GAZE, 10_000L, 16_000L, 400L,
            kf(PetPose.IDLE, PetEmotion.NEUTRAL, 2_600L, look = EyeLookDirection.RIGHT),
            kf(PetPose.IDLE, PetEmotion.ATTENTIVE, 1_500L, look = EyeLookDirection.UP),
            kf(PetPose.IDLE, PetEmotion.NEUTRAL, 2_200L, look = EyeLookDirection.RIGHT),
            kf(PetPose.IDLE_SQUISH, PetEmotion.RELAXED_CLOSED, 1_800L),
            kf(PetPose.IDLE, PetEmotion.HAPPY, 1_400L),
        ),
        def(
            SIT, 12_000L, 20_000L, 400L,
            kf(PetPose.SIT, PetEmotion.RELAXED_CLOSED, 2_400L),
            kf(PetPose.SIT_DANGLE, PetEmotion.HAPPY, 1_300L),
            kf(PetPose.SIT, PetEmotion.NEUTRAL, 1_900L, look = EyeLookDirection.RIGHT),
            kf(PetPose.SIT_DANGLE, PetEmotion.RELAXED_CLOSED, 1_500L),
        ),
        def(
            COFFEE, 11_000L, 16_000L, 400L,
            kf(PetPose.IDLE, PetEmotion.HAPPY, 1_800L, PetProp.COFFEE_CUP, PetProp.COFFEE_STEAM),
            kf(PetPose.DRINKING, PetEmotion.RELAXED_CLOSED, 1_300L, PetProp.COFFEE_CUP),
            kf(PetPose.IDLE_SQUISH, PetEmotion.BLUSH, 1_300L, PetProp.COFFEE_CUP, PetProp.COFFEE_STEAM),
            kf(PetPose.IDLE, PetEmotion.NEUTRAL, 1_800L, PetProp.COFFEE_CUP, look = EyeLookDirection.RIGHT),
        ),
        def(
            SWAY, 14_000L, 22_000L, 420L,
            kf(PetPose.LEAN_CAMERA, PetEmotion.HAPPY, 420L, second = PetProp.MUSIC_NOTE_A, dx = -1),
            kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, 420L, second = PetProp.MUSIC_NOTE_B),
            kf(PetPose.LEAN_CAMERA, PetEmotion.RELAXED_CLOSED, 420L, second = PetProp.MUSIC_NOTE_A, dx = 1),
            kf(PetPose.IDLE_SQUISH, PetEmotion.SINGING, 420L, second = PetProp.MUSIC_NOTE_B),
        ),
        def(
            RAIN_WATCH, 12_000L, 20_000L, 400L,
            kf(PetPose.IDLE, PetEmotion.NEUTRAL, 2_200L, PetProp.UMBRELLA_BLUE, look = EyeLookDirection.UP),
            kf(PetPose.IDLE, PetEmotion.HAPPY, 1_700L, PetProp.UMBRELLA_BLUE),
            kf(PetPose.IDLE_SQUISH, PetEmotion.RELAXED_CLOSED, 1_900L, PetProp.UMBRELLA_BLUE),
            kf(PetPose.IDLE, PetEmotion.NEUTRAL, 1_900L, PetProp.UMBRELLA_BLUE, look = EyeLookDirection.RIGHT),
        ),
        def(
            RAIN_SWAY, 14_000L, 22_000L, 440L,
            kf(PetPose.IDLE, PetEmotion.HAPPY, 440L, PetProp.UMBRELLA_RED, PetProp.MUSIC_NOTE_A, dx = -1),
            kf(PetPose.IDLE_SQUISH, PetEmotion.SINGING, 440L, PetProp.UMBRELLA_RED, PetProp.MUSIC_NOTE_B),
            kf(PetPose.IDLE, PetEmotion.HAPPY, 440L, PetProp.UMBRELLA_RED, PetProp.MUSIC_NOTE_A, dx = 1),
            kf(PetPose.IDLE_SQUISH, PetEmotion.RELAXED_CLOSED, 440L, PetProp.UMBRELLA_RED, PetProp.MUSIC_NOTE_B),
        ),
    )

    /** Nobody lies in the deckchair or drinks coffee in the rain: only these are for wet weather. */
    val RAIN_IDS: Set<String> = setOf(RAIN_WATCH, RAIN_SWAY, SMOKE_RAIN, COFFEE_RAIN, STUB_OUT, PIGEON, WATCH_SKY, "weather_rain_umbrella_blue", "weather_rain_umbrella_red")

    /** Next thing to do out there; [allowed] = furniture in view and time of day, [last] is not repeated. */
    fun pick(random: Random, last: String?, raining: Boolean, music: Boolean, hour: Int, allowed: (String) -> Boolean): String {
        val dark = hour >= 20 || hour < 6
        val options: List<Pair<String, Double>> = if (raining) {
            listOf(
                RAIN_SWAY to if (music) 5.0 else 0.0,
                RAIN_WATCH to 3.0,
                "weather_rain_umbrella_blue" to 1.0,
                "weather_rain_umbrella_red" to 1.0,
            )
        } else {
            listOf(
                SWAY to if (music) 6.0 else 0.0,
                LEAN to 3.0,
                GAZE to 2.0,
                SIT to 2.0,
                COFFEE to if (hour in 5..10) 3.0 else if (hour in 11..18) 1.2 else 0.0,
                BehaviorRooms.ROOM_DECKCHAIR_LIE to 1.5,
                "act_look_binoculars" to if (dark) 0.0 else 0.7,
                "lr_telescope" to if (dark) 1.5 else 0.0,
            )
        }.filter { (id, weight) -> weight > 0.0 && id != last && allowed(id) }
        if (options.isEmpty()) return if (raining) RAIN_WATCH else LEAN
        var roll = random.nextDouble() * options.sumOf { it.second }
        for ((id, weight) in options) {
            roll -= weight
            if (roll < 0.0) return id
        }
        return options.last().first
    }
}
