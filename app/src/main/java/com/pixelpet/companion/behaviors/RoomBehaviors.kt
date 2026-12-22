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
    const val LAMP_ADJUST = BehaviorRooms.ROOM_LAMP_ADJUST
    const val OVEN_ON = BehaviorRooms.ROOM_OVEN_ON
    const val OVEN_OFF = BehaviorRooms.ROOM_OVEN_OFF
    const val FRIDGE_CLOSE = BehaviorRooms.ROOM_FRIDGE_CLOSE
    const val TABLE_READ = BehaviorRooms.ROOM_TABLE_READ
    const val BALCONY_SMOKE = BehaviorRooms.ROOM_BALCONY_SMOKE
    const val NIGHT_LIGHT_ON = BehaviorRooms.ROOM_NIGHT_LIGHT
    const val TV_ZAP = BehaviorRooms.ROOM_TV_ZAP
    const val WARDROBE_TRY_ON = BehaviorRooms.ROOM_WARDROBE_TRY_ON
    const val TOWEL_DRY = BehaviorRooms.ROOM_TOWEL_DRY

    /**
     * Dec. 2026 „Möbel-Interaktionen“: when (ms after the behaviour started) the pet's hand reaches the switch, door or
     * knob – the engine changes the furniture state at that moment.
     */
    val SWITCH_AT_MS: Map<String, Long> = mapOf(
        LAMP_ADJUST to 700L,
        OVEN_ON to 1_300L,
        OVEN_OFF to 700L,
        FRIDGE_CLOSE to 700L,
        NIGHT_LIGHT_ON to 600L,
        KITCHEN_FRIDGE to 1_400L,
        TV_ZAP to 700L,
    )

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
        // Takes a book to the kitchen table and reads for a while.
        seatBehavior(
            BehaviorRooms.ROOM_TABLE_READ, 14_000L, 24_000L, cooldownMin = 8, weight = 1.8, frameMs = 420L,
            timeBoosts = mapOf(TimeOfDaySlot.MIDDAY to 1.3, TimeOfDaySlot.EVENING to 1.3),
            moodBoosts = mapOf(DailyMood.RELAXED to 1.4),
            keyframes = listOf(
                kf(PetPose.READ, PetEmotion.ATTENTIVE, prop = PetProp.BOOK, direction = L, durationMs = 2_400L),
                kf(PetPose.SIT, PetEmotion.RELAXED_CLOSED, prop = PetProp.BOOK, direction = L, durationMs = 1_600L),
                kf(PetPose.READ, PetEmotion.HAPPY, prop = PetProp.BOOK, direction = L, durationMs = 2_000L),
                kf(PetPose.READ, PetEmotion.ATTENTIVE, prop = PetProp.BOOK, direction = L, durationMs = 1_800L)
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

    val ALL: List<BehaviorDefinition> get() = BASE + SEAT_BEHAVIORS + INTERACTIONS

    /** A short one-off action in front of a piece of furniture (switch, knob, door). */
    private fun oneShot(
        id: String,
        cooldownMin: Long,
        weight: Double,
        timeBoosts: Map<TimeOfDaySlot, Double> = emptyMap(),
        keyframes: List<BehaviorKeyframe>
    ): BehaviorDefinition {
        val total = keyframes.sumOf { it.durationMs }
        return BehaviorDefinition(
            id = id,
            category = BehaviorCategory.LIVING_ROOM_CHILL,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = total,
            maxDurationMs = total,
            cooldownMs = cooldownMin * 60_000L,
            weight = weight,
            frameIntervalMs = 200L,
            loopKeyframes = false,
            timeBoosts = timeBoosts,
            keyframes = keyframes
        )
    }

    /** Dec. 2026 „Möbel-Interaktionen“: the pet switches lamps, the oven and the night light, closes the fridge … */
    val INTERACTIONS: List<BehaviorDefinition> = listOf(
        // Reaches up to the floor lamp and makes it dimmer or brighter.
        oneShot(
            LAMP_ADJUST, cooldownMin = 15, weight = 1.2,
            timeBoosts = mapOf(TimeOfDaySlot.EVENING to 1.6),
            keyframes = listOf(
                kf(PetPose.HOP_STRETCH, PetEmotion.CURIOUS, durationMs = 700L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, durationMs = 1_400L),
                kf(PetPose.IDLE, PetEmotion.BLUSH, durationMs = 900L)
            )
        ),
        // Turns the oven on: a small orange light glows inside until the food is done.
        oneShot(
            OVEN_ON, cooldownMin = 40, weight = 1.0,
            timeBoosts = mapOf(TimeOfDaySlot.MIDDAY to 1.5, TimeOfDaySlot.EVENING to 1.5),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, durationMs = 800L),
                kf(PetPose.HOP_STRETCH, PetEmotion.EXCITED, durationMs = 500L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, emote = PetEmote.HEART, durationMs = 1_500L)
            )
        ),
        // Ding! Takes the food out of the oven and has a bite.
        oneShot(
            OVEN_OFF, cooldownMin = 0, weight = 1.0,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.EXCITED, emote = PetEmote.EXCLAMATION, durationMs = 700L),
                kf(PetPose.HOLD_UP_GIFT, PetEmotion.HAPPY, durationMs = 1_400L),
                kf(PetPose.EATING, PetEmotion.HAPPY, durationMs = 1_800L),
                kf(PetPose.IDLE, PetEmotion.BLUSH, emote = PetEmote.HEART, durationMs = 900L)
            )
        ),
        // Goes back to the fridge it left open and pushes the door shut.
        oneShot(
            FRIDGE_CLOSE, cooldownMin = 0, weight = 1.0,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.SHY_AWAY, emote = PetEmote.QUESTION, durationMs = 700L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, durationMs = 900L)
            )
        ),
        // Evening: switches the night light on (orange, later at night red).
        oneShot(
            NIGHT_LIGHT_ON, cooldownMin = 20, weight = 3.0,
            keyframes = listOf(
                kf(PetPose.HOP_STRETCH, PetEmotion.CURIOUS, durationMs = 600L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, durationMs = 1_200L),
                kf(PetPose.IDLE, PetEmotion.BLUSH, durationMs = 800L)
            )
        ),
        // Audit 10: stands at the TV, switches it on and zaps until something nice is on.
        oneShot(
            TV_ZAP, cooldownMin = 12, weight = 1.8,
            timeBoosts = mapOf(TimeOfDaySlot.EVENING to 1.4),
            keyframes = listOf(
                kf(PetPose.HOP_STRETCH, PetEmotion.CURIOUS, direction = L, durationMs = 700L),
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, direction = L, durationMs = 1_700L),
                kf(PetPose.IDLE, PetEmotion.SLEEPY, emote = PetEmote.DOTS, direction = L, durationMs = 1_400L),
                kf(PetPose.HOP_STRETCH, PetEmotion.CURIOUS, direction = L, durationMs = 500L),
                kf(PetPose.IDLE, PetEmotion.CURIOUS, direction = L, durationMs = 1_500L),
                kf(PetPose.HOP_STRETCH, PetEmotion.CURIOUS, direction = L, durationMs = 500L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, emote = PetEmote.STAR, direction = L, durationMs = 2_200L)
            )
        ),
        // Rummages in the wardrobe, tries on a hat and goggles and puts everything back. The own outfit stays as it is.
        oneShot(
            WARDROBE_TRY_ON, cooldownMin = 12, weight = 2.0,
            keyframes = listOf(
                kf(PetPose.HOP_STRETCH, PetEmotion.CURIOUS, emote = PetEmote.QUESTION, direction = L, durationMs = 1_100L),
                kf(PetPose.IDLE, PetEmotion.CURIOUS, prop = PetProp.EXPLORER_HAT, durationMs = 1_900L),
                kf(PetPose.IDLE, PetEmotion.SHY_AWAY, prop = PetProp.EXPLORER_HAT, durationMs = 1_100L),
                kf(PetPose.HOP_STRETCH, PetEmotion.CURIOUS, direction = L, durationMs = 900L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.PILOT_GOGGLES, durationMs = 2_000L),
                kf(PetPose.HOP_STRETCH, PetEmotion.NEUTRAL, direction = L, durationMs = 700L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, durationMs = 1_200L)
            )
        ),
        // Takes a towel from the shelf and rubs itself dry (the blue scarf sprite is the towel).
        oneShot(
            TOWEL_DRY, cooldownMin = 12, weight = 2.0,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.NEUTRAL, prop = PetProp.SWEAT_DROP_A, direction = L, durationMs = 600L),
                kf(PetPose.HOP_STRETCH, PetEmotion.CURIOUS, prop = PetProp.SWEAT_DROP_B, direction = L, durationMs = 700L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.RELAXED_CLOSED, prop = PetProp.WEATHER_BLUE_SCARF, durationMs = 700L),
                kf(PetPose.SHY_COVER, PetEmotion.RELAXED_CLOSED, prop = PetProp.WEATHER_BLUE_SCARF, durationMs = 900L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.WEATHER_BLUE_SCARF, durationMs = 700L),
                kf(PetPose.SHY_COVER, PetEmotion.RELAXED_CLOSED, prop = PetProp.WEATHER_BLUE_SCARF, durationMs = 900L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.WEATHER_BLUE_SCARF, durationMs = 1_300L),
                kf(PetPose.IDLE, PetEmotion.BLUSH, emote = PetEmote.STAR, durationMs = 1_200L)
            )
        ),
        // Balcony: leans at the railing and smokes a cigarette.
        BehaviorDefinition(
            id = BALCONY_SMOKE,
            category = BehaviorCategory.LIVING_ROOM_CHILL,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 10_000L,
            maxDurationMs = 16_000L,
            cooldownMs = 30L * 60_000L,
            weight = 0.9,
            frameIntervalMs = 450L,
            timeBoosts = mapOf(TimeOfDaySlot.EVENING to 1.4),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.RELAXED_CLOSED, prop = PetProp.CIGARETTE_A, durationMs = 900L),
                kf(PetPose.IDLE, PetEmotion.NEUTRAL, prop = PetProp.CIGARETTE_B, durationMs = 900L),
                kf(PetPose.IDLE, PetEmotion.RELAXED_CLOSED, prop = PetProp.CIGARETTE_A, durationMs = 1_100L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.CIGARETTE_B, durationMs = 900L)
            )
        ),
    )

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
