package com.pixelpet.companion.engine

import com.pixelpet.companion.state.PetSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/** Roadmap point 3: tunnel, door, under, jump (+ extras), always cut off at the calibrated camera. */
class ZoneCrossingTest {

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

    private class Seen {
        var crossingFrames = 0
        var maxOverlapIntoHole = 0f
        var door = false
        var leftOpenAtFrame = -1
        var rightOpenAtFrame = -1
        var eyes = false
        var ladybug = false
        var zzz = false
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        var poses = HashSet<PetPose>()
    }

    private fun engine(clock: () -> Long, settings: PetSettings = PetSettings(sizeDp = 36)): PetEngine {
        val e = PetEngine(
            clockMs = clock,
            timeOfDayProvider = { 15 to 30 },
            dateProvider = { LocalDate.of(2026, 5, 12) },
            director = BehaviorDirector(Random(11)),
            random = Random(11)
        )
        e.updateScreenBounds(raw)
        e.updateSettings(settings)
        return e
    }

    private fun playOnce(
        e: PetEngine,
        now: LongArray,
        plan: ZoneCrossingPlan,
        holeL: Float = 500f,
        holeR: Float = 580f
    ): Seen {
        val seen = Seen()
        val startZone = e.activeZone()
        e.executeQuickCommand(PetQuickCommand.TestZoneCrossing(plan))
        assertTrue("crossing started for $plan", e.isZoneCrossingActive())
        var guard = 0
        while (e.isZoneCrossingActive() && guard < 3_000) {
            now[0] += 16L
            val snap = e.tick(now[0])
            CameraSafety.assertOffHole(snap, holeLeft = holeL, holeRight = holeR)
            if (snap.state == PetState.ZONE_CROSSING) {
                seen.crossingFrames++
                val overlap = minOf(snap.xPx + 108f, holeR) - maxOf(snap.xPx, holeL)
                seen.maxOverlapIntoHole = maxOf(seen.maxOverlapIntoHole, overlap)
                snap.zoneOverlay.door?.let { d ->
                    seen.door = true
                    if (d.leftOpenness >= 0.99f && seen.leftOpenAtFrame < 0) seen.leftOpenAtFrame = seen.crossingFrames
                    if (d.rightOpenness >= 0.99f && seen.rightOpenAtFrame < 0) seen.rightOpenAtFrame = seen.crossingFrames
                }
                if (snap.zoneOverlay.glowEyes != null) seen.eyes = true
                if (snap.zoneOverlay.ladybug != null) seen.ladybug = true
                if (snap.appearance.emote == PetEmote.ZZZ) seen.zzz = true
                seen.minY = minOf(seen.minY, snap.yPx)
                seen.maxY = maxOf(seen.maxY, snap.yPx)
                seen.poses += snap.appearance.pose
            }
            guard++
        }
        assertFalse("crossing finished for $plan", e.isZoneCrossingActive())
        assertTrue("changed sides with $plan", e.activeZone() != startZone)
        // Let it settle a moment beside the camera on the new side.
        repeat(20) {
            now[0] += 16L
            CameraSafety.assertOffHole(e.tick(now[0]), holeLeft = holeL, holeRight = holeR)
        }
        return seen
    }

    @Test
    fun everyTestPlanCrossesBothWaysWithoutDrawingOverTheHole() {
        ZoneCrossingPlan.TEST_PLANS.forEach { (label, plan) ->
            val now = longArrayOf(60_000L)
            val e = engine({ now[0] })
            assertEquals(PetZone.HOME, e.activeZone())
            val there = playOnce(e, now, plan)
            val back = playOnce(e, now, plan)
            assertEquals("$label: back home", PetZone.HOME, e.activeZone())
            if (plan.variant != ZoneCrossingVariant.PORTAL) {
                assertTrue("$label: uses the crossing animator", there.crossingFrames > 20 && back.crossingFrames > 20)
            }
        }
    }

    @Test
    fun tunnelGoesIntoTheHoleCutOffAndShowsGlowingEyes() {
        val now = longArrayOf(60_000L)
        val e = engine({ now[0] })
        val seen = playOnce(e, now, ZoneCrossingPlan(ZoneCrossingVariant.TUNNEL))
        assertTrue("pet moves into the hole area (then clipped)", seen.maxOverlapIntoHole > 40f)
        assertTrue("glowing eyes in the middle", seen.eyes)
    }

    @Test
    fun doorOpensBothLeavesEntrySideFirstInBothDirections() {
        val now = longArrayOf(60_000L)
        val e = engine({ now[0] })
        val startedLeft = e.activeZone() == PetZone.HOME
        val first = playOnce(e, now, ZoneCrossingPlan(ZoneCrossingVariant.DOOR))
        val second = playOnce(e, now, ZoneCrossingPlan(ZoneCrossingVariant.DOOR))
        for ((seen, fromLeft) in listOf(first to startedLeft, second to !startedLeft)) {
            assertTrue("left leaf opens", seen.leftOpenAtFrame >= 0)
            assertTrue("right leaf opens", seen.rightOpenAtFrame >= 0)
            if (fromLeft) assertTrue("entry (left) first", seen.leftOpenAtFrame < seen.rightOpenAtFrame)
            else assertTrue("entry (right) first", seen.rightOpenAtFrame < seen.leftOpenAtFrame)
        }
    }

