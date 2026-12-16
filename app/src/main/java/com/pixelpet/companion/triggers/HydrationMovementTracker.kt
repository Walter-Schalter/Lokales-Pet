package com.pixelpet.companion.triggers

import kotlin.math.sqrt

/**
 * Pure-Kotlin tracker for the silent hydration / stretch reminder after continuous
 * screen-on usage without significant movement (default: 65 min continuous stillness,
 * 90 min cooldown, suppressed during screen-off, DND, night, nap mode, or pause).
 */
class HydrationMovementTracker(
    private val minStillDurationMs: Long = DEFAULT_MIN_STILL_DURATION_MS,
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
    private val movementDeltaThreshold: Float = DEFAULT_MOVEMENT_DELTA_THRESHOLD
) {
    private var continuousStillSinceMs: Long = 0L
    private var lastReminderAtMs: Long = 0L
    private var hasSample: Boolean = false
    private var prevX: Float = 0f
    private var prevY: Float = 0f
    private var prevZ: Float = 0f

    fun reset() {
        continuousStillSinceMs = 0L
        hasSample = false
    }

    fun onScreenStateChanged(screenOn: Boolean, nowMs: Long) {
        if (screenOn) {
            if (continuousStillSinceMs == 0L) {
                continuousStillSinceMs = nowMs
            }
        } else {
            reset()
        }
    }

    fun onMotionDetected(nowMs: Long) {
        continuousStillSinceMs = nowMs
    }

    fun onAccelerometerSample(x: Float, y: Float, z: Float, nowMs: Long) {
        if (continuousStillSinceMs == 0L) {
            continuousStillSinceMs = nowMs
        }
        if (!hasSample) {
            prevX = x
            prevY = y
            prevZ = z
            hasSample = true
            return
        }
        val dx = x - prevX
        val dy = y - prevY
        val dz = z - prevZ
        prevX = x
        prevY = y
        prevZ = z

        val delta = sqrt(dx * dx + dy * dy + dz * dz)
        if (delta >= movementDeltaThreshold) {
            continuousStillSinceMs = nowMs
        }
    }

    fun checkReminderDue(
        nowMs: Long,
        isScreenOn: Boolean,
        isQuietDnd: Boolean,
        isNight: Boolean,
        isNapMode: Boolean,
        isPaused: Boolean
    ): Boolean {
        if (!isScreenOn || isQuietDnd || isNight || isNapMode || isPaused) {
            return false
        }
        if (continuousStillSinceMs == 0L) {
            continuousStillSinceMs = nowMs
            return false
        }
        if (nowMs - continuousStillSinceMs < minStillDurationMs) {
            return false
        }
        if (lastReminderAtMs > 0L && nowMs - lastReminderAtMs < cooldownMs) {
            return false
        }
        lastReminderAtMs = nowMs
        continuousStillSinceMs = nowMs
        return true
    }

    fun remainingUntilDueMs(
        nowMs: Long,
        isScreenOn: Boolean,
        isQuietDnd: Boolean,
        isNight: Boolean,
        isNapMode: Boolean,
        isPaused: Boolean
    ): Long? {
        if (!isScreenOn || isQuietDnd || isNight || isNapMode || isPaused) return null
        if (continuousStillSinceMs == 0L) return minStillDurationMs
        val stillRemaining = (continuousStillSinceMs + minStillDurationMs) - nowMs
        val cooldownRemaining = if (lastReminderAtMs > 0L) {
            (lastReminderAtMs + cooldownMs) - nowMs
        } else {
            0L
        }
        return maxOf(stillRemaining, cooldownRemaining).coerceAtLeast(100L)
    }

    companion object {
        const val DEFAULT_MIN_STILL_DURATION_MS = 65L * 60_000L
        const val DEFAULT_COOLDOWN_MS = 90L * 60_000L
        const val DEFAULT_MOVEMENT_DELTA_THRESHOLD = 1.8f
    }
}
