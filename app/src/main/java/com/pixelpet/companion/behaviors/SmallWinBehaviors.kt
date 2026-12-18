package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.BehaviorCategory
import com.pixelpet.companion.engine.PetAppearance
import com.pixelpet.companion.engine.PetEmote
import com.pixelpet.companion.engine.PetEmotion
import com.pixelpet.companion.engine.PetPose
import com.pixelpet.companion.engine.PetState
import com.pixelpet.companion.engine.SmallWin

/**
 * Point 6 "Kleine Erfolge mitfeiern": a short happy jump, no points, no reward system.
 * Started by id from the engine (category ZONE_LIFE = never picked at random).
 */
object SmallWinBehaviors {

    const val ALARM_UP = "win_alarm_up"
    const val BREAK_TAKEN = "win_break_taken"

    fun idFor(win: SmallWin): String = when (win) {
        SmallWin.ALARM_UP_RIGHT_AWAY -> ALARM_UP
        SmallWin.BREAK_AFTER_LONG_SCROLL -> BREAK_TAKEN
    }

    private fun kf(pose: PetPose, emotion: PetEmotion, emote: PetEmote = PetEmote.NONE, durationMs: Long) =
        BehaviorKeyframe(appearance = PetAppearance(pose = pose, emotion = emotion, emote = emote), durationMs = durationMs)

    val ALL: List<BehaviorDefinition> = listOf(
        // Up without snoozing: two little hops and a star.
        BehaviorDefinition(
            id = ALARM_UP,
            category = BehaviorCategory.ZONE_LIFE,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 2_800L,
            maxDurationMs = 2_800L,
            cooldownMs = 0L,
            frameIntervalMs = 160L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.EXCITED, durationMs = 300L),
                kf(PetPose.HOP_STRETCH, PetEmotion.BIG_GRIN, emote = PetEmote.STAR, durationMs = 450L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, durationMs = 250L),
                kf(PetPose.HOP_STRETCH, PetEmotion.BIG_GRIN, emote = PetEmote.STAR, durationMs = 450L),
                kf(PetPose.WAVE_BOTH, PetEmotion.HAPPY, durationMs = 1_350L)
            )
        ),
        // Back after putting the phone away following a long scroll: a happy jump and a heart.
        BehaviorDefinition(
            id = BREAK_TAKEN,
            category = BehaviorCategory.ZONE_LIFE,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 2_600L,
            maxDurationMs = 2_600L,
            cooldownMs = 0L,
            frameIntervalMs = 160L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, durationMs = 400L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.EXCITED, durationMs = 250L),
                kf(PetPose.HOP_STRETCH, PetEmotion.BIG_GRIN, emote = PetEmote.HEART, durationMs = 550L),
                kf(PetPose.IDLE, PetEmotion.BLUSH, emote = PetEmote.HEART, durationMs = 1_400L)
            )
        )
    )
}
