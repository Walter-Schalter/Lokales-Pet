package com.pixelpet.companion.engine

import com.pixelpet.companion.state.ActivityLevel
import com.pixelpet.companion.state.AppCategory
import com.pixelpet.companion.state.AppCategoryClassifier
import com.pixelpet.companion.state.KeyboardBounds
import com.pixelpet.companion.state.LedgeBounds
import com.pixelpet.companion.state.PetParkMode
import com.pixelpet.companion.state.PetPreferences
import com.pixelpet.companion.state.PetSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PetEngineTest {

    private val density = 3f
    private val petSizePx = 90 // 30dp * 3
    private val cutout = PetRect(left = 495, top = 24, right = 585, bottom = 114)
    private val bounds = PetScreenBounds(
        widthPx = 1080,
        heightPx = 2400,
        topInsetPx = 120,
        bottomInsetPx = 60,
        cutoutRect = cutout,
    )

    private fun newEngine(
        settings: PetSettings = PetSettings(),
        seed: Int = 42,
    ): PetEngine {
        return PetEngine(
            petSizePx = petSizePx,
            density = density,
            initialBounds = bounds,
            initialSettings = settings,
            director = BehaviorDirector(Random(seed)),
            random = Random(seed),
        )
    }

    @Test
    fun settingsDefaultsIncludeTouchDisabledByDefaultAndAllPhase2TogglesEnabled() {
        val defaults = PetSettings()
        assertEquals(30, defaults.sizeDp)
        assertEquals(100, defaults.opacityPercent)
        assertTrue(defaults.autoGhostEnabled)
        assertEquals(PetParkMode.ALTERNATING, defaults.parkMode)
        assertEquals(ActivityLevel.NORMAL, defaults.activityLevel)
        assertFalse("Touch interaction MUST be OFF by default for 100% click-through", defaults.touchInteractionEnabled)
        assertTrue(defaults.freeRoamEnabled)
        assertTrue(defaults.keyboardModeEnabled)
        assertTrue(defaults.musicHeadphonesEnabled)
        assertTrue(defaults.shakeReactionEnabled)
        assertTrue(defaults.nightModeEnabled)
        assertTrue(defaults.fullscreenAutoHideEnabled)
        assertTrue(defaults.microAndRareEventsEnabled)
        assertEquals(0.45f, PetPreferences.AUTO_GHOST_ALPHA, 0.001f)

        val clamped = PetSettings(sizeDp = 10, opacityPercent = 15, touchInteractionEnabled = true).normalized()
        assertEquals(24, clamped.sizeDp)
        assertEquals(30, clamped.opacityPercent)
        assertTrue(clamped.touchInteractionEnabled)
    }

    @Test
    fun startsDockedBesideCameraCutoutAtEventDrivenZeroFps() {
        val engine = newEngine()
        val snap = engine.snapshot()
        assertEquals(PetState.IDLE, snap.state)
        assertEquals(LoopMode.EVENT_DRIVEN, snap.loopMode)
        assertFalse(engine.isAnimating)
        assertEquals(PetParkSpot.CAMERA_RIGHT, engine.currentParkSpot)
        assertEquals(cutout.right + (4 * density).toInt(), snap.x)
        assertEquals(cutout.centerY - petSizePx / 2, snap.y)
        assertNotNull(engine.nextScheduledEventDelayMs())
    }

    @Test
    fun keyboardModeBongoCatStaminaExhaustionKeySprintAndForcedClickThrough() {
        val engine = newEngine()
        val kb = KeyboardBounds(left = 0, top = 1480, right = 1080, bottom = 2400)
        engine.updateKeyboardBounds(kb, nowMs = 1_000L)

        // First typing impulse enters Bongo-Cat on top edge of keyboard
        engine.onTypingImpulse(nowMs = 1_100L)
        var snap = engine.snapshot()
        assertEquals(PetState.KEYBOARD_TYPING, snap.state)
        assertEquals(LoopMode.STATIONARY_7_FPS, snap.loopMode)
        assertTrue("Keyboard mode must always force FLAG_NOT_TOUCHABLE", snap.forceNotTouchable)
        assertEquals(kb.top - petSizePx, snap.y)
        val firstPose = snap.appearance.pose
        assertTrue(firstPose == PetPose.BONGO_LEFT || firstPose == PetPose.BONGO_RIGHT)

        // Second impulse alternates paws
        engine.onTypingImpulse(nowMs = 1_450L)
        val secondPose = engine.snapshot().appearance.pose
        assertTrue(secondPose == PetPose.BONGO_LEFT || secondPose == PetPose.BONGO_RIGHT)
        assertTrue(firstPose != secondPose)

        // 5-15s continuous typing shows sweat drops
        var t = 2_000L
        while (t <= 7_000L) {
            engine.onTypingImpulse(nowMs = t)
            t += 1_000L
        }
        assertTrue(
            "Sweat drops should appear after 5s typing",
            PetProp.SWEAT_DROPS in engine.snapshot().appearance.props,
        )

        // Rapid burst (>= 5 events in 1.2s) triggers KEY_SPRINT with 65% opacity
        engine.onTypingImpulse(nowMs = 7_100L)
        engine.onTypingImpulse(nowMs = 7_200L)
        engine.onTypingImpulse(nowMs = 7_300L)
        engine.onTypingImpulse(nowMs = 7_400L)
        engine.onTypingImpulse(nowMs = 7_500L)
        snap = engine.snapshot()
        assertEquals(KeyboardSubMode.KEY_SPRINT, engine.keyboardSubMode)
        assertEquals(LoopMode.ACTIVE_60_FPS, snap.loopMode)
        assertEquals(0.65f, snap.alphaMultiplier, 0.01f)
        assertTrue(snap.forceNotTouchable)

        // Finish sprint back to bongo
        repeat(80) {
            if (engine.keyboardSubMode == KeyboardSubMode.BONGO_POUND) return@repeat
            engine.step(1f / 60f)
        }
        assertEquals(KeyboardSubMode.BONGO_POUND, engine.keyboardSubMode)

        // Continue steady typing past 15s -> KEYBOARD_EXHAUSTED for 5-8s
        var steadyT = 9_000L
        while (steadyT <= 17_500L && engine.state != PetState.KEYBOARD_EXHAUSTED) {
            engine.onTypingImpulse(nowMs = steadyT)
            steadyT += 1_000L
        }
        snap = engine.snapshot()
        assertEquals(PetState.KEYBOARD_EXHAUSTED, snap.state)
        assertEquals(PetEmotion.EXHAUSTED, snap.appearance.emotion)
        assertTrue(PetProp.SWEAT_DROPS in snap.appearance.props)
        assertTrue(snap.forceNotTouchable)
        assertEquals(LoopMode.STATIONARY_7_FPS, snap.loopMode)
    }

    @Test
    fun passwordFocusImmediatelyCoversEyesAndHidesUntilCleared() {
        val engine = newEngine()
        val kb = KeyboardBounds(left = 0, top = 1480, right = 1080, bottom = 2400)
        engine.updateKeyboardBounds(kb, nowMs = 500L)
        engine.onTypingImpulse(nowMs = 600L)
        assertEquals(PetState.KEYBOARD_TYPING, engine.state)

        engine.setPasswordFieldFocused(true, nowMs = 700L)
        val hiddenSnap = engine.snapshot()
        assertEquals(PetState.PASSWORD_HIDE, hiddenSnap.state)
        assertEquals(PetPose.COVER_EYES, hiddenSnap.appearance.pose)
        assertTrue(hiddenSnap.forceNotTouchable)
        assertTrue("Must move up off the password/keyboard area", hiddenSnap.y < bounds.heightPx * 0.4f)

        // Typing impulses while in password field must NOT exit PASSWORD_HIDE
        engine.onTypingImpulse(nowMs = 900L)
        assertEquals(PetState.PASSWORD_HIDE, engine.state)

        engine.setPasswordFieldFocused(false, nowMs = 1_500L)
        assertEquals(PetState.IDLE, engine.state)
    }

    @Test
    fun scrollDodgeDimsAndDropsFromUiLedgeToSafeSideEdge() {
        val engine = newEngine()
        val ledge = LedgeBounds(100, 1200, 980, 1300, "com.whatsapp", true)
        engine.updateActiveLedge(ledge, nowMs = 1_000L)

        // Drag onto ledge and drop
        engine.onDragStart(1_100L)
        engine.onDragMove(500f, 1000f)
        engine.onDragEnd(0f, 50f, 1_200L)
        repeat(160) {
            if (engine.state == PetState.UI_PERCH) return@repeat
            engine.step(1f / 60f)
        }
        assertEquals(PetState.UI_PERCH, engine.state)
        assertEquals(LoopMode.STATIONARY_7_FPS, engine.loopMode)
        assertEquals(ledge.top - petSizePx, engine.snapshot().y)

        // Scroll event dims to 50% and drops surprised off the scrolled ledge
        engine.onScrollObserved(nowMs = 5_000L, isDoomscrollBurst = false)
        assertEquals(PetState.FALLING, engine.state)
        assertEquals(PetEmotion.SURPRISED, engine.snapshot().appearance.emotion)
        assertEquals(0.50f, engine.snapshot().alphaMultiplier, 0.01f)

        repeat(180) {
            if (engine.state == PetState.IDLE) return@repeat
            engine.step(1f / 60f)
        }
        assertEquals(PetState.IDLE, engine.state)
        assertTrue(
            "Smart-Dodge must keep resting spot above bottom 25% thumb zone",
            engine.snapshot().y <= bounds.heightPx * 0.75f,
        )
    }

    @Test
    fun pettingShowsHeartAndFourRapidTapsHideBehindCamera() {
        val engine = newEngine()

        // Petting -> SHY + HEART
        engine.onPetted(nowMs = 1_000L)
        val pettedSnap = engine.snapshot()
        assertEquals(PetEmotion.SHY, pettedSnap.appearance.emotion)
        assertTrue(PetProp.HEART in pettedSnap.appearance.props)

        // 4 rapid taps -> ANNOYED_HIDE (-_-) then darts behind camera
        engine.onTapped(nowMs = 2_000L)
        engine.onTapped(nowMs = 2_250L)
        engine.onTapped(nowMs = 2_500L)
        engine.onTapped(nowMs = 2_750L)
        assertEquals(PetState.ANNOYED_HIDE, engine.state)
        assertEquals(PetEmotion.ANNOYED, engine.snapshot().appearance.emotion)

        // Advance stationary annoyed phase -> dart to camera -> hiding
        var t = 2_750L
        repeat(15) {
            t += 140L
            engine.stepStationaryFrame(0.14f, nowMs = t)
        }
        repeat(60) {
            if (engine.loopMode == LoopMode.EVENT_DRIVEN) return@repeat
            engine.step(1f / 60f)
        }
        assertEquals(PetState.ANNOYED_HIDE, engine.state)
        assertEquals(0.50f, engine.snapshot().alphaMultiplier, 0.01f)
        assertEquals(cutout.centerX - petSizePx / 2, engine.snapshot().x)
    }

    @Test
    fun musicBatteryShakeNightFullscreenAndPortraitPopcornTriggersWork() {
        val engine = newEngine()

        // Music -> Headphones + periodic notes
        engine.updateAudioState(musicActive = true, nowMs = 1_000L)
        assertEquals(PetState.MUSIC_VIBING, engine.state)
        assertTrue(PetProp.HEADPHONES in engine.snapshot().appearance.props)
        assertEquals(LoopMode.STATIONARY_7_FPS, engine.loopMode)

        engine.updateAudioState(musicActive = false, nowMs = 2_000L)
        assertEquals(PetState.IDLE, engine.state)

        // Night mode -> Nightcap prop
        engine.updateTimeOfDay(hour = 23, minute = 45)
        assertTrue(PetProp.NIGHTCAP in engine.snapshot().appearance.props)
        engine.updateTimeOfDay(hour = 12, minute = 0)
        assertFalse(PetProp.NIGHTCAP in engine.snapshot().appearance.props)

        // Power connected -> Lightning energy jump
        engine.updateBatteryState(percent = 12, charging = true, justConnectedPower = true, nowMs = 3_000L)
        assertEquals(PetState.BATTERY_CHARGE, engine.state)
        assertTrue(PetProp.LIGHTNING in engine.snapshot().appearance.props)
        repeat(90) {
            if (engine.state == PetState.IDLE) return@repeat
            engine.step(1f / 60f)
        }
        assertEquals(PetState.IDLE, engine.state)

        // Shake -> Dizzy (@_@)
        engine.onShakeDetected(nowMs = 10_000L)
        assertEquals(PetState.DIZZY, engine.state)
        assertEquals(PetEmotion.DIZZY, engine.snapshot().appearance.emotion)
        repeat(25) {
            engine.stepStationaryFrame(0.14f)
        }
        assertEquals(PetState.IDLE, engine.state)

        // Portrait YouTube -> Tiny Popcorn corner
        engine.updateForegroundContext("com.google.android.youtube", statusBarHidden = false, nowMs = 20_000L)
        val popcornSnap = engine.snapshot()
        assertEquals(PetState.VIDEO_POPCORN, popcornSnap.state)
        assertTrue(PetProp.POPCORN in popcornSnap.appearance.props)
        assertTrue(popcornSnap.sizeScale < 1f)
        assertTrue(popcornSnap.isVisible)

        // Landscape fullscreen -> HIDDEN_FULLSCREEN at 0 FPS
        val landscapeBounds = PetScreenBounds(2400, 1080, topInsetPx = 0, bottomInsetPx = 0, cutoutRect = null)
        engine.updateScreenBounds(landscapeBounds, nowMs = 21_000L)
        val hiddenSnap = engine.snapshot()
        assertEquals(PetState.HIDDEN_FULLSCREEN, hiddenSnap.state)
        assertFalse(hiddenSnap.isVisible)
        assertEquals(LoopMode.STOPPED_0_FPS, hiddenSnap.loopMode)
        assertNull(engine.nextScheduledEventDelayMs())
    }

    @Test
    fun shakeDetectorScrollTrackerAndAppClassifierBehaveAccurately() {
        val shake = ShakeDetector()
        assertFalse(shake.onAcceleration(0f, 9.81f, 0f, 100L))
        assertFalse(shake.onAcceleration(26f, 0f, 0f, 200L)) // 1st spike
        assertTrue(shake.onAcceleration(-26f, 0f, 0f, 320L)) // 2nd spike >= 80ms later
        assertFalse(shake.onAcceleration(26f, 0f, 0f, 500L)) // cooldown active

        val scroll = ScrollTracker()
        var burstCount = 0
        for (i in 0 until 12) {
            val res = scroll.onScrollEvent(nowMs = 1_000L + i * 250L)
            assertTrue(res.shouldDim)
            if (res.isDoomscrollBurst) burstCount++
        }
        assertEquals(1, burstCount)

        assertEquals(AppCategory.BROWSER_OR_READER, AppCategoryClassifier.classify("com.android.chrome"))
        assertEquals(AppCategory.PORTRAIT_VIDEO, AppCategoryClassifier.classify("com.google.android.youtube"))
        assertEquals(AppCategory.FULLSCREEN_VIDEO_OR_GAME, AppCategoryClassifier.classify("com.netflix.mediaclient"))
        assertEquals(AppCategory.FULLSCREEN_VIDEO_OR_GAME, AppCategoryClassifier.classify("com.supercell.clashroyale"))
        assertEquals(AppCategory.GENERAL, AppCategoryClassifier.classify("com.whatsapp"))
    }

    @Test
    fun browserReadingModeDoomscrollShockLowBatteryAndScrollDimRestoreWork() {
        val engine = newEngine(settings = PetSettings(activityLevel = ActivityLevel.HYPERACTIVE))

        // Browser reading mode when idle in Chrome
        engine.updateForegroundContext("com.android.chrome", statusBarHidden = false, nowMs = 1_000L)
        var pickedReading = false
        repeat(80) {
            if (engine.nextScheduledEventDelayMs() != null) {
                engine.onScheduledEventFired()
            }
            if (engine.state == PetState.READING) {
                pickedReading = true
                return@repeat
            }
            if (engine.loopMode == LoopMode.ACTIVE_60_FPS) {
                repeat(300) {
                    if (engine.state == PetState.IDLE) return@repeat
                    engine.step(1f / 60f)
                }
            } else if (engine.loopMode == LoopMode.STATIONARY_7_FPS && engine.state != PetState.READING) {
                repeat(150) {
                    if (engine.state == PetState.IDLE) return@repeat
                    engine.stepStationaryFrame(0.14f)
                }
            }
        }
        assertTrue("Browser idle should eventually trigger READING mode", pickedReading)
        val readProps = engine.snapshot().appearance.props
        assertTrue(PetProp.BOOK in readProps || PetProp.BOOK_FLIP in readProps)

        // Reset back to IDLE via drag snap
        engine.updateForegroundContext("com.whatsapp", statusBarHidden = false)
        engine.onDragStart()
        engine.onDragEnd(0f, 0f)
        repeat(120) {
            if (engine.state == PetState.IDLE) return@repeat
            engine.step(1f / 60f)
        }
        assertEquals(PetState.IDLE, engine.state)

        // Scroll dim in EVENT_DRIVEN mode restores back to 1.0f after 1.4s
        engine.onScrollObserved(isDoomscrollBurst = false)
        assertEquals(0.50f, engine.snapshot().alphaMultiplier, 0.01f)
        val restoreDelay = engine.nextScheduledEventDelayMs()
        assertNotNull(restoreDelay)
        assertTrue("Scroll dim restore must be scheduled promptly (<= 1.5s)", restoreDelay!! <= 1_500L)
        engine.onScheduledEventFired()
        assertEquals(1.0f, engine.snapshot().alphaMultiplier, 0.01f)

        // Doomscroll burst -> DOOMSCROLL_SHOCK (SURPRISED -> SEASICK)
        engine.onScrollObserved(isDoomscrollBurst = true)
        assertEquals(PetState.DOOMSCROLL_SHOCK, engine.state)
        assertEquals(PetEmotion.SURPRISED, engine.snapshot().appearance.emotion)
        repeat(12) {
            engine.stepStationaryFrame(0.14f)
        }
        assertEquals(PetEmotion.SEASICK, engine.snapshot().appearance.emotion)
        repeat(20) {
            engine.stepStationaryFrame(0.14f)
        }
        assertEquals(PetState.IDLE, engine.state)

        // Low battery (<15%, not charging) triggers BATTERY_LOW with TIRED emotion
        engine.updateBatteryState(percent = 10, charging = false, justConnectedPower = false)
        var pickedBatteryLow = false
        repeat(100) {
            if (engine.nextScheduledEventDelayMs() != null) {
                engine.onScheduledEventFired()
            }
            if (engine.state == PetState.BATTERY_LOW) {
                pickedBatteryLow = true
                return@repeat
            }
            if (engine.loopMode == LoopMode.ACTIVE_60_FPS) {
                repeat(320) {
                    if (engine.state == PetState.IDLE) return@repeat
                    engine.step(1f / 60f)
                }
            } else if (engine.loopMode == LoopMode.STATIONARY_7_FPS) {
                repeat(150) {
                    if (engine.state == PetState.IDLE) return@repeat
                    engine.stepStationaryFrame(0.14f)
                }
            }
        }
        assertTrue("Low battery (<15%) should trigger BATTERY_LOW crawl", pickedBatteryLow)
        assertEquals(PetEmotion.TIRED, engine.snapshot().appearance.emotion)
    }
}
