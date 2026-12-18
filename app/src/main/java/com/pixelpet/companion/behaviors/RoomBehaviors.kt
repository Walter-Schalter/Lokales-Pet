package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.BehaviorCategory
import com.pixelpet.companion.engine.BehaviorRooms
import com.pixelpet.companion.engine.PetAppearance
import com.pixelpet.companion.engine.PetEmote
import com.pixelpet.companion.engine.PetEmotion
import com.pixelpet.companion.engine.PetPose
import com.pixelpet.companion.engine.PetProp
import com.pixelpet.companion.engine.PetState

/**
 * Point 7 "Räume": room-only idle activities at a piece of furniture (the engine walks the pet there).
 * They are in the normal idle pool but [BehaviorRooms] only allows them in their room.
 */
object RoomBehaviors {

    const val BATH_FOAM = BehaviorRooms.ROOM_BATH_FOAM
    const val KITCHEN_FRIDGE = BehaviorRooms.ROOM_KITCHEN_FRIDGE
    const val BALCONY_DECKCHAIR = BehaviorRooms.ROOM_BALCONY_DECKCHAIR
    /** Started by id when the pet comes into the room through the room door (never picked at random). */
    const val ROOM_ARRIVE_LOOK = "room_arrive_look"

    private fun kf(pose: PetPose, emotion: PetEmotion, emote: PetEmote = PetEmote.NONE, prop: PetProp = PetProp.NONE, durationMs: Long) =
        BehaviorKeyframe(appearance = PetAppearance(pose = pose, emotion = emotion, emote = emote, prop = prop), durationMs = durationMs)

    val ALL: List<BehaviorDefinition> = listOf(
        // Rare foam bath in the tub (overlay adds foam + soap bubbles).
        BehaviorDefinition(
            id = BATH_FOAM,
            category = BehaviorCategory.LIVING_ROOM_CHILL,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 9_000L,
            maxDurationMs = 13_000L,
            cooldownMs = 45L * 60_000L,
            weight = 0.5,
            frameIntervalMs = 300L,
            keyframes = listOf(
                kf(PetPose.SIT, PetEmotion.RELAXED_CLOSED, durationMs = 1_600L),
                kf(PetPose.SIT_DANGLE, PetEmotion.HAPPY, emote = PetEmote.MUSIC_NOTE, durationMs = 1_400L),
                kf(PetPose.SIT, PetEmotion.SINGING, emote = PetEmote.MUSIC_NOTE, durationMs = 1_300L),
                kf(PetPose.SIT, PetEmotion.RELAXED_CLOSED, durationMs = 1_500L)
            )
        ),
        // Opens the fridge, looks in, takes a snack (overlay shows the open fridge).
        BehaviorDefinition(
            id = KITCHEN_FRIDGE,
            category = BehaviorCategory.LIVING_ROOM_CHILL,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 5_600L,
            maxDurationMs = 5_600L,
            cooldownMs = 20L * 60_000L,
            frameIntervalMs = 220L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, emote = PetEmote.QUESTION, durationMs = 1_400L),
                kf(PetPose.HOP_STRETCH, PetEmotion.EXCITED, emote = PetEmote.EXCLAMATION, durationMs = 600L),
                kf(PetPose.EATING, PetEmotion.HAPPY, durationMs = 2_200L),
                kf(PetPose.IDLE, PetEmotion.BLUSH, emote = PetEmote.HEART, durationMs = 1_400L)
            )
        ),
        // Balcony: lounges on the deckchair with sunglasses.
        BehaviorDefinition(
            id = BALCONY_DECKCHAIR,
            category = BehaviorCategory.LIVING_ROOM_CHILL,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 9_000L,
            maxDurationMs = 14_000L,
            cooldownMs = 20L * 60_000L,
            frameIntervalMs = 320L,
            keyframes = listOf(
                kf(PetPose.SIT_DANGLE, PetEmotion.COOL, prop = PetProp.SUNGLASSES, durationMs = 1_800L),
                kf(PetPose.SIT, PetEmotion.RELAXED_CLOSED, prop = PetProp.SUNGLASSES, durationMs = 1_600L),
                kf(PetPose.SIT_DANGLE, PetEmotion.HAPPY, prop = PetProp.SUNGLASSES, durationMs = 1_400L)
            )
        ),
        // Just came through the room door: a short look around the new room.
        BehaviorDefinition(
            id = ROOM_ARRIVE_LOOK,
            category = BehaviorCategory.ZONE_LIFE,
            targetState = PetState.MICRO_ACTIVITY,
            minDurationMs = 1_800L,
            maxDurationMs = 1_800L,
            cooldownMs = 0L,
            frameIntervalMs = 200L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, durationMs = 600L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, durationMs = 1_200L)
            )
        )
    )
}
