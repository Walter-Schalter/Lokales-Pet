package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.BehaviorCategory
import com.pixelpet.companion.engine.DailyMood
import com.pixelpet.companion.engine.EyeLookDirection
import com.pixelpet.companion.engine.PetAppearance
import com.pixelpet.companion.engine.PetDirection
import com.pixelpet.companion.engine.PetEmotion
import com.pixelpet.companion.engine.PetPose
import com.pixelpet.companion.engine.PetProp
import com.pixelpet.companion.engine.PetState

/**
 * All Phase 3/4 trigger reaction pools:
 * - Unlock (5 variants)
 * - Notification (4 variants incl. burst overwhelmed)
 * - Music (5 calm/relaxed variants at ~300ms frame interval)
 * - Charging (4 variants lasting 3.5-4.0s)
 * - Reading (4 variants)
 * - Keyboard fixed-position (3 variants)
 * - System reactions (Doomscroll, Loud Volume >85%, Shake Dizzy)
 */
object TriggerBehaviors {

    private fun kf(
        pose: PetPose,
        emotion: PetEmotion,
        prop: PetProp = PetProp.NONE,
        secondaryProp: PetProp = PetProp.NONE,
        eyeLook: EyeLookDirection = EyeLookDirection.CENTER,
        direction: PetDirection? = null,
        offsetXpx: Int = 0,
        offsetYpx: Int = 0,
        durationMs: Long = 220L
    ): BehaviorKeyframe = BehaviorKeyframe(
        appearance = PetAppearance(
            pose = pose,
            emotion = emotion,
            prop = prop,
            secondaryProp = secondaryProp,
            eyeLook = eyeLook,
            offsetXpx = offsetXpx,
            offsetYpx = offsetYpx
        ),
        direction = direction,
        durationMs = durationMs
    )

