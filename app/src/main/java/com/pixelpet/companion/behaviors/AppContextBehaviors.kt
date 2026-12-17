package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.BehaviorCategory
import com.pixelpet.companion.engine.EyeLookDirection
import com.pixelpet.companion.engine.PetAppearance
import com.pixelpet.companion.engine.PetDirection
import com.pixelpet.companion.engine.PetEmote
import com.pixelpet.companion.engine.PetEmotion
import com.pixelpet.companion.engine.PetPose
import com.pixelpet.companion.engine.PetProp
import com.pixelpet.companion.engine.PetState
import com.pixelpet.companion.engine.ZoneMotionMode

/**
 * Contextual reactions for Maps/Navigation, Settings, Shopping/Banking, Calendar/Clock, Fitness, and Messenger apps.
 */
object AppContextBehaviors {

    private fun kf(
        pose: PetPose,
        emotion: PetEmotion,
        prop: PetProp = PetProp.NONE,
        secondaryProp: PetProp = PetProp.NONE,
        eyeLook: EyeLookDirection = EyeLookDirection.CENTER,
        direction: PetDirection? = null,
        suppressOutfit: Boolean = false,
        emote: PetEmote = PetEmote.NONE,
        offsetYpx: Int = 0,
        durationMs: Long = 320L
    ): BehaviorKeyframe = BehaviorKeyframe(
        appearance = PetAppearance(
            pose = pose,
            emotion = emotion,
            prop = prop,
            secondaryProp = secondaryProp,
            eyeLook = eyeLook,
            suppressOutfit = suppressOutfit,
            emote = emote,
            offsetYpx = offsetYpx
        ),
        direction = direction,
        durationMs = durationMs
    )

