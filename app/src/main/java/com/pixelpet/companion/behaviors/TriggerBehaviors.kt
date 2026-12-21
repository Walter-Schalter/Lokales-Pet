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
 * All trigger & context session pools (Unlock, Notification, Music 8x, Charging 4x,
 * Battery Full 2x, Reading 6x, Keyboard 6x, Social Video 6x, Camera/Torch/BT/Network/Silent,
 * Tilt, Attention, and System Reactions).
 * Every face uses strictly friendly, round, cute expressions (zero furrowed/angry brows).
 */
object TriggerBehaviors {

    private fun kf(
        pose: PetPose,
        emotion: PetEmotion,
        prop: PetProp = PetProp.NONE,
        secondaryProp: PetProp = PetProp.NONE,
        eyeLook: EyeLookDirection = EyeLookDirection.CENTER,
        direction: PetDirection? = null,
        suppressOutfit: Boolean = false,
        isBlinking: Boolean = false,
        offsetXpx: Int = 0,
        offsetYpx: Int = 0,
        durationMs: Long = 240L
    ): BehaviorKeyframe = BehaviorKeyframe(
        appearance = PetAppearance(
            pose = pose,
            emotion = emotion,
            prop = prop,
            secondaryProp = secondaryProp,
            eyeLook = eyeLook,
            suppressOutfit = suppressOutfit,
            isBlinking = isBlinking,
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
            minDurationMs = 1_600L,
            maxDurationMs = 2_000L,
            cooldownMs = 5_000L,
            weight = 1.2,
            frameIntervalMs = 180L,
            moodBoosts = mapOf(DailyMood.ACTIVE to 1.3, DailyMood.PLAYFUL to 1.2),
            keyframes = listOf(
                kf(PetPose.SELFIE_POSE, PetEmotion.GREETING, durationMs = 260L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, durationMs = 260L)
            )
        ),
        BehaviorDefinition(
            id = "unlock_salute",
            category = BehaviorCategory.UNLOCK,
            targetState = PetState.UNLOCK_GREETING,
            minDurationMs = 1_600L,
            maxDurationMs = 1_900L,
            cooldownMs = 5_000L,
            weight = 1.0,
            frameIntervalMs = 180L,
            moodBoosts = mapOf(DailyMood.ACTIVE to 1.4),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, durationMs = 220L),
                kf(PetPose.CURL_DUMBBELL, PetEmotion.COOL, durationMs = 680L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, durationMs = 280L)
            )
        ),
        BehaviorDefinition(
            id = "unlock_backflip",
            category = BehaviorCategory.UNLOCK,
            targetState = PetState.UNLOCK_GREETING,
            minDurationMs = 1_700L,
            maxDurationMs = 2_000L,
            cooldownMs = 8_000L,
            weight = 0.9,
            frameIntervalMs = 170L,
            quietFriendly = false,
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.5),
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.EXCITED, durationMs = 180L),
                kf(PetPose.JUMPING_JACK_B, PetEmotion.GREETING, offsetYpx = -1, durationMs = 220L),
                kf(PetPose.HANDSTAND, PetEmotion.HAPPY, durationMs = 260L),
                kf(PetPose.IDLE, PetEmotion.BIG_GRIN, durationMs = 300L)
            )
        ),
        BehaviorDefinition(
            id = "unlock_rub_eyes_stretch",
            category = BehaviorCategory.UNLOCK,
            targetState = PetState.UNLOCK_GREETING,
            minDurationMs = 1_700L,
            maxDurationMs = 2_000L,
            cooldownMs = 6_000L,
            weight = 1.0,
            frameIntervalMs = 200L,
            moodBoosts = mapOf(DailyMood.SLEEPY to 1.8, DailyMood.RELAXED to 1.4),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.SLEEPY, durationMs = 420L),
                kf(PetPose.STRETCH, PetEmotion.HAPPY, durationMs = 620L),
                kf(PetPose.IDLE, PetEmotion.NEUTRAL, durationMs = 420L)
            )
        ),
        BehaviorDefinition(
            id = "unlock_camera_peek_boo",
            category = BehaviorCategory.UNLOCK,
            targetState = PetState.UNLOCK_GREETING,
            minDurationMs = 1_650L,
            maxDurationMs = 2_000L,
            cooldownMs = 8_000L,
            weight = 1.1,
            frameIntervalMs = 170L,
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.6),
            keyframes = listOf(
                kf(PetPose.PEEK_BEHIND_CAMERA, PetEmotion.CURIOUS, durationMs = 460L),
                kf(PetPose.JUMPING_JACK_B, PetEmotion.GREETING, prop = PetProp.EXCLAMATION, durationMs = 420L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, durationMs = 360L)
            )
        )
    )

    val NOTIFICATION_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "notif_alert_look",
            category = BehaviorCategory.NOTIFICATION,
            targetState = PetState.NOTIFICATION_REACT,
            minDurationMs = 1_800L,
            maxDurationMs = 2_200L,
            cooldownMs = 8_000L,
            weight = 1.2,
            frameIntervalMs = 180L,
            defaultEmote = com.pixelpet.companion.engine.PetEmote.EXCLAMATION,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, prop = PetProp.EXCLAMATION, eyeLook = EyeLookDirection.DOWN, durationMs = 420L),
                kf(PetPose.IDLE, PetEmotion.NEUTRAL, prop = PetProp.EXCLAMATION, eyeLook = EyeLookDirection.DOWN, durationMs = 500L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.CURIOUS, eyeLook = EyeLookDirection.DOWN, durationMs = 420L)
            )
        ),
        BehaviorDefinition(
            id = "notif_banner_peek",
            category = BehaviorCategory.NOTIFICATION,
            targetState = PetState.NOTIFICATION_REACT,
            minDurationMs = 2_000L,
            maxDurationMs = 2_400L,
            cooldownMs = 8_000L,
            weight = 2.2,
            frameIntervalMs = 180L,
            loopKeyframes = false,
            defaultEmote = com.pixelpet.companion.engine.PetEmote.EXCLAMATION,
            keyframes = listOf(
                kf(PetPose.WALK_A, PetEmotion.ATTENTIVE, durationMs = 360L),
                kf(PetPose.PEEK_BANNER_DOWN, PetEmotion.CURIOUS, eyeLook = EyeLookDirection.DOWN, durationMs = 1_200L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, durationMs = 600L)
            )
        ),
        BehaviorDefinition(
            id = "notif_envelope",
            category = BehaviorCategory.NOTIFICATION,
            targetState = PetState.NOTIFICATION_REACT,
            minDurationMs = 1_900L,
            maxDurationMs = 2_300L,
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
            minDurationMs = 1_900L,
            maxDurationMs = 2_300L,
            cooldownMs = 10_000L,
            weight = 1.0,
            frameIntervalMs = 200L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, prop = PetProp.BINOCULARS, eyeLook = EyeLookDirection.DOWN, durationMs = 600L),
                kf(PetPose.LEAN_CAMERA, PetEmotion.ATTENTIVE, prop = PetProp.BINOCULARS, eyeLook = EyeLookDirection.DOWN, durationMs = 600L)
            )
        ),
        BehaviorDefinition(
            id = "notif_burst_overwhelmed",
            category = BehaviorCategory.NOTIFICATION,
            targetState = PetState.NOTIFICATION_REACT,
            minDurationMs = 2_100L,
            maxDurationMs = 2_600L,
            cooldownMs = 12_000L,
            weight = 2.0,
            frameIntervalMs = 160L,
            requiresNotificationBurst = true,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.SHOCKED, prop = PetProp.SWEAT_DROP_A, secondaryProp = PetProp.EXCLAMATION, durationMs = 240L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.DIZZY, prop = PetProp.SWEAT_DROP_B, secondaryProp = PetProp.EXCLAMATION, offsetXpx = 1, durationMs = 240L)
            )
        )
    )

    // 8 Music variants with 25-45s session rotation & calm cadence
    val MUSIC_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "music_chill_nod",
            category = BehaviorCategory.MUSIC,
            targetState = PetState.MUSIC_VIBING,
            minDurationMs = 25_000L,
            maxDurationMs = 42_000L,
            cooldownMs = 8_000L,
            weight = 1.3,
            frameIntervalMs = 300L,
            defaultEmote = com.pixelpet.companion.engine.PetEmote.MUSIC_NOTE,
            moodBoosts = mapOf(DailyMood.RELAXED to 1.4),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.HEADPHONES, secondaryProp = PetProp.MUSIC_NOTE_A, durationMs = 420L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.SINGING, prop = PetProp.HEADPHONES, secondaryProp = PetProp.MUSIC_NOTE_B, durationMs = 420L)
            )
        ),
        BehaviorDefinition(
            id = "music_boombox",
            category = BehaviorCategory.MUSIC,
            targetState = PetState.MUSIC_VIBING,
            minDurationMs = 25_000L,
            maxDurationMs = 40_000L,
            cooldownMs = 10_000L,
            weight = 1.1,
            frameIntervalMs = 290L,
            quietFriendly = false,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.STAR_EYES, prop = PetProp.BOOMBOX, secondaryProp = PetProp.MUSIC_NOTE_A, durationMs = 380L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.BOOMBOX, secondaryProp = PetProp.MUSIC_NOTE_B, durationMs = 380L)
            )
        ),
        BehaviorDefinition(
            id = "music_singing_mic",
            category = BehaviorCategory.MUSIC,
            targetState = PetState.MUSIC_VIBING,
            minDurationMs = 25_000L,
            maxDurationMs = 40_000L,
            cooldownMs = 10_000L,
            weight = 1.1,
            frameIntervalMs = 290L,
            defaultEmote = com.pixelpet.companion.engine.PetEmote.MUSIC_NOTE,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.SINGING, prop = PetProp.MICROPHONE, secondaryProp = PetProp.MUSIC_NOTE_A, durationMs = 360L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.MICROPHONE, secondaryProp = PetProp.MUSIC_NOTE_B, durationMs = 360L)
            )
        ),
        BehaviorDefinition(
            id = "music_bongos",
            category = BehaviorCategory.MUSIC,
            targetState = PetState.MUSIC_VIBING,
            minDurationMs = 25_000L,
            maxDurationMs = 40_000L,
            cooldownMs = 10_000L,
            weight = 1.1,
            frameIntervalMs = 280L,
            quietFriendly = false,
            keyframes = listOf(
                kf(PetPose.TYPING_LEFT, PetEmotion.HAPPY, prop = PetProp.BONGOS, durationMs = 300L),
                kf(PetPose.TYPING_RIGHT, PetEmotion.EXCITED, prop = PetProp.BONGOS, secondaryProp = PetProp.MUSIC_NOTE_A, durationMs = 300L)
            )
        ),
        BehaviorDefinition(
            id = "music_air_guitar",
            category = BehaviorCategory.MUSIC,
            targetState = PetState.MUSIC_VIBING,
            minDurationMs = 25_000L,
            maxDurationMs = 40_000L,
            cooldownMs = 10_000L,
            weight = 1.0,
            frameIntervalMs = 280L,
            quietFriendly = false,
            moodBoosts = mapOf(DailyMood.ACTIVE to 1.4, DailyMood.PLAYFUL to 1.3),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.EXCITED, prop = PetProp.HEADPHONES, secondaryProp = PetProp.GUITAR, durationMs = 340L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.SINGING, prop = PetProp.HEADPHONES, secondaryProp = PetProp.GUITAR, durationMs = 340L)
            )
        ),
        BehaviorDefinition(
            id = "music_mini_dj",
            category = BehaviorCategory.MUSIC,
            targetState = PetState.MUSIC_VIBING,
            minDurationMs = 25_000L,
            maxDurationMs = 42_000L,
            cooldownMs = 10_000L,
            weight = 1.0,
            frameIntervalMs = 280L,
            moodBoosts = mapOf(DailyMood.PLAYFUL to 1.3),
            keyframes = listOf(
                kf(PetPose.TYPING_LEFT, PetEmotion.ATTENTIVE, prop = PetProp.HEADPHONES, secondaryProp = PetProp.DJ_DECK, durationMs = 320L),
                kf(PetPose.TYPING_RIGHT, PetEmotion.HAPPY, prop = PetProp.HEADPHONES, secondaryProp = PetProp.DJ_DECK, durationMs = 320L)
            )
        ),
        BehaviorDefinition(
            id = "music_conductor",
            category = BehaviorCategory.MUSIC,
            targetState = PetState.MUSIC_VIBING,
            minDurationMs = 25_000L,
            maxDurationMs = 42_000L,
            cooldownMs = 10_000L,
            weight = 0.95,
            frameIntervalMs = 300L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, prop = PetProp.BATON, secondaryProp = PetProp.MUSIC_NOTE_A, durationMs = 360L),
                kf(PetPose.SHADOW_BOX_A, PetEmotion.SINGING, prop = PetProp.BATON, secondaryProp = PetProp.MUSIC_NOTE_B, durationMs = 360L)
            )
        ),
        BehaviorDefinition(
            id = "music_sunglasses_chill",
            category = BehaviorCategory.MUSIC,
            targetState = PetState.MUSIC_VIBING,
            minDurationMs = 25_000L,
            maxDurationMs = 44_000L,
            cooldownMs = 10_000L,
            weight = 1.1,
            frameIntervalMs = 320L,
            moodBoosts = mapOf(DailyMood.RELAXED to 1.5),
            keyframes = listOf(
                kf(PetPose.LYING_BELLY, PetEmotion.COOL, prop = PetProp.SUNGLASSES, secondaryProp = PetProp.MUSIC_NOTE_A, durationMs = 520L),
                kf(PetPose.LYING_BELLY_KICK, PetEmotion.RELAXED_CLOSED, prop = PetProp.SUNGLASSES, secondaryProp = PetProp.MUSIC_NOTE_B, durationMs = 520L)
            )
        )
    )

    val CHARGING_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "charge_lightning_jump",
            category = BehaviorCategory.CHARGING,
            targetState = PetState.CHARGING_REACTION,
            minDurationMs = 3_600L,
            maxDurationMs = 4_000L,
            cooldownMs = 4_000L,
            weight = 1.2,
            frameIntervalMs = 180L,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.GREETING, prop = PetProp.LIGHTNING_BOLT, durationMs = 320L),
                kf(PetPose.JUMPING_JACK_B, PetEmotion.HAPPY, prop = PetProp.LIGHTNING_BOLT, offsetYpx = -1, durationMs = 320L),
                kf(PetPose.IDLE, PetEmotion.EXCITED, prop = PetProp.POWER_AURA_A, secondaryProp = PetProp.LIGHTNING_BOLT, durationMs = 360L)
            )
        ),
        BehaviorDefinition(
            id = "charge_power_aura",
            category = BehaviorCategory.CHARGING,
            targetState = PetState.CHARGING_REACTION,
            minDurationMs = 3_600L,
            maxDurationMs = 4_000L,
            cooldownMs = 4_000L,
            weight = 1.1,
            frameIntervalMs = 170L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, prop = PetProp.POWER_AURA_A, secondaryProp = PetProp.LIGHTNING_BOLT, durationMs = 240L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.EXCITED, prop = PetProp.POWER_AURA_B, secondaryProp = PetProp.LIGHTNING_BOLT, durationMs = 240L)
            )
        ),
        BehaviorDefinition(
            id = "charge_flex",
            category = BehaviorCategory.CHARGING,
            targetState = PetState.CHARGING_REACTION,
            minDurationMs = 3_600L,
            maxDurationMs = 4_000L,
            cooldownMs = 5_000L,
            weight = 1.0,
            frameIntervalMs = 200L,
            keyframes = listOf(
                kf(PetPose.FLEX_MUSCLES, PetEmotion.BIG_GRIN, prop = PetProp.LIGHTNING_BOLT, durationMs = 460L),
                kf(PetPose.FLEX_MUSCLES, PetEmotion.GREETING, prop = PetProp.POWER_AURA_A, durationMs = 460L)
            )
        ),
        BehaviorDefinition(
            id = "charge_energy_drink",
            category = BehaviorCategory.CHARGING,
            targetState = PetState.CHARGING_REACTION,
            minDurationMs = 3_600L,
            maxDurationMs = 4_000L,
            cooldownMs = 5_000L,
            weight = 1.0,
            frameIntervalMs = 190L,
            keyframes = listOf(
                kf(PetPose.DRINKING, PetEmotion.HAPPY, prop = PetProp.ENERGY_DRINK, durationMs = 480L),
                kf(PetPose.DRINKING, PetEmotion.EXCITED, prop = PetProp.ENERGY_DRINK, secondaryProp = PetProp.LIGHTNING_BOLT, durationMs = 480L),
                kf(PetPose.FLEX_MUSCLES, PetEmotion.BIG_GRIN, prop = PetProp.POWER_AURA_B, durationMs = 520L)
            )
        )
    )

    val BATTERY_FULL_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "battery_full_confetti",
            category = BehaviorCategory.BATTERY_FULL,
            targetState = PetState.BATTERY_FULL,
            minDurationMs = 3_600L,
            maxDurationMs = 4_200L,
            cooldownMs = 60_000L,
            weight = 1.2,
            frameIntervalMs = 200L,
            defaultEmote = com.pixelpet.companion.engine.PetEmote.STAR,
            keyframes = listOf(
                kf(PetPose.JUMPING_JACK_B, PetEmotion.EXCITED, prop = PetProp.CONFETTI_A, offsetYpx = -1, durationMs = 320L),
                kf(PetPose.IDLE, PetEmotion.BIG_GRIN, prop = PetProp.CONFETTI_B, durationMs = 320L)
            )
        ),
        BehaviorDefinition(
            id = "battery_full_lightbulb",
            category = BehaviorCategory.BATTERY_FULL,
            targetState = PetState.BATTERY_FULL,
            minDurationMs = 3_600L,
            maxDurationMs = 4_200L,
            cooldownMs = 60_000L,
            weight = 1.1,
            frameIntervalMs = 220L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.LIGHTBULB_ON, durationMs = 420L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.BIG_GRIN, prop = PetProp.LIGHTBULB_ON, secondaryProp = PetProp.POWER_AURA_A, durationMs = 420L)
            )
        )
    )

    // 6 Reading variants with 25-45s session rotation
    val READING_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "reading_book",
            category = BehaviorCategory.READING,
            targetState = PetState.READING,
            minDurationMs = 25_000L,
            maxDurationMs = 42_000L,
            cooldownMs = 8_000L,
            weight = 1.3,
            frameIntervalMs = 280L,
            keyframes = listOf(
                kf(PetPose.READ, PetEmotion.ATTENTIVE, prop = PetProp.BOOK, eyeLook = EyeLookDirection.DOWN, durationMs = 900L),
                kf(PetPose.SIT, PetEmotion.NEUTRAL, prop = PetProp.BOOK, eyeLook = EyeLookDirection.DOWN, durationMs = 900L)
            )
        ),
        BehaviorDefinition(
            id = "reading_glasses_nod",
            category = BehaviorCategory.READING,
            targetState = PetState.READING,
            minDurationMs = 25_000L,
            maxDurationMs = 42_000L,
            cooldownMs = 10_000L,
            weight = 1.1,
            frameIntervalMs = 280L,
            keyframes = listOf(
                kf(PetPose.READ, PetEmotion.ATTENTIVE, prop = PetProp.BOOK, secondaryProp = PetProp.READING_GLASSES, durationMs = 600L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.BOOK, secondaryProp = PetProp.READING_GLASSES, durationMs = 600L)
            )
        ),
        BehaviorDefinition(
            id = "reading_coffee_tea",
            category = BehaviorCategory.READING,
            targetState = PetState.READING,
            minDurationMs = 25_000L,
            maxDurationMs = 44_000L,
            cooldownMs = 10_000L,
            weight = 1.1,
            frameIntervalMs = 290L,
            keyframes = listOf(
                kf(PetPose.READ, PetEmotion.RELAXED_CLOSED, prop = PetProp.BOOK, secondaryProp = PetProp.COFFEE_CUP, durationMs = 700L),
                kf(PetPose.DRINKING, PetEmotion.BLUSH, prop = PetProp.COFFEE_CUP, secondaryProp = PetProp.COFFEE_STEAM, durationMs = 600L)
            )
        ),
        BehaviorDefinition(
            id = "reading_belly_kick",
            category = BehaviorCategory.READING,
            targetState = PetState.READING,
            minDurationMs = 25_000L,
            maxDurationMs = 44_000L,
            cooldownMs = 10_000L,
            weight = 1.15,
            frameIntervalMs = 280L,
            keyframes = listOf(
                kf(PetPose.LYING_BELLY, PetEmotion.HAPPY, prop = PetProp.BOOK, durationMs = 520L),
                kf(PetPose.LYING_BELLY_KICK, PetEmotion.BLUSH, prop = PetProp.BOOK, durationMs = 520L)
            )
        ),
        BehaviorDefinition(
            id = "reading_scroll",
            category = BehaviorCategory.READING,
            targetState = PetState.READING,
            minDurationMs = 25_000L,
            maxDurationMs = 40_000L,
            cooldownMs = 10_000L,
            weight = 0.95,
            frameIntervalMs = 290L,
            keyframes = listOf(
                kf(PetPose.READ, PetEmotion.CURIOUS, prop = PetProp.SCROLL, durationMs = 850L),
                kf(PetPose.READ, PetEmotion.ATTENTIVE, prop = PetProp.SCROLL, durationMs = 850L)
            )
        ),
        BehaviorDefinition(
            id = "reading_plot_twist",
            category = BehaviorCategory.READING,
            targetState = PetState.READING,
            minDurationMs = 25_000L,
            maxDurationMs = 38_000L,
            cooldownMs = 12_000L,
            weight = 1.0,
            frameIntervalMs = 260L,
            defaultEmote = com.pixelpet.companion.engine.PetEmote.EXCLAMATION,
            keyframes = listOf(
                kf(PetPose.READ, PetEmotion.ATTENTIVE, prop = PetProp.BOOK, durationMs = 1_400L),
                kf(PetPose.IDLE, PetEmotion.SHOCKED, prop = PetProp.BOOK, secondaryProp = PetProp.EXCLAMATION, durationMs = 900L),
                kf(PetPose.READ, PetEmotion.EXCITED, prop = PetProp.BOOK, durationMs = 1_100L)
            )
        )
    )

    // 6 Keyboard variants (calm fixed perch above input bar, 25-42s rotation)
    val KEYBOARD_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "kb_bongo_cat",
            category = BehaviorCategory.KEYBOARD,
            targetState = PetState.KEYBOARD_ACTIVE,
            minDurationMs = 25_000L,
            maxDurationMs = 40_000L,
            cooldownMs = 6_000L,
            weight = 1.3,
            frameIntervalMs = 170L,
            keyframes = listOf(
                kf(PetPose.TYPING_LEFT, PetEmotion.HAPPY, durationMs = 200L),
                kf(PetPose.TYPING_RIGHT, PetEmotion.EXCITED, durationMs = 200L)
            )
        ),
        BehaviorDefinition(
            id = "kb_mini_laptop",
            category = BehaviorCategory.KEYBOARD,
            targetState = PetState.KEYBOARD_ACTIVE,
            minDurationMs = 25_000L,
            maxDurationMs = 40_000L,
            cooldownMs = 6_000L,
            weight = 1.15,
            frameIntervalMs = 180L,
            keyframes = listOf(
                kf(PetPose.TYPING_LEFT, PetEmotion.ATTENTIVE, prop = PetProp.LAPTOP, durationMs = 220L),
                kf(PetPose.TYPING_RIGHT, PetEmotion.HAPPY, prop = PetProp.LAPTOP, durationMs = 220L)
            )
        ),
        BehaviorDefinition(
            id = "kb_quill_notepad",
            category = BehaviorCategory.KEYBOARD,
            targetState = PetState.KEYBOARD_ACTIVE,
            minDurationMs = 25_000L,
            maxDurationMs = 40_000L,
            cooldownMs = 8_000L,
            weight = 1.1,
            frameIntervalMs = 200L,
            keyframes = listOf(
                kf(PetPose.READ, PetEmotion.ATTENTIVE, prop = PetProp.QUILL_NOTEPAD, offsetXpx = 0, durationMs = 240L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.QUILL_NOTEPAD, offsetXpx = 1, durationMs = 240L)
            )
        ),
        BehaviorDefinition(
            id = "kb_peek_down_keys",
            category = BehaviorCategory.KEYBOARD,
            targetState = PetState.KEYBOARD_ACTIVE,
            minDurationMs = 25_000L,
            maxDurationMs = 38_000L,
            cooldownMs = 8_000L,
            weight = 1.0,
            frameIntervalMs = 240L,
            keyframes = listOf(
                kf(PetPose.PEEK_BEHIND_CAMERA, PetEmotion.NEUTRAL, eyeLook = EyeLookDirection.LEFT, durationMs = 360L),
                kf(PetPose.PEEK_BEHIND_CAMERA, PetEmotion.NEUTRAL, eyeLook = EyeLookDirection.DOWN, durationMs = 360L),
                kf(PetPose.PEEK_BEHIND_CAMERA, PetEmotion.NEUTRAL, eyeLook = EyeLookDirection.RIGHT, durationMs = 360L)
            )
        ),
        BehaviorDefinition(
            id = "kb_cheerleader",
            category = BehaviorCategory.KEYBOARD,
            targetState = PetState.KEYBOARD_ACTIVE,
            minDurationMs = 25_000L,
            maxDurationMs = 38_000L,
            cooldownMs = 8_000L,
            weight = 1.0,
            frameIntervalMs = 200L,
            quietFriendly = false,
            keyframes = listOf(
                kf(PetPose.JUMPING_JACK_A, PetEmotion.EXCITED, prop = PetProp.POMPOMS, durationMs = 240L),
                kf(PetPose.JUMPING_JACK_B, PetEmotion.BIG_GRIN, prop = PetProp.POMPOMS, durationMs = 240L)
            )
        ),
        BehaviorDefinition(
            id = "kb_conductor",
            category = BehaviorCategory.KEYBOARD,
            targetState = PetState.KEYBOARD_ACTIVE,
            minDurationMs = 25_000L,
            maxDurationMs = 40_000L,
            cooldownMs = 8_000L,
            weight = 0.95,
            frameIntervalMs = 210L,
            keyframes = listOf(
                kf(PetPose.SHADOW_BOX_A, PetEmotion.HAPPY, prop = PetProp.BATON, durationMs = 250L),
                kf(PetPose.IDLE, PetEmotion.SINGING, prop = PetProp.BATON, secondaryProp = PetProp.MUSIC_NOTE_A, durationMs = 250L)
            )
        )
    )

    // 6 Social Media / Portrait Video variants (ALL anchored firmly on Camera Homebase, 25-42s rotation)
    val SOCIAL_VIDEO_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "social_popcorn",
            category = BehaviorCategory.SOCIAL_VIDEO,
            targetState = PetState.SOCIAL_VIDEO_MODE,
            minDurationMs = 25_000L,
            maxDurationMs = 42_000L,
            cooldownMs = 8_000L,
            weight = 1.3,
            frameIntervalMs = 310L,
            keyframes = listOf(
                kf(PetPose.SIT, PetEmotion.HAPPY, prop = PetProp.POPCORN_BAG, durationMs = 450L),
                kf(PetPose.EATING, PetEmotion.EXCITED, prop = PetProp.POPCORN_BAG, durationMs = 450L)
            )
        ),
        BehaviorDefinition(
            id = "social_soda_straw",
            category = BehaviorCategory.SOCIAL_VIDEO,
            targetState = PetState.SOCIAL_VIDEO_MODE,
            minDurationMs = 25_000L,
            maxDurationMs = 42_000L,
            cooldownMs = 8_000L,
            weight = 1.1,
            frameIntervalMs = 310L,
            keyframes = listOf(
                kf(PetPose.DRINKING, PetEmotion.HAPPY, prop = PetProp.SODA_STRAW, durationMs = 520L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.BLUSH, prop = PetProp.SODA_STRAW, durationMs = 480L)
            )
        ),
        BehaviorDefinition(
            id = "social_cinema_3d",
            category = BehaviorCategory.SOCIAL_VIDEO,
            targetState = PetState.SOCIAL_VIDEO_MODE,
            minDurationMs = 25_000L,
            maxDurationMs = 42_000L,
            cooldownMs = 8_000L,
            weight = 1.1,
            frameIntervalMs = 300L,
            keyframes = listOf(
                kf(PetPose.SIT, PetEmotion.CURIOUS, prop = PetProp.CINEMA_3D_GLASSES, eyeLook = EyeLookDirection.DOWN, durationMs = 650L),
                kf(PetPose.IDLE, PetEmotion.EXCITED, prop = PetProp.CINEMA_3D_GLASSES, eyeLook = EyeLookDirection.DOWN, durationMs = 550L)
            )
        ),
        BehaviorDefinition(
            id = "social_like_pop",
            category = BehaviorCategory.SOCIAL_VIDEO,
            targetState = PetState.SOCIAL_VIDEO_MODE,
            minDurationMs = 25_000L,
            maxDurationMs = 40_000L,
            cooldownMs = 8_000L,
            weight = 1.1,
            frameIntervalMs = 280L,
            defaultEmote = com.pixelpet.companion.engine.PetEmote.HEART,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.HEART, durationMs = 520L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.BIG_GRIN, prop = PetProp.THUMBS_UP, durationMs = 520L)
            )
        ),
        BehaviorDefinition(
            id = "social_pillow_chill",
            category = BehaviorCategory.SOCIAL_VIDEO,
            targetState = PetState.SOCIAL_VIDEO_MODE,
            minDurationMs = 25_000L,
            maxDurationMs = 44_000L,
            cooldownMs = 8_000L,
            weight = 1.15,
            frameIntervalMs = 320L,
            keyframes = listOf(
                kf(PetPose.LYING_BELLY, PetEmotion.RELAXED_CLOSED, prop = PetProp.PIXEL_PILLOW, durationMs = 700L),
                kf(PetPose.LYING_BELLY_KICK, PetEmotion.HAPPY, prop = PetProp.PIXEL_PILLOW, durationMs = 600L)
            )
        ),
        BehaviorDefinition(
            id = "social_giggle_hop",
            category = BehaviorCategory.SOCIAL_VIDEO,
            targetState = PetState.SOCIAL_VIDEO_MODE,
            minDurationMs = 25_000L,
            maxDurationMs = 38_000L,
            cooldownMs = 8_000L,
            weight = 1.0,
            frameIntervalMs = 250L,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, durationMs = 320L),
                kf(PetPose.JUMPING_JACK_B, PetEmotion.BIG_GRIN, offsetYpx = -1, durationMs = 280L)
            )
        )
    )

    // Hardware Triggers
    val HARDWARE_CAMERA_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "cam_selfie_peace",
            category = BehaviorCategory.HARDWARE_CAMERA,
            targetState = PetState.CAMERA_SELFIE_POSE,
            minDurationMs = 4_000L,
            maxDurationMs = 7_000L,
            cooldownMs = 4_000L,
            weight = 1.3,
            frameIntervalMs = 240L,
            keyframes = listOf(
                kf(PetPose.SELFIE_POSE, PetEmotion.BIG_GRIN, durationMs = 600L),
                kf(PetPose.SELFIE_POSE, PetEmotion.GREETING, durationMs = 500L)
            )
        ),
        BehaviorDefinition(
            id = "cam_selfie_groom",
            category = BehaviorCategory.HARDWARE_CAMERA,
            targetState = PetState.CAMERA_SELFIE_POSE,
            minDurationMs = 4_000L,
            maxDurationMs = 6_500L,
            cooldownMs = 4_000L,
            weight = 1.1,
            frameIntervalMs = 240L,
            keyframes = listOf(
                kf(PetPose.SHY_COVER, PetEmotion.BLUSH, durationMs = 420L),
                kf(PetPose.IDLE, PetEmotion.BIG_GRIN, prop = PetProp.HEART, durationMs = 540L)
            )
        ),
        BehaviorDefinition(
            id = "cam_back_snap",
            category = BehaviorCategory.HARDWARE_CAMERA,
            targetState = PetState.CAMERA_SNAP,
            minDurationMs = 4_000L,
            maxDurationMs = 7_000L,
            cooldownMs = 4_000L,
            weight = 1.0,
            frameIntervalMs = 240L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, prop = PetProp.MINI_CAMERA, durationMs = 580L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.EXCITED, prop = PetProp.MINI_CAMERA, secondaryProp = PetProp.CAMERA_FLASH, durationMs = 360L)
            )
        )
    )

    val HARDWARE_TORCH_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "torch_sunglasses",
            category = BehaviorCategory.HARDWARE_TORCH,
            targetState = PetState.TORCH_REACTION,
            minDurationMs = 5_000L,
            maxDurationMs = 8_000L,
            cooldownMs = 4_000L,
            weight = 1.2,
            frameIntervalMs = 260L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.COOL, prop = PetProp.SUNGLASSES, durationMs = 650L),
                kf(PetPose.LEAN_CAMERA, PetEmotion.HAPPY, prop = PetProp.SUNGLASSES, durationMs = 650L)
            )
        ),
        BehaviorDefinition(
            id = "torch_lantern",
            category = BehaviorCategory.HARDWARE_TORCH,
            targetState = PetState.TORCH_REACTION,
            minDurationMs = 5_000L,
            maxDurationMs = 8_000L,
            cooldownMs = 4_000L,
            weight = 1.1,
            frameIntervalMs = 240L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, prop = PetProp.LANTERN_A, durationMs = 380L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.LANTERN_B, durationMs = 380L)
            )
        )
    )

    val HARDWARE_BLUETOOTH_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "bt_headphones_ready",
            category = BehaviorCategory.HARDWARE_BLUETOOTH,
            targetState = PetState.BLUETOOTH_READY,
            minDurationMs = 3_000L,
            maxDurationMs = 3_600L,
            cooldownMs = 15_000L,
            weight = 1.0,
            frameIntervalMs = 210L,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.EXCITED, prop = PetProp.HEADPHONES, durationMs = 360L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.HEADPHONES, secondaryProp = PetProp.MUSIC_NOTE_A, durationMs = 420L)
            )
        )
    )

    val HARDWARE_CONNECTIVITY_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "airplane_pilot_goggles",
            category = BehaviorCategory.HARDWARE_CONNECTIVITY,
            targetState = PetState.AIRPLANE_MODE,
            minDurationMs = 4_500L,
            maxDurationMs = 6_500L,
            cooldownMs = 12_000L,
            weight = 1.2,
            frameIntervalMs = 240L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.PILOT_GOGGLES, durationMs = 520L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.EXCITED, prop = PetProp.PILOT_GOGGLES, durationMs = 520L)
            )
        ),
        BehaviorDefinition(
            id = "airplane_paper_plane",
            category = BehaviorCategory.HARDWARE_CONNECTIVITY,
            targetState = PetState.AIRPLANE_MODE,
            minDurationMs = 4_500L,
            maxDurationMs = 6_500L,
            cooldownMs = 12_000L,
            weight = 1.1,
            frameIntervalMs = 220L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.PAPER_PLANE_OUT, durationMs = 480L),
                kf(PetPose.SHADOW_BOX_B, PetEmotion.GREETING, prop = PetProp.PAPER_PLANE_OUT, durationMs = 480L)
            )
        ),
        BehaviorDefinition(
            id = "net_signal_search",
            category = BehaviorCategory.HARDWARE_CONNECTIVITY,
            targetState = PetState.NETWORK_LOST,
            minDurationMs = 3_200L,
            maxDurationMs = 4_000L,
            cooldownMs = 20_000L,
            weight = 1.0,
            frameIntervalMs = 240L,
            defaultEmote = com.pixelpet.companion.engine.PetEmote.QUESTION,
            keyframes = listOf(
                kf(PetPose.KNOCK_GLASS, PetEmotion.CURIOUS, prop = PetProp.ANTENNA_SEARCH, secondaryProp = PetProp.QUESTION_MARK, direction = PetDirection.RIGHT, durationMs = 480L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.ATTENTIVE, prop = PetProp.ANTENNA_SEARCH, secondaryProp = PetProp.QUESTION_MARK, direction = PetDirection.RIGHT, durationMs = 480L)
            )
        )
    )

    val HARDWARE_QUIET_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "sys_shush_quiet",
            category = BehaviorCategory.HARDWARE_QUIET,
            targetState = PetState.QUIET_SHUSH,
            minDurationMs = 2_600L,
            maxDurationMs = 3_200L,
            cooldownMs = 15_000L,
            weight = 1.0,
            frameIntervalMs = 260L,
            keyframes = listOf(
                kf(PetPose.SHUSH_FINGER, PetEmotion.SHUSH, durationMs = 600L),
                kf(PetPose.SHUSH_FINGER, PetEmotion.RELAXED_CLOSED, durationMs = 600L)
            )
        )
    )

    val TILT_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "tilt_brace_left",
            category = BehaviorCategory.TILT,
            targetState = PetState.TILT_REACTION,
            minDurationMs = 1_300L,
            maxDurationMs = 1_700L,
            cooldownMs = 4_000L,
            weight = 1.0,
            frameIntervalMs = 180L,
            keyframes = listOf(
                kf(PetPose.LEAN_CAMERA, PetEmotion.CURIOUS, direction = PetDirection.LEFT, offsetXpx = -2, durationMs = 360L),
                kf(PetPose.CLING_PANIC, PetEmotion.SHOCKED, direction = PetDirection.LEFT, offsetXpx = -3, durationMs = 480L)
            )
        ),
        BehaviorDefinition(
            id = "tilt_brace_right",
            category = BehaviorCategory.TILT,
            targetState = PetState.TILT_REACTION,
            minDurationMs = 1_300L,
            maxDurationMs = 1_700L,
            cooldownMs = 4_000L,
            weight = 1.0,
            frameIntervalMs = 180L,
            keyframes = listOf(
                kf(PetPose.LEAN_CAMERA, PetEmotion.CURIOUS, direction = PetDirection.RIGHT, offsetXpx = 2, durationMs = 360L),
                kf(PetPose.CLING_PANIC, PetEmotion.SHOCKED, direction = PetDirection.RIGHT, offsetXpx = 3, durationMs = 480L)
            )
        )
    )

    val ATTENTION_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "sys_glass_knock",
            category = BehaviorCategory.ATTENTION,
            targetState = PetState.GLASS_KNOCK,
            minDurationMs = 3_000L,
            maxDurationMs = 3_600L,
            cooldownMs = 90_000L,
            weight = 1.0,
            frameIntervalMs = 200L,
            defaultEmote = com.pixelpet.companion.engine.PetEmote.QUESTION,
            keyframes = listOf(
                kf(PetPose.KNOCK_GLASS, PetEmotion.CURIOUS, prop = PetProp.KNOCK_RING, durationMs = 280L),
                kf(PetPose.IDLE, PetEmotion.GREETING, prop = PetProp.QUESTION_MARK, durationMs = 380L),
                kf(PetPose.KNOCK_GLASS, PetEmotion.HAPPY, prop = PetProp.KNOCK_RING, durationMs = 280L)
            )
        ),
        BehaviorDefinition(
            id = "late_night_empathy",
            category = BehaviorCategory.ATTENTION,
            targetState = PetState.LATE_NIGHT_EMPATHY,
            minDurationMs = 5_800L,
            maxDurationMs = 7_200L,
            cooldownMs = 45_000L,
            weight = 1.0,
            frameIntervalMs = 280L,
            defaultEmote = com.pixelpet.companion.engine.PetEmote.ZZZ,
            keyframes = listOf(
                kf(PetPose.SIT, PetEmotion.SLEEPY, prop = PetProp.NIGHT_CAP, isBlinking = true, durationMs = 600L),
                kf(PetPose.STRETCH, PetEmotion.YAWN, prop = PetProp.NIGHT_CAP, durationMs = 900L),
                kf(PetPose.SIT, PetEmotion.BLUSH, prop = PetProp.NIGHT_CAP, secondaryProp = PetProp.PIXEL_PILLOW, durationMs = 1_100L),
                kf(PetPose.SLEEP, PetEmotion.SLEEPY, prop = PetProp.NIGHT_CAP, secondaryProp = PetProp.ZZZ_SMALL, durationMs = 900L)
            )
        )
    )

    val SYSTEM_REACTIONS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            // Neutral on purpose: it just sits down and follows along, no shock, no reminder.
            id = "sys_scroll_along",
            category = BehaviorCategory.SYSTEM_REACTION,
            targetState = PetState.SCROLL_ALONG,
            minDurationMs = 3_800L,
            maxDurationMs = 4_400L,
            cooldownMs = 45L * 60_000L,
            weight = 1.0,
            frameIntervalMs = 260L,
            keyframes = listOf(
                kf(PetPose.SIT, PetEmotion.NEUTRAL, eyeLook = EyeLookDirection.DOWN, durationMs = 1_400L),
                kf(PetPose.SIT, PetEmotion.NEUTRAL, durationMs = 600L)
            )
        ),
        BehaviorDefinition(
            id = "sys_volume_loud",
            category = BehaviorCategory.SYSTEM_REACTION,
            targetState = PetState.VOLUME_SHOCK,
            minDurationMs = 2_600L,
            maxDurationMs = 3_200L,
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
            minDurationMs = 2_400L,
            maxDurationMs = 3_000L,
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
            BATTERY_FULL_VARIANTS +
            READING_VARIANTS +
            KEYBOARD_VARIANTS +
            SOCIAL_VIDEO_VARIANTS +
            HARDWARE_CAMERA_VARIANTS +
            HARDWARE_TORCH_VARIANTS +
            HARDWARE_BLUETOOTH_VARIANTS +
            HARDWARE_CONNECTIVITY_VARIANTS +
            HARDWARE_QUIET_VARIANTS +
            TILT_VARIANTS +
            ATTENTION_VARIANTS +
            SYSTEM_REACTIONS
}
