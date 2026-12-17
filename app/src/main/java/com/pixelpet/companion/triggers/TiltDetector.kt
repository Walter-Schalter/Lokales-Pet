package com.pixelpet.companion.triggers

import com.pixelpet.companion.engine.TiltDirection
import kotlin.math.abs

/**
 * Pure-Kotlin portrait tilt detector (JVM-testable).
 * Detects noticeable deliberate phone tilt (> ~28 deg) in upright portrait orientation
 * with sustained hold, hysteresis, and cooldown so micro hand tremor never spams.
 */
class TiltDetector(
    private val minUprightY: Float = DEFAULT_MIN_UPRIGHT_Y,
    private val triggerLateralX: Float = DEFAULT_TRIGGER_LATERAL_X,
    private val resetLateralX: Float = DEFAULT_RESET_LATERAL_X,
    private val holdDurationMs: Long = DEFAULT_HOLD_DURATION_MS,
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS
) {
    private var candidateDirection: TiltDirection? = null
    private var candidateSinceMs: Long = 0L
    private var armed: Boolean = true
    private var lastTriggerMs: Long = Long.MIN_VALUE / 2

    fun onSample(x: Float, y: Float, z: Float, uptimeMs: Long): TiltDirection? {
        // Ignore flat-on-table or landscape orientations
        if (y < minUprightY || abs(z) > MAX_FLAT_Z) {
            candidateDirection = null
            if (abs(x) < resetLateralX) {
                armed = true
            }
            return null
        }

        val absX = abs(x)
        if (absX < resetLateralX) {
            armed = true
            candidateDirection = null
            return null
        }

        if (!armed || absX < triggerLateralX) {
            candidateDirection = null
            return null
        }

        // On Android accelerometer: +x = tilted left side down, -x = tilted right side down
        val dir = if (x > 0f) TiltDirection.LEFT else TiltDirection.RIGHT
        if (dir != candidateDirection) {
            candidateDirection = dir
            candidateSinceMs = uptimeMs
            return null
        }

        if (uptimeMs - candidateSinceMs >= holdDurationMs && uptimeMs - lastTriggerMs >= cooldownMs) {
            lastTriggerMs = uptimeMs
            armed = false
            candidateDirection = null
            return dir
        }
        return null
    }

    fun reset() {
        candidateDirection = null
        candidateSinceMs = 0L
        armed = true
        lastTriggerMs = Long.MIN_VALUE / 2
    }

    companion object {
        const val DEFAULT_MIN_UPRIGHT_Y = 4.5f
        const val MAX_FLAT_Z = 7.6f
        const val DEFAULT_TRIGGER_LATERAL_X = 4.8f
        const val DEFAULT_RESET_LATERAL_X = 2.4f
        const val DEFAULT_HOLD_DURATION_MS = 280L
        const val DEFAULT_COOLDOWN_MS = 4_500L

        /**
         * Returns normalized continuous tilt gravity in [-1f, 1f]:
         * Android +x = tilted left side down -> negative (-1..0),
         * Android -x = tilted right side down -> positive (0..+1).
         */
        fun computeNormalizedTiltX(x: Float, y: Float, z: Float): Float {
            if (y < 1.8f && abs(z) > 9.0f) return 0f
            val absX = abs(x)
            if (absX < 0.8f) return 0f
            return (-x / 6.0f).coerceIn(-1f, 1f)
        }
    }
}
