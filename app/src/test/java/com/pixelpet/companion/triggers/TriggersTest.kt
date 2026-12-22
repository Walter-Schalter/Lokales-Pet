package com.pixelpet.companion.triggers

import com.pixelpet.companion.engine.Holiday
import com.pixelpet.companion.engine.PetOutfit
import com.pixelpet.companion.engine.Season
import com.pixelpet.companion.engine.TiltDirection
import com.pixelpet.companion.engine.VisitorKind
import com.pixelpet.companion.engine.WeatherCondition
import com.pixelpet.companion.state.AppCategory
import com.pixelpet.companion.state.AppCategoryClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

class TriggersTest {

    @Test
    fun scrollTrackerNoticesOnlyLongScrollingAndRarely() {
        val tracker = ScrollTracker()
        val start = 1_000L
        // Scrolling every 2 s for two hours: first after 5 min, then at most every 45 min.
        val hits = (0L..3_600L).map { start + it * 2_000L }.filter { tracker.recordScroll(it) }.map { (it - start) / 60_000L }
        assertEquals(listOf(5L, 50L, 95L), hits)

        // Short bursts with real pauses never count.
        val calm = ScrollTracker()
        var t = start
        repeat(100) {
            repeat(30) {
                assertFalse(calm.recordScroll(t))
                t += 100L
            }
            t += 30_000L
        }
    }

    @Test
    fun lowBatteryIsMentionedOncePerDischargeEvenAcrossRestarts() {
        var stored = false
        fun create() = LowBatteryNotice(load = { stored }, save = { stored = it })
        var notice = create()
        notice.onBatteryLevel(15, isCharging = false)
        assertFalse(notice.isDue())
        notice.onBatteryLevel(14, isCharging = false)
        assertTrue(notice.isDue())
        notice.markShown(1_000L)
        assertFalse(notice.isDue())
        assertTrue(notice.isLeaning(2_000L))
        assertFalse(notice.isLeaning(1_000L + LowBatteryNotice.LEAN_MS))
        notice.onBatteryLevel(9, isCharging = false)
        assertFalse(notice.isDue())

        notice = create()
        notice.onBatteryLevel(8, isCharging = false)
        assertFalse("restart", notice.isDue())
        notice.onBatteryLevel(12, isCharging = true)
        notice.onBatteryLevel(11, isCharging = false)
        assertFalse("short stop at the charger", notice.isDue())
        notice.onBatteryLevel(60, isCharging = true)
        notice.onBatteryLevel(14, isCharging = false)
        assertTrue("next discharge", notice.isDue())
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

        // Action bar registry contains all 11 actions & formats status header cleanly
        val actions = com.pixelpet.companion.ui.PetActionBarRegistry.ACTIONS
        assertEquals(11, actions.size)
        assertEquals(
            setOf("nap", "skip", "coin", "dice", "rps", "oracle", "pet_snack", "outfit", "trick", "ball", "zero_g"),
            actions.map { it.id }.toSet()
        )
        assertEquals(
            "Schläft (Nickerchen)",
            com.pixelpet.companion.ui.PetActionBarRegistry.formatLiveStatusHeader(
                com.pixelpet.companion.engine.PetLiveStatus(isNapMode = true)
            )
        )
    }

