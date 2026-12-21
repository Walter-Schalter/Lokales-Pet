package com.pixelpet.companion.engine

import com.pixelpet.companion.behaviors.ZoneBehaviors
import com.pixelpet.companion.state.AppCategory
import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.triggers.NotificationIconEstimator
import com.pixelpet.companion.triggers.TriggerEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/** Home zone left of the camera, lookout right of it, side changes through the camera. */
class TwoZoneTest {

    // S25-Ultra-like: camera centered, 1080 px wide, density 3, pet 36 dp = 108 px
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

    private fun newEngine(
        clock: () -> Long,
        time: () -> Pair<Int, Int> = { 15 to 30 },
        seed: Int = 7
    ): PetEngine {
        val engine = PetEngine(
            clockMs = clock,
            timeOfDayProvider = time,
            dateProvider = { LocalDate.of(2026, 5, 12) },
            director = BehaviorDirector(Random(seed)),
            random = Random(seed)
        )
        engine.updateScreenBounds(screen)
        engine.updateSettings(PetSettings(sizeDp = 36))
        return engine
    }

    private fun assertNeverOverCamera(snap: PetRenderSnapshot) = CameraSafety.assertOffHole(snap)

    @Test
    fun geometrySplitsZonesAroundCameraAndIconsPushHomeStart() {
        var icons = 0
        var zone = PetZone.HOME
        val settings = PetSettings(sizeDp = 36)
        val geo = ZoneGeometry({ screen }, { 108 }, { settings }, { zone }, { icons })

        assertTrue(geo.hasHomeZone())
        assertEquals(216f, geo.homeZoneMinX(), 0.01f)
        assertEquals(500f - 12f - 108f, geo.homeZoneMaxX(), 0.01f)
        assertEquals(geo.homeZoneMaxX(), geo.cameraEdgeX(), 0.01f)
        assertEquals(PetDirection.RIGHT, geo.towardCameraDirection())

        icons = 2
        assertEquals(216f + 2 * 17f * 3f, geo.homeZoneMinX(), 0.01f)
        // Hard clamp ignores icons so the pet is walked aside instead of teleported
        assertEquals(216f, geo.clampZoneX(0f), 0.01f)
        assertFalse(geo.isHomeCrowded())

        icons = 4
        assertTrue("4 icons leave no room on a 164 px home strip", geo.isHomeCrowded())

        zone = PetZone.LOOKOUT
        assertEquals(592f, geo.minStatusBarZoneX(), 0.01f)
        assertEquals(PetDirection.LEFT, geo.towardCameraDirection())
        assertEquals(geo.lookoutZoneMaxX(), geo.farEdgeX(), 0.01f)
    }

    @Test
    fun withoutCutoutEverythingFallsBackToLookout() {
        val noCutout = screen.copy(hasCameraCutout = false, cameraCutoutLeftPx = 0, cameraCutoutRightPx = 0)
        val geo = ZoneGeometry({ noCutout }, { 108 }, { PetSettings(sizeDp = 36) }, { PetZone.HOME }, { 0 })
        assertFalse(geo.hasHomeZone())
        assertEquals(PetZone.LOOKOUT, geo.effectiveZone())
    }

    @Test
    fun iconEstimatorCountsPackagesExpiresAndForgetsOpenedApps() {
        val est = NotificationIconEstimator(lifetimeMs = 1_000L)
        assertTrue(est.onNotificationPosted("a", 0L))
        assertFalse("same app, same icon", est.onNotificationPosted("a", 100L))
        assertTrue(est.onNotificationPosted("b", 200L))
        assertEquals(2, est.iconCount(300L))
        est.onAppOpened("b")
        assertEquals(1, est.iconCount(300L))
        assertEquals(800L, est.nextExpiryInMs(300L))
        assertEquals(0, est.iconCount(1_200L))
    }

    @Test
    fun newNotificationIconAtHomeIsWalkedToAndPoked() {
        var now = 50_000L
        val engine = newEngine({ now })
        assertEquals(PetZone.HOME, engine.activeZone())

        engine.onTrigger(TriggerEvent.NotificationIconPosted("com.whatsapp"))
        assertEquals(1, engine.notificationIconCount())
        val iconEdge = engine.homeZoneBoundsX().first
        assertEquals(216f + 51f, iconEdge, 0.5f)

        var sawIconBehavior = false
        repeat(400) {
            now += 16L
            val snap = engine.tick(now)
            assertNeverOverCamera(snap)
            if (snap.state == PetState.MICRO_ACTIVITY &&
                (snap.activeBehaviorId == ZoneBehaviors.ICON_POKE || snap.activeBehaviorId == ZoneBehaviors.ICON_SIT_BESIDE)
            ) {
                sawIconBehavior = true
                assertEquals(iconEdge, snap.xPx, 1f)
                assertEquals(PetDirection.LEFT, snap.direction)
            }
        }
        assertTrue("Pet should walk to the new icon and poke it / sit beside it", sawIconBehavior)
    }

