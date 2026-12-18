package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.BehaviorCategory
import com.pixelpet.companion.engine.PetAppearance
import com.pixelpet.companion.engine.PetEmote
import com.pixelpet.companion.engine.PetEmotion
import com.pixelpet.companion.engine.PetPose
import com.pixelpet.companion.engine.PetState

/**
 * Two-zone life (home left of the camera, lookout right of it). Never picked at random: the engine
 * starts these by id when the pet arrives at the lookout, at the full hour, or when a notification
 * icon appears at home. Direction comes from the engine (facing the icons / the clock).
 */
object ZoneBehaviors {

    const val LOOKOUT_SIT = "zone_lookout_sit"
    const val CLOCK_CHECK = "zone_clock_check"
    const val ICON_POKE = "zone_icon_poke"
    const val ICON_SIT_BESIDE = "zone_icon_sit_beside"

    private fun kf(
        pose: PetPose,
        emotion: PetEmotion,
        emote: PetEmote = PetEmote.NONE,
        durationMs: Long = 240L
    ): BehaviorKeyframe = BehaviorKeyframe(
        appearance = PetAppearance(pose = pose, emotion = emotion, emote = emote),
        durationMs = durationMs
    )

    val ALL: List<BehaviorDefinition> = listOf(
        // Short stay at the lookout: sits, dangles its legs, looks around.
        BehaviorDefinition(
            id = LOOKOUT_SIT,
            category = BehaviorCategory.ZONE_LIFE,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 9_000L,
            maxDurationMs = 14_000L,
            cooldownMs = 0L,
            frameIntervalMs = 320L,
            keyframes = listOf(
                kf(PetPose.SIT, PetEmotion.ATTENTIVE, durationMs = 1_600L),
                kf(PetPose.SIT_DANGLE, PetEmotion.HAPPY, durationMs = 1_200L),
                kf(PetPose.SIT_DANGLE, PetEmotion.RELAXED_CLOSED, durationMs = 1_400L),
                kf(PetPose.SIT, PetEmotion.CURIOUS, durationMs = 1_100L)
            )
        ),
        // Full hour: looks over to the clock, startles a little, waves.
        BehaviorDefinition(
            id = CLOCK_CHECK,
            category = BehaviorCategory.ZONE_LIFE,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 4_400L,
            maxDurationMs = 4_400L,
            cooldownMs = 0L,
            frameIntervalMs = 200L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, emote = PetEmote.QUESTION, durationMs = 900L),
                kf(PetPose.HOP_STRETCH, PetEmotion.SHOCKED, emote = PetEmote.EXCLAMATION, durationMs = 500L),
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, durationMs = 1_100L),
                kf(PetPose.WAVE_BOTH, PetEmotion.HAPPY, emote = PetEmote.STAR, durationMs = 1_900L)
            )
        ),
        // A new notification icon at home: walks over and pokes it.
        BehaviorDefinition(
            id = ICON_POKE,
            category = BehaviorCategory.ZONE_LIFE,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 3_800L,
            maxDurationMs = 3_800L,
            cooldownMs = 0L,
            frameIntervalMs = 180L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, emote = PetEmote.QUESTION, durationMs = 800L),
                kf(PetPose.KNOCK_GLASS, PetEmotion.CURIOUS, durationMs = 350L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, durationMs = 350L),
                kf(PetPose.KNOCK_GLASS, PetEmotion.CURIOUS, durationMs = 350L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, emote = PetEmote.EXCLAMATION, durationMs = 2_000L)
            )
        ),
        // Alternative: sits down next to the new icon for a moment, as if it were a guest.
        BehaviorDefinition(
            id = ICON_SIT_BESIDE,
            category = BehaviorCategory.ZONE_LIFE,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 5_000L,
            maxDurationMs = 6_500L,
            cooldownMs = 0L,
            frameIntervalMs = 300L,
            keyframes = listOf(
                kf(PetPose.SIT, PetEmotion.GREETING, emote = PetEmote.HEART, durationMs = 1_500L),
                kf(PetPose.SIT_DANGLE, PetEmotion.HAPPY, durationMs = 1_400L),
                kf(PetPose.SIT, PetEmotion.RELAXED_CLOSED, durationMs = 1_300L)
            )
        )
    )
}