    val MAPS_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "app_maps_fold_map",
            category = BehaviorCategory.APP_MAPS,
            targetState = PetState.APP_CONTEXT_REACT,
            minDurationMs = 4_200L,
            maxDurationMs = 5_500L,
            cooldownMs = 25_000L,
            weight = 1.2,
            frameIntervalMs = 260L,
            keyframes = listOf(
                kf(PetPose.READ, PetEmotion.CURIOUS, prop = PetProp.MAP_FOLDED, direction = PetDirection.LEFT, durationMs = 600L),
                kf(PetPose.READ, PetEmotion.ATTENTIVE, prop = PetProp.MAP_FOLDED, direction = PetDirection.RIGHT, durationMs = 600L)
            )
        ),
        BehaviorDefinition(
            id = "app_maps_compass",
            category = BehaviorCategory.APP_MAPS,
            targetState = PetState.APP_CONTEXT_REACT,
            minDurationMs = 4_000L,
            maxDurationMs = 5_200L,
            cooldownMs = 25_000L,
            weight = 1.1,
            frameIntervalMs = 250L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, prop = PetProp.COMPASS, secondaryProp = PetProp.QUESTION_MARK, direction = PetDirection.LEFT, durationMs = 550L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.COMPASS, direction = PetDirection.RIGHT, durationMs = 550L)
            )
        ),
        BehaviorDefinition(
            id = "app_maps_explorer_hat",
            category = BehaviorCategory.APP_MAPS,
            targetState = PetState.APP_CONTEXT_REACT,
            minDurationMs = 4_200L,
            maxDurationMs = 5_400L,
            cooldownMs = 25_000L,
            weight = 1.2,
            frameIntervalMs = 250L,
            suppressOutfit = true,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, prop = PetProp.EXPLORER_HAT, secondaryProp = PetProp.COMPASS, suppressOutfit = true, durationMs = 580L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.EXPLORER_HAT, secondaryProp = PetProp.MAP_FOLDED, suppressOutfit = true, durationMs = 580L)
            )
        )
    )

    val SETTINGS_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "app_settings_wrench",
            category = BehaviorCategory.APP_SETTINGS,
            targetState = PetState.APP_CONTEXT_REACT,
            minDurationMs = 4_200L,
            maxDurationMs = 5_800L,
            cooldownMs = 25_000L,
            weight = 1.2,
            frameIntervalMs = 210L,
            suppressOutfit = true,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, prop = PetProp.HARD_HAT, secondaryProp = PetProp.WRENCH, suppressOutfit = true, durationMs = 340L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.HARD_HAT, secondaryProp = PetProp.WRENCH, suppressOutfit = true, durationMs = 340L)
            )
        )
    )

    val SHOPPING_BANKING_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "app_shopping_wallet_fly",
            category = BehaviorCategory.APP_SHOPPING,
            targetState = PetState.APP_CONTEXT_REACT,
            minDurationMs = 4_000L,
            maxDurationMs = 5_200L,
            cooldownMs = 30_000L,
            weight = 1.2,
            frameIntervalMs = 220L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, prop = PetProp.EMPTY_WALLET, durationMs = 480L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.SHOCKED, prop = PetProp.EMPTY_WALLET, secondaryProp = PetProp.TINY_FLY, durationMs = 560L),
                kf(PetPose.IDLE, PetEmotion.BLUSH, prop = PetProp.EMPTY_WALLET, durationMs = 480L)
            )
        )
    )

    val CLOCK_CALENDAR_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "app_clock_pocket_watch",
            category = BehaviorCategory.APP_CLOCK,
            targetState = PetState.APP_CONTEXT_REACT,
            minDurationMs = 3_800L,
            maxDurationMs = 5_000L,
            cooldownMs = 25_000L,
            weight = 1.2,
            frameIntervalMs = 220L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, prop = PetProp.POCKET_WATCH, durationMs = 460L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.POCKET_WATCH, durationMs = 460L)
            )
        )
    )

    val FITNESS_GYM_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "app_fitness_cheer",
            category = BehaviorCategory.APP_FITNESS,
            targetState = PetState.APP_CONTEXT_REACT,
            minDurationMs = 4_200L,
            maxDurationMs = 5_800L,
            cooldownMs = 25_000L,
            weight = 1.2,
            frameIntervalMs = 190L,
            quietFriendly = false,
            keyframes = listOf(
                kf(PetPose.JUMPING_JACK_A, PetEmotion.EXCITED, prop = PetProp.CHEER_FLAGS, durationMs = 300L),
                kf(PetPose.JUMPING_JACK_B, PetEmotion.BIG_GRIN, prop = PetProp.CHEER_FLAGS, durationMs = 300L)
            )
        ),
        BehaviorDefinition(
            id = "app_fitness_dumbbell",
            category = BehaviorCategory.APP_FITNESS,
            targetState = PetState.APP_CONTEXT_REACT,
            minDurationMs = 4_400L,
            maxDurationMs = 5_800L,
            cooldownMs = 25_000L,
            weight = 1.1,
            frameIntervalMs = 210L,
            quietFriendly = false,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, prop = PetProp.DUMBBELL, durationMs = 340L),
                kf(PetPose.CURL_DUMBBELL, PetEmotion.EXCITED, prop = PetProp.DUMBBELL, durationMs = 340L)
            )
        )
    )

    val MESSENGER_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "app_messenger_send_letter",
            category = BehaviorCategory.APP_MESSENGER,
            targetState = PetState.APP_CONTEXT_REACT,
            minDurationMs = 2_400L,
            maxDurationMs = 2_800L,
            cooldownMs = 5_000L,
            weight = 1.3,
            frameIntervalMs = 220L,
            loopKeyframes = false,
            zoneMotion = ZoneMotionMode.STATIONARY,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.ATTENTIVE, prop = PetProp.PAPER_LETTER_FOLD, durationMs = 520L),
                kf(PetPose.SELFIE_POSE, PetEmotion.HAPPY, prop = PetProp.PAPER_LETTER_SEND, emote = PetEmote.HEART, offsetYpx = -1, durationMs = 680L),
                kf(PetPose.IDLE, PetEmotion.BIG_GRIN, emote = PetEmote.HEART, durationMs = 1_200L)
            )
        ),
        BehaviorDefinition(
            id = "app_messenger_wait_reply",
            category = BehaviorCategory.APP_MESSENGER,
            targetState = PetState.APP_CONTEXT_REACT,
            minDurationMs = 8_500L,
            maxDurationMs = 12_500L,
            cooldownMs = 12_000L,
            weight = 1.1,
            frameIntervalMs = 450L,
            zoneMotion = ZoneMotionMode.STATIONARY,
            keyframes = listOf(
                kf(PetPose.SIT, PetEmotion.NEUTRAL, eyeLook = EyeLookDirection.DOWN, durationMs = 1_100L),
                kf(PetPose.LEAN_CAMERA, PetEmotion.CURIOUS, prop = PetProp.QUESTION_MARK, durationMs = 700L),
                kf(PetPose.SIT, PetEmotion.ATTENTIVE, durationMs = 950L)
            )
        )
    )

    val ALL: List<BehaviorDefinition> =
        MAPS_VARIANTS +
            SETTINGS_VARIANTS +
            SHOPPING_BANKING_VARIANTS +
            CLOCK_CALENDAR_VARIANTS +
            FITNESS_GYM_VARIANTS +
            MESSENGER_VARIANTS
}
