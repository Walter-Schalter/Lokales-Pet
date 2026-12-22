package com.pixelpet.companion.engine

import com.pixelpet.companion.behaviors.ActionAndRitualBehaviors
import com.pixelpet.companion.behaviors.ActiveRoommateBehaviors
import com.pixelpet.companion.behaviors.AppContextBehaviors
import com.pixelpet.companion.behaviors.BehaviorRegistry
import com.pixelpet.companion.behaviors.IdleActivityBehaviors
import com.pixelpet.companion.behaviors.LivingRoomBehaviors
import com.pixelpet.companion.behaviors.PortalBehavior
import com.pixelpet.companion.behaviors.RareEventBehaviors
import com.pixelpet.companion.behaviors.ReunionAndGiftBehaviors
import com.pixelpet.companion.behaviors.SeasonalBehaviors
import com.pixelpet.companion.behaviors.TriggerBehaviors
import com.pixelpet.companion.behaviors.WeatherBehaviors
import com.pixelpet.companion.state.ActivityLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        assertEquals(5, TriggerBehaviors.NOTIFICATION_VARIANTS.size)
        assertEquals(8, TriggerBehaviors.MUSIC_VARIANTS.size)
        assertEquals(4, TriggerBehaviors.CHARGING_VARIANTS.size)
        assertEquals(2, TriggerBehaviors.BATTERY_FULL_VARIANTS.size)
        assertEquals(6, TriggerBehaviors.READING_VARIANTS.size)
        assertEquals(6, TriggerBehaviors.KEYBOARD_VARIANTS.size)
        assertEquals(6, TriggerBehaviors.SOCIAL_VIDEO_VARIANTS.size)
        assertEquals(3, TriggerBehaviors.HARDWARE_CAMERA_VARIANTS.size)
        assertEquals(2, TriggerBehaviors.HARDWARE_TORCH_VARIANTS.size)
        assertEquals(3, TriggerBehaviors.HARDWARE_CONNECTIVITY_VARIANTS.size)

        assertEquals(3, AppContextBehaviors.MAPS_VARIANTS.size)
        assertEquals(1, AppContextBehaviors.SETTINGS_VARIANTS.size)
        assertEquals(1, AppContextBehaviors.SHOPPING_BANKING_VARIANTS.size)
        assertEquals(1, AppContextBehaviors.CLOCK_CALENDAR_VARIANTS.size)
        assertEquals(2, AppContextBehaviors.FITNESS_GYM_VARIANTS.size)
        assertEquals(2, AppContextBehaviors.MESSENGER_VARIANTS.size)

        assertEquals(4, SeasonalBehaviors.SEASONAL_VARIANTS.size)
        assertEquals(9, SeasonalBehaviors.HOLIDAY_VARIANTS.size)
        assertEquals(28, ActiveRoommateBehaviors.ALL.size)
        ActiveRoommateBehaviors.ALL.forEach { def ->
            assertNotNull("ActiveRoommate behavior ${def.id} must be registered", BehaviorRegistry.get(def.id))
        }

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
        assertEquals(2, PortalBehavior.ULTRA_RARE_EVENTS.size)
        assertEquals(9, BehaviorRegistry.ALL_ULTRA_RARE_EVENTS.size)
        assertEquals(6, WeatherBehaviors.ALL.size)
        assertEquals(5, ReunionAndGiftBehaviors.DAILY_GIFTS.size)
        assertEquals(4, ReunionAndGiftBehaviors.CLUMSY_VARIANTS.size)
        assertNotNull(BehaviorRegistry.get("reunion_joy"))
        WeatherCondition.values().filter { it != WeatherCondition.NEUTRAL }.forEach { cond ->
            assertTrue(
                "Expected weather behaviors for $cond",
                WeatherBehaviors.forCondition(cond).isNotEmpty()
            )
        }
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
        assertEquals(26, LivingRoomBehaviors.ALL.size)
        assertEquals(19, ActionAndRitualBehaviors.ACTION_BAR_REACTIONS.size)
        assertEquals(4, ActionAndRitualBehaviors.SPEN_REACTIONS.size)
        assertEquals(4, ActionAndRitualBehaviors.RITUAL_REACTIONS.size)

        // All 26 living-room activities + ladybug encounter are in ALL_CAMERA_MICRO_ACTIVITIES
        val microIds = BehaviorRegistry.ALL_CAMERA_MICRO_ACTIVITIES.map { it.id }.toSet()
        LivingRoomBehaviors.ALL.forEach { lr ->
            assertTrue("Missing ${lr.id} in ALL_CAMERA_MICRO_ACTIVITIES", lr.id in microIds)
        }
        val expectedNewRoomIds = listOf(
            "lr_mini_easel",
            "lr_paper_plane",
            "lr_campfire_marshmallow",
            "lr_rubiks_cube_solve",
            "lr_soap_bubbles",
            "lr_mini_trampoline",
            "lr_yoyo_blue",
            "lr_butterfly_chase",
            "lr_hula_hoop",
            "lr_pushups_and_stretch"
        )
        expectedNewRoomIds.forEach { id ->
            assertTrue("Missing new room activity $id", id in microIds)
        }

        // Clumsy substitution IDs stay separated from direct random selection, while spontaneous ladybug is direct
        assertFalse("lr_cooking_clumsy" in microIds)
        assertFalse("lr_skateboard_clumsy" in microIds)
        assertFalse("lr_ball_kick_clumsy" in microIds)
        assertTrue("idle_ladybug_encounter" in microIds)

        // Time-of-day weighting favors campfire/telescope in evening & pullups in morning
        val campfire = BehaviorRegistry.get("lr_campfire_marshmallow")!!
        assertTrue(
            campfire.effectiveWeight(TimeOfDaySlot.EVENING, DailyMood.RELAXED) >
                campfire.effectiveWeight(TimeOfDaySlot.DAYTIME, DailyMood.RELAXED)
        )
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

    @Test
    fun dailyGiftAndWeatherReactionSelectionWork() {
        val director = BehaviorDirector(Random(23))
        var now = 50_000L
        val gift = director.pickDailyGift(now)
        assertNotNull(gift)
        assertEquals(BehaviorCategory.DAILY_GIFT, gift!!.category)

        var sawRain = false
        repeat(80) {
            now += 200_000L
            val picked = director.pickNextCameraBehavior(
                nowMs = now,
                timeSlot = TimeOfDaySlot.DAYTIME,
                hasCameraCutout = true,
                allowMicroAndRare = true,
                weatherCondition = WeatherCondition.RAIN
            )
            if (picked?.category == BehaviorCategory.WEATHER && picked.id.startsWith("weather_rain_")) {
                sawRain = true
            }
        }
        assertTrue("Expected rain weather behavior to be selected during active rain", sawRain)
    }

    @Test
    fun naturalCircadianRhythmScalesSpeedRestAndActivityWeightsSubtly() {
        assertEquals(BehaviorDirector.CircadianPhase.MORNING_COZY, BehaviorDirector.circadianPhaseFor(7, 30))
        assertEquals(BehaviorDirector.CircadianPhase.DAYTIME_ACTIVE, BehaviorDirector.circadianPhaseFor(14, 0))
        assertEquals(BehaviorDirector.CircadianPhase.LATE_EVENING_CALM, BehaviorDirector.circadianPhaseFor(22, 0))
        assertEquals(BehaviorDirector.CircadianPhase.LATE_EVENING_CALM, BehaviorDirector.circadianPhaseFor(2, 0))

        // Speed & rest scales: daytime fastest/shortest pauses, late evening calmest/longest pauses
        val daySpeed = BehaviorDirector.movementSpeedScale(14, 0)
        val morningSpeed = BehaviorDirector.movementSpeedScale(7, 30)
        val nightSpeed = BehaviorDirector.movementSpeedScale(23, 0)
        assertTrue(daySpeed > morningSpeed && morningSpeed > nightSpeed)

        val dayRest = BehaviorDirector.circadianRestScale(14, 0)
        val morningRest = BehaviorDirector.circadianRestScale(7, 30)
        val nightRest = BehaviorDirector.circadianRestScale(23, 0)
        assertTrue(nightRest > morningRest && morningRest > dayRest)

        val director = BehaviorDirector(Random(33))
        val dayIdlePause = director.idleRestDurationMs(ActivityLevel.NORMAL, TimeOfDaySlot.DAYTIME, nightModeEnabled = false)
        val nightIdlePause = director.idleRestDurationMs(ActivityLevel.NORMAL, TimeOfDaySlot.EVENING, nightModeEnabled = false)
        assertTrue("Evenings/nights should yield calmly relaxed pauses", nightIdlePause >= dayIdlePause || nightIdlePause >= 5_500L)

        // Coffee boosted in morning; chill spots boosted in late evening while patrol sports dampened
        val coffee = BehaviorRegistry.get("act_morning_coffee")!!
        val campfire = BehaviorRegistry.get("lr_campfire_marshmallow")!!
        val skateboard = BehaviorRegistry.get("lr_skateboard")!!
        assertTrue(
            BehaviorDirector.circadianWeightMultiplier(coffee, BehaviorDirector.CircadianPhase.MORNING_COZY) > 1.2
        )
        assertTrue(
            BehaviorDirector.circadianWeightMultiplier(campfire, BehaviorDirector.CircadianPhase.LATE_EVENING_CALM) > 1.4
        )
        assertTrue(
            BehaviorDirector.circadianWeightMultiplier(skateboard, BehaviorDirector.CircadianPhase.LATE_EVENING_CALM) < 0.7
        )
    }

    @Test
    fun dailyPreferenceIsDeterministicAndGentlyFavorsMatchingActivities() {
        val prefDay1A = BehaviorDirector.dailyPreferenceForDay(20261217)
        val prefDay1B = BehaviorDirector.dailyPreferenceForDay(20261217)
        assertEquals(prefDay1A, prefDay1B)

        val seenPrefs = (1..30).map { BehaviorDirector.dailyPreferenceForDay(20261200 + it) }.toSet()
        assertEquals(DailyPreference.values().toSet(), seenPrefs)

        val easel = BehaviorRegistry.get("lr_mini_easel")!!
        val hammock = BehaviorRegistry.get("lr_hammock")!!
        val bubbles = BehaviorRegistry.get("lr_soap_bubbles")!!
        val telescope = BehaviorRegistry.get("lr_telescope")!!

        assertEquals(BehaviorDirector.DAILY_PREFERENCE_MULTIPLIER, BehaviorDirector.preferenceWeightMultiplier(easel, DailyPreference.CREATIVE), 0.001)
        assertEquals(1.0, BehaviorDirector.preferenceWeightMultiplier(hammock, DailyPreference.CREATIVE), 0.001)
        assertEquals(BehaviorDirector.DAILY_PREFERENCE_MULTIPLIER, BehaviorDirector.preferenceWeightMultiplier(hammock, DailyPreference.COZY), 0.001)
        assertEquals(BehaviorDirector.DAILY_PREFERENCE_MULTIPLIER, BehaviorDirector.preferenceWeightMultiplier(bubbles, DailyPreference.PLAYFUL), 0.001)
        assertEquals(BehaviorDirector.DAILY_PREFERENCE_MULTIPLIER, BehaviorDirector.preferenceWeightMultiplier(telescope, DailyPreference.CURIOUS), 0.001)

        val newIds = listOf(
            "sys_thermal_hot",
            "sys_thermal_cold",
            "kb_oops_eraser",
            "kb_fast_flow_cheer",
            "afterglow_ball_hydrate",
            "afterglow_nap_wake_stretch",
            "afterglow_zerog_giggle",
            "read_sync_page_turn",
            "scroll_fling_wobble",
            "app_messenger_send_letter",
            "app_messenger_wait_reply"
        )
        newIds.forEach { id ->
            assertNotNull("Missing v0.8.0 behavior $id in BehaviorRegistry", BehaviorRegistry.get(id))
        }
    }
}
