package com.pixelpet.companion.service

import com.pixelpet.companion.engine.PetEngine
import com.pixelpet.companion.engine.PetQuickCommand
import com.pixelpet.companion.engine.PetScreenBounds
import com.pixelpet.companion.engine.ZoneCrossingPlan
import com.pixelpet.companion.service.SystemWindows.Kind
import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.triggers.TriggerEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Audit point 12: shade, lock screen, volume popup. Sizes are those of an S25 Ultra (1440 × 3120, density 3.5). */
class SystemWindowsTest {

    private fun kind(w: Int, h: Int) = SystemWindows.classify(w, h, 1440, 3120, 3.5f)

    @Test
    fun windowsAreToldApartBySize() {
        assertEquals("status bar", Kind.BAR, kind(1440, 118))
        assertEquals("navigation bar", Kind.BAR, kind(1440, 168))
        assertEquals("shade", Kind.LARGE_PANEL, kind(1440, 3120))
        assertEquals("volume", Kind.SMALL_POPUP, kind(260, 1100))
        assertEquals("heads-up", Kind.SMALL_POPUP, kind(1328, 420))
    }

    private fun fullscreen(
        bar: Boolean = false, seen: Boolean = true, covers: Boolean = true, panel: Boolean = false,
        locked: Boolean = false, previous: Boolean = false
    ) = SystemWindows.isFullscreen(bar, seen, covers, false, panel, locked, previous)

    @Test
    fun fullscreenSurvivesPopupsAndTheShadeButNotTheLockScreen() {
        assertTrue("a volume popup is no bar", fullscreen(previous = true))
        assertFalse("status bar is back", fullscreen(bar = true, previous = true))
        assertTrue("app covered by the shade", fullscreen(seen = false, covers = false, panel = true, previous = true))
        assertTrue("window list empty for a moment", fullscreen(seen = false, covers = false, previous = true))
        assertFalse("lock screen", fullscreen(seen = false, covers = false, panel = true, locked = true, previous = true))
        assertFalse("app behind the lock screen", fullscreen(panel = true, locked = true, previous = true))
        assertFalse("split screen", fullscreen(covers = false, previous = true))
    }

    @Test
    fun lockScreenIsNoOpenShadeAndUnlockingDoesNotBlink() {
        val t = ShadeTracker(graceMs = 700L)
        assertTrue(t.update(largePanel = true, keyguardLocked = false, nowMs = 1_000L))
        assertFalse(t.update(largePanel = true, keyguardLocked = true, nowMs = 5_000L))
        assertFalse("lock screen still fading out", t.update(largePanel = true, keyguardLocked = false, nowMs = 5_200L))
        assertEquals("looks again by itself", 500L, t.recheckInMs)
        assertTrue("really pulled down", t.update(largePanel = true, keyguardLocked = false, nowMs = 5_700L))
        assertFalse(t.update(largePanel = false, keyguardLocked = false, nowMs = 6_000L))
        assertEquals(0L, t.recheckInMs)
    }

    @Test
    fun petContinuesWhereItWasAfterTheShade() {
        var real = 1_000L
        val clock = FreezableClock { real }
        val engine = PetEngine(clockMs = { clock.now() })
        engine.updateSettings(PetSettings())
        engine.updateScreenBounds(
            PetScreenBounds(
                widthPx = 1440, heightPx = 3120, density = 3.5f, safeTopPx = 118, safeBottomPx = 0,
                cameraCutoutLeftPx = 680, cameraCutoutRightPx = 760, cameraCutoutBottomPx = 110, hasCameraCutout = true
            )
        )
        engine.onTrigger(TriggerEvent.ScreenPowerChanged(true))
        engine.tick(clock.now())
        engine.executeQuickCommand(PetQuickCommand.TestZoneCrossing(ZoneCrossingPlan.TEST_PLANS.first().second))
        var checked = 0
        repeat(400) { step ->
            real += 16L
            val before = engine.tick(clock.now())
            if (step % 25 == 0) {
                clock.freeze()
                real += 10 * 60_000L
                clock.resume()
                val after = engine.tick(clock.now())
                assertEquals("step $step", before.xPx, after.xPx, 0.01f)
                assertEquals("step $step", before.yPx, after.yPx, 0.01f)
                assertEquals("step $step", before.state, after.state)
                assertEquals("step $step", before.appearance, after.appearance)
                checked++
            }
        }
        assertEquals(16, checked)
    }
}
