package com.pixelpet.companion.triggers

import com.pixelpet.companion.engine.Holiday
import com.pixelpet.companion.engine.PetOutfit
import com.pixelpet.companion.engine.Season
import com.pixelpet.companion.engine.TiltDirection
import com.pixelpet.companion.state.AppCategory
import com.pixelpet.companion.state.AppCategoryClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

class TriggersTest {

    @Test
    fun scrollTrackerTriggersAt8ScrollsWithinWindowAndRespectsCooldown() {
        val tracker = ScrollTracker()
        var t = 1_000L
        repeat(7) {
            assertFalse(tracker.recordScroll(t))
            t += 200L
        }
        assertTrue(tracker.recordScroll(t))
        t += 500L
        repeat(10) {
            assertFalse(tracker.recordScroll(t))
            t += 150L
        }
    }

    @Test
    fun notificationBurstTrackerSeparatesNormalAndBurstNotifications() {
        val tracker = NotificationBurstTracker()
        val first = tracker.onNotificationEvent(1_000L)
        assertTrue(first.shouldTrigger)
        assertFalse(first.isBurst)
        assertFalse(tracker.onNotificationEvent(2_500L).shouldTrigger)
        val third = tracker.onNotificationEvent(4_000L)
        assertTrue(third.shouldTrigger)
        assertTrue(third.isBurst)
    }

    @Test
    fun shakeAndTiltDetectorsWorkWithHysteresisAndIgnoreFlatOrientation() {
        val shake = ShakeDetector()
        assertFalse(shake.onSample(0f, 9.81f, 0f, 1_000L))
        assertFalse(shake.onSample(24f, 9.8f, 0f, 2_000L))
        assertTrue(shake.onSample(-24f, 9.8f, 0f, 2_250L))

        val tilt = TiltDetector()
        // Upright phone tilted left side down (+x > 4.8) held > 280ms
        assertNull(tilt.onSample(5.5f, 7.5f, 1.0f, 1_000L))
        assertEquals(TiltDirection.LEFT, tilt.onSample(5.5f, 7.5f, 1.0f, 1_350L))
        // Holding tilted does not re-trigger before upright reset & cooldown
        assertNull(tilt.onSample(5.5f, 7.5f, 1.0f, 2_000L))
        // Phone flat on table ignored
        assertNull(tilt.onSample(6.0f, 1.0f, 9.0f, 8_000L))
        // Upright reset then tilt right
        assertNull(tilt.onSample(0.5f, 9.7f, 0.5f, 8_500L))
        assertNull(tilt.onSample(-5.5f, 7.5f, 1.0f, 9_000L))
        assertEquals(TiltDirection.RIGHT, tilt.onSample(-5.5f, 7.5f, 1.0f, 9_350L))
    }

