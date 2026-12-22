package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.BehaviorCategory
import com.pixelpet.companion.engine.Holiday
import com.pixelpet.companion.engine.PetAppearance
import com.pixelpet.companion.engine.PetEmotion
import com.pixelpet.companion.engine.PetPose
import com.pixelpet.companion.engine.PetProp
import com.pixelpet.companion.engine.PetState
import com.pixelpet.companion.engine.Season

/**
 * Seasonal (Spring/Summer/Autumn/Winter) and special Holiday celebration animations.
 */
object SeasonalBehaviors {

    /** Present and mini tree in the hand; only while the big tree is not in view. */
    const val CHRISTMAS_HAND_TREE = "holiday_christmas_tree"
    /** Unwrapping a present next to the big tree in the living room. */
    const val CHRISTMAS_TREE_GIFT = "holiday_christmas_tree_gift"
    const val NEW_YEAR_SPARKLER = "holiday_new_year_sparkler"

    private fun kf(
        pose: PetPose,
        emotion: PetEmotion,
        prop: PetProp = PetProp.NONE,
        secondaryProp: PetProp = PetProp.NONE,
        suppressOutfit: Boolean = false,
        offsetYpx: Int = 0,
        durationMs: Long = 260L
    ): BehaviorKeyframe = BehaviorKeyframe(
        appearance = PetAppearance(
            pose = pose,
            emotion = emotion,
            prop = prop,
            secondaryProp = secondaryProp,
            suppressOutfit = suppressOutfit,
            offsetYpx = offsetYpx
        ),
        durationMs = durationMs
    )