    @Test
    fun weatherClassifierAndOpenMeteoParserWorkWithoutAndroidDependencies() {
        assertEquals(WeatherCondition.THUNDERSTORM, WeatherClassifier.classify(95, 10f))
        assertEquals(WeatherCondition.SNOW, WeatherClassifier.classify(71, 5f))
        assertEquals(WeatherCondition.SNOW, WeatherClassifier.classify(85, 5f))
        assertEquals(WeatherCondition.RAIN, WeatherClassifier.classify(51, 8f))
        assertEquals(WeatherCondition.RAIN, WeatherClassifier.classify(61, 12f))
        assertEquals(WeatherCondition.RAIN, WeatherClassifier.classify(80, 12f))
        assertEquals(WeatherCondition.STRONG_WIND, WeatherClassifier.classify(3, 35f))
        assertEquals(WeatherCondition.CLEAR_SUN, WeatherClassifier.classify(0, 5f))
        assertEquals(WeatherCondition.CLEAR_SUN, WeatherClassifier.classify(1, 5f))
        assertEquals(WeatherCondition.NEUTRAL, WeatherClassifier.classify(3, 8f))

        val geocodingJson = """{"results":[{"id":2867714,"name":"M\u00fcnchen","latitude":48.1374,"longitude":11.5755,"country":"Germany"}]}"""
        val geo = OpenMeteoParser.parseGeocodingResponse(geocodingJson)
        assertNotNull(geo)
        assertEquals("München", geo!!.name)
        assertEquals("Germany", geo.country)
        assertEquals(48.1374, geo.latitude, 0.0001)
        assertEquals(11.5755, geo.longitude, 0.0001)

        val forecastJson = """{"current":{"time":"2026-12-16T12:00","weather_code":61,"wind_speed_10m":14.2}}"""
        val forecast = OpenMeteoParser.parseForecastResponse(forecastJson)
        assertNotNull(forecast)
        assertEquals(61, forecast!!.weatherCode)
        assertEquals(14.2f, forecast.windSpeedKmh, 0.01f)

        assertNull(OpenMeteoParser.parseGeocodingResponse("{}"))
        assertNull(OpenMeteoParser.parseForecastResponse("invalid json"))
    }

    @Test
    fun reunionTriggerAndDailyEventTrackersRespectThresholdsAndDailyLimits() {
        val zone = ZoneId.of("UTC")
        var storedOffEpoch = 0L
        var storedOffDate = ""
        var storedMorningDate = ""
        val reunion = ReunionTriggerTracker(
            loadLastScreenOffEpochMs = { storedOffEpoch },
            saveLastScreenOffEpochMs = { storedOffEpoch = it },
            loadLastScreenOffDateIso = { storedOffDate },
            saveLastScreenOffDateIso = { storedOffDate = it },
            loadLastMorningReunionDateIso = { storedMorningDate },
            saveLastMorningReunionDateIso = { storedMorningDate = it }
        )

        val day1Afternoon = 1_765_890_000_000L // arbitrary epoch in Dec 2025/2026
        val d1Date = java.time.Instant.ofEpochMilli(day1Afternoon).atZone(zone).toLocalDate()
        reunion.onScreenOff(day1Afternoon, zone)
        // < 2h same day -> false
        assertFalse(reunion.onUnlock(day1Afternoon + 45L * 60_000L, d1Date, localHour = 15))
        // >= 2h -> true, immediate duplicate broadcast -> false
        assertTrue(reunion.onUnlock(day1Afternoon + 125L * 60_000L, d1Date, localHour = 17))
        assertFalse(reunion.onUnlock(day1Afternoon + 125L * 60_000L + 500L, d1Date, localHour = 17))

        // Overnight screen-off -> first morning unlock -> true, second morning unlock same day -> false
        val nightOff = day1Afternoon + 6L * 3_600_000L
        val nextDay = java.time.Instant.ofEpochMilli(nightOff + 45L * 60_000L).atZone(zone).toLocalDate().let {
            if (it == d1Date) d1Date.plusDays(1) else it
        }
        reunion.onScreenOff(nightOff, zone)
        assertTrue(reunion.onUnlock(nightOff + 45L * 60_000L, nextDay, localHour = 7))
        reunion.onScreenOff(nightOff + 50L * 60_000L, zone)
        assertFalse(reunion.onUnlock(nightOff + 95L * 60_000L, nextDay, localHour = 8))

        // DailyEventTracker: 1 gift/day + alternating Chick/Kitten mini-visitor 1x/day + morning sync 1x/day
        var lastGiftDate = ""
        var lastVisitorDate = ""
        var lastVisitorKind: VisitorKind? = null
        var lastMorningSyncDate = ""
        val daily = DailyEventTracker(
            loadLastGiftDateIso = { lastGiftDate },
            saveLastGiftDateIso = { lastGiftDate = it },
            loadLastVisitorDateIso = { lastVisitorDate },
            saveLastVisitorDateIso = { lastVisitorDate = it },
            loadLastVisitorKind = { lastVisitorKind },
            saveLastVisitorKind = { lastVisitorKind = it },
            loadLastMorningSyncDateIso = { lastMorningSyncDate },
            saveLastMorningSyncDateIso = { lastMorningSyncDate = it }
        )

        val dayA = LocalDate.of(2026, 12, 16)
        val dayB = LocalDate.of(2026, 12, 17)
        val dayC = LocalDate.of(2026, 12, 18)

        assertTrue(daily.canGiveGiftToday(dayA))
        daily.markGiftGivenToday(dayA)
        assertFalse(daily.canGiveGiftToday(dayA))
        assertTrue(daily.canGiveGiftToday(dayB))

        assertTrue(daily.canSpawnVisitorToday(dayA))
        val firstKind = daily.nextVisitorKind()
        assertEquals(VisitorKind.CHICK, firstKind)
        daily.markVisitorSpawnedToday(dayA, firstKind)
        assertFalse(daily.canSpawnVisitorToday(dayA))
        assertTrue(daily.canSpawnVisitorToday(dayB))
        val secondKind = daily.nextVisitorKind()
        assertEquals(VisitorKind.KITTEN, secondKind)
        daily.markVisitorSpawnedToday(dayB, secondKind)
        assertEquals(VisitorKind.CHICK, daily.nextVisitorKind())
        assertTrue(daily.canSpawnVisitorToday(dayC))

        assertTrue(daily.canTriggerMorningSyncToday(dayA))
        daily.markMorningSyncTriggeredToday(dayA)
        assertFalse(daily.canTriggerMorningSyncToday(dayA))
        assertTrue(daily.canTriggerMorningSyncToday(dayB))
    }

