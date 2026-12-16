package com.pixelpet.companion.triggers

/**
 * Pure-Kotlin sliding-window scroll burst detector (JVM-testable).
 * Phase 3 spec: >= 8 scroll events inside ~4.5 seconds across any app triggers Doomscrolling reaction.
 */
class ScrollTracker(
    private val windowMs: Long = DEFAULT_WINDOW_MS,
    private val thresholdCount: Int = DEFAULT_THRESHOLD_COUNT,
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
    private val minSpacingMs: Long = DEFAULT_MIN_EVENT_SPACING_MS
) {
    private val timestamps = ArrayDeque<Long>(thresholdCount + 4)
    private var lastTriggerMs: Long = Long.MIN_VALUE / 2
    private var lastRecordedMs: Long = Long.MIN_VALUE / 2

    /**
     * Records a TYPE_VIEW_SCROLLED pulse and returns true if Doomscroll shock should trigger now.
     */
    fun recordScroll(uptimeMs: Long): Boolean {
        if (uptimeMs - lastRecordedMs < minSpacingMs) {
            return false
        }
        lastRecordedMs = uptimeMs
        timestamps.addLast(uptimeMs)

        while (timestamps.isNotEmpty() && uptimeMs - timestamps.first() > windowMs) {
            timestamps.removeFirst()
        }

        if (timestamps.size >= thresholdCount && uptimeMs - lastTriggerMs >= cooldownMs) {
            lastTriggerMs = uptimeMs
            timestamps.clear()
            return true
        }
        return false
    }

    fun recentCount(uptimeMs: Long): Int {
        while (timestamps.isNotEmpty() && uptimeMs - timestamps.first() > windowMs) {
            timestamps.removeFirst()
        }
        return timestamps.size
    }

    fun reset() {
        timestamps.clear()
        lastTriggerMs = Long.MIN_VALUE / 2
        lastRecordedMs = Long.MIN_VALUE / 2
    }

    companion object {
        const val DEFAULT_WINDOW_MS = 4_500L
        const val DEFAULT_THRESHOLD_COUNT = 8
        const val DEFAULT_COOLDOWN_MS = 15_000L
        const val DEFAULT_MIN_EVENT_SPACING_MS = 90L
    }
}
