package com.pixelpet.companion.engine

import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.triggers.TriggerEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/** Audit point 1: by day it stays awake while the phone is only read, and naps are short. */
class DaySleepTest {

    private val screen = PetScreenBounds(
        widthPx = 1080, heightPx = 2400, density = 3f, safeTopPx = 110, safeBottomPx = 132,
        cameraCutoutLeftPx = 500, cameraCutoutRightPx = 580, cameraCutoutBottomPx = 110, hasCameraCutout = true
    )
    private val now = longArrayOf(60_000L)

    private fun newEngine(hour: Int): PetEngine {
        val engine = PetEngine(
            clockMs = { now[0] },
            timeOfDayProvider = { hour to 10 },
            dateProvider = { LocalDate.of(2026, 5, 12) },
            director = BehaviorDirector(Random(5)),
            random = Random(5)
        )
        engine.updateScreenBounds(screen)
        engine.updateSettings(PetSettings(sizeDp = 36))
        return engine
    }

    /** Ticks for [ms] and returns when (relative to the start) the pet was asleep. */
    private fun asleepAt(engine: PetEngine, ms: Long, asleep: PetState = PetState.SLEEPING): List<Long> {
        val start = now[0]
        val times = mutableListOf<Long>()
        while (now[0] < start + ms) {
            now[0] += 50L
            if (engine.tick(now[0]).state == asleep) times += now[0] - start
        }
        return times
    }

    @Test
    fun byDayItNapsAfterTenUnusedMinutesForAtMostTenMinutes() {
        val engine = newEngine(15)
        val naps = asleepAt(engine, 32 * 60_000L)
        assertTrue("slept at all", naps.isNotEmpty())
        assertTrue("too early: ${naps.first()}", naps.first() >= 10 * 60_000L)
        assertTrue("too late: ${naps.first()}", naps.first() <= 12 * 60_000L)
        val firstNap = naps.takeWhile { it < naps.first() + 10 * 60_000L }
        assertTrue("nap too long", firstNap.last() - firstNap.first() <= 10 * 60_000L)
        // Awake for another ten minutes afterwards.
        val nextNap = naps.firstOrNull { it > firstNap.last() + 1_000L }
        assertTrue("next nap at $nextNap", nextNap == null || nextNap - firstNap.last() >= 9 * 60_000L)
    }

    @Test
    fun usingThePhoneKeepsItAwakeByDay() {
        val engine = newEngine(15)
        repeat(4) {
            engine.onTrigger(TriggerEvent.ScrollActivity)
            assertTrue(asleepAt(engine, 6 * 60_000L).isEmpty())
        }
    }

    @Test
    fun aRequestedNapEndsByItselfByDay() {
        val engine = newEngine(15)
        engine.executeQuickCommand(PetQuickCommand.ToggleNap)
        assertTrue(asleepAt(engine, 9 * 60_000L, PetState.NAP_SLEEPING).isNotEmpty())
        val delay = engine.recommendedWakeDelayMs(now[0])
        assertTrue("wakes by timer: $delay", delay != null && delay <= 61_000L)
        asleepAt(engine, 2 * 60_000L)
        assertFalse(engine.currentSnapshot(now[0]).isNapMode)
    }

    @Test
    fun atNightItSleepsSoonAndStaysAsleep() {
        val engine = newEngine(0)
        val naps = asleepAt(engine, 15 * 60_000L)
        assertTrue("asleep at ${naps.firstOrNull()}", naps.first() < 3 * 60_000L)
        assertEquals(PetState.SLEEPING, engine.currentSnapshot(now[0]).state)
    }
}
