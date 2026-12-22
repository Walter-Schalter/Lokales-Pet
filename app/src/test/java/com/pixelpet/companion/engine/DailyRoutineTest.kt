package com.pixelpet.companion.engine

import com.pixelpet.companion.behaviors.RoutineBehaviors
import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.triggers.TriggerEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/** Point 5 "Alltag lernen": learning wake-up, first app and "Handy weg" times. */
class DailyRoutineTest {

    // Monday 2026-12-07 … weekdays
    private val mon = LocalDate.of(2026, 12, 7)

    private fun clock(h: Int, m: Int) = h * 60 + m

    @Test
    fun routineDayStartsAtFourSoLateNightsBelongToTheEvening() {
        assertEquals(0, DailyRoutine.routineMinute(4, 0))
        assertEquals(1260, DailyRoutine.routineMinute(1, 0))
        assertEquals(mon, DailyRoutine.routineDay(mon.plusDays(1), 2))
        assertEquals(mon, DailyRoutine.routineDay(mon, 4))
        assertEquals(clock(1, 0), DailyRoutine.toClockMinute(1260))
    }

    @Test
    fun learnsWakeTimeAfterThreeDaysAsMedian() {
        val r = DailyRoutine()
        listOf(6 to 40, 6 to 55, 7 to 10).forEachIndexed { i, (h, m) ->
            assertTrue(r.onScreenOn(mon.plusDays(i.toLong()), h, m))
            assertFalse("only the first screen-on counts", r.onScreenOn(mon.plusDays(i.toLong()), h, m + 5))
            assertNull("not before 3 days", if (i < 2) r.learned(mon.plusDays(i + 1L), 8).wakeClockMin else null)
        }
        assertEquals(clock(6, 55), r.learned(mon.plusDays(3), 8).wakeClockMin)
        assertTrue(r.isNearUsualWake(mon.plusDays(3), 7, 30))
        assertFalse(r.isNearUsualWake(mon.plusDays(3), 9, 0))
        assertFalse("nightly glance at 3:00 is no wake-up", r.onScreenOn(mon.plusDays(4), 3, 0))
    }

    @Test
    fun learnsBedTimeAcrossMidnight() {
        val r = DailyRoutine()
        r.onScreenOff(mon, 22, 0) // earlier off, overwritten by the later one
        r.onScreenOff(mon, 23, 30)
        r.onScreenOff(mon.plusDays(2), 0, 10) // Tuesday evening, after midnight
        r.onScreenOff(mon.plusDays(2), 23, 50)
        r.onScreenOff(mon.plusDays(3), 15, 0) // afternoon: ignored
        assertEquals(clock(0, 10), r.log.days.first { it.day == mon.plusDays(1) }.lastOffMin.let { DailyRoutine.toClockMinute(it) })
        assertTrue("afternoon off creates no record", r.log.days.none { it.day == mon.plusDays(3) })
        assertEquals(clock(23, 50), r.learned(mon.plusDays(4), 12).bedClockMin)
    }

    @Test
    fun eveningYawnOncePerEveningInTheHalfHourBefore() {
        val r = DailyRoutine()
        repeat(3) { r.onScreenOff(mon.plusDays(it.toLong()), 23, 0) }
        val day = mon.plusDays(3)
        assertFalse(r.shouldYawnNow(day, 22, 0))
        assertTrue(r.shouldYawnNow(day, 22, 40))
        r.markYawned(day, 22)
        assertFalse(r.shouldYawnNow(day, 22, 50))
        assertTrue("next evening again", r.shouldYawnNow(day.plusDays(1), 22, 45))
    }