    @Test
    fun seasonHolidayGaussEasterAndDailyOutfitsResolveCorrectly() {
        assertEquals(Season.SPRING, SeasonAndHolidayResolver.resolveSeason(LocalDate.of(2026, 4, 15)))
        assertEquals(Season.SUMMER, SeasonAndHolidayResolver.resolveSeason(LocalDate.of(2026, 7, 20)))
        assertEquals(Season.AUTUMN, SeasonAndHolidayResolver.resolveSeason(LocalDate.of(2026, 10, 12)))
        assertEquals(Season.WINTER, SeasonAndHolidayResolver.resolveSeason(LocalDate.of(2026, 1, 10)))

        // Gauss Easter dates verification
        assertEquals(LocalDate.of(2025, 4, 20), SeasonAndHolidayResolver.computeEasterSunday(2025))
        assertEquals(LocalDate.of(2026, 4, 5), SeasonAndHolidayResolver.computeEasterSunday(2026))
        assertEquals(LocalDate.of(2027, 3, 28), SeasonAndHolidayResolver.computeEasterSunday(2027))

        assertEquals(Holiday.BIRTHDAY, SeasonAndHolidayResolver.resolveHoliday(LocalDate.of(2026, 6, 21)))
        assertEquals(Holiday.CHRISTMAS, SeasonAndHolidayResolver.resolveHoliday(LocalDate.of(2026, 12, 24)))
        assertEquals(Holiday.CHRISTMAS, SeasonAndHolidayResolver.resolveHoliday(LocalDate.of(2026, 12, 26)))
        assertEquals(Holiday.NEW_YEAR, SeasonAndHolidayResolver.resolveHoliday(LocalDate.of(2026, 12, 31)))
        assertEquals(Holiday.NEW_YEAR, SeasonAndHolidayResolver.resolveHoliday(LocalDate.of(2027, 1, 1)))
        assertEquals(Holiday.HALLOWEEN, SeasonAndHolidayResolver.resolveHoliday(LocalDate.of(2026, 10, 31)))
        assertEquals(Holiday.VALENTINES, SeasonAndHolidayResolver.resolveHoliday(LocalDate.of(2026, 2, 14)))
        assertEquals(Holiday.APRIL_FOOLS, SeasonAndHolidayResolver.resolveHoliday(LocalDate.of(2026, 4, 1)))
        assertEquals(Holiday.NIKOLAUS, SeasonAndHolidayResolver.resolveHoliday(LocalDate.of(2026, 12, 6)))
        assertEquals(Holiday.EASTER, SeasonAndHolidayResolver.resolveHoliday(LocalDate.of(2026, 4, 5)))
        assertEquals(Holiday.EASTER, SeasonAndHolidayResolver.resolveHoliday(LocalDate.of(2026, 4, 6)))

        // Holidays force signature outfit; everyday slots rotate without repeating previous outfit
        assertEquals(
            PetOutfit.PARTY_HAT,
            SeasonAndHolidayResolver.pickOutfitForSlot(LocalDate.of(2026, 6, 21), 0, PetOutfit.BEANIE, Random(1))
        )
        assertEquals(
            PetOutfit.SANTA_HAT,
            SeasonAndHolidayResolver.pickOutfitForSlot(LocalDate.of(2026, 12, 25), 0, PetOutfit.BASEBALL_CAP, Random(1))
        )
        assertEquals(
            PetOutfit.EASTER_BUNNY_EARS,
            SeasonAndHolidayResolver.pickOutfitForSlot(LocalDate.of(2026, 4, 5), 0, PetOutfit.NONE, Random(1))
        )
        val springPick = SeasonAndHolidayResolver.pickOutfitForSlot(
            LocalDate.of(2026, 5, 10),
            0,
            PetOutfit.SCARF,
            Random(5)
        )
        assertNotEquals(PetOutfit.SCARF, springPick)
    }

    @Test
    fun appCategoryClassifierIdentifiesAllReaderSocialMapsSettingsBankingClockFitnessApps() {
        assertEquals(AppCategory.BROWSER_OR_READER, AppCategoryClassifier.classify("app.mihon"))
        assertEquals(AppCategory.BROWSER_OR_READER, AppCategoryClassifier.classify("eu.kanade.tachiyomi"))
        assertEquals(AppCategory.BROWSER_OR_READER, AppCategoryClassifier.classify("com.rajarsheechatterjee.LNReader"))
        assertEquals(AppCategory.BROWSER_OR_READER, AppCategoryClassifier.classify("com.sec.android.app.sbrowser"))
        assertEquals(AppCategory.BROWSER_OR_READER, AppCategoryClassifier.classify("com.reddit.frontpage"))

        // Social & Portrait Video incl. TikTok Pro / mods & Instagram
        assertEquals(AppCategory.PORTRAIT_VIDEO, AppCategoryClassifier.classify("com.zhiliaoapp.musically"))
        assertEquals(AppCategory.PORTRAIT_VIDEO, AppCategoryClassifier.classify("com.ss.android.ugc.trill"))
        assertEquals(AppCategory.PORTRAIT_VIDEO, AppCategoryClassifier.classify("com.tiktok.pro.mod"))
        assertEquals(AppCategory.PORTRAIT_VIDEO, AppCategoryClassifier.classify("com.instagram.android"))
        assertEquals(AppCategory.PORTRAIT_VIDEO, AppCategoryClassifier.classify("com.google.android.youtube"))

        // New App Contexts
        assertEquals(AppCategory.NAVIGATION_MAPS, AppCategoryClassifier.classify("com.google.android.apps.maps"))
        assertEquals(AppCategory.NAVIGATION_MAPS, AppCategoryClassifier.classify("com.waze"))
        assertEquals(AppCategory.SYSTEM_SETTINGS, AppCategoryClassifier.classify("com.android.settings"))
        assertEquals(AppCategory.SYSTEM_SETTINGS, AppCategoryClassifier.classify("com.samsung.android.settings"))
        assertEquals(AppCategory.SHOPPING_BANKING, AppCategoryClassifier.classify("com.amazon.mShop.android.shopping"))
        assertEquals(AppCategory.SHOPPING_BANKING, AppCategoryClassifier.classify("com.paypal.android.p2pmobile"))
        assertEquals(AppCategory.SHOPPING_BANKING, AppCategoryClassifier.classify("de.c24.bank"))
        assertEquals(AppCategory.SHOPPING_BANKING, AppCategoryClassifier.classify("com.starfinanz.smob.android.sfinanzstatus"))
        assertEquals(AppCategory.CALENDAR_CLOCK, AppCategoryClassifier.classify("com.google.android.calendar"))
        assertEquals(AppCategory.CALENDAR_CLOCK, AppCategoryClassifier.classify("com.sec.android.app.clockpackage"))
        assertEquals(AppCategory.FITNESS_GYM, AppCategoryClassifier.classify("com.yazio.android"))
        assertEquals(AppCategory.FITNESS_GYM, AppCategoryClassifier.classify("com.garmin.android.apps.connectmobile"))
        assertEquals(AppCategory.FITNESS_GYM, AppCategoryClassifier.classify("com.strava"))

        assertEquals(AppCategory.GENERAL, AppCategoryClassifier.classify("com.pixelpet.companion"))
    }

