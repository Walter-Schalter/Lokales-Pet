package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.BehaviorCategory
import com.pixelpet.companion.engine.PetAppearance
import com.pixelpet.companion.engine.PetEmote
import com.pixelpet.companion.engine.PetEmotion
import com.pixelpet.companion.engine.PetPose
import com.pixelpet.companion.engine.PetProp
import com.pixelpet.companion.engine.PetState

/**
 * Point 5 "Alltag lernen": started by id from the engine once [com.pixelpet.companion.engine.DailyRoutine]
 * knows the user's usual times. Never picked at random (category ZONE_LIFE).
 */
object RoutineBehaviors {

    const val MORNING_WAITING = "routine_morning_waiting"
    const val EVENING_YAWN = "routine_evening_yawn"

    private fun kf(
        pose: PetPose,
        emotion: PetEmotion,
        emote: PetEmote = PetEmote.NONE,
        prop: PetProp = PetProp.NONE,
        durationMs: Long
    ): BehaviorKeyframe = BehaviorKeyframe(
        appearance = PetAppearance(pose = pose, emotion = emotion, emote = emote, prop = prop),
        durationMs = durationMs
    )

    val ALL: List<BehaviorDefinition> = listOf(
        // Usual wake-up time: it has been sitting at the door already, perks up and waves "da bist du ja".
        BehaviorDefinition(
            id = MORNING_WAITING,
            category = BehaviorCategory.ZONE_LIFE,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 5_200L,
            maxDurationMs = 5_200L,
            cooldownMs = 0L,
            frameIntervalMs = 220L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.SIT, PetEmotion.ATTENTIVE, emote = PetEmote.DOTS, durationMs = 1_300L),
                kf(PetPose.SIT, PetEmotion.SHOCKED, emote = PetEmote.EXCLAMATION, durationMs = 450L),
                kf(PetPose.HOP_STRETCH, PetEmotion.EXCITED, durationMs = 450L),
                kf(PetPose.WAVE_BOTH, PetEmotion.GREETING, emote = PetEmote.HEART, durationMs = 1_600L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.COFFEE_CUP, durationMs = 1_400L)
            )
        ),
        // Shortly before the usual "Handy weg" time: a big, slow yawn and a sleepy rub.
        BehaviorDefinition(
            id = EVENING_YAWN,
            category = BehaviorCategory.ZONE_LIFE,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 4_800L,
            maxDurationMs = 4_800L,
            cooldownMs = 0L,
            frameIntervalMs = 240L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.SLEEPY, durationMs = 900L),
                kf(PetPose.STRETCH, PetEmotion.YAWN, durationMs = 1_400L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.SLEEPY, durationMs = 600L),
                kf(PetPose.SIT, PetEmotion.RELAXED_CLOSED, emote = PetEmote.ZZZ, durationMs = 1_900L)
            )
        )
    )
}
