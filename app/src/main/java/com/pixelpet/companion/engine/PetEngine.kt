package com.pixelpet.companion.engine

import com.pixelpet.companion.behaviors.BehaviorDefinition
import com.pixelpet.companion.behaviors.BehaviorKeyframe
import com.pixelpet.companion.state.AppCategory
import com.pixelpet.companion.state.LedgeBounds
import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.triggers.SeasonAndHolidayResolver
import com.pixelpet.companion.triggers.TriggerEvent
import java.time.LocalDate
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.random.Random

/**
 * Pure-Kotlin state machine & motion engine for the Pixel-Pet companion (v0.4.0).
 *
 * Guarantees:
 * - Companion stays firmly on its Camera Homebase next to the front camera cutout
 *   for ALL status bar & app modes (Social Video, Music, Reading, Hardware, Seasonal, etc.).
 * - ONLY reason to leave Camera Homebase is an open keyboard (grounded walk down & back up).
 * - Zero climbing/sliding/edge-roaming/corner overlap; strict 4dp visible bounds; 100% alpha.
 * - Daily / seasonal / holiday outfit overlay rotation + Silent/DND + Inactivity & Night empathy.
 */
class PetEngine(
    private val clockMs: () -> Long = { System.nanoTime() / 1_000_000L },
    private val timeOfDayProvider: () -> Pair<Int, Int> = {
        val cal = Calendar.getInstance()
        cal.get(Calendar.HOUR_OF_DAY) to cal.get(Calendar.MINUTE)
    },
    private val dateProvider: () -> LocalDate = { LocalDate.now() },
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
    private var isFrontCameraActive = false
    private var isBackCameraActive = false
    private var isTorchActive = false
    private var isAirplaneMode = false
    private var isQuietMode = false

    // Outfits (daily + seasonal + holiday override)
    private var currentOutfit: PetOutfit = PetOutfit.NONE
    private var outfitDate: LocalDate? = null
    private var outfitSlotIndex: Int = -1

    // Position & movement (zero-teleport rule, Camera <-> Keyboard only)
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

    // Attention & Late-Night Empathy
    private var lastUserActivityAtMs = 0L
    private var knockedThisIdlePeriod = false
    private var lastLateNightEmpathyMs = 0L

    // App-Context reaction throttling
    private var lastAppContextCategoryTriggered: AppCategory? = null
    private var lastAppContextTriggerMs = Long.MIN_VALUE / 2

    // Transient / reaction override
    private var activeReaction: BehaviorDefinition? = null
    private var reactionEndsAtMs = 0L

    // Keyboard & Stamina (~15s continuous typing -> exhausted 5-8s)
    private var lastTypingImpulseMs = Long.MIN_VALUE / 2
    private var typingStaminaUsedMs = 0L
    private var lastStaminaSampleMs = 0L
    private var keyboardExhaustedUntilMs = 0L

    // Touch interaction (only active when user toggle enabled; always OFF by default)
    private var isDragging = false
    private var tapCount = 0
    private var tapWindowStartMs = 0L
    private var interactionEndsAtMs = 0L
    private var interactionKind: InteractionKind? = null

    private enum class InteractionKind {
        PETTED,
        SHY_HIDE
    }

    fun updateScreenBounds(bounds: PetScreenBounds) {
        val sizePx = dpToPx(settings.sizeDp, bounds.density).coerceAtLeast(24)
        val firstInit = !initializedPosition
        screen = bounds
        petSizePx = sizePx

        val (homeX, homeY, homeDir) = computeCameraHomebase()
        val now = clockMs()
        refreshOutfitIfNeeded(forceNewDayOrSlot = firstInit)

        if (firstInit) {
            currentX = homeX
            currentY = homeY
            direction = homeDir
            initializedPosition = true
            quietAtCameraSinceMs = now
            lastUserActivityAtMs = now
            lastLateNightEmpathyMs = now
            idleRestUntilMs = now + 2_500L
        } else {
            currentX = clampX(currentX)
            currentY = clampY(currentY)
        }
        evaluateState(now)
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
                if (!isKeyboardModeActive() && !isDragging) {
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
        val packageChanged = packageName != activePackage
        if (packageChanged) {
            activePackage = packageName
            appCategory = category
            appEnteredAtMs = now
            recordUserActivity(now)
            if (activeBehavior?.targetState == PetState.SOCIAL_VIDEO_MODE && category != AppCategory.PORTRAIT_VIDEO) {
                activeBehavior = null
            }
            if (activeBehavior?.targetState == PetState.READING && category != AppCategory.BROWSER_OR_READER) {
                activeBehavior = null
            }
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
            activeReaction = null
            activeBehavior = null
            lastStaminaSampleMs = now
            recordUserActivity(now)
        } else if (hadKeyboard && !hasKeyboardNow) {
            typingStaminaUsedMs = 0L
            keyboardExhaustedUntilMs = 0L
            if (state == PetState.KEYBOARD_ACTIVE || state == PetState.KEYBOARD_EXHAUSTED) {
                activeBehavior = null
            }
        }

        if (packageChanged && canRunHomebaseTrigger(now)) {
            maybeTriggerAppContextReaction(category, now)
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
                    recordUserActivity(now)
                }
            }

            TriggerEvent.UnlockPresent -> {
                recordUserActivity(now)
                refreshOutfitIfNeeded(forceNewDayOrSlot = false)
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

            TriggerEvent.BatteryFullReached -> {
                if (canRunHomebaseTrigger(now)) {
                    pickAndStartReaction(BehaviorCategory.BATTERY_FULL, now, isNotificationBurst = false)
                }
            }

            TriggerEvent.ShakeDetected -> {
                if (settings.shakeReactionEnabled && !paused && screenOn && !isFullscreenHiddenNow() && !isPasswordFocused) {
                    recordUserActivity(now)
                    director.getBehaviorById("sys_shake_dizzy", now, respectCooldown = true)?.let {
                        startReaction(it, now)
                    }
                }
            }

            is TriggerEvent.TiltDetected -> {
                if (canRunHomebaseTrigger(now)) {
                    val id = if (event.direction == TiltDirection.LEFT) {
                        "tilt_brace_left"
                    } else {
                        "tilt_brace_right"
                    }
                    director.getBehaviorById(id, now, respectCooldown = true)?.let {
                        startReaction(it, now)
                    }
                }
            }

            is TriggerEvent.FrontCameraActiveChanged -> {
                isFrontCameraActive = event.active
                if (!event.active && activeBehavior?.targetState == PetState.CAMERA_SELFIE_POSE) {
                    activeBehavior = null
                }
            }

            is TriggerEvent.BackCameraActiveChanged -> {
                isBackCameraActive = event.active
                if (!event.active && activeBehavior?.targetState == PetState.CAMERA_SNAP) {
                    activeBehavior = null
                }
            }

            is TriggerEvent.TorchChanged -> {
                isTorchActive = event.enabled
                if (!event.enabled && activeBehavior?.targetState == PetState.TORCH_REACTION) {
                    activeBehavior = null
                }
            }

            TriggerEvent.BluetoothAudioConnected -> {
                if (canRunHomebaseTrigger(now)) {
                    pickAndStartReaction(BehaviorCategory.HARDWARE_BLUETOOTH, now, isNotificationBurst = false)
                }
            }

            is TriggerEvent.AirplaneModeChanged -> {
                val flippedOn = event.enabled && !isAirplaneMode
                isAirplaneMode = event.enabled
                if (flippedOn && canRunHomebaseTrigger(now)) {
                    val id = if (random.nextBoolean()) "airplane_pilot_goggles" else "airplane_paper_plane"
                    director.getBehaviorById(id, now, respectCooldown = true)?.let {
                        startReaction(it, now)
                    }
                }
            }

            is TriggerEvent.ConnectivityChanged -> {
                if (event.isOffline && canRunHomebaseTrigger(now)) {
                    director.getBehaviorById("net_signal_search", now, respectCooldown = true)?.let {
                        startReaction(it, now)
                    }
                }
            }

            is TriggerEvent.QuietModeChanged -> {
                isQuietMode = event.isQuiet
                if (event.triggeredNow && canRunHomebaseTrigger(now)) {
                    director.getBehaviorById("sys_shush_quiet", now, respectCooldown = true)?.let {
                        startReaction(it, now)
                    }
                }
            }

            TriggerEvent.DoomscrollDetected -> {
                recordUserActivity(now)
                if (canRunHomebaseTrigger(now)) {
                    director.getBehaviorById("sys_doomscroll_shock", now, respectCooldown = true)?.let {
                        startReaction(it, now)
                    }
                }
            }

            TriggerEvent.TypingImpulse -> {
                lastTypingImpulseMs = now
                recordUserActivity(now)
                if (lastStaminaSampleMs == 0L) lastStaminaSampleMs = now
            }

            TriggerEvent.ScrollActivity -> {
                recordUserActivity(now)
            }
        }
        evaluateState(now)
    }

    fun onTouchDown() {
        val now = clockMs()
        quietAtCameraSinceMs = now
        recordUserActivity(now)
    }

    fun onPetted() {
        if (!isTouchAllowedNow()) return
        val now = clockMs()
        interactionKind = InteractionKind.PETTED
        interactionEndsAtMs = now + 2_600L
        quietAtCameraSinceMs = now
        recordUserActivity(now)
        evaluateState(now)
    }

    fun onTapped() {
        if (!isTouchAllowedNow()) return
        val now = clockMs()
        quietAtCameraSinceMs = now
        recordUserActivity(now)
        if (now - tapWindowStartMs > 1_800L) {
            tapWindowStartMs = now
            tapCount = 1
        } else {
            tapCount += 1
        }
        if (tapCount >= 4) {
            tapCount = 0
            interactionKind = InteractionKind.SHY_HIDE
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
        recordUserActivity(now)
        val (homeX, homeY, homeDir) = computeCameraHomebase()
        scheduleSmoothPathTo(homeX, homeY, homeDir)
        evaluateState(now)
    }

    /**
     * Advances animation frames and 60 FPS Camera <-> Keyboard grounded walking motion.
     */
    fun tick(nowMs: Long = clockMs()): PetRenderSnapshot {
        if (lastFrameTickMs == 0L) lastFrameTickMs = nowMs
        val dtSec = ((nowMs - lastFrameTickMs).coerceIn(0L, 60L)) / 1000f
        lastFrameTickMs = nowMs

        if (initializedPosition && screenOn && !paused && !isDragging) {
            refreshOutfitIfNeeded(forceNewDayOrSlot = false)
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
                appearance = withActiveOutfit(
                    PetAppearance(pose = PetPose.IDLE, emotion = currentMood.defaultEmotion)
                ),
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
                appearance = withActiveOutfit(
                    PetAppearance(pose = PetPose.HANG_CAMERA, emotion = PetEmotion.CURIOUS)
                ),
                state = PetState.CAMERA_INTERACTION,
                activeBehaviorId = "drag",
                dailyMood = currentMood
            )
        }

        return when (state) {
            PetState.MOVING_TO_TARGET -> {
                val (pose, moveDir) = computeMovementPose(nowMs)
                PetRenderSnapshot(
                    xPx = currentX,
                    yPx = currentY,
                    alphaMultiplier = 1f,
                    visible = true,
                    touchable = touchableNow,
                    loopMode = LoopMode.MOVING_60_FPS,
                    frameIntervalMs = 16L,
                    direction = moveDir,
                    appearance = withActiveOutfit(
                        PetAppearance(
                            pose = pose,
                            emotion = if (isPasswordFocused) PetEmotion.SHY_AWAY else currentMood.defaultEmotion,
                            prop = if (nightActive && !isKeyboardModeActive()) PetProp.NIGHT_CAP else PetProp.NONE
                        )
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
                appearance = withActiveOutfit(
                    PetAppearance(pose = PetPose.COVER_EYES, emotion = PetEmotion.SHY_AWAY)
                ),
                state = PetState.PASSWORD_HIDE,
                activeBehaviorId = "password_hide",
                dailyMood = currentMood
            )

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
                    appearance = withActiveOutfit(
                        PetAppearance(
                            pose = PetPose.EXHAUSTED,
                            emotion = PetEmotion.EXHAUSTED,
                            prop = if (sweatAlt == 0) PetProp.SWEAT_DROP_A else PetProp.SWEAT_DROP_B
                        )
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
                    appearance = withActiveOutfit(
                        PetAppearance(
                            pose = PetPose.EXHAUSTED,
                            emotion = PetEmotion.SLEEPY,
                            prop = if (nightActive) PetProp.NIGHT_CAP else PetProp.NONE,
                            isBlinking = isBlink
                        )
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
                    appearance = withActiveOutfit(app),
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
                    appearance = withActiveOutfit(
                        PetAppearance(
                            pose = PetPose.SLEEP,
                            emotion = PetEmotion.SLEEPY,
                            prop = if (nightActive) PetProp.NIGHT_CAP else PetProp.ZZZ_SMALL,
                            secondaryProp = if (nightActive) {
                                if (zzzToggle == 0) PetProp.ZZZ_SMALL else PetProp.ZZZ_LARGE
                            } else {
                                PetProp.NONE
                            }
                        )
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
                    appearance = withActiveOutfit(
                        PetAppearance(
                            pose = PetPose.IDLE,
                            emotion = if (nightActive) PetEmotion.SLEEPY else currentMood.defaultEmotion,
                            prop = if (nightActive) PetProp.NIGHT_CAP else PetProp.NONE
                        )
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
                        appearance = withActiveOutfit(
                            PetAppearance(pose = PetPose.IDLE, emotion = currentMood.defaultEmotion)
                        ),
                        state = PetState.IDLE_CAMERA,
                        dailyMood = currentMood
                    )
                } else {
                    val elapsed = (nowMs - behaviorStartedMs).coerceAtLeast(0L)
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
                        appearance = withActiveOutfit(resolvedAppearance, forceSuppress = def.suppressOutfit),
                        state = def.targetState,
                        activeBehaviorId = def.id,
                        dailyMood = currentMood
                    )
                }
            }
        }
    }

    /**
     * Exact delay until the next scheduled transition when stopped at 0 FPS (pure zero-CPU rest/sleep).
     */
    fun recommendedWakeDelayMs(nowMs: Long = clockMs()): Long? {
        if (!screenOn || paused || isFullscreenHiddenNow()) return null
        val snapshot = currentSnapshot(nowMs)
        if (snapshot.loopMode != LoopMode.STOPPED_0_FPS) return null

        val delays = mutableListOf<Long>()
        if (state == PetState.IDLE_CAMERA) {
            if (idleRestUntilMs > nowMs) {
                delays.add((idleRestUntilMs - nowMs).coerceAtLeast(100L))
            }
            if (!shouldConsiderReading(nowMs) &&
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
        }

        if ((state == PetState.IDLE_CAMERA || state == PetState.SLEEPING) &&
            settings.homebaseTriggersEnabled &&
            !knockedThisIdlePeriod
        ) {
            val knockDelay = (lastUserActivityAtMs + INACTIVITY_KNOCK_DELAY_MS) - nowMs
            if (knockDelay > 0L) delays.add(knockDelay)
        }

        if (state == PetState.SLEEPING && isLateNightWindow() && settings.nightModeEnabled) {
            val empathyDelay = (lastLateNightEmpathyMs + LATE_NIGHT_EMPATHY_INTERVAL_MS) - nowMs
            if (empathyDelay > 0L) delays.add(empathyDelay)
        }

        return delays.minOrNull()
    }

    fun activeOutfit(): PetOutfit = currentOutfit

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

        val today = dateProvider()
        val currentSeason = SeasonAndHolidayResolver.resolveSeason(today)
        val currentHoliday = SeasonAndHolidayResolver.resolveHoliday(today)
        val timeSlot = currentTimeSlot()

        // Priority 2: Keyboard Perch (ONLY mode permitted to leave Camera Homebase)
        if (isKeyboardModeActive()) {
            val (perchX, perchY) = computeKeyboardPerch()
            if (waypoints.isNotEmpty() || distance(currentX, currentY, perchX, perchY) > 16f) {
                if (distance(finalDestinationX, finalDestinationY, perchX, perchY) > 16f || waypoints.isEmpty()) {
                    scheduleSmoothPathTo(perchX, perchY, PetDirection.RIGHT)
                }
                state = PetState.MOVING_TO_TARGET
                return
            } else {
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
                    category = BehaviorCategory.KEYBOARD,
                    nowMs = nowMs,
                    timeSlot = timeSlot,
                    hasCameraCutout = screen.hasCameraCutout,
                    season = currentSeason,
                    holiday = currentHoliday,
                    quietMode = isQuietMode
                )
                if (kbDef != null) {
                    startAmbientBehavior(kbDef, nowMs)
                }
            }
            state = PetState.KEYBOARD_ACTIVE
            return
        }

        // Return smoothly to Camera Homebase for EVERY other status bar / app / hardware mode
        val (homeX, homeY, homeDir) = computeCameraHomebase()
        if (waypoints.isNotEmpty() || distance(currentX, currentY, homeX, homeY) > 6f) {
            if (distance(finalDestinationX, finalDestinationY, homeX, homeY) > 6f || waypoints.isEmpty()) {
                scheduleSmoothPathTo(homeX, homeY, homeDir)
            }
            state = PetState.MOVING_TO_TARGET
            return
        }
        direction = postArrivalDirection ?: homeDir

        // Priority 3: Touch interaction (only when user explicitly enabled touch toggle)
        if (interactionKind != null && nowMs < interactionEndsAtMs && isTouchAllowedNow()) {
            state = PetState.CAMERA_INTERACTION
            return
        } else {
            interactionKind = null
        }

        // Priority 4: Transient high-priority camera reactions (Unlock, Notifications, Charge, Full Battery,
        // BT Ready, Volume, Doomscroll, Dizzy, Tilt, Quiet Shush, Network Loss, Glass Knock, Night Empathy)
        val reaction = activeReaction
        if (reaction != null && nowMs < reactionEndsAtMs) {
            state = reaction.targetState
            return
        } else {
            activeReaction = null
        }

        // Priority 5: Active Camera / Torch hardware checks right at the front camera
        if (settings.homebaseTriggersEnabled && isFrontCameraActive) {
            val current = activeBehavior
            if (current == null || current.targetState != PetState.CAMERA_SELFIE_POSE || nowMs >= behaviorEndsAtMs) {
                val selfie = director.pickTriggerVariant(
                    category = BehaviorCategory.HARDWARE_CAMERA,
                    nowMs = nowMs,
                    timeSlot = timeSlot,
                    hasCameraCutout = screen.hasCameraCutout,
                    season = currentSeason,
                    holiday = currentHoliday,
                    quietMode = isQuietMode
                )
                // Filter strictly for front-camera selfie poses when front cam is active
                val selfiePicked = if (selfie?.targetState == PetState.CAMERA_SELFIE_POSE) {
                    selfie
                } else {
                    director.getBehaviorById(
                        if (random.nextBoolean()) "cam_selfie_peace" else "cam_selfie_groom",
                        nowMs,
                        respectCooldown = false
                    )
                }
                if (selfiePicked != null) startAmbientBehavior(selfiePicked, nowMs)
            }
            state = PetState.CAMERA_SELFIE_POSE
            return
        }

        if (settings.homebaseTriggersEnabled && isBackCameraActive) {
            val current = activeBehavior
            if (current == null || current.targetState != PetState.CAMERA_SNAP || nowMs >= behaviorEndsAtMs) {
                director.getBehaviorById("cam_back_snap", nowMs, respectCooldown = false)?.let {
                    startAmbientBehavior(it, nowMs)
                }
            }
            state = PetState.CAMERA_SNAP
            return
        }

        if (settings.homebaseTriggersEnabled && isTorchActive) {
            val current = activeBehavior
            if (current == null || current.targetState != PetState.TORCH_REACTION || nowMs >= behaviorEndsAtMs) {
                val torchDef = director.pickTriggerVariant(
                    category = BehaviorCategory.HARDWARE_TORCH,
                    nowMs = nowMs,
                    timeSlot = timeSlot,
                    hasCameraCutout = screen.hasCameraCutout,
                    season = currentSeason,
                    holiday = currentHoliday,
                    quietMode = isQuietMode
                )
                if (torchDef != null) startAmbientBehavior(torchDef, nowMs)
            }
            state = PetState.TORCH_REACTION
            return
        }

        // Priority 6: Continuous Social Video & Music & App Modes on Camera Homebase (25-45s session rotation)
        if (isPortraitVideoCornerActive()) {
            quietAtCameraSinceMs = nowMs
            val current = activeBehavior
            if (current == null || current.category != BehaviorCategory.SOCIAL_VIDEO || nowMs >= behaviorEndsAtMs) {
                val socialDef = director.pickTriggerVariant(
                    category = BehaviorCategory.SOCIAL_VIDEO,
                    nowMs = nowMs,
                    timeSlot = timeSlot,
                    hasCameraCutout = screen.hasCameraCutout,
                    season = currentSeason,
                    holiday = currentHoliday,
                    quietMode = isQuietMode
                )
                if (socialDef != null) startAmbientBehavior(socialDef, nowMs)
            }
            state = PetState.SOCIAL_VIDEO_MODE
            return
        }

        if (isMusicPlaying && settings.musicHeadphonesEnabled) {
            quietAtCameraSinceMs = nowMs
            val current = activeBehavior
            if (current == null || current.category != BehaviorCategory.MUSIC || nowMs >= behaviorEndsAtMs) {
                val musicDef = director.pickTriggerVariant(
                    category = BehaviorCategory.MUSIC,
                    nowMs = nowMs,
                    timeSlot = timeSlot,
                    hasCameraCutout = screen.hasCameraCutout,
                    season = currentSeason,
                    holiday = currentHoliday,
                    quietMode = isQuietMode
                )
                if (musicDef != null) startAmbientBehavior(musicDef, nowMs)
            }
            state = PetState.MUSIC_VIBING
            return
        }

        if (batteryPercent < 15 && !isBatteryCharging) {
            state = PetState.BATTERY_LOW
            return
        }

        if (shouldConsiderReading(nowMs)) {
            quietAtCameraSinceMs = nowMs
            val current = activeBehavior
            if (current == null || current.category != BehaviorCategory.READING || nowMs >= behaviorEndsAtMs) {
                val readDef = director.pickTriggerVariant(
                    category = BehaviorCategory.READING,
                    nowMs = nowMs,
                    timeSlot = timeSlot,
                    hasCameraCutout = screen.hasCameraCutout,
                    season = currentSeason,
                    holiday = currentHoliday,
                    quietMode = isQuietMode
                )
                if (readDef != null) startAmbientBehavior(readDef, nowMs)
            }
            state = PetState.READING
            return
        }

        // Priority 7: Active Camera Micro-Activity / Seasonal / Holiday / Rare Event / App Context
        val ongoing = activeBehavior
        if (ongoing != null &&
            (ongoing.targetState == PetState.MICRO_ACTIVITY ||
                ongoing.targetState == PetState.RARE_EVENT ||
                ongoing.targetState == PetState.SEASONAL_EVENT ||
                ongoing.targetState == PetState.APP_CONTEXT_REACT)
        ) {
            if (nowMs < behaviorEndsAtMs) {
                state = ongoing.targetState
                return
            } else {
                activeBehavior = null
                idleRestUntilMs = nowMs + director.idleRestDurationMs(
                    settings.activityLevel,
                    timeSlot,
                    settings.nightModeEnabled,
                    isQuietMode
                )
            }
        }

        // Priority 8a: Inactivity Glass Knock (after 2-3 min without typing/scroll/touch)
        if (settings.homebaseTriggersEnabled &&
            !knockedThisIdlePeriod &&
            (nowMs - lastUserActivityAtMs) >= INACTIVITY_KNOCK_DELAY_MS
        ) {
            knockedThisIdlePeriod = true
            director.getBehaviorById("sys_glass_knock", nowMs, respectCooldown = true)?.let { knockDef ->
                startReaction(knockDef, nowMs, resetQuietTimer = false)
                state = knockDef.targetState
                return
            }
        }

        // Priority 8b: Sleep & Late-Night Empathy (01:00 - 05:00 while screen stays ON)
        val quietDuration = (nowMs - quietAtCameraSinceMs).coerceAtLeast(0L)
        val afterInactivityKnock = knockedThisIdlePeriod && (nowMs - lastUserActivityAtMs) >= INACTIVITY_KNOCK_DELAY_MS
        if (afterInactivityKnock ||
            director.shouldEnterSleep(quietDuration, timeSlot, settings.nightModeEnabled, settings.activityLevel)
        ) {
            if (isLateNightWindow() &&
                settings.nightModeEnabled &&
                settings.homebaseTriggersEnabled &&
                (nowMs - lastLateNightEmpathyMs) >= LATE_NIGHT_EMPATHY_INTERVAL_MS
            ) {
                lastLateNightEmpathyMs = nowMs
                director.getBehaviorById("late_night_empathy", nowMs, respectCooldown = true)?.let { empathy ->
                    startReaction(empathy, nowMs, resetQuietTimer = false)
                    state = empathy.targetState
                    return
                }
            }
            state = PetState.SLEEPING
            return
        }

        // Priority 8c: Next Micro-Activity / Seasonal / Holiday / Rare Event
        if (nowMs >= idleRestUntilMs && settings.microAndRareEventsEnabled) {
            val nextBehavior = director.pickNextCameraBehavior(
                nowMs = nowMs,
                timeSlot = timeSlot,
                hasCameraCutout = screen.hasCameraCutout,
                allowMicroAndRare = settings.microAndRareEventsEnabled,
                season = currentSeason,
                holiday = currentHoliday,
                quietMode = isQuietMode
            )
            if (nextBehavior != null) {
                startAmbientBehavior(nextBehavior, nowMs)
                state = nextBehavior.targetState
                return
            }
        }

        state = PetState.IDLE_CAMERA
    }

    private fun maybeTriggerAppContextReaction(category: AppCategory, nowMs: Long) {
        val behaviorCategory = when (category) {
            AppCategory.NAVIGATION_MAPS -> BehaviorCategory.APP_MAPS
            AppCategory.SYSTEM_SETTINGS -> BehaviorCategory.APP_SETTINGS
            AppCategory.SHOPPING_BANKING -> BehaviorCategory.APP_SHOPPING
            AppCategory.CALENDAR_CLOCK -> BehaviorCategory.APP_CLOCK
            AppCategory.FITNESS_GYM -> BehaviorCategory.APP_FITNESS
            else -> return
        }
        if (category == lastAppContextCategoryTriggered &&
            (nowMs - lastAppContextTriggerMs) < APP_CONTEXT_RETRIGGER_COOLDOWN_MS
        ) {
            return
        }
        val today = dateProvider()
        val def = director.pickTriggerVariant(
            category = behaviorCategory,
            nowMs = nowMs,
            timeSlot = currentTimeSlot(),
            hasCameraCutout = screen.hasCameraCutout,
            season = SeasonAndHolidayResolver.resolveSeason(today),
            holiday = SeasonAndHolidayResolver.resolveHoliday(today),
            quietMode = isQuietMode
        ) ?: return
        lastAppContextCategoryTriggered = category
        lastAppContextTriggerMs = nowMs
        startReaction(def, nowMs)
    }

    private fun refreshOutfitIfNeeded(forceNewDayOrSlot: Boolean) {
        val today = dateProvider()
        val (hour, _) = timeOfDayProvider()
        val slot = if (hour < 14) 0 else 1
        if (forceNewDayOrSlot || outfitDate != today || outfitSlotIndex != slot) {
            val previous = currentOutfit
            currentOutfit = SeasonAndHolidayResolver.pickOutfitForSlot(
                date = today,
                slotIndex = slot,
                previousOutfit = previous,
                random = random
            )
            outfitDate = today
            outfitSlotIndex = slot
        }
    }

    private fun withActiveOutfit(
        appearance: PetAppearance,
        forceSuppress: Boolean = false
    ): PetAppearance = appearance.copy(
        outfit = currentOutfit,
        suppressOutfit = appearance.suppressOutfit || forceSuppress
    )

    private fun recordUserActivity(nowMs: Long) {
        lastUserActivityAtMs = nowMs
        knockedThisIdlePeriod = false
    }

    private fun isLateNightWindow(): Boolean {
        val (hour, _) = timeOfDayProvider()
        return hour in 1..4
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
        val today = dateProvider()
        val def = director.pickTriggerVariant(
            category = category,
            nowMs = nowMs,
            timeSlot = currentTimeSlot(),
            hasCameraCutout = screen.hasCameraCutout,
            isNotificationBurst = isNotificationBurst,
            season = SeasonAndHolidayResolver.resolveSeason(today),
            holiday = SeasonAndHolidayResolver.resolveHoliday(today),
            quietMode = isQuietMode
        ) ?: return
        startReaction(def, nowMs)
    }

    private fun startReaction(
        def: BehaviorDefinition,
        nowMs: Long,
        resetQuietTimer: Boolean = true
    ) {
        activeReaction = def
        behaviorStartedMs = nowMs
        reactionEndsAtMs = nowMs + director.computeDurationMs(def, settings.activityLevel)
        if (resetQuietTimer) {
            quietAtCameraSinceMs = nowMs
        }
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

    /**
     * Strictly uses grounded walking sprites (no legacy climbing or sliding animations).
     */
    private fun computeMovementPose(nowMs: Long): Pair<PetPose, PetDirection> {
        val wp = waypoints.firstOrNull() ?: return PetPose.IDLE to direction
        val dx = wp.first - currentX
        val ticks = (nowMs / 130L).toInt()
        val walkPose = if (ticks % 2 == 0) PetPose.WALK_A else PetPose.WALK_B
        val walkDir = if (abs(dx) > 2f) {
            if (dx >= 0f) PetDirection.RIGHT else PetDirection.LEFT
        } else {
            direction
        }
        return walkPose to walkDir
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

            InteractionKind.SHY_HIDE -> {
                val elapsed = 3_200L - (interactionEndsAtMs - nowMs)
                if (elapsed < 1_100L) {
                    PetAppearance(
                        pose = PetPose.IDLE_SQUISH,
                        emotion = PetEmotion.SHY_AWAY
                    ) to direction
                } else {
                    PetAppearance(
                        pose = PetPose.PEEK_BEHIND_CAMERA,
                        emotion = PetEmotion.SHY_AWAY
                    ) to direction
                }
            }

            null -> PetAppearance() to direction
        }
    }

    private fun selectKeyframe(def: BehaviorDefinition, elapsedMs: Long): BehaviorKeyframe {
        val frames = def.keyframes
        if (frames.isEmpty()) {
            return BehaviorKeyframe(PetAppearance())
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
        const val INACTIVITY_KNOCK_DELAY_MS = 150_000L       // 2.5 minutes quiet screen
        const val LATE_NIGHT_EMPATHY_INTERVAL_MS = 55_000L   // gentle blink/yawn between 01:00-05:00
        const val APP_CONTEXT_RETRIGGER_COOLDOWN_MS = 35_000L
        const val HORIZONTAL_SPEED_DP_SEC = 260f
        const val VERTICAL_SPEED_DP_SEC = 460f
    }
}
