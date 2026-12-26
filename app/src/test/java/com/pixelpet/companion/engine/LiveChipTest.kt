package com.pixelpet.companion.engine

import com.pixelpet.companion.state.AppCategory
import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.triggers.LiveChipKind
import com.pixelpet.companion.triggers.LiveChipTracker
import com.pixelpet.companion.triggers.TriggerEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/** Nachtrag Punkt 2: a live chip on the left sends the pet to the lookout until it is gone. */
class LiveChipTest {

    private val screen = PetScreenBounds(
        widthPx = 1080,
        heightPx = 2400,
        density = 3f,
        safeTopPx = 110,
        safeBottomPx = 132,
        cameraCutoutLeftPx = 500,
        cameraCutoutRightPx = 580,
        cameraCutoutBottomPx = 110,
        hasCameraCutout = true
    )

    private fun newEngine(clock: () -> Long): PetEngine {
        val engine = PetEngine(
            clockMs = clock,
            timeOfDayProvider = { 15 to 30 },
            dateProvider = { LocalDate.of(2026, 5, 12) },
            director = BehaviorDirector(Random(7)),
            random = Random(7)
        )
        engine.updateScreenBounds(screen)
        engine.updateSettings(PetSettings(sizeDp = 36))
        return engine
    }

    @Test
    fun trackerIsDebouncedInBothDirections() {
        val t = LiveChipTracker()
        t.musicActive = true
        assertFalse(t.isShown(0L))
        assertFalse(t.isShown(2_999L))
        assertTrue(t.isShown(3_000L))
        // Short pause: still shown
        t.musicActive = false
        assertTrue(t.isShown(5_000L))
        t.musicActive = true
        assertTrue(t.isShown(9_000L))
        // Real stop: gone after the leave delay
        t.musicActive = false
        assertTrue(t.isShown(10_000L))
        assertTrue(t.isShown(17_999L))
        assertFalse(t.isShown(18_000L))
        // Exact ends (timer / navigation notification removed, call over) count at once
        t.setListenerChips(mapOf("com.google.android.apps.maps" to LiveChipKind.NAVIGATION))
        assertFalse(t.isShown(18_500L))
        assertTrue(t.isShown(21_500L))
        t.setListenerChips(emptyMap())
        assertFalse(t.isShown(21_516L))
    }

    @Test
    fun withoutListenerOnlyTimersCountAndEndWithTheAlarm() {
        val t = LiveChipTracker()
        // Navigation end is invisible without notification access: not counted at all
        t.onChipNotification("com.google.android.apps.maps", LiveChipKind.NAVIGATION, 0L)
        assertFalse(t.isRawActive(1_000L))

        t.onChipNotification("com.sec.android.app.clockpackage", LiveChipKind.TIMER, 0L)
        assertTrue(t.isRawActive(1_000L))
        t.onAlarmEnded()
        assertFalse(t.isRawActive(1_000L))
    }

    @Test
    fun listenerListIsExactNavigationEndsImmediately() {
        val t = LiveChipTracker()
        t.setListenerChips(mapOf("com.google.android.apps.maps" to LiveChipKind.NAVIGATION))
        assertTrue(t.isRawActive(1_000L))
        t.setListenerChips(emptyMap())
        assertFalse(t.isRawActive(1_001L))
    }

    @Test
    fun classifyNeedsOngoingAndUsesCategoryOrPackage() {
        assertNull(LiveChipTracker.classify("com.google.android.apps.maps", "navigation", ongoing = false))
        assertEquals(LiveChipKind.NAVIGATION, LiveChipTracker.classify("x.y", "navigation", ongoing = true))
        assertEquals(LiveChipKind.TIMER, LiveChipTracker.classify("x.y", "stopwatch", ongoing = true))
        assertEquals(LiveChipKind.TIMER, LiveChipTracker.classify("com.sec.android.app.clockpackage", null, ongoing = true))
        assertEquals(LiveChipKind.NAVIGATION, LiveChipTracker.classify("com.waze", "service", ongoing = true))
        assertNull(LiveChipTracker.classify("com.whatsapp", "msg", ongoing = true))
    }

    private fun run(engine: PetEngine, nowRef: LongArray, ms: Long) {
        val end = nowRef[0] + ms
        while (nowRef[0] < end) {
            nowRef[0] += 16L
            CameraSafety.assertOffHole(engine.tick(nowRef[0]))
        }
    }

    @Test
    fun musicSendsPetRightAShortPauseDoesNotAndStopBringsItHome() {
        val now = longArrayOf(60_000L)
        val engine = newEngine { now[0] }
        assertEquals(PetZone.HOME, engine.activeZone())

        engine.onTrigger(TriggerEvent.MusicPlaybackChanged(true))
        run(engine, now, 2_000L)
        assertEquals("not before the enter delay", PetZone.HOME, engine.activeZone())
        run(engine, now, 12_000L)
        assertEquals(PetZone.LOOKOUT, engine.activeZone())
        assertEquals(LookoutPurpose.LIVE_CHIP, engine.activeLookoutPurpose())

        // Short pause (next track): stays right
        engine.onTrigger(TriggerEvent.MusicPlaybackChanged(false))
        run(engine, now, 5_000L)
        engine.onTrigger(TriggerEvent.MusicPlaybackChanged(true))
        run(engine, now, 10_000L)
        assertEquals(PetZone.LOOKOUT, engine.activeZone())

        // Music really stops: home again after leave delay + linger
        engine.onTrigger(TriggerEvent.MusicPlaybackChanged(false))
        run(engine, now, 6_000L)
        assertEquals(PetZone.LOOKOUT, engine.activeZone())
        run(engine, now, 30_000L)
        assertEquals(PetZone.HOME, engine.activeZone())
    }

