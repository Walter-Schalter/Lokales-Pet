package com.pixelpet.companion.engine

import com.pixelpet.companion.state.AppCategory
import com.pixelpet.companion.state.AppCategoryClassifier
import com.pixelpet.companion.state.KeyboardBounds
import com.pixelpet.companion.state.LedgeBounds
import com.pixelpet.companion.state.PetParkMode
import com.pixelpet.companion.state.PetSettings
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Pure Kotlin Phase 2 Free-Roam State Machine, Smart-Dodge Physics, and Animation Engine.
 * Zero Android dependencies so every kinematic, priority, stamina, and behavior rule is JVM-testable.
 */
class PetEngine(
    petSizePx: Int,
    private val density: Float,
    initialBounds: PetScreenBounds,
    initialSettings: PetSettings = PetSettings(),
    private val director: BehaviorDirector = BehaviorDirector(),
    private val random: Random = Random.Default,
) {
    private enum class PendingEvent {
        NONE,
        BLINK_START,
        BLINK_END,
        TAP_TO_REACTION,
        EMOTE_END,
        VISUAL_REFRESH,
        AMBIENT_DECISION,
        STATE_COMPLETE,
    }

    private enum class EmotePhase {
        NONE,
        TAP_SURPRISE,
        TEMPORARY_EMOTE,
    }

    private enum class AnnoyedPhase {
        ANNOYED_LOOK,
        DART_TO_CAMERA,
        HIDING_AT_CAMERA,
    }

    private enum class RarePhase {
        CAMERA_SLIP_APPROACH,
        CAMERA_SLIP_DROP,
        CAMERA_SLIP_HANG,
        CAMERA_SLIP_RECOVER,
        INSECT_WATCH,
        INSECT_HOP,
        COFFEE_SIP,
        TOWER_BUILD,
        TOWER_SHOCK,
        FISHING_APPROACH,
        FISHING_WAIT,
    }

    private enum class TransitionFinishMode {
        LAND_IDLE,
        START_RARE_HANG,
        START_RARE_FISHING,
        LAND_EDGE_AFTER_FALL,
    }

    var petSizePx: Int = petSizePx.coerceAtLeast(16)
        private set

    var screenBounds: PetScreenBounds = initialBounds
        private set

    var settings: PetSettings = initialSettings.normalized()
        private set

    val parkMode: PetParkMode
        get() = settings.parkMode

    var currentEdge: PetEdge = PetEdge.TOP
        private set

    var currentParkSpot: PetParkSpot = defaultSpotForMode(settings.parkMode)
        private set

    var state: PetState = PetState.IDLE
        private set

    var emotion: PetEmotion = PetEmotion.IDLE
        private set

    var direction: PetDirection = PetDirection.RIGHT
        private set

    var activeLedge: LedgeBounds? = null
        private set

    var keyboardBounds: KeyboardBounds? = null
        private set

    var isOnLedge: Boolean = false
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

    var activeMicroActivity: MicroActivityType? = null
        private set

    var activeRareEvent: RareEventType? = null
        private set

    var keyboardSubMode: KeyboardSubMode = KeyboardSubMode.BONGO_POUND
        private set

    var typingStaminaSec: Float = 0f
        private set

    private var clockMs: Long = 0L

    // Context inputs
    private var isPasswordFocused: Boolean = false
    private var isMusicActive: Boolean = false
    private var batteryPercent: Int = 100
    private var isCharging: Boolean = false
    private var foregroundPackage: String? = null
    private var appCategory: AppCategory = AppCategory.GENERAL
    private var isSystemStatusBarHidden: Boolean = false
    private var hourOfDay: Int = 12
    private var minuteOfHour: Int = 0

    // One-shot trigger flags consumed by BehaviorDirector
    private var pendingShake: Boolean = false
    private var pendingPowerConnected: Boolean = false
    private var pendingDoomscroll: Boolean = false

    // Temporary modifiers & timers
    private var sidePeekHeightFraction: Float = director.nextSidePeekHeightFraction()
        .coerceIn(SIDE_PEEK_MIN_FRACTION, SIDE_PEEK_MAX_FRACTION)
    private var scrollDimUntilMs: Long = -1L
    private var pettedHeartUntilMs: Long = -1L
    private var lastTypingImpulseMs: Long = -100_000L
    private var typingStreakStartMs: Long = -1L
    private var prevTypingImpulseForStreakMs: Long = -1L
    private var exhaustedUntilMs: Long = -1L
    private var keySprintCooldownUntilMs: Long = -1L
    private val recentKeystrokeMs = ArrayDeque<Long>()
    private val recentTapTimestampsMs = ArrayDeque<Long>()
    private var bongoLeftActive: Boolean = false

    // Animation & transit motion state
    private var walkFrameAccumSec: Float = 0f
    private var walkCycleStep: Int = 0
    private var stationaryAccumSec: Float = 0f
    private var propFrame: Int = 0
    private var lookDirection: EyeLookDirection = EyeLookDirection.CENTER

    private var transitStartX: Float = 0f
    private var transitStartY: Float = 0f
    private var transitTargetX: Float = 0f
    private var transitTargetY: Float = 0f
    private var transitDurationSec: Float = 0.5f
    private var transitElapsedSec: Float = 0f
    private var transitArcHeightPx: Float = 0f
    private var transitTargetSpot: PetParkSpot = currentParkSpot
    private var transitTargetEdge: PetEdge = PetEdge.TOP
    private var transitFinishMode: TransitionFinishMode = TransitionFinishMode.LAND_IDLE
    private var transitShowHappyOnLand: Boolean = false

    private var fallElapsedSec: Float = 0f
    private var fallLandToSideAfterDrop: Boolean = false
    private var dismissedAutoHopLedge: LedgeBounds? = null

    private var stateElapsedSec: Float = 0f
    private var stateTargetDurationSec: Float = 0f
    private var microActivityEndMs: Long = -1L
    private var batteryChargeEndMs: Long = -1L
    private var dizzyEndMs: Long = -1L
    private var doomscrollEndMs: Long = -1L
    private var annoyedPhase: AnnoyedPhase = AnnoyedPhase.ANNOYED_LOOK
    private var annoyedPhaseEndMs: Long = -1L
    private var rarePhase: RarePhase = RarePhase.COFFEE_SIP
    private var rarePhaseEndMs: Long = -1L
    private var rareReturnX: Float = 0f
    private var rareReturnY: Float = 0f

    private var emotePhase: EmotePhase = EmotePhase.NONE
    private var msUntilAmbientMs: Long = 0L
    private var pendingEvent: PendingEvent = PendingEvent.NONE
    private var pendingEventDelayMs: Long? = null

    private val minXDrag: Float
        get() = -(petSizePx * SIDE_PEEK_HIDDEN_RATIO)

    private val maxXDrag: Float
        get() = (screenBounds.widthPx - petSizePx * (1f - SIDE_PEEK_HIDDEN_RATIO)).coerceAtLeast(0f)

    private val maxScreenX: Float
        get() = (screenBounds.widthPx - petSizePx).coerceAtLeast(0).toFloat()

    private val maxY: Float
        get() = (screenBounds.heightPx - screenBounds.bottomInsetPx - petSizePx).coerceAtLeast(0).toFloat()

    /**
     * Smart-Dodge: bottom 25% left/right is the thumb zone; never linger there.
     */
    private val safeSideMaxY: Float
        get() = ((screenBounds.heightPx * THUMB_ZONE_START_FRACTION) - petSizePx)
            .coerceIn(topEdgeY, maxY)

    private val topEdgeY: Float
        get() {
            val cutout = screenBounds.cutoutRect
            val cutoutCenterY = cutout?.centerY?.toFloat()
                ?: (screenBounds.topInsetPx * 0.5f).coerceAtLeast(petSizePx * 0.5f)
            return (cutoutCenterY - petSizePx * 0.5f)
                .coerceIn(0f, maxOf(0f, screenBounds.topInsetPx.toFloat()))
        }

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
        currentEdge = edgeForSpot(currentParkSpot)
        direction = facingDirectionForSpot(currentParkSpot)
        state = PetState.IDLE
        emotion = PetEmotion.IDLE
        msUntilAmbientMs = director.nextRestDurationMs(
            activityLevel = settings.activityLevel,
            isNight = isNightActive(),
            state = PetState.IDLE,
        )
        scheduleNextQuietEvent()
    }

    val loopMode: LoopMode
        get() = when (state) {
            PetState.HIDDEN_FULLSCREEN -> LoopMode.STOPPED_0_FPS

            PetState.ROAMING_EDGE,
            PetState.CLIMBING,
            PetState.SLIDING,
            PetState.CROSSING_ROPE,
            PetState.CROSSING_PARACHUTE,
            PetState.CROSSING_SPRINT,
            PetState.FALLING,
            PetState.BATTERY_CHARGE,
            PetState.BATTERY_LOW -> LoopMode.ACTIVE_60_FPS

            PetState.KEYBOARD_TYPING -> if (keyboardSubMode == KeyboardSubMode.KEY_SPRINT) {
                LoopMode.ACTIVE_60_FPS
            } else {
                LoopMode.STATIONARY_7_FPS
            }

            PetState.ANNOYED_HIDE -> when (annoyedPhase) {
                AnnoyedPhase.ANNOYED_LOOK -> LoopMode.STATIONARY_7_FPS
                AnnoyedPhase.DART_TO_CAMERA -> LoopMode.ACTIVE_60_FPS
                AnnoyedPhase.HIDING_AT_CAMERA -> LoopMode.EVENT_DRIVEN
            }

            PetState.RARE_EVENT -> when (rarePhase) {
                RarePhase.CAMERA_SLIP_APPROACH,
                RarePhase.CAMERA_SLIP_DROP,
                RarePhase.CAMERA_SLIP_RECOVER,
                RarePhase.INSECT_HOP,
                RarePhase.FISHING_APPROACH -> LoopMode.ACTIVE_60_FPS

                else -> LoopMode.STATIONARY_7_FPS
            }

            PetState.MICRO_ACTIVITY,
            PetState.MUSIC_VIBING,
            PetState.READING,
            PetState.UI_PERCH,
            PetState.KEYBOARD_EXHAUSTED,
            PetState.DOOMSCROLL_SHOCK,
            PetState.DIZZY,
            PetState.VIDEO_POPCORN -> LoopMode.STATIONARY_7_FPS

            PetState.IDLE,
            PetState.SLEEPING,
            PetState.PASSWORD_HIDE,
            PetState.DRAGGING -> LoopMode.EVENT_DRIVEN
        }

    val isAnimating: Boolean
        get() = loopMode == LoopMode.ACTIVE_60_FPS

    fun nextScheduledEventDelayMs(): Long? {
        return if (loopMode == LoopMode.EVENT_DRIVEN) pendingEventDelayMs else null
    }

    // --- Live Settings & Environment Updates ---

    fun updateSettings(newSettings: PetSettings, nowMs: Long = clockMs) {
        val normalized = newSettings.normalized()
        val oldSettings = settings
        settings = normalized
        clockMs = maxOf(clockMs, nowMs)

        if (oldSettings.parkMode != normalized.parkMode &&
            state != PetState.DRAGGING &&
            state != PetState.HIDDEN_FULLSCREEN &&
            state != PetState.PASSWORD_HIDE &&
            !isOnLedge
        ) {
            if (!isSpotAllowedForMode(currentParkSpot, normalized.parkMode)) {
                val target = defaultSpotForMode(normalized.parkMode)
                if (target == PetParkSpot.SIDE_LEFT || target == PetParkSpot.SIDE_RIGHT) {
                    sidePeekHeightFraction = director.nextSidePeekHeightFraction()
                        .coerceIn(SIDE_PEEK_MIN_FRACTION, SIDE_PEEK_MAX_FRACTION)
                }
                startEdgeTransitionToSpot(target, PetState.ROAMING_EDGE, happyOnLand = false)
            }
        }

        if (!normalized.musicHeadphonesEnabled && state == PetState.MUSIC_VIBING) {
            transitionToIdleAtCurrentSpot()
        }
        if (!normalized.keyboardModeEnabled &&
            (state == PetState.KEYBOARD_TYPING || state == PetState.KEYBOARD_EXHAUSTED)
        ) {
            resetKeyboardTypingState()
            startEdgeTransitionToSpot(findNearestAllowedParkSpot(xPx, yPx), PetState.CROSSING_SPRINT)
        }
        if (!normalized.microAndRareEventsEnabled &&
            (state == PetState.MICRO_ACTIVITY || state == PetState.RARE_EVENT)
        ) {
            transitionToIdleAtCurrentSpot()
        }

        evaluatePriorityTriggers(clockMs)
        if (loopMode == LoopMode.EVENT_DRIVEN && pendingEvent == PendingEvent.NONE) {
            scheduleNextQuietEvent()
        }
    }

    fun updateParkMode(newMode: PetParkMode, nowMs: Long = clockMs) {
        updateSettings(settings.copy(parkMode = newMode), nowMs)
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
        } else if (state == PetState.KEYBOARD_TYPING || state == PetState.KEYBOARD_EXHAUSTED) {
            val kb = keyboardBounds
            if (kb != null && keyboardSubMode == KeyboardSubMode.BONGO_POUND) {
                xPx = xPx.coerceIn(kb.left.toFloat(), (kb.right - petSizePx).toFloat().coerceAtLeast(kb.left.toFloat()))
                yPx = (kb.top - petSizePx).toFloat().coerceIn(0f, maxY)
            }
        } else if (!isAnimating && state != PetState.DRAGGING && state != PetState.VIDEO_POPCORN) {
            val (dockX, dockY) = computeParkCoordinates(currentParkSpot)
            xPx = dockX
            yPx = dockY
        } else {
            clampPositionToScreen()
        }
    }

    fun updateScreenBounds(bounds: PetScreenBounds, nowMs: Long = clockMs) {
        screenBounds = bounds
        clockMs = maxOf(clockMs, nowMs)

        if (evaluatePriorityTriggers(clockMs)) return

        val ledge = activeLedge
        if (isOnLedge && ledge != null && canStandOnLedge(ledge)) {
            snapOntoLedge(ledge, keepCurrentState = true)
            return
        }
        if (state == PetState.VIDEO_POPCORN) {
            placeInPortraitPopcornCorner()
            return
        }
        if (!isAnimating && state != PetState.DRAGGING &&
            state != PetState.KEYBOARD_TYPING && state != PetState.KEYBOARD_EXHAUSTED
        ) {
            val (dockX, dockY) = computeParkCoordinates(currentParkSpot)
            xPx = dockX
            yPx = dockY
            return
        }
        clampPositionToScreen()
    }

    fun updateActiveLedge(ledge: LedgeBounds?, nowMs: Long = clockMs) {
        activeLedge = ledge
        clockMs = maxOf(clockMs, nowMs)

        if (ledge == null) {
            dismissedAutoHopLedge = null
            if (isOnLedge) {
                isOnLedge = false
                isBlinking = false
                emotePhase = EmotePhase.NONE
                val nextSpot = pickNextParkSpotAfterExcursion()
                startEdgeTransitionToSpot(nextSpot, PetState.ROAMING_EDGE, happyOnLand = false)
            }
            return
        }

        if (dismissedAutoHopLedge != null && !ledge.isSimilarTo(dismissedAutoHopLedge)) {
            dismissedAutoHopLedge = null
        }

        if (state == PetState.DRAGGING ||
            state == PetState.HIDDEN_FULLSCREEN ||
            state == PetState.PASSWORD_HIDE ||
            state == PetState.KEYBOARD_TYPING ||
            state == PetState.KEYBOARD_EXHAUSTED
        ) {
            return
        }

        if (isOnLedge) {
            if (canStandOnLedge(ledge)) {
                snapOntoLedge(ledge, keepCurrentState = true)
            } else {
                isOnLedge = false
                val nextSpot = pickNextParkSpotAfterExcursion()
                startEdgeTransitionToSpot(nextSpot, PetState.ROAMING_EDGE, happyOnLand = false)
            }
        }
    }

    fun updateKeyboardBounds(bounds: KeyboardBounds?, nowMs: Long = clockMs) {
        val wasVisible = keyboardBounds != null
        keyboardBounds = bounds
        clockMs = maxOf(clockMs, nowMs)

        if (bounds == null && wasVisible) {
            resetKeyboardTypingState()
            if (state == PetState.KEYBOARD_TYPING || state == PetState.KEYBOARD_EXHAUSTED) {
                val target = findNearestAllowedParkSpot(xPx, yPx)
                startEdgeTransitionToSpot(target, PetState.CROSSING_SPRINT, happyOnLand = false)
                return
            }
        } else if (bounds != null && (state == PetState.KEYBOARD_TYPING || state == PetState.KEYBOARD_EXHAUSTED)) {
            if (keyboardSubMode == KeyboardSubMode.BONGO_POUND || state == PetState.KEYBOARD_EXHAUSTED) {
                placeOnKeyboardTopEdge(bounds)
            }
        }

        evaluatePriorityTriggers(clockMs)
    }

    fun setPasswordFieldFocused(focused: Boolean, nowMs: Long = clockMs) {
        if (isPasswordFocused == focused) return
        isPasswordFocused = focused
        clockMs = maxOf(clockMs, nowMs)

        if (focused) {
            evaluatePriorityTriggers(clockMs)
        } else if (state == PetState.PASSWORD_HIDE) {
            transitionToIdleAtCurrentSpot()
            evaluatePriorityTriggers(clockMs)
        }
    }

    fun updateForegroundContext(
        packageName: String?,
        statusBarHidden: Boolean,
        nowMs: Long = clockMs,
    ) {
        foregroundPackage = packageName
        appCategory = AppCategoryClassifier.classify(packageName)
        isSystemStatusBarHidden = statusBarHidden
        clockMs = maxOf(clockMs, nowMs)
        evaluatePriorityTriggers(clockMs)
    }

    fun updateAudioState(musicActive: Boolean, nowMs: Long = clockMs) {
        val wasMusic = isMusicActive
        isMusicActive = musicActive
        clockMs = maxOf(clockMs, nowMs)

        if (!musicActive && state == PetState.MUSIC_VIBING) {
            transitionToIdleAtCurrentSpot()
            return
        }

        if (!wasMusic && musicActive && settings.musicHeadphonesEnabled && canAutoReactToMusic()) {
            director.recordAction(DirectedAction.StartMusicVibing, clockMs)
            startMusicVibing(clockMs)
        }
    }

    fun updateBatteryState(
        percent: Int,
        charging: Boolean,
        justConnectedPower: Boolean = false,
        nowMs: Long = clockMs,
    ) {
        batteryPercent = percent.coerceIn(0, 100)
        isCharging = charging
        clockMs = maxOf(clockMs, nowMs)
        if (justConnectedPower) {
            pendingPowerConnected = true
        } else if (charging && state == PetState.BATTERY_LOW) {
            transitionToIdleAtCurrentSpot()
        }
        evaluatePriorityTriggers(clockMs)
    }

    fun updateTimeOfDay(hour: Int, minute: Int) {
        hourOfDay = hour.coerceIn(0, 23)
        minuteOfHour = minute.coerceIn(0, 59)
    }

    fun onShakeDetected(nowMs: Long = clockMs) {
        clockMs = maxOf(clockMs, nowMs)
        if (!settings.shakeReactionEnabled) return
        pendingShake = true
        evaluatePriorityTriggers(clockMs)
    }

    fun onTypingImpulse(nowMs: Long = clockMs) {
        clockMs = maxOf(clockMs, nowMs)
        if (isPasswordFocused || state == PetState.PASSWORD_HIDE) {
            return
        }
        lastTypingImpulseMs = clockMs

        if (!settings.keyboardModeEnabled || state == PetState.HIDDEN_FULLSCREEN) {
            return
        }
        if (keyboardBounds == null) {
            return
        }

        recentKeystrokeMs.addLast(clockMs)
        while (recentKeystrokeMs.isNotEmpty() && clockMs - recentKeystrokeMs.first() > KEY_SPRINT_WINDOW_MS) {
            recentKeystrokeMs.removeFirst()
        }

        if (typingStreakStartMs < 0L || clockMs - prevTypingImpulseForStreakMs > TYPING_STREAK_BREAK_MS) {
            typingStreakStartMs = clockMs
            typingStaminaSec = 0.25f
        } else {
            val streakSec = (clockMs - typingStreakStartMs) / 1000f
            typingStaminaSec = maxOf(typingStaminaSec + 0.25f, streakSec)
        }
        prevTypingImpulseForStreakMs = clockMs

        if (state == PetState.KEYBOARD_EXHAUSTED) {
            return
        }

        if (typingStaminaSec >= KEYBOARD_EXHAUSTED_SEC) {
            startKeyboardExhausted(clockMs)
            return
        }

        bongoLeftActive = !bongoLeftActive
        if (state != PetState.KEYBOARD_TYPING) {
            startKeyboardTyping(clockMs)
        } else if (keyboardSubMode == KeyboardSubMode.BONGO_POUND &&
            recentKeystrokeMs.size >= KEY_SPRINT_IMPULSE_THRESHOLD &&
            clockMs >= keySprintCooldownUntilMs
        ) {
            startKeyboardSprint(clockMs)
        }
    }

    fun onScrollObserved(nowMs: Long = clockMs, isDoomscrollBurst: Boolean = false) {
        clockMs = maxOf(clockMs, nowMs)
        scrollDimUntilMs = clockMs + SCROLL_DIM_DURATION_MS

        // Smart-Dodge: if sitting on a UI ledge that just scrolled away, drop surprised to nearest side edge
        if (state == PetState.UI_PERCH || isOnLedge) {
            isOnLedge = false
            dismissedAutoHopLedge = activeLedge
            fallLandToSideAfterDrop = true
            fallElapsedSec = 0f
            vxPxPerSec = if (xPx < screenBounds.widthPx * 0.5f) -60f * density else 60f * density
            vyPxPerSec = -40f * density
            emotion = PetEmotion.SURPRISED
            state = PetState.FALLING
            clearScheduledEvent()
        }

        if (isDoomscrollBurst) {
            pendingDoomscroll = true
            evaluatePriorityTriggers(clockMs)
        } else if (loopMode == LoopMode.EVENT_DRIVEN) {
            scheduleNextQuietEvent()
        }
    }

    // --- Touch Interactions ---

    fun onTouchDown(nowMs: Long = clockMs) {
        clockMs = maxOf(clockMs, nowMs)
        if (isTouchLocked()) return
        isBlinking = false
        if (state == PetState.SLEEPING || state == PetState.MICRO_ACTIVITY || state == PetState.READING) {
            state = PetState.IDLE
        }
        emotion = PetEmotion.SURPRISED
        emotePhase = EmotePhase.TAP_SURPRISE
        if (loopMode == LoopMode.EVENT_DRIVEN) {
            scheduleNextQuietEvent()
        }
    }

    fun onPetted(nowMs: Long = clockMs) {
        clockMs = maxOf(clockMs, nowMs)
        if (isTouchLocked()) return

        recentTapTimestampsMs.clear()
        isBlinking = false
        emotePhase = EmotePhase.NONE
        if (state == PetState.SLEEPING || state == PetState.MICRO_ACTIVITY ||
            state == PetState.READING || state == PetState.ANNOYED_HIDE
        ) {
            state = PetState.IDLE
        }
        emotion = PetEmotion.SHY
        pettedHeartUntilMs = clockMs + PETTED_HEART_DURATION_MS
        if (loopMode == LoopMode.EVENT_DRIVEN) {
            msUntilAmbientMs = maxOf(msUntilAmbientMs, PETTED_HEART_DURATION_MS + 1_500L)
            scheduleNextQuietEvent()
        }
    }

    fun onTapped(nowMs: Long = clockMs) {
        clockMs = maxOf(clockMs, nowMs)
        if (isTouchLocked() || state == PetState.DRAGGING || isAnimating) return

        recentTapTimestampsMs.addLast(clockMs)
        while (recentTapTimestampsMs.isNotEmpty() && clockMs - recentTapTimestampsMs.first() > ANNOYED_TAP_WINDOW_MS) {
            recentTapTimestampsMs.removeFirst()
        }

        if (recentTapTimestampsMs.size >= ANNOYED_TAP_COUNT) {
            recentTapTimestampsMs.clear()
            startAnnoyedHide(clockMs)
            return
        }

        if (state == PetState.SLEEPING || state == PetState.MICRO_ACTIVITY || state == PetState.READING) {
            state = PetState.IDLE
        }
        isBlinking = false
        emotion = PetEmotion.SURPRISED
        emotePhase = EmotePhase.TAP_SURPRISE
        if (loopMode == LoopMode.EVENT_DRIVEN) {
            scheduleNextQuietEvent()
        }
    }

    fun onDragStart(nowMs: Long = clockMs) {
        clockMs = maxOf(clockMs, nowMs)
        if (isTouchLocked()) return
        if (isOnLedge && activeLedge != null) {
            dismissedAutoHopLedge = activeLedge
        }
        recentTapTimestampsMs.clear()
        isOnLedge = false
        fallLandToSideAfterDrop = false
        isBlinking = false
        emotePhase = EmotePhase.NONE
        activeMicroActivity = null
        activeRareEvent = null
        state = PetState.DRAGGING
        emotion = PetEmotion.SURPRISED
        vxPxPerSec = 0f
        vyPxPerSec = 0f
        clearScheduledEvent()
    }

    fun onDragMove(newXPx: Float, newYPx: Float) {
        if (isTouchLocked()) return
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

    fun onDragEnd(throwVxPxPerSec: Float, throwVyPxPerSec: Float, nowMs: Long = clockMs) {
        clockMs = maxOf(clockMs, nowMs)
        if (state != PetState.DRAGGING) return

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
                fallLandToSideAfterDrop = false
                fallElapsedSec = 0f
                vxPxPerSec = clampedVx * 0.25f
                vyPxPerSec = clampedVy.coerceAtLeast(0f) * 0.25f
                emotion = PetEmotion.SURPRISED
                state = PetState.FALLING
                clearScheduledEvent()
                return
            }
        }

        val projectedX = (xPx + clampedVx * SNAP_THROW_BIAS_SEC).coerceIn(minXDrag, maxXDrag)
        val projectedY = (yPx + clampedVy * SNAP_THROW_BIAS_SEC).coerceIn(0f, safeSideMaxY)

        if (screenBounds.heightPx > 0) {
            val frac = projectedY / screenBounds.heightPx.toFloat()
            sidePeekHeightFraction = frac.coerceIn(SIDE_PEEK_MIN_FRACTION, SIDE_PEEK_MAX_FRACTION)
        }

        val nearestSpot = findNearestAllowedParkSpot(projectedX, projectedY)
        val speed = hypot(clampedVx.toDouble(), clampedVy.toDouble()).toFloat()
        val wasThrown = speed > 220f * density || abs(yPx - computeParkCoordinates(nearestSpot).second) > 80f * density

        startEdgeTransitionToSpot(
            spot = nearestSpot,
            targetState = if (wasThrown) PetState.CROSSING_PARACHUTE else PetState.ROAMING_EDGE,
            happyOnLand = wasThrown,
        )
    }

    // --- Event / Frame Ticks ---

    fun onScheduledEventFired(nowMs: Long = -1L) {
        val fired = pendingEvent
        val firedDelay = pendingEventDelayMs ?: 0L
        pendingEvent = PendingEvent.NONE
        pendingEventDelayMs = null

        clockMs = if (nowMs >= 0L) maxOf(clockMs, nowMs) else clockMs + firedDelay

        if (loopMode != LoopMode.EVENT_DRIVEN) return

        if (state == PetState.ANNOYED_HIDE && annoyedPhase == AnnoyedPhase.HIDING_AT_CAMERA) {
            val exitSpot = if (direction == PetDirection.LEFT) PetParkSpot.CAMERA_LEFT else PetParkSpot.CAMERA_RIGHT
            startEdgeTransitionToSpot(exitSpot, PetState.ROAMING_EDGE, happyOnLand = false)
            return
        }

        if (scrollDimUntilMs in 0..clockMs) {
            scrollDimUntilMs = -1L
        }
        if (pettedHeartUntilMs in 0..clockMs) {
            pettedHeartUntilMs = -1L
            if (emotion == PetEmotion.SHY) {
                emotion = PetEmotion.IDLE
            }
        }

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
                emotion = director.chooseTapReactionEmotion()
                emotePhase = EmotePhase.TEMPORARY_EMOTE
                scheduleNextQuietEvent()
            }

            PendingEvent.EMOTE_END -> {
                emotion = PetEmotion.IDLE
                emotePhase = EmotePhase.NONE
                msUntilAmbientMs = director.nextRestDurationMs(settings.activityLevel, isNightActive(), state)
                scheduleNextQuietEvent()
            }

            PendingEvent.VISUAL_REFRESH -> {
                msUntilAmbientMs = (msUntilAmbientMs - firedDelay).coerceAtLeast(0L)
                scheduleNextQuietEvent()
            }

            PendingEvent.AMBIENT_DECISION,
            PendingEvent.STATE_COMPLETE,
            PendingEvent.NONE -> {
                if (!evaluatePriorityTriggers(clockMs)) {
                    runAutonomousDecision(clockMs)
                }
            }
        }
    }

    /**
     * 60 FPS active motion step. Also handles smooth stamina decay / state completion.
     */
    fun step(dtSeconds: Float, nowMs: Long = -1L) {
        val dt = dtSeconds.coerceIn(MIN_DT_SEC, MAX_DT_SEC)
        clockMs = if (nowMs >= 0L) maxOf(clockMs, nowMs) else clockMs + (dt * 1000f).roundToLong().coerceAtLeast(1L)

        updatePassiveTimers(dt, clockMs)
        if (evaluatePriorityTriggers(clockMs)) return

        when (state) {
            PetState.ROAMING_EDGE,
            PetState.CLIMBING,
            PetState.SLIDING,
            PetState.CROSSING_ROPE,
            PetState.CROSSING_PARACHUTE,
            PetState.CROSSING_SPRINT -> stepTransit(dt)

            PetState.FALLING -> stepFall(dt)
            PetState.BATTERY_LOW -> stepBatteryLow(dt)
            PetState.BATTERY_CHARGE -> stepBatteryCharge(dt)
            PetState.KEYBOARD_TYPING -> if (keyboardSubMode == KeyboardSubMode.KEY_SPRINT) stepTransit(dt)
            PetState.ANNOYED_HIDE -> if (annoyedPhase == AnnoyedPhase.DART_TO_CAMERA) stepTransit(dt)
            PetState.RARE_EVENT -> stepRareEventMotion(dt)
            else -> Unit
        }
    }

    /**
     * 6-8 FPS stationary animation tick (no WindowManager.updateViewLayout needed).
     */
    fun stepStationaryFrame(dtSeconds: Float, nowMs: Long = -1L) {
        val dt = dtSeconds.coerceIn(MIN_DT_SEC, MAX_STATIONARY_DT_SEC)
        clockMs = if (nowMs >= 0L) maxOf(clockMs, nowMs) else clockMs + (dt * 1000f).roundToLong().coerceAtLeast(1L)

        updatePassiveTimers(dt, clockMs)
        if (evaluatePriorityTriggers(clockMs)) return

        stateElapsedSec += dt
        stationaryAccumSec += dt
        if (stationaryAccumSec >= STATIONARY_FRAME_INTERVAL_SEC) {
            stationaryAccumSec -= STATIONARY_FRAME_INTERVAL_SEC
            propFrame++
        }

        when (state) {
            PetState.MICRO_ACTIVITY -> stepStationaryMicroActivity()
            PetState.MUSIC_VIBING -> if (clockMs >= microActivityEndMs) finishStationaryToIdle()
            PetState.READING -> if (clockMs >= microActivityEndMs) finishStationaryToIdle()
            PetState.UI_PERCH -> if (clockMs >= microActivityEndMs) finishUiPerchToEdge()
            PetState.KEYBOARD_TYPING -> stepStationaryKeyboard(dt)
            PetState.KEYBOARD_EXHAUSTED -> stepStationaryExhausted()
            PetState.DOOMSCROLL_SHOCK -> stepStationaryDoomscroll()
            PetState.DIZZY -> if (clockMs >= dizzyEndMs) transitionToIdleAtCurrentSpot()
            PetState.ANNOYED_HIDE -> stepStationaryAnnoyed()
            PetState.RARE_EVENT -> stepStationaryRareEvent()
            PetState.VIDEO_POPCORN -> Unit
            else -> Unit
        }
    }

    fun snapshot(): PetRenderSnapshot {
        val appearance = currentAppearance()
        val isScrollDimmed = scrollDimUntilMs > clockMs
        val isAnnoyedHiding = state == PetState.ANNOYED_HIDE && annoyedPhase == AnnoyedPhase.HIDING_AT_CAMERA
        val isKeySprint = state == PetState.KEYBOARD_TYPING && keyboardSubMode == KeyboardSubMode.KEY_SPRINT

        var alphaMult = 1f
        if (isKeySprint) {
            alphaMult = minOf(alphaMult, KEY_SPRINT_ALPHA)
        }
        if (isScrollDimmed && state != PetState.DRAGGING && state != PetState.HIDDEN_FULLSCREEN) {
            alphaMult = minOf(alphaMult, SCROLL_DIM_ALPHA)
        }
        if (isAnnoyedHiding) {
            alphaMult = minOf(alphaMult, ANNOYED_HIDE_ALPHA)
        }

        val sizeScale = if (state == PetState.VIDEO_POPCORN) VIDEO_POPCORN_SCALE else 1f
        val visible = state != PetState.HIDDEN_FULLSCREEN
        val forceNoTouch = keyboardBounds != null ||
            state == PetState.KEYBOARD_TYPING ||
            state == PetState.KEYBOARD_EXHAUSTED ||
            state == PetState.PASSWORD_HIDE ||
            state == PetState.HIDDEN_FULLSCREEN

        return PetRenderSnapshot(
            x = xPx.roundToInt(),
            y = yPx.roundToInt(),
            state = state,
            direction = direction,
            appearance = appearance,
            alphaMultiplier = alphaMult,
            sizeScale = sizeScale,
            isVisible = visible,
            forceNotTouchable = forceNoTouch,
            loopMode = loopMode,
        )
    }

    internal fun computeParkCoordinates(spot: PetParkSpot): Pair<Float, Float> {
        val cameraGapPx = CAMERA_GAP_DP * density
        val cutout = screenBounds.cutoutRect
        val fallbackCutoutHalfWidth = 18f * density
        val cutoutLeft = cutout?.left?.toFloat() ?: (screenBounds.widthPx * 0.5f - fallbackCutoutHalfWidth)
        val cutoutRight = cutout?.right?.toFloat() ?: (screenBounds.widthPx * 0.5f + fallbackCutoutHalfWidth)
        val camY = topEdgeY

        val sideMinY = (screenBounds.heightPx * SIDE_PEEK_MIN_FRACTION).coerceAtMost(safeSideMaxY)
        val sideMaxY = (screenBounds.heightPx * SIDE_PEEK_MAX_FRACTION).coerceAtMost(safeSideMaxY)
        val sideY = (screenBounds.heightPx * sidePeekHeightFraction)
            .coerceIn(sideMinY, maxOf(sideMinY, sideMaxY))

        return when (spot) {
            PetParkSpot.CAMERA_LEFT -> {
                val x = (cutoutLeft - cameraGapPx - petSizePx).coerceAtLeast(0f)
                x to camY
            }

            PetParkSpot.CAMERA_RIGHT -> {
                val x = (cutoutRight + cameraGapPx).coerceAtMost(maxScreenX)
                x to camY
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

    // --- Priority & Autonomous Behavior Orchestration ---

    private fun evaluatePriorityTriggers(nowMs: Long): Boolean {
        val context = buildBehaviorContext(nowMs)
        val overrideAction = director.evaluatePriorityOverride(context, nowMs)
        pendingShake = false
        pendingPowerConnected = false
        pendingDoomscroll = false

        if (overrideAction == null) {
            if (state == PetState.HIDDEN_FULLSCREEN) {
                state = PetState.IDLE
                val (dx, dy) = computeParkCoordinates(currentParkSpot)
                xPx = dx
                yPx = dy
                scheduleNextQuietEvent()
            } else if (state == PetState.VIDEO_POPCORN) {
                transitionToIdleAtCurrentSpot()
            } else if (state == PetState.PASSWORD_HIDE && !isPasswordFocused) {
                transitionToIdleAtCurrentSpot()
            }
            return false
        }

        return when (overrideAction) {
            DirectedAction.HideFullscreen -> {
                val changed = state != PetState.HIDDEN_FULLSCREEN
                if (changed) enterFullscreenHide()
                changed
            }

            DirectedAction.HidePassword -> {
                val changed = state != PetState.PASSWORD_HIDE
                if (changed) enterPasswordHide()
                changed
            }

            DirectedAction.StartDizzy -> {
                startDizzy(nowMs)
                true
            }

            DirectedAction.StartBatteryCharge -> {
                startBatteryCharge(nowMs)
                true
            }

            DirectedAction.StartKeyboardTyping -> {
                val changed = state != PetState.KEYBOARD_TYPING
                if (changed) startKeyboardTyping(nowMs)
                changed
            }

            DirectedAction.StartDoomscrollShock -> {
                startDoomscrollShock(nowMs)
                true
            }

            DirectedAction.StartVideoPopcorn -> {
                val changed = state != PetState.VIDEO_POPCORN
                if (changed) enterVideoPopcorn()
                changed
            }

            else -> false
        }
    }

    private fun runAutonomousDecision(nowMs: Long) {
        if (state == PetState.SLEEPING || state == PetState.READING || state == PetState.MUSIC_VIBING) {
            // Wake from quiet resting state back to IDLE before picking next action
            state = PetState.IDLE
            emotion = PetEmotion.IDLE
            isBlinking = false
            emotePhase = EmotePhase.NONE
            msUntilAmbientMs = director.nextRestDurationMs(settings.activityLevel, isNightActive(), PetState.IDLE)
                .coerceAtMost(8_000L)
            scheduleNextQuietEvent()
            return
        }

        val action = director.chooseNextAutonomousAction(buildBehaviorContext(nowMs), nowMs)
        executeDirectedAction(action, nowMs)
    }

    private fun executeDirectedAction(action: DirectedAction, nowMs: Long) {
        when (action) {
            DirectedAction.StartMusicVibing -> startMusicVibing(nowMs)
            DirectedAction.StartBatteryLow -> startBatteryLow(nowMs)
            DirectedAction.StartReading -> startReading(nowMs)
            DirectedAction.StartSleeping -> startSleeping()
            DirectedAction.StartRoamEdge -> startEdgeRoam()
            DirectedAction.StartClimbEdge -> startClimbEdge()
            DirectedAction.StartSlideEdge -> startSlideEdge()
            DirectedAction.StartCrossRope -> startCrossRope()
            DirectedAction.StartCrossParachute -> startCrossParachute()
            DirectedAction.StartCrossSprint -> startCrossSprint()
            DirectedAction.StartUiPerch -> {
                val ledge = activeLedge
                if (ledge != null && canStandOnLedge(ledge)) {
                    launchHopOntoLedge(ledge)
                } else {
                    startEdgeRoam()
                }
            }
            is DirectedAction.StartMicroActivity -> startMicroActivity(action.type, nowMs)
            is DirectedAction.StartRareEvent -> startRareEvent(action.type, nowMs)
            DirectedAction.StayIdle -> {
                state = PetState.IDLE
                emotion = PetEmotion.IDLE
                msUntilAmbientMs = director.nextRestDurationMs(settings.activityLevel, isNightActive(), state)
                scheduleNextQuietEvent()
            }
            else -> Unit
        }
    }

    private fun buildBehaviorContext(nowMs: Long): BehaviorContext {
        val ledge = activeLedge
        val hasLedge = ledge != null && canStandOnLedge(ledge)
        val timeSinceTyping = if (lastTypingImpulseMs < 0L) Long.MAX_VALUE else (nowMs - lastTypingImpulseMs).coerceAtLeast(0L)
        return BehaviorContext(
            currentState = state,
            currentEdge = currentEdge,
            currentParkSpot = currentParkSpot,
            isOnLedge = isOnLedge,
            hasValidLedge = hasLedge,
            keyboardVisible = keyboardBounds != null,
            isTypingActive = timeSinceTyping <= TYPING_ACTIVE_WINDOW_MS,
            isPasswordFocused = isPasswordFocused,
            isMusicActive = isMusicActive,
            batteryPercent = batteryPercent,
            isCharging = isCharging,
            appCategory = appCategory,
            isLandscape = screenBounds.isLandscape,
            isSystemStatusBarHidden = isSystemStatusBarHidden,
            hourOfDay = hourOfDay,
            minuteOfHour = minuteOfHour,
            timeSinceLastTypingMs = timeSinceTyping,
            settings = settings,
            pendingShake = pendingShake,
            pendingPowerConnected = pendingPowerConnected,
            pendingDoomscroll = pendingDoomscroll,
        )
    }

    // --- State Entry Helpers ---

    private fun enterFullscreenHide() {
        clearTransientStates()
        state = PetState.HIDDEN_FULLSCREEN
        emotion = PetEmotion.IDLE
        clearScheduledEvent()
    }

    private fun enterPasswordHide() {
        clearTransientStates()
        resetKeyboardTypingState()
        lastTypingImpulseMs = -100_000L
        state = PetState.PASSWORD_HIDE
        emotion = PetEmotion.SHY
        // Move off lower input/keyboard area to unobtrusive top/camera spot while covering eyes
        if (yPx > screenBounds.heightPx * 0.35f) {
            val safeSpot = if (parkMode == PetParkMode.SIDE_ONLY) PetParkSpot.SIDE_RIGHT else PetParkSpot.CAMERA_RIGHT
            currentParkSpot = safeSpot
            currentEdge = edgeForSpot(safeSpot)
            val (dx, dy) = computeParkCoordinates(safeSpot)
            xPx = dx
            yPx = dy
            direction = facingDirectionForSpot(safeSpot)
        }
        clearScheduledEvent()
    }

    private fun enterVideoPopcorn() {
        clearTransientStates()
        state = PetState.VIDEO_POPCORN
        emotion = PetEmotion.HAPPY
        stateElapsedSec = 0f
        placeInPortraitPopcornCorner()
        clearScheduledEvent()
    }

    private fun placeInPortraitPopcornCorner() {
        val marginPx = 8f * density
        xPx = (screenBounds.widthPx - petSizePx * VIDEO_POPCORN_SCALE - marginPx).coerceIn(0f, maxScreenX)
        yPx = (screenBounds.topInsetPx + 4f * density).coerceIn(0f, safeSideMaxY)
        direction = PetDirection.LEFT
    }

    private fun startDizzy(nowMs: Long) {
        clearTransientStates()
        state = PetState.DIZZY
        emotion = PetEmotion.DIZZY
        stateElapsedSec = 0f
        dizzyEndMs = nowMs + DIZZY_DURATION_MS
        clearScheduledEvent()
    }

    private fun startBatteryCharge(nowMs: Long) {
        clearTransientStates()
        state = PetState.BATTERY_CHARGE
        emotion = PetEmotion.HAPPY
        stateElapsedSec = 0f
        stateTargetDurationSec = BATTERY_CHARGE_DURATION_SEC
        batteryChargeEndMs = nowMs + (BATTERY_CHARGE_DURATION_SEC * 1000f).roundToLong()
        clearScheduledEvent()
    }

    private fun startBatteryLow(nowMs: Long) {
        clearTransientStates()
        state = PetState.BATTERY_LOW
        emotion = PetEmotion.TIRED
        stateElapsedSec = 0f
        val targetSpot = pickOppositeOrNearestEdgeSpot()
        val (tx, ty) = computeParkCoordinates(targetSpot)
        transitStartX = xPx
        transitStartY = yPx
        transitTargetX = tx
        transitTargetY = ty
        transitTargetSpot = targetSpot
        transitTargetEdge = edgeForSpot(targetSpot)
        transitDurationSec = 4.2f
        transitElapsedSec = 0f
        if (abs(tx - xPx) > 2f) {
            direction = if (tx < xPx) PetDirection.LEFT else PetDirection.RIGHT
        }
        clearScheduledEvent()
    }

    private fun startKeyboardTyping(nowMs: Long) {
        val kb = keyboardBounds ?: return
        clearTransientStates()
        state = PetState.KEYBOARD_TYPING
        keyboardSubMode = KeyboardSubMode.BONGO_POUND
        emotion = PetEmotion.HAPPY
        stateElapsedSec = 0f
        placeOnKeyboardTopEdge(kb)
        if (recentKeystrokeMs.size >= KEY_SPRINT_IMPULSE_THRESHOLD && nowMs >= keySprintCooldownUntilMs) {
            startKeyboardSprint(nowMs)
        }
        clearScheduledEvent()
    }

    private fun startKeyboardSprint(nowMs: Long) {
        val kb = keyboardBounds ?: return
        keyboardSubMode = KeyboardSubMode.KEY_SPRINT
        keySprintCooldownUntilMs = nowMs + KEY_SPRINT_COOLDOWN_MS
        val leftX = (kb.left + 12f * density).coerceIn(0f, maxScreenX)
        val rightX = (kb.right - petSizePx - 12f * density).coerceIn(leftX, maxScreenX)
        val goRight = abs(xPx - leftX) < abs(xPx - rightX)
        val targetX = if (goRight) rightX else leftX
        val sprintY = (kb.top + 10f * density).coerceIn(0f, maxY)

        transitStartX = xPx
        transitStartY = yPx
        transitTargetX = targetX
        transitTargetY = sprintY
        transitDurationSec = 1.1f
        transitElapsedSec = 0f
        transitArcHeightPx = 0f
        direction = if (targetX >= xPx) PetDirection.RIGHT else PetDirection.LEFT
        emotion = PetEmotion.CURIOUS
    }

    private fun startKeyboardExhausted(nowMs: Long) {
        val kb = keyboardBounds
        state = PetState.KEYBOARD_EXHAUSTED
        keyboardSubMode = KeyboardSubMode.BONGO_POUND
        emotion = PetEmotion.EXHAUSTED
        exhaustedUntilMs = nowMs + director.nextExhaustedPauseMs()
        if (kb != null) {
            placeOnKeyboardTopEdge(kb)
        }
        clearScheduledEvent()
    }

    private fun placeOnKeyboardTopEdge(kb: KeyboardBounds) {
        val minKbX = kb.left.toFloat().coerceIn(0f, maxScreenX)
        val maxKbX = (kb.right - petSizePx).toFloat().coerceIn(minKbX, maxScreenX)
        val preferredX = if (xPx in minKbX..maxKbX) {
            xPx
        } else {
            (kb.left + kb.width * 0.72f - petSizePx * 0.5f).coerceIn(minKbX, maxKbX)
        }
        xPx = preferredX
        yPx = (kb.top - petSizePx).toFloat().coerceIn(0f, maxY)
    }

    private fun startDoomscrollShock(nowMs: Long) {
        clearTransientStates()
        state = PetState.DOOMSCROLL_SHOCK
        emotion = PetEmotion.SURPRISED
        stateElapsedSec = 0f
        doomscrollEndMs = nowMs + DOOMSCROLL_DURATION_MS
        clearScheduledEvent()
    }

    private fun startMusicVibing(nowMs: Long) {
        clearTransientStates()
        state = PetState.MUSIC_VIBING
        emotion = PetEmotion.HAPPY
        stateElapsedSec = 0f
        microActivityEndMs = nowMs + director.nextRestDurationMs(
            settings.activityLevel,
            isNightActive(),
            PetState.MUSIC_VIBING,
        )
        clearScheduledEvent()
    }

    private fun startReading(nowMs: Long) {
        clearTransientStates()
        state = PetState.READING
        emotion = PetEmotion.IDLE
        stateElapsedSec = 0f
        microActivityEndMs = nowMs + director.nextRestDurationMs(
            settings.activityLevel,
            isNightActive(),
            PetState.READING,
        )
        clearScheduledEvent()
    }

    private fun startSleeping() {
        clearTransientStates()
        state = PetState.SLEEPING
        emotion = PetEmotion.SLEEPY
        msUntilAmbientMs = director.nextRestDurationMs(
            settings.activityLevel,
            isNightActive(),
            PetState.SLEEPING,
        )
        scheduleNextQuietEvent()
    }

    private fun startEdgeRoam() {
        val nextSpot = pickRoamingTargetSpot()
        if (nextSpot == PetParkSpot.SIDE_LEFT || nextSpot == PetParkSpot.SIDE_RIGHT) {
            sidePeekHeightFraction = director.nextSidePeekHeightFraction()
                .coerceIn(SIDE_PEEK_MIN_FRACTION, SIDE_PEEK_MAX_FRACTION)
        }
        startEdgeTransitionToSpot(nextSpot, PetState.ROAMING_EDGE, happyOnLand = false)
    }

    private fun startClimbEdge() {
        clearTransientStates()
        val onLeftSide = xPx < screenBounds.widthPx * 0.5f
        val targetSpot = if (onLeftSide) PetParkSpot.SIDE_LEFT else PetParkSpot.SIDE_RIGHT
        val edgeX = if (onLeftSide) 0f else maxScreenX
        val minY = topEdgeY
        val targetY = (minY + random.nextFloat() * (safeSideMaxY - minY).coerceAtLeast(1f))
            .coerceIn(minY, safeSideMaxY)

        if (abs(xPx - edgeX) > petSizePx * 0.6f) {
            xPx = edgeX
        }
        startLinearTransit(
            targetX = edgeX,
            targetY = targetY,
            targetSpot = targetSpot,
            targetEdge = if (onLeftSide) PetEdge.LEFT else PetEdge.RIGHT,
            targetState = PetState.CLIMBING,
            speedDpPerSec = CLIMB_SPEED_DP,
            minDurSec = 0.7f,
            maxDurSec = 2.0f,
            arcHeightPx = 0f,
            happyOnLand = false,
        )
    }

    private fun startSlideEdge() {
        clearTransientStates()
        val onLeftSide = xPx < screenBounds.widthPx * 0.5f
        val targetSpot = if (onLeftSide) PetParkSpot.SIDE_LEFT else PetParkSpot.SIDE_RIGHT
        val edgeX = if (onLeftSide) 0f else maxScreenX
        val slideBottomY = ((screenBounds.heightPx * 0.65f) - petSizePx).coerceIn(topEdgeY, safeSideMaxY)
        val startSlideY = minOf(yPx, (slideBottomY - 80f * density).coerceAtLeast(topEdgeY))
        yPx = startSlideY
        xPx = edgeX
        sidePeekHeightFraction = (slideBottomY / screenBounds.heightPx.toFloat().coerceAtLeast(1f))
            .coerceIn(SIDE_PEEK_MIN_FRACTION, SIDE_PEEK_MAX_FRACTION)

        startLinearTransit(
            targetX = edgeX,
            targetY = slideBottomY,
            targetSpot = targetSpot,
            targetEdge = if (onLeftSide) PetEdge.LEFT else PetEdge.RIGHT,
            targetState = PetState.SLIDING,
            speedDpPerSec = SLIDE_SPEED_DP,
            minDurSec = 0.45f,
            maxDurSec = 1.25f,
            arcHeightPx = 0f,
            happyOnLand = true,
        )
    }

    private fun startCrossRope() {
        val targetSpot = pickOppositeEdgeSpot(preferUpper = true)
        val (tx, ty) = computeParkCoordinates(targetSpot)
        val clampedY = ty.coerceAtMost(screenBounds.heightPx * 0.28f)
        startLinearTransit(
            targetX = tx,
            targetY = clampedY,
            targetSpot = targetSpot,
            targetEdge = edgeForSpot(targetSpot),
            targetState = PetState.CROSSING_ROPE,
            speedDpPerSec = ROPE_SPEED_DP,
            minDurSec = 0.95f,
            maxDurSec = 1.65f,
            arcHeightPx = 42f * density,
            happyOnLand = true,
        )
    }

    private fun startCrossParachute() {
        val targetSpot = pickOppositeEdgeSpot(preferUpper = false)
        sidePeekHeightFraction = director.nextSidePeekHeightFraction()
            .coerceIn(SIDE_PEEK_MIN_FRACTION, SIDE_PEEK_MAX_FRACTION)
        val (tx, ty) = computeParkCoordinates(targetSpot)
        if (yPx > ty) {
            yPx = topEdgeY
        }
        startLinearTransit(
            targetX = tx,
            targetY = ty.coerceAtMost(safeSideMaxY),
            targetSpot = targetSpot,
            targetEdge = edgeForSpot(targetSpot),
            targetState = PetState.CROSSING_PARACHUTE,
            speedDpPerSec = PARACHUTE_CROSS_SPEED_DP,
            minDurSec = 1.1f,
            maxDurSec = 1.9f,
            arcHeightPx = 0f,
            happyOnLand = true,
        )
    }

    private fun startCrossSprint() {
        val targetSpot = pickOppositeEdgeSpot(preferUpper = true)
        val (tx, ty) = computeParkCoordinates(targetSpot)
        startLinearTransit(
            targetX = tx,
            targetY = ty.coerceAtMost(safeSideMaxY),
            targetSpot = targetSpot,
            targetEdge = edgeForSpot(targetSpot),
            targetState = PetState.CROSSING_SPRINT,
            speedDpPerSec = SPRINT_SPEED_DP,
            minDurSec = 0.9f,
            maxDurSec = 1.6f,
            arcHeightPx = 0f,
            happyOnLand = false,
        )
    }

    private fun startMicroActivity(type: MicroActivityType, nowMs: Long) {
        clearTransientStates()
        state = PetState.MICRO_ACTIVITY
        activeMicroActivity = type
        stateElapsedSec = 0f
        propFrame = 0
        microActivityEndMs = nowMs + director.nextMicroActivityDurationMs(type, settings.activityLevel)
        emotion = when (type) {
            MicroActivityType.JUGGLE -> PetEmotion.HAPPY
            MicroActivityType.KICK_PEBBLE -> PetEmotion.IDLE
            MicroActivityType.STRETCH_YAWN -> PetEmotion.YAWN
            MicroActivityType.PUSHUPS -> PetEmotion.CURIOUS
            MicroActivityType.BINOCULARS -> PetEmotion.CURIOUS
            MicroActivityType.CURIOUS_LOOK -> PetEmotion.IDLE
        }
        clearScheduledEvent()
    }

    private fun startRareEvent(type: RareEventType, nowMs: Long) {
        clearTransientStates()
        state = PetState.RARE_EVENT
        activeRareEvent = type
        stateElapsedSec = 0f
        propFrame = 0

        when (type) {
            RareEventType.CAMERA_SLIP -> {
                val cutout = screenBounds.cutoutRect
                val camX = cutout?.centerX?.minus(petSizePx * 0.5f)?.coerceIn(0f, maxScreenX)
                    ?: (screenBounds.widthPx * 0.5f - petSizePx * 0.5f).coerceIn(0f, maxScreenX)
                val camY = topEdgeY
                rareReturnX = camX
                rareReturnY = camY
                rarePhase = RarePhase.CAMERA_SLIP_APPROACH
                startLinearTransit(
                    targetX = camX,
                    targetY = camY,
                    targetSpot = PetParkSpot.CAMERA_RIGHT,
                    targetEdge = PetEdge.TOP,
                    targetState = PetState.RARE_EVENT,
                    speedDpPerSec = 280f,
                    minDurSec = 0.2f,
                    maxDurSec = 0.8f,
                    arcHeightPx = 0f,
                    happyOnLand = false,
                    finishMode = TransitionFinishMode.START_RARE_HANG,
                )
            }

            RareEventType.PIXEL_INSECT -> {
                rarePhase = RarePhase.INSECT_WATCH
                rarePhaseEndMs = nowMs + 2_200L
                emotion = PetEmotion.CURIOUS
                lookDirection = EyeLookDirection.RIGHT
            }

            RareEventType.COFFEE_BREAK -> {
                rarePhase = RarePhase.COFFEE_SIP
                rarePhaseEndMs = nowMs + 8_500L
                emotion = PetEmotion.HAPPY
            }

            RareEventType.PIXEL_TOWER -> {
                rarePhase = RarePhase.TOWER_BUILD
                rarePhaseEndMs = nowMs + 4_200L
                emotion = PetEmotion.CURIOUS
            }

            RareEventType.FISHING -> {
                val spot = if (parkMode == PetParkMode.SIDE_ONLY) PetParkSpot.SIDE_LEFT else PetParkSpot.CAMERA_RIGHT
                val (tx, ty) = computeParkCoordinates(spot)
                rarePhase = RarePhase.FISHING_APPROACH
                startLinearTransit(
                    targetX = tx,
                    targetY = ty,
                    targetSpot = spot,
                    targetEdge = edgeForSpot(spot),
                    targetState = PetState.RARE_EVENT,
                    speedDpPerSec = 260f,
                    minDurSec = 0.25f,
                    maxDurSec = 0.9f,
                    arcHeightPx = 0f,
                    happyOnLand = false,
                    finishMode = TransitionFinishMode.START_RARE_FISHING,
                )
            }
        }
        clearScheduledEvent()
    }

    private fun startAnnoyedHide(nowMs: Long) {
        clearTransientStates()
        state = PetState.ANNOYED_HIDE
        annoyedPhase = AnnoyedPhase.ANNOYED_LOOK
        annoyedPhaseEndMs = nowMs + ANNOYED_LOOK_DURATION_MS
        emotion = PetEmotion.ANNOYED
        stateElapsedSec = 0f
        clearScheduledEvent()
    }

    // --- Stepping Implementations ---

    private fun updatePassiveTimers(dt: Float, nowMs: Long) {
        if (scrollDimUntilMs in 0..nowMs) {
            scrollDimUntilMs = -1L
        }
        if (pettedHeartUntilMs in 0..nowMs) {
            pettedHeartUntilMs = -1L
            if (emotion == PetEmotion.SHY && state == PetState.IDLE) {
                emotion = PetEmotion.IDLE
            }
        }
        if (state != PetState.KEYBOARD_TYPING && state != PetState.KEYBOARD_EXHAUSTED && typingStaminaSec > 0f) {
            typingStaminaSec = (typingStaminaSec - dt * 2.5f).coerceAtLeast(0f)
        }
    }

    private fun stepTransit(dt: Float) {
        transitElapsedSec += dt
        val t = (transitElapsedSec / transitDurationSec).coerceIn(0f, 1f)
        val eased = when (state) {
            PetState.CROSSING_SPRINT -> t
            PetState.CROSSING_ROPE -> t * t * (3f - 2f * t)
            else -> 1f - (1f - t) * (1f - t) * (1f - t)
        }

        val baseX = transitStartX + (transitTargetX - transitStartX) * eased
        var baseY = transitStartY + (transitTargetY - transitStartY) * eased

        if (transitArcHeightPx > 0f) {
            baseY += sin(t * Math.PI).toFloat() * transitArcHeightPx
        }
        if (state == PetState.CROSSING_PARACHUTE) {
            val sway = sin(transitElapsedSec * PARACHUTE_SWAY_FREQ_RAD) * (8f * density)
            baseX.let { xPx = (it + sway).coerceIn(minXDrag, maxXDrag) }
        } else {
            xPx = baseX
        }
        yPx = baseY.coerceIn(0f, maxY)

        walkFrameAccumSec += dt
        if (walkFrameAccumSec >= WALK_FRAME_INTERVAL_SEC) {
            walkFrameAccumSec -= WALK_FRAME_INTERVAL_SEC
            walkCycleStep = (walkCycleStep + 1) % WALK_CYCLE_FRAMES.size
        }

        if (t >= 1f) {
            onTransitArrived()
        }
    }

    private fun onTransitArrived() {
        xPx = transitTargetX
        yPx = transitTargetY

        if (state == PetState.KEYBOARD_TYPING && keyboardSubMode == KeyboardSubMode.KEY_SPRINT) {
            keyboardSubMode = KeyboardSubMode.BONGO_POUND
            emotion = PetEmotion.HAPPY
            keyboardBounds?.let { placeOnKeyboardTopEdge(it) }
            return
        }

        if (state == PetState.ANNOYED_HIDE && annoyedPhase == AnnoyedPhase.DART_TO_CAMERA) {
            annoyedPhase = AnnoyedPhase.HIDING_AT_CAMERA
            emotion = PetEmotion.ANNOYED
            pendingEvent = PendingEvent.STATE_COMPLETE
            pendingEventDelayMs = ANNOYED_HIDE_DURATION_MS
            return
        }

        if (state == PetState.RARE_EVENT) {
            when (transitFinishMode) {
                TransitionFinishMode.START_RARE_HANG -> {
                    rarePhase = RarePhase.CAMERA_SLIP_DROP
                    stateElapsedSec = 0f
                    emotion = PetEmotion.SURPRISED
                    return
                }
                TransitionFinishMode.START_RARE_FISHING -> {
                    rarePhase = RarePhase.FISHING_WAIT
                    rarePhaseEndMs = clockMs + 9_000L
                    emotion = PetEmotion.CURIOUS
                    return
                }
                TransitionFinishMode.LAND_IDLE -> {
                    finishRareEventToIdle()
                    return
                }
                TransitionFinishMode.LAND_EDGE_AFTER_FALL -> {
                    transitionToIdleAtTargetSpot()
                    return
                }
            }
        }

        transitionToIdleAtTargetSpot()
    }

    private fun transitionToIdleAtTargetSpot() {
        currentParkSpot = transitTargetSpot
        currentEdge = transitTargetEdge
        direction = facingDirectionForSpot(currentParkSpot)
        isOnLedge = false
        isBlinking = false
        state = PetState.IDLE
        msUntilAmbientMs = director.nextRestDurationMs(settings.activityLevel, isNightActive(), PetState.IDLE)
        if (transitShowHappyOnLand) {
            emotion = PetEmotion.HAPPY
            emotePhase = EmotePhase.TEMPORARY_EMOTE
        } else {
            emotion = PetEmotion.IDLE
            emotePhase = EmotePhase.NONE
        }
        scheduleNextQuietEvent()
    }

    private fun stepFall(dt: Float) {
        val prevBottom = yPx + petSizePx
        fallElapsedSec += dt

        val useChute = fallLandToSideAfterDrop || isOverValidLedgeForChute()
        val activeGravity = if (useChute && vyPxPerSec >= 0f) {
            PARACHUTE_GRAVITY_DP_PER_SEC2 * density
        } else {
            gravityPxPerSec2
        }
        val activeMaxFall = if (useChute && vyPxPerSec >= 0f) {
            PARACHUTE_MAX_FALL_SPEED_DP_PER_SEC * density
        } else {
            maxFallSpeedPxPerSec
        }

        vyPxPerSec = (vyPxPerSec + activeGravity * dt).coerceAtMost(activeMaxFall)
        vxPxPerSec *= (1f - AIR_DRAG_PER_SEC * dt).coerceAtLeast(0f)

        xPx = (xPx + vxPxPerSec * dt).coerceIn(0f, maxScreenX)
        yPx = (yPx + vyPxPerSec * dt).coerceAtLeast(0f)

        val ledge = activeLedge
        val nextBottom = yPx + petSizePx
        if (!fallLandToSideAfterDrop && ledge != null && canStandOnLedge(ledge) && vyPxPerSec >= 0f) {
            val centerX = xPx + petSizePx * 0.5f
            val withinX = centerX >= ledge.left.toFloat() && centerX <= ledge.right.toFloat()
            val crossedTop = prevBottom <= ledge.top.toFloat() + ledgeTolerancePx &&
                nextBottom >= ledge.top.toFloat()
            if (withinX && crossedTop) {
                snapOntoLedge(ledge, keepCurrentState = false)
                return
            }
        }

        if (fallLandToSideAfterDrop && fallElapsedSec >= 0.42f) {
            fallLandToSideAfterDrop = false
            val targetSpot = if (xPx < screenBounds.widthPx * 0.5f) PetParkSpot.SIDE_LEFT else PetParkSpot.SIDE_RIGHT
            startEdgeTransitionToSpot(
                spot = if (parkMode == PetParkMode.CAMERA_ONLY) findNearestAllowedParkSpot(xPx, yPx) else targetSpot,
                targetState = PetState.CROSSING_PARACHUTE,
                happyOnLand = false,
            )
            return
        }

        if (yPx >= safeSideMaxY) {
            val nearest = findNearestAllowedParkSpot(xPx, yPx)
            startEdgeTransitionToSpot(nearest, PetState.CROSSING_PARACHUTE, happyOnLand = false)
        }
    }

    private fun isOverValidLedgeForChute(): Boolean {
        val ledge = activeLedge ?: return false
        val centerX = xPx + petSizePx * 0.5f
        return centerX >= ledge.left && centerX <= ledge.right && yPx + petSizePx <= ledge.top
    }

    private fun stepBatteryLow(dt: Float) {
        transitElapsedSec += dt
        val t = (transitElapsedSec / transitDurationSec).coerceIn(0f, 1f)
        xPx = transitStartX + (transitTargetX - transitStartX) * t
        yPx = transitStartY + (transitTargetY - transitStartY) * t

        walkFrameAccumSec += dt
        if (walkFrameAccumSec >= WALK_FRAME_INTERVAL_SEC * 1.9f) {
            walkFrameAccumSec = 0f
            walkCycleStep = (walkCycleStep + 1) % 2
        }

        if (t >= 1f) {
            transitionToIdleAtTargetSpot()
        }
    }

    private fun stepBatteryCharge(dt: Float) {
        stateElapsedSec += dt
        val jumpWave = sin((stateElapsedSec / BATTERY_CHARGE_DURATION_SEC) * Math.PI * 2.0).toFloat()
        val (_, baseY) = computeParkCoordinates(currentParkSpot)
        yPx = (baseY - abs(jumpWave) * (10f * density)).coerceIn(0f, maxY)
        if (clockMs >= batteryChargeEndMs || stateElapsedSec >= stateTargetDurationSec) {
            yPx = baseY
            transitionToIdleAtCurrentSpot()
        }
    }

    private fun stepRareEventMotion(dt: Float) {
        when (rarePhase) {
            RarePhase.CAMERA_SLIP_APPROACH,
            RarePhase.FISHING_APPROACH,
            RarePhase.CAMERA_SLIP_RECOVER -> stepTransit(dt)

            RarePhase.CAMERA_SLIP_DROP -> {
                stateElapsedSec += dt
                yPx = (yPx + 40f * density * dt).coerceAtMost(safeSideMaxY)
                if (stateElapsedSec >= 0.45f) {
                    rarePhase = RarePhase.CAMERA_SLIP_HANG
                    rarePhaseEndMs = clockMs + 1_300L
                }
            }

            RarePhase.INSECT_HOP -> {
                transitElapsedSec += dt
                val t = (transitElapsedSec / transitDurationSec).coerceIn(0f, 1f)
                xPx = transitStartX + (transitTargetX - transitStartX) * t
                yPx = (transitStartY - sin(t * Math.PI).toFloat() * (14f * density)).coerceIn(0f, safeSideMaxY)
                if (t >= 1f) {
                    xPx = transitStartX
                    yPx = transitStartY
                    finishRareEventToIdle()
                }
            }

            else -> Unit
        }
    }

    private fun stepStationaryMicroActivity() {
        val type = activeMicroActivity ?: run {
            finishStationaryToIdle()
            return
        }

        when (type) {
            MicroActivityType.CURIOUS_LOOK -> {
                lookDirection = when (propFrame % 4) {
                    0 -> EyeLookDirection.DOWN
                    1 -> EyeLookDirection.LEFT
                    2 -> EyeLookDirection.RIGHT
                    else -> EyeLookDirection.CENTER
                }
            }

            MicroActivityType.STRETCH_YAWN -> {
                emotion = if (propFrame % 6 >= 4) PetEmotion.HAPPY else PetEmotion.YAWN
            }

            MicroActivityType.PUSHUPS -> {
                emotion = if (propFrame >= 16) PetEmotion.EXHAUSTED else PetEmotion.CURIOUS
            }

            else -> Unit
        }

        if (clockMs >= microActivityEndMs) {
            finishStationaryToIdle()
        }
    }

    private fun stepStationaryKeyboard(dt: Float) {
        if (clockMs - lastTypingImpulseMs > TYPING_STAMINA_DECAY_DELAY_MS) {
            typingStaminaSec = (typingStaminaSec - dt * 2.2f).coerceAtLeast(0f)
            if (typingStaminaSec == 0f) {
                typingStreakStartMs = -1L
            }
        }
        if (clockMs - lastTypingImpulseMs > TYPING_IDLE_EXIT_MS) {
            resetKeyboardTypingState()
            val targetSpot = findNearestAllowedParkSpot(xPx, yPx)
            startEdgeTransitionToSpot(targetSpot, PetState.CROSSING_SPRINT, happyOnLand = false)
        }
    }

    private fun stepStationaryExhausted() {
        if (clockMs >= exhaustedUntilMs) {
            typingStaminaSec = 0f
            typingStreakStartMs = -1L
            if (keyboardBounds != null && clockMs - lastTypingImpulseMs <= TYPING_ACTIVE_WINDOW_MS) {
                startKeyboardTyping(clockMs)
            } else {
                transitionToIdleAtCurrentSpot()
            }
        }
    }

    private fun stepStationaryDoomscroll() {
        if (stateElapsedSec >= 1.3f && emotion == PetEmotion.SURPRISED) {
            emotion = PetEmotion.SEASICK
        }
        if (clockMs >= doomscrollEndMs) {
            transitionToIdleAtCurrentSpot()
        }
    }

    private fun stepStationaryAnnoyed() {
        if (annoyedPhase == AnnoyedPhase.ANNOYED_LOOK && clockMs >= annoyedPhaseEndMs) {
            annoyedPhase = AnnoyedPhase.DART_TO_CAMERA
            val cutout = screenBounds.cutoutRect
            val camHideX = cutout?.centerX?.minus(petSizePx * 0.5f)?.coerceIn(0f, maxScreenX)
                ?: (screenBounds.widthPx * 0.5f - petSizePx * 0.5f).coerceIn(0f, maxScreenX)
            val camHideY = topEdgeY
            startLinearTransit(
                targetX = camHideX,
                targetY = camHideY,
                targetSpot = currentParkSpot,
                targetEdge = PetEdge.TOP,
                targetState = PetState.ANNOYED_HIDE,
                speedDpPerSec = 420f,
                minDurSec = 0.2f,
                maxDurSec = 0.6f,
                arcHeightPx = 0f,
                happyOnLand = false,
            )
        }
    }

    private fun stepStationaryRareEvent() {
        when (rarePhase) {
            RarePhase.CAMERA_SLIP_HANG -> {
                if (clockMs >= rarePhaseEndMs) {
                    if (random.nextBoolean() && parkMode != PetParkMode.CAMERA_ONLY) {
                        activeRareEvent = null
                        startCrossParachute()
                    } else {
                        rarePhase = RarePhase.CAMERA_SLIP_RECOVER
                        emotion = PetEmotion.HAPPY
                        startLinearTransit(
                            targetX = rareReturnX,
                            targetY = rareReturnY,
                            targetSpot = PetParkSpot.CAMERA_RIGHT,
                            targetEdge = PetEdge.TOP,
                            targetState = PetState.RARE_EVENT,
                            speedDpPerSec = 140f,
                            minDurSec = 0.25f,
                            maxDurSec = 0.5f,
                            arcHeightPx = 0f,
                            happyOnLand = true,
                            finishMode = TransitionFinishMode.LAND_IDLE,
                        )
                    }
                }
            }

            RarePhase.INSECT_WATCH -> {
                if (clockMs >= rarePhaseEndMs) {
                    rarePhase = RarePhase.INSECT_HOP
                    transitStartX = xPx
                    transitStartY = yPx
                    transitTargetX = (xPx + (if (direction == PetDirection.RIGHT) 12f else -12f) * density)
                        .coerceIn(minXDrag, maxXDrag)
                    transitTargetY = yPx
                    transitDurationSec = 0.48f
                    transitElapsedSec = 0f
                    emotion = PetEmotion.SURPRISED
                }
            }

            RarePhase.TOWER_BUILD -> {
                if (clockMs >= rarePhaseEndMs) {
                    rarePhase = RarePhase.TOWER_SHOCK
                    rarePhaseEndMs = clockMs + 1_700L
                    emotion = PetEmotion.SURPRISED
                }
            }

            RarePhase.TOWER_SHOCK,
            RarePhase.COFFEE_SIP,
            RarePhase.FISHING_WAIT -> {
                if (clockMs >= rarePhaseEndMs) {
                    finishRareEventToIdle()
                }
            }

            else -> Unit
        }
    }

    private fun finishUiPerchToEdge() {
        isOnLedge = false
        dismissedAutoHopLedge = activeLedge
        val nextSpot = pickNextParkSpotAfterExcursion()
        startEdgeTransitionToSpot(nextSpot, PetState.CROSSING_PARACHUTE, happyOnLand = false)
    }

    private fun finishRareEventToIdle() {
        activeRareEvent = null
        lookDirection = EyeLookDirection.CENTER
        transitionToIdleAtCurrentSpot()
    }

    private fun finishStationaryToIdle() {
        activeMicroActivity = null
        lookDirection = EyeLookDirection.CENTER
        transitionToIdleAtCurrentSpot()
    }

    private fun transitionToIdleAtCurrentSpot() {
        clearTransientStates()
        state = PetState.IDLE
        emotion = PetEmotion.IDLE
        msUntilAmbientMs = director.nextRestDurationMs(settings.activityLevel, isNightActive(), PetState.IDLE)
        scheduleNextQuietEvent()
    }

    // --- Appearance Builder ---

    private fun currentAppearance(): PetAppearance {
        val props = HashSet<PetProp>()
        val isNight = settings.nightModeEnabled && BehaviorDirector.isNightTime(hourOfDay, minuteOfHour)

        if (pettedHeartUntilMs > clockMs && state != PetState.HIDDEN_FULLSCREEN && state != PetState.PASSWORD_HIDE) {
            props += PetProp.HEART
        }

        val pose = when (state) {
            PetState.IDLE -> when {
                emotion == PetEmotion.HAPPY -> PetPose.HAPPY
                emotion == PetEmotion.SHY -> PetPose.SHY
                else -> PetPose.IDLE
            }

            PetState.ROAMING_EDGE -> when (WALK_CYCLE_FRAMES[walkCycleStep % WALK_CYCLE_FRAMES.size]) {
                0 -> PetPose.WALK_1
                1 -> PetPose.WALK_2
                else -> PetPose.WALK_3
            }

            PetState.CLIMBING -> if (walkCycleStep % 2 == 0) PetPose.CLIMB_1 else PetPose.CLIMB_2
            PetState.SLIDING -> PetPose.SLIDE
            PetState.CROSSING_ROPE -> {
                props += PetProp.ROPE
                PetPose.SWING_ROPE
            }

            PetState.CROSSING_PARACHUTE -> {
                props += PetProp.PARACHUTE
                PetPose.FALLING
            }

            PetState.CROSSING_SPRINT -> if (walkCycleStep % 2 == 0) PetPose.SPRINT_1 else PetPose.SPRINT_2

            PetState.UI_PERCH -> if (propFrame % 2 == 0) PetPose.SIT_DANGLE_1 else PetPose.SIT_DANGLE_2

            PetState.MICRO_ACTIVITY -> resolveMicroActivityPose(props)

            PetState.KEYBOARD_TYPING -> {
                if (typingStaminaSec >= KEYBOARD_SWEAT_SEC) {
                    props += PetProp.SWEAT_DROPS
                }
                if (keyboardSubMode == KeyboardSubMode.KEY_SPRINT) {
                    if (walkCycleStep % 2 == 0) PetPose.SPRINT_1 else PetPose.SPRINT_2
                } else {
                    if (bongoLeftActive) PetPose.BONGO_LEFT else PetPose.BONGO_RIGHT
                }
            }

            PetState.KEYBOARD_EXHAUSTED -> {
                props += PetProp.SWEAT_DROPS
                PetPose.EXHAUSTED
            }

            PetState.PASSWORD_HIDE -> PetPose.COVER_EYES

            PetState.MUSIC_VIBING -> {
                props += PetProp.HEADPHONES
                if (propFrame % 12 in 3..7) {
                    props += PetProp.MUSIC_NOTES
                }
                if (propFrame % 2 == 0) PetPose.VIBE_UP else PetPose.VIBE_DOWN
            }

            PetState.READING -> {
                props += if (propFrame % 16 in 12..14) PetProp.BOOK_FLIP else PetProp.BOOK
                PetPose.READING
            }

            PetState.DOOMSCROLL_SHOCK -> if (propFrame % 2 == 0) PetPose.IDLE else PetPose.DRAG_TIRED_2

            PetState.BATTERY_LOW -> if (walkCycleStep % 2 == 0) PetPose.DRAG_TIRED_1 else PetPose.DRAG_TIRED_2

            PetState.BATTERY_CHARGE -> {
                props += PetProp.LIGHTNING
                PetPose.HAPPY
            }

            PetState.DIZZY -> if (propFrame % 2 == 0) PetPose.IDLE else PetPose.WALK_2

            PetState.SLEEPING -> {
                props += PetProp.ZZZ
                PetPose.SLEEPING
            }

            PetState.RARE_EVENT -> resolveRareEventPose(props)

            PetState.HIDDEN_FULLSCREEN -> PetPose.IDLE

            PetState.VIDEO_POPCORN -> {
                props += PetProp.POPCORN
                if (propFrame % 2 == 0) PetPose.IDLE else PetPose.VIBE_DOWN
            }

            PetState.FALLING -> {
                if (fallLandToSideAfterDrop || isOverValidLedgeForChute()) {
                    props += PetProp.PARACHUTE
                }
                PetPose.FALLING
            }

            PetState.DRAGGING -> PetPose.DRAGGING
            PetState.ANNOYED_HIDE -> if (annoyedPhase == AnnoyedPhase.HIDING_AT_CAMERA) PetPose.PEEKING else PetPose.IDLE
        }

        if (isNight &&
            PetProp.HEADPHONES !in props &&
            PetProp.PARACHUTE !in props &&
            state in NIGHTCAP_ELIGIBLE_STATES
        ) {
            props += PetProp.NIGHTCAP
        }

        val resolvedEmotion = when (state) {
            PetState.SLEEPING -> PetEmotion.SLEEPY
            PetState.DRAGGING -> PetEmotion.SURPRISED
            PetState.KEYBOARD_EXHAUSTED -> PetEmotion.EXHAUSTED
            PetState.DIZZY -> PetEmotion.DIZZY
            PetState.BATTERY_LOW -> PetEmotion.TIRED
            PetState.ANNOYED_HIDE -> PetEmotion.ANNOYED
            else -> emotion
        }

        val resolvedPropFrame = when {
            state == PetState.RARE_EVENT && activeRareEvent == RareEventType.PIXEL_TOWER ->
                if (rarePhase == RarePhase.TOWER_SHOCK) 5 else (propFrame % 5).coerceAtMost(4)
            else -> propFrame
        }

        val showZzz = state == PetState.SLEEPING || resolvedEmotion == PetEmotion.SLEEPY
        return PetAppearance(
            pose = pose,
            emotion = resolvedEmotion,
            isBlinking = isBlinking && state != PetState.SLEEPING && state != PetState.DRAGGING,
            showZzz = showZzz,
            lookDirection = lookDirection,
            props = props,
            propFrame = resolvedPropFrame,
        )
    }

    private fun resolveMicroActivityPose(props: MutableSet<PetProp>): PetPose {
        return when (activeMicroActivity) {
            MicroActivityType.JUGGLE -> {
                props += PetProp.JUGGLE_DOTS
                if (propFrame % 2 == 0) PetPose.IDLE else PetPose.VIBE_UP
            }

            MicroActivityType.KICK_PEBBLE -> {
                props += PetProp.PEBBLE
                if (propFrame % 4 == 1) PetPose.WALK_1 else PetPose.IDLE
            }

            MicroActivityType.STRETCH_YAWN -> PetPose.STRETCH

            MicroActivityType.PUSHUPS -> {
                if (propFrame >= 16) {
                    props += PetProp.SWEAT_DROPS
                }
                if (propFrame % 4 < 2) PetPose.PUSHUP_UP else PetPose.PUSHUP_DOWN
            }

            MicroActivityType.BINOCULARS -> {
                props += PetProp.BINOCULARS
                PetPose.IDLE
            }

            MicroActivityType.CURIOUS_LOOK, null -> PetPose.IDLE
        }
    }

    private fun resolveRareEventPose(props: MutableSet<PetProp>): PetPose {
        return when (activeRareEvent) {
            RareEventType.CAMERA_SLIP -> when (rarePhase) {
                RarePhase.CAMERA_SLIP_APPROACH -> if (walkCycleStep % 2 == 0) PetPose.WALK_1 else PetPose.WALK_3
                RarePhase.CAMERA_SLIP_DROP -> PetPose.FALLING
                RarePhase.CAMERA_SLIP_HANG -> PetPose.HANG_EDGE
                RarePhase.CAMERA_SLIP_RECOVER -> PetPose.CLIMB_1
                else -> PetPose.IDLE
            }

            RareEventType.PIXEL_INSECT -> {
                props += PetProp.INSECT
                if (rarePhase == RarePhase.INSECT_HOP) PetPose.HAPPY else PetPose.IDLE
            }

            RareEventType.COFFEE_BREAK -> {
                props += PetProp.COFFEE
                if (propFrame % 6 == 0) PetPose.VIBE_UP else PetPose.IDLE
            }

            RareEventType.PIXEL_TOWER -> {
                props += PetProp.BLOCK_TOWER
                PetPose.IDLE
            }

            RareEventType.FISHING -> {
                if (rarePhase == RarePhase.FISHING_APPROACH) {
                    if (walkCycleStep % 2 == 0) PetPose.WALK_1 else PetPose.WALK_3
                } else {
                    props += PetProp.FISHING_ROD
                    PetPose.SIT_DANGLE_1
                }
            }

            null -> PetPose.IDLE
        }
    }

    // --- Ledge & Spot Helpers ---

    private fun canStandOnLedge(ledge: LedgeBounds): Boolean {
        return ledge.width >= petSizePx &&
            ledge.top >= screenBounds.topInsetPx + (petSizePx / 2) &&
            ledge.top <= screenBounds.heightPx - screenBounds.bottomInsetPx
    }

    private fun snapOntoLedge(ledge: LedgeBounds, keepCurrentState: Boolean) {
        val minLedgeX = ledge.left.toFloat().coerceIn(0f, maxScreenX)
        val maxLedgeX = (ledge.right - petSizePx).toFloat().coerceIn(minLedgeX, maxScreenX)
        xPx = xPx.coerceIn(minLedgeX, maxLedgeX)
        yPx = (ledge.top - petSizePx).toFloat().coerceIn(0f, maxY)
        vxPxPerSec = 0f
        vyPxPerSec = 0f
        isOnLedge = true

        if (!keepCurrentState || state == PetState.FALLING || isAnimating) {
            state = PetState.UI_PERCH
            emotion = PetEmotion.IDLE
            isBlinking = false
            emotePhase = EmotePhase.NONE
            microActivityEndMs = clockMs + random.nextLong(7_000L, 12_500L)
            clearScheduledEvent()
        }
    }

    private fun launchHopOntoLedge(ledge: LedgeBounds) {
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
        fallLandToSideAfterDrop = false
        isBlinking = false
        emotePhase = EmotePhase.NONE
        emotion = PetEmotion.CURIOUS
        fallElapsedSec = 0f
        state = PetState.FALLING
        clearScheduledEvent()
    }

    private fun startEdgeTransitionToSpot(
        spot: PetParkSpot,
        targetState: PetState,
        happyOnLand: Boolean = false,
    ) {
        val (targetX, targetY) = computeParkCoordinates(spot)
        val speedDp = when (targetState) {
            PetState.CROSSING_PARACHUTE -> PARACHUTE_CROSS_SPEED_DP
            PetState.CROSSING_SPRINT -> SPRINT_SPEED_DP
            PetState.CROSSING_ROPE -> ROPE_SPEED_DP
            else -> WALK_SPEED_DP
        }
        startLinearTransit(
            targetX = targetX,
            targetY = targetY,
            targetSpot = spot,
            targetEdge = edgeForSpot(spot),
            targetState = targetState,
            speedDpPerSec = speedDp,
            minDurSec = 0.28f,
            maxDurSec = 1.45f,
            arcHeightPx = if (targetState == PetState.CROSSING_ROPE) 38f * density else 0f,
            happyOnLand = happyOnLand,
        )
    }

    private fun startLinearTransit(
        targetX: Float,
        targetY: Float,
        targetSpot: PetParkSpot,
        targetEdge: PetEdge,
        targetState: PetState,
        speedDpPerSec: Float,
        minDurSec: Float,
        maxDurSec: Float,
        arcHeightPx: Float,
        happyOnLand: Boolean,
        finishMode: TransitionFinishMode = TransitionFinishMode.LAND_IDLE,
    ) {
        clearTransientStates()
        transitStartX = xPx
        transitStartY = yPx
        transitTargetX = targetX
        transitTargetY = targetY
        transitTargetSpot = targetSpot
        transitTargetEdge = targetEdge
        transitElapsedSec = 0f
        transitArcHeightPx = arcHeightPx
        transitShowHappyOnLand = happyOnLand
        transitFinishMode = finishMode

        val dist = hypot((targetX - xPx).toDouble(), (targetY - yPx).toDouble()).toFloat()
        val speedPx = (speedDpPerSec * density).coerceAtLeast(1f)
        transitDurationSec = (dist / speedPx).coerceIn(minDurSec, maxDurSec)

        if (abs(targetX - xPx) > 2f) {
            direction = if (targetX < xPx) PetDirection.LEFT else PetDirection.RIGHT
        }

        isOnLedge = false
        isBlinking = false
        emotePhase = EmotePhase.NONE
        emotion = when (targetState) {
            PetState.CROSSING_PARACHUTE -> PetEmotion.SURPRISED
            PetState.CROSSING_SPRINT -> PetEmotion.HAPPY
            else -> PetEmotion.CURIOUS
        }
        walkFrameAccumSec = 0f
        walkCycleStep = 0
        vxPxPerSec = 0f
        vyPxPerSec = 0f
        state = targetState
        clearScheduledEvent()
    }

    private fun clearTransientStates() {
        activeMicroActivity = null
        if (state != PetState.RARE_EVENT) {
            activeRareEvent = null
        }
        lookDirection = EyeLookDirection.CENTER
        fallLandToSideAfterDrop = false
        isOnLedge = false
    }

    private fun resetKeyboardTypingState() {
        typingStaminaSec = 0f
        typingStreakStartMs = -1L
        prevTypingImpulseForStreakMs = -1L
        recentKeystrokeMs.clear()
        keyboardSubMode = KeyboardSubMode.BONGO_POUND
    }

    private fun canAutoReactToMusic(): Boolean {
        return state == PetState.IDLE || state == PetState.SLEEPING || state == PetState.MICRO_ACTIVITY
    }

    private fun isTouchLocked(): Boolean {
        return keyboardBounds != null ||
            state == PetState.KEYBOARD_TYPING ||
            state == PetState.KEYBOARD_EXHAUSTED ||
            state == PetState.PASSWORD_HIDE ||
            state == PetState.HIDDEN_FULLSCREEN
    }

    private fun isNightActive(): Boolean {
        return settings.nightModeEnabled && BehaviorDirector.isNightTime(hourOfDay, minuteOfHour)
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

    private fun edgeForSpot(spot: PetParkSpot): PetEdge {
        return when (spot) {
            PetParkSpot.CAMERA_LEFT, PetParkSpot.CAMERA_RIGHT -> PetEdge.TOP
            PetParkSpot.SIDE_LEFT -> PetEdge.LEFT
            PetParkSpot.SIDE_RIGHT -> PetEdge.RIGHT
        }
    }

    private fun findNearestAllowedParkSpot(px: Float, py: Float): PetParkSpot {
        val candidates = allowedSpotsForMode(parkMode)
        return candidates.minByOrNull { spot ->
            val (sx, sy) = computeParkCoordinates(spot)
            hypot((sx - px).toDouble(), (sy - py).toDouble())
        } ?: defaultSpotForMode(parkMode)
    }

    private fun pickRoamingTargetSpot(): PetParkSpot {
        val adjacent = when (currentParkSpot) {
            PetParkSpot.CAMERA_LEFT -> buildList {
                add(PetParkSpot.CAMERA_RIGHT)
                if (parkMode != PetParkMode.CAMERA_ONLY) add(PetParkSpot.SIDE_LEFT)
            }

            PetParkSpot.CAMERA_RIGHT -> buildList {
                add(PetParkSpot.CAMERA_LEFT)
                if (parkMode != PetParkMode.CAMERA_ONLY) add(PetParkSpot.SIDE_RIGHT)
            }

            PetParkSpot.SIDE_LEFT -> if (parkMode != PetParkMode.SIDE_ONLY) {
                listOf(PetParkSpot.CAMERA_LEFT)
            } else {
                listOf(PetParkSpot.SIDE_LEFT)
            }

            PetParkSpot.SIDE_RIGHT -> if (parkMode != PetParkMode.SIDE_ONLY) {
                listOf(PetParkSpot.CAMERA_RIGHT)
            } else {
                listOf(PetParkSpot.SIDE_RIGHT)
            }
        }
        return adjacent[random.nextInt(adjacent.size)]
    }

    private fun pickOppositeOrNearestEdgeSpot(): PetParkSpot {
        return when (parkMode) {
            PetParkMode.CAMERA_ONLY -> if (currentParkSpot == PetParkSpot.CAMERA_LEFT) {
                PetParkSpot.CAMERA_RIGHT
            } else {
                PetParkSpot.CAMERA_LEFT
            }

            else -> pickOppositeEdgeSpot(preferUpper = false)
        }
    }

    private fun pickOppositeEdgeSpot(preferUpper: Boolean): PetParkSpot {
        val onLeftHalf = xPx < screenBounds.widthPx * 0.5f
        return when (parkMode) {
            PetParkMode.CAMERA_ONLY -> if (onLeftHalf) PetParkSpot.CAMERA_RIGHT else PetParkSpot.CAMERA_LEFT
            PetParkMode.SIDE_ONLY -> if (onLeftHalf) PetParkSpot.SIDE_RIGHT else PetParkSpot.SIDE_LEFT
            PetParkMode.ALTERNATING -> if (preferUpper && currentEdge != PetEdge.TOP) {
                if (onLeftHalf) PetParkSpot.CAMERA_RIGHT else PetParkSpot.CAMERA_LEFT
            } else {
                if (onLeftHalf) PetParkSpot.SIDE_RIGHT else PetParkSpot.SIDE_LEFT
            }
        }
    }

    private fun pickNextParkSpotAfterExcursion(): PetParkSpot {
        return when (parkMode) {
            PetParkMode.ALTERNATING -> when (currentParkSpot) {
                PetParkSpot.CAMERA_LEFT -> PetParkSpot.SIDE_LEFT
                PetParkSpot.CAMERA_RIGHT -> PetParkSpot.SIDE_RIGHT
                PetParkSpot.SIDE_LEFT -> PetParkSpot.CAMERA_RIGHT
                PetParkSpot.SIDE_RIGHT -> PetParkSpot.CAMERA_LEFT
            }

            PetParkMode.CAMERA_ONLY -> if (xPx < screenBounds.widthPx * 0.5f) {
                PetParkSpot.CAMERA_LEFT
            } else {
                PetParkSpot.CAMERA_RIGHT
            }

            PetParkMode.SIDE_ONLY -> if (xPx < screenBounds.widthPx * 0.5f) {
                PetParkSpot.SIDE_LEFT
            } else {
                PetParkSpot.SIDE_RIGHT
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
        if (loopMode != LoopMode.EVENT_DRIVEN || state == PetState.DRAGGING || state == PetState.PASSWORD_HIDE) {
            clearScheduledEvent()
            return
        }

        if (state == PetState.SLEEPING) {
            pendingEvent = PendingEvent.AMBIENT_DECISION
            pendingEventDelayMs = msUntilAmbientMs.coerceAtLeast(500L)
        } else {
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
                    val blinkDelay = director.nextBlinkDelayMs()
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

        val earliestVisualMs = minOf(
            if (scrollDimUntilMs > clockMs) scrollDimUntilMs else Long.MAX_VALUE,
            if (pettedHeartUntilMs > clockMs) pettedHeartUntilMs else Long.MAX_VALUE,
        )
        if (earliestVisualMs < Long.MAX_VALUE) {
            val visualDelay = (earliestVisualMs - clockMs).coerceAtLeast(50L)
            val currentDelay = pendingEventDelayMs
            if (currentDelay == null || visualDelay < currentDelay) {
                pendingEvent = PendingEvent.VISUAL_REFRESH
                pendingEventDelayMs = visualDelay
            }
        }
    }

    private fun clearScheduledEvent() {
        pendingEvent = PendingEvent.NONE
        pendingEventDelayMs = null
    }

    private fun clampPositionToScreen() {
        xPx = xPx.coerceIn(minXDrag, maxXDrag)
        yPx = yPx.coerceIn(0f, maxY)
    }

    companion object {
        private const val CAMERA_GAP_DP = 4f
        private const val SIDE_PEEK_HIDDEN_RATIO = 0.45f
        private const val SIDE_PEEK_MIN_FRACTION = 0.14f
        private const val SIDE_PEEK_MAX_FRACTION = 0.42f
        private const val THUMB_ZONE_START_FRACTION = 0.75f

        private const val WALK_SPEED_DP = 240f
        private const val CLIMB_SPEED_DP = 140f
        private const val SLIDE_SPEED_DP = 320f
        private const val ROPE_SPEED_DP = 320f
        private const val PARACHUTE_CROSS_SPEED_DP = 230f
        private const val SPRINT_SPEED_DP = 420f

        private const val GRAVITY_DP_PER_SEC2 = 1600f
        private const val MAX_FALL_SPEED_DP_PER_SEC = 1400f
        private const val PARACHUTE_GRAVITY_DP_PER_SEC2 = 420f
        private const val PARACHUTE_MAX_FALL_SPEED_DP_PER_SEC = 180f
        private const val PARACHUTE_SWAY_FREQ_RAD = 3.8f

        private const val MAX_THROW_SPEED_DP_PER_SEC = 1600f
        private const val AIR_DRAG_PER_SEC = 0.35f
        private const val LEDGE_LAND_TOLERANCE_DP = 14f
        private const val HOP_CLEARANCE_DP = 36f
        private const val SNAP_THROW_BIAS_SEC = 0.14f

        private const val WALK_FRAME_INTERVAL_SEC = 0.115f
        private const val STATIONARY_FRAME_INTERVAL_SEC = 0.14f

        private const val BLINK_DURATION_MS = 140L
        private const val TAP_SURPRISE_DURATION_MS = 500L
        private const val TEMPORARY_EMOTE_DURATION_MS = 1_600L

        private const val TYPING_ACTIVE_WINDOW_MS = 2_800L
        private const val TYPING_IDLE_EXIT_MS = 5_000L
        private const val TYPING_STREAK_BREAK_MS = 2_500L
        private const val TYPING_STAMINA_DECAY_DELAY_MS = 1_600L
        private const val KEYBOARD_SWEAT_SEC = 5f
        private const val KEYBOARD_EXHAUSTED_SEC = 15f
        private const val KEY_SPRINT_WINDOW_MS = 1_200L
        private const val KEY_SPRINT_IMPULSE_THRESHOLD = 5
        private const val KEY_SPRINT_COOLDOWN_MS = 5_000L
        private const val KEY_SPRINT_ALPHA = 0.65f

        private const val SCROLL_DIM_DURATION_MS = 1_400L
        private const val SCROLL_DIM_ALPHA = 0.50f

        private const val PETTED_HEART_DURATION_MS = 2_200L
        private const val ANNOYED_TAP_WINDOW_MS = 2_200L
        private const val ANNOYED_TAP_COUNT = 4
        private const val ANNOYED_LOOK_DURATION_MS = 900L
        private const val ANNOYED_HIDE_DURATION_MS = 3_500L
        private const val ANNOYED_HIDE_ALPHA = 0.50f

        private const val DIZZY_DURATION_MS = 2_400L
        private const val DOOMSCROLL_DURATION_MS = 3_200L
        private const val BATTERY_CHARGE_DURATION_SEC = 1.2f
        private const val VIDEO_POPCORN_SCALE = 0.78f

        private const val MIN_DT_SEC = 0.001f
        private const val MAX_DT_SEC = 0.1f
        private const val MAX_STATIONARY_DT_SEC = 0.5f

        private val WALK_CYCLE_FRAMES = intArrayOf(0, 1, 2, 1)
        private val NIGHTCAP_ELIGIBLE_STATES = setOf(
            PetState.IDLE,
            PetState.SLEEPING,
            PetState.ROAMING_EDGE,
            PetState.READING,
            PetState.UI_PERCH,
        )
    }
}