    @Test
    fun firstAppIgnoresLauncherAndIsRecognisedAsUsual() {
        val r = DailyRoutine()
        repeat(3) { i ->
            val d = mon.plusDays(i.toLong())
            r.onScreenOn(d, 7, 0)
            assertFalse(r.onAppOpened("com.sec.android.app.launcher", d, 7, 1))
            r.onAppOpened("org.telegram.messenger", d, 7, 2)
            r.onAppOpened("com.android.chrome", d, 7, 3) // not the first any more
        }
        assertEquals("org.telegram.messenger", r.learned(mon.plusDays(3), 8).firstApp)
        val d = mon.plusDays(3)
        r.onScreenOn(d, 7, 5)
        assertTrue("usual first app → wie immer", r.onAppOpened("org.telegram.messenger", d, 7, 6))
        // Outside the 30-min window after waking nothing is recorded.
        r.onScreenOn(d.plusDays(1), 7, 0)
        assertFalse(r.onAppOpened("org.telegram.messenger", d.plusDays(1), 9, 0))
        assertEquals("", r.log.days.last().firstApp)
    }

    @Test
    fun weekendDaysPreferredOnWeekendsWhenEnoughData() {
        val r = DailyRoutine()
        // Mon–Fri up at 6:30, Sat/Sun at 9:30, two weekends.
        for (i in 0 until 14) {
            val d = mon.plusDays(i.toLong())
            val weekend = d.dayOfWeek.value >= 6
            r.onScreenOn(d, if (weekend) 9 else 6, 30)
        }
        // Sunday of week 1: only one weekend day known → falls back to all days (median 6:30)
        assertEquals(clock(6, 30), r.learned(mon.plusDays(6), 8).wakeClockMin)
        // Saturday of week 3: four weekend days known → weekend habit 9:30
        assertEquals(clock(9, 30), r.learned(mon.plusDays(19), 8).wakeClockMin)
        // Monday of week 3: weekday habit 6:30
        assertEquals(clock(6, 30), r.learned(mon.plusDays(14), 8).wakeClockMin)
    }

    @Test
    fun persistsLenientlyAndKeepsThreeWeeks() {
        var raw: String? = null
        val r = DailyRoutine(save = { raw = it })
        repeat(30) { r.onScreenOn(mon.plusDays(it.toLong()), 7, 0) }
        r.onAppOpened("de.example.app", mon.plusDays(29), 7, 5)
        val back = DailyRoutine(load = { raw })
        assertEquals(DailyRoutine.KEEP_DAYS, back.log.days.size)
        assertEquals(r.log, back.log)
        assertTrue(RoutineLog.parse("junk").days.isEmpty())
        assertEquals(1, RoutineLog.parse("r1;2026-12-07,180,a.b,-1;bad;2026-13-01,1,x,1").days.size)
        assertEquals("", RoutineLog.parse("r1;2026-12-07,180,a b!,-1").days.single().firstApp)
    }

    // ---------------------------------------------------------------- engine wiring

    private val screen = PetScreenBounds(
        widthPx = 1080, heightPx = 2400, density = 3f, safeTopPx = 110, safeBottomPx = 132,
        cameraCutoutLeftPx = 500, cameraCutoutRightPx = 580, cameraCutoutBottomPx = 110, hasCameraCutout = true
    )

    private fun learnedRoutine(): DailyRoutine = DailyRoutine().apply {
        repeat(3) {
            onScreenOn(mon.plusDays(it.toLong()), 7, 0)
            onScreenOff(mon.plusDays(it.toLong()), 23, 0)
        }
    }

    private fun engine(now: LongArray, time: IntArray, routine: DailyRoutine) = PetEngine(
        clockMs = { now[0] },
        timeOfDayProvider = { time[0] to time[1] },
        dateProvider = { mon.plusDays(3) },
        director = BehaviorDirector(Random(5)),
        random = Random(5),
        routine = routine
    ).apply {
        updateScreenBounds(screen)
        updateSettings(PetSettings(sizeDp = 36))
    }