    @Test
    fun doorUnderJumpAndExtrasShowTheirParts() {
        val now = longArrayOf(60_000L)
        val e = engine({ now[0] })
        assertTrue(playOnce(e, now, ZoneCrossingPlan(ZoneCrossingVariant.DOOR)).door)

        val under = playOnce(e, now, ZoneCrossingPlan(ZoneCrossingVariant.UNDER))
        assertTrue("crawls flat", PetPose.LYING_BELLY in under.poses && PetPose.LYING_BELLY_KICK in under.poses)
        assertTrue("goes down under the hole", under.maxY > under.minY + 30f)

        val jump = playOnce(e, now, ZoneCrossingPlan(ZoneCrossingVariant.JUMP))
        assertTrue("jumps up", jump.minY < jump.maxY - 20f)

        val sleepy = playOnce(e, now, ZoneCrossingPlan(ZoneCrossingVariant.JUMP, sleepyShortJump = true))
        assertTrue("sleepy first jump", sleepy.zzz)
        assertTrue("sleepy run takes longer", sleepy.crossingFrames > jump.crossingFrames + 60)

        assertTrue(playOnce(e, now, ZoneCrossingPlan(ZoneCrossingVariant.TUNNEL, ladybugFirst = true)).ladybug)
        val hesitant = playOnce(e, now, ZoneCrossingPlan(ZoneCrossingVariant.TUNNEL, hesitate = true))
        assertTrue(PetPose.PEEK_PORTAL in hesitant.poses)
    }

    @Test
    fun clipFollowsTheCalibratedCameraEdges() {
        val now = longArrayOf(60_000L)
        var s = PetSettings(sizeDp = 36)
        s = ZoneCalibration.withValue(s, raw, CalibrationLine.CAMERA_LEFT, 470)
        s = ZoneCalibration.withValue(s, raw, CalibrationLine.CAMERA_RIGHT, 610)
        val e = engine({ now[0] }, s)
        listOf(ZoneCrossingVariant.TUNNEL, ZoneCrossingVariant.DOOR, ZoneCrossingVariant.UNDER, ZoneCrossingVariant.JUMP)
            .forEach { v -> playOnce(e, now, ZoneCrossingPlan(v), holeL = 470f, holeR = 610f) }
    }

    @Test
    fun animatorHidesThePetCompletelyInsideTheTunnel() {
        val g = CrossingGeometry(
            fromX = 380f, toX = 592f, anchorY = 8f, floorY = 116f,
            holeLeft = 500f, holeRight = 580f, holeBottom = 110f, petSize = 108f, density = 3f
        )
        val anim = ZoneCrossingAnimator(ZoneCrossingPlan(ZoneCrossingVariant.TUNNEL), g, 0L)
        var fullyHidden = 0
        var t = 0L
        while (t <= anim.totalMs) {
            val f = anim.frame(t)
            val hiddenAll = f.clip.leftPx <= f.x && f.clip.rightPx >= f.x + 108f && f.clip.bottomPx >= f.y + 108f
            if (hiddenAll) fullyHidden++
            t += 16L
        }
        assertTrue("some frames show only the eyes", fullyHidden > 30)
        assertEquals(592f, anim.frame(anim.totalMs).x, 0.01f)
        assertTrue(anim.takeDustCues(anim.totalMs).isNotEmpty())
        assertTrue("each dust cue only once", anim.takeDustCues(anim.totalMs).isEmpty())
    }

    @Test
    fun plannerWeightsTunnelNightDoorRainAndMorning() {
        fun share(hour: Int, weather: WeatherCondition, v: ZoneCrossingVariant): Float {
            val r = Random(42)
            return (1..4_000).count { ZoneCrossingPlanner.pick(r, hour, weather).variant == v } / 4_000f
        }
        val dayTunnel = share(15, WeatherCondition.NEUTRAL, ZoneCrossingVariant.TUNNEL)
        assertTrue("tunnel is the main variant", dayTunnel > share(15, WeatherCondition.NEUTRAL, ZoneCrossingVariant.DOOR))
        assertTrue("nights prefer the door", share(23, WeatherCondition.NEUTRAL, ZoneCrossingVariant.DOOR) >
            share(15, WeatherCondition.NEUTRAL, ZoneCrossingVariant.DOOR) * 1.8f)
        assertTrue("rain prefers the tunnel", share(15, WeatherCondition.RAIN, ZoneCrossingVariant.TUNNEL) > dayTunnel * 1.2f)

        val r = Random(5)
        val morningJumps = (1..4_000).map { ZoneCrossingPlanner.pick(r, 7, WeatherCondition.NEUTRAL) }
            .filter { it.variant == ZoneCrossingVariant.JUMP }
        assertTrue(morningJumps.count { it.sleepyShortJump } > morningJumps.size / 3)
        val r2 = Random(5)
        assertTrue((1..4_000).map { ZoneCrossingPlanner.pick(r2, 15, WeatherCondition.NEUTRAL) }.none { it.sleepyShortJump })
        val r3 = Random(9)
        val ladybugs = (1..4_000).count { ZoneCrossingPlanner.pick(r3, 15, WeatherCondition.NEUTRAL).ladybugFirst }
        assertTrue("ladybug is rare", ladybugs in 40..300)
    }
}