    @Test
    fun sPenHydrationTrackerNextOutfitAndActionBarRegistryWork() {
        // S-Pen broadcast parsing
        assertEquals(
            true,
            SPenTriggerMonitor.parsePenOut(SPenTriggerMonitor.ACTION_SAMSUNG_PEN_INSERT, hasExtra = true, penInsert = false)
        )
        assertEquals(
            false,
            SPenTriggerMonitor.parsePenOut(SPenTriggerMonitor.ACTION_SAMSUNG_PEN_INSERT, hasExtra = true, penInsert = true)
        )
        assertNull(SPenTriggerMonitor.parsePenOut("other.action", hasExtra = true, penInsert = false))

        // Hydration continuous screen-on stillness (65m threshold, 90m cooldown, movement reset)
        val tracker = HydrationMovementTracker()
        val start = 10_000L
        tracker.onScreenStateChanged(screenOn = true, nowMs = start)
        tracker.onAccelerometerSample(0f, 9.81f, 0f, start)
        assertFalse(
            tracker.checkReminderDue(
                nowMs = start + 50L * 60_000L,
                isScreenOn = true,
                isQuietDnd = false,
                isNight = false,
                isNapMode = false,
                isPaused = false
            )
        )
        // Motion movement resets stillness timer
        val movedAt = start + 55L * 60_000L
        tracker.onAccelerometerSample(3.2f, 9.81f, 0f, movedAt)
        assertFalse(
            tracker.checkReminderDue(
                nowMs = movedAt + 60L * 60_000L,
                isScreenOn = true,
                isQuietDnd = false,
                isNight = false,
                isNapMode = false,
                isPaused = false
            )
        )
        // Suppressed during DND/night/nap even after 65m
        val dueAt = movedAt + 66L * 60_000L
        assertFalse(
            tracker.checkReminderDue(
                nowMs = dueAt,
                isScreenOn = true,
                isQuietDnd = true,
                isNight = false,
                isNapMode = false,
                isPaused = false
            )
        )
        assertTrue(
            tracker.checkReminderDue(
                nowMs = dueAt,
                isScreenOn = true,
                isQuietDnd = false,
                isNight = false,
                isNapMode = false,
                isPaused = false
            )
        )
        // 90m cooldown suppresses immediate re-trigger even after another 70m
        assertFalse(
            tracker.checkReminderDue(
                nowMs = dueAt + 70L * 60_000L,
                isScreenOn = true,
                isQuietDnd = false,
                isNight = false,
                isNapMode = false,
                isPaused = false
            )
        )

        // Manual outfit cycling
        assertEquals(PetOutfit.BASEBALL_CAP, SeasonAndHolidayResolver.nextOutfit(PetOutfit.NONE))
        assertEquals(PetOutfit.BEANIE, SeasonAndHolidayResolver.nextOutfit(PetOutfit.BASEBALL_CAP))
        assertEquals(PetOutfit.BASEBALL_CAP, SeasonAndHolidayResolver.nextOutfit(PetOutfit.PARTY_HAT))

        // Action bar registry contains all 9 actions & formats status header cleanly
        val actions = com.pixelpet.companion.ui.PetActionBarRegistry.ACTIONS
        assertEquals(9, actions.size)
        assertEquals(
            setOf("nap", "skip", "coin", "dice", "rps", "oracle", "pet_snack", "outfit", "trick"),
            actions.map { it.id }.toSet()
        )
        assertEquals(
            "Schläft (Nickerchen)",
            com.pixelpet.companion.ui.PetActionBarRegistry.formatLiveStatusHeader(
                com.pixelpet.companion.engine.PetLiveStatus(isNapMode = true)
            )
        )
    }
}
