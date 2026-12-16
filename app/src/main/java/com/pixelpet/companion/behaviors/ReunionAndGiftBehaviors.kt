package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.BehaviorCategory
import com.pixelpet.companion.engine.DailyMood
import com.pixelpet.companion.engine.EyeLookDirection
import com.pixelpet.companion.engine.PetAppearance
import com.pixelpet.companion.engine.PetEmote
import com.pixelpet.companion.engine.PetEmotion
import com.pixelpet.companion.engine.PetPose
import com.pixelpet.companion.engine.PetProp
import com.pixelpet.companion.engine.PetState
import com.pixelpet.companion.engine.ZoneMotionMode

/**
 * Behaviors for:
 * - Genuine Reunion Joy (after >= 2h screen off or morning unlock)
 * - Once-daily small pixel gifts (Flower, Blue Stone, Paper Boat, Clover, Gold Star)
 * - Cute clumsy mishaps (~10-12% variants for Cooking, Skateboard, Ball Kick + spontaneous Ladybug)
 */
object ReunionAndGiftBehaviors {

    private fun kf(
        pose: PetPose,
        emotion: PetEmotion,
        prop: PetProp = PetProp.NONE,
        secondaryProp: PetProp = PetProp.NONE,
        emote: PetEmote = PetEmote.NONE,
        eyeLook: EyeLookDirection = EyeLookDirection.CENTER,
        offsetXpx: Int = 0,
        offsetYpx: Int = 0,
        durationMs: Long = 320L
    ): BehaviorKeyframe = BehaviorKeyframe(
        appearance = PetAppearance(
            pose = pose,
            emotion = emotion,
            prop = prop,
            secondaryProp = secondaryProp,
            emote = emote,
            eyeLook = eyeLook,
            offsetXpx = offsetXpx,
            offsetYpx = offsetYpx
        ),
        durationMs = durationMs
    )