    @Test
    fun soundOfAnOpenVideoAppIsNoChip() {
        val now = longArrayOf(60_000L)
        val engine = newEngine { now[0] }
        engine.updateAccessibilityWorld(
            packageName = "com.instagram.android",
            category = AppCategory.PORTRAIT_VIDEO,
            keyboard = null,
            ledge = null,
            passwordFocused = false,
            fullscreenApp = false,
            portraitVideoApp = true
        )
        engine.onTrigger(TriggerEvent.MusicPlaybackChanged(true))
        run(engine, now, 20_000L)
        assertEquals("Reels sound keeps the pet home", PetZone.HOME, engine.activeZone())
        assertTrue(engine.activeLookoutPurpose() != LookoutPurpose.LIVE_CHIP)

        // Leaving Instagram while music keeps playing (e.g. background player): chip counts again
        engine.updateAccessibilityWorld(
            packageName = "com.sec.android.app.launcher",
            category = AppCategory.GENERAL,
            keyboard = null,
            ledge = null,
            passwordFocused = false,
            fullscreenApp = false,
            portraitVideoApp = false
        )
        run(engine, now, 15_000L)
        assertEquals(PetZone.LOOKOUT, engine.activeZone())
    }

    @Test
    fun trackerIgnoresMusicFromTheForegroundApp() {
        val t = LiveChipTracker()
        t.musicFromForegroundApp = true
        t.musicActive = true
        t.isShown(0L)
        assertFalse(t.isShown(10_000L))
        t.musicFromForegroundApp = false
        t.isShown(10_000L)
        assertTrue(t.isShown(14_000L))
    }

    @Test
    fun withNotificationAccessOnlyAPlayingPlayerCountsAsMusic() {
        val now = longArrayOf(60_000L)
        val engine = newEngine { now[0] }
        // Sound or video inside an ordinary app: no player notification, no chip
        engine.updateLiveChipNotifications(emptyMap())
        engine.onTrigger(TriggerEvent.MusicPlaybackChanged(true))
        run(engine, now, 20_000L)
        assertEquals(PetZone.HOME, engine.activeZone())
        assertTrue(engine.activeLookoutPurpose() != LookoutPurpose.LIVE_CHIP)

        // A real player starts
        engine.updateLiveChipNotifications(mapOf("com.spotify.music" to LiveChipKind.MUSIC))
        run(engine, now, 15_000L)
        assertEquals(PetZone.LOOKOUT, engine.activeZone())

        // Player paused while the app's sound goes on: home again
        engine.updateLiveChipNotifications(emptyMap())
        run(engine, now, 35_000L)
        assertEquals(PetZone.HOME, engine.activeZone())
    }

    @Test
    fun aPlayerWithoutSoundIsNoChip() {
        val t = LiveChipTracker()
        t.setListenerChips(mapOf("com.spotify.music" to LiveChipKind.MUSIC))
        assertFalse(t.isRawActive(1_000L))
        t.musicActive = true
        assertTrue(t.isRawActive(1_000L))
    }

    @Test
    fun callAndNavigationChipAlsoMoveThePet() {
        val now = longArrayOf(60_000L)
        val engine = newEngine { now[0] }
        engine.onTrigger(TriggerEvent.CallStateChanged(CallAudioState.IN_CALL))
        run(engine, now, 15_000L)
        assertEquals(PetZone.LOOKOUT, engine.activeZone())
        engine.onTrigger(TriggerEvent.CallStateChanged(CallAudioState.IDLE))
        run(engine, now, 30_000L)
        assertEquals(PetZone.HOME, engine.activeZone())

        engine.updateLiveChipNotifications(mapOf("com.google.android.apps.maps" to LiveChipKind.NAVIGATION))
        run(engine, now, 15_000L)
        assertEquals(PetZone.LOOKOUT, engine.activeZone())
        // Navigation ends: back home after the leave delay + linger, no 30-minute wait
        engine.updateLiveChipNotifications(emptyMap())
        run(engine, now, 20_000L)
        assertEquals(PetZone.HOME, engine.activeZone())
    }

    @Test
    fun theFlatDisappearsWhileAChipIsShownAndComesBackWithThePet() {
        val now = longArrayOf(60_000L)
        val engine = newEngine { now[0] }
        run(engine, now, 1_000L)
        assertTrue("room shown at home", engine.tick(now[0]).zoneOverlay.room != null)

        engine.updateLiveChipNotifications(mapOf("com.sec.android.app.clockpackage" to LiveChipKind.TIMER))
        run(engine, now, 3_500L)
        assertNull("room gone as soon as the chip counts", engine.tick(now[0]).zoneOverlay.room)
        run(engine, now, 20_000L)
        assertEquals(PetZone.LOOKOUT, engine.activeZone())
        assertNull(engine.tick(now[0]).zoneOverlay.room)

        // Chip gone: the room is back at once, the pet walks home without finishing its long lookout sit
        engine.updateLiveChipNotifications(emptyMap())
        run(engine, now, 100L)
        assertTrue("room back with the chip gone", engine.tick(now[0]).zoneOverlay.room != null)
        run(engine, now, 12_000L)
        assertEquals(PetZone.HOME, engine.activeZone())
        assertTrue(engine.tick(now[0]).zoneOverlay.room != null)
    }
}
