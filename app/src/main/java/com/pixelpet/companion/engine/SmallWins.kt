package com.pixelpet.companion.engine

/** Point 6 "Kleine Erfolge mitfeiern": what the pet cheers about. No points, no counters, nothing stored. */
enum class SmallWin {
    /** The morning alarm was switched off right away and no snooze alarm followed. */
    ALARM_UP_RIGHT_AWAY,
    /** After a long scroll session the phone was put away for a while. */
    BREAK_AFTER_LONG_SCROLL
}

/**
 * Pure Kotlin, all times are wall-clock (epoch) ms so deep sleep with the screen off is counted.
 *
 * - Alarm: alert window shown → dismissed within [QUICK_DISMISS_MS]. Accessibility cannot tell "aus" from
 *   "schlummern", so the win only counts once [SNOOZE_GRACE_MS] pass without another alert; it is then
 *   offered by [poll] for [WIN_OFFER_MS]. At most once per day.
 * - Scrolling: scroll impulses with gaps below [SCROLL_GAP_MS] form a session; one of at least
 *   [LONG_SCROLL_MS] that ends with the screen going off (≤ [PUT_AWAY_AFTER_SCROLL_MS] after the last scroll)
 *   is a win when the screen comes back after at least [MIN_BREAK_MS]. At most every [SCROLL_WIN_COOLDOWN_MS].
 */
class SmallWinTracker {

    private var alarmShownAtMs = 0L
    private var alarmCandidateAtMs = 0L
    private var lastAlarmWinDay = -1L

    private var scrollStartMs = 0L
    private var lastScrollMs = 0L
    private var putAwayAtMs = 0L
    private var lastScrollWinMs = Long.MIN_VALUE / 2
    private var pendingBreakWinUntilMs = 0L

    fun onAlarmShown(nowMs: Long) {
        alarmShownAtMs = nowMs
        alarmCandidateAtMs = 0L // a new alert within the grace time = snoozed
    }

    /** [morning] = the dismissal happened in the morning window (the engine knows the local time). */
    fun onAlarmDismissed(nowMs: Long, morning: Boolean) {
        val shown = alarmShownAtMs
        alarmShownAtMs = 0L
        if (!morning || shown == 0L || nowMs - shown !in 0..QUICK_DISMISS_MS) return
        if (lastAlarmWinDay == dayOf(nowMs)) return
        alarmCandidateAtMs = nowMs
    }

    fun onScroll(nowMs: Long) {
        if (scrollStartMs == 0L || nowMs - lastScrollMs > SCROLL_GAP_MS) scrollStartMs = nowMs
        lastScrollMs = nowMs
    }

    fun onScreenOff(nowMs: Long) {
        val longSession = scrollStartMs != 0L && lastScrollMs - scrollStartMs >= LONG_SCROLL_MS
        putAwayAtMs = if (longSession && nowMs - lastScrollMs <= PUT_AWAY_AFTER_SCROLL_MS) nowMs else 0L
        scrollStartMs = 0L
    }

    fun onScreenOn(nowMs: Long) {
        val away = putAwayAtMs
        putAwayAtMs = 0L
        if (away == 0L || nowMs - away < MIN_BREAK_MS) return
        if (nowMs - lastScrollWinMs < SCROLL_WIN_COOLDOWN_MS) return
        pendingBreakWinUntilMs = nowMs + WIN_OFFER_MS
    }

    /** Break win, asked at the unlock after the screen came back (consumed either way). */
    fun takeBreakWin(nowMs: Long): SmallWin? {
        if (pendingBreakWinUntilMs == 0L) return null
        val valid = nowMs <= pendingBreakWinUntilMs
        pendingBreakWinUntilMs = 0L
        if (!valid) return null
        lastScrollWinMs = nowMs
        return SmallWin.BREAK_AFTER_LONG_SCROLL
    }

    /** Alarm win, polled while idle: due once the snooze grace time passed without a new alert. */
    fun pollAlarmWin(nowMs: Long): SmallWin? {
        val candidate = alarmCandidateAtMs
        if (candidate == 0L || nowMs - candidate < SNOOZE_GRACE_MS) return null
        alarmCandidateAtMs = 0L
        if (nowMs - candidate > SNOOZE_GRACE_MS + WIN_OFFER_MS) return null
        lastAlarmWinDay = dayOf(candidate)
        return SmallWin.ALARM_UP_RIGHT_AWAY
    }

    private fun dayOf(epochMs: Long) = epochMs / DAY_MS

    companion object {
        private const val MIN = 60_000L
        private const val DAY_MS = 24 * 60 * MIN
        const val QUICK_DISMISS_MS = 30_000L
        const val SNOOZE_GRACE_MS = 12 * MIN
        const val WIN_OFFER_MS = 60 * MIN
        const val SCROLL_GAP_MS = 90_000L
        const val LONG_SCROLL_MS = 20 * MIN
        const val PUT_AWAY_AFTER_SCROLL_MS = 2 * MIN
        const val MIN_BREAK_MS = 5 * MIN
        const val SCROLL_WIN_COOLDOWN_MS = 3 * 60 * MIN
    }
}
