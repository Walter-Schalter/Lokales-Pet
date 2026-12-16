package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.BehaviorCategory
import com.pixelpet.companion.engine.DailyMood
import com.pixelpet.companion.engine.EyeLookDirection
import com.pixelpet.companion.engine.PetAppearance
import com.pixelpet.companion.engine.PetEmotion
import com.pixelpet.companion.engine.PetPose
import com.pixelpet.companion.engine.PetProp
import com.pixelpet.companion.engine.PetState
import com.pixelpet.companion.engine.TimeOfDaySlot

/**
 * 25 calm camera-homebase activities using strictly friendly, cute faces:
 * - 3 Camera Furniture poses (lean against punch-hole, peek behind cutout, dangle legs)
 * - 5 Sport & Action
 * - 5 Chill & Snacks
 * - 6 Creative & Silly
 * - 6 Time-of-Day & Classic behaviors
 */
object IdleActivityBehaviors {

    private fun kf(
        pose: PetPose,
        emotion: PetEmotion,
        prop: PetProp = PetProp.NONE,
        secondaryProp: PetProp = PetProp.NONE,
        eyeLook: EyeLookDirection = EyeLookDirection.CENTER,
        offsetXpx: Int = 0,
        offsetYpx: Int = 0,
        durationMs: Long = 220L
    ): BehaviorKeyframe = BehaviorKeyframe(
        appearance = PetAppearance(
            pose = pose,
            emotion = emotion,
            prop = prop,
            secondaryProp = secondaryProp,
            eyeLook = eyeLook,
            offsetXpx = offsetXpx,
            offsetYpx = offsetYpx
        ),
        durationMs = durationMs
    )

