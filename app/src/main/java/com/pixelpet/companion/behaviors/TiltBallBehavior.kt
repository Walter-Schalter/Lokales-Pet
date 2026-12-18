package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.ZoneBall
import kotlin.math.abs
import kotlin.random.Random

/**
 * Interactive tilt-physics soccer/play ball session inside the status-bar zone (~45-60s).
 * Companion actively sprints after the ball, kicks/heads it back across the zone, and cheers!
 */
class TiltBallController(
    private val random: Random = Random.Default,
    private val portalProbability: Float = DEFAULT_PORTAL_PROBABILITY
) {
    data class BallStepResult(
        val companionTargetX: Float?,
        val sprintStartedX: Float? = null,
        val kickedAtX: Float? = null,
        val bouncedWallAtX: Float? = null,
        val cheerActive: Boolean = false,
        val ball: ZoneBall? = null,
        val portalSwallowed: Boolean = false,
        val portalFlashActive: Boolean = false,
        val portalConfusedActive: Boolean = false,
        val portalJustEjected: Boolean = false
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
    private var portalSwallowedUntilMs: Long = 0L
    private var portalCooldownUntilMs: Long = 0L
    private var portalFlashUntilMs: Long = 0L
    private var portalConfusedUntilMs: Long = 0L
    private var wasPortalSwallowed: Boolean = false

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
        this.portalSwallowedUntilMs = 0L
        this.portalCooldownUntilMs = 0L
        this.portalFlashUntilMs = 0L
        this.portalConfusedUntilMs = 0L
        this.wasPortalSwallowed = false
        this.isActive = true
    }

    fun stop() {
        isActive = false
        wasSprinting = false
        kickCheerUntilMs = 0L
        wasPortalSwallowed = false
        portalSwallowedUntilMs = 0L
        portalCooldownUntilMs = 0L
        portalFlashUntilMs = 0L
        portalConfusedUntilMs = 0L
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
        density: Float,
        /** Camera (wormhole) is at the right zone wall instead of the left one (pet at home). */
        portalOnRight: Boolean = false
    ): BallStepResult {
        if (!isActive) return BallStepResult(companionTargetX = null)
        if (!wasPortalSwallowed && nowMs - startedAtMs >= totalDurationMs) {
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
        var portalJustEjected = false

        if (wasPortalSwallowed) {
            if (nowMs < portalSwallowedUntilMs) {
                wasSprinting = false
                return BallStepResult(
                    companionTargetX = null,
                    cheerActive = false,
                    ball = null,
                    portalSwallowed = true,
                    portalFlashActive = nowMs < portalFlashUntilMs,
                    portalConfusedActive = nowMs < portalConfusedUntilMs
                )
            }
            wasPortalSwallowed = false
            val ejectSign = if (portalOnRight) -1f else 1f
            ballX = if (portalOnRight) {
                (rightBound - radius * 0.65f).coerceAtLeast(leftBound)
            } else {
                (leftBound + radius * 0.65f).coerceAtMost(rightBound)
            }
            ballY = (floorCenterY - petSizePx * 0.48f).coerceAtLeast(ceilY)
            vx = ejectSign * (155f + random.nextFloat() * 45f) * density
            vy = -(95f + random.nextFloat() * 35f) * density
            portalFlashUntilMs = nowMs + PORTAL_FLASH_MS
            portalJustEjected = true
            bouncedWallAtX = if (portalOnRight) rightBound else leftBound
        } else if (dtSec > 0f) {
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

            val hitPortalWall = if (portalOnRight) ballX >= rightBound else ballX <= leftBound
            if (hitPortalWall) {
                val portalWallX = if (portalOnRight) rightBound else leftBound
                val impactSpeed = abs(vx)
                val shouldSwallow = nowMs >= portalCooldownUntilMs &&
                    impactSpeed >= PORTAL_SWALLOW_MIN_SPEED_PX_SEC * density &&
                    random.nextFloat() < portalProbability
                if (shouldSwallow) {
                    wasPortalSwallowed = true
                    portalSwallowedUntilMs = nowMs + PORTAL_SWALLOW_MS
                    portalFlashUntilMs = nowMs + PORTAL_FLASH_MS
                    portalConfusedUntilMs = nowMs + PORTAL_CONFUSED_MS
                    portalCooldownUntilMs = nowMs + PORTAL_COOLDOWN_MS
                    ballX = portalWallX
                    vx = 0f
                    vy = 0f
                    wasSprinting = false
                    return BallStepResult(
                        companionTargetX = null,
                        bouncedWallAtX = portalWallX,
                        cheerActive = false,
                        ball = null,
                        portalSwallowed = true,
                        portalFlashActive = true,
                        portalConfusedActive = true
                    )
                }
                ballX = portalWallX
                val bounceSign = if (portalOnRight) -1f else 1f
                vx = bounceSign * impactSpeed.coerceAtLeast(52f * density) * 0.85f
                bouncedWallAtX = portalWallX
            } else if (ballX <= leftBound) {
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
        if (!portalJustEjected &&
            abs(ballX - companionCenter) <= contactDist &&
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
            ),
            portalSwallowed = false,
            portalFlashActive = nowMs < portalFlashUntilMs,
            portalConfusedActive = nowMs < portalConfusedUntilMs,
            portalJustEjected = portalJustEjected
        )
    }

    companion object {
        const val MIN_DURATION_MS = 45_000L
        const val MAX_DURATION_MS = 60_000L
        private const val KICK_COOLDOWN_MS = 560L
        private const val CHEER_MS = 750L
        const val PORTAL_SWALLOW_MS = 500L
        private const val PORTAL_FLASH_MS = 240L
        private const val PORTAL_CONFUSED_MS = 760L
        const val PORTAL_COOLDOWN_MS = 8_000L
        const val PORTAL_SWALLOW_MIN_SPEED_PX_SEC = 105f
        const val DEFAULT_PORTAL_PROBABILITY = 0.65f
    }
}