    val REUNION_JOY: BehaviorDefinition = BehaviorDefinition(
        id = "reunion_joy",
        category = BehaviorCategory.REUNION,
        targetState = PetState.REUNION_JOY,
        minDurationMs = 4_600L,
        maxDurationMs = 5_000L,
        cooldownMs = 0L,
        weight = 1.0,
        frameIntervalMs = 200L,
        loopKeyframes = false,
        zoneMotion = ZoneMotionMode.NEXT_TO_CAMERA,
        keyframes = listOf(
            kf(PetPose.CURLED_UP, PetEmotion.SLEEPY, durationMs = 650L),
            kf(PetPose.IDLE_SQUISH, PetEmotion.SHOCKED, emote = PetEmote.EXCLAMATION, durationMs = 650L),
            kf(PetPose.HOP_STRETCH, PetEmotion.HEART_EYES, emote = PetEmote.HEART, offsetYpx = -2, durationMs = 550L),
            kf(PetPose.WAVE_BOTH, PetEmotion.BLUSH, prop = PetProp.HEART, emote = PetEmote.HEART, durationMs = 1_500L),
            kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.HEART, emote = PetEmote.HEART, durationMs = 450L),
            kf(PetPose.WAVE_BOTH, PetEmotion.HAPPY, emote = PetEmote.HEART, durationMs = 1_000L)
        )
    )

    private fun giftBehavior(
        id: String,
        giftProp: PetProp,
        highlightEmotion: PetEmotion,
        bubbleEmote: PetEmote
    ): BehaviorDefinition = BehaviorDefinition(
        id = id,
        category = BehaviorCategory.DAILY_GIFT,
        targetState = PetState.DAILY_GIFT,
        minDurationMs = 6_400L,
        maxDurationMs = 6_800L,
        cooldownMs = 12L * 60L * 60L * 1000L,
        weight = 1.0,
        frameIntervalMs = 220L,
        loopKeyframes = false,
        zoneMotion = ZoneMotionMode.CENTER_OF_ZONE,
        keyframes = listOf(
            kf(PetPose.IDLE_SQUISH, PetEmotion.EXCITED, prop = giftProp, emote = bubbleEmote, durationMs = 450L),
            kf(PetPose.HOLD_UP_GIFT, highlightEmotion, prop = giftProp, emote = bubbleEmote, durationMs = 1_750L),
            kf(PetPose.HOLD_UP_GIFT, PetEmotion.BLUSH, prop = giftProp, emote = bubbleEmote, durationMs = 1_650L),
            kf(PetPose.HOLD_UP_GIFT, PetEmotion.HAPPY, prop = giftProp, emote = bubbleEmote, durationMs = 1_750L),
            kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.NONE, durationMs = 900L)
        )
    )

    val DAILY_GIFTS: List<BehaviorDefinition> = listOf(
        giftBehavior("gift_flower", PetProp.GIFT_FLOWER, PetEmotion.HEART_EYES, PetEmote.HEART),
        giftBehavior("gift_blue_stone", PetProp.GIFT_BLUE_STONE, PetEmotion.STAR_EYES, PetEmote.STAR),
        giftBehavior("gift_paper_boat", PetProp.GIFT_PAPER_BOAT, PetEmotion.HEART_EYES, PetEmote.HEART),
        giftBehavior("gift_clover", PetProp.GIFT_CLOVER, PetEmotion.STAR_EYES, PetEmote.STAR),
        giftBehavior("gift_gold_star", PetProp.GIFT_GOLD_STAR, PetEmotion.STAR_EYES, PetEmote.STAR)
    )

    val CLUMSY_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "lr_cooking_clumsy",
            category = BehaviorCategory.LIVING_ROOM_CHILL,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 7_500L,
            maxDurationMs = 8_500L,
            cooldownMs = 45_000L,
            weight = 0.0, // Substituted at ~11% chance when lr_cooking is chosen
            frameIntervalMs = 200L,
            loopKeyframes = false,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, prop = PetProp.CHEF_PAN_DOWN, durationMs = 900L),
                kf(PetPose.HOP_STRETCH, PetEmotion.EXCITED, prop = PetProp.CHEF_PAN_FLIP, durationMs = 600L),
                kf(PetPose.IDLE, PetEmotion.SHOCKED, prop = PetProp.PANCAKE_ON_HEAD, emote = PetEmote.EXCLAMATION, durationMs = 1_400L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.EXHAUSTED, prop = PetProp.PANCAKE_ON_HEAD, offsetXpx = -1, durationMs = 260L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.EXHAUSTED, prop = PetProp.PANCAKE_ON_HEAD, offsetXpx = 1, durationMs = 260L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.BLUSH, prop = PetProp.NONE, emote = PetEmote.HEART, durationMs = 1_800L),
                kf(PetPose.WAVE_BOTH, PetEmotion.HAPPY, durationMs = 2_400L)
            )
        ),
        BehaviorDefinition(
            id = "lr_skateboard_clumsy",
            category = BehaviorCategory.LIVING_ROOM_SPORT,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 9_000L,
            maxDurationMs = 11_000L,
            cooldownMs = 45_000L,
            weight = 0.0, // Substituted at ~11% chance when lr_skateboard is chosen
            frameIntervalMs = 180L,
            loopKeyframes = false,
            zoneMotion = ZoneMotionMode.PATROL_HORIZONTAL,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.COOL, prop = PetProp.SKATEBOARD, durationMs = 1_400L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.SKATEBOARD, durationMs = 1_400L),
                kf(PetPose.IDLE, PetEmotion.COOL, prop = PetProp.SKATEBOARD, durationMs = 1_400L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.SKATEBOARD, durationMs = 1_400L),
                kf(PetPose.SIT_BUMP, PetEmotion.EXHAUSTED, prop = PetProp.SKATEBOARD_FLIPPED, emote = PetEmote.EXCLAMATION, durationMs = 1_100L),
                kf(PetPose.WAVE_BOTH, PetEmotion.BLUSH, prop = PetProp.SKATEBOARD, emote = PetEmote.HEART, durationMs = 2_300L)
            )
        ),
        BehaviorDefinition(
            id = "lr_ball_kick_clumsy",
            category = BehaviorCategory.LIVING_ROOM_PLAY,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 6_400L,
            maxDurationMs = 7_400L,
            cooldownMs = 45_000L,
            weight = 0.0, // Substituted at ~11% chance when lr_ball_kick_camera is chosen
            frameIntervalMs = 200L,
            loopKeyframes = false,
            requiresCameraCutout = true,
            zoneMotion = ZoneMotionMode.NEXT_TO_CAMERA,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, prop = PetProp.MINI_BALL_NEAR, durationMs = 800L),
                kf(PetPose.WALK_A, PetEmotion.EXCITED, prop = PetProp.MINI_BALL_FAR, durationMs = 700L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.SHOCKED, prop = PetProp.MINI_BALL_BONK, emote = PetEmote.QUESTION, durationMs = 1_300L),
                kf(PetPose.IDLE, PetEmotion.BLUSH, prop = PetProp.MINI_BALL_NEAR, durationMs = 2_000L),
                kf(PetPose.WAVE_BOTH, PetEmotion.HAPPY, prop = PetProp.MINI_BALL_NEAR, durationMs = 1_800L)
            )
        ),
        BehaviorDefinition(
            id = "idle_ladybug_encounter",
            category = BehaviorCategory.LIVING_ROOM_PLAY,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 7_500L,
            maxDurationMs = 9_500L,
            cooldownMs = 45_000L,
            weight = 0.95,
            frameIntervalMs = 200L,
            loopKeyframes = false,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.6, DailyMood.RELAXED to 1.3),
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.CURIOUS, eyeLook = EyeLookDirection.DOWN, durationMs = 1_800L),
                kf(PetPose.KNOCK_GLASS, PetEmotion.ATTENTIVE, prop = PetProp.LADYBUG_NEAR, durationMs = 1_100L),
                kf(PetPose.IDLE, PetEmotion.SHOCKED, prop = PetProp.LADYBUG_HOP, emote = PetEmote.EXCLAMATION, durationMs = 1_100L),
                kf(PetPose.IDLE, PetEmotion.CURIOUS, emote = PetEmote.QUESTION, eyeLook = EyeLookDirection.RIGHT, durationMs = 2_000L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, durationMs = 1_800L)
            )
        )
    )

    val ALL: List<BehaviorDefinition> = listOf(REUNION_JOY) + DAILY_GIFTS + CLUMSY_VARIANTS

    const val CLUMSY_CHANCE = 0.11

    fun clumsySubstituteId(normalBehaviorId: String): String? = when (normalBehaviorId) {
        "lr_cooking" -> "lr_cooking_clumsy"
        "lr_skateboard" -> "lr_skateboard_clumsy"
        "lr_ball_kick_camera" -> "lr_ball_kick_clumsy"
        else -> null
    }
}
