package com.pixelpet.companion.engine

import kotlin.random.Random

/**
 * Natural 2-frame eye blink (every 3-5 s) and the subtle "living" idle gaze of the pet.
 *
 * Uses the engine's [random] so the sequence of random draws stays exactly as before the split.
 */
class EyeController(private val random: Random) {

    var nextBlinkAtMs = 0L
        private set
    private var blinkStartedAtMs = 0L

    var activeGaze: EyeLookDirection = EyeLookDirection.CENTER
        private set
    var gazeEndsAtMs = 0L
        private set
    var nextIdleGazeAtMs = 0L
        private set

    // ---------------------------------------------------------------- blink

    fun updateBlink(nowMs: Long) {
        if (nextBlinkAtMs == 0L) {
            scheduleNextBlink(nowMs)
            return
        }
        if (blinkStartedAtMs == 0L) {
            if (nowMs >= nextBlinkAtMs) {
                blinkStartedAtMs = nowMs
            }
        } else {
            val elapsed = nowMs - blinkStartedAtMs
            if (elapsed >= BLINK_TOTAL_MS) {
                blinkStartedAtMs = 0L
                scheduleNextBlink(nowMs)
            }
        }
    }

    fun scheduleNextBlink(nowMs: Long) {
        nextBlinkAtMs = nowMs + BLINK_MIN_INTERVAL_MS +
            random.nextLong(BLINK_MAX_INTERVAL_MS - BLINK_MIN_INTERVAL_MS + 1L)
    }

    /** Aborts a blink in progress (e.g. when the screen turns off). */
    fun cancelBlink() {
        blinkStartedAtMs = 0L
    }

    fun currentBlinkPhase(nowMs: Long, emotion: PetEmotion): BlinkPhase {
        if (blinkStartedAtMs == 0L || emotion !in BLINKABLE_EMOTIONS) return BlinkPhase.NONE
        val elapsed = nowMs - blinkStartedAtMs
        return when {
            elapsed < 0L -> BlinkPhase.NONE
            elapsed < BLINK_HALF_MS -> BlinkPhase.HALF
            elapsed < BLINK_TOTAL_MS -> BlinkPhase.CLOSED
            else -> BlinkPhase.NONE
        }
    }

    // ---------------------------------------------------------------- gaze

    fun triggerGaze(direction: EyeLookDirection, nowMs: Long, durationMs: Long) {
        activeGaze = direction
        gazeEndsAtMs = nowMs + durationMs.coerceAtLeast(300L)
    }

    /**
     * Ends an expired gaze and, while [idleGazeAllowed] (resting at the camera, awake, no
     * password field), occasionally glances left, down or right.
     */
    fun updateGaze(nowMs: Long, idleGazeAllowed: Boolean) {
        if (activeGaze != EyeLookDirection.CENTER && nowMs >= gazeEndsAtMs) {
            activeGaze = EyeLookDirection.CENTER
            gazeEndsAtMs = 0L
            scheduleNextIdleGaze(nowMs)
            return
        }
        if (idleGazeAllowed && activeGaze == EyeLookDirection.CENTER) {
            if (nextIdleGazeAtMs == 0L) {
                scheduleNextIdleGaze(nowMs)
            } else if (nowMs >= nextIdleGazeAtMs) {
                val roll = random.nextFloat()
                val dir = when {
                    roll < 0.45f -> EyeLookDirection.LEFT
                    roll < 0.80f -> EyeLookDirection.DOWN
                    else -> EyeLookDirection.RIGHT
                }
                activeGaze = dir
                gazeEndsAtMs = nowMs + 950L + random.nextLong(550L)
            }
        }
    }

    fun scheduleNextIdleGaze(nowMs: Long) {
        nextIdleGazeAtMs = nowMs + GAZE_MIN_INTERVAL_MS +
            random.nextLong(GAZE_MAX_INTERVAL_MS - GAZE_MIN_INTERVAL_MS + 1L)
    }

    fun resetGaze() {
        activeGaze = EyeLookDirection.CENTER
        gazeEndsAtMs = 0L
    }

    /**
     * Gaze to render while idle: looks up right before the next action ([lookUpBeforeAction]),
     * otherwise the active glance, otherwise straight ahead. Never glances at night.
     */
    fun resolveIdleGaze(nowMs: Long, nightActive: Boolean, lookUpBeforeAction: Boolean): EyeLookDirection {
        if (nightActive) return EyeLookDirection.CENTER
        if (lookUpBeforeAction) return EyeLookDirection.UP
        if (activeGaze != EyeLookDirection.CENTER && nowMs < gazeEndsAtMs) {
            return activeGaze
        }
        return EyeLookDirection.CENTER
    }

    /** Adds the next eye-related wake-up times for the 0-FPS idle loop. */
    fun addWakeDelays(nowMs: Long, delays: MutableList<Long>) {
        if (nextBlinkAtMs > nowMs) {
            delays.add((nextBlinkAtMs - nowMs).coerceAtLeast(100L))
        }
        if (activeGaze != EyeLookDirection.CENTER && gazeEndsAtMs > nowMs) {
            delays.add((gazeEndsAtMs - nowMs).coerceAtLeast(100L))
        } else if (nextIdleGazeAtMs > nowMs) {
            delays.add((nextIdleGazeAtMs - nowMs).coerceAtLeast(100L))
        }
    }

    companion object {
        const val BLINK_MIN_INTERVAL_MS = 3_000L
        const val BLINK_MAX_INTERVAL_MS = 5_000L
        const val BLINK_HALF_MS = 70L
        const val BLINK_TOTAL_MS = 170L
        const val GAZE_MIN_INTERVAL_MS = 4_500L
        const val GAZE_MAX_INTERVAL_MS = 8_500L

        private val BLINKABLE_EMOTIONS = setOf(
            PetEmotion.NEUTRAL,
            PetEmotion.ATTENTIVE,
            PetEmotion.COOL,
            PetEmotion.SHY_AWAY
        )
    }
}
