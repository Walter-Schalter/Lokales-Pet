package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.BehaviorCategory
import com.pixelpet.companion.engine.DailyMood
import com.pixelpet.companion.engine.PetAppearance
import com.pixelpet.companion.engine.PetEmote
import com.pixelpet.companion.engine.PetEmotion
import com.pixelpet.companion.engine.PetPose
import com.pixelpet.companion.engine.PetProp
import com.pixelpet.companion.engine.PetState
import com.pixelpet.companion.engine.WeatherCondition
import com.pixelpet.companion.engine.ZoneMotionMode

/**
 * Subtle & occasional status-bar weather reactions matching live Open-Meteo weather
 * in the cozy PetPalette colors.
 */
object WeatherBehaviors {

    private const val WEATHER_COOLDOWN_MS = 150_000L // ~2.5 min per weather reaction

    private fun kf(
        pose: PetPose,
        emotion: PetEmotion,
        prop: PetProp = PetProp.NONE,
        secondaryProp: PetProp = PetProp.NONE,
        emote: PetEmote = PetEmote.NONE,
        offsetXpx: Int = 0,
        offsetYpx: Int = 0,
        durationMs: Long = 340L
    ): BehaviorKeyframe = BehaviorKeyframe(
        appearance = PetAppearance(
            pose = pose,
            emotion = emotion,
            prop = prop,
            secondaryProp = secondaryProp,
            emote = emote,
            offsetXpx = offsetXpx,
            offsetYpx = offsetYpx
        ),
        durationMs = durationMs
    )

    val RAIN_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "weather_rain_umbrella_blue",
            category = BehaviorCategory.WEATHER,
            targetState = PetState.WEATHER_REACTION,
            minDurationMs = 7_000L,
            maxDurationMs = 10_000L,
            cooldownMs = WEATHER_COOLDOWN_MS,
            weight = 1.1,
            frameIntervalMs = 260L,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            moodBoosts = mapOf(DailyMood.RELAXED to 1.4),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.UMBRELLA_BLUE, secondaryProp = PetProp.RAIN_DROPS_A, durationMs = 420L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.CURIOUS, prop = PetProp.UMBRELLA_BLUE, secondaryProp = PetProp.RAIN_DROPS_B, durationMs = 420L)
            )
        ),
        BehaviorDefinition(
            id = "weather_rain_umbrella_red",
            category = BehaviorCategory.WEATHER,
            targetState = PetState.WEATHER_REACTION,
            minDurationMs = 7_000L,
            maxDurationMs = 10_000L,
            cooldownMs = WEATHER_COOLDOWN_MS,
            weight = 1.0,
            frameIntervalMs = 260L,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, prop = PetProp.UMBRELLA_RED, secondaryProp = PetProp.RAIN_DROPS_A, durationMs = 420L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.UMBRELLA_RED, secondaryProp = PetProp.RAIN_DROPS_B, durationMs = 420L)
            )
        )
    )

    val WIND_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "weather_strong_wind",
            category = BehaviorCategory.WEATHER,
            targetState = PetState.WEATHER_REACTION,
            minDurationMs = 6_500L,
            maxDurationMs = 9_500L,
            cooldownMs = WEATHER_COOLDOWN_MS,
            weight = 1.1,
            frameIntervalMs = 220L,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            keyframes = listOf(
                kf(PetPose.LEAN_WIND, PetEmotion.CURIOUS, prop = PetProp.WIND_LEAVES_A, offsetXpx = -1, durationMs = 380L),
                kf(PetPose.LEAN_WIND, PetEmotion.ATTENTIVE, prop = PetProp.WIND_LEAVES_B, offsetXpx = 1, durationMs = 380L)
            )
        )
    )

    val THUNDERSTORM_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "weather_thunderstorm",
            category = BehaviorCategory.WEATHER,
            targetState = PetState.WEATHER_REACTION,
            minDurationMs = 6_800L,
            maxDurationMs = 9_000L,
            cooldownMs = WEATHER_COOLDOWN_MS,
            weight = 1.2,
            frameIntervalMs = 220L,
            loopKeyframes = false,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.SHOCKED, prop = PetProp.WEATHER_LIGHTNING, emote = PetEmote.EXCLAMATION, durationMs = 650L),
                kf(PetPose.DUCK_DODGE, PetEmotion.EXHAUSTED, prop = PetProp.CARDBOARD_BOX_CLOSED, durationMs = 2_400L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.CURIOUS, prop = PetProp.CARDBOARD_BOX_PEEK, emote = PetEmote.QUESTION, durationMs = 1_800L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.CARDBOARD_BOX_PEEK, durationMs = 1_950L)
            )
        )
    )

    val SNOW_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "weather_snow_snowman",
            category = BehaviorCategory.WEATHER,
            targetState = PetState.WEATHER_REACTION,
            minDurationMs = 8_000L,
            maxDurationMs = 11_500L,
            cooldownMs = WEATHER_COOLDOWN_MS,
            weight = 1.2,
            frameIntervalMs = 260L,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.WEATHER_BLUE_SCARF, secondaryProp = PetProp.MINI_SNOWMAN_A, durationMs = 1_200L),
                kf(PetPose.WAVE_BOTH, PetEmotion.BLUSH, prop = PetProp.WEATHER_BLUE_SCARF, secondaryProp = PetProp.MINI_SNOWMAN_B, emote = PetEmote.HEART, durationMs = 1_400L)
            )
        )
    )

    val CLEAR_SUN_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "weather_clear_sun",
            category = BehaviorCategory.WEATHER,
            targetState = PetState.WEATHER_REACTION,
            minDurationMs = 7_000L,
            maxDurationMs = 10_000L,
            cooldownMs = WEATHER_COOLDOWN_MS,
            weight = 1.0,
            frameIntervalMs = 250L,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            keyframes = listOf(
                kf(PetPose.SIT, PetEmotion.COOL, prop = PetProp.SUNGLASSES, secondaryProp = PetProp.HAND_FAN_A, durationMs = 420L),
                kf(PetPose.SIT, PetEmotion.RELAXED_CLOSED, prop = PetProp.SUNGLASSES, secondaryProp = PetProp.HAND_FAN_B, durationMs = 420L)
            )
        )
    )

    val ALL: List<BehaviorDefinition> =
        RAIN_VARIANTS +
            WIND_VARIANTS +
            THUNDERSTORM_VARIANTS +
            SNOW_VARIANTS +
            CLEAR_SUN_VARIANTS

    fun forCondition(condition: WeatherCondition): List<BehaviorDefinition> = when (condition) {
        WeatherCondition.RAIN -> RAIN_VARIANTS
        WeatherCondition.STRONG_WIND -> WIND_VARIANTS
        WeatherCondition.THUNDERSTORM -> THUNDERSTORM_VARIANTS
        WeatherCondition.SNOW -> SNOW_VARIANTS
        WeatherCondition.CLEAR_SUN -> CLEAR_SUN_VARIANTS
        WeatherCondition.NEUTRAL -> emptyList()
    }
}
