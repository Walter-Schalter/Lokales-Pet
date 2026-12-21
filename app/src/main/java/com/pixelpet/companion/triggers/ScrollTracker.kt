package com.pixelpet.companion.triggers

enum class ScrollCadence {
    NONE,
    STEADY_READ,
    FAST_FLING,
    LONG_SCROLL
}

data class ScrollCadenceResult(
    val longScrollTriggered: Boolean = false,
    val steadyReadTriggered: Boolean = false,
    val fastFlingTriggered: Boolean = false
)

/**
 * Tracks scroll cadence across steady reading turns, fast fling gestures, and
 * long scrolling without storing content.
 */
class ScrollTracker(
    private val longScrollMs: Long = DEFAULT_LONG_SCROLL_MS,
    private val maxPauseMs: Long = DEFAULT_MAX_PAUSE_MS,
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
    private val steadyMinGapMs: Long = DEFAULT_STEADY_MIN_GAP_MS,
    private val steadyMaxGapMs: Long = DEFAULT_STEADY_MAX_GAP_MS,
    private val steadyMinStreak: Int = DEFAULT_STEADY_MIN_STREAK,
    private val steadyCooldownMs: Long = DEFAULT_STEADY_COOLDOWN_MS,
    private val flingWindowMs: Long = DEFAULT_FLING_WINDOW_MS,
    private val flingMinEvents: Int = DEFAULT_FLING_MIN_EVENTS,
    private val flingDeltaPxThreshold: Int = DEFAULT_FLING_DELTA_PX_THRESHOLD,
    private val flingCooldownMs: Long = DEFAULT_FLING_COOLDOWN_MS
) {
    private val flingTimestampsMs = ArrayDeque<Long>()
    private var lastTriggerMs = Long.MIN_VALUE
    private var sessionStartMs = Long.MIN_VALUE
    private var lastScrollMs = Long.MIN_VALUE
    private var lastCadenceEventMs = Long.MIN_VALUE
    private var steadyStreak = 0
    private var lastSteadyTriggerMs = -steadyCooldownMs
    private var lastFlingTriggerMs = -flingCooldownMs
    private var lastFlingAcceptedMs = Long.MIN_VALUE

    /**
     * Records a scroll event and returns true only when long scrolling triggers.
     */
    fun recordScroll(uptimeMs: Long): Boolean = recordScrollCadence(uptimeMs).longScrollTriggered

    /**
     * Records a scroll impulse (with optional pixel delta) and evaluates long scrolling,
     * calm page-turning cadence, and rapid fling gestures.
     */
    fun recordScrollCadence(uptimeMs: Long, deltaPx: Int = 0): ScrollCadenceResult {
        var steadyTriggered = false
        var flingTriggered = false
        var longTriggered = false

        // 1. Evaluate calm reading cadence vs rapid fling before updating lastCadenceEventMs
        val absDelta = kotlin.math.abs(deltaPx)
        val rawGap = if (lastCadenceEventMs == Long.MIN_VALUE) -1L else (uptimeMs - lastCadenceEventMs)
        if (rawGap < 0L || rawGap > steadyMaxGapMs) {
            steadyStreak = 1
            lastCadenceEventMs = uptimeMs
        } else if (rawGap in steadyMinGapMs..steadyMaxGapMs && absDelta < flingDeltaPxThreshold) {
            steadyStreak += 1
            lastCadenceEventMs = uptimeMs
            if (steadyStreak >= steadyMinStreak && uptimeMs - lastSteadyTriggerMs >= steadyCooldownMs) {
                lastSteadyTriggerMs = uptimeMs
                steadyStreak = 0
                steadyTriggered = true
            }
        } else if (rawGap >= 35L) {
            // Fast burst interrupts calm reading cadence.
            steadyStreak = 0
            lastCadenceEventMs = uptimeMs
        }

        // 2. Fast fling detection: either large single fling delta or tight burst of quick ticks.
        if (lastFlingAcceptedMs == Long.MIN_VALUE || uptimeMs - lastFlingAcceptedMs >= DEFAULT_FLING_SPACING_MS) {
            lastFlingAcceptedMs = uptimeMs
            flingTimestampsMs.addLast(uptimeMs)
            val flingCutoff = uptimeMs - flingWindowMs
            while (flingTimestampsMs.isNotEmpty() && flingTimestampsMs.first() < flingCutoff) {
                flingTimestampsMs.removeFirst()
            }
            val burstFling = flingTimestampsMs.size >= flingMinEvents
            val highVelocityFling = absDelta >= flingDeltaPxThreshold
            if ((burstFling || highVelocityFling) && uptimeMs - lastFlingTriggerMs >= flingCooldownMs) {
                lastFlingTriggerMs = uptimeMs
                flingTimestampsMs.clear()
                flingTriggered = true
            }
        } else if (absDelta >= flingDeltaPxThreshold && uptimeMs - lastFlingTriggerMs >= flingCooldownMs) {
            lastFlingTriggerMs = uptimeMs
            flingTimestampsMs.clear()
            flingTriggered = true
        }

        // 3. Long scrolling without a real pause (rare on purpose, see DEFAULT_COOLDOWN_MS)
        if (lastScrollMs == Long.MIN_VALUE || uptimeMs - lastScrollMs > maxPauseMs) sessionStartMs = uptimeMs
        lastScrollMs = uptimeMs
        if (uptimeMs - sessionStartMs >= longScrollMs &&
            (lastTriggerMs == Long.MIN_VALUE || uptimeMs - lastTriggerMs >= cooldownMs)
        ) {
            lastTriggerMs = uptimeMs
            longTriggered = true
        }

        return ScrollCadenceResult(
            longScrollTriggered = longTriggered,
            steadyReadTriggered = steadyTriggered,
            fastFlingTriggered = flingTriggered
        )
    }

    fun reset() {
        flingTimestampsMs.clear()
        lastScrollMs = Long.MIN_VALUE
        lastCadenceEventMs = Long.MIN_VALUE
        lastFlingAcceptedMs = Long.MIN_VALUE
        steadyStreak = 0
    }

    companion object {
        /** Scrolling counts as long after 5 min in which no pause was longer than 20 s; then quiet for 45 min. */
        const val DEFAULT_LONG_SCROLL_MS = 5L * 60_000L
        const val DEFAULT_MAX_PAUSE_MS = 20_000L
        const val DEFAULT_COOLDOWN_MS = 45L * 60_000L

        const val DEFAULT_STEADY_MIN_GAP_MS = 650L
        const val DEFAULT_STEADY_MAX_GAP_MS = 3_800L
        const val DEFAULT_STEADY_MIN_STREAK = 3
        const val DEFAULT_STEADY_COOLDOWN_MS = 14_000L

        const val DEFAULT_FLING_WINDOW_MS = 460L
        const val DEFAULT_FLING_MIN_EVENTS = 4
        const val DEFAULT_FLING_DELTA_PX_THRESHOLD = 900
        const val DEFAULT_FLING_COOLDOWN_MS = 10_000L
        private const val DEFAULT_FLING_SPACING_MS = 35L
    }
}
