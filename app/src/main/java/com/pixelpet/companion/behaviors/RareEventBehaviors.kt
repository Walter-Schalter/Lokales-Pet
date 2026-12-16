package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.BehaviorCategory
import com.pixelpet.companion.engine.DailyMood
import com.pixelpet.companion.engine.PetAppearance
import com.pixelpet.companion.engine.PetEmotion
import com.pixelpet.companion.engine.PetPose
import com.pixelpet.companion.engine.PetProp
import com.pixelpet.companion.engine.PetState

/**
 * 6 Phase-4 Ultra-Rare Events (low probability, long cooldowns, 1-2x/day) plus Camera Slip.
 */
object RareEventBehaviors {

    private const val ULTRA_RARE_COOLDOWN_MS = 12L * 60L * 60L * 1000L
    private const val CAMERA_SLIP_COOLDOWN_MS = 6L * 60L * 60L * 1000L

    private fun kf(
        pose: PetPose,
        emotion: PetEmotion,
        prop: PetProp = PetProp.NONE,
        secondaryProp: PetProp = PetProp.NONE,
        offsetXpx: Int = 0,
        offsetYpx: Int = 0,
        durationMs: Long = 240L
    ): BehaviorKeyframe = BehaviorKeyframe(
        appearance = PetAppearance(
            pose = pose,
            emotion = emotion,
            prop = prop,
            secondaryProp = secondaryProp,
            offsetXpx = offsetXpx,
            offsetYpx = offsetYpx
        ),
        durationMs = durationMs
    )

