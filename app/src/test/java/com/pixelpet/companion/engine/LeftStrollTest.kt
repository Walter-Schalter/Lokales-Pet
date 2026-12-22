package com.pixelpet.companion.engine

import com.pixelpet.companion.behaviors.ZoneBehaviors
import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.triggers.TriggerEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.math.abs
import kotlin.random.Random

/** Audit 10: calm strolls to the far left end of the home zone. */
class LeftStrollTest {

    private val screen = PetScreenBounds(
        widthPx = 1080, heightPx = 2400, density = 3f, safeTopPx = 110, safeBottomPx = 132,
        cameraCutoutLeftPx = 500, cameraCutoutRightPx = 580, cameraCutoutBottomPx = 110, hasCameraCutout = true
    )

    private fun newEngine(clock: () -> Long, start: Float = 0.05f, seed: Int = 7): PetEngine {
        val engine = PetEngine(
            clockMs = clock,
            timeOfDayProvider = { 15 to 30 },
            dateProvider = { LocalDate.of(2026, 5, 12) },
            director = BehaviorDirector(Random(seed)),
            random = Random(seed)
        )
        engine.updateScreenBounds(screen)
        engine.updateSettings(PetSettings(sizeDp = 36, leftZoneStartPercent = start))
        return engine
    }

    /** Arrived and resting (the walk there already carries the id). */
    private fun PetRenderSnapshot.resting() =
        activeBehaviorId == ZoneBehaviors.LEFT_END_REST && state == PetState.MICRO_ACTIVITY

    @Test
    fun strollIsSlowAndEndsWithARestAtTheLeftEnd() {
        var now = 60_000L
        val engine = newEngine({ now })
        repeat(60) { now += 16L; engine.tick(now) }
        engine.executeQuickCommand(PetQuickCommand.TestLeftStroll)
        var snap = engine.tick(now)
        val from = snap.xPx
        val left = engine.homeZoneBoundsX().first
        assertTrue("starts away from the left end", from - left > 200f)
        val startedAt = now
        while (!snap.resting() && now - startedAt < 20_000L) {
            val before = snap.xPx
            now += 16L
            snap = engine.tick(now)
            assertTrue("no rushing", abs(snap.xPx - before) <= 50f * screen.density * 0.016f + 1f)
        }
        assertTrue("arrives", snap.resting())
        assertEquals(left, snap.xPx, 1f)
        assertTrue("takes its time", now - startedAt >= 1_500L)
        val restStart = now
        while (snap.resting()) {
            now += 100L
            snap = engine.tick(now)
            assertEquals("stays there", left, snap.xPx, 1f)
        }
        assertTrue("rests a while", now - restStart in 6_000L..12_000L)
    }

    private fun strolls(minutes: Int, busyUser: Boolean): List<Long> {
        var now = 60_000L
        val engine = newEngine({ now })
        val starts = mutableListOf<Long>()
        var lastSeen = Long.MIN_VALUE / 2
        val end = now + minutes * 60_000L
        while (now < end) {
            now += 100L
            // The quiet user touches the phone once a minute, so the pet does not nap; the busy one scrolls all the time.
            if (now % (if (busyUser) 2_000L else 60_000L) == 0L) engine.onTrigger(TriggerEvent.ScrollActivity)
            val id = engine.tick(now).activeBehaviorId
            if (id == ZoneBehaviors.LEFT_END_REST) {
                // A short reaction in between (a scroll wobble) does not make it a second stroll.
                if (now - lastSeen > 15_000L) starts += now
                lastSeen = now
            }
        }
        return starts
    }

    @Test
    fun happensEveryFewMinutesButNeverInAHurry() {
        val starts = strolls(minutes = 40, busyUser = false)
        assertTrue("often enough: ${starts.size}", starts.size in 5..16)
        starts.zipWithNext { a, b -> assertTrue("gap ${b - a}", b - a >= PetEngine.LEFT_STROLL_MIN_GAP_MS - 5_000L) }
    }

    @Test
    fun watchesTheBusyUserInstead() {
        assertEquals(emptyList<Long>(), strolls(minutes = 15, busyUser = true))
    }
}