    val UNLOCK_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "unlock_wave",
            category = BehaviorCategory.UNLOCK,
            targetState = PetState.UNLOCK_GREETING,
            minDurationMs = 1600L,
            maxDurationMs = 2000L,
            cooldownMs = 5_000L,
            weight = 1.2,
            frameIntervalMs = 180L,
            moodBoosts = mapOf(DailyMood.ACTIVE to 1.3, DailyMood.PLAYFUL to 1.2),
            keyframes = listOf(
                kf(PetPose.SHADOW_BOX_A, PetEmotion.GREETING, durationMs = 240L),
                kf(PetPose.SHADOW_BOX_B, PetEmotion.HAPPY, durationMs = 240L),
                kf(PetPose.SHADOW_BOX_A, PetEmotion.GREETING, durationMs = 240L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, durationMs = 260L)
            )
        ),
        BehaviorDefinition(
            id = "unlock_salute",
            category = BehaviorCategory.UNLOCK,
            targetState = PetState.UNLOCK_GREETING,
            minDurationMs = 1600L,
            maxDurationMs = 1900L,
            cooldownMs = 5_000L,
            weight = 1.0,
            frameIntervalMs = 180L,
            moodBoosts = mapOf(DailyMood.ACTIVE to 1.4),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.NEUTRAL, durationMs = 220L),
                kf(PetPose.CURL_DUMBBELL, PetEmotion.COOL, durationMs = 700L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, durationMs = 280L)
            )
        ),
        BehaviorDefinition(
            id = "unlock_backflip",
            category = BehaviorCategory.UNLOCK,
            targetState = PetState.UNLOCK_GREETING,
            minDurationMs = 1700L,
            maxDurationMs = 2000L,
            cooldownMs = 8_000L,
            weight = 0.9,
            frameIntervalMs = 170L,
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.5),
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.PLAYFUL, durationMs = 180L),
                kf(PetPose.JUMPING_JACK_B, PetEmotion.GREETING, offsetYpx = -1, durationMs = 220L),
                kf(PetPose.HANDSTAND, PetEmotion.HAPPY, durationMs = 260L),
                kf(PetPose.JUMPING_JACK_B, PetEmotion.HAPPY, offsetYpx = -1, durationMs = 200L),
                kf(PetPose.IDLE, PetEmotion.GREETING, durationMs = 300L)
            )
        ),
        BehaviorDefinition(
            id = "unlock_rub_eyes_stretch",
            category = BehaviorCategory.UNLOCK,
            targetState = PetState.UNLOCK_GREETING,
            minDurationMs = 1700L,
            maxDurationMs = 2000L,
            cooldownMs = 6_000L,
            weight = 1.0,
            frameIntervalMs = 200L,
            moodBoosts = mapOf(DailyMood.SLEEPY to 1.8, DailyMood.RELAXED to 1.4),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.SLEEPY, durationMs = 450L),
                kf(PetPose.STRETCH, PetEmotion.HAPPY, durationMs = 650L),
                kf(PetPose.IDLE, PetEmotion.NEUTRAL, durationMs = 450L)
            )
        ),
        BehaviorDefinition(
            id = "unlock_camera_peek_boo",
            category = BehaviorCategory.UNLOCK,
            targetState = PetState.UNLOCK_GREETING,
            minDurationMs = 1650L,
            maxDurationMs = 2000L,
            cooldownMs = 8_000L,
            weight = 1.1,
            frameIntervalMs = 170L,
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.6),
            keyframes = listOf(
                kf(PetPose.PEEK_BEHIND_CAMERA, PetEmotion.CURIOUS, durationMs = 480L),
                kf(PetPose.JUMPING_JACK_B, PetEmotion.GREETING, prop = PetProp.EXCLAMATION, durationMs = 420L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.NONE, durationMs = 360L)
            )
        )
    )

    val NOTIFICATION_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "notif_alert_look",
            category = BehaviorCategory.NOTIFICATION,
            targetState = PetState.NOTIFICATION_REACT,
            minDurationMs = 1800L,
            maxDurationMs = 2200L,
            cooldownMs = 8_000L,
            weight = 1.2,
            frameIntervalMs = 180L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, prop = PetProp.EXCLAMATION, eyeLook = EyeLookDirection.DOWN, durationMs = 420L),
                kf(PetPose.IDLE, PetEmotion.NEUTRAL, prop = PetProp.EXCLAMATION, eyeLook = EyeLookDirection.DOWN, durationMs = 500L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.CURIOUS, eyeLook = EyeLookDirection.DOWN, durationMs = 420L)
            )
        ),
        BehaviorDefinition(
            id = "notif_envelope",
            category = BehaviorCategory.NOTIFICATION,
            targetState = PetState.NOTIFICATION_REACT,
            minDurationMs = 1900L,
            maxDurationMs = 2300L,
            cooldownMs = 8_000L,
            weight = 1.1,
            frameIntervalMs = 200L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.ENVELOPE, durationMs = 550L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.CURIOUS, prop = PetProp.ENVELOPE, eyeLook = EyeLookDirection.DOWN, durationMs = 550L)
            )
        ),
        BehaviorDefinition(
            id = "notif_binoculars",
            category = BehaviorCategory.NOTIFICATION,
            targetState = PetState.NOTIFICATION_REACT,
            minDurationMs = 1900L,
            maxDurationMs = 2300L,
            cooldownMs = 10_000L,
            weight = 1.0,
            frameIntervalMs = 200L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, prop = PetProp.BINOCULARS, eyeLook = EyeLookDirection.DOWN, durationMs = 600L),
                kf(PetPose.LEAN_CAMERA, PetEmotion.FOCUSED, prop = PetProp.BINOCULARS, eyeLook = EyeLookDirection.DOWN, durationMs = 600L)
            )
        ),
        BehaviorDefinition(
            id = "notif_burst_overwhelmed",
            category = BehaviorCategory.NOTIFICATION,
            targetState = PetState.NOTIFICATION_REACT,
            minDurationMs = 2100L,
            maxDurationMs = 2600L,
            cooldownMs = 12_000L,
            weight = 2.0,
            frameIntervalMs = 160L,
            requiresNotificationBurst = true,
            keyframes = listOf(
                kf(PetPose.EXHAUSTED, PetEmotion.OVERWHELMED, prop = PetProp.SWEAT_DROP_A, secondaryProp = PetProp.EXCLAMATION, durationMs = 240L),
                kf(PetPose.EXHAUSTED, PetEmotion.OVERWHELMED, prop = PetProp.SWEAT_DROP_B, secondaryProp = PetProp.EXCLAMATION, offsetXpx = 1, durationMs = 240L)
            )
        )
    )

    val MUSIC_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "music_chill_nod",
            category = BehaviorCategory.MUSIC,
            targetState = PetState.MUSIC_VIBING,
            minDurationMs = 7000L,
            maxDurationMs = 12000L,
            cooldownMs = 4_000L,
            weight = 1.4,
            frameIntervalMs = 300L,
            moodBoosts = mapOf(DailyMood.RELAXED to 1.4),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.HEADPHONES, secondaryProp = PetProp.MUSIC_NOTE_A, durationMs = 420L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.SINGING, prop = PetProp.HEADPHONES, secondaryProp = PetProp.MUSIC_NOTE_B, durationMs = 420L)
            )
        ),
        BehaviorDefinition(
            id = "music_air_guitar",
            category = BehaviorCategory.MUSIC,
            targetState = PetState.MUSIC_VIBING,
            minDurationMs = 6500L,
            maxDurationMs = 10000L,
            cooldownMs = 6_000L,
            weight = 1.0,
            frameIntervalMs = 280L,
            moodBoosts = mapOf(DailyMood.ACTIVE to 1.5, DailyMood.PLAYFUL to 1.3),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.SINGING, prop = PetProp.HEADPHONES, secondaryProp = PetProp.GUITAR, durationMs = 340L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.HEADPHONES, secondaryProp = PetProp.GUITAR, durationMs = 340L),
                kf(PetPose.IDLE, PetEmotion.PLAYFUL, prop = PetProp.GUITAR, secondaryProp = PetProp.MUSIC_NOTE_A, durationMs = 340L)
            )
        ),
        BehaviorDefinition(
            id = "music_mini_dj",
            category = BehaviorCategory.MUSIC,
            targetState = PetState.MUSIC_VIBING,
            minDurationMs = 6500L,
            maxDurationMs = 10000L,
            cooldownMs = 6_000L,
            weight = 1.0,
            frameIntervalMs = 280L,
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.4),
            keyframes = listOf(
                kf(PetPose.TYPING_LEFT, PetEmotion.FOCUSED, prop = PetProp.HEADPHONES, secondaryProp = PetProp.DJ_DECK, durationMs = 320L),
                kf(PetPose.TYPING_RIGHT, PetEmotion.HAPPY, prop = PetProp.HEADPHONES, secondaryProp = PetProp.DJ_DECK, durationMs = 320L)
            )
        ),
        BehaviorDefinition(
            id = "music_conductor",
            category = BehaviorCategory.MUSIC,
            targetState = PetState.MUSIC_VIBING,
            minDurationMs = 6500L,
            maxDurationMs = 10000L,
            cooldownMs = 6_000L,
            weight = 0.9,
            frameIntervalMs = 300L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.FOCUSED, prop = PetProp.BATON, secondaryProp = PetProp.MUSIC_NOTE_A, durationMs = 360L),
                kf(PetPose.SHADOW_BOX_A, PetEmotion.SINGING, prop = PetProp.BATON, secondaryProp = PetProp.MUSIC_NOTE_B, durationMs = 360L)
            )
        ),
        BehaviorDefinition(
            id = "music_sunglasses_groove",
            category = BehaviorCategory.MUSIC,
            targetState = PetState.MUSIC_VIBING,
            minDurationMs = 7000L,
            maxDurationMs = 11000L,
            cooldownMs = 5_000L,
            weight = 1.1,
            frameIntervalMs = 320L,
            moodBoosts = mapOf(DailyMood.RELAXED to 1.5),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.COOL, prop = PetProp.HEADPHONES, secondaryProp = PetProp.SUNGLASSES, durationMs = 450L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.COOL, prop = PetProp.HEADPHONES, secondaryProp = PetProp.SUNGLASSES, durationMs = 450L)
            )
        )
    )

    val CHARGING_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "charge_lightning_jump",
            category = BehaviorCategory.CHARGING,
            targetState = PetState.CHARGING_REACTION,
            minDurationMs = 3600L,
            maxDurationMs = 4000L,
            cooldownMs = 4_000L,
            weight = 1.2,
            frameIntervalMs = 180L,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.GREETING, prop = PetProp.LIGHTNING_BOLT, durationMs = 320L),
                kf(PetPose.JUMPING_JACK_B, PetEmotion.HAPPY, prop = PetProp.LIGHTNING_BOLT, offsetYpx = -1, durationMs = 320L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.POWER_AURA_A, secondaryProp = PetProp.LIGHTNING_BOLT, durationMs = 360L)
            )
        ),
        BehaviorDefinition(
            id = "charge_power_aura",
            category = BehaviorCategory.CHARGING,
            targetState = PetState.CHARGING_REACTION,
            minDurationMs = 3600L,
            maxDurationMs = 4000L,
            cooldownMs = 4_000L,
            weight = 1.1,
            frameIntervalMs = 170L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.FOCUSED, prop = PetProp.POWER_AURA_A, secondaryProp = PetProp.LIGHTNING_BOLT, durationMs = 240L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.PLAYFUL, prop = PetProp.POWER_AURA_B, secondaryProp = PetProp.LIGHTNING_BOLT, durationMs = 240L)
            )
        ),
        BehaviorDefinition(
            id = "charge_flex",
            category = BehaviorCategory.CHARGING,
            targetState = PetState.CHARGING_REACTION,
            minDurationMs = 3600L,
            maxDurationMs = 4000L,
            cooldownMs = 5_000L,
            weight = 1.0,
            frameIntervalMs = 200L,
            keyframes = listOf(
                kf(PetPose.FLEX_MUSCLES, PetEmotion.COOL, prop = PetProp.LIGHTNING_BOLT, durationMs = 460L),
                kf(PetPose.FLEX_MUSCLES, PetEmotion.GREETING, prop = PetProp.POWER_AURA_A, durationMs = 460L)
            )
        ),
        BehaviorDefinition(
            id = "charge_energy_drink",
            category = BehaviorCategory.CHARGING,
            targetState = PetState.CHARGING_REACTION,
            minDurationMs = 3600L,
            maxDurationMs = 4000L,
            cooldownMs = 5_000L,
            weight = 1.0,
            frameIntervalMs = 190L,
            keyframes = listOf(
                kf(PetPose.DRINKING, PetEmotion.HAPPY, prop = PetProp.ENERGY_DRINK, durationMs = 480L),
                kf(PetPose.DRINKING, PetEmotion.PLAYFUL, prop = PetProp.ENERGY_DRINK, secondaryProp = PetProp.LIGHTNING_BOLT, durationMs = 480L),
                kf(PetPose.FLEX_MUSCLES, PetEmotion.GREETING, prop = PetProp.POWER_AURA_B, durationMs = 520L)
            )
        )
    )

    val READING_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "reading_book",
            category = BehaviorCategory.READING,
            targetState = PetState.READING,
            minDurationMs = 8000L,
            maxDurationMs = 14000L,
            cooldownMs = 3_000L,
            weight = 1.4,
            frameIntervalMs = 260L,
            keyframes = listOf(
                kf(PetPose.READ, PetEmotion.FOCUSED, prop = PetProp.BOOK, eyeLook = EyeLookDirection.DOWN, durationMs = 900L),
                kf(PetPose.SIT, PetEmotion.NEUTRAL, prop = PetProp.BOOK, eyeLook = EyeLookDirection.DOWN, durationMs = 900L)
            )
        ),
        BehaviorDefinition(
            id = "reading_newspaper",
            category = BehaviorCategory.READING,
            targetState = PetState.READING,
            minDurationMs = 8000L,
            maxDurationMs = 13000L,
            cooldownMs = 5_000L,
            weight = 1.0,
            frameIntervalMs = 280L,
            keyframes = listOf(
                kf(PetPose.READ, PetEmotion.NEUTRAL, prop = PetProp.NEWSPAPER, eyeLook = EyeLookDirection.DOWN, durationMs = 1000L),
                kf(PetPose.READ, PetEmotion.CURIOUS, prop = PetProp.NEWSPAPER, eyeLook = EyeLookDirection.LEFT, durationMs = 800L)
            )
        ),
        BehaviorDefinition(
            id = "reading_glasses_nod",
            category = BehaviorCategory.READING,
            targetState = PetState.READING,
            minDurationMs = 8000L,
            maxDurationMs = 13000L,
            cooldownMs = 5_000L,
            weight = 1.1,
            frameIntervalMs = 260L,
            keyframes = listOf(
                kf(PetPose.READ, PetEmotion.FOCUSED, prop = PetProp.BOOK, secondaryProp = PetProp.READING_GLASSES, durationMs = 600L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.BOOK, secondaryProp = PetProp.READING_GLASSES, durationMs = 600L)
            )
        ),
        BehaviorDefinition(
            id = "reading_scroll",
            category = BehaviorCategory.READING,
            targetState = PetState.READING,
            minDurationMs = 8000L,
            maxDurationMs = 13000L,
            cooldownMs = 5_000L,
            weight = 0.9,
            frameIntervalMs = 280L,
            keyframes = listOf(
                kf(PetPose.READ, PetEmotion.CURIOUS, prop = PetProp.SCROLL, durationMs = 850L),
                kf(PetPose.READ, PetEmotion.FOCUSED, prop = PetProp.SCROLL, durationMs = 850L)
            )
        )
    )

    val KEYBOARD_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "kb_bongo_cat",
            category = BehaviorCategory.KEYBOARD,
            targetState = PetState.KEYBOARD_ACTIVE,
            minDurationMs = 6000L,
            maxDurationMs = 10000L,
            cooldownMs = 2_000L,
            weight = 1.4,
            frameIntervalMs = 170L,
            keyframes = listOf(
                kf(PetPose.TYPING_LEFT, PetEmotion.HAPPY, durationMs = 200L),
                kf(PetPose.TYPING_RIGHT, PetEmotion.PLAYFUL, durationMs = 200L)
            )
        ),
        BehaviorDefinition(
            id = "kb_mini_laptop",
            category = BehaviorCategory.KEYBOARD,
            targetState = PetState.KEYBOARD_ACTIVE,
            minDurationMs = 6000L,
            maxDurationMs = 10000L,
            cooldownMs = 3_000L,
            weight = 1.1,
            frameIntervalMs = 180L,
            keyframes = listOf(
                kf(PetPose.TYPING_LEFT, PetEmotion.FOCUSED, prop = PetProp.LAPTOP, durationMs = 220L),
                kf(PetPose.TYPING_RIGHT, PetEmotion.FOCUSED, prop = PetProp.LAPTOP, durationMs = 220L)
            )
        ),
        BehaviorDefinition(
            id = "kb_conductor",
            category = BehaviorCategory.KEYBOARD,
            targetState = PetState.KEYBOARD_ACTIVE,
            minDurationMs = 6000L,
            maxDurationMs = 10000L,
            cooldownMs = 4_000L,
            weight = 0.85,
            frameIntervalMs = 210L,
            keyframes = listOf(
                kf(PetPose.SHADOW_BOX_A, PetEmotion.HAPPY, prop = PetProp.BATON, durationMs = 250L),
                kf(PetPose.IDLE, PetEmotion.SINGING, prop = PetProp.BATON, secondaryProp = PetProp.MUSIC_NOTE_A, durationMs = 250L)
            )
        )
    )

    val SYSTEM_REACTIONS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "sys_doomscroll_shock",
            category = BehaviorCategory.SYSTEM_REACTION,
            targetState = PetState.DOOMSCROLL_SHOCK,
            minDurationMs = 2900L,
            maxDurationMs = 3200L,
            cooldownMs = 12_000L,
            weight = 1.0,
            frameIntervalMs = 170L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.SHOCKED, offsetXpx = -1, durationMs = 220L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.DIZZY, offsetXpx = 1, durationMs = 220L)
            )
        ),
        BehaviorDefinition(
            id = "sys_volume_loud",
            category = BehaviorCategory.SYSTEM_REACTION,
            targetState = PetState.VOLUME_SHOCK,
            minDurationMs = 2600L,
            maxDurationMs = 3200L,
            cooldownMs = 20_000L,
            weight = 1.0,
            frameIntervalMs = 150L,
            keyframes = listOf(
                kf(PetPose.COVER_EARS, PetEmotion.EXHAUSTED, prop = PetProp.SOUND_WAVES, offsetXpx = -1, durationMs = 160L),
                kf(PetPose.COVER_EARS, PetEmotion.EXHAUSTED, prop = PetProp.SOUND_WAVES, offsetXpx = 1, durationMs = 160L)
            )
        ),
        BehaviorDefinition(
            id = "sys_shake_dizzy",
            category = BehaviorCategory.SYSTEM_REACTION,
            targetState = PetState.DIZZY,
            minDurationMs = 2400L,
            maxDurationMs = 3000L,
            cooldownMs = 6_000L,
            weight = 1.0,
            frameIntervalMs = 160L,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.DIZZY, offsetXpx = -1, durationMs = 180L),
                kf(PetPose.IDLE, PetEmotion.DIZZY, offsetXpx = 1, durationMs = 180L)
            )
        )
    )

    val ALL: List<BehaviorDefinition> =
        UNLOCK_VARIANTS +
            NOTIFICATION_VARIANTS +
            MUSIC_VARIANTS +
            CHARGING_VARIANTS +
            READING_VARIANTS +
            KEYBOARD_VARIANTS +
            SYSTEM_REACTIONS
}
