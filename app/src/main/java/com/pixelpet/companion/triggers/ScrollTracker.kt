package com.pixelpet.companion.triggers

enum class ScrollCadence {
    NONE,
    STEADY_READ,
    FAST_FLING,
    DOOMSCROLL
}

data class ScrollCadenceResult(
    val doomscrollTriggered: Boolean = false,
    val steadyReadTriggered: Boolean = false,
    val fastFlingTriggered: Boolean = false
)

/**
 * Tracks scroll cadence across steady reading turns, fast fling gestures, and
 * sustained doomscroll bursts without storing content.
 */
class ScrollTracker(
    private val windowMs: Long = DEFAULT_WINDOW_MS,
    private val thresholdCount: Int = DEFAULT_THRESHOLD_COUNT,
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
    private val minEventSpacingMs: Long = DEFAULT_MIN_EVENT_SPACING_MS,
    private val steadyMinGapMs: Long = DEFAULT_STEADY_MIN_GAP_MS,
    private val steadyMaxGapMs: Long = DEFAULT_STEADY_MAX_GAP_MS,
    private val steadyMinStreak: Int = DEFAULT_STEADY_MIN_STREAK,
    private val steadyCooldownMs: Long = DEFAULT_STEADY_COOLDOWN_MS,
    private val flingWindowMs: Long = DEFAULT_FLING_WINDOW_MS,
    private val flingMinEvents: Int = DEFAULT_FLING_MIN_EVENTS,
    private val flingDeltaPxThreshold: Int = DEFAULT_FLING_DELTA_PX_THRESHOLD,
    private val flingCooldownMs: Long = DEFAULT_FLING_COOLDOWN_MS
) {
    private val scrollTimestampsMs = ArrayDeque<Long>()
    private val flingTimestampsMs = ArrayDeque<Long>()
    private var lastTriggerMs = -cooldownMs
    private var lastAcceptedMs = Long.MIN_VALUE
    private var lastCadenceEventMs = Long.MIN_VALUE
    private var steadyStreak = 0
    private var lastSteadyTriggerMs = -steadyCooldownMs
    private var lastFlingTriggerMs = -flingCooldownMs
    private var lastFlingAcceptedMs = Long.MIN_VALUE

    /**
     * Records a scroll event and returns true only when heavy doomscrolling triggers.
     */
    fun recordScroll(uptimeMs: Long): Boolean = recordScrollCadence(uptimeMs).doomscrollTriggered

    /**
     * Records a scroll impulse (with optional pixel delta) and evaluates doomscroll,
     * calm page-turning cadence, and rapid fling gestures.
     */
    fun recordScrollCadence(uptimeMs: Long, deltaPx: Int = 0): ScrollCadenceResult {
        var steadyTriggered = false
        var flingTriggered = false
        var doomTriggered = false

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

        // 3. Existing doomscroll detector (preserved timing & thresholds)
        if (lastAcceptedMs == Long.MIN_VALUE || uptimeMs - lastAcceptedMs >= minEventSpacingMs) {
            lastAcceptedMs = uptimeMs
            scrollTimestampsMs.addLast(uptimeMs)

            val cutoff = uptimeMs - windowMs
            while (scrollTimestampsMs.isNotEmpty() && scrollTimestampsMs.first() < cutoff) {
                scrollTimestampsMs.removeFirst()
            }

            if (scrollTimestampsMs.size >= thresholdCount && uptimeMs - lastTriggerMs >= cooldownMs) {
                lastTriggerMs = uptimeMs
                scrollTimestampsMs.clear()
                doomTriggered = true
            }
        }

        return ScrollCadenceResult(
            doomscrollTriggered = doomTriggered,
            steadyReadTriggered = steadyTriggered,
            fastFlingTriggered = flingTriggered
        )
    }

    fun reset() {
        scrollTimestampsMs.clear()
        flingTimestampsMs.clear()
        lastAcceptedMs = Long.MIN_VALUE
        lastCadenceEventMs = Long.MIN_VALUE
        lastFlingAcceptedMs = Long.MIN_VALUE
        steadyStreak = 0
    }

    companion object {
        const val DEFAULT_WINDOW_MS = 4_500L
        const val DEFAULT_THRESHOLD_COUNT = 8
        const val DEFAULT_COOLDOWN_MS = 15_000L
        const val DEFAULT_MIN_EVENT_SPACING_MS = 90L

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
