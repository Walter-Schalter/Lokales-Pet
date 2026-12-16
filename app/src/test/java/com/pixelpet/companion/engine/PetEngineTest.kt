package com.pixelpet.companion.engine

import com.pixelpet.companion.state.AppCategory
import com.pixelpet.companion.state.KeyboardBounds
import com.pixelpet.companion.state.LedgeBounds
import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.triggers.TriggerEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class PetEngineTest {

    private fun testScreen(
        widthPx: Int = 1080,
        heightPx: Int = 2400,
        density: Float = 3f,
        isLandscape: Boolean = false
    ) = PetScreenBounds(
        widthPx = widthPx,
        heightPx = heightPx,
        density = density,
        safeTopPx = 110,
        safeBottomPx = 132,
        cameraCutoutLeftPx = 500,
        cameraCutoutRightPx = 580,
        cameraCutoutBottomPx = 110,
        hasCameraCutout = true,
        isLandscape = isLandscape
    )

    @Test
    fun coordinatesStrictlyStayWithin4dpVisibleBoundsAndAlphaStays100Percent() {
        var now = 10_000L
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { 14 to 0 },
            director = BehaviorDirector(Random(1)),
            random = Random(1)
        )
        val screen = testScreen()
        engine.updateScreenBounds(screen)
        engine.updateSettings(PetSettings(sizeDp = 36, cameraSide = CameraSide.RIGHT))

        val initial = engine.currentSnapshot(now)
        assertEquals(1f, initial.alphaMultiplier, 0.001f)
        assertTrue(initial.xPx >= engine.minVisibleX())
        assertTrue(initial.xPx <= engine.maxVisibleX())
        // Right of punch hole (580 + margin)
        assertTrue(initial.xPx >= 580f)
        assertFalse("Default touchable must be OFF (FLAG_NOT_TOUCHABLE)", initial.touchable)

        // Switching to left places companion cleanly inside left margin next to cutout
        engine.updateSettings(PetSettings(sizeDp = 36, cameraSide = CameraSide.LEFT))
        repeat(60) {
            now += 16L
            val snap = engine.tick(now)
            assertTrue("X=${snap.xPx} clipped left!", snap.xPx >= engine.minVisibleX())
            assertTrue("X=${snap.xPx} clipped right!", snap.xPx <= engine.maxVisibleX())
            assertEquals("Alpha must never dip", 1f, snap.alphaMultiplier, 0.001f)
        }
        val arrived = engine.currentSnapshot(now)
        assertTrue(arrived.xPx < 500f)
    }

    @Test
    fun keyboardModeUsesZeroTeleportFixedPerchTracksMultilineAndExhaustsAtFullAlpha() {
        var now = 20_000L
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { 15 to 0 },
            director = BehaviorDirector(Random(2)),
            random = Random(2)
        )
        engine.updateScreenBounds(testScreen())
        // Even with user touch enabled, keyboard mode forces touchable = false
        engine.updateSettings(PetSettings(touchInteractionEnabled = true))

        val startSnap = engine.currentSnapshot(now)
        val kb = KeyboardBounds(left = 0, top = 1480, right = 1080, bottom = 2400)
        val inputLedge = LedgeBounds(left = 40, top = 1360, right = 940, bottom = 1470, sourcePackage = "com.whatsapp", isFocused = true)

        engine.updateAccessibilityWorld(
            packageName = "com.whatsapp",
            category = AppCategory.GENERAL,
            keyboard = kb,
            ledge = inputLedge,
            passwordFocused = false,
            fullscreenApp = false,
            portraitVideoApp = false
        )

        // Must enter MOVING_TO_TARGET cleanly rather than teleporting to y=1246
        val immediate = engine.tick(now)
        assertEquals(PetState.MOVING_TO_TARGET, immediate.state)
        assertTrue("No instant jump allowed", immediate.yPx < 400f)
        assertEquals(LoopMode.MOVING_60_FPS, immediate.loopMode)

        // Advance smoothly at 60 FPS until arrival
        var arrivedSnap = immediate
        for (i in 0 until 150) {
            now += 16L
            arrivedSnap = engine.tick(now)
            if (arrivedSnap.state == PetState.KEYBOARD_ACTIVE) break
        }
        assertEquals(PetState.KEYBOARD_ACTIVE, arrivedSnap.state)
        assertFalse("Keyboard mode MUST stay click-through", arrivedSnap.touchable)
        // Must sit strictly at left margin above multiline input box (y <= inputLedge.top - petSizePx)
        assertEquals(engine.minVisibleX(), arrivedSnap.xPx, 2f)
        assertTrue(arrivedSnap.yPx <= inputLedge.top - 100f)

        // Grow multiline input field upward by 100px
        val grownLedge = inputLedge.copy(top = 1260)
        engine.updateAccessibilityWorld(
            packageName = "com.whatsapp",
            category = AppCategory.GENERAL,
            keyboard = kb,
            ledge = grownLedge,
            passwordFocused = false,
            fullscreenApp = false,
            portraitVideoApp = false
        )
        repeat(40) {
            now += 16L
            engine.tick(now)
        }
        val trackedSnap = engine.currentSnapshot(now)
        assertTrue("Should track upward with multiline box", trackedSnap.yPx < arrivedSnap.yPx - 40f)
        assertEquals(engine.minVisibleX(), trackedSnap.xPx, 2f)

        // Continuous typing >= 15s triggers KEYBOARD_EXHAUSTED with full 100% alpha
        repeat(34) {
            now += 500L
            engine.onTrigger(TriggerEvent.TypingImpulse)
            engine.tick(now)
        }
        val exhaustedSnap = engine.currentSnapshot(now)
        assertEquals(PetState.KEYBOARD_EXHAUSTED, exhaustedSnap.state)
        assertEquals(1f, exhaustedSnap.alphaMultiplier, 0.001f)
        assertFalse(exhaustedSnap.touchable)

        // Password focus hides eyes immediately
        engine.updateAccessibilityWorld(
            packageName = "com.whatsapp",
            category = AppCategory.GENERAL,
            keyboard = kb,
            ledge = grownLedge,
            passwordFocused = true,
            fullscreenApp = false,
            portraitVideoApp = false
        )
        val pwdSnap = engine.tick(now)
        assertEquals(PetState.PASSWORD_HIDE, pwdSnap.state)
        assertEquals(PetPose.COVER_EYES, pwdSnap.appearance.pose)
        assertFalse(pwdSnap.touchable)

        // Closing keyboard smoothly returns to Camera Homebase without teleporting
        engine.updateAccessibilityWorld(
            packageName = "com.whatsapp",
            category = AppCategory.GENERAL,
            keyboard = null,
            ledge = null,
            passwordFocused = false,
            fullscreenApp = false,
            portraitVideoApp = false
        )
        val returningSnap = engine.tick(now)
        assertEquals(PetState.MOVING_TO_TARGET, returningSnap.state)
        repeat(150) {
            now += 16L
            engine.tick(now)
        }
        val homeAgain = engine.currentSnapshot(now)
        assertEquals(startSnap.xPx, homeAgain.xPx, 4f)
        assertEquals(startSnap.yPx, homeAgain.yPx, 4f)
    }

    @Test
    fun phase3SystemTriggersChargeUnlockVolumeReadingAndZeroFpsIdleWork() {
        var now = 50_000L
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { 16 to 0 },
            director = BehaviorDirector(Random(5)),
            random = Random(5)
        )
        engine.updateScreenBounds(testScreen())

        // Charging trigger lasts 3.6 - 4.0 seconds
        engine.onTrigger(TriggerEvent.PowerConnected)
        assertEquals(PetState.CHARGING_REACTION, engine.currentSnapshot(now).state)
        now += 3_200L
        assertEquals(PetState.CHARGING_REACTION, engine.tick(now).state)
        now += 1_000L
        engine.tick(now)

        // Unlock greeting triggers cleanly
        engine.onTrigger(TriggerEvent.UnlockPresent)
        assertEquals(PetState.UNLOCK_GREETING, engine.currentSnapshot(now).state)
        now += 2_500L
        engine.tick(now)

        // Music + Loud Volume > 85%
        engine.onTrigger(TriggerEvent.MusicPlaybackChanged(true))
        val musicSnap = engine.tick(now)
        assertEquals(PetState.MUSIC_VIBING, musicSnap.state)
        assertTrue("Decelerated music bob interval", musicSnap.frameIntervalMs >= 280L)

        engine.onTrigger(TriggerEvent.HighVolumeDetected(0.92f))
        val volumeSnap = engine.tick(now)
        assertEquals(PetState.VOLUME_SHOCK, volumeSnap.state)
        assertEquals(PetPose.COVER_EARS, volumeSnap.appearance.pose)
        now += 3_500L
        engine.onTrigger(TriggerEvent.MusicPlaybackChanged(false))

        // Browser / Mihon reading mode starts after 8.5s without typing
        engine.updateAccessibilityWorld(
            packageName = "app.mihon",
            category = AppCategory.BROWSER_OR_READER,
            keyboard = null,
            ledge = null,
            passwordFocused = false,
            fullscreenApp = false,
            portraitVideoApp = false
        )
        now += 8_600L
        assertEquals(PetState.READING, engine.tick(now).state)

        // Fullscreen landscape auto-hides to 0 FPS
        engine.updateScreenBounds(testScreen(widthPx = 2400, heightPx = 1080, isLandscape = true))
        val hiddenSnap = engine.tick(now)
        assertFalse(hiddenSnap.visible)
        assertEquals(LoopMode.STOPPED_0_FPS, hiddenSnap.loopMode)
        assertNull(engine.recommendedWakeDelayMs(now))

        // Restoring portrait & turning screen OFF immediately drops to 0 FPS
        engine.updateScreenBounds(testScreen())
        engine.onTrigger(TriggerEvent.ScreenPowerChanged(false))
        val screenOffSnap = engine.currentSnapshot(now)
        assertFalse(screenOffSnap.visible)
        assertEquals(LoopMode.STOPPED_0_FPS, screenOffSnap.loopMode)
        assertNull(engine.recommendedWakeDelayMs(now))
    }

    @Test
    fun popcornAndMusicStayOnCameraHomebaseAndNoAngryDailyMood() {
        var now = 80_000L
        val director = BehaviorDirector(Random(9))
        director.forceDailyMoodForTest(DailyMood.PLAYFUL, now)
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { 18 to 0 },
            director = director,
            random = Random(9)
        )
        engine.updateScreenBounds(testScreen())
        val (homeX, homeY, _) = engine.computeCameraHomebase()

        // DailyMood.PLAYFUL must use friendly face, never >:) (PetEmotion.PLAYFUL)
        assertTrue(DailyMood.values().none { it.defaultEmotion == PetEmotion.PLAYFUL })
        assertEquals(PetEmotion.HAPPY, engine.currentSnapshot(now).appearance.emotion)

        // Portrait Video Popcorn mode stays anchored on Camera Homebase (not top-right corner)
        engine.updateAccessibilityWorld(
            packageName = "com.zhiliaoapp.musically",
            category = AppCategory.PORTRAIT_VIDEO,
            keyboard = null,
            ledge = null,
            passwordFocused = false,
            fullscreenApp = false,
            portraitVideoApp = true
        )
        repeat(30) {
            now += 16L
            engine.tick(now)
        }
        val popcornSnap = engine.currentSnapshot(now)
        assertEquals(PetState.PORTRAIT_VIDEO_CORNER, popcornSnap.state)
        assertEquals(homeX, popcornSnap.xPx, 2f)
        assertEquals(homeY, popcornSnap.yPx, 2f)

        // Music mode also stays anchored on Camera Homebase
        engine.updateAccessibilityWorld(
            packageName = "com.spotify.music",
            category = AppCategory.GENERAL,
            keyboard = null,
            ledge = null,
            passwordFocused = false,
            fullscreenApp = false,
            portraitVideoApp = false
        )
        engine.onTrigger(TriggerEvent.MusicPlaybackChanged(true))
        val musicSnap = engine.tick(now)
        assertEquals(PetState.MUSIC_VIBING, musicSnap.state)
        assertEquals(homeX, musicSnap.xPx, 2f)
        assertEquals(homeY, musicSnap.yPx, 2f)
    }
}
