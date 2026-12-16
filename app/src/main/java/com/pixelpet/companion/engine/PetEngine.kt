package com.pixelpet.companion.engine

import com.pixelpet.companion.behaviors.BehaviorDefinition
import com.pixelpet.companion.state.ActivityLevel
import com.pixelpet.companion.state.AppCategory
import com.pixelpet.companion.state.LedgeBounds
import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.triggers.TriggerEvent
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.random.Random

/**
 * Pure-Kotlin state machine & motion engine for the Pixel-Pet companion.
 *
 * Enforces:
 * - Zero clipping (strict [4dp .. screenWidth - petSize - 4dp] clamp)
 * - Permanent 100% alphaMultiplier (zero Auto-Ghost / scroll dim)
 * - Fixed punch-hole Camera Homebase with zero aimless side roaming
 * - Zero teleportation (all position changes animate smoothly at 60 FPS)
 * - Fixed non-blocking Keyboard perch strictly above IME & multiline input bar
 */
class PetEngine(
    private val clockMs: () -> Long = { System.nanoTime() / 1_000_000L },
    private val timeOfDayProvider: () -> Pair<Int, Int> = {
        val cal = Calendar.getInstance()
        cal.get(Calendar.HOUR_OF_DAY) to cal.get(Calendar.MINUTE)
    },
    private val director: BehaviorDirector = BehaviorDirector(),
    private val random: Random = Random.Default
) {
    private var settings = PetSettings()
    private var screen = PetScreenBounds(widthPx = 1080, heightPx = 2400, density = 3f)
    private var petSizePx = 108

    // World & trigger states
    private var paused = false
    private var screenOn = true
    private var activePackage = ""
    private var appCategory = AppCategory.GENERAL
    private var appEnteredAtMs = 0L
    private var isFullscreenApp = false
    private var isPortraitVideoApp = false
    private var isPasswordFocused = false
    private var keyboardBounds: com.pixelpet.companion.state.KeyboardBounds? = null
    private var focusedLedge: LedgeBounds? = null
    private var isMusicPlaying = false
    private var batteryPercent = 100
    private var isBatteryCharging = false

    // Position & movement (zero-teleport rule)
    private var initializedPosition = false
    private var currentX = 0f
    private var currentY = 0f
    private var direction = PetDirection.RIGHT
    private val waypoints = ArrayDeque<Pair<Float, Float>>()
    private var finalDestinationX = 0f
    private var finalDestinationY = 0f
    private var postArrivalDirection: PetDirection? = null
    private var lastFrameTickMs = 0L

    // Active behavior / timing
    private var state = PetState.IDLE_CAMERA
    private var activeBehavior: BehaviorDefinition? = null
    private var behaviorStartedMs = 0L
    private var behaviorEndsAtMs = 0L
    private var idleRestUntilMs = 0L
    private var quietAtCameraSinceMs = 0L

    // Transient / reaction override
    private var activeReaction: BehaviorDefinition? = null
    private var reactionEndsAtMs = 0L

    // Keyboard & Stamina (~15s continuous typing -> exhausted 5-8s)
    private var lastTypingImpulseMs = Long.MIN_VALUE / 2
    private var typingStaminaUsedMs = 0L
    private var lastStaminaSampleMs = 0L
    private var keyboardExhaustedUntilMs = 0L

    // Touch interaction (only active when user toggle enabled)
    private var isDragging = false
    private var tapCount = 0
    private var tapWindowStartMs = 0L
    private var interactionEndsAtMs = 0L
    private var interactionKind: InteractionKind? = null

    private enum class InteractionKind {
        PETTED,
        ANNOYED_HIDE
    }

    fun updateScreenBounds(bounds: PetScreenBounds) {
        val sizePx = dpToPx(settings.sizeDp, bounds.density).coerceAtLeast(24)
        val firstInit = !initializedPosition
        screen = bounds
        petSizePx = sizePx

        val (homeX, homeY, homeDir) = computeCameraHomebase()
        if (firstInit) {
            currentX = homeX
            currentY = homeY
            direction = homeDir
            initializedPosition = true
            val now = clockMs()
            quietAtCameraSinceMs = now
            idleRestUntilMs = now + 2_500L
        } else {
            currentX = clampX(currentX)
            currentY = clampY(currentY)
        }
        evaluateState(clockMs())
    }

    fun updateSettings(newSettings: PetSettings) {
        val oldCameraSide = settings.cameraSide
        val oldSize = settings.sizeDp
        settings = newSettings
        petSizePx = dpToPx(newSettings.sizeDp, screen.density).coerceAtLeast(24)

        if (initializedPosition) {
            currentX = clampX(currentX)
            currentY = clampY(currentY)
            if (oldCameraSide != newSettings.cameraSide || oldSize != newSettings.sizeDp) {
                if (!isKeyboardModeActive() && !isPortraitVideoCornerActive() && !isDragging) {
                    val (homeX, homeY, homeDir) = computeCameraHomebase()
                    scheduleSmoothPathTo(homeX, homeY, homeDir)
                }
            }
        }
        evaluateState(clockMs())
    }

    fun setPaused(paused: Boolean) {
        this.paused = paused
        if (paused) {
            waypoints.clear()
            activeReaction = null
        }
        evaluateState(clockMs())
    }

    fun updateAccessibilityWorld(
        packageName: String,
        category: AppCategory,
        keyboard: com.pixelpet.companion.state.KeyboardBounds?,
        ledge: LedgeBounds?,
        passwordFocused: Boolean,
        fullscreenApp: Boolean,
        portraitVideoApp: Boolean
    ) {
        val now = clockMs()
        if (packageName != activePackage) {
            activePackage = packageName
            appCategory = category
            appEnteredAtMs = now
        } else {
            appCategory = category
        }

        val hadKeyboard = isKeyboardModeActive()
        keyboardBounds = keyboard
        focusedLedge = ledge
        isPasswordFocused = passwordFocused
        isFullscreenApp = fullscreenApp
        isPortraitVideoApp = portraitVideoApp

        val hasKeyboardNow = isKeyboardModeActive()
        if (!hadKeyboard && hasKeyboardNow) {
            // Leaving camera cleanly for fixed keyboard perch
            activeReaction = null
            activeBehavior = null
            lastStaminaSampleMs = now
        } else if (hadKeyboard && !hasKeyboardNow) {
            typingStaminaUsedMs = 0L
            keyboardExhaustedUntilMs = 0L
            if (state == PetState.KEYBOARD_ACTIVE || state == PetState.KEYBOARD_EXHAUSTED) {
                activeBehavior = null
            }
        }
        evaluateState(now)
    }

    fun onTrigger(event: TriggerEvent) {
        val now = clockMs()
        when (event) {
            is TriggerEvent.ScreenPowerChanged -> {
                screenOn = event.isScreenOn
                if (!screenOn) {
                    waypoints.clear()
                    activeReaction = null
                    interactionKind = null
                } else {
                    lastFrameTickMs = now
                    quietAtCameraSinceMs = now
                }
            }

            TriggerEvent.UnlockPresent -> {
                if (canRunHomebaseTrigger(now)) {
                    pickAndStartReaction(BehaviorCategory.UNLOCK, now, isNotificationBurst = false)
                }
            }

            is TriggerEvent.NotificationArrived -> {
                if (canRunHomebaseTrigger(now)) {
                    pickAndStartReaction(
                        BehaviorCategory.NOTIFICATION,
                        now,
                        isNotificationBurst = event.isBurst
                    )
                }
            }

            is TriggerEvent.MusicPlaybackChanged -> {
                isMusicPlaying = event.isPlaying
                if (!event.isPlaying && activeBehavior?.category == BehaviorCategory.MUSIC) {
                    activeBehavior = null
                }
            }

            is TriggerEvent.HighVolumeDetected -> {
                if (canRunHomebaseTrigger(now) && isMusicPlaying) {
                    director.getBehaviorById("sys_volume_loud", now, respectCooldown = true)?.let {
                        startReaction(it, now)
                    }
                }
            }

            TriggerEvent.PowerConnected -> {
                isBatteryCharging = true
                if (canRunHomebaseTrigger(now)) {
                    pickAndStartReaction(BehaviorCategory.CHARGING, now, isNotificationBurst = false)
                }
            }

            is TriggerEvent.BatteryLevelChanged -> {
                batteryPercent = event.percent
                isBatteryCharging = event.isCharging
            }

            TriggerEvent.ShakeDetected -> {
                if (settings.shakeReactionEnabled && !paused && screenOn && !isFullscreenHiddenNow() && !isPasswordFocused) {
                    director.getBehaviorById("sys_shake_dizzy", now, respectCooldown = true)?.let {
                        startReaction(it, now)
                    }
                }
            }

            TriggerEvent.DoomscrollDetected -> {
                if (canRunHomebaseTrigger(now)) {
                    director.getBehaviorById("sys_doomscroll_shock", now, respectCooldown = true)?.let {
                        startReaction(it, now)
                    }
                }
            }

            TriggerEvent.TypingImpulse -> {
                lastTypingImpulseMs = now
                if (lastStaminaSampleMs == 0L) lastStaminaSampleMs = now
            }

            TriggerEvent.ScrollActivity -> {
                // Handled by ScrollTracker in Accessibility/Overlay pipeline; wake reading calm if needed.
            }
        }
        evaluateState(now)
    }

    fun onTouchDown() {
        quietAtCameraSinceMs = clockMs()
    }

    fun onPetted() {
        if (!isTouchAllowedNow()) return
        val now = clockMs()
        interactionKind = InteractionKind.PETTED
        interactionEndsAtMs = now + 2_600L
        quietAtCameraSinceMs = now
        evaluateState(now)
    }

    fun onTapped() {
        if (!isTouchAllowedNow()) return
        val now = clockMs()
        quietAtCameraSinceMs = now
        if (now - tapWindowStartMs > 1_800L) {
            tapWindowStartMs = now
            tapCount = 1
        } else {
            tapCount += 1
        }
        if (tapCount >= 4) {
            tapCount = 0
            interactionKind = InteractionKind.ANNOYED_HIDE
            interactionEndsAtMs = now + 3_200L
        }
        evaluateState(now)
    }

    fun onDragStarted() {
        if (!isTouchAllowedNow()) return
        isDragging = true
        waypoints.clear()
        state = PetState.CAMERA_INTERACTION
    }

    fun onDragMoved(rawWindowX: Float, rawWindowY: Float) {
        if (!isDragging) return
        currentX = clampX(rawWindowX)
        currentY = clampY(rawWindowY)
    }

    fun onDragEnded() {
        if (!isDragging) return
        isDragging = false
        val now = clockMs()
        quietAtCameraSinceMs = now
        val (homeX, homeY, homeDir) = computeCameraHomebase()
        scheduleSmoothPathTo(homeX, homeY, homeDir)
        evaluateState(now)
    }

    /**
     * Advances animation frames and 60 FPS perimeter/smooth motion.
     */
    fun tick(nowMs: Long = clockMs()): PetRenderSnapshot {
        if (lastFrameTickMs == 0L) lastFrameTickMs = nowMs
        val dtSec = ((nowMs - lastFrameTickMs).coerceIn(0L, 60L)) / 1000f
        lastFrameTickMs = nowMs

        if (initializedPosition && screenOn && !paused && !isDragging) {
            advanceMovement(dtSec)
            updateKeyboardStamina(nowMs)
            evaluateState(nowMs)
        }
        return currentSnapshot(nowMs)
    }

    fun currentSnapshot(nowMs: Long = clockMs()): PetRenderSnapshot {
        val currentMood = director.currentDailyMood(nowMs)
        if (!screenOn || paused || isFullscreenHiddenNow()) {
            return PetRenderSnapshot(
                xPx = currentX,
                yPx = currentY,
                alphaMultiplier = 1f,
                visible = false,
                touchable = false,
                loopMode = LoopMode.STOPPED_0_FPS,
                frameIntervalMs = 200L,
                direction = direction,
                appearance = PetAppearance(pose = PetPose.IDLE, emotion = currentMood.defaultEmotion),
                state = PetState.HIDDEN_FULLSCREEN,
                activeBehaviorId = null,
                dailyMood = currentMood
            )
        }

        val timeSlot = currentTimeSlot()
        val nightActive = director.isNightTimeActive(timeSlot, settings.nightModeEnabled)
        val touchableNow = isTouchAllowedNow()

        if (isDragging) {
            return PetRenderSnapshot(
                xPx = currentX,
                yPx = currentY,
                alphaMultiplier = 1f,
                visible = true,
                touchable = touchableNow,
                loopMode = LoopMode.MOVING_60_FPS,
                frameIntervalMs = 16L,
                direction = direction,
                appearance = PetAppearance(pose = PetPose.HANG_CAMERA, emotion = PetEmotion.CURIOUS),
                state = PetState.CAMERA_INTERACTION,
                activeBehaviorId = "drag",
                dailyMood = currentMood
            )
        }

        return when (state) {
            PetState.MOVING_TO_TARGET -> {
                val (pose, moveDir) = computeMovementPose()
                PetRenderSnapshot(
                    xPx = currentX,
                    yPx = currentY,
                    alphaMultiplier = 1f,
                    visible = true,
                    touchable = touchableNow,
                    loopMode = LoopMode.MOVING_60_FPS,
                    frameIntervalMs = 16L,
                    direction = moveDir,
                    appearance = PetAppearance(
                        pose = pose,
                        emotion = if (isPasswordFocused) PetEmotion.SHY_AWAY else currentMood.defaultEmotion,
                        prop = if (nightActive && !isKeyboardModeActive()) PetProp.NIGHT_CAP else PetProp.NONE
                    ),
                    state = PetState.MOVING_TO_TARGET,
                    activeBehaviorId = null,
                    dailyMood = currentMood
                )
            }

            PetState.PASSWORD_HIDE -> PetRenderSnapshot(
                xPx = currentX,
                yPx = currentY,
                alphaMultiplier = 1f,
                visible = true,
                touchable = false,
                loopMode = LoopMode.STOPPED_0_FPS,
                frameIntervalMs = 300L,
                direction = direction,
                appearance = PetAppearance(
                    pose = PetPose.COVER_EYES,
                    emotion = PetEmotion.SHY_AWAY
                ),
                state = PetState.PASSWORD_HIDE,
                activeBehaviorId = "password_hide",
                dailyMood = currentMood
            )

            PetState.PORTRAIT_VIDEO_CORNER -> {
                val crunchPhase = ((nowMs / 320L) % 2L).toInt()
                PetRenderSnapshot(
                    xPx = currentX,
                    yPx = currentY,
                    alphaMultiplier = 1f,
                    visible = true,
                    touchable = false,
                    loopMode = LoopMode.STATIONARY_LOW_FPS,
                    frameIntervalMs = 320L,
                    direction = direction,
                    appearance = PetAppearance(
                        pose = if (crunchPhase == 0) PetPose.SIT else PetPose.EATING,
                        emotion = PetEmotion.HAPPY,
                        prop = PetProp.POPCORN_BAG
                    ),
                    state = PetState.PORTRAIT_VIDEO_CORNER,
                    activeBehaviorId = "portrait_popcorn",
                    dailyMood = currentMood
                )
            }

            PetState.KEYBOARD_EXHAUSTED -> {
                val sweatAlt = ((nowMs / 220L) % 2L).toInt()
                PetRenderSnapshot(
                    xPx = currentX,
                    yPx = currentY,
                    alphaMultiplier = 1f,
                    visible = true,
                    touchable = false,
                    loopMode = LoopMode.STATIONARY_LOW_FPS,
                    frameIntervalMs = 220L,
                    direction = PetDirection.RIGHT,
                    appearance = PetAppearance(
                        pose = PetPose.EXHAUSTED,
                        emotion = PetEmotion.EXHAUSTED,
                        prop = if (sweatAlt == 0) PetProp.SWEAT_DROP_A else PetProp.SWEAT_DROP_B
                    ),
                    state = PetState.KEYBOARD_EXHAUSTED,
                    activeBehaviorId = "keyboard_exhausted",
                    dailyMood = currentMood
                )
            }

            PetState.BATTERY_LOW -> {
                val isBlink = ((nowMs / 2400L) % 6L) == 0L
                PetRenderSnapshot(
                    xPx = currentX,
                    yPx = currentY,
                    alphaMultiplier = 1f,
                    visible = true,
                    touchable = touchableNow,
                    loopMode = LoopMode.STATIONARY_LOW_FPS,
                    frameIntervalMs = 400L,
                    direction = direction,
                    appearance = PetAppearance(
                        pose = PetPose.EXHAUSTED,
                        emotion = PetEmotion.SLEEPY,
                        prop = if (nightActive) PetProp.NIGHT_CAP else PetProp.NONE,
                        isBlinking = isBlink
                    ),
                    state = PetState.BATTERY_LOW,
                    activeBehaviorId = "battery_low",
                    dailyMood = currentMood
                )
            }

            PetState.CAMERA_INTERACTION -> {
                val (app, dir) = buildInteractionAppearance(nowMs)
                PetRenderSnapshot(
                    xPx = currentX,
                    yPx = currentY,
                    alphaMultiplier = 1f,
                    visible = true,
                    touchable = touchableNow,
                    loopMode = LoopMode.STATIONARY_LOW_FPS,
                    frameIntervalMs = 220L,
                    direction = dir,
                    appearance = app,
                    state = PetState.CAMERA_INTERACTION,
                    activeBehaviorId = interactionKind?.name?.lowercase(),
                    dailyMood = currentMood
                )
            }

            PetState.SLEEPING -> {
                val zzzToggle = ((nowMs / 700L) % 2L).toInt()
                PetRenderSnapshot(
                    xPx = currentX,
                    yPx = currentY,
                    alphaMultiplier = 1f,
                    visible = true,
                    touchable = touchableNow,
                    loopMode = LoopMode.STOPPED_0_FPS,
                    frameIntervalMs = 700L,
                    direction = direction,
                    appearance = PetAppearance(
                        pose = PetPose.SLEEP,
                        emotion = PetEmotion.SLEEPY,
                        prop = if (nightActive) PetProp.NIGHT_CAP else PetProp.ZZZ_SMALL,
                        secondaryProp = if (nightActive) {
                            if (zzzToggle == 0) PetProp.ZZZ_SMALL else PetProp.ZZZ_LARGE
                        } else {
                            PetProp.NONE
                        }
                    ),
                    state = PetState.SLEEPING,
                    activeBehaviorId = "sleeping",
                    dailyMood = currentMood
                )
            }

            PetState.IDLE_CAMERA -> {
                PetRenderSnapshot(
                    xPx = currentX,
                    yPx = currentY,
                    alphaMultiplier = 1f,
                    visible = true,
                    touchable = touchableNow,
                    loopMode = LoopMode.STOPPED_0_FPS,
                    frameIntervalMs = 400L,
                    direction = direction,
                    appearance = PetAppearance(
                        pose = PetPose.IDLE,
                        emotion = if (nightActive) PetEmotion.SLEEPY else currentMood.defaultEmotion,
                        prop = if (nightActive) PetProp.NIGHT_CAP else PetProp.NONE
                    ),
                    state = PetState.IDLE_CAMERA,
                    activeBehaviorId = null,
                    dailyMood = currentMood
                )
            }

            else -> {
                val def = activeReaction ?: activeBehavior
                if (def == null) {
                    PetRenderSnapshot(
                        xPx = currentX,
                        yPx = currentY,
                        alphaMultiplier = 1f,
                        visible = true,
                        touchable = touchableNow,
                        loopMode = LoopMode.STOPPED_0_FPS,
                        frameIntervalMs = 240L,
                        direction = direction,
                        appearance = PetAppearance(pose = PetPose.IDLE, emotion = currentMood.defaultEmotion),
                        state = PetState.IDLE_CAMERA,
                        dailyMood = currentMood
                    )
                } else {
                    val startMs = if (def == activeReaction) behaviorStartedMs else behaviorStartedMs
                    val elapsed = (nowMs - startMs).coerceAtLeast(0L)
                    val frame = selectKeyframe(def, elapsed)
                    var resolvedAppearance = frame.appearance
                    val recentlyTyped = (nowMs - lastTypingImpulseMs) <= 1_800L
                    if (def.targetState == PetState.KEYBOARD_ACTIVE &&
                        recentlyTyped &&
                        typingStaminaUsedMs in 5_000L until KEYBOARD_EXHAUSTION_MS &&
                        resolvedAppearance.secondaryProp == PetProp.NONE
                    ) {
                        val sweatAlt = ((nowMs / 200L) % 2L).toInt()
                        resolvedAppearance = resolvedAppearance.copy(
                            secondaryProp = if (sweatAlt == 0) PetProp.SWEAT_DROP_A else PetProp.SWEAT_DROP_B
                        )
                    } else if (nightActive &&
                        def.targetState == PetState.MICRO_ACTIVITY &&
                        resolvedAppearance.prop == PetProp.NONE
                    ) {
                        resolvedAppearance = resolvedAppearance.copy(prop = PetProp.NIGHT_CAP)
                    }
                    // On keyboard idle pause (not typing for >1.8s), keep calm focused idle sit
                    if (def.targetState == PetState.KEYBOARD_ACTIVE && !recentlyTyped) {
                        resolvedAppearance = PetAppearance(
                            pose = PetPose.SIT,
                            emotion = currentMood.defaultEmotion,
                            prop = if (def.id == "kb_mini_laptop") PetProp.LAPTOP else PetProp.NONE
                        )
                    }
                    val frameRateMs = if (def.targetState == PetState.KEYBOARD_ACTIVE &&
                        recentlyTyped &&
                        typingStaminaUsedMs >= 5_000L
                    ) {
                        (def.frameIntervalMs * 0.72f).toLong().coerceAtLeast(120L)
                    } else {
                        def.frameIntervalMs
                    }
                    PetRenderSnapshot(
                        xPx = currentX,
                        yPx = currentY,
                        alphaMultiplier = 1f,
                        visible = true,
                        touchable = touchableNow,
                        loopMode = LoopMode.STATIONARY_LOW_FPS,
                        frameIntervalMs = frameRateMs,
                        direction = frame.direction ?: direction,
                        appearance = resolvedAppearance,
                        state = def.targetState,
                        activeBehaviorId = def.id,
                        dailyMood = currentMood
                    )
                }
            }
        }
    }

    /**
     * Exact delay until the next state change when stopped at 0 FPS (allows pure zero-CPU rest/sleep).
     */
    fun recommendedWakeDelayMs(nowMs: Long = clockMs()): Long? {
        if (!screenOn || paused || isFullscreenHiddenNow()) return null
        val snapshot = currentSnapshot(nowMs)
        if (snapshot.loopMode != LoopMode.STOPPED_0_FPS) return null

        if (state == PetState.IDLE_CAMERA) {
            val delays = mutableListOf<Long>()
            if (idleRestUntilMs > nowMs) {
                delays.add((idleRestUntilMs - nowMs).coerceAtLeast(100L))
            }
            if (shouldConsiderReading(nowMs) == false &&
                settings.homebaseTriggersEnabled &&
                appCategory == AppCategory.BROWSER_OR_READER
            ) {
                val readDelay = (maxOf(appEnteredAtMs, lastTypingImpulseMs) + READING_IDLE_DELAY_MS) - nowMs
                if (readDelay > 0L) delays.add(readDelay)
            }
            val nightActive = director.isNightTimeActive(currentTimeSlot(), settings.nightModeEnabled)
            val threshold = if (nightActive) {
                (BehaviorDirector.NIGHT_SLEEP_THRESHOLD_MS * settings.activityLevel.pauseScale).toLong()
            } else {
                (BehaviorDirector.DAY_SLEEP_THRESHOLD_MS * settings.activityLevel.pauseScale).toLong()
            }
            val sleepDelay = (quietAtCameraSinceMs + threshold) - nowMs
            if (sleepDelay > 0L) delays.add(sleepDelay)
            return delays.minOrNull() ?: 4_500L
        }
        return null
    }

    private fun evaluateState(nowMs: Long) {
        if (!initializedPosition) return
        if (!screenOn || paused || isFullscreenHiddenNow()) {
            state = PetState.HIDDEN_FULLSCREEN
            return
        }
        if (isDragging) {
            state = PetState.CAMERA_INTERACTION
            return
        }

        // Priority 1: Password hiding immediately
        if (isPasswordFocused) {
            activeReaction = null
            activeBehavior = null
            state = PetState.PASSWORD_HIDE
            return
        }

        // Priority 2: Keyboard & typing perch (fixed calm perch strictly above keyboard + multiline bar)
        if (isKeyboardModeActive()) {
            val (perchX, perchY) = computeKeyboardPerch()
            if (waypoints.isNotEmpty() || distance(currentX, currentY, perchX, perchY) > 16f) {
                if (distance(finalDestinationX, finalDestinationY, perchX, perchY) > 16f || waypoints.isEmpty()) {
                    scheduleSmoothPathTo(perchX, perchY, PetDirection.RIGHT)
                }
                state = PetState.MOVING_TO_TARGET
                return
            } else {
                // Smoothly track tiny multiline growth without breaking typing animation
                currentX = perchX
                currentY = smoothStep(currentY, perchY, maxStepPx = 8f * screen.density)
            }

            if (nowMs < keyboardExhaustedUntilMs) {
                state = PetState.KEYBOARD_EXHAUSTED
                return
            }

            if (activeBehavior == null ||
                activeBehavior?.category != BehaviorCategory.KEYBOARD ||
                nowMs >= behaviorEndsAtMs
            ) {
                val kbDef = director.pickTriggerVariant(
                    BehaviorCategory.KEYBOARD,
                    nowMs,
                    currentTimeSlot(),
                    screen.hasCameraCutout
                )
                if (kbDef != null) {
                    activeBehavior = kbDef
                    behaviorStartedMs = nowMs
                    behaviorEndsAtMs = nowMs + director.computeDurationMs(kbDef, settings.activityLevel)
                }
            }
            state = PetState.KEYBOARD_ACTIVE
            return
        }

        // Priority 3: Portrait Video Popcorn Corner
        if (isPortraitVideoCornerActive()) {
            val cornerX = if (settings.cameraSide == CameraSide.RIGHT) {
                maxVisibleX()
            } else {
                minVisibleX()
            }
            val cornerY = minVisibleY()
            if (waypoints.isNotEmpty() || distance(currentX, currentY, cornerX, cornerY) > 6f) {
                if (distance(finalDestinationX, finalDestinationY, cornerX, cornerY) > 6f || waypoints.isEmpty()) {
                    scheduleSmoothPathTo(cornerX, cornerY, if (settings.cameraSide == CameraSide.RIGHT) PetDirection.LEFT else PetDirection.RIGHT)
                }
                state = PetState.MOVING_TO_TARGET
                return
            }
            state = PetState.PORTRAIT_VIDEO_CORNER
            return
        }

        // Return smoothly to Camera Homebase whenever not already anchored there
        val (homeX, homeY, homeDir) = computeCameraHomebase()
        if (waypoints.isNotEmpty() || distance(currentX, currentY, homeX, homeY) > 6f) {
            if (distance(finalDestinationX, finalDestinationY, homeX, homeY) > 6f || waypoints.isEmpty()) {
                scheduleSmoothPathTo(homeX, homeY, homeDir)
            }
            state = PetState.MOVING_TO_TARGET
            return
        }
        direction = postArrivalDirection ?: homeDir

        // Priority 4a: Touch interaction (if toggle enabled)
        if (interactionKind != null && nowMs < interactionEndsAtMs && isTouchAllowedNow()) {
            state = PetState.CAMERA_INTERACTION
            return
        } else {
            interactionKind = null
        }

        // Priority 4b: Transient high-priority camera reactions (Unlock, Notification, Charge, Volume, Doomscroll, Dizzy)
        val reaction = activeReaction
        if (reaction != null && nowMs < reactionEndsAtMs) {
            state = reaction.targetState
            return
        } else {
            activeReaction = null
        }

        val timeSlot = currentTimeSlot()

        // Priority 5a: Music Vibing
        if (isMusicPlaying && settings.musicHeadphonesEnabled) {
            quietAtCameraSinceMs = nowMs
            val current = activeBehavior
            if (current == null || current.category != BehaviorCategory.MUSIC || nowMs >= behaviorEndsAtMs) {
                val musicDef = director.pickTriggerVariant(
                    BehaviorCategory.MUSIC,
                    nowMs,
                    timeSlot,
                    screen.hasCameraCutout
                )
                if (musicDef != null) {
                    startAmbientBehavior(musicDef, nowMs)
                }
            }
            state = PetState.MUSIC_VIBING
            return
        }

        // Priority 5b: Low Battery Dramatic Tiredness (<15%, not charging)
        if (batteryPercent < 15 && !isBatteryCharging) {
            state = PetState.BATTERY_LOW
            return
        }

        // Priority 5c: Reading Mode in Browsers/Readers after 8.5s without typing
        if (shouldConsiderReading(nowMs)) {
            quietAtCameraSinceMs = nowMs
            val current = activeBehavior
            if (current == null || current.category != BehaviorCategory.READING || nowMs >= behaviorEndsAtMs) {
                val readDef = director.pickTriggerVariant(
                    BehaviorCategory.READING,
                    nowMs,
                    timeSlot,
                    screen.hasCameraCutout
                )
                if (readDef != null) {
                    startAmbientBehavior(readDef, nowMs)
                }
            }
            state = PetState.READING
            return
        }

        // Priority 6a: Active Camera Micro-Activity or Ultra-Rare Event
        val ongoing = activeBehavior
        if (ongoing != null &&
            (ongoing.targetState == PetState.MICRO_ACTIVITY || ongoing.targetState == PetState.RARE_EVENT)
        ) {
            if (nowMs < behaviorEndsAtMs) {
                state = ongoing.targetState
                return
            } else {
                activeBehavior = null
                idleRestUntilMs = nowMs + director.idleRestDurationMs(
                    settings.activityLevel,
                    timeSlot,
                    settings.nightModeEnabled
                )
            }
        }

        // Priority 6b: Sleep at camera after quiet rest (faster at night)
        val quietDuration = (nowMs - quietAtCameraSinceMs).coerceAtLeast(0L)
        if (director.shouldEnterSleep(quietDuration, timeSlot, settings.nightModeEnabled, settings.activityLevel)) {
            state = PetState.SLEEPING
            return
        }

        // Priority 6c: Next Micro-Activity / Rare Event after calm idle pause
        if (nowMs >= idleRestUntilMs && settings.microAndRareEventsEnabled) {
            val nextBehavior = director.pickNextCameraBehavior(
                nowMs = nowMs,
                timeSlot = timeSlot,
                hasCameraCutout = screen.hasCameraCutout,
                allowMicroAndRare = settings.microAndRareEventsEnabled
            )
            if (nextBehavior != null) {
                startAmbientBehavior(nextBehavior, nowMs)
                state = nextBehavior.targetState
                return
            }
        }

        state = PetState.IDLE_CAMERA
    }

    private fun startAmbientBehavior(def: BehaviorDefinition, nowMs: Long) {
        activeBehavior = def
        behaviorStartedMs = nowMs
        behaviorEndsAtMs = nowMs + director.computeDurationMs(def, settings.activityLevel)
    }

    private fun pickAndStartReaction(
        category: BehaviorCategory,
        nowMs: Long,
        isNotificationBurst: Boolean
    ) {
        val def = director.pickTriggerVariant(
            category = category,
            nowMs = nowMs,
            timeSlot = currentTimeSlot(),
            hasCameraCutout = screen.hasCameraCutout,
            isNotificationBurst = isNotificationBurst
        ) ?: return
        startReaction(def, nowMs)
    }

    private fun startReaction(def: BehaviorDefinition, nowMs: Long) {
        activeReaction = def
        behaviorStartedMs = nowMs
        reactionEndsAtMs = nowMs + director.computeDurationMs(def, settings.activityLevel)
        quietAtCameraSinceMs = nowMs
    }

    private fun updateKeyboardStamina(nowMs: Long) {
        if (!isKeyboardModeActive() || isPasswordFocused) {
            lastStaminaSampleMs = nowMs
            return
        }
        if (lastStaminaSampleMs == 0L) {
            lastStaminaSampleMs = nowMs
            return
        }
        val delta = (nowMs - lastStaminaSampleMs).coerceIn(0L, 500L)
        lastStaminaSampleMs = nowMs

        if (nowMs < keyboardExhaustedUntilMs) return

        val activelyTyping = (nowMs - lastTypingImpulseMs) <= 1_800L
        if (activelyTyping) {
            typingStaminaUsedMs += delta
            if (typingStaminaUsedMs >= KEYBOARD_EXHAUSTION_MS) {
                typingStaminaUsedMs = 0L
                val pauseMs = 5_500L + random.nextLong(2_001L)
                keyboardExhaustedUntilMs = nowMs + pauseMs
            }
        } else {
            typingStaminaUsedMs = (typingStaminaUsedMs - delta * 2L).coerceAtLeast(0L)
        }
    }

    private fun advanceMovement(dtSec: Float) {
        if (waypoints.isEmpty() || dtSec <= 0f) return
        val wp = waypoints.first()
        val dx = wp.first - currentX
        val dy = wp.second - currentY
        val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()

        // Vertical climbs/slides move briskly along perimeter; horizontal walk moves smoothly
        val isVertical = abs(dy) > abs(dx)
        val speedDpPerSec = if (isVertical) VERTICAL_SPEED_DP_SEC else HORIZONTAL_SPEED_DP_SEC
        val step = speedDpPerSec * screen.density * dtSec

        if (abs(dx) > 1f) {
            direction = if (dx >= 0f) PetDirection.RIGHT else PetDirection.LEFT
        }

        if (dist <= step) {
            currentX = clampX(wp.first)
            currentY = clampY(wp.second)
            waypoints.removeFirst()
        } else {
            currentX = clampX(currentX + (dx / dist) * step)
            currentY = clampY(currentY + (dy / dist) * step)
        }
    }

    private fun computeMovementPose(): Pair<PetPose, PetDirection> {
        val wp = waypoints.firstOrNull() ?: return PetPose.IDLE to direction
        val dx = wp.first - currentX
        val dy = wp.second - currentY
        val ticks = (clockMs() / 120L).toInt()
        return if (abs(dy) > abs(dx) + 4f) {
            if (dy > 0f) {
                // Sliding down edge looks playful & nimble
                PetPose.SLIDE to direction
            } else {
                val climbPose = if (ticks % 2 == 0) PetPose.CLIMB_A else PetPose.CLIMB_B
                climbPose to direction
            }
        } else {
            val walkPose = if (ticks % 2 == 0) PetPose.WALK_A else PetPose.WALK_B
            val walkDir = if (dx >= 0f) PetDirection.RIGHT else PetDirection.LEFT
            walkPose to walkDir
        }
    }

    private fun scheduleSmoothPathTo(targetX: Float, targetY: Float, endDir: PetDirection) {
        val cx = clampX(targetX)
        val cy = clampY(targetY)
        finalDestinationX = cx
        finalDestinationY = cy
        postArrivalDirection = endDir
        waypoints.clear()

        val verticalDelta = abs(cy - currentY)
        val minPerimeterThresholdPx = 28f * screen.density
        if (verticalDelta > minPerimeterThresholdPx) {
            // Hug visible left margin so companion NEVER crosses central text area
            val perimeterX = minVisibleX()
            if (abs(currentX - perimeterX) > 6f) {
                waypoints.addLast(perimeterX to currentY)
            }
            waypoints.addLast(perimeterX to cy)
            if (abs(cx - perimeterX) > 6f) {
                waypoints.addLast(cx to cy)
            }
        } else {
            waypoints.addLast(cx to cy)
        }
    }

    /**
     * Computes fixed punch-hole Camera Homebase strictly inside visible display bounds.
     */
    fun computeCameraHomebase(): Triple<Float, Float, PetDirection> {
        val marginToCutout = 2f * screen.density
        val minX = minVisibleX()
        val maxX = maxVisibleX()
        val y = if (screen.hasCameraCutout && screen.cameraCutoutBottomPx > 0) {
            clampY((screen.cameraCutoutBottomPx - petSizePx + 2f * screen.density))
        } else {
            clampY(screen.safeTopPx.toFloat().coerceAtLeast(minVisibleY()))
        }

        if (!screen.hasCameraCutout || screen.cameraCutoutRightPx <= screen.cameraCutoutLeftPx) {
            val fallbackX = if (settings.cameraSide == CameraSide.RIGHT) {
                clampX(maxX - 8f * screen.density)
            } else {
                clampX(minX + 8f * screen.density)
            }
            val dir = if (settings.cameraSide == CameraSide.RIGHT) PetDirection.LEFT else PetDirection.RIGHT
            return Triple(fallbackX, y, dir)
        }

        val rightAnchor = screen.cameraCutoutRightPx.toFloat() + marginToCutout
        val leftAnchor = screen.cameraCutoutLeftPx.toFloat() - petSizePx - marginToCutout

        val (resolvedX, resolvedDir) = when (settings.cameraSide) {
            CameraSide.RIGHT -> {
                if (rightAnchor <= maxX) {
                    rightAnchor to PetDirection.LEFT
                } else {
                    clampX(leftAnchor) to PetDirection.RIGHT
                }
            }

            CameraSide.LEFT -> {
                if (leftAnchor >= minX) {
                    leftAnchor to PetDirection.RIGHT
                } else {
                    clampX(rightAnchor) to PetDirection.LEFT
                }
            }
        }
        return Triple(clampX(resolvedX), y, resolvedDir)
    }

    /**
     * Phase 3 Keyboard Fix: ONE fixed calm perch strictly ABOVE keyboard & focused multiline input box,
     * hugging safe left edge so typed text and right-aligned Send/Mic icons are never blocked.
     */
    fun computeKeyboardPerch(): Pair<Float, Float> {
        val kb = keyboardBounds
        val minY = minVisibleY()
        val maxY = maxVisibleY()
        val perchX = minVisibleX()

        if (kb == null || !kb.isVisible) {
            return perchX to clampY((screen.heightPx * 0.52f) - petSizePx)
        }

        val ledge = focusedLedge
        val maxInputBarOffsetPx = 220f * screen.density
        val obstructionTopPx = if (ledge != null &&
            ledge.top < kb.top &&
            ledge.top > screen.safeTopPx + petSizePx &&
            (kb.top - ledge.top) <= maxInputBarOffsetPx
        ) {
            min(kb.top, ledge.top)
        } else {
            kb.top
        }

        val rawY = obstructionTopPx - petSizePx - (2f * screen.density)
        return perchX to rawY.coerceIn(minY, maxY)
    }

    private fun buildInteractionAppearance(nowMs: Long): Pair<PetAppearance, PetDirection> {
        return when (interactionKind) {
            InteractionKind.PETTED -> PetAppearance(
                pose = PetPose.SHY_COVER,
                emotion = PetEmotion.BLUSH,
                prop = PetProp.HEART
            ) to direction

            InteractionKind.ANNOYED_HIDE -> {
                val elapsed = 3_200L - (interactionEndsAtMs - nowMs)
                if (elapsed < 1_100L) {
                    PetAppearance(
                        pose = PetPose.IDLE,
                        emotion = PetEmotion.ANNOYED
                    ) to direction
                } else {
                    PetAppearance(
                        pose = PetPose.PEEK_BEHIND_CAMERA,
                        emotion = PetEmotion.ANNOYED
                    ) to direction
                }
            }

            null -> PetAppearance() to direction
        }
    }

    private fun selectKeyframe(def: BehaviorDefinition, elapsedMs: Long): com.pixelpet.companion.behaviors.BehaviorKeyframe {
        val frames = def.keyframes
        if (frames.isEmpty()) {
            return com.pixelpet.companion.behaviors.BehaviorKeyframe(PetAppearance())
        }
        if (frames.size == 1) return frames.first()
        val totalCycle = frames.sumOf { it.durationMs.coerceAtLeast(80L) }.coerceAtLeast(80L)
        val cyclePos = if (def.loopKeyframes) {
            elapsedMs % totalCycle
        } else {
            elapsedMs.coerceAtMost(totalCycle - 1L)
        }
        var acc = 0L
        for (kf in frames) {
            acc += kf.durationMs.coerceAtLeast(80L)
            if (cyclePos < acc) return kf
        }
        return frames.last()
    }

    private fun shouldConsiderReading(nowMs: Long): Boolean {
        if (!settings.homebaseTriggersEnabled) return false
        if (appCategory != AppCategory.BROWSER_OR_READER) return false
        val lastEventMs = maxOf(appEnteredAtMs, lastTypingImpulseMs)
        return (nowMs - lastEventMs) >= READING_IDLE_DELAY_MS
    }

    private fun canRunHomebaseTrigger(nowMs: Long): Boolean {
        return settings.homebaseTriggersEnabled &&
            !paused &&
            screenOn &&
            !isFullscreenHiddenNow() &&
            !isPasswordFocused &&
            !isKeyboardModeActive() &&
            !isPortraitVideoCornerActive()
    }

    private fun isKeyboardModeActive(): Boolean =
        settings.keyboardModeEnabled && (keyboardBounds?.isVisible == true)

    private fun isPortraitVideoCornerActive(): Boolean =
        settings.portraitVideoPopcornEnabled &&
            isPortraitVideoApp &&
            !isFullscreenHiddenNow() &&
            !screen.isLandscape &&
            !isKeyboardModeActive()

    private fun isFullscreenHiddenNow(): Boolean =
        settings.fullscreenAutoHideEnabled && (isFullscreenApp || screen.isLandscape)

    private fun isTouchAllowedNow(): Boolean =
        settings.touchInteractionEnabled &&
            !paused &&
            screenOn &&
            !isKeyboardModeActive() &&
            !isPasswordFocused &&
            !isFullscreenHiddenNow()

    fun minVisibleX(): Float {
        val marginPx = 4f * screen.density
        return maxOf(marginPx, screen.safeLeftPx.toFloat()).coerceAtMost(maxVisibleX())
    }

    fun maxVisibleX(): Float {
        val marginPx = 4f * screen.density
        val raw = minOf(
            screen.widthPx - petSizePx - marginPx,
            screen.widthPx - screen.safeRightPx - petSizePx.toFloat()
        )
        return raw.coerceAtLeast(marginPx)
    }

    fun minVisibleY(): Float = (2f * screen.density).coerceAtMost(maxVisibleY())

    fun maxVisibleY(): Float {
        val marginPx = 4f * screen.density
        val raw = minOf(
            screen.heightPx - petSizePx - marginPx,
            screen.heightPx - screen.safeBottomPx - petSizePx.toFloat()
        )
        return raw.coerceAtLeast(2f * screen.density)
    }

    private fun clampX(x: Float): Float = x.coerceIn(minVisibleX(), maxVisibleX())
    private fun clampY(y: Float): Float = y.coerceIn(minVisibleY(), maxVisibleY())

    private fun currentTimeSlot(): TimeOfDaySlot {
        val (h, m) = timeOfDayProvider()
        return BehaviorDirector.timeSlotFor(h, m)
    }

    private fun dpToPx(dp: Int, density: Float): Int = (dp * density + 0.5f).toInt()

    private fun distance(x1: Float, y1: Float, x2: Float, y2: Float): Float =
        hypot((x2 - x1).toDouble(), (y2 - y1).toDouble()).toFloat()

    private fun smoothStep(current: Float, target: Float, maxStepPx: Float): Float {
        val delta = target - current
        return if (abs(delta) <= maxStepPx) target else current + if (delta > 0f) maxStepPx else -maxStepPx
    }

    companion object {
        const val KEYBOARD_EXHAUSTION_MS = 15_000L
        const val READING_IDLE_DELAY_MS = 8_500L
        const val HORIZONTAL_SPEED_DP_SEC = 260f
        const val VERTICAL_SPEED_DP_SEC = 460f
    }
}
