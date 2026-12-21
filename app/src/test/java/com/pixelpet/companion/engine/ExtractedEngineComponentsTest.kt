package com.pixelpet.companion.engine

import com.pixelpet.companion.state.PetSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Unit tests for the parts split out of [PetEngine]: geometry, eyes and dust. */
class ExtractedEngineComponentsTest {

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

    @Test
    fun zoneGeometryFollowsCutoutLimitAndLiveSettings() {
        var settings = PetSettings(rightZoneEndPercent = 0.72f)
        var size = 108
        val geo = ZoneGeometry({ screen }, { size }, { settings })

        assertEquals(580f + 12f, geo.minStatusBarZoneX(), 0.01f)
        assertEquals(1080f * 0.72f - 108f, geo.maxStatusBarZoneX(), 0.01f)
        assertEquals(1080f * 0.72f, geo.rightZoneBoundaryLineX(), 0.01f)
        // Standing just below the cutout bottom (+2dp), floor = anchor + size
        assertEquals(110f - 108f + 6f, geo.statusBarAnchorY(), 0.01f)
        assertEquals(geo.statusBarAnchorY() + 108f, geo.statusBarFloorY(), 0.01f)
        assertEquals(geo.minStatusBarZoneX(), geo.clampZoneX(0f), 0.01f)
        assertEquals(geo.maxStatusBarZoneX(), geo.clampZoneX(5_000f), 0.01f)
        assertTrue(geo.hasHorizontalPatrolRoom())

        // Providers are read live: settings and size changes apply without re-creating it
        settings = PetSettings(rightZoneEndPercent = 0.85f)
        size = 72
        assertEquals(1080f * 0.85f - 72f, geo.maxStatusBarZoneX(), 0.01f)
    }

    @Test
    fun zoneGeometryWithoutCutoutUsesSafeTopAndMargins() {
        val plain = PetScreenBounds(widthPx = 720, heightPx = 1600, density = 2f, safeTopPx = 48)
        val geo = ZoneGeometry({ plain }, { 70 }, { PetSettings() })
        assertEquals(8f, geo.minStatusBarZoneX(), 0.01f)
        assertEquals(48f, geo.statusBarAnchorY(), 0.01f)
    }

    @Test
    fun eyeControllerBlinksHalfThenClosedThenOpen() {
        val eyes = EyeController(Random(5))
        eyes.updateBlink(1_000L) // schedules the first blink
        val blinkAt = eyes.nextBlinkAtMs
        assertTrue(blinkAt in 4_000L..6_000L)

        eyes.updateBlink(blinkAt)
        assertEquals(BlinkPhase.HALF, eyes.currentBlinkPhase(blinkAt + 10L, PetEmotion.NEUTRAL))
        assertEquals(BlinkPhase.CLOSED, eyes.currentBlinkPhase(blinkAt + 100L, PetEmotion.NEUTRAL))
        // Happy ^_^ eyes never blink
        assertEquals(BlinkPhase.NONE, eyes.currentBlinkPhase(blinkAt + 100L, PetEmotion.HAPPY))

        eyes.updateBlink(blinkAt + EyeController.BLINK_TOTAL_MS)
        assertEquals(BlinkPhase.NONE, eyes.currentBlinkPhase(blinkAt + 200L, PetEmotion.NEUTRAL))
        assertTrue(eyes.nextBlinkAtMs > blinkAt)
    }

    @Test
    fun eyeControllerGazeExpiresAndIdleGlancesOnlyWhenAllowed() {
        val eyes = EyeController(Random(8))
        eyes.triggerGaze(EyeLookDirection.DOWN, 1_000L, 100L) // clamped to 300 ms
        assertEquals(EyeLookDirection.DOWN, eyes.resolveIdleGaze(1_200L, nightActive = false, lookUpBeforeAction = false))
        assertEquals(EyeLookDirection.CENTER, eyes.resolveIdleGaze(1_200L, nightActive = true, lookUpBeforeAction = false))
        assertEquals(EyeLookDirection.UP, eyes.resolveIdleGaze(1_200L, nightActive = false, lookUpBeforeAction = true))

        eyes.updateGaze(1_300L, idleGazeAllowed = false)
        assertEquals(EyeLookDirection.CENTER, eyes.activeGaze)
        val nextGlance = eyes.nextIdleGazeAtMs
        assertTrue(nextGlance in 5_800L..9_800L)

        eyes.updateGaze(nextGlance, idleGazeAllowed = false)
        assertEquals(EyeLookDirection.CENTER, eyes.activeGaze)
        eyes.updateGaze(nextGlance, idleGazeAllowed = true)
        assertTrue(eyes.activeGaze != EyeLookDirection.CENTER)

        val delays = mutableListOf<Long>()
        eyes.addWakeDelays(nextGlance, delays)
        assertTrue(delays.isNotEmpty())
    }

    @Test
    fun frameLimiterNeverExceedsSixtyFps() {
        for (hz in listOf(60, 90, 120, 144)) {
            val limiter = FrameLimiter()
            val rendered = (0 until hz * 10).count { limiter.shouldRender(5_000L + it * 1_000_000_000L / hz) }
            assertTrue("$hz Hz -> $rendered frames in 10 s", rendered in 440..600)
        }
        // Vsync jitter on a 60 Hz display must not drop frames.
        val jittery = FrameLimiter()
        assertEquals(100, (0 until 100).count { jittery.shouldRender(it * 16_666_667L + (it % 2) * 400_000L) })
    }

    @Test
    fun dustPuffsAreCappedAndExpire() {
        val dust = DustPuffSystem(Random(1))
        repeat(10) { dust.emitBurst(100f, 200f, density = 3f, count = 5, dirSign = 0f, nowMs = 1_000L) }
        assertEquals(DustPuffSystem.MAX_PUFFS, dust.overlayList(1_000L).size)
        dust.overlayList(1_100L).forEach { assertTrue(it.progress in 0f..1f) }

        dust.update(1_000L + 400L) // every puff lives 210..339 ms
        assertTrue(dust.overlayList(1_400L).isEmpty())

        dust.emitBurst(0f, 0f, density = 3f, count = 2, dirSign = 1f, nowMs = 2_000L)
        dust.clear()
        assertTrue(dust.overlayList(2_000L).isEmpty())
    }
}