    @Test
    fun lightSensorClassifierGentleRockingAndContinuousTiltWorkCleanly() {
        val light = LightSensorClassifier()
        // Ambient room light -> sudden shadow (<5 lx) -> Peekaboo reveal within 1..8s
        assertNull(light.onLuxSample(180f, 1_000L, isEveningOrNight = false))
        assertEquals(LightSignal.SHADOW_START, light.onLuxSample(2.0f, 2_000L, isEveningOrNight = false))
        assertEquals(LightSignal.PEEKABOO_REVEAL, light.onLuxSample(140f, 3_500L, isEveningOrNight = false))

        // Prolonged darkness in evening -> initial shadow reaction, then DARK_EXPLORE after >= 45s
        assertEquals(LightSignal.SHADOW_START, light.onLuxSample(1.5f, 15_000L, isEveningOrNight = true))
        assertEquals(LightSignal.DARK_EXPLORE, light.onLuxSample(1.5f, 65_000L, isEveningOrNight = true))

        // Bright sun (> 15,000 lx)
        assertEquals(LightSignal.BRIGHT_SUN, light.onLuxSample(18_500f, 70_000L, isEveningOrNight = false))

        // Gentle rocking: smooth low-G left-right oscillations over ~1.6s trigger rocking without sharp G spikes
        val rock = GentleRockDetector()
        assertFalse(rock.onSample(3.0f, 9.2f, 1.0f, 1_000L))
        assertFalse(rock.onSample(-3.0f, 9.2f, 1.0f, 1_550L))
        assertFalse(rock.onSample(3.0f, 9.2f, 1.0f, 2_100L))
        assertTrue(rock.onSample(-3.0f, 9.2f, 1.0f, 2_650L))
        // Sharp G-spike rejects rocking
        assertFalse(rock.onSample(24.0f, 9.2f, 1.0f, 20_000L))

        // Continuous normalized tilt X for ball physics
        assertEquals(0f, TiltDetector.computeNormalizedTiltX(0.2f, 9.7f, 0.2f), 0.001f)
        assertEquals(0f, TiltDetector.computeNormalizedTiltX(5.0f, 0.5f, 9.5f), 0.001f)
        assertTrue(TiltDetector.computeNormalizedTiltX(5.4f, 7.5f, 1.0f) < -0.5f)
        assertTrue(TiltDetector.computeNormalizedTiltX(-5.4f, 7.5f, 1.0f) > 0.5f)
    }

