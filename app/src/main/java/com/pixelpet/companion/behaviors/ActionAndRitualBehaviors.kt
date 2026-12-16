package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.BehaviorCategory
import com.pixelpet.companion.engine.OracleAnswer
import com.pixelpet.companion.engine.PetAppearance
import com.pixelpet.companion.engine.PetEmote
import com.pixelpet.companion.engine.PetEmotion
import com.pixelpet.companion.engine.PetPose
import com.pixelpet.companion.engine.PetProp
import com.pixelpet.companion.engine.PetState
import com.pixelpet.companion.engine.RpsChoice
import com.pixelpet.companion.engine.ZoneMotionMode

/**
 * Interactive Quick-Action Bar minigames/tricks, Samsung S-Pen reactions,
 * low-battery empty-icon warning, silent hydration reminder, and evening bedtime charge.
 */
object ActionAndRitualBehaviors {

    private fun kf(
        pose: PetPose,
        emotion: PetEmotion,
        prop: PetProp = PetProp.NONE,
        secondaryProp: PetProp = PetProp.NONE,
        emote: PetEmote = PetEmote.NONE,
        offsetYpx: Int = 0,
        durationMs: Long = 240L
    ): BehaviorKeyframe = BehaviorKeyframe(
        appearance = PetAppearance(
            pose = pose,
            emotion = emotion,
            prop = prop,
            secondaryProp = secondaryProp,
            emote = emote,
            offsetYpx = offsetYpx
        ),
        durationMs = durationMs
    )

