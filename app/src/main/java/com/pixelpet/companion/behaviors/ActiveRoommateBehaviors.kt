package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.BehaviorCategory
import com.pixelpet.companion.engine.EyeLookDirection
import com.pixelpet.companion.engine.PetAppearance
import com.pixelpet.companion.engine.PetEmote
import com.pixelpet.companion.engine.PetEmotion
import com.pixelpet.companion.engine.PetPose
import com.pixelpet.companion.engine.PetProp
import com.pixelpet.companion.engine.PetState
import com.pixelpet.companion.engine.ZoneMotionMode

/**
 * Behaviors for v0.7.0 ("Aktiver Mitbewohner & Polish"):
 * - Ambient light peekaboo, prolonged darkness flashlight & bright sun sunglasses
 * - Gentle rhythmic rocking ("Wiegen")
 * - Spontaneous invitation cheer
 * - Live Bluetooth headphones take-off animation
 * - Privacy-first context reactions (Screenshot, Call companion, Volume bounce,
 *   Song skip stumble, Visual Copy/Paste courier, Camera app peace/peek)
 * - Morning alarm bed-head & coffee sync + Fast-charge dumbbells / hamster wheel
 */
object ActiveRoommateBehaviors {

    private fun kf(
        pose: PetPose,
        emotion: PetEmotion,
        prop: PetProp = PetProp.NONE,
        secondaryProp: PetProp = PetProp.NONE,
        emote: PetEmote = PetEmote.NONE,
        eyeLook: EyeLookDirection = EyeLookDirection.CENTER,
        offsetXpx: Int = 0,
        offsetYpx: Int = 0,
        suppressOutfit: Boolean = false,
        durationMs: Long = 280L
    ): BehaviorKeyframe = BehaviorKeyframe(
        appearance = PetAppearance(
            pose = pose,
            emotion = emotion,
            prop = prop,
            secondaryProp = secondaryProp,
            emote = emote,
            eyeLook = eyeLook,
            offsetXpx = offsetXpx,
            offsetYpx = offsetYpx,
            suppressOutfit = suppressOutfit
        ),
        durationMs = durationMs
    )