    @Test
    fun volumeButtonFastChargeAndPrivacySafeClipboardDetectorsWorkAccurately() {
        // Volume rapid tap & max volume (100%)
        val volTracker = VolumeButtonTracker()
        assertNull(volTracker.onVolumeEvent(5, 15, 1_000L))
        assertNull(volTracker.onVolumeEvent(6, 15, 1_250L))
        assertEquals(VolumeSignal.RAPID_TAP, volTracker.onVolumeEvent(7, 15, 1_500L))
        assertEquals(VolumeSignal.MAX_VOLUME, volTracker.onVolumeEvent(15, 15, 5_000L))

        // Fast charge detection via AC + >= ~15W current*voltage (handles both + and - uA conventions)
        assertFalse(
            FastChargeDetector.isFastCharging(
                plugged = android.os.BatteryManager.BATTERY_PLUGGED_USB,
                voltageMv = 5_000,
                currentNowRaw = 500_000
            )
        )
        assertTrue(
            FastChargeDetector.isFastCharging(
                plugged = android.os.BatteryManager.BATTERY_PLUGGED_AC,
                voltageMv = 9_000,
                currentNowRaw = 2_400_000
            )
        )
        assertTrue(
            FastChargeDetector.isFastCharging(
                plugged = android.os.BatteryManager.BATTERY_PLUGGED_AC,
                voltageMv = 5_000,
                currentNowRaw = -3_400_000
            )
        )

        // Screenshot, Media package, Clock alarm & Privacy-safe visual Copy/Paste heuristics
        assertTrue(ClipboardActionDetector.detectScreenshotWindow("com.samsung.android.app.smartcapture", "CaptureActivity"))
        assertTrue(ClipboardActionDetector.detectMediaNotificationPackage("com.spotify.music"))
        assertFalse(ClipboardActionDetector.detectMediaNotificationPackage("com.pixelpet.companion"))
        assertTrue(ClipboardActionDetector.detectClockAlarmAlertWindow("com.sec.android.app.clockpackage", "AlarmAlertActivity"))

        assertEquals(
            ClipboardVisualSignal.COPY,
            ClipboardActionDetector.detectClipboardVisualEvent(
                isWindowEvent = true,
                isTextChangedEvent = false,
                packageName = "com.samsung.android.clipboarduiservice",
                className = "ClipboardWindow",
                addedCount = 0,
                removedCount = 0,
                isPassword = false,
                hasCopiedPaper = false
            )
        )
        assertEquals(
            ClipboardVisualSignal.PASTE,
            ClipboardActionDetector.detectClipboardVisualEvent(
                isWindowEvent = false,
                isTextChangedEvent = true,
                packageName = "com.example.editor",
                className = "EditText",
                addedCount = 12,
                removedCount = 0,
                isPassword = false,
                hasCopiedPaper = true
            )
        )
        assertNull(
            ClipboardActionDetector.detectClipboardVisualEvent(
                isWindowEvent = false,
                isTextChangedEvent = true,
                packageName = "com.example.editor",
                className = "EditText",
                addedCount = 12,
                removedCount = 0,
                isPassword = true,
                hasCopiedPaper = true
            )
        )
    }

