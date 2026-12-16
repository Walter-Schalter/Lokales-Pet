package com.pixelpet.companion.triggers

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Pure-Kotlin brisk shake detector (JVM-testable, zero Android dependencies).
 */
class ShakeDetector(
    private val accelerationDeltaThresholdMs2: Float = DEFAULT_DELTA_THRESHOLD,
    private val minPeaks: Int = DEFAULT_MIN_PEAKS,
    private val peakWindowMs: Long = DEFAULT_PEAK_WINDOW_MS,
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS
) {
    private val peakTimestamps = ArrayDeque<Long>(6)
    private var lastTriggerMs: Long = Long.MIN_VALUE / 2

    fun onSample(x: Float, y: Float, z: Float, uptimeMs: Long): Boolean {
        val totalG = sqrt((x * x + y * y + z * z).toDouble()).toFloat()
        val linearDelta = abs(totalG - EARTH_GRAVITY_MS2)

        if (linearDelta < accelerationDeltaThresholdMs2) {
            return false
        }

        if (peakTimestamps.isNotEmpty() && uptimeMs - peakTimestamps.last() < MIN_PEAK_SPACING_MS) {
            return false
        }

        peakTimestamps.addLast(uptimeMs)
        while (peakTimestamps.isNotEmpty() && uptimeMs - peakTimestamps.first() > peakWindowMs) {
            peakTimestamps.removeFirst()
        }

        if (peakTimestamps.size >= minPeaks && uptimeMs - lastTriggerMs >= cooldownMs) {
            lastTriggerMs = uptimeMs
            peakTimestamps.clear()
            return true
        }
        return false
    }

    fun reset() {
        peakTimestamps.clear()
        lastTriggerMs = Long.MIN_VALUE / 2
    }

    companion object {
        const val EARTH_GRAVITY_MS2 = 9.80665f
        const val DEFAULT_DELTA_THRESHOLD = 11.5f
        const val DEFAULT_MIN_PEAKS = 2
        const val DEFAULT_PEAK_WINDOW_MS = 750L
        const val DEFAULT_COOLDOWN_MS = 3_500L
        private const val MIN_PEAK_SPACING_MS = 110L
    }
}
