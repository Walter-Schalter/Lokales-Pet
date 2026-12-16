package com.pixelpet.companion.engine

import com.pixelpet.companion.behaviors.AppContextBehaviors
import com.pixelpet.companion.behaviors.BehaviorRegistry
import com.pixelpet.companion.behaviors.IdleActivityBehaviors
import com.pixelpet.companion.behaviors.RareEventBehaviors
import com.pixelpet.companion.behaviors.SeasonalBehaviors
import com.pixelpet.companion.behaviors.TriggerBehaviors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BehaviorDirectorTest {

    @Test
    fun registryContainsExpandedMusicKeyboardSocialReadingAppAndSeasonalPools() {
        assertEquals(5, TriggerBehaviors.UNLOCK_VARIANTS.size)
        assertEquals(4, TriggerBehaviors.NOTIFICATION_VARIANTS.size)
        assertEquals(8, TriggerBehaviors.MUSIC_VARIANTS.size)
        assertEquals(4, TriggerBehaviors.CHARGING_VARIANTS.size)
        assertEquals(2, TriggerBehaviors.BATTERY_FULL_VARIANTS.size)
        assertEquals(6, TriggerBehaviors.READING_VARIANTS.size)
        assertEquals(6, TriggerBehaviors.KEYBOARD_VARIANTS.size)
        assertEquals(6, TriggerBehaviors.SOCIAL_VIDEO_VARIANTS.size)
        assertEquals(3, TriggerBehaviors.HARDWARE_CAMERA_VARIANTS.size)
        assertEquals(2, TriggerBehaviors.HARDWARE_TORCH_VARIANTS.size)
        assertEquals(3, TriggerBehaviors.HARDWARE_CONNECTIVITY_VARIANTS.size)

        assertEquals(2, AppContextBehaviors.MAPS_VARIANTS.size)
        assertEquals(1, AppContextBehaviors.SETTINGS_VARIANTS.size)
        assertEquals(1, AppContextBehaviors.SHOPPING_BANKING_VARIANTS.size)
        assertEquals(1, AppContextBehaviors.CLOCK_CALENDAR_VARIANTS.size)
        assertEquals(2, AppContextBehaviors.FITNESS_GYM_VARIANTS.size)

        assertEquals(4, SeasonalBehaviors.SEASONAL_VARIANTS.size)
        assertEquals(8, SeasonalBehaviors.HOLIDAY_VARIANTS.size)

        // All continuous sessions hold 25-45s rotation band
        val sessionPools =
            TriggerBehaviors.MUSIC_VARIANTS +
                TriggerBehaviors.KEYBOARD_VARIANTS +
                TriggerBehaviors.SOCIAL_VIDEO_VARIANTS +
                TriggerBehaviors.READING_VARIANTS
        sessionPools.forEach { def ->
            assertTrue("${def.id} minDuration >= 25000", def.minDurationMs >= 25_000L)
            assertTrue("${def.id} maxDuration <= 45000", def.maxDurationMs <= 45_000L)
        }

        // All music variants run calm ~280-320ms cadence
        TriggerBehaviors.MUSIC_VARIANTS.forEach { def ->
            assertTrue("${def.id} frameInterval >= 280", def.frameIntervalMs >= 280L)
        }

        // Verify ZERO angry/legacy emotions exist in entire BehaviorRegistry
        val bannedNames = setOf("PLAYFUL", "FOCUSED", "ANNOYED", "PANIC", "OVERWHELMED")
        BehaviorRegistry.ALL.forEach { def ->
            def.keyframes.forEach { kf ->
                assertTrue(
                    "Legacy stern face in ${def.id}: ${kf.appearance.emotion}",
                    kf.appearance.emotion.name !in bannedNames
                )
            }
        }

        assertEquals(3, IdleActivityBehaviors.CAMERA_FURNITURE.size)
        assertEquals(7, RareEventBehaviors.ALL.size)
    }

    @Test
    fun antiRepeatPreventsImmediateDuplicatesDuringSessionRotation() {
        val director = BehaviorDirector(Random(42))
        var now = 100_000L

        val musicIds = mutableListOf<String>()
        repeat(8) {
            val pick = director.pickTriggerVariant(
                category = BehaviorCategory.MUSIC,
                nowMs = now,
                timeSlot = TimeOfDaySlot.DAYTIME,
                hasCameraCutout = true
            )
            assertNotNull(pick)
            musicIds.add(pick!!.id)
            now += 32_000L
        }
        for (i in 1 until musicIds.size) {
            assertNotEquals("Music session variants must rotate cleanly", musicIds[i - 1], musicIds[i])
        }

        val socialIds = mutableListOf<String>()
        repeat(6) {
            val pick = director.pickTriggerVariant(
                category = BehaviorCategory.SOCIAL_VIDEO,
                nowMs = now,
                timeSlot = TimeOfDaySlot.EVENING,
                hasCameraCutout = true
            )
            assertNotNull(pick)
            socialIds.add(pick!!.id)
            now += 32_000L
        }
        for (i in 1 until socialIds.size) {
            assertNotEquals("Social video variants must rotate cleanly", socialIds[i - 1], socialIds[i])
        }
    }

    @Test
    fun silentModeAndSeasonAndHolidayFilteringWork() {
        val director = BehaviorDirector(Random(7))
        // Loud boxing activity should be heavily downweighted in quietMode vs calm reading/meditation
        val calmWeight = BehaviorRegistry.get("act_meditate_float")!!
            .effectiveWeight(TimeOfDaySlot.DAYTIME, DailyMood.RELAXED, Season.SPRING, Holiday.NONE, quietMode = true)
        val loudWeight = BehaviorRegistry.get("act_shadow_boxing")!!
            .effectiveWeight(TimeOfDaySlot.DAYTIME, DailyMood.RELAXED, Season.SPRING, Holiday.NONE, quietMode = true)
        assertTrue("Quiet mode must strongly prefer gentle behavior", calmWeight > loudWeight * 5.0)

        // Holiday behavior only eligible on its matching holiday
        val bdayDef = BehaviorRegistry.get("holiday_birthday_cake")!!
        assertEquals(0.0, bdayDef.effectiveWeight(TimeOfDaySlot.DAYTIME, DailyMood.ACTIVE, Season.SUMMER, Holiday.NONE), 0.001)
        assertTrue(bdayDef.effectiveWeight(TimeOfDaySlot.DAYTIME, DailyMood.ACTIVE, Season.SUMMER, Holiday.BIRTHDAY) > 0.0)
    }

    @Test
    fun timeSlotsDailyMoodAndRareCooldownWorkAccurately() {
        assertEquals(TimeOfDaySlot.MORNING, BehaviorDirector.timeSlotFor(7, 30))
        assertEquals(TimeOfDaySlot.MIDDAY, BehaviorDirector.timeSlotFor(13, 0))
        assertEquals(TimeOfDaySlot.DAYTIME, BehaviorDirector.timeSlotFor(16, 45))
        assertEquals(TimeOfDaySlot.EVENING, BehaviorDirector.timeSlotFor(22, 15))
        assertEquals(TimeOfDaySlot.NIGHT, BehaviorDirector.timeSlotFor(23, 35))

        val director = BehaviorDirector(Random(99))
        val glitch = director.getBehaviorById("rare_mini_glitch", 50_000L)
        assertNotNull(glitch)
        assertNull(director.getBehaviorById("rare_mini_glitch", 100_000L, respectCooldown = true))
    }

    @Test
    fun livingRoomActionBarSPenAndSkipNextSelectionWork() {
        assertEquals(16, com.pixelpet.companion.behaviors.LivingRoomBehaviors.ALL.size)
        assertEquals(19, com.pixelpet.companion.behaviors.ActionAndRitualBehaviors.ACTION_BAR_REACTIONS.size)
        assertEquals(4, com.pixelpet.companion.behaviors.ActionAndRitualBehaviors.SPEN_REACTIONS.size)
        assertEquals(4, com.pixelpet.companion.behaviors.ActionAndRitualBehaviors.RITUAL_REACTIONS.size)

        // All 16 living-room activities are present in ALL_CAMERA_MICRO_ACTIVITIES
        val microIds = BehaviorRegistry.ALL_CAMERA_MICRO_ACTIVITIES.map { it.id }.toSet()
        com.pixelpet.companion.behaviors.LivingRoomBehaviors.ALL.forEach { lr ->
            assertTrue("Missing ${lr.id} in ALL_CAMERA_MICRO_ACTIVITIES", lr.id in microIds)
        }

        // Time-of-day weighting favors telescope/armchair/hammock in evening & desk/pullups in daytime
        val telescope = BehaviorRegistry.get("lr_telescope")!!
        assertTrue(
            telescope.effectiveWeight(TimeOfDaySlot.EVENING, DailyMood.RELAXED) >
                telescope.effectiveWeight(TimeOfDaySlot.DAYTIME, DailyMood.RELAXED)
        )
        val pullups = BehaviorRegistry.get("lr_pullups")!!
        assertTrue(
            pullups.effectiveWeight(TimeOfDaySlot.MORNING, DailyMood.ACTIVE) >
                pullups.effectiveWeight(TimeOfDaySlot.NIGHT, DailyMood.ACTIVE)
        )

        val director = BehaviorDirector(Random(17))
        val picked1 = director.pickNextAfterSkip(
            excludeId = "lr_pullups",
            nowMs = 10_000L,
            timeSlot = TimeOfDaySlot.DAYTIME,
            hasCameraCutout = true
        )
        assertNotNull(picked1)
        assertNotEquals("lr_pullups", picked1!!.id)

        val picked2 = director.pickNextAfterSkip(
            excludeId = picked1.id,
            nowMs = 12_000L,
            timeSlot = TimeOfDaySlot.EVENING,
            hasCameraCutout = true
        )
        assertNotNull(picked2)
        assertNotEquals(picked1.id, picked2!!.id)

        assertNotNull(director.pickHydrationReminder(20_000L))
    }
}
