package com.pixelpet.companion.engine

import com.pixelpet.companion.state.ActivityLevel
import com.pixelpet.companion.state.AppCategory
import com.pixelpet.companion.state.PetParkMode
import com.pixelpet.companion.state.PetSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BehaviorDirectorTest {

    private fun baseContext(
        settings: PetSettings = PetSettings(),
        currentState: PetState = PetState.IDLE,
        isPasswordFocused: Boolean = false,
        keyboardVisible: Boolean = false,
        isTypingActive: Boolean = false,
        isMusicActive: Boolean = false,
        batteryPercent: Int = 85,
        isCharging: Boolean = false,
        appCategory: AppCategory = AppCategory.GENERAL,
        isLandscape: Boolean = false,
        isSystemStatusBarHidden: Boolean = false,
        hourOfDay: Int = 14,
        minuteOfHour: Int = 0,
        timeSinceLastTypingMs: Long = 30_000L,
        pendingShake: Boolean = false,
        pendingPowerConnected: Boolean = false,
        pendingDoomscroll: Boolean = false,
    ): BehaviorContext {
        return BehaviorContext(
            currentState = currentState,
            currentEdge = PetEdge.TOP,
            currentParkSpot = PetParkSpot.CAMERA_RIGHT,
            isOnLedge = false,
            hasValidLedge = false,
            keyboardVisible = keyboardVisible,
            isTypingActive = isTypingActive,
            isPasswordFocused = isPasswordFocused,
            isMusicActive = isMusicActive,
            batteryPercent = batteryPercent,
            isCharging = isCharging,
            appCategory = appCategory,
            isLandscape = isLandscape,
            isSystemStatusBarHidden = isSystemStatusBarHidden,
            hourOfDay = hourOfDay,
            minuteOfHour = minuteOfHour,
            timeSinceLastTypingMs = timeSinceLastTypingMs,
            settings = settings,
            pendingShake = pendingShake,
            pendingPowerConnected = pendingPowerConnected,
            pendingDoomscroll = pendingDoomscroll,
        )
    }

    @Test
    fun strictPriorityHierarchyOrdersFullscreenAbovePasswordAboveShakeChargeKeyboardDoomscrollPopcorn() {
        val director = BehaviorDirector(Random(42))
        val now = 100_000L

        // 1. Landscape fullscreen beats password & everything else
        assertEquals(
            DirectedAction.HideFullscreen,
            director.evaluatePriorityOverride(
                baseContext(
                    isLandscape = true,
                    isSystemStatusBarHidden = true,
                    isPasswordFocused = true,
                    pendingShake = true,
                    keyboardVisible = true,
                    isTypingActive = true,
                ),
                now,
            ),
        )

        // 2. Password beats shake, power connected, keyboard, doomscroll
        assertEquals(
            DirectedAction.HidePassword,
            director.evaluatePriorityOverride(
                baseContext(
                    isPasswordFocused = true,
                    pendingShake = true,
                    pendingPowerConnected = true,
                    keyboardVisible = true,
                    isTypingActive = true,
                    pendingDoomscroll = true,
                ),
                now,
            ),
        )

        // 3. Shake beats keyboard & doomscroll (and goes on cooldown)
        assertEquals(
            DirectedAction.StartDizzy,
            director.evaluatePriorityOverride(
                baseContext(
                    pendingShake = true,
                    pendingPowerConnected = true,
                    keyboardVisible = true,
                    isTypingActive = true,
                ),
                now,
            ),
        )

        // While dizzy is on cooldown, next priority is power connected
        assertEquals(
            DirectedAction.StartBatteryCharge,
            director.evaluatePriorityOverride(
                baseContext(
                    pendingShake = true,
                    pendingPowerConnected = true,
                    keyboardVisible = true,
                    isTypingActive = true,
                ),
                now + 500L,
            ),
        )

        // While charge is on cooldown, keyboard typing triggers
        assertEquals(
            DirectedAction.StartKeyboardTyping,
            director.evaluatePriorityOverride(
                baseContext(
                    keyboardVisible = true,
                    isTypingActive = true,
                    pendingDoomscroll = true,
                    appCategory = AppCategory.PORTRAIT_VIDEO,
                ),
                now + 600L,
            ),
        )

        // Doomscroll beats portrait video popcorn
        assertEquals(
            DirectedAction.StartDoomscrollShock,
            director.evaluatePriorityOverride(
                baseContext(
                    pendingDoomscroll = true,
                    appCategory = AppCategory.PORTRAIT_VIDEO,
                ),
                now + 700L,
            ),
        )

        // Portrait video popcorn in portrait when keyboard hidden
        assertEquals(
            DirectedAction.StartVideoPopcorn,
            director.evaluatePriorityOverride(
                baseContext(appCategory = AppCategory.PORTRAIT_VIDEO),
                now + 800L,
            ),
        )
    }

    @Test
    fun togglesDisableCorrespondingBehaviorsCleanly() {
        val director = BehaviorDirector(Random(7))
        val now = 200_000L

        assertNull(
            director.evaluatePriorityOverride(
                baseContext(
                    settings = PetSettings(fullscreenAutoHideEnabled = false),
                    isLandscape = true,
                    isSystemStatusBarHidden = true,
                ),
                now,
            ),
        )

        assertNull(
            director.evaluatePriorityOverride(
                baseContext(
                    settings = PetSettings(shakeReactionEnabled = false),
                    pendingShake = true,
                ),
                now,
            ),
        )

        assertNull(
            director.evaluatePriorityOverride(
                baseContext(
                    settings = PetSettings(keyboardModeEnabled = false),
                    keyboardVisible = true,
                    isTypingActive = true,
                ),
                now,
            ),
        )

        val restrictedSettings = PetSettings(
            freeRoamEnabled = false,
            microAndRareEventsEnabled = false,
            musicHeadphonesEnabled = false,
        )
        val picked = director.chooseNextAutonomousAction(
            baseContext(settings = restrictedSettings, isMusicActive = true),
            now,
        )
        assertTrue(picked == DirectedAction.StartSleeping || picked == DirectedAction.StayIdle)
    }

    @Test
    fun antiRepeatAndCooldownPreventImmediateSameActionRepetition() {
        val director = BehaviorDirector(Random(123))
        var now = 10_000L
        var prevKey: String? = null

        repeat(25) {
            val action = director.chooseNextAutonomousAction(
                baseContext(settings = PetSettings(parkMode = PetParkMode.ALTERNATING)),
                now,
            )
            if (prevKey != null) {
                assertNotEquals("Action must not repeat immediately", prevKey, action.key)
            }
            prevKey = action.key
            now += 15_000L
        }
    }

    @Test
    fun nightTimeWindowAndActivityLevelPacingWorkAsSpecified() {
        assertTrue(BehaviorDirector.isNightTime(23, 30))
        assertTrue(BehaviorDirector.isNightTime(0, 15))
        assertTrue(BehaviorDirector.isNightTime(5, 59))
        assertFalse(BehaviorDirector.isNightTime(6, 0))
        assertFalse(BehaviorDirector.isNightTime(23, 29))

        val calmDir = BehaviorDirector(Random(1))
        val hyperDir = BehaviorDirector(Random(1))
        val calmDelay = calmDir.nextRestDurationMs(ActivityLevel.CALM, isNight = false, state = PetState.IDLE)
        val normalDelay = BehaviorDirector(Random(1)).nextRestDurationMs(ActivityLevel.NORMAL, isNight = false, state = PetState.IDLE)
        val hyperDelay = hyperDir.nextRestDurationMs(ActivityLevel.HYPERACTIVE, isNight = false, state = PetState.IDLE)

        assertTrue(calmDelay > normalDelay)
        assertTrue(normalDelay > hyperDelay)
    }
}