    @Test
    fun unlockAtUsualWakeTimePlaysMorningGreeting() {
        val now = longArrayOf(10_000L)
        val time = intArrayOf(7, 10)
        val e = engine(now, time, learnedRoutine())
        e.tick(now[0])
        e.onTrigger(TriggerEvent.ScreenPowerChanged(false))
        now[0] += 1_000L
        e.onTrigger(TriggerEvent.ScreenPowerChanged(true))
        e.onTrigger(TriggerEvent.UnlockPresent)
        now[0] += 16L
        assertEquals(RoutineBehaviors.MORNING_WAITING, e.tick(now[0]).activeBehaviorId)
    }

    @Test
    fun unlockFarFromUsualTimeKeepsNormalReaction() {
        val now = longArrayOf(10_000L)
        val time = intArrayOf(11, 30)
        val e = engine(now, time, learnedRoutine())
        e.onTrigger(TriggerEvent.ScreenPowerChanged(true))
        e.onTrigger(TriggerEvent.UnlockPresent)
        now[0] += 16L
        assertTrue(e.tick(now[0]).activeBehaviorId != RoutineBehaviors.MORNING_WAITING)
    }

    @Test
    fun yawnsOnceAroundUsualBedTime() {
        val now = longArrayOf(10_000L)
        val time = intArrayOf(22, 45)
        val e = engine(now, time, learnedRoutine())
        var yawns = 0
        var last: String? = null
        repeat(20_000) {
            now[0] += 50L
            val id = e.tick(now[0]).activeBehaviorId
            if (id == RoutineBehaviors.EVENING_YAWN && last != id) yawns++
            last = id
        }
        assertEquals(1, yawns)
    }

    @Test
    fun recordsNothingWhilePausedOrSwitchedOff() {
        var learning = false
        var saved: String? = null
        val r = DailyRoutine(save = { saved = it }, mayLearn = { learning })
        assertFalse(r.onScreenOn(mon, 6, 45))
        assertFalse(r.onAppOpened("com.whatsapp", mon, 6, 46))
        r.onScreenOff(mon, 23, 0)
        assertTrue(r.log.days.isEmpty())
        assertNull("nothing may reach the storage", saved)

        learning = true
        assertFalse("the real wake-up was missed, 9:30 is not it", r.onScreenOn(mon, 9, 30))
        assertTrue(r.log.days.isEmpty())
        assertTrue("next morning counts again", r.onScreenOn(mon.plusDays(1), 6, 50))
    }

    @Test
    fun forgettingClearsMemoryAndStorage() {
        var stored: String? = null
        val r = DailyRoutine(load = { stored }, save = { stored = it })
        repeat(4) { r.onScreenOn(mon.plusDays(it.toLong()), 6, 45) }
        assertEquals(clock(6, 45), r.learned(mon.plusDays(4), 8).wakeClockMin)
        r.forget(mon.plusDays(3), 8)
        assertNull(r.learned(mon.plusDays(4), 8).wakeClockMin)
        assertTrue(RoutineLog.parse(stored).days.isEmpty())
        assertFalse("8:05 is no wake-up time after forgetting", r.onScreenOn(mon.plusDays(3), 8, 5))
        r.onScreenOff(mon.plusDays(3), 23, 0)
        assertEquals("only what came after", 1, RoutineLog.parse(stored).days.size)
    }

    @Test
    fun weekdayAndWeekendCanBeAskedForSeparately() {
        val r = DailyRoutine()
        for (i in 0L..13L) r.onScreenOn(mon.plusDays(i), if (i % 7 >= 5) 9 else 6, 30)
        val today = mon.plusDays(14)
        assertEquals(clock(6, 30), r.learned(today, 8, weekend = false).wakeClockMin)
        assertEquals(clock(9, 30), r.learned(today, 8, weekend = true).wakeClockMin)
    }

    @Test
    fun forgettingReachesTheRunningEngine() {
        var stored: String? = null
        val routine = DailyRoutine(load = { stored }, save = { stored = it })
        repeat(4) { routine.onScreenOn(mon.plusDays(it.toLong()), 6, 45) }
        val engine = PetEngine(routine = routine)
        engine.forgetRoutine()
        assertTrue(routine.log.days.isEmpty())
        assertEquals("", stored)
    }
}
