package com.pixelpet.companion.triggers

/**
 * Tracks notification frequency without reading any notification text content.
 * Separates normal calm reactions from notification-burst overwhelmed reactions.
 */
class NotificationBurstTracker(
    private val burstWindowMs: Long = DEFAULT_BURST_WINDOW_MS,
    private val burstThreshold: Int = DEFAULT_BURST_THRESHOLD,
    private val singleCooldownMs: Long = DEFAULT_SINGLE_COOLDOWN_MS,
    private val burstCooldownMs: Long = DEFAULT_BURST_COOLDOWN_MS
) {
    data class Decision(
        val shouldTrigger: Boolean,
        val isBurst: Boolean,
        val recentCount: Int
    )

    private val timestamps = ArrayDeque<Long>(8)
    private var lastSingleTriggerMs = Long.MIN_VALUE / 2
    private var lastBurstTriggerMs = Long.MIN_VALUE / 2

    fun onNotificationEvent(uptimeMs: Long): Decision {
        timestamps.addLast(uptimeMs)
        while (timestamps.isNotEmpty() && uptimeMs - timestamps.first() > burstWindowMs) {
            timestamps.removeFirst()
        }

        val count = timestamps.size
        if (count >= burstThreshold && uptimeMs - lastBurstTriggerMs >= burstCooldownMs) {
            lastBurstTriggerMs = uptimeMs
            lastSingleTriggerMs = uptimeMs
            return Decision(shouldTrigger = true, isBurst = true, recentCount = count)
        }

        if (uptimeMs - lastSingleTriggerMs >= singleCooldownMs) {
            lastSingleTriggerMs = uptimeMs
            return Decision(shouldTrigger = true, isBurst = false, recentCount = count)
        }

        return Decision(shouldTrigger = false, isBurst = false, recentCount = count)
    }

    fun reset() {
        timestamps.clear()
        lastSingleTriggerMs = Long.MIN_VALUE / 2
        lastBurstTriggerMs = Long.MIN_VALUE / 2
    }

    companion object {
        const val DEFAULT_BURST_WINDOW_MS = 8_000L
        const val DEFAULT_BURST_THRESHOLD = 3
        const val DEFAULT_SINGLE_COOLDOWN_MS = 6_000L
        const val DEFAULT_BURST_COOLDOWN_MS = 16_000L
    }
}