    @Test
    fun manyIconsPushPetThroughCameraToLookoutAndBackWhenRead() {
        var now = 60_000L
        val engine = newEngine({ now })
        listOf("a.one", "b.two", "c.three", "d.four").forEach {
            engine.onTrigger(TriggerEvent.NotificationIconPosted(it))
        }

        var sawCrossing = false
        repeat(900) {
            now += 16L
            val snap = engine.tick(now)
            assertNeverOverCamera(snap)
            if (snap.activeBehaviorId?.startsWith("zone_crossing_") == true) sawCrossing = true
        }
        assertTrue("Crossing animation through the camera", sawCrossing)
        assertEquals(PetZone.LOOKOUT, engine.activeZone())
        assertEquals(LookoutPurpose.CROWDED, engine.activeLookoutPurpose())
        val snapAtLookout = engine.currentSnapshot(now)
        assertTrue(snapAtLookout.xPx >= 592f - 0.5f)

        // User opens the apps -> icons read -> pet lingers briefly, then returns home
        listOf("a.one", "b.two", "c.three", "d.four").forEach { pkg ->
            engine.updateAccessibilityWorld(pkg, AppCategory.GENERAL, null, null, false, false, false)
        }
        assertEquals(0, engine.notificationIconCount())
        repeat(3_000) {
            now += 16L
            assertNeverOverCamera(engine.tick(now))
        }
        assertEquals(PetZone.HOME, engine.activeZone())
    }

    @Test
    fun exactListReplacesTheEstimate() {
        val est = NotificationIconEstimator(lifetimeMs = 1_000L)
        est.onNotificationPosted("old.cleared", 0L)
        est.setExactPackages(setOf("a", "b"), 100L)
        assertEquals("cleared icons are gone at once", 2, est.iconCount(200L))
        assertEquals("real icons do not expire", 2, est.iconCount(50_000L))
        assertNull(est.nextExpiryInMs(50_000L))
        assertFalse("already there, only updated", est.onNotificationPosted("a", 50_000L))
        // Listener first, accessibility event second: still a new icon.
        est.setExactPackages(setOf("a", "b", "c"), 50_100L)
        assertTrue(est.onNotificationPosted("c", 50_110L))
        est.onAppOpened("a")
        assertEquals("opening an app does not remove its icon", 3, est.iconCount(50_200L))
        // Access revoked: back to guessing.
        est.setExactPackages(null, 60_000L)
        assertEquals(3, est.iconCount(60_500L))
        assertEquals(0, est.iconCount(61_000L))
    }

    @Test
    fun clearedNotificationsBringThePetHomeRightAway() {
        var now = 60_000L
        val engine = newEngine({ now })
        val four = setOf("a.one", "b.two", "c.three", "d.four")
        engine.updateNotificationPackages(four)
        repeat(900) {
            now += 16L
            assertNeverOverCamera(engine.tick(now))
        }
        assertEquals(PetZone.LOOKOUT, engine.activeZone())
        engine.updateNotificationPackages(emptySet())
        assertEquals(0, engine.notificationIconCount())
        repeat(3_000) {
            now += 16L
            assertNeverOverCamera(engine.tick(now))
        }
        assertEquals(PetZone.HOME, engine.activeZone())
    }

    @Test
    fun fullHourSendsPetToLookoutToCheckTheClock() {
        var now = 70_000L
        var time = 10 to 59
        val engine = newEngine({ now }, time = { time })
        repeat(30) {
            now += 16L
            engine.tick(now)
        }
        assertEquals(PetZone.HOME, engine.activeZone())

        time = 11 to 0
        engine.onTrigger(TriggerEvent.UnlockPresent) // user is active right now
        var sawClockCheck = false
        repeat(1_500) {
            now += 16L
            val snap = engine.tick(now)
            assertNeverOverCamera(snap)
            if (snap.state == PetState.MICRO_ACTIVITY && snap.activeBehaviorId == ZoneBehaviors.CLOCK_CHECK) {
                sawClockCheck = true
                assertEquals(PetDirection.RIGHT, snap.direction)
                assertEquals(engine.lookoutZoneBoundsX().second, snap.xPx, 1f)
            }
        }
        assertTrue("Pet should go to the lookout and look at the clock", sawClockCheck)
    }

    @Test
    fun lowBatteryWarnsThenLeansOnBatteryIconAtLookout() {
        var now = 80_000L
        val engine = newEngine({ now })
        engine.onTrigger(TriggerEvent.BatteryLevelChanged(percent = 9, isCharging = false))
        assertEquals(PetState.BATTERY_LOW_WARN, engine.tick(now).state)

        var leaning: PetRenderSnapshot? = null
        repeat(1_500) {
            now += 16L
            val snap = engine.tick(now)
            assertNeverOverCamera(snap)
            if (snap.state == PetState.BATTERY_LOW && snap.appearance.pose == PetPose.LEAN_CAMERA) {
                leaning = snap
            }
        }
        val lean = leaning
        assertTrue("Pet should lean against the battery icon", lean != null)
        assertEquals(PetZone.LOOKOUT, engine.activeZone())
        assertEquals(PetDirection.RIGHT, lean!!.direction)
        assertEquals(engine.lookoutZoneBoundsX().second, lean.xPx, 1f)

        // Mentioned once: after a short lean it lives on normally, although the battery is still low.
        var warnedAgain = false
        repeat(20_000) {
            now += 16L
            val snap = engine.tick(now)
            if (snap.state == PetState.BATTERY_LOW_WARN) warnedAgain = true
            if (it > 6_000) assertTrue("still exhausted", snap.state != PetState.BATTERY_LOW)
        }
        assertFalse(warnedAgain)

        // Charging again -> back home
        engine.onTrigger(TriggerEvent.BatteryLevelChanged(percent = 9, isCharging = true))
        repeat(1_500) {
            now += 16L
            assertNeverOverCamera(engine.tick(now))
        }
        assertEquals(PetZone.HOME, engine.activeZone())
    }
}
