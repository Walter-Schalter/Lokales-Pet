package com.pixelpet.companion.engine

import com.pixelpet.companion.state.LedgeBounds
import com.pixelpet.companion.state.PetParkMode
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin state machine & 2D physics engine for the Micro-Companion.
 * Uses two unobtrusive resting park spots:
 *  1. Beside the front punch-hole camera in the status bar (CAMERA_LEFT / CAMERA_RIGHT)
 *  2. Half-peeking from the upper-third left or right display edge (SIDE_LEFT / SIDE_RIGHT)
 * Smoothly glides at 60 FPS between spots or onto detected EditText ledges, and stops at 0 FPS when docked.
 */
class PetEngine(
    petSizePx: Int,
    private val density: Float,
    initialBounds: PetScreenBounds,
    initialParkMode: PetParkMode = PetParkMode.ALTERNATING,
    private val behaviorPolicy: PetBehaviorPolicy = DefaultPetBehaviorPolicy(),
) {
    private enum class PendingEvent {
        NONE,
        BLINK_START,
        BLINK_END,
        TAP_TO_REACTION,
        EMOTE_END,
        AMBIENT_DECISION,
        PARK_SWITCH,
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

    var parkMode: PetParkMode = initialParkMode
        private set

    var currentParkSpot: PetParkSpot = defaultSpotForMode(initialParkMode)
        private set

    var state: PetState = PetState.IDLE
        private set

    var emotion: PetEmotion = PetEmotion.IDLE
        private set

    var direction: PetDirection = PetDirection.RIGHT
        private set

    var activeLedge: LedgeBounds? = null
        private set

    var isOnLedge: Boolean = false
        private set

    var isParachuteOpen: Boolean = false
        private set

    var isBlinking: Boolean = false
        private set

    var xPx: Float = 0f
        private set

    var yPx: Float = 0f
        private set

    var vxPxPerSec: Float = 0f
        private set

    var vyPxPerSec: Float = 0f
        private set

    private var sidePeekHeightFraction: Float = behaviorPolicy.nextSidePeekHeightFraction()
        .coerceIn(SIDE_PEEK_MIN_FRACTION, SIDE_PEEK_MAX_FRACTION)

    private var walkFrameAccumSec: Float = 0f
    private var walkCycleStep: Int = 0
    private var fallElapsedSec: Float = 0f

    private var glideStartX: Float = 0f
    private var glideStartY: Float = 0f
    private var glideTargetX: Float = 0f
    private var glideTargetY: Float = 0f
    private var glideTargetSpot: PetParkSpot = currentParkSpot
    private var glideDurationSec: Float = 0.45f
    private var glideElapsedSec: Float = 0f
    private var glideUseParachutePose: Boolean = false
    private var glideShowHappyOnLand: Boolean = false

    private var dismissedAutoHopLedge: LedgeBounds? = null

    private var emotePhase: EmotePhase = EmotePhase.NONE
    private var msUntilAmbientMs: Long = behaviorPolicy.nextAmbientDecisionDelayMs(PetState.IDLE)
    private var msUntilParkSwitchMs: Long = behaviorPolicy.nextParkSwitchDelayMs()
    private var pendingEvent: PendingEvent = PendingEvent.NONE
    private var pendingEventDelayMs: Long? = null

    private val minXDrag: Float
        get() = -(petSizePx * SIDE_PEEK_HIDDEN_RATIO)

    private val maxXDrag: Float
        get() = (screenBounds.widthPx - petSizePx * (1f - SIDE_PEEK_HIDDEN_RATIO)).coerceAtLeast(0f)

    private val maxY: Float
        get() = (screenBounds.heightPx - screenBounds.bottomInsetPx - petSizePx).coerceAtLeast(0).toFloat()

    private val gravityPxPerSec2: Float
        get() = GRAVITY_DP_PER_SEC2 * density

    private val maxFallSpeedPxPerSec: Float
        get() = MAX_FALL_SPEED_DP_PER_SEC * density

    private val maxThrowSpeedPxPerSec: Float
        get() = MAX_THROW_SPEED_DP_PER_SEC * density

    private val ledgeTolerancePx: Float
        get() = LEDGE_LAND_TOLERANCE_DP * density

    init {
        val (dockX, dockY) = computeParkCoordinates(currentParkSpot)
        xPx = dockX
        yPx = dockY
        direction = facingDirectionForSpot(currentParkSpot)
        state = PetState.IDLE
        emotion = PetEmotion.IDLE
        scheduleNextQuietEvent()
    }

    /**
     * Only WALKING, FALLING, and GLIDING run the 60 FPS Choreographer loop.
     * IDLE, PEEKING, READING, SLEEPING, and DRAGGING render at 0 FPS.
     */
    val isAnimating: Boolean
        get() = state == PetState.WALKING || state == PetState.FALLING || state == PetState.GLIDING

    fun nextScheduledEventDelayMs(): Long? = pendingEventDelayMs

    fun updateParkMode(newMode: PetParkMode) {
        if (parkMode == newMode) return
        parkMode = newMode

        if (state == PetState.DRAGGING || isOnLedge) {
            return
        }

        val spotAllowed = isSpotAllowedForMode(currentParkSpot, newMode)
        if (!spotAllowed) {
            val target = defaultSpotForMode(newMode)
            if (target == PetParkSpot.SIDE_LEFT || target == PetParkSpot.SIDE_RIGHT) {
                sidePeekHeightFraction = behaviorPolicy.nextSidePeekHeightFraction()
                    .coerceIn(SIDE_PEEK_MIN_FRACTION, SIDE_PEEK_MAX_FRACTION)
            }
            startGlideToParkSpot(target, useParachutePose = false, happyOnLand = false)
        } else {
            msUntilParkSwitchMs = behaviorPolicy.nextParkSwitchDelayMs()
            scheduleNextQuietEvent()
        }
    }

    fun updatePetSize(newPetSizePx: Int) {
        val clampedSize = newPetSizePx.coerceAtLeast(16)
        if (clampedSize == petSizePx) return

        val oldCenterX = xPx + petSizePx * 0.5f
        petSizePx = clampedSize

        val ledge = activeLedge
        if (isOnLedge && ledge != null && canStandOnLedge(ledge)) {
            xPx = oldCenterX - petSizePx * 0.5f
            snapOntoLedge(ledge, keepCurrentState = true)
        } else if (!isAnimating && state != PetState.DRAGGING) {
            val (dockX, dockY) = computeParkCoordinates(currentParkSpot)
            xPx = dockX
            yPx = dockY
        } else {
            clampDragPosition()
        }
    }

    fun updateScreenBounds(bounds: PetScreenBounds) {
        screenBounds = bounds
        val ledge = activeLedge
        if (isOnLedge && ledge != null && canStandOnLedge(ledge)) {
            snapOntoLedge(ledge, keepCurrentState = true)
            return
        }
        if (!isAnimating && state != PetState.DRAGGING) {
            val (dockX, dockY) = computeParkCoordinates(currentParkSpot)
            xPx = dockX
            yPx = dockY
            return
        }
        clampDragPosition()
    }

    fun updateActiveLedge(ledge: LedgeBounds?) {
        activeLedge = ledge

        if (ledge == null) {
            dismissedAutoHopLedge = null
            if (isOnLedge) {
                isOnLedge = false
                isBlinking = false
                emotePhase = EmotePhase.NONE
                val nextSpot = pickNextParkSpotAfterExcursion()
                startGlideToParkSpot(nextSpot, useParachutePose = false, happyOnLand = false)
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
                val nextSpot = pickNextParkSpotAfterExcursion()
                startGlideToParkSpot(nextSpot, useParachutePose = false, happyOnLand = false)
            }
            return
        }

        if ((state == PetState.IDLE || state == PetState.PEEKING || state == PetState.READING || state == PetState.SLEEPING) &&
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
        xPx = newXPx.coerceIn(minXDrag, maxXDrag)
        yPx = newYPx.coerceIn(0f, maxY)
        val dx = xPx - prevX
        if (abs(dx) > 1.5f) {
            direction = if (dx < 0f) PetDirection.LEFT else PetDirection.RIGHT
        }
    }

    /**
     * Snap-to-Edge on release: snaps smoothly to the nearest valid park spot (camera or left/right edge),
     * or lands on an active EditText ledge if released directly above it.
     */
    fun onDragEnd(throwVxPxPerSec: Float, throwVyPxPerSec: Float) {
        val clampedVx = throwVxPxPerSec.coerceIn(-maxThrowSpeedPxPerSec, maxThrowSpeedPxPerSec)
        val clampedVy = throwVyPxPerSec.coerceIn(-maxThrowSpeedPxPerSec, maxThrowSpeedPxPerSec)
        if (abs(clampedVx) > 20f) {
            direction = if (clampedVx < 0f) PetDirection.LEFT else PetDirection.RIGHT
        }

        val ledge = activeLedge
        if (ledge != null && canStandOnLedge(ledge)) {
            val centerX = xPx + petSizePx * 0.5f
            val aboveLedge = yPx + petSizePx <= ledge.top + ledgeTolerancePx &&
                yPx + petSizePx >= ledge.top - (140f * density)
            if (centerX >= ledge.left && centerX <= ledge.right && aboveLedge) {
                dismissedAutoHopLedge = null
                isOnLedge = false
                isParachuteOpen = true
                fallElapsedSec = 0f
                vxPxPerSec = clampedVx * 0.25f
                vyPxPerSec = clampedVy.coerceAtLeast(0f) * 0.25f
                emotion = PetEmotion.SURPRISED
                state = PetState.FALLING
                clearScheduledEvent()
                return
            }
        }

        // Project release position slightly along the throw vector for natural Snap-to-Edge feel
        val projectedX = (xPx + clampedVx * SNAP_THROW_BIAS_SEC).coerceIn(minXDrag, maxXDrag)
        val projectedY = (yPx + clampedVy * SNAP_THROW_BIAS_SEC).coerceIn(0f, maxY)

        // Update side-peek height fraction to the user's release height clamped into upper third (20%-35%)
        if (screenBounds.heightPx > 0) {
            val frac = projectedY / screenBounds.heightPx.toFloat()
            sidePeekHeightFraction = frac.coerceIn(SIDE_PEEK_MIN_FRACTION, SIDE_PEEK_MAX_FRACTION)
        }

        val nearestSpot = findNearestAllowedParkSpot(projectedX, projectedY)
        val wasThrown = hypot(clampedVx.toDouble(), clampedVy.toDouble()) > (220f * density)
        startGlideToParkSpot(
            spot = nearestSpot,
            useParachutePose = wasThrown,
            happyOnLand = wasThrown,
        )
    }

    fun onTapped() {
        if (state == PetState.DRAGGING || state == PetState.FALLING || state == PetState.GLIDING) return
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

        msUntilParkSwitchMs = (msUntilParkSwitchMs - firedDelay).coerceAtLeast(0L)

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

            PendingEvent.PARK_SWITCH -> {
                if (!isOnLedge && parkMode == PetParkMode.ALTERNATING) {
                    val nextSpot = pickAlternatingParkSpot()
                    startGlideToParkSpot(nextSpot, useParachutePose = false, happyOnLand = false)
                } else {
                    msUntilParkSwitchMs = behaviorPolicy.nextParkSwitchDelayMs()
                    scheduleNextQuietEvent()
                }
            }

            PendingEvent.AMBIENT_DECISION -> handleAmbientDecision()
            PendingEvent.NONE -> scheduleNextQuietEvent()
        }
    }

    fun step(dtSeconds: Float) {
        val dt = dtSeconds.coerceIn(MIN_DT_SEC, MAX_DT_SEC)
        when (state) {
            PetState.GLIDING -> stepGlide(dt)
            PetState.FALLING -> stepFall(dt)
            PetState.IDLE,
            PetState.WALKING,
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

    internal fun computeParkCoordinates(spot: PetParkSpot): Pair<Float, Float> {
        val cameraGapPx = CAMERA_GAP_DP * density
        val cutout = screenBounds.cutoutRect
        val fallbackCutoutHalfWidth = 18f * density
        val cutoutLeft = cutout?.left?.toFloat() ?: (screenBounds.widthPx * 0.5f - fallbackCutoutHalfWidth)
        val cutoutRight = cutout?.right?.toFloat() ?: (screenBounds.widthPx * 0.5f + fallbackCutoutHalfWidth)
        val cutoutCenterY = cutout?.centerY?.toFloat() ?: (screenBounds.topInsetPx * 0.5f).coerceAtLeast(petSizePx * 0.5f)
        val cameraY = (cutoutCenterY - petSizePx * 0.5f)
            .coerceIn(0f, maxOf(0f, screenBounds.topInsetPx.toFloat()))

        val sideY = (screenBounds.heightPx * sidePeekHeightFraction)
            .coerceIn(
                (screenBounds.heightPx * SIDE_PEEK_MIN_FRACTION),
                (screenBounds.heightPx * SIDE_PEEK_MAX_FRACTION).coerceAtMost(maxY),
            )

        return when (spot) {
            PetParkSpot.CAMERA_LEFT -> {
                val x = (cutoutLeft - cameraGapPx - petSizePx).coerceAtLeast(0f)
                x to cameraY
            }

            PetParkSpot.CAMERA_RIGHT -> {
                val maxCamX = (screenBounds.widthPx - petSizePx).coerceAtLeast(0).toFloat()
                val x = (cutoutRight + cameraGapPx).coerceAtMost(maxCamX)
                x to cameraY
            }

            PetParkSpot.SIDE_LEFT -> {
                val x = -(petSizePx * SIDE_PEEK_HIDDEN_RATIO)
                x to sideY
            }

            PetParkSpot.SIDE_RIGHT -> {
                val x = screenBounds.widthPx - petSizePx * (1f - SIDE_PEEK_HIDDEN_RATIO)
                x to sideY
            }
        }
    }

    private fun currentAppearance(): PetAppearance {
        val pose = when (state) {
            PetState.IDLE -> when (emotion) {
                PetEmotion.HAPPY -> PetPose.HAPPY
                PetEmotion.SHY -> PetPose.SHY
                else -> PetPose.IDLE
            }

            PetState.GLIDING -> when {
                glideUseParachutePose -> PetPose.FALLING
                else -> when (WALK_CYCLE_FRAMES[walkCycleStep % WALK_CYCLE_FRAMES.size]) {
                    0 -> PetPose.WALK_1
                    1 -> PetPose.WALK_2
                    else -> PetPose.WALK_3
                }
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

            PetState.PEEKING -> {
                if (!isOnLedge) {
                    // Return from brief camera peek back to leaning IDLE
                    state = PetState.IDLE
                    emotion = PetEmotion.IDLE
                    isBlinking = false
                    emotePhase = EmotePhase.NONE
                    msUntilAmbientMs = behaviorPolicy.nextAmbientDecisionDelayMs(PetState.IDLE)
                    scheduleNextQuietEvent()
                    return
                }
                applyAmbientActivity(behaviorPolicy.chooseNextIdleActivity(onLedge = true, parkSpot = currentParkSpot))
            }

            PetState.IDLE -> {
                applyAmbientActivity(behaviorPolicy.chooseNextIdleActivity(onLedge = false, parkSpot = currentParkSpot))
            }

            else -> Unit
        }
    }

    private fun applyAmbientActivity(activity: AmbientActivity) {
        when (activity) {
            AmbientActivity.READ -> {
                state = PetState.READING
                emotion = PetEmotion.IDLE
                isBlinking = false
                emotePhase = EmotePhase.NONE
                msUntilAmbientMs = behaviorPolicy.nextAmbientDecisionDelayMs(PetState.READING)
                scheduleNextQuietEvent()
            }

            AmbientActivity.SLEEP -> {
                state = PetState.SLEEPING
                emotion = PetEmotion.SLEEPY
                isBlinking = false
                emotePhase = EmotePhase.NONE
                msUntilAmbientMs = behaviorPolicy.nextAmbientDecisionDelayMs(PetState.SLEEPING)
                scheduleNextQuietEvent()
            }

            AmbientActivity.PEEK -> {
                state = PetState.PEEKING
                emotion = PetEmotion.CURIOUS
                isBlinking = false
                emotePhase = EmotePhase.NONE
                msUntilAmbientMs = behaviorPolicy.nextAmbientDecisionDelayMs(PetState.PEEKING)
                scheduleNextQuietEvent()
            }

            AmbientActivity.EMOTE_CURIOUS -> startTemporaryEmote(PetEmotion.CURIOUS)
            AmbientActivity.EMOTE_WINK -> startTemporaryEmote(PetEmotion.WINK)
            AmbientActivity.EMOTE_SHY -> startTemporaryEmote(PetEmotion.SHY)
            AmbientActivity.EMOTE_HAPPY -> startTemporaryEmote(PetEmotion.HAPPY)
        }
    }

    private fun startTemporaryEmote(targetEmotion: PetEmotion) {
        emotion = targetEmotion
        isBlinking = false
        emotePhase = EmotePhase.TEMPORARY_EMOTE
        scheduleNextQuietEvent()
    }

    private fun startGlideToParkSpot(
        spot: PetParkSpot,
        useParachutePose: Boolean,
        happyOnLand: Boolean,
    ) {
        val (targetX, targetY) = computeParkCoordinates(spot)
        glideStartX = xPx
        glideStartY = yPx
        glideTargetX = targetX
        glideTargetY = targetY
        glideTargetSpot = spot
        glideElapsedSec = 0f
        glideUseParachutePose = useParachutePose
        glideShowHappyOnLand = happyOnLand

        val dist = hypot((targetX - xPx).toDouble(), (targetY - yPx).toDouble()).toFloat()
        val speedPxPerSec = (if (useParachutePose) GLIDE_PARACHUTE_SPEED_DP else GLIDE_SPEED_DP) * density
        glideDurationSec = (dist / speedPxPerSec).coerceIn(MIN_GLIDE_DURATION_SEC, MAX_GLIDE_DURATION_SEC)

        if (abs(targetX - xPx) > 2f) {
            direction = if (targetX < xPx) PetDirection.LEFT else PetDirection.RIGHT
        }

        isOnLedge = false
        isParachuteOpen = useParachutePose
        isBlinking = false
        emotePhase = EmotePhase.NONE
        emotion = if (useParachutePose) PetEmotion.SURPRISED else PetEmotion.CURIOUS
        walkFrameAccumSec = 0f
        walkCycleStep = 0
        vxPxPerSec = 0f
        vyPxPerSec = 0f
        state = PetState.GLIDING
        clearScheduledEvent()
    }

    private fun stepGlide(dt: Float) {
        glideElapsedSec += dt
        val t = (glideElapsedSec / glideDurationSec).coerceIn(0f, 1f)
        // Smooth cubic ease-out for silky 60 FPS arrival
        val eased = 1f - (1f - t) * (1f - t) * (1f - t)

        xPx = glideStartX + (glideTargetX - glideStartX) * eased
        yPx = glideStartY + (glideTargetY - glideStartY) * eased

        if (glideUseParachutePose && t > 0.35f && emotion == PetEmotion.SURPRISED) {
            emotion = PetEmotion.CURIOUS
        }

        walkFrameAccumSec += dt
        if (walkFrameAccumSec >= WALK_FRAME_INTERVAL_SEC) {
            walkFrameAccumSec -= WALK_FRAME_INTERVAL_SEC
            walkCycleStep = (walkCycleStep + 1) % WALK_CYCLE_FRAMES.size
        }

        if (t >= 1f) {
            xPx = glideTargetX
            yPx = glideTargetY
            currentParkSpot = glideTargetSpot
            direction = facingDirectionForSpot(currentParkSpot)
            isParachuteOpen = false
            isOnLedge = false
            isBlinking = false
            state = PetState.IDLE
            msUntilParkSwitchMs = behaviorPolicy.nextParkSwitchDelayMs()
            if (glideShowHappyOnLand) {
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

    private fun stepFall(dt: Float) {
        val prevBottom = yPx + petSizePx
        fallElapsedSec += dt

        val activeGravity = if (isParachuteOpen && vyPxPerSec >= 0f) {
            PARACHUTE_GRAVITY_DP_PER_SEC2 * density
        } else {
            gravityPxPerSec2
        }
        val activeMaxFall = if (isParachuteOpen && vyPxPerSec >= 0f) {
            PARACHUTE_MAX_FALL_SPEED_DP_PER_SEC * density
        } else {
            maxFallSpeedPxPerSec
        }

        vyPxPerSec = (vyPxPerSec + activeGravity * dt).coerceAtMost(activeMaxFall)
        vxPxPerSec *= (1f - AIR_DRAG_PER_SEC * dt).coerceAtLeast(0f)

        val swayOffset = if (isParachuteOpen && vyPxPerSec >= 0f) {
            sin(fallElapsedSec * PARACHUTE_SWAY_FREQ_RAD) * (PARACHUTE_SWAY_SPEED_DP * density) * dt
        } else {
            0f
        }

        xPx = (xPx + vxPxPerSec * dt + swayOffset).coerceIn(0f, (screenBounds.widthPx - petSizePx).coerceAtLeast(0).toFloat())
        yPx = (yPx + vyPxPerSec * dt).coerceAtLeast(0f)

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

        // If the ledge disappeared or was missed, glide smoothly back to nearest park spot instead of sitting at bottom
        if (yPx >= maxY) {
            val nearest = findNearestAllowedParkSpot(xPx, yPx)
            startGlideToParkSpot(nearest, useParachutePose = false, happyOnLand = false)
        }
    }

    private fun canStandOnLedge(ledge: LedgeBounds): Boolean {
        return ledge.width >= petSizePx &&
            ledge.top >= screenBounds.topInsetPx + (petSizePx / 2) &&
            ledge.top <= screenBounds.heightPx - screenBounds.bottomInsetPx
    }

    private fun snapOntoLedge(ledge: LedgeBounds, keepCurrentState: Boolean) {
        val maxScreenX = (screenBounds.widthPx - petSizePx).coerceAtLeast(0).toFloat()
        val minLedgeX = ledge.left.toFloat().coerceIn(0f, maxScreenX)
        val maxLedgeX = (ledge.right - petSizePx).toFloat().coerceIn(minLedgeX, maxScreenX)
        xPx = xPx.coerceIn(minLedgeX, maxLedgeX)
        yPx = (ledge.top - petSizePx).toFloat().coerceIn(0f, maxY)
        vxPxPerSec = 0f
        vyPxPerSec = 0f
        isOnLedge = true
        isParachuteOpen = false

        if (!keepCurrentState || state == PetState.FALLING || state == PetState.GLIDING) {
            state = PetState.PEEKING
            emotion = PetEmotion.IDLE
            isBlinking = false
            emotePhase = EmotePhase.NONE
            msUntilAmbientMs = behaviorPolicy.nextAmbientDecisionDelayMs(PetState.PEEKING)
            scheduleNextQuietEvent()
        }
    }

    private fun launchHopOntoLedge(ledge: LedgeBounds) {
        val maxScreenX = (screenBounds.widthPx - petSizePx).coerceAtLeast(0).toFloat()
        val minTargetX = ledge.left.toFloat().coerceIn(0f, maxScreenX)
        val maxTargetX = (ledge.right - petSizePx).toFloat().coerceIn(minTargetX, maxScreenX)
        val targetX = ((ledge.left + ledge.right - petSizePx) * 0.5f).coerceIn(minTargetX, maxTargetX)
        val targetY = (ledge.top - petSizePx).toFloat().coerceIn(0f, maxY)

        val g = gravityPxPerSec2
        val clearance = HOP_CLEARANCE_DP * density
        val apexY = (minOf(yPx, targetY) - clearance).coerceAtLeast(0f)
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

    private fun allowedSpotsForMode(mode: PetParkMode): List<PetParkSpot> {
        return when (mode) {
            PetParkMode.ALTERNATING -> listOf(
                PetParkSpot.CAMERA_LEFT,
                PetParkSpot.CAMERA_RIGHT,
                PetParkSpot.SIDE_LEFT,
                PetParkSpot.SIDE_RIGHT,
            )

            PetParkMode.CAMERA_ONLY -> listOf(PetParkSpot.CAMERA_LEFT, PetParkSpot.CAMERA_RIGHT)
            PetParkMode.SIDE_ONLY -> listOf(PetParkSpot.SIDE_LEFT, PetParkSpot.SIDE_RIGHT)
        }
    }

    private fun isSpotAllowedForMode(spot: PetParkSpot, mode: PetParkMode): Boolean {
        return spot in allowedSpotsForMode(mode)
    }

    private fun defaultSpotForMode(mode: PetParkMode): PetParkSpot {
        return when (mode) {
            PetParkMode.ALTERNATING, PetParkMode.CAMERA_ONLY -> PetParkSpot.CAMERA_RIGHT
            PetParkMode.SIDE_ONLY -> PetParkSpot.SIDE_RIGHT
        }
    }

    private fun findNearestAllowedParkSpot(px: Float, py: Float): PetParkSpot {
        val candidates = allowedSpotsForMode(parkMode)
        return candidates.minByOrNull { spot ->
            val (sx, sy) = computeParkCoordinates(spot)
            hypot((sx - px).toDouble(), (sy - py).toDouble())
        } ?: defaultSpotForMode(parkMode)
    }

    private fun pickAlternatingParkSpot(): PetParkSpot {
        return when (currentParkSpot) {
            PetParkSpot.CAMERA_LEFT, PetParkSpot.CAMERA_RIGHT -> {
                sidePeekHeightFraction = behaviorPolicy.nextSidePeekHeightFraction()
                    .coerceIn(SIDE_PEEK_MIN_FRACTION, SIDE_PEEK_MAX_FRACTION)
                if (currentParkSpot == PetParkSpot.CAMERA_LEFT) PetParkSpot.SIDE_LEFT else PetParkSpot.SIDE_RIGHT
            }

            PetParkSpot.SIDE_LEFT -> PetParkSpot.CAMERA_RIGHT
            PetParkSpot.SIDE_RIGHT -> PetParkSpot.CAMERA_LEFT
        }
    }

    private fun pickNextParkSpotAfterExcursion(): PetParkSpot {
        return when (parkMode) {
            PetParkMode.ALTERNATING -> pickAlternatingParkSpot()
            PetParkMode.CAMERA_ONLY -> if (xPx < screenBounds.widthPx * 0.5f) {
                PetParkSpot.CAMERA_LEFT
            } else {
                PetParkSpot.CAMERA_RIGHT
            }

            PetParkMode.SIDE_ONLY -> {
                sidePeekHeightFraction = behaviorPolicy.nextSidePeekHeightFraction()
                    .coerceIn(SIDE_PEEK_MIN_FRACTION, SIDE_PEEK_MAX_FRACTION)
                if (xPx < screenBounds.widthPx * 0.5f) PetParkSpot.SIDE_LEFT else PetParkSpot.SIDE_RIGHT
            }
        }
    }

    private fun facingDirectionForSpot(spot: PetParkSpot): PetDirection {
        return when (spot) {
            PetParkSpot.SIDE_LEFT, PetParkSpot.CAMERA_RIGHT -> PetDirection.RIGHT
            PetParkSpot.SIDE_RIGHT, PetParkSpot.CAMERA_LEFT -> PetDirection.LEFT
        }
    }

    private fun scheduleNextQuietEvent() {
        if (isAnimating || state == PetState.DRAGGING) {
            clearScheduledEvent()
            return
        }

        if (state == PetState.SLEEPING) {
            if (!isOnLedge && parkMode == PetParkMode.ALTERNATING && msUntilParkSwitchMs <= msUntilAmbientMs) {
                pendingEvent = PendingEvent.PARK_SWITCH
                pendingEventDelayMs = msUntilParkSwitchMs.coerceAtLeast(500L)
            } else {
                pendingEvent = PendingEvent.AMBIENT_DECISION
                pendingEventDelayMs = msUntilAmbientMs.coerceAtLeast(500L)
            }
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
                val switchDue = !isOnLedge && parkMode == PetParkMode.ALTERNATING &&
                    msUntilParkSwitchMs <= blinkDelay && msUntilParkSwitchMs <= msUntilAmbientMs
                when {
                    switchDue -> {
                        pendingEvent = PendingEvent.PARK_SWITCH
                        pendingEventDelayMs = msUntilParkSwitchMs.coerceAtLeast(300L)
                    }

                    msUntilAmbientMs <= blinkDelay -> {
                        pendingEvent = PendingEvent.AMBIENT_DECISION
                        pendingEventDelayMs = msUntilAmbientMs.coerceAtLeast(300L)
                    }

                    else -> {
                        pendingEvent = PendingEvent.BLINK_START
                        pendingEventDelayMs = blinkDelay
                    }
                }
            }
        }
    }

    private fun clearScheduledEvent() {
        pendingEvent = PendingEvent.NONE
        pendingEventDelayMs = null
    }

    private fun clampDragPosition() {
        xPx = xPx.coerceIn(minXDrag, maxXDrag)
        yPx = yPx.coerceIn(0f, maxY)
    }

    companion object {
        private const val CAMERA_GAP_DP = 4f
        private const val SIDE_PEEK_HIDDEN_RATIO = 0.45f
        private const val SIDE_PEEK_MIN_FRACTION = 0.20f
        private const val SIDE_PEEK_MAX_FRACTION = 0.35f

        private const val GLIDE_SPEED_DP = 320f
        private const val GLIDE_PARACHUTE_SPEED_DP = 240f
        private const val MIN_GLIDE_DURATION_SEC = 0.28f
        private const val MAX_GLIDE_DURATION_SEC = 1.15f
        private const val SNAP_THROW_BIAS_SEC = 0.14f

        private const val GRAVITY_DP_PER_SEC2 = 1600f
        private const val MAX_FALL_SPEED_DP_PER_SEC = 1400f
        private const val PARACHUTE_GRAVITY_DP_PER_SEC2 = 420f
        private const val PARACHUTE_MAX_FALL_SPEED_DP_PER_SEC = 180f
        private const val PARACHUTE_SWAY_FREQ_RAD = 3.8f
        private const val PARACHUTE_SWAY_SPEED_DP = 20f

        private const val MAX_THROW_SPEED_DP_PER_SEC = 1600f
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
