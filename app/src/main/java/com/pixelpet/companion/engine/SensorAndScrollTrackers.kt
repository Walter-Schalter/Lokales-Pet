package com.pixelpet.companion.engine

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Pure Kotlin accelerometer shake detector with 2-peak debounce and cooldown.
 * Only fed while screen is interactive and shake reactions are enabled.
 */
class ShakeDetector(
    private val thresholdGDeviation: Float = 1.35f,
    private val minPeakSeparationMs: Long = 80L,
    private val maxWindowMs: Long = 600L,
    private val cooldownMs: Long = 6_000L,
) {
    private var firstPeakMs: Long = -1L
    private var lastTriggerMs: Long = -cooldownMs

    fun onAcceleration(ax: Float, ay: Float, az: Float, nowMs: Long): Boolean {
        if (nowMs - lastTriggerMs < cooldownMs) return false

        val magnitude = sqrt(ax * ax + ay * ay + az * az)
        val gDeviation = abs(magnitude / GRAVITY_EARTH - 1f)
        if (gDeviation < thresholdGDeviation) {
            if (firstPeakMs >= 0L && nowMs - firstPeakMs > maxWindowMs) {
                firstPeakMs = -1L
            }
            return false
        }

        if (firstPeakMs < 0L || nowMs - firstPeakMs > maxWindowMs) {
            firstPeakMs = nowMs
            return false
        }

        if (nowMs - firstPeakMs >= minPeakSeparationMs) {
            firstPeakMs = -1L
            lastTriggerMs = nowMs
            return true
        }

        return false
    }

    fun reset() {
        firstPeakMs = -1L
    }

    companion object {
        private const val GRAVITY_EARTH = 9.80665f
    }
}

/**
 * Pure Kotlin scroll-activity & doomscrolling detector.
 * Every scroll triggers brief dimming / ledge dodge; rapid sustained scroll bursts trigger doomscroll shock.
 */
class ScrollTracker(
    private val impulseDebounceMs: Long = 220L,
    private val burstWindowMs: Long = 6_000L,
    private val burstThresholdCount: Int = 10,
    private val burstCooldownMs: Long = 25_000L,
) {
    data class ScrollResult(
        val shouldDim: Boolean,
        val isDoomscrollBurst: Boolean,
    )

    private val impulseTimestamps = ArrayDeque<Long>()
    private var lastAcceptedImpulseMs: Long = -impulseDebounceMs
    private var lastBurstTriggerMs: Long = -burstCooldownMs

    fun onScrollEvent(nowMs: Long): ScrollResult {
        if (nowMs - lastAcceptedImpulseMs < impulseDebounceMs) {
            return ScrollResult(shouldDim = true, isDoomscrollBurst = false)
        }
        lastAcceptedImpulseMs = nowMs
        impulseTimestamps.addLast(nowMs)

        while (impulseTimestamps.isNotEmpty() && nowMs - impulseTimestamps.first() > burstWindowMs) {
            impulseTimestamps.removeFirst()
        }

        val burst = impulseTimestamps.size >= burstThresholdCount &&
            nowMs - lastBurstTriggerMs >= burstCooldownMs
        if (burst) {
            lastBurstTriggerMs = nowMs
            impulseTimestamps.clear()
        }

        return ScrollResult(shouldDim = true, isDoomscrollBurst = burst)
    }

    fun reset() {
        impulseTimestamps.clear()
        lastAcceptedImpulseMs = -impulseDebounceMs
    }
}
