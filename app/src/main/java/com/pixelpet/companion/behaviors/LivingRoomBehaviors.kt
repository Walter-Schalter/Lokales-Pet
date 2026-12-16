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
import com.pixelpet.companion.engine.TimeOfDaySlot
import com.pixelpet.companion.engine.ZoneMotionMode

/**
 * 16 status-bar living-room, fitness, and playful spatial activities using the free
 * horizontal zone between the camera cutout and the right status-bar icons.
 */
object LivingRoomBehaviors {

    private fun kf(
        pose: PetPose,
        emotion: PetEmotion,
        prop: PetProp = PetProp.NONE,
        secondaryProp: PetProp = PetProp.NONE,
        emote: PetEmote = PetEmote.NONE,
        eyeLook: EyeLookDirection = EyeLookDirection.CENTER,
        offsetXpx: Int = 0,
        offsetYpx: Int = 0,
        durationMs: Long = 220L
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

    val ALL: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "lr_pullups",
            category = BehaviorCategory.LIVING_ROOM_SPORT,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 7_500L,
            maxDurationMs = 11_000L,
            cooldownMs = 30_000L,
            weight = 1.0,
            frameIntervalMs = 200L,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            timeBoosts = mapOf(TimeOfDaySlot.MORNING to 1.5, TimeOfDaySlot.DAYTIME to 1.3, TimeOfDaySlot.NIGHT to 0.3),
            moodBoosts = mapOf(DailyMood.ACTIVE to 1.6),
            keyframes = listOf(
                kf(PetPose.HANG_CAMERA, PetEmotion.ATTENTIVE, prop = PetProp.PULLUP_BAR, offsetYpx = 1, durationMs = 360L),
                kf(PetPose.FLEX_MUSCLES, PetEmotion.HAPPY, prop = PetProp.PULLUP_BAR, offsetYpx = -1, durationMs = 340L),
                kf(PetPose.FLEX_MUSCLES, PetEmotion.EXCITED, prop = PetProp.PULLUP_BAR, emote = PetEmote.STAR, offsetYpx = -1, durationMs = 300L)
            )
        ),
        BehaviorDefinition(
            id = "lr_skateboard",
            category = BehaviorCategory.LIVING_ROOM_SPORT,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 9_000L,
            maxDurationMs = 14_000L,
            cooldownMs = 28_000L,
            weight = 1.1,
            frameIntervalMs = 180L,
            zoneMotion = ZoneMotionMode.PATROL_HORIZONTAL,
            timeBoosts = mapOf(TimeOfDaySlot.MORNING to 1.3, TimeOfDaySlot.DAYTIME to 1.5, TimeOfDaySlot.NIGHT to 0.25),
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.6, DailyMood.ACTIVE to 1.4),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.COOL, prop = PetProp.SKATEBOARD, durationMs = 320L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.SKATEBOARD, durationMs = 240L)
            )
        ),
        BehaviorDefinition(
            id = "lr_jogging",
            category = BehaviorCategory.LIVING_ROOM_SPORT,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 9_000L,
            maxDurationMs = 13_500L,
            cooldownMs = 26_000L,
            weight = 1.1,
            frameIntervalMs = 170L,
            zoneMotion = ZoneMotionMode.PATROL_HORIZONTAL,
            timeBoosts = mapOf(TimeOfDaySlot.MORNING to 1.6, TimeOfDaySlot.DAYTIME to 1.4, TimeOfDaySlot.NIGHT to 0.25),
            moodBoosts = mapOf(DailyMood.ACTIVE to 1.7),
            keyframes = listOf(
                kf(PetPose.WALK_A, PetEmotion.HAPPY, durationMs = 200L),
                kf(PetPose.WALK_B, PetEmotion.ATTENTIVE, durationMs = 200L),
                kf(PetPose.WALK_A, PetEmotion.HAPPY, durationMs = 200L),
                kf(PetPose.STRETCH, PetEmotion.RELAXED_CLOSED, prop = PetProp.SWEAT_DROP_A, durationMs = 520L)
            )
        ),
        BehaviorDefinition(
            id = "lr_jump_rope",
            category = BehaviorCategory.LIVING_ROOM_SPORT,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 7_500L,
            maxDurationMs = 11_000L,
            cooldownMs = 30_000L,
            weight = 1.0,
            frameIntervalMs = 170L,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            timeBoosts = mapOf(TimeOfDaySlot.MORNING to 1.4, TimeOfDaySlot.DAYTIME to 1.3, TimeOfDaySlot.NIGHT to 0.3),
            moodBoosts = mapOf(DailyMood.ACTIVE to 1.5, DailyMood.PLAYFUL to 1.4),
            keyframes = listOf(
                kf(PetPose.JUMPING_JACK_A, PetEmotion.HAPPY, prop = PetProp.JUMP_ROPE_UP, durationMs = 220L),
                kf(PetPose.JUMPING_JACK_B, PetEmotion.EXCITED, prop = PetProp.JUMP_ROPE_DOWN, offsetYpx = -1, durationMs = 220L)
            )
        ),
        BehaviorDefinition(
            id = "lr_armchair_tv",
            category = BehaviorCategory.LIVING_ROOM_CHILL,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 11_000L,
            maxDurationMs = 17_000L,
            cooldownMs = 32_000L,
            weight = 1.1,
            frameIntervalMs = 260L,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            timeBoosts = mapOf(TimeOfDaySlot.EVENING to 1.9, TimeOfDaySlot.NIGHT to 1.6),
            moodBoosts = mapOf(DailyMood.RELAXED to 1.7, DailyMood.SLEEPY to 1.3),
            keyframes = listOf(
                kf(PetPose.SIT, PetEmotion.RELAXED_CLOSED, prop = PetProp.ARMCHAIR_TV_A, emote = PetEmote.DOTS, durationMs = 650L),
                kf(PetPose.SIT, PetEmotion.HAPPY, prop = PetProp.ARMCHAIR_TV_B, durationMs = 550L)
            )
        ),
        BehaviorDefinition(
            id = "lr_hammock",
            category = BehaviorCategory.LIVING_ROOM_CHILL,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 11_000L,
            maxDurationMs = 18_000L,
            cooldownMs = 35_000L,
            weight = 1.1,
            frameIntervalMs = 280L,
            requiresCameraCutout = true,
            zoneMotion = ZoneMotionMode.NEXT_TO_CAMERA,
            timeBoosts = mapOf(TimeOfDaySlot.EVENING to 1.7, TimeOfDaySlot.NIGHT to 1.8),
            moodBoosts = mapOf(DailyMood.RELAXED to 1.8, DailyMood.SLEEPY to 1.5),
            keyframes = listOf(
                kf(PetPose.SIT, PetEmotion.RELAXED_CLOSED, prop = PetProp.HAMMOCK_A, emote = PetEmote.ZZZ, durationMs = 700L),
                kf(PetPose.SIT, PetEmotion.HAPPY, prop = PetProp.HAMMOCK_B, offsetYpx = -1, durationMs = 700L)
            )
        ),
        BehaviorDefinition(
            id = "lr_mini_desk",
            category = BehaviorCategory.LIVING_ROOM_CHILL,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 10_000L,
            maxDurationMs = 15_000L,
            cooldownMs = 30_000L,
            weight = 1.0,
            frameIntervalMs = 200L,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            timeBoosts = mapOf(TimeOfDaySlot.MORNING to 1.6, TimeOfDaySlot.DAYTIME to 1.6, TimeOfDaySlot.NIGHT to 0.3),
            moodBoosts = mapOf(DailyMood.ACTIVE to 1.4),
            keyframes = listOf(
                kf(PetPose.TYPING_LEFT, PetEmotion.ATTENTIVE, prop = PetProp.MINI_DESK_A, durationMs = 360L),
                kf(PetPose.TYPING_RIGHT, PetEmotion.NEUTRAL, prop = PetProp.MINI_DESK_B, durationMs = 360L)
            )
        ),
        BehaviorDefinition(
            id = "lr_watering_plant",
            category = BehaviorCategory.LIVING_ROOM_CHILL,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 8_500L,
            maxDurationMs = 13_000L,
            cooldownMs = 32_000L,
            weight = 1.0,
            frameIntervalMs = 240L,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            timeBoosts = mapOf(TimeOfDaySlot.MORNING to 1.5, TimeOfDaySlot.DAYTIME to 1.3),
            moodBoosts = mapOf(DailyMood.RELAXED to 1.4),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, prop = PetProp.POTTED_PLANT_SMALL, secondaryProp = PetProp.WATERING_CAN, durationMs = 650L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.POTTED_PLANT_SPROUT, secondaryProp = PetProp.WATERING_CAN, emote = PetEmote.HEART, durationMs = 750L)
            )
        ),
        BehaviorDefinition(
            id = "lr_cooking",
            category = BehaviorCategory.LIVING_ROOM_CHILL,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 8_500L,
            maxDurationMs = 13_000L,
            cooldownMs = 32_000L,
            weight = 1.0,
            frameIntervalMs = 200L,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            timeBoosts = mapOf(TimeOfDaySlot.MORNING to 1.6, TimeOfDaySlot.MIDDAY to 1.6, TimeOfDaySlot.DAYTIME to 1.2),
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.4, DailyMood.ACTIVE to 1.3),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, prop = PetProp.CHEF_PAN_DOWN, durationMs = 460L),
                kf(PetPose.JUMPING_JACK_B, PetEmotion.EXCITED, prop = PetProp.CHEF_PAN_FLIP, emote = PetEmote.STAR, durationMs = 420L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.CHEF_PAN_DOWN, durationMs = 360L)
            )
        ),
        BehaviorDefinition(
            id = "lr_vacuum",
            category = BehaviorCategory.LIVING_ROOM_CHILL,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 9_000L,
            maxDurationMs = 14_000L,
            cooldownMs = 32_000L,
            weight = 1.0,
            frameIntervalMs = 200L,
            zoneMotion = ZoneMotionMode.PATROL_HORIZONTAL,
            timeBoosts = mapOf(TimeOfDaySlot.MORNING to 1.4, TimeOfDaySlot.DAYTIME to 1.4, TimeOfDaySlot.NIGHT to 0.2),
            moodBoosts = mapOf(DailyMood.ACTIVE to 1.4),
            keyframes = listOf(
                kf(PetPose.WALK_A, PetEmotion.ATTENTIVE, prop = PetProp.VACUUM_CLEANER_A, durationMs = 260L),
                kf(PetPose.WALK_B, PetEmotion.HAPPY, prop = PetProp.VACUUM_CLEANER_B, durationMs = 260L)
            )
        ),
        BehaviorDefinition(
            id = "lr_swing",
            category = BehaviorCategory.LIVING_ROOM_PLAY,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 9_000L,
            maxDurationMs = 14_000L,
            cooldownMs = 30_000L,
            weight = 1.0,
            frameIntervalMs = 240L,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            timeBoosts = mapOf(TimeOfDaySlot.DAYTIME to 1.4, TimeOfDaySlot.EVENING to 1.2),
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.5, DailyMood.RELAXED to 1.4),
            keyframes = listOf(
                kf(PetPose.SIT_DANGLE, PetEmotion.HAPPY, prop = PetProp.SWING_ROPE_LEFT, emote = PetEmote.MUSIC_NOTE, offsetXpx = -1, durationMs = 480L),
                kf(PetPose.SIT_DANGLE, PetEmotion.RELAXED_CLOSED, prop = PetProp.SWING_ROPE_RIGHT, offsetXpx = 1, durationMs = 480L)
            )
        ),
        BehaviorDefinition(
            id = "lr_telescope",
            category = BehaviorCategory.LIVING_ROOM_CHILL,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 9_500L,
            maxDurationMs = 15_000L,
            cooldownMs = 32_000L,
            weight = 1.0,
            frameIntervalMs = 240L,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            timeBoosts = mapOf(
                TimeOfDaySlot.EVENING to 2.2,
                TimeOfDaySlot.NIGHT to 2.0,
                TimeOfDaySlot.DAYTIME to 0.35
            ),
            moodBoosts = mapOf(DailyMood.RELAXED to 1.5, DailyMood.PLAYFUL to 1.3),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, prop = PetProp.TELESCOPE, eyeLook = EyeLookDirection.UP, durationMs = 680L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.EXCITED, prop = PetProp.TELESCOPE, emote = PetEmote.STAR, eyeLook = EyeLookDirection.UP, durationMs = 640L)
            )
        ),
        BehaviorDefinition(
            id = "lr_ball_kick_camera",
            category = BehaviorCategory.LIVING_ROOM_PLAY,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 8_000L,
            maxDurationMs = 12_500L,
            cooldownMs = 28_000L,
            weight = 1.1,
            frameIntervalMs = 200L,
            requiresCameraCutout = true,
            zoneMotion = ZoneMotionMode.NEXT_TO_CAMERA,
            timeBoosts = mapOf(TimeOfDaySlot.DAYTIME to 1.4, TimeOfDaySlot.MORNING to 1.2),
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.7, DailyMood.ACTIVE to 1.3),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, prop = PetProp.MINI_BALL_NEAR, durationMs = 280L),
                kf(PetPose.WALK_A, PetEmotion.EXCITED, prop = PetProp.MINI_BALL_FAR, durationMs = 320L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.MINI_BALL_NEAR, emote = PetEmote.EXCLAMATION, durationMs = 320L)
            )
        ),
        BehaviorDefinition(
            id = "lr_fishing",
            category = BehaviorCategory.LIVING_ROOM_CHILL,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 10_000L,
            maxDurationMs = 16_000L,
            cooldownMs = 34_000L,
            weight = 1.0,
            frameIntervalMs = 240L,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            timeBoosts = mapOf(TimeOfDaySlot.DAYTIME to 1.3, TimeOfDaySlot.EVENING to 1.4),
            moodBoosts = mapOf(DailyMood.RELAXED to 1.7),
            keyframes = listOf(
                kf(PetPose.SIT_DANGLE, PetEmotion.RELAXED_CLOSED, prop = PetProp.FISHING_ROD_CAST, durationMs = 900L),
                kf(PetPose.SIT_DANGLE, PetEmotion.EXCITED, prop = PetProp.FISHING_ROD_TUG, emote = PetEmote.EXCLAMATION, durationMs = 460L)
            )
        ),
        BehaviorDefinition(
            id = "lr_cardboard_box",
            category = BehaviorCategory.LIVING_ROOM_PLAY,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 8_500L,
            maxDurationMs = 13_500L,
            cooldownMs = 30_000L,
            weight = 1.0,
            frameIntervalMs = 240L,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.7),
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.RELAXED_CLOSED, prop = PetProp.CARDBOARD_BOX_CLOSED, durationMs = 680L),
                kf(PetPose.IDLE, PetEmotion.CURIOUS, prop = PetProp.CARDBOARD_BOX_PEEK, emote = PetEmote.QUESTION, durationMs = 580L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.CARDBOARD_BOX_PEEK, durationMs = 540L)
            )
        ),
        BehaviorDefinition(
            id = "lr_domino",
            category = BehaviorCategory.LIVING_ROOM_PLAY,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 8_000L,
            maxDurationMs = 12_000L,
            cooldownMs = 32_000L,
            weight = 1.0,
            frameIntervalMs = 240L,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.6),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, prop = PetProp.DOMINO_STANDING, durationMs = 700L),
                kf(PetPose.WALK_A, PetEmotion.CURIOUS, prop = PetProp.DOMINO_FALLING, durationMs = 420L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.DOMINO_FALLEN, emote = PetEmote.STAR, durationMs = 950L)
            )
        ),
        // v0.6.0 New Living Room & Daily Activities (10 additions)
        BehaviorDefinition(
            id = "lr_mini_easel",
            category = BehaviorCategory.LIVING_ROOM_CHILL,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 8_500L,
            maxDurationMs = 12_000L,
            cooldownMs = 30_000L,
            weight = 1.1,
            frameIntervalMs = 240L,
            loopKeyframes = false,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            moodBoosts = mapOf(DailyMood.RELAXED to 1.5, DailyMood.PLAYFUL to 1.4),
            keyframes = listOf(
                kf(PetPose.PAINTING, PetEmotion.ATTENTIVE, prop = PetProp.MINI_EASEL_BLANK, secondaryProp = PetProp.PAINT_BRUSH, durationMs = 1_800L),
                kf(PetPose.PAINTING, PetEmotion.CURIOUS, prop = PetProp.MINI_EASEL_PAINTING, secondaryProp = PetProp.PAINT_BRUSH, durationMs = 2_400L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.MINI_EASEL_DONE, secondaryProp = PetProp.PAINT_BRUSH, durationMs = 1_600L),
                kf(PetPose.WAVE_BOTH, PetEmotion.HAPPY, prop = PetProp.MINI_EASEL_DONE, emote = PetEmote.STAR, durationMs = 2_700L)
            )
        ),
        BehaviorDefinition(
            id = "lr_paper_plane",
            category = BehaviorCategory.LIVING_ROOM_PLAY,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 8_200L,
            maxDurationMs = 10_000L,
            cooldownMs = 28_000L,
            weight = 1.1,
            frameIntervalMs = 180L,
            loopKeyframes = false,
            zoneMotion = ZoneMotionMode.NEXT_TO_CAMERA,
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.7),
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.ATTENTIVE, prop = PetProp.PAPER_PLANE_FOLD, durationMs = 1_500L),
                kf(PetPose.SHADOW_BOX_B, PetEmotion.EXCITED, prop = PetProp.PAPER_PLANE_OUT, emote = PetEmote.EXCLAMATION, durationMs = 600L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, eyeLook = EyeLookDirection.RIGHT, durationMs = 3_600L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.PAPER_PLANE_FOLD, emote = PetEmote.STAR, durationMs = 2_500L)
            )
        ),
        BehaviorDefinition(
            id = "lr_campfire_marshmallow",
            category = BehaviorCategory.LIVING_ROOM_CHILL,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 9_500L,
            maxDurationMs = 14_500L,
            cooldownMs = 32_000L,
            weight = 1.1,
            frameIntervalMs = 240L,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            timeBoosts = mapOf(TimeOfDaySlot.EVENING to 3.0, TimeOfDaySlot.NIGHT to 2.2, TimeOfDaySlot.DAYTIME to 0.45),
            moodBoosts = mapOf(DailyMood.RELAXED to 1.7, DailyMood.SLEEPY to 1.4),
            keyframes = listOf(
                kf(PetPose.SIT, PetEmotion.RELAXED_CLOSED, prop = PetProp.CAMPFIRE_MARSHMALLOW, secondaryProp = PetProp.CAMPFIRE_FLAME_A, durationMs = 520L),
                kf(PetPose.SIT, PetEmotion.HAPPY, prop = PetProp.CAMPFIRE_MARSHMALLOW, secondaryProp = PetProp.CAMPFIRE_FLAME_B, emote = PetEmote.HEART, durationMs = 520L)
            )
        ),
        BehaviorDefinition(
            id = "lr_rubiks_cube_solve",
            category = BehaviorCategory.LIVING_ROOM_PLAY,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 7_500L,
            maxDurationMs = 9_500L,
            cooldownMs = 28_000L,
            weight = 1.05,
            frameIntervalMs = 220L,
            loopKeyframes = false,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            moodBoosts = mapOf(DailyMood.ACTIVE to 1.4, DailyMood.PLAYFUL to 1.5),
            keyframes = listOf(
                kf(PetPose.RUBIKS_CUBE, PetEmotion.ATTENTIVE, prop = PetProp.RUBIKS_CUBE, durationMs = 1_100L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.CURIOUS, prop = PetProp.RUBIKS_CUBE_B, durationMs = 1_100L),
                kf(PetPose.RUBIKS_CUBE, PetEmotion.ATTENTIVE, prop = PetProp.RUBIKS_CUBE, durationMs = 1_100L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.CURIOUS, prop = PetProp.RUBIKS_CUBE_B, durationMs = 1_000L),
                kf(PetPose.HOP_STRETCH, PetEmotion.STAR_EYES, prop = PetProp.RUBIKS_CUBE, emote = PetEmote.STAR, offsetYpx = -2, durationMs = 1_200L),
                kf(PetPose.WAVE_BOTH, PetEmotion.HAPPY, prop = PetProp.RUBIKS_CUBE, emote = PetEmote.STAR, durationMs = 2_200L)
            )
        ),
        BehaviorDefinition(
            id = "lr_soap_bubbles",
            category = BehaviorCategory.LIVING_ROOM_PLAY,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 8_000L,
            maxDurationMs = 10_500L,
            cooldownMs = 28_000L,
            weight = 1.1,
            frameIntervalMs = 200L,
            zoneMotion = ZoneMotionMode.NEXT_TO_CAMERA,
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.6, DailyMood.RELAXED to 1.3),
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.CURIOUS, prop = PetProp.BUBBLE_WAND, durationMs = 520L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.BUBBLE_WAND, emote = PetEmote.STAR, durationMs = 680L)
            )
        ),
        BehaviorDefinition(
            id = "lr_mini_trampoline",
            category = BehaviorCategory.LIVING_ROOM_SPORT,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 6_800L,
            maxDurationMs = 9_500L,
            cooldownMs = 28_000L,
            weight = 1.1,
            frameIntervalMs = 180L,
            quietFriendly = false,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            moodBoosts = mapOf(DailyMood.ACTIVE to 1.7, DailyMood.PLAYFUL to 1.6),
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.ATTENTIVE, prop = PetProp.MINI_TRAMPOLINE_DIP, durationMs = 260L),
                kf(PetPose.HOP_STRETCH, PetEmotion.HAPPY, prop = PetProp.MINI_TRAMPOLINE_FLAT, offsetYpx = -2, durationMs = 300L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.MINI_TRAMPOLINE_DIP, durationMs = 260L),
                kf(PetPose.HOP_STRETCH, PetEmotion.EXCITED, prop = PetProp.MINI_TRAMPOLINE_FLAT, emote = PetEmote.STAR, offsetYpx = -2, durationMs = 320L)
            )
        ),
        BehaviorDefinition(
            id = "lr_yoyo_blue",
            category = BehaviorCategory.LIVING_ROOM_PLAY,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 7_000L,
            maxDurationMs = 10_000L,
            cooldownMs = 26_000L,
            weight = 1.0,
            frameIntervalMs = 190L,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.6),
            keyframes = listOf(
                kf(PetPose.YOYO, PetEmotion.HAPPY, prop = PetProp.YOYO_BLUE_MID, durationMs = 250L),
                kf(PetPose.YOYO, PetEmotion.COOL, prop = PetProp.YOYO_BLUE_DOWN, durationMs = 270L),
                kf(PetPose.YOYO, PetEmotion.HAPPY, prop = PetProp.YOYO_BLUE_MID, durationMs = 250L)
            )
        ),
        BehaviorDefinition(
            id = "lr_butterfly_chase",
            category = BehaviorCategory.LIVING_ROOM_PLAY,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 8_500L,
            maxDurationMs = 10_500L,
            cooldownMs = 32_000L,
            weight = 1.05,
            frameIntervalMs = 190L,
            loopKeyframes = false,
            zoneMotion = ZoneMotionMode.PATROL_HORIZONTAL,
            timeBoosts = mapOf(TimeOfDaySlot.DAYTIME to 1.5, TimeOfDaySlot.MORNING to 1.3, TimeOfDaySlot.NIGHT to 0.2),
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.7),
            keyframes = listOf(
                kf(PetPose.WALK_A, PetEmotion.EXCITED, prop = PetProp.BUTTERFLY_NET, durationMs = 1_400L),
                kf(PetPose.HOP_STRETCH, PetEmotion.HAPPY, prop = PetProp.BUTTERFLY_NET, offsetYpx = -1, durationMs = 1_200L),
                kf(PetPose.WALK_B, PetEmotion.CURIOUS, prop = PetProp.BUTTERFLY_NET, durationMs = 1_400L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.BLUSH, prop = PetProp.BUTTERFLY_ON_HEAD, emote = PetEmote.HEART, durationMs = 2_400L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.BUTTERFLY_ON_HEAD, durationMs = 2_100L)
            )
        ),
        BehaviorDefinition(
            id = "lr_hula_hoop",
            category = BehaviorCategory.LIVING_ROOM_SPORT,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 7_000L,
            maxDurationMs = 10_500L,
            cooldownMs = 28_000L,
            weight = 1.05,
            frameIntervalMs = 190L,
            quietFriendly = false,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            moodBoosts = mapOf(DailyMood.ACTIVE to 1.5, DailyMood.PLAYFUL to 1.6),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.HULA_HOOP_LEFT, offsetXpx = -1, durationMs = 240L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.COOL, prop = PetProp.HULA_HOOP_RIGHT, offsetXpx = 1, durationMs = 240L)
            )
        ),
        BehaviorDefinition(
            id = "lr_pushups_and_stretch",
            category = BehaviorCategory.LIVING_ROOM_SPORT,
            targetState = PetState.LIVING_ROOM_ACTIVITY,
            minDurationMs = 7_500L,
            maxDurationMs = 9_500L,
            cooldownMs = 30_000L,
            weight = 1.05,
            frameIntervalMs = 220L,
            loopKeyframes = false,
            quietFriendly = false,
            zoneMotion = ZoneMotionMode.RANDOM_SPOT_IN_ZONE,
            timeBoosts = mapOf(TimeOfDaySlot.MORNING to 1.7, TimeOfDaySlot.DAYTIME to 1.3),
            moodBoosts = mapOf(DailyMood.ACTIVE to 1.7),
            keyframes = listOf(
                kf(PetPose.STRETCH, PetEmotion.RELAXED_CLOSED, durationMs = 1_100L),
                kf(PetPose.PUSHUP_UP, PetEmotion.ATTENTIVE, durationMs = 450L),
                kf(PetPose.PUSHUP_DOWN, PetEmotion.ATTENTIVE, durationMs = 450L),
                kf(PetPose.PUSHUP_UP, PetEmotion.ATTENTIVE, durationMs = 450L),
                kf(PetPose.PUSHUP_DOWN, PetEmotion.EXHAUSTED, durationMs = 450L),
                kf(PetPose.PUSHUP_UP, PetEmotion.ATTENTIVE, durationMs = 450L),
                kf(PetPose.PUSHUP_DOWN, PetEmotion.EXHAUSTED, durationMs = 450L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.EXHAUSTED, prop = PetProp.SWEAT_DROP_A, durationMs = 1_200L),
                kf(PetPose.WAVE_BOTH, PetEmotion.HAPPY, emote = PetEmote.STAR, durationMs = 2_400L)
            )
        )
    )
}
