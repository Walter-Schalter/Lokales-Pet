package com.pixelpet.companion.engine

import com.pixelpet.companion.behaviors.PortalBehavior
import com.pixelpet.companion.behaviors.TiltBallController
import com.pixelpet.companion.state.AppCategory
import com.pixelpet.companion.state.KeyboardBounds
import com.pixelpet.companion.state.LedgeBounds
import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.triggers.DailyEventTracker
import com.pixelpet.companion.triggers.HydrationMovementTracker
import com.pixelpet.companion.triggers.TriggerEvent
import com.pixelpet.companion.triggers.TypingRhythmKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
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
        val defaults = PetSettings()
        assertEquals(35, defaults.sizeDp)
        assertEquals(0.72f, defaults.rightZoneEndPercent, 0.001f)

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
        val expectedMaxX = 1080f * 0.72f - 108f
        // Lookout (right of the camera) keeps the old single-zone bounds
        assertEquals(expectedMinX, engine.lookoutZoneBoundsX().first, 0.5f)
        assertEquals(expectedMaxX, engine.lookoutZoneBoundsX().second, 0.5f)
        // The pet starts at home, left of the camera: from 20 % width up to the cutout minus gap & size
        assertEquals(PetZone.HOME, engine.activeZone())
        assertEquals(1080f * 0.20f, engine.minStatusBarZoneX(), 0.5f)
        assertEquals(500f - 12f - 108f, engine.maxStatusBarZoneX(), 0.5f)
        assertEquals(1f, initial.alphaMultiplier, 0.001f)
        assertTrue(initial.xPx >= engine.minStatusBarZoneX() - 0.5f)
        assertTrue(initial.xPx <= engine.maxStatusBarZoneX() + 0.5f)
        assertTrue("Pet never overlaps the camera hole", initial.xPx + 108f <= 500f)
        assertEquals(PetOutfit.PARTY_HAT, initial.appearance.outfit)
        assertFalse("Default touchable must be OFF", initial.touchable)

        // Live-slider range 50%..85% updates maxX & calibration line and keeps pet clamped
        engine.updateSettings(PetSettings(sizeDp = 36, rightZoneEndPercent = 0.85f))
        assertEquals(1080f * 0.85f - 108f, engine.lookoutZoneBoundsX().second, 0.5f)
        assertEquals(1080f * 0.85f, engine.rightZoneBoundaryLineX(), 1f)

        engine.updateSettings(PetSettings(sizeDp = 36, rightZoneEndPercent = 0.50f))
        val minLimitMaxX = engine.lookoutZoneBoundsX().second
        assertTrue(minLimitMaxX >= expectedMinX - 0.5f)
        val clamped = engine.currentSnapshot(now)
        assertTrue(clamped.xPx >= engine.minStatusBarZoneX() - 0.5f)
        assertTrue(clamped.xPx <= engine.maxStatusBarZoneX() + 0.5f)

        // Even if CameraSide is switched, companion stays strictly in exclusive right-of-cutout zone
        engine.updateSettings(PetSettings(sizeDp = 36, cameraSide = CameraSide.LEFT, rightZoneEndPercent = 0.72f))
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
        // Audit point 4: while watching along nothing keeps the 60 fps loop awake (no hop dust, no weather counter).
        repeat(400) {
            now += 100L
            val snap = engine.tick(now)
            assertTrue(snap.zoneOverlay.dustPuffs.isEmpty())
            assertEquals(0, snap.zoneOverlay.weatherTick)
        }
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
        // A walk that was already under way (e.g. to a furniture spot) finishes first.
        // Idea 10: over there it vibes on its balcony, in between it leans, sits or drinks a coffee.
        fun enjoys(s: PetRenderSnapshot) = s.state == PetState.MUSIC_VIBING ||
            (s.zoneOverlay.balcony != null && s.state == PetState.LIVING_ROOM_ACTIVITY)
        var firstMusic = engine.tick(now)
        repeat(1_000) {
            if (!enjoys(firstMusic)) {
                now += 16L
                firstMusic = engine.tick(now)
            }
        }
        assertTrue(enjoys(firstMusic))

        // Music shows a live chip on the left: the pet first moves to the lookout, then keeps vibing there
        now += 46_000L
        var secondMusic = engine.tick(now)
        repeat(1_000) {
            if (!enjoys(secondMusic)) {
                now += 16L
                secondMusic = engine.tick(now)
            }
        }
        assertTrue(enjoys(secondMusic))
        assertEquals(PetZone.LOOKOUT, engine.activeZone())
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

        // 1. Toggle Nap -> sleeps at 0 FPS, ignores restless triggers. With rooms it first walks into the bedroom
        //    and lies down in the bed (no pixel pillow there); without rooms on the pixel pillow at the camera.
        engine.executeQuickCommand(PetQuickCommand.ToggleNap)
        var napEntry = engine.currentSnapshot(now)
        repeat(4_000) {
            if (napEntry.state != PetState.NAP_SLEEPING) {
                now += 16L
                napEntry = engine.tick(now)
            }
        }
        assertEquals(PetState.NAP_SLEEPING, napEntry.state)
        assertTrue(napEntry.isNapMode)
        assertEquals(LoopMode.STOPPED_0_FPS, napEntry.loopMode)
        if (napEntry.seatClip != null) {
            assertEquals(PetRoom.BEDROOM, napEntry.zoneOverlay.room?.room)
            assertNotEquals(PetProp.PIXEL_PILLOW, napEntry.appearance.prop)
        } else {
            assertEquals(PetProp.PIXEL_PILLOW, napEntry.appearance.prop)
        }

        now += 3_000L
        engine.onTrigger(TriggerEvent.NotificationArrived(isBurst = false))
        engine.onTrigger(TriggerEvent.ShakeDetected)
        val napSettled = engine.tick(now)
        assertEquals(PetState.NAP_SLEEPING, napSettled.state)
        assertEquals(PetEmote.NONE, napSettled.appearance.emote)
        // Stays at 0 FPS; the only timer left ends the nap after about ten minutes.
        assertTrue(engine.recommendedWakeDelayMs(now)!! in 540_000L..600_000L)

        // Wake via ToggleNap -> stretches gently (-o- -> ^ ^) as natural afterglow
        engine.executeQuickCommand(PetQuickCommand.ToggleNap)
        val napWake = engine.currentSnapshot(now)
        assertFalse(napWake.isNapMode)
        assertEquals(PetState.AFTERGLOW_TRANSITION, napWake.state)
        assertEquals("afterglow_nap_wake_stretch", napWake.activeBehaviorId)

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

        // Own switch: no reminder when turned off, everything else stays on.
        engine.updateSettings(PetSettings(hydrationReminderEnabled = false))
        engine.onTrigger(TriggerEvent.ScreenPowerChanged(false))
        engine.onTrigger(TriggerEvent.ScreenPowerChanged(true))
        repeat(200) {
            now += 60_000L
            assertNotEquals(PetState.HYDRATION_REMINDER, engine.tick(now).state)
        }

        // Late-night screen off immediately stops to 0 FPS
        engine.onTrigger(TriggerEvent.ScreenPowerChanged(false))
        val off = engine.currentSnapshot(now)
        assertFalse(off.visible)
        assertEquals(LoopMode.STOPPED_0_FPS, off.loopMode)
        assertNull(engine.recommendedWakeDelayMs(now))
    }

    @Test
    fun outfitChangeUsesCameraPortalSequenceAndNaturalTwoFrameBlinkWorks() {
        var now = 10_000L
        val director = BehaviorDirector(Random(13))
        director.forceDailyMoodForTest(DailyMood.RELAXED, now)
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { 14 to 0 },
            dateProvider = { LocalDate.of(2026, 5, 10) },
            director = director,
            random = Random(13)
        )
        engine.updateScreenBounds(testScreen())
        engine.updateSettings(PetSettings(microAndRareEventsEnabled = false))

        val beforeOutfit = engine.activeOutfit()
        engine.executeQuickCommand(PetQuickCommand.CycleOutfit)
        val newOutfit = engine.activeOutfit()
        assertNotEquals(beforeOutfit, newOutfit)
        assertEquals(PetState.PORTAL_EVENT, engine.currentSnapshot(now).state)

        val seenPoses = mutableSetOf<PetPose>()
        var sawPortalFlash = false
        var sawCheer = false
        var returnedToIdle = false
        repeat(80) {
            now += 60L
            val snap = engine.tick(now)
            seenPoses.add(snap.appearance.pose)
            if (snap.zoneOverlay.portalFlashAtCamera) {
                sawPortalFlash = true
            }
            if (snap.state == PetState.PORTAL_EVENT &&
                snap.appearance.pose == PetPose.WAVE_BOTH &&
                snap.appearance.emote == PetEmote.STAR &&
                snap.appearance.outfit == newOutfit
            ) {
                sawCheer = true
            }
            if (sawCheer && snap.state == PetState.IDLE_CAMERA) {
                returnedToIdle = true
            }
        }
        assertTrue(PetPose.PORTAL_SHRINK_A in seenPoses)
        assertTrue(PetPose.PORTAL_SHRINK_B in seenPoses)
        assertTrue(PetPose.PORTAL_EMPTY in seenPoses)
        assertTrue("Expected camera cutout portal flash", sawPortalFlash)
        assertTrue("Expected cheer exit in new outfit", sawCheer)
        assertTrue("Expected return to IDLE_CAMERA after cheer", returnedToIdle)

        // Advance up to 6s in idle to capture both blink phases
        val seenBlinkPhases = mutableSetOf<BlinkPhase>()
        repeat(140) {
            now += 50L
            val snap = engine.tick(now)
            seenBlinkPhases.add(snap.appearance.blinkPhase)
        }
        assertTrue("Expected BlinkPhase.HALF in idle blink cycle", BlinkPhase.HALF in seenBlinkPhases)
        assertTrue("Expected BlinkPhase.CLOSED in idle blink cycle", BlinkPhase.CLOSED in seenBlinkPhases)
    }

    @Test
    fun reunionUnlockTriggersJoyAndRespectsNapMode() {
        var now = 50_000L
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { 9 to 0 },
            dateProvider = { LocalDate.of(2026, 5, 10) },
            director = BehaviorDirector(Random(19)),
            random = Random(19)
        )
        engine.updateScreenBounds(testScreen())

        engine.onTrigger(TriggerEvent.ReunionUnlock)
        val startSnap = engine.currentSnapshot(now)
        assertEquals(PetState.REUNION_JOY, startSnap.state)
        assertEquals(PetPose.CURLED_UP, startSnap.appearance.pose)

        val seenEmotes = mutableSetOf<PetEmote>()
        val seenPoses = mutableSetOf<PetPose>()
        repeat(25) {
            now += 150L
            val snap = engine.tick(now)
            if (snap.state == PetState.REUNION_JOY) {
                seenEmotes.add(snap.appearance.emote)
                seenPoses.add(snap.appearance.pose)
            }
        }
        assertTrue(PetEmote.EXCLAMATION in seenEmotes)
        assertTrue(PetEmote.HEART in seenEmotes)
        assertTrue(PetPose.HOP_STRETCH in seenPoses || PetPose.WAVE_BOTH in seenPoses)

        // Active Nap Mode must NOT wake itself on ReunionUnlock (with rooms it first walks to its bed)
        engine.executeQuickCommand(PetQuickCommand.ToggleNap)
        repeat(4_000) {
            if (engine.currentSnapshot(now).state != PetState.NAP_SLEEPING) {
                now += 16L
                engine.tick(now)
            }
        }
        assertEquals(PetState.NAP_SLEEPING, engine.currentSnapshot(now).state)
        engine.onTrigger(TriggerEvent.ReunionUnlock)
        assertEquals(PetState.NAP_SLEEPING, engine.currentSnapshot(now).state)
    }

    @Test
    fun dailyGiftAndMiniVisitorRespectDailyLimitAlternationAndNapAbort() {
        var currentDay = LocalDate.of(2026, 5, 10)
        var now = 400_000L
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { 14 to 0 },
            dateProvider = { currentDay },
            director = BehaviorDirector(Random(31)),
            random = Random(31),
            dailyEventTracker = DailyEventTracker()
        )
        engine.updateScreenBounds(testScreen())

        // Daily Gift once per day + held up proudly in center of zone
        assertTrue(engine.triggerDailyGiftIfAvailable(now, fromPortal = false))
        assertFalse("Gift budget must limit to 1x/day", engine.triggerDailyGiftIfAvailable(now, fromPortal = false))
        var sawHoldUpGift = false
        repeat(40) {
            now += 200L
            val snap = engine.tick(now)
            if (snap.state == PetState.DAILY_GIFT && snap.appearance.pose == PetPose.HOLD_UP_GIFT) {
                sawHoldUpGift = true
            }
        }
        assertTrue("Expected HOLD_UP_GIFT in center of zone", sawHoldUpGift)

        now += 8_000L
        engine.tick(now)

        // Mini-Visitor spawns Chick once per day, follows + naps (ZZZ), then leaves
        assertTrue(engine.triggerMiniVisitorIfAvailable(now, durationMsOverride = 50_000L))
        assertFalse("Mini-visitor must limit to 1x/day", engine.triggerMiniVisitorIfAvailable(now))
        assertEquals(VisitorKind.CHICK, engine.activeMiniVisitorKind())

        var sawVisitorOverlay = false
        var sawJointNapZzz = false
        repeat(105) {
            now += 500L
            val snap = engine.tick(now)
            if (snap.zoneOverlay.visitor != null) {
                sawVisitorOverlay = true
            }
            if (snap.zoneOverlay.visitor?.frame == VisitorFrame.SLEEP && snap.appearance.emote == PetEmote.ZZZ) {
                sawJointNapZzz = true
            }
        }
        assertTrue("Expected mini-visitor in zone overlay", sawVisitorOverlay)
        assertTrue("Expected joint mini-nap with zZZ bubble", sawJointNapZzz)
        assertFalse("Expected mini-visitor to finish after duration", engine.isMiniVisitorActive())

        // Next day alternates to Kitten and Nap mode aborts it immediately
        currentDay = currentDay.plusDays(1)
        assertTrue(engine.triggerMiniVisitorIfAvailable(now, durationMsOverride = 60_000L))
        assertEquals(VisitorKind.KITTEN, engine.activeMiniVisitorKind())
        engine.executeQuickCommand(PetQuickCommand.ToggleNap)
        assertFalse("Nap mode must abort mini-visitor", engine.isMiniVisitorActive())
        engine.executeQuickCommand(PetQuickCommand.ToggleNap)

        // Day after alternates back to Chick and DND/Quiet mode aborts it immediately
        currentDay = currentDay.plusDays(1)
        assertTrue(engine.triggerMiniVisitorIfAvailable(now, durationMsOverride = 60_000L))
        assertEquals(VisitorKind.CHICK, engine.activeMiniVisitorKind())
        engine.onTrigger(TriggerEvent.QuietModeChanged(isQuiet = true, triggeredNow = false))
        assertFalse("Quiet/DND mode must abort mini-visitor", engine.isMiniVisitorActive())
    }

    @Test
    fun liveWeatherUpdatesConditionAndStopsWhenDisabled() {
        var now = 500_000L
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { 12 to 0 },
            dateProvider = { LocalDate.of(2026, 5, 10) },
            director = BehaviorDirector(Random(41)),
            random = Random(41)
        )
        engine.updateScreenBounds(testScreen())
        engine.updateSettings(PetSettings(liveWeatherEnabled = true))

        engine.onTrigger(TriggerEvent.WeatherChanged(WeatherCondition.RAIN))
        assertEquals(WeatherCondition.RAIN, engine.activeWeatherCondition())
        assertEquals(WeatherCondition.RAIN, engine.currentSnapshot(now).weatherCondition)

        // Disabling live weather resets active condition to NEUTRAL
        engine.updateSettings(PetSettings(liveWeatherEnabled = false))
        assertEquals(WeatherCondition.NEUTRAL, engine.activeWeatherCondition())
        assertEquals(WeatherCondition.NEUTRAL, engine.currentSnapshot(now).weatherCondition)
    }

    @Test
    fun zeroGActivatesAstronautHelmetFloatsSpinsHidesShadowAndLandsSoftlyWithDust() {
        var now = 600_000L
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { 13 to 0 },
            dateProvider = { LocalDate.of(2026, 5, 10) },
            director = BehaviorDirector(Random(51)),
            random = Random(51)
        )
        engine.updateScreenBounds(testScreen())
        val floorY = engine.computeCameraHomebase().second

        engine.executeQuickCommand(PetQuickCommand.TriggerZeroG)
        assertTrue(engine.isZeroGActive())

        val initial = engine.tick(now)
        assertEquals(PetState.ZERO_G, initial.state)
        assertEquals(PetProp.ASTRONAUT_HELMET, initial.appearance.prop)
        assertEquals(LoopMode.MOVING_60_FPS, initial.loopMode)
        assertTrue("Takeoff should emit crisp dust puffs", initial.zoneOverlay.dustPuffs.isNotEmpty())

        var sawFloatingAboveFloor = false
        var sawZeroShadow = false
        var sawRotation = false
        repeat(80) {
            now += 50L
            val snap = engine.tick(now)
            if (snap.yPx < floorY - 2f) sawFloatingAboveFloor = true
            if (snap.shadowScale < 0.05f) sawZeroShadow = true
            if (snap.rotationDeg > 5f) sawRotation = true
            assertTrue(snap.xPx >= engine.minStatusBarZoneX() - 0.5f)
            assertTrue(snap.xPx <= engine.maxStatusBarZoneX() + 0.5f)
        }
        assertTrue("Pet should float upward in Zero-G", sawFloatingAboveFloor)
        assertTrue("Ground shadow should fade out during Zero-G float", sawZeroShadow)
        assertTrue("Pet should gently rotate in Zero-G", sawRotation)

        // Advance past 10s duration -> soft landing + shadow restored
        repeat(130) {
            now += 55L
            engine.tick(now)
        }
        val landed = engine.tick(now)
        assertFalse("Zero-G should complete after ~10s", engine.isZeroGActive())
        assertNotEquals(PetState.ZERO_G, landed.state)
        assertEquals(0f, landed.rotationDeg, 0.01f)
        assertEquals(1f, landed.shadowScale, 0.05f)
        assertEquals(floorY, landed.yPx, 1f)
    }

    @Test
    fun tiltBallTogglePhysicsChasingKickingAndDustWorkWithinStatusBarZone() {
        var now = 700_000L
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { 15 to 0 },
            dateProvider = { LocalDate.of(2026, 5, 10) },
            director = BehaviorDirector(Random(53)),
            random = Random(53)
        )
        engine.updateScreenBounds(testScreen())

        engine.executeQuickCommand(PetQuickCommand.ToggleBallGame)
        assertTrue(engine.isBallGameActive())
        assertTrue(engine.liveStatus(now).isBallGameActive)

        val startSnap = engine.tick(now + 16L)
        now += 16L
        assertEquals(PetState.TILT_BALL_PLAY, startSnap.state)
        assertEquals(LoopMode.MOVING_60_FPS, startSnap.loopMode)
        val initialBall = startSnap.zoneOverlay.ball
        assertTrue("Expected ZoneBall when ball game active", initialBall != null)

        // Tilt phone toward right edge and let companion sprint/kick ball
        engine.onTrigger(TriggerEvent.TiltGravityUpdate(0.95f))
        var sawMovement = false
        var sawDust = false
        var sawCheer = false
        val startPetX = startSnap.xPx
        repeat(120) {
            now += 32L
            val snap = engine.tick(now)
            val ball = snap.zoneOverlay.ball
            if (ball != null) {
                assertTrue(ball.xPx >= engine.minStatusBarZoneX() - 1f)
                assertTrue(ball.xPx <= engine.maxStatusBarZoneX() + 106f)
            }
            if (kotlin.math.abs(snap.xPx - startPetX) > 10f) sawMovement = true
            if (snap.zoneOverlay.dustPuffs.isNotEmpty()) sawDust = true
            if (snap.appearance.pose == PetPose.WAVE_BOTH) sawCheer = true
        }
        assertTrue("Companion should chase ball across status bar zone", sawMovement)
        assertTrue("Sprinting/kicking/bouncing should emit dust puffs", sawDust || sawCheer)

        // Second toggle cleanly packs ball away
        engine.executeQuickCommand(PetQuickCommand.ToggleBallGame)
        assertFalse(engine.isBallGameActive())
        val afterStop = engine.tick(now + 16L)
        assertNull(afterStop.zoneOverlay.ball)
    }

    @Test
    fun spontaneousInvitationsFulfillJoyfullyAndForgetWithoutPunishmentOnTimeout() {
        var now = 800_000L
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { 16 to 0 },
            dateProvider = { LocalDate.of(2026, 5, 10) },
            director = BehaviorDirector(Random(59)),
            random = Random(59)
        )
        engine.updateScreenBounds(testScreen())

        // Invite RPS -> Waiting with INVITE_RPS bubble -> user plays RPS -> Cheers!
        assertEquals(InvitationKind.RPS, engine.triggerInvitationIfAvailable(now, InvitationKind.RPS))
        val waiting = engine.tick(now)
        assertEquals(PetState.INVITATION_WAITING, waiting.state)
        assertEquals(PetEmote.INVITE_RPS, waiting.appearance.emote)

        engine.executeQuickCommand(PetQuickCommand.RockPaperScissors(RpsChoice.SCISSORS))
        val cheer = engine.tick(now)
        assertNull(engine.activeInvitationKind())
        assertEquals(PetState.INVITATION_CHEER, cheer.state)
        assertEquals("invite_fulfilled_cheer", cheer.activeBehaviorId)

        now += 4_000L
        engine.tick(now)

        // Invite BALL -> user throws ball -> Cheers AND automatically launches Tilt Ball session
        assertEquals(InvitationKind.BALL, engine.triggerInvitationIfAvailable(now, InvitationKind.BALL))
        engine.executeQuickCommand(PetQuickCommand.ToggleBallGame)
        assertEquals(PetState.INVITATION_CHEER, engine.currentSnapshot(now).state)
        now += 3_200L
        val ballAfterCheer = engine.tick(now)
        assertTrue("Ball game should activate right after invitation cheer", engine.isBallGameActive())
        assertEquals(PetState.TILT_BALL_PLAY, ballAfterCheer.state)
        engine.executeQuickCommand(PetQuickCommand.ToggleBallGame)

        // Timeout after 20s silently forgets without penalty
        now += 1_000L
        assertEquals(InvitationKind.SNACK, engine.triggerInvitationIfAvailable(now, InvitationKind.SNACK))
        assertEquals(InvitationKind.SNACK, engine.activeInvitationKind())
        now += 21_000L
        val afterTimeout = engine.tick(now)
        assertNull(engine.activeInvitationKind())
        assertNotEquals(PetState.INVITATION_WAITING, afterTimeout.state)
    }

    @Test
    fun liveBluetoothHeadphonesLightPeekabooGentleRockAndContextReactionsWork() {
        var now = 900_000L
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { 14 to 0 },
            dateProvider = { LocalDate.of(2026, 5, 10) },
            director = BehaviorDirector(Random(61)),
            random = Random(61)
        )
        engine.updateScreenBounds(testScreen())

        // Live Bluetooth headphones overlay + disconnect take-off gesture
        engine.onTrigger(TriggerEvent.BluetoothAudioStateChanged(connected = true, changedNow = true))
        assertTrue(engine.isBluetoothHeadphonesOn())
        assertTrue(engine.liveStatus(now).bluetoothHeadphonesOn)
        val btConnected = engine.tick(now)
        assertTrue(btConnected.appearance.wearBluetoothHeadphones)

        now += 4_000L
        engine.tick(now)
        engine.onTrigger(TriggerEvent.BluetoothAudioStateChanged(connected = false, changedNow = true))
        assertFalse(engine.isBluetoothHeadphonesOn())
        val btRemoved = engine.tick(now)
        assertEquals("bt_headphones_remove", btRemoved.activeBehaviorId)
        assertFalse(btRemoved.appearance.wearBluetoothHeadphones)

        now += 3_000L
        engine.tick(now)

        // Ambient light peekaboo & bright sun
        engine.onTrigger(TriggerEvent.LightShadowStart)
        assertEquals(PetState.LIGHT_PEEKABOO, engine.currentSnapshot(now).state)
        now += 900L
        engine.onTrigger(TriggerEvent.LightPeekabooReveal)
        val peekaboo = engine.tick(now)
        assertEquals("light_peekaboo_giggle", peekaboo.activeBehaviorId)
        now += 4_500L
        engine.tick(now)
        engine.onTrigger(TriggerEvent.LightBrightSun)
        assertEquals("light_bright_sun", engine.currentSnapshot(now).activeBehaviorId)

        now += 6_500L
        engine.tick(now)

        // Gentle rocking vs shake
        engine.onTrigger(TriggerEvent.GentleRockDetected)
        val rock = engine.tick(now)
        assertEquals(PetState.GENTLE_ROCKING, rock.state)
        assertEquals(PetEmotion.RELAXED_CLOSED, rock.appearance.emotion)

        now += 5_500L
        engine.tick(now)

        // Call ringing -> in call -> idle
        engine.onTrigger(TriggerEvent.CallStateChanged(CallAudioState.RINGING))
        assertEquals(PetState.CALL_RINGING, engine.currentSnapshot(now).state)
        now += 1_000L
        engine.onTrigger(TriggerEvent.CallStateChanged(CallAudioState.IN_CALL))
        assertEquals(PetState.CALL_IN_PROGRESS, engine.currentSnapshot(now).state)
        now += 1_000L
        engine.onTrigger(TriggerEvent.CallStateChanged(CallAudioState.IDLE))
        assertNotEquals(PetState.CALL_IN_PROGRESS, engine.tick(now).state)

        // Volume rapid tap, screenshot, media track skip, copy/paste visual courier, camera app
        engine.onTrigger(TriggerEvent.VolumeRapidTap)
        assertEquals("sys_volume_bounce", engine.currentSnapshot(now).activeBehaviorId)

        now += 3_000L
        engine.tick(now)
        engine.onTrigger(TriggerEvent.ScreenshotTaken)
        assertEquals(PetState.CAMERA_SELFIE_POSE, engine.currentSnapshot(now).state)

        now += 4_000L
        engine.tick(now)
        engine.onTrigger(TriggerEvent.MusicPlaybackChanged(true))
        engine.onTrigger(TriggerEvent.MediaTrackChanged)
        assertEquals("music_song_skip_stumble", engine.currentSnapshot(now).activeBehaviorId)
        engine.onTrigger(TriggerEvent.MusicPlaybackChanged(false))

        now += 3_000L
        engine.tick(now)
        engine.onTrigger(TriggerEvent.ClipboardVisualAction(isPaste = false))
        assertEquals("sys_copy_grab_note", engine.currentSnapshot(now).activeBehaviorId)
        now += 3_000L
        engine.tick(now)
        engine.onTrigger(TriggerEvent.ClipboardVisualAction(isPaste = true))
        assertEquals("sys_paste_drop_note", engine.currentSnapshot(now).activeBehaviorId)

        now += 3_000L
        engine.tick(now)
        engine.updateAccessibilityWorld(
            packageName = "com.sec.android.app.camera",
            category = AppCategory.CAMERA_APP,
            keyboard = null,
            ledge = null,
            passwordFocused = false,
            fullscreenApp = false,
            portraitVideoApp = false
        )
        assertEquals(PetState.CAMERA_SELFIE_POSE, engine.currentSnapshot(now).state)
    }

    @Test
    fun morningAlarmSyncOncePerDayAndDaytimeFastChargeCheerWorkProperly() {
        var hourMinute = 7 to 30
        var today = LocalDate.of(2026, 5, 11)
        var now = 1_000_000L
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { hourMinute },
            dateProvider = { today },
            director = BehaviorDirector(Random(67)),
            random = Random(67),
            dailyEventTracker = DailyEventTracker()
        )
        engine.updateScreenBounds(testScreen())

        // Morning alarm dismissed between 05:00-10:30 triggers bed-head & coffee sync max 1x/day
        engine.onTrigger(TriggerEvent.MorningAlarmDismissed)
        val syncSnap = engine.tick(now)
        assertEquals(PetState.MORNING_SYNC, syncSnap.state)
        assertEquals("ritual_morning_alarm_sync", syncSnap.activeBehaviorId)

        now += 8_000L
        engine.tick(now)
        engine.onTrigger(TriggerEvent.MorningAlarmDismissed)
        assertNotEquals(PetState.MORNING_SYNC, engine.currentSnapshot(now).state)

        // Ignored outside morning window even on next day
        today = today.plusDays(1)
        hourMinute = 14 to 0
        engine.onTrigger(TriggerEvent.MorningAlarmDismissed)
        assertNotEquals(PetState.MORNING_SYNC, engine.currentSnapshot(now).state)

        // Daytime fast charging cheers periodically with dumbbells or hamster wheel once free/rested
        engine.onTrigger(TriggerEvent.BatteryLevelChanged(percent = 55, isCharging = true, isFastCharging = true))
        var sawFastChargeCheer = false
        var seenPropStageValid = false
        repeat(30) {
            now += 1_500L
            val chargeSnap = engine.tick(now)
            if (chargeSnap.state == PetState.FAST_CHARGE_CHEER) {
                sawFastChargeCheer = true
                if (chargeSnap.appearance.propTransitionStage in 0..2) {
                    seenPropStageValid = true
                }
            }
        }
        assertTrue("Expected daytime fast-charge cheer with dumbbells/hamster wheel", sawFastChargeCheer)
        assertTrue(seenPropStageValid)
    }

    @Test
    fun thermalHotAndColdReactionsTriggerWithRespectForStateAndCooldown() {
        var now = 1_100_000L
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { 14 to 0 },
            dateProvider = { LocalDate.of(2026, 7, 15) },
            director = BehaviorDirector(Random(71)),
            random = Random(71)
        )
        engine.updateScreenBounds(testScreen())

        engine.onTrigger(TriggerEvent.DeviceTemperatureChanged(DeviceThermalState.WARM, 42.3f, react = true))
        val hotSnap = engine.tick(now)
        assertEquals(DeviceThermalState.WARM, engine.activeThermalState())
        assertEquals(PetState.THERMAL_REACTION, hotSnap.state)
        assertEquals("sys_thermal_hot", hotSnap.activeBehaviorId)

        now += 6_000L
        assertNotEquals(PetState.THERMAL_REACTION, engine.tick(now).state)

        engine.onTrigger(TriggerEvent.DeviceTemperatureChanged(DeviceThermalState.COLD, 7.5f, react = true))
        val coldSnap = engine.tick(now)
        assertEquals(DeviceThermalState.COLD, engine.activeThermalState())
        assertEquals(PetState.THERMAL_REACTION, coldSnap.state)
        assertEquals("sys_thermal_cold", coldSnap.activeBehaviorId)
    }

    @Test
    fun typingRhythmEmpathyShowsEraserAndFlowCheerWhileDisabledInPasswords() {
        var now = 1_200_000L
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { 15 to 0 },
            dateProvider = { LocalDate.of(2026, 7, 15) },
            director = BehaviorDirector(Random(73)),
            random = Random(73)
        )
        engine.updateScreenBounds(testScreen())
        val keyboard = KeyboardBounds(0, 1450, 1080, 2400)
        engine.updateAccessibilityWorld(
            packageName = "com.example.notes",
            category = AppCategory.GENERAL,
            keyboard = keyboard,
            ledge = null,
            passwordFocused = false,
            fullscreenApp = false,
            portraitVideoApp = false
        )

        engine.onTrigger(TriggerEvent.TypingRhythmDetected(TypingRhythmKind.MASS_DELETE))
        val eraserStart = engine.tick(now)
        assertEquals(PetState.KEYBOARD_ACTIVE, eraserStart.state)
        assertEquals("kb_oops_eraser", eraserStart.activeBehaviorId)
        assertEquals(PetProp.PIXEL_ERASER, eraserStart.appearance.prop)

        // Remains visibly wiping even briefly after typing stops (> 1.8s)
        now += 2_000L
        val eraserMid = engine.tick(now)
        assertEquals("kb_oops_eraser", eraserMid.activeBehaviorId)

        now += 2_000L
        engine.tick(now)
        engine.onTrigger(TriggerEvent.TypingRhythmDetected(TypingRhythmKind.FAST_FLOW))
        val cheerSnap = engine.tick(now)
        assertEquals(PetState.KEYBOARD_ACTIVE, cheerSnap.state)
        assertEquals("kb_fast_flow_cheer", cheerSnap.activeBehaviorId)
        assertEquals(PetProp.POMPOMS, cheerSnap.appearance.prop)

        // Strictly hides in password fields
        engine.updateAccessibilityWorld(
            packageName = "com.example.notes",
            category = AppCategory.GENERAL,
            keyboard = keyboard,
            ledge = null,
            passwordFocused = true,
            fullscreenApp = false,
            portraitVideoApp = false
        )
        engine.onTrigger(TriggerEvent.TypingRhythmDetected(TypingRhythmKind.MASS_DELETE))
        assertEquals(PetState.PASSWORD_HIDE, engine.tick(now).state)
    }

    @Test
    fun livingGazeShiftsDuringScrollAndPreActionWhileStayingAtZeroFps() {
        var now = 1_300_000L
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { 13 to 0 },
            dateProvider = { LocalDate.of(2026, 7, 15) },
            director = BehaviorDirector(Random(79)),
            random = Random(79)
        )
        engine.updateScreenBounds(testScreen())
        // Advance safely past any initial blink window
        now += 200L
        engine.onTrigger(TriggerEvent.ScrollActivity)

        val scrollGazeSnap = engine.currentSnapshot(now)
        assertEquals(PetState.IDLE_CAMERA, scrollGazeSnap.state)
        assertEquals(LoopMode.STOPPED_0_FPS, scrollGazeSnap.loopMode)
        assertEquals(EyeLookDirection.DOWN, scrollGazeSnap.appearance.eyeLook)
        assertEquals(PetEmotion.NEUTRAL, scrollGazeSnap.appearance.emotion)
        assertNotNull(engine.recommendedWakeDelayMs(now))

        // Right before idleRestUntilMs (startNow = 1_300_000 + 2_500 = 1_302_500), pre-action gaze lifts UP
        now = 1_302_100L
        val preActionSnap = engine.tick(now)
        assertEquals(PetState.IDLE_CAMERA, preActionSnap.state)
        assertEquals(LoopMode.STOPPED_0_FPS, preActionSnap.loopMode)
        assertEquals(EyeLookDirection.UP, preActionSnap.appearance.eyeLook)
        assertEquals(PetEmotion.NEUTRAL, preActionSnap.appearance.emotion)
    }

    @Test
    fun afterglowFollowUpsTriggerOnZeroGLandingAndTiltBallFinish() {
        var now = 1_400_000L
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { 16 to 0 },
            dateProvider = { LocalDate.of(2026, 7, 15) },
            director = BehaviorDirector(Random(83)),
            random = Random(83)
        )
        engine.updateScreenBounds(testScreen())

        engine.executeQuickCommand(PetQuickCommand.TriggerZeroG)
        var sawZeroGGiggle = false
        repeat(240) {
            now += 50L
            val snap = engine.tick(now)
            if (snap.state == PetState.AFTERGLOW_TRANSITION && snap.activeBehaviorId == "afterglow_zerog_giggle") {
                sawZeroGGiggle = true
            }
        }
        assertTrue("Zero-G landing should trigger afterglow_zerog_giggle", sawZeroGGiggle)

        now += 3_000L
        engine.tick(now)

        engine.executeQuickCommand(PetQuickCommand.ToggleBallGame)
        assertTrue(engine.isBallGameActive())
        var sawBallHydrate = false
        var sawWaterGlass = false
        repeat(650) {
            now += 100L
            val snap = engine.tick(now)
            if (snap.state == PetState.AFTERGLOW_TRANSITION && snap.activeBehaviorId == "afterglow_ball_hydrate") {
                sawBallHydrate = true
                if (snap.appearance.prop == PetProp.WATER_GLASS) {
                    sawWaterGlass = true
                }
            }
        }
        assertFalse(engine.isBallGameActive())
        assertTrue("Ball play end should trigger afterglow_ball_hydrate", sawBallHydrate)
        assertTrue("afterglow_ball_hydrate should display WATER_GLASS", sawWaterGlass)
    }

    @Test
    fun steadyScrollFlipsBookPageAndFastFlingTriggersWobbleWithDust() {
        var now = 1_500_000L
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { 15 to 0 },
            dateProvider = { LocalDate.of(2026, 7, 15) },
            director = BehaviorDirector(Random(89)),
            random = Random(89)
        )
        engine.updateScreenBounds(testScreen())
        engine.updateAccessibilityWorld(
            packageName = "com.android.chrome",
            category = AppCategory.BROWSER_OR_READER,
            keyboard = null,
            ledge = null,
            passwordFocused = false,
            fullscreenApp = false,
            portraitVideoApp = false
        )
        now += 9_500L
        assertEquals(PetState.READING, engine.tick(now).state)

        engine.onTrigger(TriggerEvent.SteadyScrollRead)
        assertEquals("read_sync_page_turn", engine.currentSnapshot(now).activeBehaviorId)
        now += 600L
        val flipSnap = engine.tick(now)
        assertEquals(PetProp.BOOK_PAGE_FLIP, flipSnap.appearance.prop)
        assertEquals(EyeLookDirection.DOWN, flipSnap.appearance.eyeLook)

        now += 3_000L
        engine.tick(now)
        engine.onTrigger(TriggerEvent.FastFlingScroll)
        val flingSnap = engine.tick(now)
        assertEquals(PetState.SCROLL_WOBBLE, flingSnap.state)
        assertEquals("scroll_fling_wobble", flingSnap.activeBehaviorId)
        assertTrue("Fast fling wobble should kick up small dust", flingSnap.zoneOverlay.dustPuffs.isNotEmpty())
    }

    @Test
    fun cameraPortalSwallowsHardLeftBallAndEjectsHigher() {
        var now = 1_600_000L
        val portalBall = TiltBallController(Random(1), portalProbability = 1.0f)
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { 14 to 0 },
            dateProvider = { LocalDate.of(2026, 7, 15) },
            director = BehaviorDirector(Random(91)),
            random = Random(91),
            tiltBall = portalBall
        )
        engine.updateScreenBounds(testScreen())
        engine.executeQuickCommand(PetQuickCommand.ToggleBallGame)
        // Tilt toward the camera: at home (left zone) the camera is on the right.
        engine.onTrigger(TriggerEvent.TiltGravityUpdate(if (engine.cameraOnRight()) 1.0f else -1.0f))

        val floorY = engine.statusBarFloorY()
        var sawSwallowed = false
        var sawConfusedQuestion = false
        var swallowedAtMs = 0L
        var sawEjectedHigher = false

        repeat(160) {
            now += 25L
            val snap = engine.tick(now)
            if (snap.zoneOverlay.ball == null && snap.zoneOverlay.portalFlashAtCamera) {
                sawSwallowed = true
                if (swallowedAtMs == 0L) swallowedAtMs = now
                if (snap.appearance.emotion == PetEmotion.CURIOUS && snap.appearance.emote == PetEmote.QUESTION) {
                    sawConfusedQuestion = true
                }
            }
            val ball = snap.zoneOverlay.ball
            if (sawSwallowed && swallowedAtMs > 0L && (now - swallowedAtMs) >= 480L && ball != null) {
                if (ball.yPx < floorY - ball.radiusPx * 2.2f) {
                    sawEjectedHigher = true
                }
            }
        }
        assertTrue("Strong left hit should swallow ball into camera portal", sawSwallowed)
        assertTrue("Companion should look confused (? + CURIOUS) during camera portal swallow", sawConfusedQuestion)
        assertTrue("Portal should eject ball higher back into status bar zone after ~0.5s", sawEjectedHigher)
    }

    @Test
    fun messengerBriefboteSendsLetterAfterTypingAndWaitsWhenQuiet() {
        var now = 1_700_000L
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { 16 to 0 },
            dateProvider = { LocalDate.of(2026, 7, 15) },
            director = BehaviorDirector(Random(97)),
            random = Random(97)
        )
        engine.updateScreenBounds(testScreen())
        val keyboard = KeyboardBounds(0, 1450, 1080, 2400)

        engine.updateAccessibilityWorld(
            packageName = "com.whatsapp",
            category = AppCategory.MESSENGER,
            keyboard = keyboard,
            ledge = null,
            passwordFocused = false,
            fullscreenApp = false,
            portraitVideoApp = false
        )
        engine.onTrigger(TriggerEvent.TypingImpulse)
        now += 400L

        // Closing keyboard after typing sends folded pixel letter
        engine.updateAccessibilityWorld(
            packageName = "com.whatsapp",
            category = AppCategory.MESSENGER,
            keyboard = null,
            ledge = null,
            passwordFocused = false,
            fullscreenApp = false,
            portraitVideoApp = false
        )
        val foldSnap = engine.tick(now)
        assertEquals(PetState.APP_CONTEXT_REACT, foldSnap.state)
        assertEquals("app_messenger_send_letter", foldSnap.activeBehaviorId)
        assertEquals(PetProp.PAPER_LETTER_FOLD, foldSnap.appearance.prop)

        now += 650L
        val sendSnap = engine.tick(now)
        assertEquals(PetProp.PAPER_LETTER_SEND, sendSnap.appearance.prop)

        // Prolonged quiet wait inside Messenger shows waiting behavior
        now += 12_000L
        val waitSnap = engine.tick(now)
        assertEquals(PetState.APP_CONTEXT_REACT, waitSnap.state)
        assertEquals("app_messenger_wait_reply", waitSnap.activeBehaviorId)
    }
}