    @Test
    fun thermalHysteresisTypingRhythmScrollCadenceAndMessengerClassifierWork() {
        // 1. DeviceTemperatureDetector (>41C warm with <=38.5C hysteresis; <10C cold with >=13C hysteresis)
        val thermal = DeviceTemperatureDetector(cooldownMs = 180_000L)
        assertNull(thermal.evaluate(350, 1_000L))
        val warm = thermal.evaluate(415, 2_000L)!!
        assertEquals(com.pixelpet.companion.engine.DeviceThermalState.WARM, warm.state)
        assertTrue(warm.shouldTriggerReaction)
        // Inside hysteresis band (39.5 C) -> remains WARM without re-triggering
        assertNull(thermal.evaluate(395, 3_000L))
        val cooled = thermal.evaluate(380, 4_000L)!!
        assertEquals(com.pixelpet.companion.engine.DeviceThermalState.NORMAL, cooled.state)
        assertFalse(cooled.shouldTriggerReaction)
        val cold = thermal.evaluate(95, 50_000L)!!
        assertEquals(com.pixelpet.companion.engine.DeviceThermalState.COLD, cold.state)
        assertTrue(cold.shouldTriggerReaction)
        assertNull(thermal.evaluate(110, 51_000L))
        val warmedBack = thermal.evaluate(135, 52_000L)!!
        assertEquals(com.pixelpet.companion.engine.DeviceThermalState.NORMAL, warmedBack.state)

        // 2. TypingRhythmTracker: integer counts only, resets strictly on password focus
        val rhythm = TypingRhythmTracker()
        assertEquals(
            TypingRhythmKind.MASS_DELETE,
            rhythm.recordChange(1_000L, addedCount = 0, removedCount = 14, isPasswordField = false)
        )
        assertNull(rhythm.recordChange(2_000L, addedCount = 10, removedCount = 0, isPasswordField = true))
        var t = 30_000L
        var sawFlow = false
        repeat(9) {
            t += 120L
            if (rhythm.recordChange(t, addedCount = 3, removedCount = 0, isPasswordField = false) == TypingRhythmKind.FAST_FLOW) {
                sawFlow = true
            }
        }
        assertTrue("Sustained rapid typing should trigger FAST_FLOW", sawFlow)

        // 3. ScrollTracker calm page-turn vs fast fling cadence
        val scroll = ScrollTracker()
        assertFalse(scroll.recordScrollCadence(1_000L, deltaPx = 180).steadyReadTriggered)
        assertFalse(scroll.recordScrollCadence(2_200L, deltaPx = 180).steadyReadTriggered)
        assertTrue(scroll.recordScrollCadence(3_400L, deltaPx = 180).steadyReadTriggered)
        assertTrue(scroll.recordScrollCadence(20_000L, deltaPx = 1_100).fastFlingTriggered)

        // 4. Package-only Messenger classification
        assertEquals(AppCategory.MESSENGER, AppCategoryClassifier.classify("com.whatsapp"))
        assertEquals(AppCategory.MESSENGER, AppCategoryClassifier.classify("org.telegram.messenger"))
        assertEquals(AppCategory.MESSENGER, AppCategoryClassifier.classify("org.thoughtcrime.securesms"))
        assertEquals(AppCategory.MESSENGER, AppCategoryClassifier.classify("com.discord"))
        assertEquals(AppCategory.MESSENGER, AppCategoryClassifier.classify("ch.threema.app"))
        assertEquals(AppCategory.MESSENGER, AppCategoryClassifier.classify("com.google.android.apps.messaging"))
    }

    @Test
    fun weatherAsksAtMostOncePerHourWhateverHappens() {
        val hour = WeatherFetchPolicy.FETCH_INTERVAL_MS
        val t = 1_800_000_000_000L
        assertEquals("never asked", 0L, WeatherFetchPolicy.waitMs(t, 0L))
        assertEquals("just asked, successful or not", hour, WeatherFetchPolicy.waitMs(t, t))
        assertEquals(1L, WeatherFetchPolicy.waitMs(t + hour - 1, t))
        assertEquals(0L, WeatherFetchPolicy.waitMs(t + hour, t))
        assertEquals("clock set back", hour, WeatherFetchPolicy.waitMs(t - 5 * hour, t))
    }

    @Test
    fun weatherOfAnotherPlaceOrFromLongAgoIsNotShown() {
        val t = 1_800_000_000_000L
        val hour = WeatherFetchPolicy.FETCH_INTERVAL_MS
        val rain = com.pixelpet.companion.state.CachedWeatherSnapshot(t, 61, 5f, place = "52.5,13.4")
        assertEquals(WeatherCondition.RAIN, WeatherFetchPolicy.conditionToShow(rain, "52.5,13.4", t + hour))
        assertEquals(WeatherCondition.NEUTRAL, WeatherFetchPolicy.conditionToShow(rain, "48.1,11.6", t + hour))
        assertEquals(WeatherCondition.NEUTRAL, WeatherFetchPolicy.conditionToShow(rain, "52.5,13.4", t + 4 * hour))
        assertEquals(WeatherCondition.NEUTRAL, WeatherFetchPolicy.conditionToShow(null, "52.5,13.4", t))
    }

    @Test
    fun weatherRequestCarriesOnlyACoarsePlace() {
        assertEquals(
            "https://api.open-meteo.com/v1/forecast?latitude=52.5&longitude=13.4&current=weather_code,wind_speed_10m",
            OpenMeteoClient.forecastUrl(52.52437, 13.41053)
        )
        assertFalse(com.pixelpet.companion.state.PetSettings().liveWeatherEnabled)
    }
}
