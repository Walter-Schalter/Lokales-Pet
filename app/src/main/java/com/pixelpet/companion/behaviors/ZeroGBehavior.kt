package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.PetEmotion
import kotlin.math.abs

/**
 * 10-second Zero-G micro-gravity controller:
 * Companion wears an astronaut helmet, hides the ground shadow while floating,
 * slowly spins, gently bounces off the front-camera wall and ceiling, and lands softly.
 */
class ZeroGController {

    data class ZeroGStepResult(
        val xPx: Float,
        val yPx: Float,
        val rotationDeg: Float,
        val shadowScale: Float,
        val emotion: PetEmotion,
        val justLanded: Boolean = false
    )

    var isActive: Boolean = false
        private set

    private var startedAtMs: Long = 0L
    private var xPx: Float = 0f
    private var yPx: Float = 0f
    private var vx: Float = 0f
    private var vy: Float = 0f
    private var rotationDeg: Float = 0f
    private var landingStartY: Float = 0f
    private var landingStartRot: Float = 0f
    private var capturedLandingStart: Boolean = false
    private var excitedUntilMs: Long = 0L

    fun start(
        nowMs: Long,
        currentX: Float,
        currentY: Float,
        density: Float
    ) {
        this.startedAtMs = nowMs
        this.xPx = currentX
        this.yPx = currentY
        this.vx = 24f * density
        this.vy = -18f * density
        this.rotationDeg = 0f
        this.capturedLandingStart = false
        this.excitedUntilMs = nowMs + 1_100L
        this.isActive = true
    }

    fun stop() {
        isActive = false
        rotationDeg = 0f
        capturedLandingStart = false
    }

    fun update(
        nowMs: Long,
        dtSec: Float,
        minZoneX: Float,
        maxZoneX: Float,
        minTopY: Float,
        floorAnchorY: Float,
        density: Float
    ): ZeroGStepResult {
        if (!isActive) {
            return ZeroGStepResult(xPx, floorAnchorY, 0f, 1f, PetEmotion.HAPPY, justLanded = false)
        }
        val elapsed = (nowMs - startedAtMs).coerceAtLeast(0L)
        if (elapsed >= TOTAL_DURATION_MS) {
            stop()
            return ZeroGStepResult(
                xPx = xPx.coerceIn(minZoneX, maxZoneX),
                yPx = floorAnchorY,
                rotationDeg = 0f,
                shadowScale = 1f,
                emotion = PetEmotion.HAPPY,
                justLanded = true
            )
        }

        val floatEndMs = TOTAL_DURATION_MS - LANDING_DURATION_MS
        if (elapsed < floatEndMs) {
            if (dtSec > 0f) {
                xPx += vx * dtSec
                yPx += vy * dtSec
                rotationDeg = (rotationDeg + SPIN_DEG_PER_SEC * dtSec) % 360f

                val maxHoverY = (floorAnchorY - 2f * density).coerceAtLeast(minTopY)
                if (xPx <= minZoneX) {
                    xPx = minZoneX
                    vx = abs(vx).coerceAtLeast(18f * density)
                    excitedUntilMs = nowMs + 1_200L
                } else if (xPx >= maxZoneX) {
                    xPx = maxZoneX
                    vx = -abs(vx).coerceAtLeast(18f * density)
                    excitedUntilMs = nowMs + 1_200L
                }

                if (yPx <= minTopY) {
                    yPx = minTopY
                    vy = abs(vy).coerceAtLeast(12f * density)
                    excitedUntilMs = nowMs + 900L
                } else if (yPx >= maxHoverY) {
                    yPx = maxHoverY
                    vy = -abs(vy).coerceAtLeast(14f * density)
                }
            }
            val emo = if (nowMs < excitedUntilMs) PetEmotion.HAPPY else PetEmotion.CURIOUS
            return ZeroGStepResult(
                xPx = xPx.coerceIn(minZoneX, maxZoneX),
                yPx = yPx,
                rotationDeg = rotationDeg,
                shadowScale = 0f,
                emotion = emo
            )
        }

        // Smooth landing ease-down over the last 1.2s
        if (!capturedLandingStart) {
            capturedLandingStart = true
            landingStartY = yPx
            landingStartRot = if (rotationDeg > 180f) rotationDeg - 360f else rotationDeg
        }
        val t = ((elapsed - floatEndMs).toFloat() / LANDING_DURATION_MS.toFloat()).coerceIn(0f, 1f)
        val eased = t * t * (3f - 2f * t)
        val currY = landingStartY + (floorAnchorY - landingStartY) * eased
        val currRot = landingStartRot * (1f - eased)
        val currShadow = (0.15f + 0.85f * eased).coerceIn(0f, 1f)
        return ZeroGStepResult(
            xPx = xPx.coerceIn(minZoneX, maxZoneX),
            yPx = currY,
            rotationDeg = currRot,
            shadowScale = currShadow,
            emotion = PetEmotion.HAPPY
        )
    }

    companion object {
        const val TOTAL_DURATION_MS = 10_000L
        const val LANDING_DURATION_MS = 1_200L
        private const val SPIN_DEG_PER_SEC = 48f
    }
}
