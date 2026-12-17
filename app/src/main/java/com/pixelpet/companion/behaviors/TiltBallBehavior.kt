package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.ZoneBall
import kotlin.math.abs
import kotlin.random.Random

/**
 * Interactive tilt-physics soccer/play ball session inside the status-bar zone (~45-60s).
 * Companion actively sprints after the ball, kicks/heads it back across the zone, and cheers!
 */
class TiltBallController(
    private val random: Random = Random.Default
) {
    data class BallStepResult(
        val companionTargetX: Float?,
        val sprintStartedX: Float? = null,
        val kickedAtX: Float? = null,
        val bouncedWallAtX: Float? = null,
        val cheerActive: Boolean = false,
        val ball: ZoneBall? = null
    )

    var isActive: Boolean = false
        private set

    private var startedAtMs: Long = 0L
    private var totalDurationMs: Long = MIN_DURATION_MS
    private var ballX: Float = 0f
    private var ballY: Float = 0f
    private var vx: Float = 0f
    private var vy: Float = 0f
    private var spinAccum: Float = 0f
    private var spinPhase: Int = 0
    private var lastKickedAtMs: Long = 0L
    private var kickCheerUntilMs: Long = 0L
    private var wasSprinting: Boolean = false

    fun start(
        nowMs: Long,
        minZoneX: Float,
        maxZoneX: Float,
        floorYPx: Float,
        petSizePx: Int,
        density: Float,
        durationMsOverride: Long? = null
    ) {
        val duration = (durationMsOverride ?: (MIN_DURATION_MS + random.nextLong(MAX_DURATION_MS - MIN_DURATION_MS + 1L)))
            .coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)
        val radius = (petSizePx * 0.135f).coerceAtLeast(3.5f * density)
        val center = ((minZoneX + maxZoneX + petSizePx) * 0.5f)
            .coerceIn(minZoneX + radius, (maxZoneX + petSizePx - radius).coerceAtLeast(minZoneX + radius))

        this.startedAtMs = nowMs
        this.totalDurationMs = duration
        this.ballX = center
        this.ballY = (floorYPx - radius * 2.5f).coerceAtLeast(radius)
        this.vx = 52f * density * if (random.nextBoolean()) 1f else -1f
        this.vy = -105f * density
        this.spinAccum = 0f
        this.spinPhase = 0
        this.lastKickedAtMs = 0L
        this.kickCheerUntilMs = 0L
        this.wasSprinting = false
        this.isActive = true
    }

    fun stop() {
        isActive = false
        wasSprinting = false
        kickCheerUntilMs = 0L
    }

    fun update(
        nowMs: Long,
        dtSec: Float,
        tiltGravityX: Float,
        companionX: Float,
        minZoneX: Float,
        maxZoneX: Float,
        floorYPx: Float,
        petSizePx: Int,
        density: Float
    ): BallStepResult {
        if (!isActive) return BallStepResult(companionTargetX = null)
        if (nowMs - startedAtMs >= totalDurationMs) {
            stop()
            return BallStepResult(companionTargetX = null)
        }

        val radius = (petSizePx * 0.135f).coerceAtLeast(3.5f * density)
        val leftBound = minZoneX + radius
        val rightBound = (maxZoneX + petSizePx - radius).coerceAtLeast(leftBound + 4f)
        val floorCenterY = (floorYPx - radius).coerceAtLeast(radius)
        val ceilY = (floorYPx - petSizePx * 0.92f).coerceAtLeast(radius)

        var bouncedWallAtX: Float? = null
        var kickedAtX: Float? = null
        var sprintStartedX: Float? = null

        if (dtSec > 0f) {
            val tiltAccel = tiltGravityX * (430f * density)
            val gravityY = 470f * density
            vx = (vx + tiltAccel * dtSec) * 0.992f
            vy += gravityY * dtSec

            // Clamp max speed smoothly
            val maxVx = 260f * density
            vx = vx.coerceIn(-maxVx, maxVx)

            ballX += vx * dtSec
            ballY += vy * dtSec

            if (ballY >= floorCenterY) {
                ballY = floorCenterY
                if (vy > 36f * density) {
                    vy = -vy * 0.56f
                } else {
                    vy = 0f
                }
            } else if (ballY <= ceilY) {
                ballY = ceilY
                vy = abs(vy) * 0.5f
            }

            if (ballX <= leftBound) {
                ballX = leftBound
                vx = abs(vx).coerceAtLeast(52f * density) * 0.85f
                bouncedWallAtX = leftBound
            } else if (ballX >= rightBound) {
                ballX = rightBound
                vx = -abs(vx).coerceAtLeast(52f * density) * 0.85f
                bouncedWallAtX = rightBound
            }

            spinAccum += abs(vx) * dtSec
            val spinStep = (radius * 1.4f).coerceAtLeast(4f)
            while (spinAccum >= spinStep) {
                spinAccum -= spinStep
                spinPhase = (spinPhase + if (vx >= 0f) 1 else 3) % 4
            }
        }

        val halfPet = petSizePx * 0.5f
        val companionCenter = companionX + halfPet
        val contactDist = petSizePx * 0.56f
        if (abs(ballX - companionCenter) <= contactDist &&
            abs(floorCenterY - ballY) <= petSizePx * 0.72f &&
            (nowMs - lastKickedAtMs) >= KICK_COOLDOWN_MS
        ) {
            val zoneWidth = (rightBound - leftBound).coerceAtLeast(1f)
            val pushDir = when {
                ballX < leftBound + zoneWidth * 0.22f -> 1f
                ballX > rightBound - zoneWidth * 0.22f -> -1f
                else -> if (ballX >= companionCenter) 1f else -1f
            }
            vx = pushDir * (145f + random.nextFloat() * 55f) * density
            vy = -(130f + random.nextFloat() * 45f) * density
            lastKickedAtMs = nowMs
            kickCheerUntilMs = nowMs + CHEER_MS
            kickedAtX = ballX
        }

        val targetX = (ballX - halfPet).coerceIn(minZoneX, maxZoneX)
        val distToTarget = abs(targetX - companionX)
        val sprintingNow = distToTarget > 6f * density
        if (sprintingNow && !wasSprinting) {
            sprintStartedX = companionCenter
        }
        wasSprinting = sprintingNow

        return BallStepResult(
            companionTargetX = if (sprintingNow) targetX else null,
            sprintStartedX = sprintStartedX,
            kickedAtX = kickedAtX,
            bouncedWallAtX = bouncedWallAtX,
            cheerActive = nowMs < kickCheerUntilMs,
            ball = ZoneBall(
                xPx = ballX,
                yPx = ballY,
                radiusPx = radius,
                spinPhase = spinPhase
            )
        )
    }

    companion object {
        const val MIN_DURATION_MS = 45_000L
        const val MAX_DURATION_MS = 60_000L
        private const val KICK_COOLDOWN_MS = 560L
        private const val CHEER_MS = 750L
    }
}