    val CAMERA_FURNITURE: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "cam_lean_chill",
            category = BehaviorCategory.CAMERA_FURNITURE,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 7_000L,
            maxDurationMs = 11_500L,
            cooldownMs = 18_000L,
            weight = 1.3,
            frameIntervalMs = 240L,
            requiresCameraCutout = true,
            moodBoosts = mapOf(DailyMood.RELAXED to 1.6, DailyMood.SLEEPY to 1.3),
            keyframes = listOf(
                kf(PetPose.LEAN_CAMERA, PetEmotion.NEUTRAL, durationMs = 1_200L),
                kf(PetPose.LEAN_CAMERA, PetEmotion.HAPPY, durationMs = 900L)
            )
        ),
        BehaviorDefinition(
            id = "cam_peek_behind",
            category = BehaviorCategory.CAMERA_FURNITURE,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 5_500L,
            maxDurationMs = 8_500L,
            cooldownMs = 28_000L,
            weight = 1.0,
            frameIntervalMs = 220L,
            requiresCameraCutout = true,
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.7),
            keyframes = listOf(
                kf(PetPose.PEEK_BEHIND_CAMERA, PetEmotion.CURIOUS, eyeLook = EyeLookDirection.DOWN, durationMs = 900L),
                kf(PetPose.PEEK_BEHIND_CAMERA, PetEmotion.EXCITED, eyeLook = EyeLookDirection.RIGHT, durationMs = 700L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, durationMs = 500L)
            )
        ),
        BehaviorDefinition(
            id = "cam_dangle_swing",
            category = BehaviorCategory.CAMERA_FURNITURE,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 6_500L,
            maxDurationMs = 10_000L,
            cooldownMs = 24_000L,
            weight = 1.1,
            frameIntervalMs = 220L,
            requiresCameraCutout = true,
            moodBoosts = mapOf(DailyMood.RELAXED to 1.4, DailyMood.ACTIVE to 1.2),
            keyframes = listOf(
                kf(PetPose.SIT_DANGLE, PetEmotion.HAPPY, durationMs = 500L),
                kf(PetPose.SIT, PetEmotion.NEUTRAL, durationMs = 500L)
            )
        )
    )

    val SPORT_AND_ACTION: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "act_dumbbell_curl",
            category = BehaviorCategory.IDLE_SPORT,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 6_500L,
            maxDurationMs = 9_500L,
            cooldownMs = 25_000L,
            weight = 1.0,
            frameIntervalMs = 200L,
            quietFriendly = false,
            moodBoosts = mapOf(DailyMood.ACTIVE to 1.8),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, prop = PetProp.DUMBBELL, durationMs = 340L),
                kf(PetPose.CURL_DUMBBELL, PetEmotion.EXCITED, prop = PetProp.DUMBBELL, durationMs = 340L)
            )
        ),
        BehaviorDefinition(
            id = "act_jumping_jacks",
            category = BehaviorCategory.IDLE_SPORT,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 5_500L,
            maxDurationMs = 8_000L,
            cooldownMs = 28_000L,
            weight = 1.0,
            frameIntervalMs = 170L,
            quietFriendly = false,
            moodBoosts = mapOf(DailyMood.ACTIVE to 1.9, DailyMood.PLAYFUL to 1.3),
            keyframes = listOf(
                kf(PetPose.JUMPING_JACK_A, PetEmotion.HAPPY, durationMs = 260L),
                kf(PetPose.JUMPING_JACK_B, PetEmotion.EXCITED, offsetYpx = -1, durationMs = 260L)
            )
        ),
        BehaviorDefinition(
            id = "act_handstand",
            category = BehaviorCategory.IDLE_SPORT,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 6_000L,
            maxDurationMs = 9_000L,
            cooldownMs = 32_000L,
            weight = 0.85,
            frameIntervalMs = 210L,
            moodBoosts = mapOf(DailyMood.ACTIVE to 1.6, DailyMood.PLAYFUL to 1.5),
            keyframes = listOf(
                kf(PetPose.HANDSTAND, PetEmotion.ATTENTIVE, durationMs = 650L),
                kf(PetPose.HANDSTAND, PetEmotion.HAPPY, offsetXpx = 1, durationMs = 350L),
                kf(PetPose.HANDSTAND, PetEmotion.HAPPY, offsetXpx = -1, durationMs = 350L)
            )
        ),
        BehaviorDefinition(
            id = "act_shadow_boxing",
            category = BehaviorCategory.IDLE_SPORT,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 6_000L,
            maxDurationMs = 8_500L,
            cooldownMs = 26_000L,
            weight = 1.0,
            frameIntervalMs = 170L,
            quietFriendly = false,
            moodBoosts = mapOf(DailyMood.ACTIVE to 1.8),
            keyframes = listOf(
                kf(PetPose.SHADOW_BOX_A, PetEmotion.EXCITED, durationMs = 240L),
                kf(PetPose.SHADOW_BOX_B, PetEmotion.HAPPY, durationMs = 220L),
                kf(PetPose.SHADOW_BOX_A, PetEmotion.BIG_GRIN, durationMs = 240L)
            )
        ),
        BehaviorDefinition(
            id = "act_yoyo",
            category = BehaviorCategory.IDLE_SPORT,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 6_500L,
            maxDurationMs = 9_500L,
            cooldownMs = 26_000L,
            weight = 1.0,
            frameIntervalMs = 180L,
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.6),
            keyframes = listOf(
                kf(PetPose.YOYO, PetEmotion.HAPPY, prop = PetProp.YOYO_MID, durationMs = 260L),
                kf(PetPose.YOYO, PetEmotion.EXCITED, prop = PetProp.YOYO_DOWN, durationMs = 280L),
                kf(PetPose.YOYO, PetEmotion.HAPPY, prop = PetProp.YOYO_MID, durationMs = 260L)
            )
        )
    )

    val CHILL_AND_SNACKS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "act_gaming_handheld",
            category = BehaviorCategory.IDLE_CHILL,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 8_000L,
            maxDurationMs = 12_000L,
            cooldownMs = 28_000L,
            weight = 1.2,
            frameIntervalMs = 200L,
            moodBoosts = mapOf(DailyMood.RELAXED to 1.6, DailyMood.PLAYFUL to 1.4),
            keyframes = listOf(
                kf(PetPose.GAMING_HANDHELD, PetEmotion.ATTENTIVE, prop = PetProp.GAMEBOY, eyeLook = EyeLookDirection.DOWN, durationMs = 460L),
                kf(PetPose.GAMING_HANDHELD, PetEmotion.HAPPY, prop = PetProp.GAMEBOY, durationMs = 380L)
            )
        ),
        BehaviorDefinition(
            id = "act_bubblegum_pop",
            category = BehaviorCategory.IDLE_CHILL,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 6_500L,
            maxDurationMs = 8_500L,
            cooldownMs = 30_000L,
            weight = 1.0,
            frameIntervalMs = 220L,
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.7),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.NEUTRAL, prop = PetProp.BUBBLEGUM_SMALL, durationMs = 480L),
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, prop = PetProp.BUBBLEGUM_BIG, durationMs = 620L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.SHOCKED, prop = PetProp.NONE, durationMs = 520L)
            )
        ),
        BehaviorDefinition(
            id = "act_pizza_snack",
            category = BehaviorCategory.IDLE_CHILL,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 7_000L,
            maxDurationMs = 10_000L,
            cooldownMs = 26_000L,
            weight = 1.0,
            frameIntervalMs = 220L,
            timeBoosts = mapOf(TimeOfDaySlot.MIDDAY to 2.8, TimeOfDaySlot.EVENING to 1.4),
            moodBoosts = mapOf(DailyMood.RELAXED to 1.4),
            keyframes = listOf(
                kf(PetPose.EATING, PetEmotion.HAPPY, prop = PetProp.PIZZA_SLICE, durationMs = 480L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.SINGING, prop = PetProp.PIZZA_SLICE, durationMs = 420L)
            )
        ),
        BehaviorDefinition(
            id = "act_ramen_slurp",
            category = BehaviorCategory.IDLE_CHILL,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 7_500L,
            maxDurationMs = 11_000L,
            cooldownMs = 26_000L,
            weight = 1.0,
            frameIntervalMs = 230L,
            timeBoosts = mapOf(TimeOfDaySlot.MIDDAY to 2.8, TimeOfDaySlot.EVENING to 1.5),
            moodBoosts = mapOf(DailyMood.RELAXED to 1.5),
            keyframes = listOf(
                kf(PetPose.EATING, PetEmotion.HAPPY, prop = PetProp.RAMEN_BOWL, secondaryProp = PetProp.COFFEE_STEAM, durationMs = 520L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.BLUSH, prop = PetProp.RAMEN_BOWL, durationMs = 480L)
            )
        ),
        BehaviorDefinition(
            id = "act_sunglasses_chill",
            category = BehaviorCategory.IDLE_CHILL,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 7_500L,
            maxDurationMs = 11_000L,
            cooldownMs = 24_000L,
            weight = 1.0,
            frameIntervalMs = 260L,
            moodBoosts = mapOf(DailyMood.RELAXED to 1.8),
            keyframes = listOf(
                kf(PetPose.SIT, PetEmotion.COOL, prop = PetProp.SUNGLASSES, durationMs = 900L),
                kf(PetPose.LEAN_CAMERA, PetEmotion.COOL, prop = PetProp.SUNGLASSES, durationMs = 900L)
            )
        )
    )

    val CREATIVE_AND_SILLY: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "act_meditate_float",
            category = BehaviorCategory.IDLE_CREATIVE,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 8_000L,
            maxDurationMs = 12_000L,
            cooldownMs = 30_000L,
            weight = 1.0,
            frameIntervalMs = 240L,
            moodBoosts = mapOf(DailyMood.RELAXED to 1.8, DailyMood.SLEEPY to 1.2),
            keyframes = listOf(
                kf(PetPose.MEDITATE_FLOAT, PetEmotion.HAPPY, offsetYpx = 0, durationMs = 520L),
                kf(PetPose.MEDITATE_FLOAT, PetEmotion.RELAXED_CLOSED, offsetYpx = -1, durationMs = 520L),
                kf(PetPose.MEDITATE_FLOAT, PetEmotion.HAPPY, offsetYpx = -2, durationMs = 520L),
                kf(PetPose.MEDITATE_FLOAT, PetEmotion.RELAXED_CLOSED, offsetYpx = -1, durationMs = 520L)
            )
        ),
        BehaviorDefinition(
            id = "act_balance_ball",
            category = BehaviorCategory.IDLE_CREATIVE,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 6_500L,
            maxDurationMs = 9_500L,
            cooldownMs = 28_000L,
            weight = 0.95,
            frameIntervalMs = 190L,
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.8),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, prop = PetProp.BALANCE_BALL, offsetXpx = 0, durationMs = 360L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.EXCITED, prop = PetProp.BALANCE_BALL, offsetXpx = 1, durationMs = 320L),
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, prop = PetProp.BALANCE_BALL, offsetXpx = -1, durationMs = 320L)
            )
        ),
        BehaviorDefinition(
            id = "act_paint_statusbar",
            category = BehaviorCategory.IDLE_CREATIVE,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 6_500L,
            maxDurationMs = 9_500L,
            cooldownMs = 30_000L,
            weight = 0.95,
            frameIntervalMs = 200L,
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.6, DailyMood.ACTIVE to 1.2),
            keyframes = listOf(
                kf(PetPose.PAINTING, PetEmotion.ATTENTIVE, prop = PetProp.PAINT_BRUSH, durationMs = 360L),
                kf(PetPose.STRETCH, PetEmotion.HAPPY, prop = PetProp.PAINT_BRUSH, durationMs = 340L)
            )
        ),
        BehaviorDefinition(
            id = "act_paper_plane_throw",
            category = BehaviorCategory.IDLE_CREATIVE,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 5_500L,
            maxDurationMs = 7_500L,
            cooldownMs = 30_000L,
            weight = 0.9,
            frameIntervalMs = 210L,
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.7),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.EXCITED, prop = PetProp.PAPER_PLANE_OUT, durationMs = 440L),
                kf(PetPose.SHADOW_BOX_B, PetEmotion.GREETING, prop = PetProp.NONE, durationMs = 380L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, eyeLook = EyeLookDirection.RIGHT, durationMs = 500L)
            )
        ),
        BehaviorDefinition(
            id = "act_sweep_camera",
            category = BehaviorCategory.IDLE_CREATIVE,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 6_500L,
            maxDurationMs = 9_500L,
            cooldownMs = 28_000L,
            weight = 1.0,
            frameIntervalMs = 200L,
            moodBoosts = mapOf(DailyMood.ACTIVE to 1.4),
            keyframes = listOf(
                kf(PetPose.SWEEPING, PetEmotion.ATTENTIVE, prop = PetProp.BROOM, offsetXpx = 0, durationMs = 300L),
                kf(PetPose.SWEEPING, PetEmotion.HAPPY, prop = PetProp.BROOM, offsetXpx = -1, durationMs = 300L)
            )
        ),
        BehaviorDefinition(
            id = "act_rubiks_cube",
            category = BehaviorCategory.IDLE_CREATIVE,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 7_500L,
            maxDurationMs = 11_000L,
            cooldownMs = 26_000L,
            weight = 1.0,
            frameIntervalMs = 220L,
            moodBoosts = mapOf(DailyMood.RELAXED to 1.3, DailyMood.ACTIVE to 1.3),
            keyframes = listOf(
                kf(PetPose.RUBIKS_CUBE, PetEmotion.ATTENTIVE, prop = PetProp.RUBIKS_CUBE, durationMs = 460L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.CURIOUS, prop = PetProp.RUBIKS_CUBE, durationMs = 420L),
                kf(PetPose.RUBIKS_CUBE, PetEmotion.HAPPY, prop = PetProp.RUBIKS_CUBE, durationMs = 420L)
            )
        )
    )

    val TIME_AND_CLASSIC: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "act_morning_brush_teeth",
            category = BehaviorCategory.IDLE_TIME,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 6_000L,
            maxDurationMs = 8_500L,
            cooldownMs = 35_000L,
            weight = 0.85,
            frameIntervalMs = 180L,
            timeBoosts = mapOf(TimeOfDaySlot.MORNING to 3.2, TimeOfDaySlot.EVENING to 1.8),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, prop = PetProp.TOOTHBRUSH, offsetXpx = 0, durationMs = 240L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.TOOTHBRUSH, offsetXpx = 1, durationMs = 240L)
            )
        ),
        BehaviorDefinition(
            id = "act_morning_coffee",
            category = BehaviorCategory.IDLE_TIME,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 7_500L,
            maxDurationMs = 11_000L,
            cooldownMs = 26_000L,
            weight = 1.0,
            frameIntervalMs = 230L,
            timeBoosts = mapOf(TimeOfDaySlot.MORNING to 3.0, TimeOfDaySlot.MIDDAY to 1.4),
            moodBoosts = mapOf(DailyMood.RELAXED to 1.5, DailyMood.SLEEPY to 1.4),
            keyframes = listOf(
                kf(PetPose.DRINKING, PetEmotion.HAPPY, prop = PetProp.COFFEE_CUP, secondaryProp = PetProp.COFFEE_STEAM, durationMs = 540L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.BLUSH, prop = PetProp.COFFEE_CUP, durationMs = 460L)
            )
        ),
        BehaviorDefinition(
            id = "act_stretch_yawn",
            category = BehaviorCategory.IDLE_TIME,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 5_500L,
            maxDurationMs = 8_000L,
            cooldownMs = 22_000L,
            weight = 1.1,
            frameIntervalMs = 230L,
            timeBoosts = mapOf(
                TimeOfDaySlot.MORNING to 2.2,
                TimeOfDaySlot.EVENING to 1.8,
                TimeOfDaySlot.NIGHT to 2.4
            ),
            moodBoosts = mapOf(DailyMood.SLEEPY to 2.0),
            keyframes = listOf(
                kf(PetPose.STRETCH, PetEmotion.YAWN, durationMs = 650L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.RELAXED_CLOSED, durationMs = 520L)
            )
        ),
        BehaviorDefinition(
            id = "act_evening_candle",
            category = BehaviorCategory.IDLE_TIME,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 8_000L,
            maxDurationMs = 12_000L,
            cooldownMs = 30_000L,
            weight = 0.85,
            frameIntervalMs = 240L,
            timeBoosts = mapOf(TimeOfDaySlot.EVENING to 3.2, TimeOfDaySlot.NIGHT to 2.0),
            moodBoosts = mapOf(DailyMood.RELAXED to 1.6, DailyMood.SLEEPY to 1.6),
            keyframes = listOf(
                kf(PetPose.SIT, PetEmotion.HAPPY, prop = PetProp.CANDLE_A, durationMs = 380L),
                kf(PetPose.SIT, PetEmotion.SLEEPY, prop = PetProp.CANDLE_B, durationMs = 380L)
            )
        ),
        BehaviorDefinition(
            id = "act_look_binoculars",
            category = BehaviorCategory.IDLE_TIME,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 6_500L,
            maxDurationMs = 9_500L,
            cooldownMs = 24_000L,
            weight = 1.0,
            frameIntervalMs = 240L,
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.3, DailyMood.ACTIVE to 1.3),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, prop = PetProp.BINOCULARS, eyeLook = EyeLookDirection.DOWN, durationMs = 700L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.ATTENTIVE, prop = PetProp.BINOCULARS, eyeLook = EyeLookDirection.LEFT, durationMs = 600L)
            )
        ),
        BehaviorDefinition(
            id = "act_curious_gaze",
            category = BehaviorCategory.IDLE_TIME,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 5_500L,
            maxDurationMs = 8_500L,
            cooldownMs = 16_000L,
            weight = 1.2,
            frameIntervalMs = 260L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.NEUTRAL, eyeLook = EyeLookDirection.DOWN, durationMs = 620L),
                kf(PetPose.IDLE, PetEmotion.NEUTRAL, eyeLook = EyeLookDirection.LEFT, durationMs = 560L),
                kf(PetPose.IDLE, PetEmotion.NEUTRAL, eyeLook = EyeLookDirection.RIGHT, durationMs = 560L),
                kf(PetPose.IDLE, PetEmotion.NEUTRAL, eyeLook = EyeLookDirection.CENTER, durationMs = 520L)
            )
        )
    )

    val ALL: List<BehaviorDefinition> =
        CAMERA_FURNITURE +
            SPORT_AND_ACTION +
            CHILL_AND_SNACKS +
            CREATIVE_AND_SILLY +
            TIME_AND_CLASSIC
}