    val ACTION_BAR_REACTIONS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "ab_coin_heads",
            category = BehaviorCategory.ACTION_BAR,
            targetState = PetState.ACTION_BAR_REACTION,
            minDurationMs = 3_000L,
            maxDurationMs = 3_200L,
            cooldownMs = 0L,
            frameIntervalMs = 200L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.ATTENTIVE, prop = PetProp.COIN_TOSS_LOW, durationMs = 240L),
                kf(PetPose.JUMPING_JACK_B, PetEmotion.CURIOUS, prop = PetProp.COIN_TOSS_HIGH, offsetYpx = -1, durationMs = 460L),
                kf(PetPose.IDLE, PetEmotion.EXCITED, prop = PetProp.SIGN_K, emote = PetEmote.STAR, durationMs = 2_300L)
            )
        ),
        BehaviorDefinition(
            id = "ab_coin_tails",
            category = BehaviorCategory.ACTION_BAR,
            targetState = PetState.ACTION_BAR_REACTION,
            minDurationMs = 3_000L,
            maxDurationMs = 3_200L,
            cooldownMs = 0L,
            frameIntervalMs = 200L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.ATTENTIVE, prop = PetProp.COIN_TOSS_LOW, durationMs = 240L),
                kf(PetPose.JUMPING_JACK_B, PetEmotion.CURIOUS, prop = PetProp.COIN_TOSS_HIGH, offsetYpx = -1, durationMs = 460L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.SIGN_Z, emote = PetEmote.STAR, durationMs = 2_300L)
            )
        ),
        diceBehavior("ab_dice_1", PetProp.DICE_1, celebrate = false),
        diceBehavior("ab_dice_2", PetProp.DICE_2, celebrate = false),
        diceBehavior("ab_dice_3", PetProp.DICE_3, celebrate = false),
        diceBehavior("ab_dice_4", PetProp.DICE_4, celebrate = false),
        diceBehavior("ab_dice_5", PetProp.DICE_5, celebrate = false),
        diceBehavior("ab_dice_6", PetProp.DICE_6, celebrate = true),
        rpsBehavior("ab_rps_scissors", PetProp.RPS_SCISSORS),
        rpsBehavior("ab_rps_rock", PetProp.RPS_ROCK),
        rpsBehavior("ab_rps_paper", PetProp.RPS_PAPER),
        BehaviorDefinition(
            id = "ab_oracle_yes",
            category = BehaviorCategory.ACTION_BAR,
            targetState = PetState.ACTION_BAR_REACTION,
            minDurationMs = 3_400L,
            maxDurationMs = 3_600L,
            cooldownMs = 0L,
            frameIntervalMs = 200L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, prop = PetProp.CRYSTAL_BALL_A, emote = PetEmote.QUESTION, durationMs = 520L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.ATTENTIVE, prop = PetProp.CRYSTAL_BALL_B, emote = PetEmote.QUESTION, durationMs = 560L),
                kf(PetPose.IDLE, PetEmotion.EXCITED, prop = PetProp.SIGN_YES, emote = PetEmote.STAR, durationMs = 2_320L)
            )
        ),
        BehaviorDefinition(
            id = "ab_oracle_no",
            category = BehaviorCategory.ACTION_BAR,
            targetState = PetState.ACTION_BAR_REACTION,
            minDurationMs = 3_400L,
            maxDurationMs = 3_600L,
            cooldownMs = 0L,
            frameIntervalMs = 200L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, prop = PetProp.CRYSTAL_BALL_A, emote = PetEmote.QUESTION, durationMs = 520L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.ATTENTIVE, prop = PetProp.CRYSTAL_BALL_B, emote = PetEmote.QUESTION, durationMs = 560L),
                kf(PetPose.IDLE, PetEmotion.NEUTRAL, prop = PetProp.SIGN_NO, emote = PetEmote.DOTS, durationMs = 2_320L)
            )
        ),
        BehaviorDefinition(
            id = "ab_oracle_maybe",
            category = BehaviorCategory.ACTION_BAR,
            targetState = PetState.ACTION_BAR_REACTION,
            minDurationMs = 3_400L,
            maxDurationMs = 3_600L,
            cooldownMs = 0L,
            frameIntervalMs = 200L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, prop = PetProp.CRYSTAL_BALL_A, emote = PetEmote.QUESTION, durationMs = 520L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.ATTENTIVE, prop = PetProp.CRYSTAL_BALL_B, emote = PetEmote.QUESTION, durationMs = 560L),
                kf(PetPose.IDLE, PetEmotion.CURIOUS, prop = PetProp.SIGN_MAYBE, emote = PetEmote.QUESTION, durationMs = 2_320L)
            )
        ),
        BehaviorDefinition(
            id = "ab_pet_affection",
            category = BehaviorCategory.ACTION_BAR,
            targetState = PetState.ACTION_BAR_REACTION,
            minDurationMs = 2_800L,
            maxDurationMs = 3_000L,
            cooldownMs = 0L,
            frameIntervalMs = 200L,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.HEART_EYES, prop = PetProp.HEART, emote = PetEmote.HEART, durationMs = 420L),
                kf(PetPose.WAVE_BOTH, PetEmotion.HAPPY, prop = PetProp.HEART, emote = PetEmote.HEART, durationMs = 420L)
            )
        ),
        BehaviorDefinition(
            id = "ab_snack_popsicle",
            category = BehaviorCategory.ACTION_BAR,
            targetState = PetState.ACTION_BAR_REACTION,
            minDurationMs = 5_500L,
            maxDurationMs = 6_000L,
            cooldownMs = 0L,
            frameIntervalMs = 230L,
            keyframes = listOf(
                kf(PetPose.EATING, PetEmotion.HAPPY, prop = PetProp.POPSICLE, emote = PetEmote.HEART, durationMs = 480L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.BLUSH, prop = PetProp.POPSICLE, durationMs = 480L)
            )
        ),
        BehaviorDefinition(
            id = "ab_trick_backflip",
            category = BehaviorCategory.ACTION_BAR,
            targetState = PetState.ACTION_BAR_REACTION,
            minDurationMs = 2_400L,
            maxDurationMs = 2_600L,
            cooldownMs = 0L,
            frameIntervalMs = 170L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.EXCITED, durationMs = 220L),
                kf(PetPose.HOP_STRETCH, PetEmotion.HAPPY, offsetYpx = -1, durationMs = 280L),
                kf(PetPose.HANDSTAND, PetEmotion.STAR_EYES, emote = PetEmote.STAR, durationMs = 520L),
                kf(PetPose.WAVE_BOTH, PetEmotion.BIG_GRIN, emote = PetEmote.STAR, durationMs = 1_380L)
            )
        ),
        BehaviorDefinition(
            id = "ab_trick_handstand",
            category = BehaviorCategory.ACTION_BAR,
            targetState = PetState.ACTION_BAR_REACTION,
            minDurationMs = 3_000L,
            maxDurationMs = 3_200L,
            cooldownMs = 0L,
            frameIntervalMs = 220L,
            keyframes = listOf(
                kf(PetPose.HANDSTAND, PetEmotion.HAPPY, emote = PetEmote.STAR, durationMs = 560L),
                kf(PetPose.HANDSTAND, PetEmotion.STAR_EYES, emote = PetEmote.STAR, durationMs = 560L)
            )
        ),
        BehaviorDefinition(
            id = "ab_trick_wizard",
            category = BehaviorCategory.ACTION_BAR,
            targetState = PetState.ACTION_BAR_REACTION,
            minDurationMs = 3_200L,
            maxDurationMs = 3_400L,
            cooldownMs = 0L,
            frameIntervalMs = 220L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.STAR_EYES, prop = PetProp.WIZARD_CROWN, secondaryProp = PetProp.MAGIC_WAND_SPARK, emote = PetEmote.STAR, durationMs = 450L),
                kf(PetPose.WAVE_BOTH, PetEmotion.BIG_GRIN, prop = PetProp.WIZARD_CROWN, secondaryProp = PetProp.CONFETTI_A, emote = PetEmote.STAR, durationMs = 450L)
            )
        )
    )

    val SPEN_REACTIONS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "spen_pulled_celebrate",
            category = BehaviorCategory.SPEN,
            targetState = PetState.SPEN_ACTIVE,
            minDurationMs = 2_400L,
            maxDurationMs = 2_800L,
            cooldownMs = 3_000L,
            frameIntervalMs = 200L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.JUMPING_JACK_B, PetEmotion.SHOCKED, prop = PetProp.SPEN_STYLUS, emote = PetEmote.EXCLAMATION, durationMs = 420L),
                kf(PetPose.IDLE, PetEmotion.EXCITED, prop = PetProp.SPEN_STYLUS, emote = PetEmote.STAR, durationMs = 2_000L)
            )
        ),
        BehaviorDefinition(
            id = "spen_drawing_pad",
            category = BehaviorCategory.SPEN,
            targetState = PetState.SPEN_ACTIVE,
            minDurationMs = 7_500L,
            maxDurationMs = 11_000L,
            cooldownMs = 8_000L,
            weight = 1.2,
            frameIntervalMs = 220L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, prop = PetProp.SPEN_STYLUS, secondaryProp = PetProp.SPEN_DOODLE_A, durationMs = 420L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.SPEN_STYLUS, secondaryProp = PetProp.SPEN_DOODLE_B, durationMs = 420L)
            )
        ),
        BehaviorDefinition(
            id = "spen_magic_wand",
            category = BehaviorCategory.SPEN,
            targetState = PetState.SPEN_ACTIVE,
            minDurationMs = 7_000L,
            maxDurationMs = 10_000L,
            cooldownMs = 8_000L,
            weight = 1.0,
            frameIntervalMs = 220L,
            keyframes = listOf(
                kf(PetPose.SELFIE_POSE, PetEmotion.EXCITED, prop = PetProp.MAGIC_WAND_SPARK, emote = PetEmote.STAR, durationMs = 460L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.MAGIC_WAND_SPARK, durationMs = 460L)
            )
        ),
        BehaviorDefinition(
            id = "spen_docked_wave",
            category = BehaviorCategory.SPEN,
            targetState = PetState.SPEN_ACTIVE,
            minDurationMs = 1_600L,
            maxDurationMs = 1_900L,
            cooldownMs = 2_000L,
            frameIntervalMs = 200L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.SELFIE_POSE, PetEmotion.GREETING, emote = PetEmote.HEART, durationMs = 800L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, durationMs = 800L)
            )
        )
    )

    val RITUAL_REACTIONS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "ritual_battery_low_warn",
            category = BehaviorCategory.RITUAL,
            targetState = PetState.BATTERY_LOW_WARN,
            minDurationMs = 3_800L,
            maxDurationMs = 4_200L,
            cooldownMs = 180_000L,
            frameIntervalMs = 260L,
            zoneMotion = ZoneMotionMode.NEXT_TO_CAMERA,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.SLEEPY, prop = PetProp.LOW_BATTERY_ICON, emote = PetEmote.DOTS, durationMs = 520L),
                kf(PetPose.STRETCH, PetEmotion.RELAXED_CLOSED, prop = PetProp.LOW_BATTERY_ICON, durationMs = 520L)
            )
        ),
        BehaviorDefinition(
            id = "ritual_hydration_water",
            category = BehaviorCategory.RITUAL,
            targetState = PetState.HYDRATION_REMINDER,
            minDurationMs = 4_000L,
            maxDurationMs = 4_200L,
            cooldownMs = 90L * 60_000L,
            weight = 1.2,
            frameIntervalMs = 240L,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.ATTENTIVE, prop = PetProp.WATER_GLASS, durationMs = 700L),
                kf(PetPose.DRINKING, PetEmotion.HAPPY, prop = PetProp.WATER_GLASS, durationMs = 700L)
            )
        ),
        BehaviorDefinition(
            id = "ritual_hydration_stretch",
            category = BehaviorCategory.RITUAL,
            targetState = PetState.HYDRATION_REMINDER,
            minDurationMs = 4_000L,
            maxDurationMs = 4_200L,
            cooldownMs = 90L * 60_000L,
            weight = 1.0,
            frameIntervalMs = 240L,
            keyframes = listOf(
                kf(PetPose.STRETCH, PetEmotion.RELAXED_CLOSED, durationMs = 750L),
                kf(PetPose.IDLE, PetEmotion.HAPPY, durationMs = 650L)
            )
        ),
        BehaviorDefinition(
            id = "ritual_bedtime_charge",
            category = BehaviorCategory.RITUAL,
            targetState = PetState.BEDTIME_CHARGE,
            minDurationMs = 4_800L,
            maxDurationMs = 5_200L,
            cooldownMs = 15_000L,
            frameIntervalMs = 260L,
            loopKeyframes = false,
            zoneMotion = ZoneMotionMode.NEXT_TO_CAMERA,
            keyframes = listOf(
                kf(PetPose.STRETCH, PetEmotion.YAWN, prop = PetProp.NIGHT_CAP, durationMs = 950L),
                kf(PetPose.SLEEP, PetEmotion.SLEEPY, prop = PetProp.BEDTIME_BED, secondaryProp = PetProp.NIGHT_CAP, emote = PetEmote.ZZZ, durationMs = 1_400L),
                kf(PetPose.SLEEP, PetEmotion.RELAXED_CLOSED, prop = PetProp.BEDTIME_BED, secondaryProp = PetProp.NIGHT_CAP, emote = PetEmote.ZZZ, durationMs = 2_450L)
            )
        )
    )

    val ALL: List<BehaviorDefinition> = ACTION_BAR_REACTIONS + SPEN_REACTIONS + RITUAL_REACTIONS

    fun diceIdFor(value: Int): String = "ab_dice_${value.coerceIn(1, 6)}"

    fun rpsIdFor(choice: RpsChoice): String = when (choice) {
        RpsChoice.SCISSORS -> "ab_rps_scissors"
        RpsChoice.ROCK -> "ab_rps_rock"
        RpsChoice.PAPER -> "ab_rps_paper"
    }

    fun oracleIdFor(answer: OracleAnswer): String = when (answer) {
        OracleAnswer.YES -> "ab_oracle_yes"
        OracleAnswer.NO -> "ab_oracle_no"
        OracleAnswer.MAYBE -> "ab_oracle_maybe"
    }

    private fun diceBehavior(id: String, resultProp: PetProp, celebrate: Boolean): BehaviorDefinition =
        BehaviorDefinition(
            id = id,
            category = BehaviorCategory.ACTION_BAR,
            targetState = PetState.ACTION_BAR_REACTION,
            minDurationMs = 3_000L,
            maxDurationMs = 3_200L,
            cooldownMs = 0L,
            frameIntervalMs = 200L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.ATTENTIVE, prop = PetProp.DICE_ROLLING, durationMs = 240L),
                kf(PetPose.JUMPING_JACK_B, PetEmotion.CURIOUS, prop = PetProp.DICE_ROLLING, offsetYpx = -1, durationMs = 460L),
                kf(
                    PetPose.IDLE,
                    if (celebrate) PetEmotion.EXCITED else PetEmotion.HAPPY,
                    prop = resultProp,
                    emote = if (celebrate) PetEmote.STAR else PetEmote.NONE,
                    durationMs = 2_300L
                )
            )
        )

    private fun rpsBehavior(id: String, symbolProp: PetProp): BehaviorDefinition =
        BehaviorDefinition(
            id = id,
            category = BehaviorCategory.ACTION_BAR,
            targetState = PetState.ACTION_BAR_REACTION,
            minDurationMs = 3_400L,
            maxDurationMs = 3_600L,
            cooldownMs = 0L,
            frameIntervalMs = 220L,
            loopKeyframes = false,
            keyframes = listOf(
                kf(PetPose.IDLE_SQUISH, PetEmotion.ATTENTIVE, prop = PetProp.COUNTDOWN_3, offsetYpx = -1, durationMs = 450L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.ATTENTIVE, prop = PetProp.COUNTDOWN_2, offsetYpx = -1, durationMs = 450L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.CURIOUS, prop = PetProp.COUNTDOWN_1, offsetYpx = -1, durationMs = 450L),
                kf(PetPose.IDLE, PetEmotion.EXCITED, prop = symbolProp, emote = PetEmote.EXCLAMATION, durationMs = 2_050L)
            )
        )
}
