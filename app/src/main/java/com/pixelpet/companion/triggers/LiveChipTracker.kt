package com.pixelpet.companion.triggers

/** Kind of ongoing notification that shows a live chip at the left of the status bar. */
enum class LiveChipKind {
    TIMER,
    NAVIGATION
}

/**
 * Estimates whether a live chip (One UI "Now bar" chip: music, call, running timer, navigation) sits
 * in the left part of the status bar, i.e. in the pet's home zone.
 *
 * Sources: music ([musicActive], from `AudioManager.isMusicActive`), call ([inCall], from the audio
 * mode) and ongoing timer/navigation notifications ([onChipNotification], package + kind only).
 * The accessibility service sees notifications being posted but never removed, so a notification
 * chip counts until its lifetime runs out; a timer chip also ends when an alarm/timer sound stops.
 *
 * [isShown] is debounced: the chip must be present [enterDelayMs] before it counts and absent
 * [leaveDelayMs] before it stops counting, so a short music pause does not make the pet pendle.
 */
class LiveChipTracker(
    private val enterDelayMs: Long = ENTER_DELAY_MS,
    private val leaveDelayMs: Long = LEAVE_DELAY_MS
) {
    var musicActive: Boolean = false
    var inCall: Boolean = false

    private val chips = HashMap<String, Pair<LiveChipKind, Long>>()
    private var shown = false
    private var rawChangedAtMs = -1L
    private var lastRaw = false

    fun onChipNotification(packageName: String, kind: LiveChipKind, nowMs: Long) {
        if (packageName.isBlank()) return
        chips[packageName] = kind to nowMs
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
    }

    fun hasChipNotification(nowMs: Long): Boolean {
        chips.entries.removeAll { (_, v) -> nowMs - v.second >= lifetimeFor(v.first) }
        return chips.isNotEmpty()
    }

    /** Undebounced: is any chip source active right now? */
    fun isRawActive(nowMs: Long): Boolean = musicActive || inCall || hasChipNotification(nowMs)

    /** Debounced chip visibility; call it regularly (every tick). */
    fun isShown(nowMs: Long): Boolean {
        val raw = isRawActive(nowMs)
        if (raw != lastRaw || rawChangedAtMs < 0L) {
            lastRaw = raw
            rawChangedAtMs = nowMs
        }
        if (raw != shown) {
            val needed = if (raw) enterDelayMs else leaveDelayMs
            if (nowMs - rawChangedAtMs >= needed) shown = raw
        }
        return shown
    }

    companion object {
        const val ENTER_DELAY_MS = 3_000L
        const val LEAVE_DELAY_MS = 8_000L
        const val TIMER_LIFETIME_MS = 60L * 60_000L
        const val NAVIGATION_LIFETIME_MS = 30L * 60_000L

        private fun lifetimeFor(kind: LiveChipKind): Long = when (kind) {
            LiveChipKind.TIMER -> TIMER_LIFETIME_MS
            LiveChipKind.NAVIGATION -> NAVIGATION_LIFETIME_MS
        }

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
