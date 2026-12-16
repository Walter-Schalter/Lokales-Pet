package com.pixelpet.companion.engine

import com.pixelpet.companion.state.AppCategory
import com.pixelpet.companion.state.KeyboardBounds
import com.pixelpet.companion.state.LedgeBounds
import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.triggers.HydrationMovementTracker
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
    fun statusBarZoneClampsBetweenCameraCutoutRightAndStatusIconSafeEdge() {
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
        val expectedMinX = 580f + 4f * 3f
        val expectedMaxX = 1080f * 0.68f - 108f
        assertEquals(1f, initial.alphaMultiplier, 0.001f)
        assertTrue(initial.xPx >= expectedMinX - 0.5f)
        assertTrue(initial.xPx <= expectedMaxX + 0.5f)
        assertEquals(PetOutfit.PARTY_HAT, initial.appearance.outfit)
        assertFalse("Default touchable must be OFF", initial.touchable)

        // Even if CameraSide is switched, companion stays strictly in exclusive right-of-cutout zone
        engine.updateSettings(PetSettings(sizeDp = 36, cameraSide = CameraSide.LEFT))
        repeat(60) {
            now += 16L
            val snap = engine.tick(now)
            assertTrue(snap.xPx >= engine.minStatusBarZoneX() - 0.5f)
            assertTrue(snap.xPx <= engine.maxStatusBarZoneX() + 0.5f)
            assertTrue(snap.yPx < 150f)
            assertEquals(1f, snap.alphaMultiplier, 0.001f)
        }
    }

    @Test
    fun keyboardModeStaysPermanentlyInUpperStatusBarExhaustsAndCoversPasswordEyes() {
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
        assertEquals(PetState.KEYBOARD_ACTIVE, immediate.state)
        assertFalse("Keyboard mode MUST stay click-through", immediate.touchable)
        assertEquals("Companion must never descend from status bar to keyboard", startSnap.yPx, immediate.yPx, 2f)
        assertTrue(immediate.xPx >= engine.minStatusBarZoneX() - 0.5f)
        assertTrue(immediate.xPx <= engine.maxStatusBarZoneX() + 0.5f)

        // Exhaustion after >=15s continuous typing stays cleanly in status bar with 100% alpha & click-through
        repeat(34) {
            now += 500L
            engine.onTrigger(TriggerEvent.TypingImpulse)
            engine.tick(now)
        }
        val exhaustedSnap = engine.currentSnapshot(now)
        assertEquals(PetState.KEYBOARD_EXHAUSTED, exhaustedSnap.state)
        assertEquals(1f, exhaustedSnap.alphaMultiplier, 0.001f)
        assertFalse(exhaustedSnap.touchable)
        assertEquals(startSnap.yPx, exhaustedSnap.yPx, 2f)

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
    }

    @Test
    fun socialVideoAndMusicStayOnStatusBarAndRotateVariantsDuringLongSessions() {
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

        // TikTok stays firmly in status-bar zone and rotates variants every 25-45s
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

        // Music stays cleanly in status-bar zone and rotates variants cleanly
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

        now += 46_000L
        val secondMusic = engine.tick(now)
        assertEquals(PetState.MUSIC_VIBING, secondMusic.state)
        assertNotEquals(firstMusic.activeBehaviorId, secondMusic.activeBehaviorId)
    }

    @Test
    fun actionBarCommandsNapModeSkipMinigamesSnacksOutfitAndTricksWork() {
        var now = 200_000L
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { 14 to 0 },
            dateProvider = { LocalDate.of(2026, 5, 10) },
            director = BehaviorDirector(Random(5)),
            random = Random(5)
        )
        engine.updateScreenBounds(testScreen())

        // 1. Toggle Nap -> sleeps on pixel pillow at 0 FPS with zZZ bubble, ignores restless triggers
        engine.executeQuickCommand(PetQuickCommand.ToggleNap)
        val napEntry = engine.currentSnapshot(now)
        assertEquals(PetState.NAP_SLEEPING, napEntry.state)
        assertTrue(napEntry.isNapMode)
        assertEquals(LoopMode.STOPPED_0_FPS, napEntry.loopMode)
        assertEquals(PetProp.PIXEL_PILLOW, napEntry.appearance.prop)
        assertEquals(PetEmote.ZZZ, napEntry.appearance.emote)

        now += 3_000L
        engine.onTrigger(TriggerEvent.NotificationArrived(isBurst = false))
        engine.onTrigger(TriggerEvent.ShakeDetected)
        val napSettled = engine.tick(now)
        assertEquals(PetState.NAP_SLEEPING, napSettled.state)
        assertEquals(PetEmote.NONE, napSettled.appearance.emote)
        assertNull(engine.recommendedWakeDelayMs(now))

        // Wake via ToggleNap
        engine.executeQuickCommand(PetQuickCommand.ToggleNap)
        assertFalse(engine.currentSnapshot(now).isNapMode)
        assertEquals(PetState.UNLOCK_GREETING, engine.currentSnapshot(now).state)

        // 2. Coin Flip Heads
        engine.executeQuickCommand(PetQuickCommand.CoinFlip(isHeads = true))
        assertEquals(PetState.ACTION_BAR_REACTION, engine.currentSnapshot(now).state)
        now += 900L
        val coinResult = engine.currentSnapshot(now)
        assertEquals(PetProp.SIGN_K, coinResult.appearance.prop)
        assertEquals(PetEmote.STAR, coinResult.appearance.emote)

        // 3. Dice Roll 6
        engine.executeQuickCommand(PetQuickCommand.DiceRoll(6))
        now += 900L
        val diceResult = engine.currentSnapshot(now)
        assertEquals(PetProp.DICE_6, diceResult.appearance.prop)
        assertEquals(PetEmote.STAR, diceResult.appearance.emote)

        // 4. Rock Paper Scissors
        engine.executeQuickCommand(PetQuickCommand.RockPaperScissors(RpsChoice.ROCK))
        assertEquals(PetProp.COUNTDOWN_3, engine.currentSnapshot(now).appearance.prop)
        now += 1_500L
        assertEquals(PetProp.RPS_ROCK, engine.currentSnapshot(now).appearance.prop)
        assertEquals(PetEmote.EXCLAMATION, engine.currentSnapshot(now).appearance.emote)

        // 5. Oracle YES
        engine.executeQuickCommand(PetQuickCommand.Oracle(OracleAnswer.YES))
        assertEquals(PetProp.CRYSTAL_BALL_A, engine.currentSnapshot(now).appearance.prop)
        assertEquals(PetEmote.QUESTION, engine.currentSnapshot(now).appearance.emote)
        now += 1_200L
        assertEquals(PetProp.SIGN_YES, engine.currentSnapshot(now).appearance.prop)

        // 6. Petting & Snack alternation
        engine.executeQuickCommand(PetQuickCommand.PetOrSnack)
        assertEquals("ab_pet_affection", engine.currentSnapshot(now).activeBehaviorId)
        assertEquals(PetEmote.HEART, engine.currentSnapshot(now).appearance.emote)
        engine.executeQuickCommand(PetQuickCommand.PetOrSnack)
        assertNotEquals("ab_pet_affection", engine.currentSnapshot(now).activeBehaviorId)

        // 7. Cycle Outfit
        val beforeOutfit = engine.activeOutfit()
        engine.executeQuickCommand(PetQuickCommand.CycleOutfit)
        assertNotEquals(beforeOutfit, engine.activeOutfit())

        // 8. Trick
        engine.executeQuickCommand(PetQuickCommand.TriggerTrick)
        assertEquals(PetState.ACTION_BAR_REACTION, engine.currentSnapshot(now).state)

        // 9. Skip Next Activity jumps immediately to a new distinct activity
        engine.executeQuickCommand(PetQuickCommand.SkipNextActivity)
        repeat(60) {
            now += 16L
            engine.tick(now)
        }
        val firstId = engine.currentSnapshot(now).activeBehaviorId
        engine.executeQuickCommand(PetQuickCommand.SkipNextActivity)
        repeat(60) {
            now += 16L
            engine.tick(now)
        }
        assertNotEquals(firstId, engine.currentSnapshot(now).activeBehaviorId)
    }

    @Test
    fun hardwareSPenBatteryWarnHydrationAndBedtimeChargeWorkWithinZone() {
        var now = 300_000L
        var currentHour = 15
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { currentHour to 0 },
            dateProvider = { LocalDate.of(2026, 5, 10) },
            director = BehaviorDirector(Random(11)),
            random = Random(11),
            hydrationTracker = HydrationMovementTracker()
        )
        engine.updateScreenBounds(testScreen())

        // S-Pen pulled -> SPEN_ACTIVE; docked -> clears ambient and waves
        engine.onTrigger(TriggerEvent.SPenStateChanged(isOut = true, changedNow = true))
        val penOut = engine.currentSnapshot(now)
        assertEquals(PetState.SPEN_ACTIVE, penOut.state)
        assertEquals(PetEmote.EXCLAMATION, penOut.appearance.emote)
        now += 3_000L
        engine.tick(now)

        engine.onTrigger(TriggerEvent.SPenStateChanged(isOut = false, changedNow = true))
        assertEquals(PetState.SPEN_ACTIVE, engine.currentSnapshot(now).state)
        assertEquals(PetEmote.HEART, engine.currentSnapshot(now).appearance.emote)
        now += 2_200L
        engine.tick(now)

        // Low battery < 15% warning shows LOW_BATTERY_ICON
        engine.onTrigger(TriggerEvent.BatteryLevelChanged(percent = 12, isCharging = false))
        val warnSnap = engine.tick(now)
        assertEquals(PetState.BATTERY_LOW_WARN, warnSnap.state)
        assertEquals(PetProp.LOW_BATTERY_ICON, warnSnap.appearance.prop)

        // Bedtime charge at 23:00 triggers BEDTIME_CHARGE instead of lightning jump
        currentHour = 23
        engine.onTrigger(TriggerEvent.PowerConnected)
        val bedtime = engine.currentSnapshot(now)
        assertEquals(PetState.BEDTIME_CHARGE, bedtime.state)
        now += 1_200L
        assertEquals(PetProp.BEDTIME_BED, engine.currentSnapshot(now).appearance.prop)

        // Reset to daytime and advance 66 min screen-on stillness -> HYDRATION_REMINDER
        currentHour = 14
        now += 6_000L
        engine.tick(now)
        engine.onTrigger(TriggerEvent.ScreenPowerChanged(false))
        engine.onTrigger(TriggerEvent.ScreenPowerChanged(true))
        now += 66L * 60_000L
        val hydration = engine.tick(now)
        assertEquals(PetState.HYDRATION_REMINDER, hydration.state)

        // Late-night screen off immediately stops to 0 FPS
        engine.onTrigger(TriggerEvent.ScreenPowerChanged(false))
        val off = engine.currentSnapshot(now)
        assertFalse(off.visible)
        assertEquals(LoopMode.STOPPED_0_FPS, off.loopMode)
        assertNull(engine.recommendedWakeDelayMs(now))
    }
}
