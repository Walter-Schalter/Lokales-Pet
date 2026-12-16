package com.pixelpet.companion.engine

import com.pixelpet.companion.state.AppCategory
import com.pixelpet.companion.state.KeyboardBounds
import com.pixelpet.companion.state.LedgeBounds
import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.triggers.TriggerEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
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
    fun coordinatesStayWithin4dpBoundsAlphaIs100AndBirthdayOutfitApplies() {
        var now = 10_000L
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { 10 to 0 },
            dateProvider = { LocalDate.of(2026, 6, 21) }, // Birthday -> Party Hat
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
        assertTrue(initial.xPx >= 580f)
        assertEquals(PetOutfit.PARTY_HAT, initial.appearance.outfit)
        assertFalse("Default touchable must be OFF", initial.touchable)

        engine.updateSettings(PetSettings(sizeDp = 36, cameraSide = CameraSide.LEFT))
        repeat(60) {
            now += 16L
            val snap = engine.tick(now)
            assertTrue(snap.xPx >= engine.minVisibleX())
            assertTrue(snap.xPx <= engine.maxVisibleX())
            assertEquals(1f, snap.alphaMultiplier, 0.001f)
        }
        assertTrue(engine.currentSnapshot(now).xPx < 500f)
    }

    @Test
    fun keyboardModeUsesGroundedWalkToFixedPerchTracksMultilineAndExhaustsSafely() {
        var now = 20_000L
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { 15 to 0 },
            dateProvider = { LocalDate.of(2026, 5, 10) },
            director = BehaviorDirector(Random(2)),
            random = Random(2)
        )
        engine.updateScreenBounds(testScreen())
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

        val immediate = engine.tick(now)
        assertEquals(PetState.MOVING_TO_TARGET, immediate.state)
        assertTrue("Movement must use grounded WALK pose", immediate.appearance.pose == PetPose.WALK_A || immediate.appearance.pose == PetPose.WALK_B)
        assertEquals(LoopMode.MOVING_60_FPS, immediate.loopMode)

        var arrivedSnap = immediate
        for (i in 0 until 150) {
            now += 16L
            arrivedSnap = engine.tick(now)
            if (arrivedSnap.state == PetState.KEYBOARD_ACTIVE) break
        }
        assertEquals(PetState.KEYBOARD_ACTIVE, arrivedSnap.state)
        assertFalse("Keyboard mode MUST stay click-through", arrivedSnap.touchable)
        assertEquals(engine.minVisibleX(), arrivedSnap.xPx, 2f)
        assertTrue(arrivedSnap.yPx <= inputLedge.top - 100f)

        // Multiline input growth tracks upward
        engine.updateAccessibilityWorld(
            packageName = "com.whatsapp",
            category = AppCategory.GENERAL,
            keyboard = kb,
            ledge = inputLedge.copy(top = 1260),
            passwordFocused = false,
            fullscreenApp = false,
            portraitVideoApp = false
        )
        repeat(40) {
            now += 16L
            engine.tick(now)
        }
        assertTrue(engine.currentSnapshot(now).yPx < arrivedSnap.yPx - 40f)

        // Exhaustion after >=15s continuous typing keeps full alpha & click-through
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
            ledge = inputLedge,
            passwordFocused = true,
            fullscreenApp = false,
            portraitVideoApp = false
        )
        val pwdSnap = engine.tick(now)
        assertEquals(PetState.PASSWORD_HIDE, pwdSnap.state)
        assertEquals(PetPose.COVER_EYES, pwdSnap.appearance.pose)

        // Closing keyboard smoothly returns to Camera Homebase
        engine.updateAccessibilityWorld(
            packageName = "com.whatsapp",
            category = AppCategory.GENERAL,
            keyboard = null,
            ledge = null,
            passwordFocused = false,
            fullscreenApp = false,
            portraitVideoApp = false
        )
        assertEquals(PetState.MOVING_TO_TARGET, engine.tick(now).state)
        repeat(150) {
            now += 16L
            engine.tick(now)
        }
        val homeAgain = engine.currentSnapshot(now)
        assertEquals(startSnap.xPx, homeAgain.xPx, 4f)
        assertEquals(startSnap.yPx, homeAgain.yPx, 4f)
    }

    @Test
    fun socialVideoAndMusicStayOnHomebaseAndRotateVariantsDuringLongSessions() {
        var now = 80_000L
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { 18 to 0 },
            dateProvider = { LocalDate.of(2026, 7, 15) },
            director = BehaviorDirector(Random(9)),
            random = Random(9)
        )
        engine.updateScreenBounds(testScreen())
        val (homeX, homeY, _) = engine.computeCameraHomebase()

        // TikTok stays firmly on Camera Homebase and rotates variants every 25-45s
        engine.updateAccessibilityWorld(
            packageName = "com.zhiliaoapp.musically",
            category = AppCategory.PORTRAIT_VIDEO,
            keyboard = null,
            ledge = null,
            passwordFocused = false,
            fullscreenApp = false,
            portraitVideoApp = true
        )
        val firstSocial = engine.tick(now)
        assertEquals(PetState.SOCIAL_VIDEO_MODE, firstSocial.state)
        assertEquals(homeX, firstSocial.xPx, 2f)
        assertEquals(homeY, firstSocial.yPx, 2f)

        now += 46_000L
        val secondSocial = engine.tick(now)
        assertEquals(PetState.SOCIAL_VIDEO_MODE, secondSocial.state)
        assertNotEquals(firstSocial.activeBehaviorId, secondSocial.activeBehaviorId)

        // Music stays firmly on Camera Homebase and rotates variants cleanly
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
        val firstMusic = engine.tick(now)
        assertEquals(PetState.MUSIC_VIBING, firstMusic.state)
        assertEquals(homeX, firstMusic.xPx, 2f)
        assertEquals(homeY, firstMusic.yPx, 2f)

        now += 46_000L
        val secondMusic = engine.tick(now)
        assertEquals(PetState.MUSIC_VIBING, secondMusic.state)
        assertNotEquals(firstMusic.activeBehaviorId, secondMusic.activeBehaviorId)
    }

    @Test
    fun hardwareTriggersAppContextsTiltInactivityKnockAndLateNightEmpathyWork() {
        var now = 100_000L
        var currentHour = 15
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { currentHour to 0 },
            dateProvider = { LocalDate.of(2026, 5, 10) },
            director = BehaviorDirector(Random(11)),
            random = Random(11)
        )
        engine.updateScreenBounds(testScreen())

        // Bluetooth headphones trigger happy headphones prep before music
        engine.onTrigger(TriggerEvent.BluetoothAudioConnected)
        assertEquals(PetState.BLUETOOTH_READY, engine.currentSnapshot(now).state)
        now += 4_000L
        engine.tick(now)

        // Silent / DND shush reaction
        engine.onTrigger(TriggerEvent.QuietModeChanged(isQuiet = true, triggeredNow = true))
        val shushSnap = engine.currentSnapshot(now)
        assertEquals(PetState.QUIET_SHUSH, shushSnap.state)
        assertEquals(PetPose.SHUSH_FINGER, shushSnap.appearance.pose)
        now += 3_500L
        engine.tick(now)

        // Battery 100% confetti/lightbulb reaction
        engine.onTrigger(TriggerEvent.BatteryFullReached)
        assertEquals(PetState.BATTERY_FULL, engine.currentSnapshot(now).state)
        now += 4_500L
        engine.tick(now)

        // Front & Back Camera & Torch checks
        engine.onTrigger(TriggerEvent.FrontCameraActiveChanged(true))
        assertEquals(PetState.CAMERA_SELFIE_POSE, engine.tick(now).state)
        engine.onTrigger(TriggerEvent.FrontCameraActiveChanged(false))

        engine.onTrigger(TriggerEvent.BackCameraActiveChanged(true))
        assertEquals(PetState.CAMERA_SNAP, engine.tick(now).state)
        engine.onTrigger(TriggerEvent.BackCameraActiveChanged(false))

        engine.onTrigger(TriggerEvent.TorchChanged(true))
        assertEquals(PetState.TORCH_REACTION, engine.tick(now).state)
        engine.onTrigger(TriggerEvent.TorchChanged(false))

        // Airplane & Network Lost
        engine.onTrigger(TriggerEvent.AirplaneModeChanged(true))
        assertEquals(PetState.AIRPLANE_MODE, engine.currentSnapshot(now).state)
        now += 7_000L
        engine.onTrigger(TriggerEvent.AirplaneModeChanged(false))
        engine.onTrigger(TriggerEvent.ConnectivityChanged(isOffline = true))
        assertEquals(PetState.NETWORK_LOST, engine.currentSnapshot(now).state)
        now += 4_500L
        engine.tick(now)

        // Portrait Tilt reaction braces sideward cleanly on homebase
        engine.onTrigger(TriggerEvent.TiltDetected(TiltDirection.LEFT))
        val tiltSnap = engine.currentSnapshot(now)
        assertEquals(PetState.TILT_REACTION, tiltSnap.state)
        assertTrue(tiltSnap.appearance.offsetXpx < 0)
        now += 2_000L
        engine.tick(now)

        // Shopping/Banking app context reaction
        engine.updateAccessibilityWorld(
            packageName = "com.paypal.android.p2pmobile",
            category = AppCategory.SHOPPING_BANKING,
            keyboard = null,
            ledge = null,
            passwordFocused = false,
            fullscreenApp = false,
            portraitVideoApp = false
        )
        assertEquals(PetState.APP_CONTEXT_REACT, engine.currentSnapshot(now).state)
        now += 6_000L
        engine.tick(now)

        // 2.5 minutes quiet screen triggers GLASS_KNOCK
        now += 155_000L
        assertEquals(PetState.GLASS_KNOCK, engine.tick(now).state)
        now += 4_000L
        assertEquals(PetState.SLEEPING, engine.tick(now).state)

        // Late-Night Empathy (02:00) gently blinks/yawns/pats pillow while screen stays on
        currentHour = 2
        now += 60_000L
        val nightEmpathy = engine.tick(now)
        assertEquals(PetState.LATE_NIGHT_EMPATHY, nightEmpathy.state)

        // Screen off immediately stops to 0 FPS
        engine.onTrigger(TriggerEvent.ScreenPowerChanged(false))
        val off = engine.currentSnapshot(now)
        assertFalse(off.visible)
        assertEquals(LoopMode.STOPPED_0_FPS, off.loopMode)
        assertNull(engine.recommendedWakeDelayMs(now))
    }
}
