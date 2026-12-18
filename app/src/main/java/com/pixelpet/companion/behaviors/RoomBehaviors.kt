package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.BehaviorCategory
import com.pixelpet.companion.engine.BehaviorRooms
import com.pixelpet.companion.engine.DailyMood
import com.pixelpet.companion.engine.PetDirection
import com.pixelpet.companion.engine.PetAppearance
import com.pixelpet.companion.engine.PetEmote
import com.pixelpet.companion.engine.PetEmotion
import com.pixelpet.companion.engine.PetPose
import com.pixelpet.companion.engine.PetProp
import com.pixelpet.companion.engine.PetState
import com.pixelpet.companion.engine.TimeOfDaySlot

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

    private fun kf(
        pose: PetPose,
        emotion: PetEmotion,
        emote: PetEmote = PetEmote.NONE,
        prop: PetProp = PetProp.NONE,
        direction: PetDirection? = null,
        durationMs: Long
    ) = BehaviorKeyframe(
        appearance = PetAppearance(pose = pose, emotion = emotion, emote = emote, prop = prop),
        direction = direction,
        durationMs = durationMs
    )

    /** Dec. 2026 "Möbel benutzen": the pet uses its furniture often (high weight, short cooldowns). */
    private fun seatBehavior(
        id: String,
        minMs: Long,
        maxMs: Long,
        cooldownMin: Long,
        weight: Double,
        frameMs: Long,
        timeBoosts: Map<TimeOfDaySlot, Double> = emptyMap(),
        moodBoosts: Map<DailyMood, Double> = emptyMap(),
        keyframes: List<BehaviorKeyframe>
    ) = BehaviorDefinition(
        id = id,
        category = BehaviorCategory.LIVING_ROOM_CHILL,
        targetState = PetState.LIVING_ROOM_ACTIVITY,
        minDurationMs = minMs,
        maxDurationMs = maxMs,
        cooldownMs = cooldownMin * 60_000L,
        weight = weight,
        frameIntervalMs = frameMs,
        timeBoosts = timeBoosts,
        moodBoosts = moodBoosts,
        keyframes = keyframes
    )

    private val L = PetDirection.LEFT

    /** Sitting, lying, watching TV, cuddling in bed, soaking in the tub, eating at the table, lounging outside. */
    val SEAT_BEHAVIORS: List<BehaviorDefinition> = listOf(
        seatBehavior(
            BehaviorRooms.ROOM_SOFA_SIT, 10_000L, 18_000L, cooldownMin = 4, weight = 2.4, frameMs = 320L,
            moodBoosts = mapOf(DailyMood.RELAXED to 1.5),
            keyframes = listOf(
                kf(PetPose.SIT, PetEmotion.HAPPY, durationMs = 1_800L),
                kf(PetPose.SIT_DANGLE, PetEmotion.RELAXED_CLOSED, durationMs = 1_600L),
                kf(PetPose.SIT, PetEmotion.NEUTRAL, durationMs = 1_400L),
                kf(PetPose.SIT_DANGLE, PetEmotion.HAPPY, durationMs = 1_200L)
            )
        ),
        seatBehavior(
            BehaviorRooms.ROOM_SOFA_LIE, 12_000L, 20_000L, cooldownMin = 6, weight = 2.0, frameMs = 380L,
            timeBoosts = mapOf(TimeOfDaySlot.MIDDAY to 1.4, TimeOfDaySlot.EVENING to 1.3),
            moodBoosts = mapOf(DailyMood.SLEEPY to 1.8, DailyMood.RELAXED to 1.4),
            keyframes = listOf(
                kf(PetPose.LYING_BELLY, PetEmotion.RELAXED_CLOSED, durationMs = 2_000L),
                kf(PetPose.LYING_BELLY_KICK, PetEmotion.HAPPY, durationMs = 1_200L),
                kf(PetPose.LYING_BELLY, PetEmotion.HAPPY, durationMs = 1_400L),
                kf(PetPose.CURLED_UP, PetEmotion.RELAXED_CLOSED, durationMs = 2_200L)
            )
        ),
        seatBehavior(
            BehaviorRooms.ROOM_SOFA_TV, 14_000L, 24_000L, cooldownMin = 5, weight = 2.6, frameMs = 300L,
            timeBoosts = mapOf(TimeOfDaySlot.EVENING to 2.0, TimeOfDaySlot.NIGHT to 1.4),
            moodBoosts = mapOf(DailyMood.RELAXED to 1.6, DailyMood.SLEEPY to 1.3),
            keyframes = listOf(
                kf(PetPose.SIT, PetEmotion.CURIOUS, direction = L, durationMs = 1_800L),
                kf(PetPose.SIT, PetEmotion.HAPPY, direction = L, durationMs = 1_400L),
                kf(PetPose.SIT_DANGLE, PetEmotion.BIG_GRIN, direction = L, durationMs = 1_000L),
                kf(PetPose.SIT, PetEmotion.SHOCKED, emote = PetEmote.EXCLAMATION, direction = L, durationMs = 700L),
                kf(PetPose.SIT, PetEmotion.RELAXED_CLOSED, direction = L, durationMs = 1_600L)
            )
        ),
        seatBehavior(
            BehaviorRooms.ROOM_BED_CUDDLE, 12_000L, 20_000L, cooldownMin = 6, weight = 2.4, frameMs = 400L,
            timeBoosts = mapOf(TimeOfDaySlot.EVENING to 1.6, TimeOfDaySlot.MORNING to 1.3),
            moodBoosts = mapOf(DailyMood.SLEEPY to 2.0),
            keyframes = listOf(
                kf(PetPose.CURLED_UP, PetEmotion.RELAXED_CLOSED, direction = L, durationMs = 2_200L),
                kf(PetPose.LYING_BELLY, PetEmotion.BLUSH, emote = PetEmote.HEART, direction = L, durationMs = 1_600L),
                kf(PetPose.LYING_BELLY_KICK, PetEmotion.HAPPY, direction = L, durationMs = 1_200L),
                kf(PetPose.CURLED_UP, PetEmotion.SLEEPY, direction = L, durationMs = 2_000L)
            )
        ),
        seatBehavior(
            BehaviorRooms.ROOM_TUB_SOAK, 10_000L, 16_000L, cooldownMin = 8, weight = 1.8, frameMs = 340L,
            timeBoosts = mapOf(TimeOfDaySlot.EVENING to 1.5),
            keyframes = listOf(
                kf(PetPose.SIT, PetEmotion.RELAXED_CLOSED, durationMs = 1_800L),
                kf(PetPose.SIT, PetEmotion.SINGING, emote = PetEmote.MUSIC_NOTE, durationMs = 1_400L),
                kf(PetPose.SIT_DANGLE, PetEmotion.HAPPY, durationMs = 1_200L),
                kf(PetPose.SIT, PetEmotion.RELAXED_CLOSED, durationMs = 1_600L)
            )
        ),
        seatBehavior(
            BehaviorRooms.ROOM_TABLE_SIT, 9_000L, 15_000L, cooldownMin = 6, weight = 2.0, frameMs = 300L,
            timeBoosts = mapOf(TimeOfDaySlot.MORNING to 1.6, TimeOfDaySlot.MIDDAY to 1.6),
            keyframes = listOf(
                kf(PetPose.SIT, PetEmotion.HAPPY, direction = L, durationMs = 1_400L),
                kf(PetPose.DRINKING, PetEmotion.RELAXED_CLOSED, direction = L, durationMs = 1_800L),
                kf(PetPose.SIT, PetEmotion.NEUTRAL, direction = L, durationMs = 1_200L),
                kf(PetPose.EATING, PetEmotion.HAPPY, direction = L, durationMs = 1_600L)
            )
        ),
        seatBehavior(
            BehaviorRooms.ROOM_DECKCHAIR_LIE, 12_000L, 20_000L, cooldownMin = 6, weight = 2.2, frameMs = 380L,
            timeBoosts = mapOf(TimeOfDaySlot.DAYTIME to 1.4, TimeOfDaySlot.MIDDAY to 1.4),
            keyframes = listOf(
                kf(PetPose.LYING_BELLY, PetEmotion.RELAXED_CLOSED, durationMs = 2_200L),
                kf(PetPose.LYING_BELLY_KICK, PetEmotion.HAPPY, durationMs = 1_200L),
                kf(PetPose.LYING_BELLY, PetEmotion.COOL, durationMs = 1_800L)
            )
        ),
    )

    val ALL: List<BehaviorDefinition> get() = BASE + SEAT_BEHAVIORS

    private val BASE: List<BehaviorDefinition> = listOf(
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
