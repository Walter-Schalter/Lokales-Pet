package com.pixelpet.companion.engine

import com.pixelpet.companion.state.PetSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/** Roadmap point 2: five calibration values, cutout as start values, pet never over the camera. */
class ZoneCalibrationTest {

    // Raw cutout as Android reports it: camera 500..580, bottom 110
    private val raw = PetScreenBounds(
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
    fun withoutOverridesTheAndroidCutoutIsUsedAndShownAsStartValues() {
        val settings = PetSettings()
        assertSame(raw, ZoneCalibration.calibrate(raw, settings))
        val px = ZoneCalibration.currentPx(raw, settings)
        assertEquals(500, px.cameraLeftPx)
        assertEquals(580, px.cameraRightPx)
        assertEquals(110, px.cameraBottomPx)
        assertEquals((1080 * PetSettings.DEFAULT_LEFT_ZONE_START).toInt(), px.leftZoneStartPx)
        assertEquals(Math.round(1080 * PetSettings.DEFAULT_RIGHT_ZONE_END), px.rightZoneEndPx)
    }

    @Test
    fun singlePixelStepsRoundTripAndPinTheWholeCamera() {
        var s = PetSettings()
        s = ZoneCalibration.withValue(s, raw, CalibrationLine.CAMERA_LEFT, 501)
        // Moving one edge pins all camera values (no mix of user and cutout values)
        assertTrue(s.cameraLeftDp >= 0f && s.cameraRightDp >= 0f && s.cameraBottomDp >= 0f)
        var px = ZoneCalibration.currentPx(raw, s)
        assertEquals(501, px.cameraLeftPx)
        assertEquals(580, px.cameraRightPx)
        assertEquals(110, px.cameraBottomPx)

        s = ZoneCalibration.withValue(s, raw, CalibrationLine.CAMERA_BOTTOM, 117)
        s = ZoneCalibration.withValue(s, raw, CalibrationLine.CAMERA_RIGHT, 579)
        s = ZoneCalibration.withValue(s, raw, CalibrationLine.LEFT_ZONE_START, 251)
        s = ZoneCalibration.withValue(s, raw, CalibrationLine.RIGHT_ZONE_END, 811)
        px = ZoneCalibration.currentPx(raw, s)
        assertEquals(CalibrationPx(251, 501, 579, 117, 811), px)

        val cal = ZoneCalibration.calibrate(raw, s)
        assertEquals(501, cal.cameraCutoutLeftPx)
        assertEquals(579, cal.cameraCutoutRightPx)
        assertEquals(117, cal.cameraCutoutBottomPx)
    }

    @Test
    fun cameraEdgesCannotCrossAndValuesStayInRange() {
        var s = ZoneCalibration.withValue(PetSettings(), raw, CalibrationLine.CAMERA_LEFT, 900)
        val px = ZoneCalibration.currentPx(raw, s)
        assertTrue(px.cameraLeftPx < px.cameraRightPx)

        s = ZoneCalibration.withValue(PetSettings(), raw, CalibrationLine.RIGHT_ZONE_END, 5_000)
        assertEquals(PetSettings.MAX_RIGHT_ZONE_END, s.rightZoneEndPercent, 0.001f)
        s = ZoneCalibration.withValue(PetSettings(), raw, CalibrationLine.LEFT_ZONE_START, -10)
        assertEquals(PetSettings.MIN_LEFT_ZONE_START, s.leftZoneStartPercent, 0.001f)
    }

    @Test
    fun calibrationCreatesCameraOnScreensWithoutCutoutAndResetRestoresAuto() {
        val noCutout = PetScreenBounds(widthPx = 1080, heightPx = 2400, density = 3f, safeTopPx = 110)
        val start = ZoneCalibration.currentPx(noCutout, PetSettings())
        assertTrue(start.cameraLeftPx < 540 && start.cameraRightPx > 540)

        val s = ZoneCalibration.withValue(PetSettings(), noCutout, CalibrationLine.CAMERA_BOTTOM, 100)
        val cal = ZoneCalibration.calibrate(noCutout, s)
        assertTrue(cal.hasCameraCutout)
        assertTrue(ZoneGeometry({ cal }, { 108 }, { s }, { PetZone.HOME }).hasHomeZone())

        val reset = ZoneCalibration.reset(s)
        assertFalse(reset.hasCameraOverride())
        assertSame(noCutout, ZoneCalibration.calibrate(noCutout, reset))
    }

    @Test
    fun landscapeIgnoresCameraCalibration() {
        val land = raw.copy(widthPx = 2400, heightPx = 1080, isLandscape = true)
        val s = ZoneCalibration.withValue(PetSettings(), raw, CalibrationLine.CAMERA_LEFT, 480)
        assertSame(land, ZoneCalibration.calibrate(land, s))
    }

    @Test
    fun geometryKeepsPetOffTheCameraHole() {
        val geo = ZoneGeometry({ raw }, { 108 }, { PetSettings() })
        // Overlapping from the left half → pushed left of the hole
        assertEquals(500f - 108f, geo.keepOffCameraHoleX(420f, 10f), 0.01f)
        // Overlapping from the right half → pushed right of the hole
        assertEquals(580f, geo.keepOffCameraHoleX(530f, 10f), 0.01f)
        // Clear of the hole or below it → unchanged
        assertEquals(300f, geo.keepOffCameraHoleX(300f, 10f), 0.01f)
        assertEquals(480f, geo.keepOffCameraHoleX(480f, 120f), 0.01f)
    }

    @Test
    fun engineUsesCalibratedCameraAndGuidesFollowIt() {
        var now = 1_000L
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { 15 to 30 },
            dateProvider = { LocalDate.of(2026, 5, 12) },
            director = BehaviorDirector(Random(7)),
            random = Random(7)
        )
        engine.updateScreenBounds(raw)
        var s = PetSettings(sizeDp = 36)
        engine.updateSettings(s)
        assertEquals(500f - 12f - 108f, engine.homeZoneBoundsX().second, 0.01f)

        // User says the hole really starts at 480 and ends at 600
        s = ZoneCalibration.withValue(s, raw, CalibrationLine.CAMERA_LEFT, 480)
        s = ZoneCalibration.withValue(s, raw, CalibrationLine.CAMERA_RIGHT, 600)
        engine.updateSettings(s)
        assertEquals(480f - 12f - 108f, engine.homeZoneBoundsX().second, 0.01f)
        assertEquals(600f + 12f, engine.lookoutZoneBoundsX().first, 0.01f)
        val guides = engine.calibrationGuides()
        assertEquals(480f, guides.cameraLeftX, 0.01f)
        assertEquals(600f, guides.cameraRightX, 0.01f)
        assertTrue(guides.hasCamera)

        // A re-read of the raw bounds (rotation, resume) keeps the calibration
        engine.updateScreenBounds(raw)
        assertEquals(480f, engine.calibratedScreenBounds().cameraCutoutLeftPx.toFloat(), 0.01f)

        repeat(400) {
            now += 50L
            engine.tick()
            CameraSafety.assertOffHole(engine.currentSnapshot(now), holeLeft = 480f, holeRight = 600f)
        }
    }