    val ALL: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "rare_mini_ufo",
            category = BehaviorCategory.RARE_EVENT,
            targetState = PetState.RARE_EVENT,
            minDurationMs = 6000L,
            maxDurationMs = 7800L,
            cooldownMs = ULTRA_RARE_COOLDOWN_MS,
            weight = 1.0,
            frameIntervalMs = 170L,
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.3),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.SHOCKED, prop = PetProp.UFO_BEAM, durationMs = 420L),
                kf(PetPose.CLING_PANIC, PetEmotion.PANIC, prop = PetProp.UFO_BEAM, offsetYpx = -1, durationMs = 300L),
                kf(PetPose.CLING_PANIC, PetEmotion.PANIC, prop = PetProp.UFO_BEAM, offsetXpx = 1, offsetYpx = -1, durationMs = 260L)
            )
        ),
        BehaviorDefinition(
            id = "rare_campfire",
            category = BehaviorCategory.RARE_EVENT,
            targetState = PetState.RARE_EVENT,
            minDurationMs = 7500L,
            maxDurationMs = 10000L,
            cooldownMs = ULTRA_RARE_COOLDOWN_MS,
            weight = 1.0,
            frameIntervalMs = 220L,
            moodBoosts = mapOf(DailyMood.RELAXED to 1.5, DailyMood.SLEEPY to 1.3),
            keyframes = listOf(
                kf(PetPose.SIT, PetEmotion.HAPPY, prop = PetProp.CAMPFIRE_MARSHMALLOW, durationMs = 460L),
                kf(PetPose.SIT, PetEmotion.BLUSH, prop = PetProp.CAMPFIRE_MARSHMALLOW, secondaryProp = PetProp.COFFEE_STEAM, durationMs = 460L)
            )
        ),
        BehaviorDefinition(
            id = "rare_cat_visit",
            category = BehaviorCategory.RARE_EVENT,
            targetState = PetState.RARE_EVENT,
            minDurationMs = 7000L,
            maxDurationMs = 9500L,
            cooldownMs = ULTRA_RARE_COOLDOWN_MS,
            weight = 1.1,
            frameIntervalMs = 210L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, prop = PetProp.PIXEL_CAT, durationMs = 500L),
                kf(PetPose.PET_CAT, PetEmotion.BLUSH, prop = PetProp.PIXEL_CAT, secondaryProp = PetProp.HEART, durationMs = 520L),
                kf(PetPose.PET_CAT, PetEmotion.HAPPY, prop = PetProp.PIXEL_CAT, durationMs = 460L)
            )
        ),
        BehaviorDefinition(
            id = "rare_wizard_crown",
            category = BehaviorCategory.RARE_EVENT,
            targetState = PetState.RARE_EVENT,
            minDurationMs = 6800L,
            maxDurationMs = 8800L,
            cooldownMs = ULTRA_RARE_COOLDOWN_MS,
            weight = 0.9,
            frameIntervalMs = 200L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.COOL, prop = PetProp.WIZARD_CROWN, secondaryProp = PetProp.POWER_AURA_A, durationMs = 360L),
                kf(PetPose.FLEX_MUSCLES, PetEmotion.PLAYFUL, prop = PetProp.WIZARD_CROWN, secondaryProp = PetProp.POWER_AURA_B, durationMs = 380L)
            )
        ),
        BehaviorDefinition(
            id = "rare_paper_plane_dodge",
            category = BehaviorCategory.RARE_EVENT,
            targetState = PetState.RARE_EVENT,
            minDurationMs = 4800L,
            maxDurationMs = 6200L,
            cooldownMs = ULTRA_RARE_COOLDOWN_MS,
            weight = 1.0,
            frameIntervalMs = 170L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.SHOCKED, prop = PetProp.INCOMING_PLANE, durationMs = 340L),
                kf(PetPose.DUCK_DODGE, PetEmotion.SHOCKED, prop = PetProp.INCOMING_PLANE, durationMs = 520L),
                kf(PetPose.DUCK_DODGE, PetEmotion.EXHAUSTED, prop = PetProp.NONE, durationMs = 520L)
            )
        ),
        BehaviorDefinition(
            id = "rare_mini_glitch",
            category = BehaviorCategory.RARE_EVENT,
            targetState = PetState.RARE_EVENT,
            minDurationMs = 2000L,
            maxDurationMs = 2400L,
            cooldownMs = ULTRA_RARE_COOLDOWN_MS,
            weight = 1.0,
            frameIntervalMs = 120L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.SHOCKED, prop = PetProp.GLITCH_OVERLAY, offsetXpx = -1, durationMs = 160L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.OVERWHELMED, prop = PetProp.GLITCH_OVERLAY, offsetXpx = 1, durationMs = 160L),
                kf(PetPose.IDLE, PetEmotion.PANIC, prop = PetProp.GLITCH_OVERLAY, offsetXpx = -1, durationMs = 160L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.DIZZY, prop = PetProp.GLITCH_OVERLAY, offsetXpx = 1, durationMs = 180L),
                kf(PetPose.IDLE, PetEmotion.DIZZY, prop = PetProp.NONE, offsetXpx = 0, durationMs = 550L),
                kf(PetPose.IDLE, PetEmotion.NEUTRAL, prop = PetProp.NONE, offsetXpx = 0, durationMs = 600L)
            )
        ),
        BehaviorDefinition(
            id = "rare_camera_slip",
            category = BehaviorCategory.RARE_EVENT,
            targetState = PetState.RARE_EVENT,
            minDurationMs = 5200L,
            maxDurationMs = 6600L,
            cooldownMs = CAMERA_SLIP_COOLDOWN_MS,
            weight = 1.0,
            frameIntervalMs = 200L,
            requiresCameraCutout = true,
            keyframes = listOf(
                kf(PetPose.HANG_CAMERA, PetEmotion.PANIC, durationMs = 420L),
                kf(PetPose.HANG_CAMERA, PetEmotion.EXHAUSTED, offsetXpx = 1, durationMs = 340L),
                kf(PetPose.CLIMB_A, PetEmotion.FOCUSED, durationMs = 360L),
                kf(PetPose.IDLE, PetEmotion.EXHAUSTED, prop = PetProp.SWEAT_DROP_A, durationMs = 520L)
            )
        )
    )
}