    val SEASONAL_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "season_spring_butterfly",
            category = BehaviorCategory.SEASONAL,
            targetState = PetState.SEASONAL_EVENT,
            minDurationMs = 6_500L,
            maxDurationMs = 9_500L,
            cooldownMs = 45_000L,
            weight = 1.6,
            frameIntervalMs = 210L,
            allowedSeasons = setOf(Season.SPRING),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, prop = PetProp.BUTTERFLY_A, durationMs = 340L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.EXCITED, prop = PetProp.BUTTERFLY_B, durationMs = 340L)
            )
        ),
        BehaviorDefinition(
            id = "season_summer_popsicle",
            category = BehaviorCategory.SEASONAL,
            targetState = PetState.SEASONAL_EVENT,
            minDurationMs = 7_000L,
            maxDurationMs = 10_000L,
            cooldownMs = 40_000L,
            weight = 1.6,
            frameIntervalMs = 230L,
            allowedSeasons = setOf(Season.SUMMER),
            keyframes = listOf(
                kf(PetPose.EATING, PetEmotion.HAPPY, prop = PetProp.POPSICLE, durationMs = 480L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.BLUSH, prop = PetProp.POPSICLE, durationMs = 480L)
            )
        ),
        BehaviorDefinition(
            id = "season_autumn_leaf",
            category = BehaviorCategory.SEASONAL,
            targetState = PetState.SEASONAL_EVENT,
            minDurationMs = 6_500L,
            maxDurationMs = 9_500L,
            cooldownMs = 45_000L,
            weight = 1.6,
            frameIntervalMs = 230L,
            allowedSeasons = setOf(Season.AUTUMN),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, prop = PetProp.FALLING_LEAF_A, durationMs = 420L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.FALLING_LEAF_B, durationMs = 420L)
            )
        ),
        BehaviorDefinition(
            id = "season_winter_snow",
            category = BehaviorCategory.SEASONAL,
            targetState = PetState.SEASONAL_EVENT,
            minDurationMs = 7_000L,
            maxDurationMs = 10_000L,
            cooldownMs = 40_000L,
            weight = 1.6,
            frameIntervalMs = 240L,
            allowedSeasons = setOf(Season.WINTER),
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.EXCITED, prop = PetProp.SNOWFLAKES_A, durationMs = 420L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.BLUSH, prop = PetProp.SNOWFLAKES_B, durationMs = 420L)
            )
        )
    )

    val HOLIDAY_VARIANTS: List<BehaviorDefinition> = listOf(
        BehaviorDefinition(
            id = "holiday_birthday_cake",
            category = BehaviorCategory.HOLIDAY,
            targetState = PetState.SEASONAL_EVENT,
            minDurationMs = 7_500L,
            maxDurationMs = 11_000L,
            cooldownMs = 35_000L,
            weight = 2.8,
            frameIntervalMs = 210L,
            allowedHoliday = Holiday.BIRTHDAY,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.BIG_GRIN, prop = PetProp.BIRTHDAY_CAKE, secondaryProp = PetProp.CONFETTI_A, durationMs = 360L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.EXCITED, prop = PetProp.BIRTHDAY_CAKE, secondaryProp = PetProp.CONFETTI_B, durationMs = 360L)
            )
        ),
        BehaviorDefinition(
            id = CHRISTMAS_HAND_TREE,
            category = BehaviorCategory.HOLIDAY,
            targetState = PetState.SEASONAL_EVENT,
            minDurationMs = 7_500L,
            maxDurationMs = 11_000L,
            cooldownMs = 35_000L,
            weight = 2.8,
            frameIntervalMs = 240L,
            allowedHoliday = Holiday.CHRISTMAS,
            keyframes = listOf(
                kf(PetPose.SIT, PetEmotion.HAPPY, prop = PetProp.CHRISTMAS_GIFT, durationMs = 520L),
                kf(PetPose.IDLE, PetEmotion.BLUSH, prop = PetProp.MINI_TREE, durationMs = 520L)
            )
        ),
        BehaviorDefinition(
            id = CHRISTMAS_TREE_GIFT,
            category = BehaviorCategory.HOLIDAY,
            targetState = PetState.SEASONAL_EVENT,
            minDurationMs = 7_500L,
            maxDurationMs = 11_000L,
            cooldownMs = 35_000L,
            weight = 2.8,
            frameIntervalMs = 240L,
            allowedHoliday = Holiday.CHRISTMAS,
            keyframes = listOf(
                kf(PetPose.SIT, PetEmotion.HAPPY, prop = PetProp.CHRISTMAS_GIFT, durationMs = 720L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.EXCITED, prop = PetProp.CHRISTMAS_GIFT, durationMs = 360L),
                kf(PetPose.SIT, PetEmotion.BLUSH, prop = PetProp.CHRISTMAS_GIFT, durationMs = 720L)
            )
        ),
        BehaviorDefinition(
            id = NEW_YEAR_SPARKLER,
            category = BehaviorCategory.HOLIDAY,
            targetState = PetState.SEASONAL_EVENT,
            minDurationMs = 7_000L,
            maxDurationMs = 10_500L,
            cooldownMs = 35_000L,
            weight = 2.8,
            frameIntervalMs = 180L,
            allowedHoliday = Holiday.NEW_YEAR,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.EXCITED, prop = PetProp.SPARKLER_A, secondaryProp = PetProp.CONFETTI_A, durationMs = 260L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.BIG_GRIN, prop = PetProp.SPARKLER_B, secondaryProp = PetProp.CONFETTI_B, durationMs = 260L)
            )
        ),
        BehaviorDefinition(
            id = "holiday_halloween_pumpkin",
            category = BehaviorCategory.HOLIDAY,
            targetState = PetState.SEASONAL_EVENT,
            minDurationMs = 7_000L,
            maxDurationMs = 10_000L,
            cooldownMs = 35_000L,
            weight = 2.8,
            frameIntervalMs = 230L,
            allowedHoliday = Holiday.HALLOWEEN,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, prop = PetProp.PUMPKIN, durationMs = 460L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.PUMPKIN, secondaryProp = PetProp.CANDLE_A, durationMs = 460L)
            )
        ),
        BehaviorDefinition(
            id = "holiday_valentines_love",
            category = BehaviorCategory.HOLIDAY,
            targetState = PetState.SEASONAL_EVENT,
            minDurationMs = 7_000L,
            maxDurationMs = 10_000L,
            cooldownMs = 35_000L,
            weight = 2.8,
            frameIntervalMs = 230L,
            allowedHoliday = Holiday.VALENTINES,
            keyframes = listOf(
                kf(PetPose.SHY_COVER, PetEmotion.BLUSH, prop = PetProp.HEART, durationMs = 460L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.HAPPY, prop = PetProp.HEART, durationMs = 460L)
            )
        ),
        BehaviorDefinition(
            id = "holiday_april_fools",
            category = BehaviorCategory.HOLIDAY,
            targetState = PetState.SEASONAL_EVENT,
            minDurationMs = 6_000L,
            maxDurationMs = 8_500L,
            cooldownMs = 40_000L,
            weight = 2.8,
            frameIntervalMs = 230L,
            suppressOutfit = true,
            allowedHoliday = Holiday.APRIL_FOOLS,
            keyframes = listOf(
                kf(PetPose.UPSIDE_DOWN_CAMERA, PetEmotion.GREETING, suppressOutfit = true, durationMs = 520L),
                kf(PetPose.UPSIDE_DOWN_CAMERA, PetEmotion.BIG_GRIN, suppressOutfit = true, offsetYpx = 1, durationMs = 480L)
            )
        ),
        BehaviorDefinition(
            id = "holiday_easter_egg",
            category = BehaviorCategory.HOLIDAY,
            targetState = PetState.SEASONAL_EVENT,
            minDurationMs = 7_000L,
            maxDurationMs = 10_000L,
            cooldownMs = 35_000L,
            weight = 2.8,
            frameIntervalMs = 210L,
            allowedHoliday = Holiday.EASTER,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.HAPPY, prop = PetProp.EASTER_EGG, durationMs = 380L),
                kf(PetPose.JUMPING_JACK_B, PetEmotion.EXCITED, prop = PetProp.EASTER_EGG, offsetYpx = -1, durationMs = 340L)
            )
        ),
        BehaviorDefinition(
            id = "holiday_nikolaus_boot",
            category = BehaviorCategory.HOLIDAY,
            targetState = PetState.SEASONAL_EVENT,
            minDurationMs = 7_000L,
            maxDurationMs = 10_000L,
            cooldownMs = 35_000L,
            weight = 2.8,
            frameIntervalMs = 230L,
            allowedHoliday = Holiday.NIKOLAUS,
            keyframes = listOf(
                kf(PetPose.IDLE, PetEmotion.CURIOUS, prop = PetProp.NIKOLAUS_BOOT, durationMs = 460L),
                kf(PetPose.IDLE_SQUISH, PetEmotion.BIG_GRIN, prop = PetProp.NIKOLAUS_BOOT, durationMs = 460L)
            )
        )
    )

    val ALL: List<BehaviorDefinition> = SEASONAL_VARIANTS + HOLIDAY_VARIANTS
}
