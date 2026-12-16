package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.BehaviorCategory
import com.pixelpet.companion.engine.DailyMood
import com.pixelpet.companion.engine.PetAppearance
import com.pixelpet.companion.engine.PetEmote
import com.pixelpet.companion.engine.PetEmotion
import com.pixelpet.companion.engine.PetPose
import com.pixelpet.companion.engine.PetProp
import com.pixelpet.companion.engine.PetState
import com.pixelpet.companion.engine.ZoneMotionMode

/**
 * Magic front-camera cutout ("Black Hole" / Portal) behavior definitions and outfit-change
 * portal choreography constants.
 */
object PortalBehavior {

    private const val ULTRA_RARE_PORTAL_COOLDOWN_MS = 12L * 60L * 60L * 1000L

    // Outfit portal transition timings (total ~1.7s at camera edge after walking left)
    const val ENTER_HOP_MS = 150L
    const val ENTER_SHRINK_A_MS = 150L
    const val ENTER_SHRINK_B_MS = 150L
    const val ENTER_FLASH_MS = 140L
    const val INSIDE_WAIT_MS = 800L
    const val EXIT_FLASH_MS = 120L
    const val EXIT_GROW_B_MS = 130L
    const val EXIT_GROW_A_MS = 140L
    const val CHEER_MS = 920L

    val RANDOM_MYSTERY_PROPS: List<PetProp> = listOf(
        PetProp.PORTAL_MYSTERY_DUCK,
        PetProp.GIFT_GOLD_STAR,
        PetProp.GIFT_BLUE_STONE,
        PetProp.GIFT_CLOVER,
        PetProp.GIFT_PAPER_BOAT
    )

    private fun kf(
        pose: PetPose,
        emotion: PetEmotion,
        prop: PetProp = PetProp.NONE,
        secondaryProp: PetProp = PetProp.NONE,
        emote: PetEmote = PetEmote.NONE,
        offsetXpx: Int = 0,
        offsetYpx: Int = 0,
        durationMs: Long = 240L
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

    val ULTRA_RARE_EVENTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "portal_mini_ufo",
            category = BehaviorCategory.PORTAL,
            targetState = PetState.PORTAL_EVENT,
            minDurationMs = 6_400L,
            maxDurationMs = 7_600L,
            cooldownMs = ULTRA_RARE_PORTAL_COOLDOWN_MS,
            weight = 1.0,
            frameIntervalMs = 180L,
            loopKeyframes = false,
            requiresCameraCutout = true,
            zoneMotion = ZoneMotionMode.NEXT_TO_CAMERA,
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.3),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, prop = PetProp.PORTAL_FLASH, durationMs = 450L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.SHOCKED, prop = PetProp.PORTAL_UFO_EMERGE, emote = PetEmote.QUESTION, durationMs = 900L),
                kf(PetPose.CLING_PANIC, PetEmotion.SHOCKED, prop = PetProp.UFO_BEAM, emote = PetEmote.QUESTION, offsetYpx = -1, durationMs = 1_500L),
                kf(PetPose.IDLE, PetEmotion.CURIOUS, prop = PetProp.UFO_BEAM, emote = PetEmote.QUESTION, offsetXpx = 1, durationMs = 1_300L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.CURIOUS, prop = PetProp.PORTAL_UFO_RETREAT, emote = PetEmote.EXCLAMATION, durationMs = 900L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.PORTAL_FLASH, durationMs = 450L),
                kf(PetPose.WAVE_BOTH, PetEmotion.HAPPY, emote = PetEmote.STAR, durationMs = 950L)
            )
        ),
        BehaviorDefinition(
            id = "portal_curiosity_pull",
            category = BehaviorCategory.PORTAL,
            targetState = PetState.PORTAL_EVENT,
            minDurationMs = 5_800L,
            maxDurationMs = 6_800L,
            cooldownMs = ULTRA_RARE_PORTAL_COOLDOWN_MS,
            weight = 1.0,
            frameIntervalMs = 200L,
            loopKeyframes = false,
            requiresCameraCutout = true,
            zoneMotion = ZoneMotionMode.NEXT_TO_CAMERA,
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.4, DailyMood.ACTIVE to 1.2),
            keyframes = listOf(
                kf(PetPose.PEEK_PORTAL, PetEmotion.CURIOUS, offsetXpx = -1, durationMs = 950L),
                kf(PetPose.PEEK_PORTAL, PetEmotion.ATTENTIVE, prop = PetProp.PORTAL_FLASH, offsetXpx = -2, durationMs = 550L),
                kf(PetPose.HOP_STRETCH, PetEmotion.SHOCKED, prop = PetProp.PORTAL_MYSTERY_DUCK, emote = PetEmote.EXCLAMATION, offsetYpx = -1, durationMs = 900L),
                kf(PetPose.HOLD_UP_GIFT, PetEmotion.STAR_EYES, prop = PetProp.PORTAL_MYSTERY_DUCK, emote = PetEmote.STAR, durationMs = 1_800L),
                kf(PetPose.WAVE_BOTH, PetEmotion.HAPPY, prop = PetProp.PORTAL_MYSTERY_DUCK, durationMs = 1_600L)
            )
        )
    )
}
