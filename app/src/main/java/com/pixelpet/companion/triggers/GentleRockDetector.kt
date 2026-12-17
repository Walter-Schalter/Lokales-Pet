package com.pixelpet.companion.triggers

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Pure-Kotlin rhythmic gentle swaying detector ("Wiegen") cleanly separated from brisk shaking:
 * Rejects hard G-spikes so brisk shakes only fire ShakeDetector, while detecting smooth
 * left-right oscillations over ~1.5-3.5 seconds.
 */
class GentleRockDetector(
    private val minUprightY: Float = DEFAULT_MIN_UPRIGHT_Y,
    private val maxFlatZ: Float = DEFAULT_MAX_FLAT_Z,
    private val maxLinearDeltaMs2: Float = DEFAULT_MAX_LINEAR_DELTA_MS2,
    private val minLateralX: Float = DEFAULT_MIN_LATERAL_X,
    private val maxLateralX: Float = DEFAULT_MAX_LATERAL_X,
    private val minReversals: Int = DEFAULT_MIN_REVERSALS,
    private val minSpanMs: Long = DEFAULT_MIN_SPAN_MS,
    private val maxWindowMs: Long = DEFAULT_MAX_WINDOW_MS,
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS
) {
    private var lastDir: Int = 0
    private var firstSwingMs: Long = 0L
    private var lastSwingMs: Long = 0L
    private var reversalCount: Int = 0
    private var lastTriggerMs: Long = Long.MIN_VALUE / 2

    fun onSample(x: Float, y: Float, z: Float, uptimeMs: Long): Boolean {
        val totalG = sqrt((x * x + y * y + z * z).toDouble()).toFloat()
        val linearDelta = abs(totalG - ShakeDetector.EARTH_GRAVITY_MS2)
        if (linearDelta >= maxLinearDeltaMs2) {
            resetCycle()
            return false
        }

        if (y < minUprightY || abs(z) > maxFlatZ) {
            resetCycle()
            return false
        }

        val absX = abs(x)
        if (absX !in minLateralX..maxLateralX) {
            if (firstSwingMs > 0L && uptimeMs - lastSwingMs > MAX_PAUSE_BETWEEN_SWINGS_MS) {
                resetCycle()
            }
            return false
        }

        val dir = if (x > 0f) 1 else -1
        if (lastDir == 0) {
            lastDir = dir
            firstSwingMs = uptimeMs
            lastSwingMs = uptimeMs
            reversalCount = 0
            return false
        }

        if (uptimeMs - firstSwingMs > maxWindowMs) {
            lastDir = dir
            firstSwingMs = uptimeMs
            lastSwingMs = uptimeMs
            reversalCount = 0
            return false
        }

        if (dir != lastDir) {
            val spacing = uptimeMs - lastSwingMs
            if (spacing in MIN_SWING_SPACING_MS..MAX_PAUSE_BETWEEN_SWINGS_MS) {
                reversalCount++
                lastDir = dir
                lastSwingMs = uptimeMs
                if (reversalCount >= minReversals &&
                    (uptimeMs - firstSwingMs) >= minSpanMs &&
                    (uptimeMs - lastTriggerMs) >= cooldownMs
                ) {
                    lastTriggerMs = uptimeMs
                    resetCycle()
                    return true
                }
            } else if (spacing > MAX_PAUSE_BETWEEN_SWINGS_MS) {
                lastDir = dir
                firstSwingMs = uptimeMs
                lastSwingMs = uptimeMs
                reversalCount = 0
            }
        }
        return false
    }

    fun reset() {
        resetCycle()
        lastTriggerMs = Long.MIN_VALUE / 2
    }

    private fun resetCycle() {
        lastDir = 0
        firstSwingMs = 0L
        lastSwingMs = 0L
        reversalCount = 0
    }

    companion object {
        const val DEFAULT_MIN_UPRIGHT_Y = 4.2f
        const val DEFAULT_MAX_FLAT_Z = 8.0f
        const val DEFAULT_MAX_LINEAR_DELTA_MS2 = 6.5f
        const val DEFAULT_MIN_LATERAL_X = 1.6f
        const val DEFAULT_MAX_LATERAL_X = 5.8f
        const val DEFAULT_MIN_REVERSALS = 3
        const val DEFAULT_MIN_SPAN_MS = 1_400L
        const val DEFAULT_MAX_WINDOW_MS = 3_800L
        const val DEFAULT_COOLDOWN_MS = 15_000L
        private const val MIN_SWING_SPACING_MS = 220L
        private const val MAX_PAUSE_BETWEEN_SWINGS_MS = 1_100L
    }
}
