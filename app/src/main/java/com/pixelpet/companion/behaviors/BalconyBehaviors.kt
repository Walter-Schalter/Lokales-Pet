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

    val ALL: List<BehaviorDefinition> = listOf(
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
    val RAIN_IDS: Set<String> = setOf(RAIN_WATCH, RAIN_SWAY, "weather_rain_umbrella_blue", "weather_rain_umbrella_red")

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