    val LIGHT_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "light_shadow_flashlight",
            category = BehaviorCategory.LIGHT_REACTION,
            targetState = PetState.LIGHT_PEEKABOO,
            minDurationMs = 7_500L,
            maxDurationMs = 8_500L,
            cooldownMs = 10_000L,
            weight = 1.0,
            frameIntervalMs = 240L,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.CURIOUS, emote = PetEmote.QUESTION, durationMs = 750L),
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, prop = PetProp.FLASHLIGHT_CONE_A, emote = PetEmote.QUESTION, durationMs = 600L),
                kf(PetPose.IDLE, PetEmotion.CURIOUS, prop = PetProp.FLASHLIGHT_CONE_B, durationMs = 600L)
            )
        ),
        BehaviorDefinition(
            id = "light_peekaboo_giggle",
            category = BehaviorCategory.LIGHT_REACTION,
            targetState = PetState.LIGHT_PEEKABOO,
            minDurationMs = 3_400L,
            maxDurationMs = 4_000L,
            cooldownMs = 6_000L,
            weight = 1.0,
            frameIntervalMs = 200L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.SHOCKED, emote = PetEmote.EXCLAMATION, durationMs = 650L),
                kf(PetPose.WAVE_BOTH, PetEmotion.BLUSH, emote = PetEmote.HEART, durationMs = 1_300L),
                kf(PetPose.HOP_STRETCH, PetEmotion.HAPPY, emote = PetEmote.STAR, offsetYpx = -1, durationMs = 700L),
                kf(PetPose.WAVE_BOTH, PetEmotion.HAPPY, emote = PetEmote.HEART, durationMs = 900L)
            )
        ),
        BehaviorDefinition(
            id = "light_dark_explore",
            category = BehaviorCategory.LIGHT_REACTION,
            targetState = PetState.LIGHT_PEEKABOO,
            minDurationMs = 6_000L,
            maxDurationMs = 8_000L,
            cooldownMs = 120_000L,
            weight = 1.0,
            frameIntervalMs = 220L,
            zoneMotion = ZoneMotionMode.PATROL_HORIZONTAL,
            keyframes = listOf(
                kf(PetPose.WALK_A, PetEmotion.CURIOUS, prop = PetProp.FLASHLIGHT_CONE_A, durationMs = 320L),
                kf(PetPose.WALK_B, PetEmotion.ATTENTIVE, prop = PetProp.FLASHLIGHT_CONE_B, durationMs = 320L)
            )
        ),
        BehaviorDefinition(
            id = "light_bright_sun",
            category = BehaviorCategory.LIGHT_REACTION,
            targetState = PetState.LIGHT_PEEKABOO,
            minDurationMs = 4_500L,
            maxDurationMs = 6_000L,
            cooldownMs = 120_000L,
            weight = 1.0,
            frameIntervalMs = 280L,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.CURIOUS, durationMs = 500L),
                kf(PetPose.IDLE, PetEmotion.COOL, prop = PetProp.SUNGLASSES, durationMs = 700L),
                kf(PetPose.SIT, PetEmotion.COOL, prop = PetProp.SUNGLASSES, secondaryProp = PetProp.HAND_FAN_A, durationMs = 600L)
            )
        )
    )

    val GENTLE_ROCK_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "sys_gentle_rock",
            category = BehaviorCategory.TILT,
            targetState = PetState.GENTLE_ROCKING,
            minDurationMs = 3_800L,
            maxDurationMs = 4_600L,
            cooldownMs = 12_000L,
            weight = 1.0,
            frameIntervalMs = 260L,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.RELAXED_CLOSED, emote = PetEmote.HEART, offsetXpx = -1, durationMs = 520L),
                kf(PetPose.IDLE, PetEmotion.SLEEPY, emote = PetEmote.HEART, offsetXpx = 0, durationMs = 320L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.RELAXED_CLOSED, emote = PetEmote.ZZZ, offsetXpx = 1, durationMs = 520L),
                kf(PetPose.IDLE, PetEmotion.RELAXED_CLOSED, emote = PetEmote.HEART, offsetXpx = 0, durationMs = 320L)
            )
        )
    )

    val INVITATION_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "invite_fulfilled_cheer",
            category = BehaviorCategory.INVITATION,
            targetState = PetState.INVITATION_CHEER,
            minDurationMs = 2_600L,
            maxDurationMs = 3_000L,
            cooldownMs = 0L,
            weight = 1.0,
            frameIntervalMs = 200L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.HOP_STRETCH, PetEmotion.STAR_EYES, emote = PetEmote.STAR, offsetYpx = -2, durationMs = 650L),
                kf(PetPose.WAVE_BOTH, PetEmotion.HEART_EYES, prop = PetProp.HEART, emote = PetEmote.HEART, durationMs = 1_100L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.BLUSH, prop = PetProp.HEART, emote = PetEmote.STAR, durationMs = 950L)
            )
        )
    )

    val BT_EXTRA_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "bt_headphones_remove",
            category = BehaviorCategory.HARDWARE_BLUETOOTH,
            targetState = PetState.BLUETOOTH_READY,
            minDurationMs = 2_000L,
            maxDurationMs = 2_400L,
            cooldownMs = 6_000L,
            weight = 0.0,
            frameIntervalMs = 220L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.ATTENTIVE, prop = PetProp.HEADPHONES_OFF, durationMs = 900L),
                kf(PetPose.WAVE_BOTH, PetEmotion.HAPPY, prop = PetProp.HEADPHONES_OFF, durationMs = 1_200L)
            )
        )
    )

    val CONTEXT_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "sys_screenshot_blush",
            category = BehaviorCategory.SYSTEM_REACTION,
            targetState = PetState.CAMERA_SELFIE_POSE,
            minDurationMs = 2_600L,
            maxDurationMs = 3_200L,
            cooldownMs = 5_000L,
            weight = 0.0,
            frameIntervalMs = 220L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.SHOCKED, prop = PetProp.CAMERA_FLASH, emote = PetEmote.EXCLAMATION, durationMs = 650L),
                kf(PetPose.SHY_COVER, PetEmotion.BLUSH, prop = PetProp.HEART, emote = PetEmote.HEART, durationMs = 2_000L)
            )
        ),
        BehaviorDefinition(
            id = "sys_screenshot_peace",
            category = BehaviorCategory.SYSTEM_REACTION,
            targetState = PetState.CAMERA_SELFIE_POSE,
            minDurationMs = 2_600L,
            maxDurationMs = 3_200L,
            cooldownMs = 5_000L,
            weight = 0.0,
            frameIntervalMs = 220L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.CURIOUS, emote = PetEmote.EXCLAMATION, durationMs = 550L),
                kf(PetPose.PEACE_SIGN, PetEmotion.BLUSH, emote = PetEmote.STAR, durationMs = 2_100L)
            )
        ),
        BehaviorDefinition(
            id = "call_ringing_phone",
            category = BehaviorCategory.CALL_COMPANION,
            targetState = PetState.CALL_RINGING,
            minDurationMs = 15_000L,
            maxDurationMs = 30_000L,
            cooldownMs = 0L,
            weight = 1.0,
            frameIntervalMs = 180L,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.EXCITED, prop = PetProp.RETRO_PHONE_A, emote = PetEmote.EXCLAMATION, offsetXpx = -1, durationMs = 200L),
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, prop = PetProp.RETRO_PHONE_B, emote = PetEmote.EXCLAMATION, offsetXpx = 1, durationMs = 200L)
            )
        ),
        BehaviorDefinition(
            id = "call_in_progress_notes",
            category = BehaviorCategory.CALL_COMPANION,
            targetState = PetState.CALL_IN_PROGRESS,
            minDurationMs = 25_000L,
            maxDurationMs = 45_000L,
            cooldownMs = 0L,
            weight = 1.0,
            frameIntervalMs = 360L,
            keyframes = listOf(
                kf(PetPose.SIT, PetEmotion.ATTENTIVE, prop = PetProp.QUILL_NOTEPAD, durationMs = 950L),
                kf(PetPose.SIT, PetEmotion.HAPPY, prop = PetProp.QUILL_NOTEPAD, durationMs = 950L)
            )
        ),
        BehaviorDefinition(
            id = "sys_volume_bounce",
            category = BehaviorCategory.SYSTEM_REACTION,
            targetState = PetState.VOLUME_SHOCK,
            minDurationMs = 1_800L,
            maxDurationMs = 2_200L,
            cooldownMs = 4_000L,
            weight = 0.0,
            frameIntervalMs = 170L,
            keyframes = listOf(
                kf(PetPose.HOP_STRETCH, PetEmotion.EXCITED, prop = PetProp.MUSIC_NOTE_A, emote = PetEmote.MUSIC_NOTE, offsetYpx = -1, durationMs = 220L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.MUSIC_NOTE_B, emote = PetEmote.MUSIC_NOTE, durationMs = 220L)
            )
        ),
        BehaviorDefinition(
            id = "music_song_skip_stumble",
            category = BehaviorCategory.SYSTEM_REACTION,
            targetState = PetState.MUSIC_VIBING,
            minDurationMs = 1_800L,
            maxDurationMs = 2_200L,
            cooldownMs = 4_000L,
            weight = 0.0,
            frameIntervalMs = 200L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.CURIOUS, prop = PetProp.EXCLAMATION, offsetXpx = -1, durationMs = 420L),
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, prop = PetProp.MUSIC_NOTE_A, emote = PetEmote.MUSIC_NOTE, offsetXpx = 1, durationMs = 600L),
                kf(PetPose.WAVE_BOTH, PetEmotion.HAPPY, prop = PetProp.MUSIC_NOTE_B, emote = PetEmote.MUSIC_NOTE, durationMs = 950L)
            )
        ),
        BehaviorDefinition(
            id = "sys_copy_grab_note",
            category = BehaviorCategory.CLIPBOARD_COURIER,
            targetState = PetState.APP_CONTEXT_REACT,
            minDurationMs = 2_100L,
            maxDurationMs = 2_500L,
            cooldownMs = 2_500L,
            weight = 1.0,
            frameIntervalMs = 200L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.HOP_STRETCH, PetEmotion.CURIOUS, prop = PetProp.COPY_NOTE_AIR, offsetYpx = -1, durationMs = 650L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.EXCITED, prop = PetProp.COPY_NOTE_HOLD, emote = PetEmote.EXCLAMATION, durationMs = 950L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.COPY_NOTE_HOLD, durationMs = 700L)
            )
        ),
        BehaviorDefinition(
            id = "sys_paste_drop_note",
            category = BehaviorCategory.CLIPBOARD_COURIER,
            targetState = PetState.APP_CONTEXT_REACT,
            minDurationMs = 2_100L,
            maxDurationMs = 2_500L,
            cooldownMs = 2_500L,
            weight = 1.0,
            frameIntervalMs = 200L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, prop = PetProp.COPY_NOTE_HOLD, durationMs = 550L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.COPY_NOTE_DROP, emote = PetEmote.STAR, durationMs = 1_100L),
                kf(PetPose.WAVE_BOTH, PetEmotion.HAPPY, emote = PetEmote.STAR, durationMs = 700L)
            )
        ),
        BehaviorDefinition(
            id = "app_camera_peace_peek",
            category = BehaviorCategory.APP_CAMERA,
            targetState = PetState.CAMERA_SELFIE_POSE,
            minDurationMs = 4_000L,
            maxDurationMs = 5_200L,
            cooldownMs = 25_000L,
            weight = 1.2,
            frameIntervalMs = 240L,
            loopKeyframes = false,
            zoneMotion = ZoneMotionMode.NEXT_TO_CAMERA,
            keyframes = listOf(
                kf(PetPose.PEEK_PORTAL, PetEmotion.CURIOUS, emote = PetEmote.QUESTION, durationMs = 1_200L),
                kf(PetPose.PEACE_SIGN, PetEmotion.BLUSH, emote = PetEmote.HEART, durationMs = 1_800L),
                kf(PetPose.PEACE_SIGN, PetEmotion.HAPPY, emote = PetEmote.STAR, durationMs = 1_400L)
            )
        )
    )

    val MORNING_AND_CHARGE_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "ritual_morning_alarm_sync",
            category = BehaviorCategory.RITUAL,
            targetState = PetState.MORNING_SYNC,
            minDurationMs = 5_800L,
            maxDurationMs = 6_800L,
            cooldownMs = 12L * 60L * 60L * 1000L,
            weight = 0.0, // Explicitly triggered after morning alarm ends (05:00-10:30)
            frameIntervalMs = 240L,
            loopKeyframes = false,
            suppressOutfit = true,
            keyframes = listOf(
                kf(PetPose.SIT, PetEmotion.SLEEPY, prop = PetProp.BED_HEAD, emote = PetEmote.ZZZ, suppressOutfit = true, durationMs = 1_400L),
                kf(PetPose.STRETCH, PetEmotion.YAWN, prop = PetProp.BED_HEAD, suppressOutfit = true, durationMs = 1_600L),
                kf(PetPose.DRINKING, PetEmotion.HAPPY, prop = PetProp.COFFEE_CUP, secondaryProp = PetProp.COFFEE_STEAM, emote = PetEmote.HEART, durationMs = 2_800L)
            )
        ),
        BehaviorDefinition(
            id = "charge_fast_dumbbells",
            category = BehaviorCategory.CHARGING,
            targetState = PetState.FAST_CHARGE_CHEER,
            minDurationMs = 4_200L,
            maxDurationMs = 5_200L,
            cooldownMs = 110_000L,
            weight = 0.0, // Explicitly triggered while fast charging in daytime
            frameIntervalMs = 200L,
            quietFriendly = false,
            keyframes = listOf(
                kf(PetPose.CURL_DUMBBELL, PetEmotion.EXCITED, prop = PetProp.DUMBBELL, secondaryProp = PetProp.LIGHTNING_BOLT, emote = PetEmote.STAR, durationMs = 300L),
                kf(PetPose.FLEX_MUSCLES, PetEmotion.BIG_GRIN, prop = PetProp.DUMBBELL, secondaryProp = PetProp.LIGHTNING_BOLT, emote = PetEmote.STAR, durationMs = 320L)
            )
        ),
        BehaviorDefinition(
            id = "charge_fast_hamster_wheel",
            category = BehaviorCategory.CHARGING,
            targetState = PetState.FAST_CHARGE_CHEER,
            minDurationMs = 4_400L,
            maxDurationMs = 5_400L,
            cooldownMs = 110_000L,
            weight = 0.0, // Explicitly triggered while fast charging in daytime
            frameIntervalMs = 170L,
            quietFriendly = false,
            keyframes = listOf(
                kf(PetPose.WALK_A, PetEmotion.EXCITED, prop = PetProp.HAMSTER_WHEEL_A, secondaryProp = PetProp.LIGHTNING_BOLT, emote = PetEmote.STAR, durationMs = 180L),
                kf(PetPose.WALK_B, PetEmotion.HAPPY, prop = PetProp.HAMSTER_WHEEL_B, secondaryProp = PetProp.LIGHTNING_BOLT, emote = PetEmote.STAR, durationMs = 180L)
            )
        )
    )

    val THERMAL_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "sys_thermal_hot",
            category = BehaviorCategory.SYSTEM_REACTION,
            targetState = PetState.THERMAL_REACTION,
            minDurationMs = 4_200L,
            maxDurationMs = 5_200L,
            cooldownMs = 45_000L,
            weight = 0.0, // Explicitly triggered by DeviceTemperatureChanged (WARM)
            frameIntervalMs = 240L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, prop = PetProp.HAND_FAN_A, secondaryProp = PetProp.SWEAT_DROP_A, durationMs = 340L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.RELAXED_CLOSED, prop = PetProp.HAND_FAN_B, secondaryProp = PetProp.SWEAT_DROP_B, durationMs = 340L),
                kf(PetPose.JUMPING_JACK_B, PetEmotion.EXHAUSTED, prop = PetProp.SWEAT_DROP_A, offsetYpx = -1, durationMs = 260L)
            )
        ),
        BehaviorDefinition(
            id = "sys_thermal_cold",
            category = BehaviorCategory.SYSTEM_REACTION,
            targetState = PetState.THERMAL_REACTION,
            minDurationMs = 4_200L,
            maxDurationMs = 5_200L,
            cooldownMs = 45_000L,
            weight = 0.0, // Explicitly triggered by DeviceTemperatureChanged (COLD)
            frameIntervalMs = 200L,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.EXHAUSTED, prop = PetProp.WEATHER_BLUE_SCARF, offsetXpx = -1, durationMs = 220L),
                kf(PetPose.SHY_COVER, PetEmotion.CURIOUS, prop = PetProp.WEATHER_BLUE_SCARF, offsetXpx = 1, durationMs = 220L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.BLUSH, prop = PetProp.WEATHER_BLUE_SCARF, offsetXpx = 0, durationMs = 420L)
            )
        )
    )

    val TYPING_EMPATHY_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "kb_oops_eraser",
            category = BehaviorCategory.KEYBOARD,
            targetState = PetState.KEYBOARD_ACTIVE,
            minDurationMs = 2_600L,
            maxDurationMs = 3_200L,
            cooldownMs = 12_000L,
            weight = 0.0, // Explicitly triggered by TypingRhythmKind.MASS_DELETE
            frameIntervalMs = 240L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, prop = PetProp.PIXEL_ERASER, emote = PetEmote.QUESTION, durationMs = 500L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.ATTENTIVE, prop = PetProp.PIXEL_ERASER, offsetXpx = -1, durationMs = 280L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.PIXEL_ERASER, offsetXpx = 1, durationMs = 280L)
            )
        ),
        BehaviorDefinition(
            id = "kb_fast_flow_cheer",
            category = BehaviorCategory.KEYBOARD,
            targetState = PetState.KEYBOARD_ACTIVE,
            minDurationMs = 2_800L,
            maxDurationMs = 3_400L,
            cooldownMs = 18_000L,
            weight = 0.0, // Explicitly triggered by TypingRhythmKind.FAST_FLOW
            frameIntervalMs = 220L,
            keyframes = listOf(
                kf(PetPose.WAVE_BOTH, PetEmotion.EXCITED, prop = PetProp.POMPOMS, emote = PetEmote.STAR, durationMs = 300L),
                kf(PetPose.JUMPING_JACK_B, PetEmotion.BIG_GRIN, prop = PetProp.POMPOMS, offsetYpx = -1, durationMs = 300L)
            )
        )
    )

    val AFTERGLOW_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "afterglow_ball_hydrate",
            category = BehaviorCategory.SYSTEM_REACTION,
            targetState = PetState.AFTERGLOW_TRANSITION,
            minDurationMs = 2_400L,
            maxDurationMs = 2_800L,
            cooldownMs = 0L,
            weight = 0.0,
            frameIntervalMs = 260L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.RELAXED_CLOSED, durationMs = 650L),
                kf(PetPose.DRINKING, PetEmotion.HAPPY, prop = PetProp.WATER_GLASS, durationMs = 1_100L),
                kf(PetPose.IDLE, PetEmotion.BIG_GRIN, emote = PetEmote.HEART, durationMs = 750L)
            )
        ),
        BehaviorDefinition(
            id = "afterglow_nap_wake_stretch",
            category = BehaviorCategory.SYSTEM_REACTION,
            targetState = PetState.AFTERGLOW_TRANSITION,
            minDurationMs = 2_400L,
            maxDurationMs = 2_800L,
            cooldownMs = 0L,
            weight = 0.0,
            frameIntervalMs = 260L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.STRETCH, PetEmotion.YAWN, durationMs = 950L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.NEUTRAL, durationMs = 550L),
                kf(PetPose.WAVE_BOTH, PetEmotion.HAPPY, emote = PetEmote.HEART, durationMs = 1_000L)
            )
        ),
        BehaviorDefinition(
            id = "afterglow_zerog_giggle",
            category = BehaviorCategory.SYSTEM_REACTION,
            targetState = PetState.AFTERGLOW_TRANSITION,
            minDurationMs = 1_900L,
            maxDurationMs = 2_200L,
            cooldownMs = 0L,
            weight = 0.0,
            frameIntervalMs = 240L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.BLUSH, emote = PetEmote.HEART, durationMs = 750L),
                kf(PetPose.IDLE, PetEmotion.BIG_GRIN, emote = PetEmote.STAR, durationMs = 1_200L)
            )
        )
    )

    val SCROLL_CADENCE_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "read_sync_page_turn",
            category = BehaviorCategory.READING,
            targetState = PetState.READING,
            minDurationMs = 1_800L,
            maxDurationMs = 2_200L,
            cooldownMs = 10_000L,
            weight = 0.0,
            frameIntervalMs = 260L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.READ, PetEmotion.NEUTRAL, prop = PetProp.BOOK, eyeLook = EyeLookDirection.DOWN, durationMs = 520L),
                kf(PetPose.READ, PetEmotion.NEUTRAL, prop = PetProp.BOOK_PAGE_FLIP, eyeLook = EyeLookDirection.DOWN, durationMs = 560L),
                kf(PetPose.READ, PetEmotion.HAPPY, prop = PetProp.BOOK, durationMs = 800L)
            )
        ),
        BehaviorDefinition(
            id = "scroll_fling_wobble",
            category = BehaviorCategory.SYSTEM_REACTION,
            targetState = PetState.SCROLL_WOBBLE,
            minDurationMs = 1_300L,
            maxDurationMs = 1_700L,
            cooldownMs = 20L * 60_000L,
            weight = 0.0,
            frameIntervalMs = 180L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.WAVE_BOTH, PetEmotion.CURIOUS, offsetXpx = -2, offsetYpx = -1, durationMs = 260L),
                kf(PetPose.WAVE_BOTH, PetEmotion.CURIOUS, offsetXpx = 2, offsetYpx = -1, durationMs = 260L),
                kf(PetPose.WAVE_BOTH, PetEmotion.CURIOUS, offsetXpx = -1, durationMs = 260L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.BLUSH, offsetXpx = 0, durationMs = 560L)
            )
        )
    )

    val ALL: List<BehaviorDefinition> =
        LIGHT_VARIANTS +
            GENTLE_ROCK_VARIANTS +
            INVITATION_VARIANTS +
            BT_EXTRA_VARIANTS +
            CONTEXT_VARIANTS +
            MORNING_AND_CHARGE_VARIANTS +
            THERMAL_VARIANTS +
            TYPING_EMPATHY_VARIANTS +
            AFTERGLOW_VARIANTS +
            SCROLL_CADENCE_VARIANTS
}