    @Test
    fun testRunCrossesToTheOtherSideAndBack() {
        var now = 1_000L
        val engine = PetEngine(
            clockMs = { now },
            timeOfDayProvider = { 15 to 30 },
            dateProvider = { LocalDate.of(2026, 5, 12) },
            director = BehaviorDirector(Random(3)),
            random = Random(3)
        )
        engine.updateScreenBounds(raw)
        engine.updateSettings(PetSettings(sizeDp = 36))
        val startZone = engine.activeZone()

        engine.executeQuickCommand(PetQuickCommand.TestZoneCrossing(ZoneCrossingPlan(ZoneCrossingVariant.PORTAL)))
        assertTrue(engine.isZoneCrossingActive())
        var steps = 0
        while (engine.isZoneCrossingActive() && steps < 2_000) {
            now += 16L
            engine.tick()
            steps++
        }
        assertFalse(engine.isZoneCrossingActive())
        assertTrue(engine.activeZone() != startZone)
    }

    @Test
    fun guideLinesOnlyAfterARealChangeAndNeverWithTheDisplayOff() {
        fun show(dragging: Boolean, last: Long, now: Long, on: Boolean = true) =
            ZoneCalibration.shouldShowLines(dragging, last, now, on)
        assertTrue(show(dragging = true, last = 1_000L, now = 60_000L))
        assertTrue(show(dragging = false, last = 1_000L, now = 1_010L))
        assertFalse("never calibrated", show(dragging = false, last = 0L, now = 100L))
        assertFalse("old value after a service restart", show(dragging = false, last = 1_000L, now = 60_000L))
        assertFalse("display off", show(dragging = true, last = 1_000L, now = 1_010L, on = false))
    }
}
