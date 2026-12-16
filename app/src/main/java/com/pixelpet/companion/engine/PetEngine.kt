package com.pixelpet.companion.engine

import com.pixelpet.companion.state.LedgeBounds
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin state machine & 2D physics engine for the Micro-Companion.
 * Handles 3-frame walking, ledge peeking, sleeping, reading, slow parachute descent,
 * tap/grab reactions, discrete blinking, and dynamic live resizing at 0 FPS when resting.
 */
class PetEngine(
    petSizePx: Int,
    private val density: Float,
    initialBounds: PetScreenBounds,
    private val behaviorPolicy: PetBehaviorPolicy = DefaultPetBehaviorPolicy(),
) {
    private enum class PendingEvent {
        NONE,
        BLINK_START,
        BLINK_END,
        TAP_TO_REACTION,
        EMOTE_END,
        AMBIENT_DECISION,
    }

    private enum class EmotePhase {
        NONE,
        TAP_SURPRISE,
        TEMPORARY_EMOTE,
    }

    var petSizePx: Int = petSizePx.coerceAtLeast(16)
        private set

    var screenBounds: PetScreenBounds = initialBounds
        private set

    var state: PetState = PetState.FALLING
        private set

    var emotion: PetEmotion = PetEmotion.CURIOUS
        private set

    var direction: PetDirection = PetDirection.RIGHT
        private set

    var activeLedge: LedgeBounds? = null
        private set

    var isOnLedge: Boolean = false
        private set

    var isParachuteOpen: Boolean = true
        private set

    var isBlinking: Boolean = false
        private set

    var xPx: Float = ((initialBounds.widthPx - this.petSizePx) / 2f).coerceAtLeast(0f)
        private set

    var yPx: Float = initialBounds.topInsetPx.toFloat() + (48f * density)
        private set

    var vxPxPerSec: Float = 0f
        private set

    var vyPxPerSec: Float = 0f
        private set

    private var walkRemainingSec: Float = 0f
    private var walkFrameAccumSec: Float = 0f
    private var walkCycleStep: Int = 0
    private var fallElapsedSec: Float = 0f

    private var dismissedAutoHopLedge: LedgeBounds? = null

    private var emotePhase: EmotePhase = EmotePhase.NONE
    private var msUntilAmbientMs: Long = behaviorPolicy.nextAmbientDecisionDelayMs(PetState.IDLE)
    private var pendingEvent: PendingEvent = PendingEvent.NONE
    private var pendingEventDelayMs: Long? = null

    private val minY: Float
        get() = screenBounds.topInsetPx.toFloat().coerceAtMost(maxY)

    private val maxX: Float
        get() = (screenBounds.widthPx - petSizePx).coerceAtLeast(0).toFloat()

    private val maxY: Float
        get() = (screenBounds.heightPx - screenBounds.bottomInsetPx - petSizePx).coerceAtLeast(0).toFloat()

    private val gravityPxPerSec2: Float
        get() = GRAVITY_DP_PER_SEC2 * density

    private val parachuteGravityPxPerSec2: Float
        get() = PARACHUTE_GRAVITY_DP_PER_SEC2 * density

    private val maxFallSpeedPxPerSec: Float
        get() = MAX_FALL_SPEED_DP_PER_SEC * density

    private val parachuteMaxFallSpeedPxPerSec: Float
        get() = PARACHUTE_MAX_FALL_SPEED_DP_PER_SEC * density

    private val walkSpeedPxPerSec: Float
        get() = WALK_SPEED_DP_PER_SEC * density

    private val maxThrowSpeedPxPerSec: Float
        get() = MAX_THROW_SPEED_DP_PER_SEC * density

    private val ledgeTolerancePx: Float
        get() = LEDGE_LAND_TOLERANCE_DP * density

    init {
        clampPosition()
    }

    /**
     * Only WALKING and FALLING run the ~14 FPS loop.
     * IDLE, PEEKING, READING, SLEEPING, and DRAGGING render at 0 FPS.
     */
    val isAnimating: Boolean
        get() = state == PetState.WALKING || state == PetState.FALLING

    fun nextScheduledEventDelayMs(): Long? = pendingEventDelayMs

    fun updatePetSize(newPetSizePx: Int) {
        val clampedSize = newPetSizePx.coerceAtLeast(16)
        if (clampedSize == petSizePx) return

        val oldCenterX = xPx + petSizePx * 0.5f
        val oldBottomY = yPx + petSizePx
        petSizePx = clampedSize

        val ledge = activeLedge
        if (isOnLedge && ledge != null && canStandOnLedge(ledge)) {
            xPx = oldCenterX - petSizePx * 0.5f
            snapOntoLedge(ledge, keepCurrentState = true)
        } else {
            xPx = oldCenterX - petSizePx * 0.5f
            yPx = oldBottomY - petSizePx
            clampPosition()
        }
    }

    fun updateScreenBounds(bounds: PetScreenBounds) {
        screenBounds = bounds
        val ledge = activeLedge
        if (isOnLedge && ledge != null && canStandOnLedge(ledge)) {
            snapOntoLedge(ledge, keepCurrentState = true)
            return
        }
        clampPosition()
    }

    fun updateActiveLedge(ledge: LedgeBounds?) {
        activeLedge = ledge

        if (ledge == null) {
            dismissedAutoHopLedge = null
            if (isOnLedge) {
                isOnLedge = false
                isBlinking = false
                emotePhase = EmotePhase.NONE
                emotion = PetEmotion.CURIOUS
                isParachuteOpen = true
                fallElapsedSec = 0f
                state = PetState.FALLING
                vxPxPerSec = 0f
                vyPxPerSec = 0f
                clearScheduledEvent()
            }
            return
        }

        if (dismissedAutoHopLedge != null && !ledge.isSimilarTo(dismissedAutoHopLedge)) {
            dismissedAutoHopLedge = null
        }

        if (state == PetState.DRAGGING) {
            return
        }

        if (isOnLedge) {
            if (canStandOnLedge(ledge)) {
                snapOntoLedge(ledge, keepCurrentState = true)
            } else {
                isOnLedge = false
                isParachuteOpen = true
                fallElapsedSec = 0f
                state = PetState.FALLING
                vxPxPerSec = 0f
                vyPxPerSec = 0f
                clearScheduledEvent()
            }
            return
        }

        if ((state == PetState.IDLE || state == PetState.WALKING || state == PetState.READING || state == PetState.SLEEPING) &&
            canStandOnLedge(ledge) &&
            !ledge.isSimilarTo(dismissedAutoHopLedge)
        ) {
            launchHopOntoLedge(ledge)
        }
    }

    fun onTouchDown() {
        isBlinking = false
        if (state == PetState.SLEEPING) {
            state = if (isOnLedge) PetState.PEEKING else PetState.IDLE
        }
        emotion = PetEmotion.SURPRISED
        emotePhase = EmotePhase.TAP_SURPRISE
        clearScheduledEvent()
    }

    fun onDragStart() {
        if (isOnLedge && activeLedge != null) {
            dismissedAutoHopLedge = activeLedge
        }
        isOnLedge = false
        isParachuteOpen = false
        isBlinking = false
        emotePhase = EmotePhase.NONE
        state = PetState.DRAGGING
        emotion = PetEmotion.SURPRISED
        vxPxPerSec = 0f
        vyPxPerSec = 0f
        clearScheduledEvent()
    }

    fun onDragMove(newXPx: Float, newYPx: Float) {
        if (state != PetState.DRAGGING) {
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
        val ledge = activeLedge
        if (ledge != null && yPx + petSizePx < ledge.top) {
            dismissedAutoHopLedge = null
        }
        isOnLedge = false
        isParachuteOpen = true
        fallElapsedSec = 0f
        isBlinking = false
        emotePhase = EmotePhase.NONE
        emotion = PetEmotion.SURPRISED
        state = PetState.FALLING
        clearScheduledEvent()
    }

    fun onTapped() {
        if (state == PetState.DRAGGING || state == PetState.FALLING) return
        if (state == PetState.SLEEPING) {
            state = if (isOnLedge) PetState.PEEKING else PetState.IDLE
        } else if (state == PetState.WALKING) {
            state = PetState.IDLE
        }
        isBlinking = false
        emotion = PetEmotion.SURPRISED
        emotePhase = EmotePhase.TAP_SURPRISE
        scheduleNextQuietEvent()
    }

    fun onScheduledEventFired() {
        val fired = pendingEvent
        val firedDelay = pendingEventDelayMs ?: 0L
        pendingEvent = PendingEvent.NONE
        pendingEventDelayMs = null

        if (isAnimating || state == PetState.DRAGGING) return

        when (fired) {
            PendingEvent.BLINK_START -> {
                msUntilAmbientMs = (msUntilAmbientMs - firedDelay).coerceAtLeast(0L)
                isBlinking = true
                scheduleNextQuietEvent()
            }

            PendingEvent.BLINK_END -> {
                msUntilAmbientMs = (msUntilAmbientMs - firedDelay).coerceAtLeast(0L)
                isBlinking = false
                scheduleNextQuietEvent()
            }

            PendingEvent.TAP_TO_REACTION -> {
                emotion = behaviorPolicy.chooseTapReactionEmotion()
                emotePhase = EmotePhase.TEMPORARY_EMOTE
                scheduleNextQuietEvent()
            }

            PendingEvent.EMOTE_END -> {
                emotion = PetEmotion.IDLE
                emotePhase = EmotePhase.NONE
                msUntilAmbientMs = behaviorPolicy.nextAmbientDecisionDelayMs(state)
                scheduleNextQuietEvent()
            }

            PendingEvent.AMBIENT_DECISION -> handleAmbientDecision()
            PendingEvent.NONE -> scheduleNextQuietEvent()
        }
    }

    fun step(dtSeconds: Float) {
        val dt = dtSeconds.coerceIn(MIN_DT_SEC, MAX_DT_SEC)
        when (state) {
            PetState.WALKING -> stepWalk(dt)
            PetState.FALLING -> stepFall(dt)
            PetState.IDLE,
            PetState.PEEKING,
            PetState.READING,
            PetState.SLEEPING,
            PetState.DRAGGING -> Unit
        }
    }

    fun snapshot(): PetRenderSnapshot {
        return PetRenderSnapshot(
            x = xPx.roundToInt(),
            y = yPx.roundToInt(),
            state = state,
            direction = direction,
            appearance = currentAppearance(),
        )
    }

    private fun currentAppearance(): PetAppearance {
        val pose = when (state) {
            PetState.IDLE -> when (emotion) {
                PetEmotion.HAPPY -> PetPose.HAPPY
                PetEmotion.SHY -> PetPose.SHY
                else -> PetPose.IDLE
            }

            PetState.WALKING -> when (WALK_CYCLE_FRAMES[walkCycleStep % WALK_CYCLE_FRAMES.size]) {
                0 -> PetPose.WALK_1
                1 -> PetPose.WALK_2
                else -> PetPose.WALK_3
            }

            PetState.PEEKING -> PetPose.PEEKING
            PetState.SLEEPING -> PetPose.SLEEPING
            PetState.FALLING -> if (isParachuteOpen) PetPose.FALLING else PetPose.IDLE
            PetState.READING -> PetPose.READING
            PetState.DRAGGING -> PetPose.DRAGGING
        }

        val resolvedEmotion = when (state) {
            PetState.SLEEPING -> PetEmotion.SLEEPY
            PetState.DRAGGING -> PetEmotion.SURPRISED
            else -> emotion
        }

        val showZzz = state == PetState.SLEEPING || resolvedEmotion == PetEmotion.SLEEPY
        return PetAppearance(
            pose = pose,
            emotion = resolvedEmotion,
            isBlinking = isBlinking && state != PetState.SLEEPING && state != PetState.DRAGGING,
            showZzz = showZzz,
        )
    }

    private fun handleAmbientDecision() {
        when (state) {
            PetState.SLEEPING, PetState.READING -> {
                state = if (isOnLedge) PetState.PEEKING else PetState.IDLE
                emotion = PetEmotion.IDLE
                isBlinking = false
                emotePhase = EmotePhase.NONE
                msUntilAmbientMs = behaviorPolicy.nextAmbientDecisionDelayMs(state)
                scheduleNextQuietEvent()
                return
            }

            PetState.IDLE, PetState.PEEKING -> {
                when (behaviorPolicy.chooseNextIdleActivity(onLedge = isOnLedge)) {
                    AmbientActivity.WALK -> {
                        if (!isOnLedge) {
                            startWalking()
                            return
                        }
                    }

                    AmbientActivity.READ -> {
                        state = PetState.READING
                        emotion = PetEmotion.IDLE
                        isBlinking = false
                        emotePhase = EmotePhase.NONE
                        msUntilAmbientMs = behaviorPolicy.nextAmbientDecisionDelayMs(PetState.READING)
                        scheduleNextQuietEvent()
                        return
                    }

                    AmbientActivity.SLEEP -> {
                        state = PetState.SLEEPING
                        emotion = PetEmotion.SLEEPY
                        isBlinking = false
                        emotePhase = EmotePhase.NONE
                        msUntilAmbientMs = behaviorPolicy.nextAmbientDecisionDelayMs(PetState.SLEEPING)
                        scheduleNextQuietEvent()
                        return
                    }

                    AmbientActivity.EMOTE_CURIOUS -> startTemporaryEmote(PetEmotion.CURIOUS)
                    AmbientActivity.EMOTE_WINK -> startTemporaryEmote(PetEmotion.WINK)
                    AmbientActivity.EMOTE_SHY -> startTemporaryEmote(PetEmotion.SHY)
                    AmbientActivity.EMOTE_HAPPY -> startTemporaryEmote(PetEmotion.HAPPY)
                }
            }

            else -> Unit
        }
    }

    private fun startWalking() {
        direction = behaviorPolicy.nextWalkDirection(direction, xPx.roundToInt(), maxX.roundToInt())
        walkRemainingSec = behaviorPolicy.nextWalkDurationSec()
        walkFrameAccumSec = 0f
        walkCycleStep = 0
        isBlinking = false
        emotePhase = EmotePhase.NONE
        emotion = PetEmotion.IDLE
        state = PetState.WALKING
        clearScheduledEvent()
    }

    private fun startTemporaryEmote(targetEmotion: PetEmotion) {
        emotion = targetEmotion
        isBlinking = false
        emotePhase = EmotePhase.TEMPORARY_EMOTE
        scheduleNextQuietEvent()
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

        walkFrameAccumSec += dt
        if (walkFrameAccumSec >= WALK_FRAME_INTERVAL_SEC) {
            walkFrameAccumSec -= WALK_FRAME_INTERVAL_SEC
            walkCycleStep = (walkCycleStep + 1) % WALK_CYCLE_FRAMES.size
        }

        walkRemainingSec -= dt
        if (walkRemainingSec <= 0f) {
            walkRemainingSec = 0f
            state = PetState.IDLE
            emotion = PetEmotion.IDLE
            emotePhase = EmotePhase.NONE
            msUntilAmbientMs = behaviorPolicy.nextAmbientDecisionDelayMs(PetState.IDLE)
            scheduleNextQuietEvent()
        }
    }

    private fun stepFall(dt: Float) {
        val prevBottom = yPx + petSizePx
        fallElapsedSec += dt

        val useSlowParachute = isParachuteOpen && vyPxPerSec >= 0f
        val activeGravity = if (useSlowParachute) parachuteGravityPxPerSec2 else gravityPxPerSec2
        val activeMaxFall = if (useSlowParachute) parachuteMaxFallSpeedPxPerSec else maxFallSpeedPxPerSec
        val activeDrag = if (useSlowParachute) PARACHUTE_AIR_DRAG_PER_SEC else AIR_DRAG_PER_SEC

        vyPxPerSec = (vyPxPerSec + activeGravity * dt).coerceAtMost(activeMaxFall)
        vxPxPerSec *= (1f - activeDrag * dt).coerceAtLeast(0f)

        val swayOffset = if (useSlowParachute) {
            sin(fallElapsedSec * PARACHUTE_SWAY_FREQ_RAD) * (PARACHUTE_SWAY_SPEED_DP * density) * dt
        } else {
            0f
        }

        xPx += vxPxPerSec * dt + swayOffset
        yPx += vyPxPerSec * dt

        if (isParachuteOpen && vyPxPerSec >= 0f && fallElapsedSec >= 0.45f && emotion == PetEmotion.SURPRISED) {
            emotion = PetEmotion.CURIOUS
        }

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
                snapOntoLedge(ledge, keepCurrentState = false)
                return
            }
        }

        if (yPx >= maxY) {
            val landedWithParachute = isParachuteOpen
            yPx = maxY
            vxPxPerSec = 0f
            vyPxPerSec = 0f
            isOnLedge = false
            isParachuteOpen = false
            isBlinking = false
            state = PetState.IDLE
            if (landedWithParachute) {
                emotion = PetEmotion.HAPPY
                emotePhase = EmotePhase.TEMPORARY_EMOTE
            } else {
                emotion = PetEmotion.IDLE
                emotePhase = EmotePhase.NONE
                msUntilAmbientMs = behaviorPolicy.nextAmbientDecisionDelayMs(PetState.IDLE)
            }
            scheduleNextQuietEvent()
        }
    }

    private fun canStandOnLedge(ledge: LedgeBounds): Boolean {
        return ledge.width >= petSizePx &&
            ledge.top >= screenBounds.topInsetPx + (petSizePx / 2) &&
            ledge.top <= screenBounds.heightPx - screenBounds.bottomInsetPx
    }

    private fun snapOntoLedge(ledge: LedgeBounds, keepCurrentState: Boolean) {
        val minLedgeX = ledge.left.toFloat().coerceIn(0f, maxX)
        val maxLedgeX = (ledge.right - petSizePx).toFloat().coerceIn(minLedgeX, maxX)
        xPx = xPx.coerceIn(minLedgeX, maxLedgeX)
        yPx = (ledge.top - petSizePx).toFloat().coerceIn(minY, maxY)
        vxPxPerSec = 0f
        vyPxPerSec = 0f
        isOnLedge = true
        isParachuteOpen = false

        if (!keepCurrentState || state == PetState.FALLING || state == PetState.WALKING) {
            state = PetState.PEEKING
            emotion = PetEmotion.IDLE
            isBlinking = false
            emotePhase = EmotePhase.NONE
            msUntilAmbientMs = behaviorPolicy.nextAmbientDecisionDelayMs(PetState.PEEKING)
            scheduleNextQuietEvent()
        }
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
        isOnLedge = false
        isParachuteOpen = false
        isBlinking = false
        emotePhase = EmotePhase.NONE
        emotion = PetEmotion.CURIOUS
        fallElapsedSec = 0f
        state = PetState.FALLING
        clearScheduledEvent()
    }

    private fun scheduleNextQuietEvent() {
        if (isAnimating || state == PetState.DRAGGING) {
            clearScheduledEvent()
            return
        }

        if (state == PetState.SLEEPING) {
            pendingEvent = PendingEvent.AMBIENT_DECISION
            pendingEventDelayMs = msUntilAmbientMs.coerceAtLeast(500L)
            return
        }

        when {
            isBlinking -> {
                pendingEvent = PendingEvent.BLINK_END
                pendingEventDelayMs = BLINK_DURATION_MS
            }

            emotePhase == EmotePhase.TAP_SURPRISE -> {
                pendingEvent = PendingEvent.TAP_TO_REACTION
                pendingEventDelayMs = TAP_SURPRISE_DURATION_MS
            }

            emotePhase == EmotePhase.TEMPORARY_EMOTE -> {
                pendingEvent = PendingEvent.EMOTE_END
                pendingEventDelayMs = TEMPORARY_EMOTE_DURATION_MS
            }

            else -> {
                val blinkDelay = behaviorPolicy.nextBlinkDelayMs()
                if (msUntilAmbientMs <= blinkDelay) {
                    pendingEvent = PendingEvent.AMBIENT_DECISION
                    pendingEventDelayMs = msUntilAmbientMs.coerceAtLeast(300L)
                } else {
                    pendingEvent = PendingEvent.BLINK_START
                    pendingEventDelayMs = blinkDelay
                }
            }
        }
    }

    private fun clearScheduledEvent() {
        pendingEvent = PendingEvent.NONE
        pendingEventDelayMs = null
    }

    private fun clampPosition() {
        xPx = xPx.coerceIn(0f, maxX)
        yPx = yPx.coerceIn(minY, maxY)
    }

    companion object {
        private const val GRAVITY_DP_PER_SEC2 = 1600f
        private const val MAX_FALL_SPEED_DP_PER_SEC = 1400f
        private const val PARACHUTE_GRAVITY_DP_PER_SEC2 = 420f
        private const val PARACHUTE_MAX_FALL_SPEED_DP_PER_SEC = 180f
        private const val PARACHUTE_AIR_DRAG_PER_SEC = 2.4f
        private const val PARACHUTE_SWAY_FREQ_RAD = 3.8f
        private const val PARACHUTE_SWAY_SPEED_DP = 20f

        private const val WALK_SPEED_DP_PER_SEC = 50f
        private const val MAX_THROW_SPEED_DP_PER_SEC = 1600f
        private const val BOUNCE_X_DAMPING = 0.55f
        private const val AIR_DRAG_PER_SEC = 0.35f
        private const val LEDGE_LAND_TOLERANCE_DP = 14f
        private const val HOP_CLEARANCE_DP = 36f
        private const val WALK_FRAME_INTERVAL_SEC = 0.115f // ~8.7 FPS retro sprite cadence

        private const val BLINK_DURATION_MS = 140L
        private const val TAP_SURPRISE_DURATION_MS = 500L
        private const val TEMPORARY_EMOTE_DURATION_MS = 1_600L

        private const val MIN_DT_SEC = 0.001f
        private const val MAX_DT_SEC = 0.1f

        private val WALK_CYCLE_FRAMES = intArrayOf(0, 1, 2, 1)
    }
}
