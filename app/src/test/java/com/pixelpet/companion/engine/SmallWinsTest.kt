package com.pixelpet.companion.engine

import com.pixelpet.companion.behaviors.SmallWinBehaviors
import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.triggers.TriggerEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/** Point 6 "Kleine Erfolge mitfeiern". */
class SmallWinsTest {

    private val min = 60_000L
    private val t0 = 1_800_000_000_000L

    @Test
    fun quickAlarmDismissCountsOnlyWithoutSnooze() {
        val w = SmallWinTracker()
        w.onAlarmShown(t0)
        w.onAlarmDismissed(t0 + 8_000L, morning = true)
        assertNull("not before the snooze grace time", w.pollAlarmWin(t0 + 5 * min))
        assertEquals(SmallWin.ALARM_UP_RIGHT_AWAY, w.pollAlarmWin(t0 + 13 * min))
        assertNull("consumed", w.pollAlarmWin(t0 + 14 * min))

        // Same day again: no second celebration.
        w.onAlarmShown(t0 + 30 * min)
        w.onAlarmDismissed(t0 + 30 * min + 5_000L, morning = true)
        assertNull(w.pollAlarmWin(t0 + 50 * min))
    }

    @Test
    fun snoozeSlowDismissOrEveningGiveNoWin() {
        val snooze = SmallWinTracker()
        snooze.onAlarmShown(t0)
        snooze.onAlarmDismissed(t0 + 5_000L, morning = true)
        snooze.onAlarmShown(t0 + 9 * min) // snooze alarm rings again
        assertNull(snooze.pollAlarmWin(t0 + 20 * min))

        val slow = SmallWinTracker()
        slow.onAlarmShown(t0)
        slow.onAlarmDismissed(t0 + 2 * min, morning = true)
        assertNull(slow.pollAlarmWin(t0 + 20 * min))

        val evening = SmallWinTracker()
        evening.onAlarmShown(t0)
        evening.onAlarmDismissed(t0 + 5_000L, morning = false)
        assertNull(evening.pollAlarmWin(t0 + 20 * min))

        val stale = SmallWinTracker()
        stale.onAlarmShown(t0)
        stale.onAlarmDismissed(t0 + 5_000L, morning = true)
        assertNull("phone stayed off for hours: too late to cheer", stale.pollAlarmWin(t0 + 5 * 60 * min))
    }

    private fun scroll(w: SmallWinTracker, from: Long, minutes: Int) {
        var t = from
        while (t <= from + minutes * min) {
            w.onScroll(t); t += 30_000L
        }
    }

    @Test
    fun breakAfterLongScrollIsCelebratedOnReturn() {
        val w = SmallWinTracker()
        scroll(w, t0, 25)
        w.onScreenOff(t0 + 25 * min + 30_000L)
        w.onScreenOn(t0 + 40 * min)
        assertEquals(SmallWin.BREAK_AFTER_LONG_SCROLL, w.takeBreakWin(t0 + 40 * min + 2_000L))
        assertNull(w.takeBreakWin(t0 + 40 * min + 3_000L))

        // Cooldown: another long session within 3 h is not celebrated again.
        scroll(w, t0 + 41 * min, 25)
        w.onScreenOff(t0 + 66 * min + 30_000L)
        w.onScreenOn(t0 + 80 * min)
        assertNull(w.takeBreakWin(t0 + 80 * min))
    }

    @Test
    fun shortSessionsShortBreaksAndLaterScreenOffDoNotCount() {
        val short = SmallWinTracker()
        scroll(short, t0, 10)
        short.onScreenOff(t0 + 10 * min + 30_000L)
        short.onScreenOn(t0 + 30 * min)
        assertNull(short.takeBreakWin(t0 + 30 * min))

        val glance = SmallWinTracker()
        scroll(glance, t0, 25)
        glance.onScreenOff(t0 + 25 * min + 30_000L)
        glance.onScreenOn(t0 + 27 * min) // only 2 min away
        assertNull(glance.takeBreakWin(t0 + 27 * min))

        val gap = SmallWinTracker()
        scroll(gap, t0, 25)
        gap.onScreenOff(t0 + 40 * min) // stopped scrolling long before turning the screen off
        gap.onScreenOn(t0 + 60 * min)
        assertNull(gap.takeBreakWin(t0 + 60 * min))
    }

    // ---------------------------------------------------------------- engine wiring

    private val screen = PetScreenBounds(
        widthPx = 1080, heightPx = 2400, density = 3f, safeTopPx = 110, safeBottomPx = 132,
        cameraCutoutLeftPx = 500, cameraCutoutRightPx = 580, cameraCutoutBottomPx = 110, hasCameraCutout = true
    )

    private fun engine(now: LongArray, time: Pair<Int, Int>) = PetEngine(
        clockMs = { now[0] },
        timeOfDayProvider = { time },
        dateProvider = { LocalDate.of(2026, 12, 10) },
        director = BehaviorDirector(Random(5)),
        random = Random(5),
        epochClockMs = { t0 + now[0] }
    ).apply {
        updateScreenBounds(screen)
        updateSettings(PetSettings(sizeDp = 36))
    }

    @Test
    fun engineCheersAfterAlarmSwitchedOffRightAway() {
        val now = longArrayOf(10_000L)
        val e = engine(now, 7 to 0)
        e.onTrigger(TriggerEvent.AlarmAlertShown)
        now[0] += 6_000L
        e.onTrigger(TriggerEvent.MorningAlarmDismissed)
        var seen = false
        while (now[0] < 20 * min && !seen) {
            now[0] += 200L
            if (now[0] % 20_000L == 0L) e.onTrigger(TriggerEvent.TypingImpulse) // user is up and using the phone
            seen = e.tick(now[0]).activeBehaviorId == SmallWinBehaviors.ALARM_UP
        }
        assertTrue("alarm win celebrated after the snooze grace time", seen)
        assertTrue(now[0] >= SmallWinTracker.SNOOZE_GRACE_MS)
    }

    @Test
    fun alarmWinIsCaughtUpAtTheNextUnlock() {
        val now = longArrayOf(10_000L)
        val e = engine(now, 7 to 0)
        e.onTrigger(TriggerEvent.AlarmAlertShown)
        now[0] += 6_000L
        e.onTrigger(TriggerEvent.MorningAlarmDismissed)
        e.onTrigger(TriggerEvent.ScreenPowerChanged(false))
        now[0] += 14 * min
        e.onTrigger(TriggerEvent.ScreenPowerChanged(true))
        e.onTrigger(TriggerEvent.UnlockPresent)
        now[0] += 16L
        assertEquals(SmallWinBehaviors.ALARM_UP, e.tick(now[0]).activeBehaviorId)
    }

    @Test
    fun engineCheersOnUnlockAfterBreakFromLongScroll() {
        val now = longArrayOf(10_000L)
        val e = engine(now, 15 to 0)
        repeat(50) { now[0] += 30_000L; e.onTrigger(TriggerEvent.ScrollActivity); e.tick(now[0]) }
        e.onTrigger(TriggerEvent.ScreenPowerChanged(false))
        now[0] += 15 * min
        e.onTrigger(TriggerEvent.ScreenPowerChanged(true))
        e.onTrigger(TriggerEvent.UnlockPresent)
        now[0] += 16L
        assertEquals(SmallWinBehaviors.BREAK_TAKEN, e.tick(now[0]).activeBehaviorId)
    }
}
