package com.pixelpet.companion.engine

import com.pixelpet.companion.state.LedgeBounds
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure Kotlin state machine & 2D physics engine for the floating pet.
 * Decoupled from Android Views/Bitmaps for deterministic JVM unit testing and Phase 2 extensibility.
 */
class PetEngine(
    private val petSizePx: Int,
    private val density: Float,
    initialBounds: PetScreenBounds,
    private val behaviorPolicy: PetBehaviorPolicy = DefaultPetBehaviorPolicy(),
) {
    var screenBounds: PetScreenBounds = initialBounds
        private set

    var state: PetState = PetState.FALL
        private set

    var direction: PetDirection = PetDirection.RIGHT
        private set

    var mood: PetMood = PetMood.NEUTRAL
        private set

    var activeLedge: LedgeBounds? = null
        private set

    var xPx: Float = ((initialBounds.widthPx - petSizePx) / 2f).coerceAtLeast(0f)
        private set

    var yPx: Float = initialBounds.topInsetPx.toFloat() + (48f * density)
        private set

    var vxPxPerSec: Float = 0f
        private set

    var vyPxPerSec: Float = 0f
        private set

    private var walkRemainingSec: Float = 0f
    private var walkFrameToggleAccumSec: Float = 0f
    private var walkToggle: Boolean = false
    private var dismissedAutoHopLedge: LedgeBounds? = null

    private val minY: Float
        get() = screenBounds.topInsetPx.toFloat().coerceAtMost(maxY)

    private val maxX: Float
        get() = (screenBounds.widthPx - petSizePx).coerceAtLeast(0).toFloat()

    private val maxY: Float
        get() = (screenBounds.heightPx - screenBounds.bottomInsetPx - petSizePx).coerceAtLeast(0).toFloat()

    private val gravityPxPerSec2: Float
        get() = GRAVITY_DP_PER_SEC2 * density

    private val walkSpeedPxPerSec: Float
        get() = WALK_SPEED_DP_PER_SEC * density

    private val maxFallSpeedPxPerSec: Float
        get() = MAX_FALL_SPEED_DP_PER_SEC * density

    private val maxThrowSpeedPxPerSec: Float
        get() = MAX_THROW_SPEED_DP_PER_SEC * density

    private val ledgeTolerancePx: Float
        get() = LEDGE_LAND_TOLERANCE_DP * density

    init {
        clampPosition()
    }

    /**
     * Only WALK and FALL require continuous frames (~12-15 FPS).
     * IDLE, SIT_ON_LEDGE, and DRAG render at 0 FPS until an event or rest wake-up occurs.
     */
    val isAnimating: Boolean
        get() = state == PetState.WALK || state == PetState.FALL

    fun nextRestWakeDelayMs(): Long? {
        return when (state) {
            PetState.IDLE -> behaviorPolicy.nextIdleDelayMs(mood)
            PetState.SIT_ON_LEDGE, PetState.WALK, PetState.FALL, PetState.DRAG -> null
        }
    }

    fun updateScreenBounds(bounds: PetScreenBounds) {
        screenBounds = bounds
        if (state == PetState.SIT_ON_LEDGE) {
            val ledge = activeLedge
            if (ledge != null && canStandOnLedge(ledge)) {
                snapOntoLedge(ledge)
                return
            }
        }
        clampPosition()
    }

    fun setMood(newMood: PetMood) {
        mood = newMood
    }

    fun updateActiveLedge(ledge: LedgeBounds?) {
        activeLedge = ledge

        if (ledge == null) {
            dismissedAutoHopLedge = null
            if (state == PetState.SIT_ON_LEDGE) {
                state = PetState.FALL
                vxPxPerSec = 0f
                vyPxPerSec = 0f
            }
            return
        }

        if (dismissedAutoHopLedge != null && !ledge.isSimilarTo(dismissedAutoHopLedge)) {
            dismissedAutoHopLedge = null
        }

        if (state == PetState.DRAG) {
            return
        }

        if (state == PetState.SIT_ON_LEDGE) {
            if (canStandOnLedge(ledge)) {
                snapOntoLedge(ledge)
            } else {
                state = PetState.FALL
                vxPxPerSec = 0f
                vyPxPerSec = 0f
            }
            return
        }

        if ((state == PetState.IDLE || state == PetState.WALK) &&
            canStandOnLedge(ledge) &&
            !ledge.isSimilarTo(dismissedAutoHopLedge)
        ) {
            launchHopOntoLedge(ledge)
        }
    }

    fun onWakeUpFromRest() {
        if (state != PetState.IDLE) return

        val ledge = activeLedge
        if (ledge != null && canStandOnLedge(ledge) && !ledge.isSimilarTo(dismissedAutoHopLedge)) {
            launchHopOntoLedge(ledge)
            return
        }

        direction = behaviorPolicy.nextWalkDirection(direction, xPx.roundToInt(), maxX.roundToInt())
        walkRemainingSec = behaviorPolicy.nextWalkDurationSec(mood)
        walkFrameToggleAccumSec = 0f
        walkToggle = false
        state = PetState.WALK
    }

    fun onDragStart() {
        if (state == PetState.SIT_ON_LEDGE && activeLedge != null) {
            dismissedAutoHopLedge = activeLedge
        }
        state = PetState.DRAG
        vxPxPerSec = 0f
        vyPxPerSec = 0f
    }

    fun onDragMove(newXPx: Float, newYPx: Float) {
        if (state != PetState.DRAG) {
            onDragStart()
        }
        val prevX = xPx
        xPx = newXPx.coerceIn(0f, maxX)
        yPx = newYPx.coerceIn(minY, maxY)
        val dx = xPx - prevX
        if (abs(dx) > 1.5f) {
            direction = if (dx < 0f) PetDirection.LEFT else PetDirection.RIGHT
        }
    }

    fun onDragEnd(throwVxPxPerSec: Float, throwVyPxPerSec: Float) {
        val clampedVx = throwVxPxPerSec.coerceIn(-maxThrowSpeedPxPerSec, maxThrowSpeedPxPerSec)
        val clampedVy = throwVyPxPerSec.coerceIn(-maxThrowSpeedPxPerSec, maxThrowSpeedPxPerSec)
        vxPxPerSec = clampedVx
        vyPxPerSec = clampedVy
        if (abs(clampedVx) > 20f) {
            direction = if (clampedVx < 0f) PetDirection.LEFT else PetDirection.RIGHT
        }
        if (activeLedge != null && yPx + petSizePx < (activeLedge?.top ?: 0)) {
            dismissedAutoHopLedge = null
        }
        state = PetState.FALL
    }

    fun step(dtSeconds: Float) {
        val dt = dtSeconds.coerceIn(MIN_DT_SEC, MAX_DT_SEC)
        when (state) {
            PetState.WALK -> stepWalk(dt)
            PetState.FALL -> stepFall(dt)
            PetState.IDLE, PetState.DRAG, PetState.SIT_ON_LEDGE -> Unit
        }
    }

    fun snapshot(): PetRenderSnapshot {
        val frame = when (state) {
            PetState.IDLE -> PetSpriteFrame.IDLE
            PetState.WALK -> if (walkToggle) PetSpriteFrame.WALK_1 else PetSpriteFrame.WALK_2
            PetState.FALL -> PetSpriteFrame.FALL
            PetState.DRAG -> PetSpriteFrame.DRAG
            PetState.SIT_ON_LEDGE -> PetSpriteFrame.SIT
        }
        return PetRenderSnapshot(
            x = xPx.roundToInt(),
            y = yPx.roundToInt(),
            state = state,
            direction = direction,
            frame = frame,
            mood = mood,
        )
    }

    private fun stepWalk(dt: Float) {
        val dirSign = if (direction == PetDirection.RIGHT) 1f else -1f
        xPx += dirSign * walkSpeedPxPerSec * dt

        if (xPx <= 0f) {
            xPx = 0f
            direction = PetDirection.RIGHT
        } else if (xPx >= maxX) {
            xPx = maxX
            direction = PetDirection.LEFT
        }

        walkFrameToggleAccumSec += dt
        if (walkFrameToggleAccumSec >= WALK_FRAME_INTERVAL_SEC) {
            walkFrameToggleAccumSec -= WALK_FRAME_INTERVAL_SEC
            walkToggle = !walkToggle
        }

        walkRemainingSec -= dt
        if (walkRemainingSec <= 0f) {
            walkRemainingSec = 0f
            state = PetState.IDLE
        }
    }

    private fun stepFall(dt: Float) {
        val prevBottom = yPx + petSizePx

        vyPxPerSec = (vyPxPerSec + gravityPxPerSec2 * dt).coerceAtMost(maxFallSpeedPxPerSec)
        vxPxPerSec *= (1f - AIR_DRAG_PER_SEC * dt).coerceAtLeast(0f)

        xPx += vxPxPerSec * dt
        yPx += vyPxPerSec * dt

        if (xPx <= 0f) {
            xPx = 0f
            if (vxPxPerSec < 0f) {
                vxPxPerSec = -vxPxPerSec * BOUNCE_X_DAMPING
                direction = PetDirection.RIGHT
            }
        } else if (xPx >= maxX) {
            xPx = maxX
            if (vxPxPerSec > 0f) {
                vxPxPerSec = -vxPxPerSec * BOUNCE_X_DAMPING
                direction = PetDirection.LEFT
            }
        }

        if (yPx < minY) {
            yPx = minY
            if (vyPxPerSec < 0f) {
                vyPxPerSec = 0f
            }
        }

        val ledge = activeLedge
        val nextBottom = yPx + petSizePx
        if (ledge != null && canStandOnLedge(ledge) && vyPxPerSec >= 0f) {
            val centerX = xPx + petSizePx * 0.5f
            val withinX = centerX >= ledge.left.toFloat() && centerX <= ledge.right.toFloat()
            val crossedTop = prevBottom <= ledge.top.toFloat() + ledgeTolerancePx &&
                nextBottom >= ledge.top.toFloat()
            if (withinX && crossedTop) {
                snapOntoLedge(ledge)
                return
            }
        }

        if (yPx >= maxY) {
            yPx = maxY
            vxPxPerSec = 0f
            vyPxPerSec = 0f
            state = PetState.IDLE
        }
    }

    private fun canStandOnLedge(ledge: LedgeBounds): Boolean {
        return ledge.width >= petSizePx &&
            ledge.top >= screenBounds.topInsetPx + (petSizePx / 2) &&
            ledge.top <= screenBounds.heightPx - screenBounds.bottomInsetPx
    }

    private fun snapOntoLedge(ledge: LedgeBounds) {
        val minLedgeX = (ledge.left.toFloat()).coerceIn(0f, maxX)
        val maxLedgeX = ((ledge.right - petSizePx).toFloat()).coerceIn(minLedgeX, maxX)
        xPx = xPx.coerceIn(minLedgeX, maxLedgeX)
        yPx = (ledge.top - petSizePx).toFloat().coerceIn(minY, maxY)
        vxPxPerSec = 0f
        vyPxPerSec = 0f
        state = PetState.SIT_ON_LEDGE
    }

    private fun launchHopOntoLedge(ledge: LedgeBounds) {
        val minTargetX = ledge.left.toFloat().coerceIn(0f, maxX)
        val maxTargetX = (ledge.right - petSizePx).toFloat().coerceIn(minTargetX, maxX)
        val targetX = ((ledge.left + ledge.right - petSizePx) * 0.5f).coerceIn(minTargetX, maxTargetX)
        val targetY = (ledge.top - petSizePx).toFloat().coerceIn(minY, maxY)

        val g = gravityPxPerSec2
        val clearance = HOP_CLEARANCE_DP * density
        val apexY = (minOf(yPx, targetY) - clearance).coerceAtLeast(minY)
        val rise = (yPx - apexY).coerceAtLeast(0f)
        val drop = (targetY - apexY).coerceAtLeast(1f)

        val vy0 = -sqrt(2f * g * rise)
        val tUp = if (g > 0f) -vy0 / g else 0f
        val tDown = if (g > 0f) sqrt(2f * drop / g) else 0.1f
        val flightSec = (tUp + tDown).coerceAtLeast(0.16f)

        val vx0 = ((targetX - xPx) / flightSec) * 1.06f
        vxPxPerSec = vx0.coerceIn(-maxThrowSpeedPxPerSec, maxThrowSpeedPxPerSec)
        vyPxPerSec = vy0
        if (abs(vxPxPerSec) > 5f) {
            direction = if (vxPxPerSec < 0f) PetDirection.LEFT else PetDirection.RIGHT
        }
        state = PetState.FALL
    }

    private fun clampPosition() {
        xPx = xPx.coerceIn(0f, maxX)
        yPx = yPx.coerceIn(minY, maxY)
    }

    companion object {
        private const val GRAVITY_DP_PER_SEC2 = 1600f
        private const val WALK_SPEED_DP_PER_SEC = 55f
        private const val MAX_FALL_SPEED_DP_PER_SEC = 1400f
        private const val MAX_THROW_SPEED_DP_PER_SEC = 1600f
        private const val BOUNCE_X_DAMPING = 0.55f
        private const val AIR_DRAG_PER_SEC = 0.35f
        private const val LEDGE_LAND_TOLERANCE_DP = 14f
        private const val HOP_CLEARANCE_DP = 36f
        private const val WALK_FRAME_INTERVAL_SEC = 0.22f
        private const val MIN_DT_SEC = 0.001f
        private const val MAX_DT_SEC = 0.1f
    }
}
