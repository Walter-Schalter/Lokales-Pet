package com.pixelpet.companion.triggers

/** Kind of ongoing notification that shows a live chip at the left of the status bar. */
enum class LiveChipKind {
    TIMER,
    NAVIGATION,
    /** A media player that is really playing; only known with notification access. */
    MUSIC
}

/**
 * Estimates whether a live chip (One UI "Now bar" chip: music, call, running timer, navigation) sits
 * in the left part of the status bar, i.e. in the pet's home zone.
 *
 * Sources: music ([musicActive], from `AudioManager.isMusicActive`), call ([inCall], from the audio
 * mode) and ongoing timer/navigation notifications (package + kind only):
 * - With notification access ([setListenerChips] != null) the listener's list is exact: a chip ends
 *   the moment its notification is removed (navigation ends → pet comes back right away).
 *   Music then only counts while a player notification is playing: `isMusicActive` alone is also true for a
 *   video or sound inside any app, which shows no chip.
 * - Without it only the accessibility service's posts are known, never removals. Then only timers
 *   count ([onChipNotification]), ending with the alarm sound or after [TIMER_LIFETIME_MS];
 *   navigation is ignored, because its end could not be seen.
 *
 * [isShown] is debounced: the chip must be present [enterDelayMs] before it counts and absent
 * [leaveDelayMs] before it stops counting, so a short music pause does not make the pet pendle.
 * Without music the end is exact (call over, timer/navigation notification removed): then it stops at once.
 */
class LiveChipTracker(
    private val enterDelayMs: Long = ENTER_DELAY_MS,
    private val leaveDelayMs: Long = LEAVE_DELAY_MS
) {
    var musicActive: Boolean = false
    var inCall: Boolean = false
    /**
     * The open app is itself a video app (Instagram, TikTok, YouTube …): its sound plays in the foreground
     * and shows no chip on the left, so music does not count then.
     */
    var musicFromForegroundApp: Boolean = false

    private val musicCounts: Boolean
        get() = musicActive && !musicFromForegroundApp &&
            listenerChips?.containsValue(LiveChipKind.MUSIC) != false

    private val chips = HashMap<String, Pair<LiveChipKind, Long>>()
    private var listenerChips: Map<String, LiveChipKind>? = null
    private var shown = false
    private var rawChangedAtMs = -1L
    private var lastRaw = false
    /** Music played while the chip was shown: only then is the leave debounced (track changes, short pauses). */
    private var musicInvolved = false

    /** Fallback without notification access: posts seen by the accessibility service. */
    fun onChipNotification(packageName: String, kind: LiveChipKind, nowMs: Long) {
        if (packageName.isBlank() || kind != LiveChipKind.TIMER) return
        chips[packageName] = kind to nowMs
    }

    /** Exact chip notifications from the notification listener; null = no notification access. */
    fun setListenerChips(current: Map<String, LiveChipKind>?) {
        listenerChips = current
    }

    /** An alarm or timer sound stopped: a rung-out timer chip disappears with it. */
    fun onAlarmEnded() {
        chips.entries.removeAll { it.value.first == LiveChipKind.TIMER }
    }

    fun clear() {
        chips.clear()
        musicActive = false
        inCall = false
        shown = false
        lastRaw = false
        rawChangedAtMs = -1L
        musicInvolved = false
    }

    fun hasChipNotification(nowMs: Long): Boolean {
        listenerChips?.let { chips -> return chips.values.any { it != LiveChipKind.MUSIC } }
        chips.entries.removeAll { (_, v) -> nowMs - v.second >= TIMER_LIFETIME_MS }
        return chips.isNotEmpty()
    }

    /** Undebounced: is any chip source active right now? */
    fun isRawActive(nowMs: Long): Boolean = musicCounts || inCall || hasChipNotification(nowMs)

    /** Debounced chip visibility; call it regularly (every tick). */
    fun isShown(nowMs: Long): Boolean {
        val raw = isRawActive(nowMs)
        if (raw != lastRaw || rawChangedAtMs < 0L) {
            lastRaw = raw
            rawChangedAtMs = nowMs
        }
        if (musicCounts) musicInvolved = true
        if (raw != shown) {
            val needed = when {
                raw -> enterDelayMs
                musicInvolved -> leaveDelayMs
                else -> 0L
            }
            if (nowMs - rawChangedAtMs >= needed) shown = raw
        }
        if (!shown && !raw) musicInvolved = false
        return shown
    }

    companion object {
        const val ENTER_DELAY_MS = 3_000L
        const val LEAVE_DELAY_MS = 8_000L
        const val TIMER_LIFETIME_MS = 60L * 60_000L

        private val TIMER_PACKAGES = setOf(
            "com.sec.android.app.clockpackage",
            "com.google.android.deskclock",
            "com.android.deskclock"
        )

        private val NAVIGATION_PACKAGES = setOf(
            "com.google.android.apps.maps",
            "com.waze",
            "com.here.app.maps",
            "net.osmand",
            "net.osmand.plus",
            "com.sygic.aura",
            "com.tomtom.gplay.navapp",
            "de.komoot.android",
            "app.organicmaps",
            "de.hafas.android.db"
        )

        /**
         * Only ongoing notifications can be live chips. Uses the notification's category and the
         * package name, never its text.
         */
        fun classify(packageName: String, category: String?, ongoing: Boolean): LiveChipKind? {
            if (!ongoing) return null
            return when {
                category == "navigation" -> LiveChipKind.NAVIGATION
                category == "stopwatch" -> LiveChipKind.TIMER
                packageName in NAVIGATION_PACKAGES -> LiveChipKind.NAVIGATION
                packageName in TIMER_PACKAGES -> LiveChipKind.TIMER
                else -> null
            }
        }
    }
}
