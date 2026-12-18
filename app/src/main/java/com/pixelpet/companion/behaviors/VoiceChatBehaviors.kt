package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.BehaviorCategory
import com.pixelpet.companion.engine.PetAppearance
import com.pixelpet.companion.engine.PetEmote
import com.pixelpet.companion.engine.PetEmotion
import com.pixelpet.companion.engine.PetPose
import com.pixelpet.companion.engine.PetProp
import com.pixelpet.companion.engine.PetState

/**
 * Dec. 2026 „Du hast Vorrang“: while the user records a voice message (or talks to the phone) the pet talks along –
 * mouth open and shut, little speech bubbles, nods, sometimes it grabs a tiny mic. It runs as a reaction for as long
 * as the microphone is in use and is restarted with the other variant if the recording goes on.
 */
object VoiceChatBehaviors {

    const val TALK_ALONG = "voice_talk_along"
    const val LISTEN_NOD = "voice_listen_nod"
    const val TINY_MIC = "voice_tiny_mic"

    val IDS: Set<String> = setOf(TALK_ALONG, LISTEN_NOD, TINY_MIC)

    private fun kf(pose: PetPose, emotion: PetEmotion, emote: PetEmote = PetEmote.NONE, prop: PetProp = PetProp.NONE, ms: Long) =
        BehaviorKeyframe(appearance = PetAppearance(pose = pose, emotion = emotion, emote = emote, prop = prop), durationMs = ms)

    private fun def(id: String, frames: List<BehaviorKeyframe>) = BehaviorDefinition(
        id = id,
        category = BehaviorCategory.ZONE_LIFE, // started by id only, never at random
        targetState = PetState.APP_CONTEXT_REACT,
        minDurationMs = 9_000L,
        maxDurationMs = 14_000L,
        cooldownMs = 0L,
        weight = 1.0,
        frameIntervalMs = 160L,
        keyframes = frames
    )

    val ALL: List<BehaviorDefinition> = listOf(
        def(
            TALK_ALONG,
            listOf(
                kf(PetPose.IDLE, PetEmotion.SINGING, PetEmote.DOTS, ms = 260L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, PetEmote.DOTS, ms = 200L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.SINGING, ms = 240L),
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, ms = 300L),
                kf(PetPose.WAVE_BOTH, PetEmotion.EXCITED, PetEmote.EXCLAMATION, ms = 380L),
                kf(PetPose.IDLE, PetEmotion.SINGING, ms = 220L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, ms = 260L),
            )
        ),
        def(
            LISTEN_NOD,
            listOf(
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, ms = 500L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, ms = 260L),
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, ms = 420L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, ms = 260L),
                kf(PetPose.IDLE, PetEmotion.CURIOUS, PetEmote.QUESTION, ms = 600L),
                kf(PetPose.IDLE, PetEmotion.SINGING, PetEmote.DOTS, ms = 280L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, PetEmote.HEART, ms = 520L),
            )
        ),
        def(
            TINY_MIC,
            listOf(
                kf(PetPose.IDLE, PetEmotion.SINGING, prop = PetProp.MICROPHONE, ms = 280L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.MICROPHONE, ms = 220L),
                kf(PetPose.IDLE, PetEmotion.SINGING, PetEmote.DOTS, prop = PetProp.MICROPHONE, ms = 300L),
                kf(PetPose.HOP_STRETCH, PetEmotion.EXCITED, prop = PetProp.MICROPHONE, ms = 320L),
            )
        ),
    )
}
