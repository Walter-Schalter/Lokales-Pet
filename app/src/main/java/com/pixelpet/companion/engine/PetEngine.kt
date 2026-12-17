package com.pixelpet.companion.engine

import com.pixelpet.companion.behaviors.ActionAndRitualBehaviors
import com.pixelpet.companion.behaviors.BehaviorDefinition
import com.pixelpet.companion.behaviors.BehaviorKeyframe
import com.pixelpet.companion.behaviors.InvitationController
import com.pixelpet.companion.behaviors.MiniVisitorController
import com.pixelpet.companion.behaviors.PortalBehavior
import com.pixelpet.companion.behaviors.TiltBallController
import com.pixelpet.companion.behaviors.ZeroGController
import com.pixelpet.companion.state.AppCategory
import com.pixelpet.companion.state.LedgeBounds
import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.triggers.DailyEventTracker
import com.pixelpet.companion.triggers.HydrationMovementTracker
import com.pixelpet.companion.triggers.SeasonAndHolidayResolver
import com.pixelpet.companion.triggers.TriggerEvent
import com.pixelpet.companion.triggers.TypingRhythmKind
import java.time.LocalDate
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure-Kotlin state machine & status-bar zone motion engine for the Pixel-Pet companion (v0.8.0).
 *
 * Guarantees:
 * - Companion lives permanently inside the upper status-bar zone strictly between
 *   [minStatusBarZoneX = cameraCutoutRight + 4dp] and [maxStatusBarZoneX = screenWidth * rightZoneLimitPercent - petSize],
 *   never descending onto the keyboard and never overlapping status icons or cutout.
 * - Keyboard animations play inside this upper status-bar zone with 100% click-through & 100% alpha.
 * - Supports active & subtle roommate behaviors: thermal response, typing cadence empathy, living 0-FPS gaze,
 *   afterglow transitions, scroll cadence sync, camera ball wormhole, messenger letter courier, and daily preference.
 */
class PetEngine(
    private val clockMs: () -> Long = { System.nanoTime() / 1_000_000L },
    private val timeOfDayProvider: () -> Pair<Int, Int> = {
        val cal = Calendar.getInstance()
        cal.get(Calendar.HOUR_OF_DAY) to cal.get(Calendar.MINUTE)
    },
    private val dateProvider: () -> LocalDate = { LocalDate.now() },
    private val director: BehaviorDirector = BehaviorDirector(),
    private val random: Random = Random.Default,
    private val hydrationTracker: HydrationMovementTracker = HydrationMovementTracker(),
    private val epochClockMs: () -> Long = { System.currentTimeMillis() },
    private val dailyEventTracker: DailyEventTracker = DailyEventTracker(),
    private val tiltBall: TiltBallController = TiltBallController(random)
) {
    private var settings = PetSettings()
    private var screen = PetScreenBounds(widthPx = 1080, heightPx = 2400, density = 3f)
    private var petSizePx = 105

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
    private var isFastCharging = false
    private var isFrontCameraActive = false
    private var isBackCameraActive = false
    private var isTorchActive = false
    private var isBluetoothAudioConnected = false
    private var callAudioState = CallAudioState.IDLE
    private var isAirplaneMode = false
    private var isQuietMode = false
    private var isSPenOut = false
    private var lastSPenAmbientAtMs = Long.MIN_VALUE / 2
    private var lastMapsAmbientAtMs = Long.MIN_VALUE / 2
    private var lastFastChargeAtMs = Long.MIN_VALUE / 2
    private var lastAirplanePlaneAtMs = Long.MIN_VALUE / 2
    private var currentWeather: WeatherCondition = WeatherCondition.NEUTRAL
    private var currentTiltGravityX = 0f

    // Nap mode toggled from Pixel-Pet Action Bar
    private var isNapMode = false

    // Outfits (daily + seasonal + holiday override + manual cycle + camera portal transitions)
    private var currentOutfit: PetOutfit = PetOutfit.NONE
    private var outfitDate: LocalDate? = null
    private var outfitSlotIndex: Int = -1

    private enum class OutfitPortalPhase {
        NONE,
        WALKING_TO_LENS,
        ENTERING,
        INSIDE,
        EXITING,
        CHEER
    }

    private var portalPhase = OutfitPortalPhase.NONE
    private var portalPhaseStartedMs = 0L
    private var portalOldOutfit = PetOutfit.NONE

    // Position & movement (strictly clamped to horizontal status-bar zone)
    private var initializedPosition = false
    private var currentX = 0f
    private var currentY = 0f
    private var direction = PetDirection.LEFT
    private val waypoints = ArrayDeque<Pair<Float, Float>>()
    private var finalDestinationX = 0f
    private var finalDestinationY = 0f
    private var postArrivalDirection: PetDirection? = null
    private var patrolRight = true
    private var lastFrameTickMs = 0L

    // Active behavior / timing
    private var state = PetState.IDLE_CAMERA
    private var activeBehavior: BehaviorDefinition? = null
    private var pendingArrivalBehavior: BehaviorDefinition? = null
    private var pendingArrivalDurationMs: Long = 0L
    private var behaviorStartedMs = 0L
    private var behaviorEndsAtMs = 0L
    private var idleRestUntilMs = 0L
    private var quietAtCameraSinceMs = 0L
    private var idleStrollCounter = 0

    // Portal mystery pull / gift portal prep
    private var activeMysteryProp: PetProp = PetProp.PORTAL_MYSTERY_DUCK
    private var giftPortalPrepEndsAtMs = 0L

    // Rare Mini-Visitor
    private val miniVisitor = MiniVisitorController(random)
    private var activeUsageSinceMs = 0L
    private var nextGiftEligibleAtMs = 0L
    private var nextVisitorEligibleAtMs = 0L

    // Interactive Tilt Ball + Camera Wormhole, Zero-G, Invitations & Visual Dust Puffs (v0.7.0 / v0.8.0)
    private var latestZoneBall: ZoneBall? = null
    private var ballSprintingNow = false
    private var ballCheerActive = false
    private var pendingBallStartAfterCheer = false
    private var ballPortalSwallowed = false
    private var ballPortalFlashActive = false
    private var ballPortalConfusedActive = false

    private var deviceThermalState: DeviceThermalState = DeviceThermalState.NORMAL
    private var typedDuringKeyboardSession = false
    private var lastMessengerWaitAtMs = Long.MIN_VALUE / 2
    private var messengerKeyboardClosedAtMs = 0L

    private val zeroG = ZeroGController()
    private var zeroGRotationDeg = 0f
    private var zeroGShadowScale = 1f
    private var zeroGEmotion = PetEmotion.CURIOUS

    private val invitation = InvitationController(random)

    private data class DustPuffEntry(
        val xPx: Float,
        val yPx: Float,
        val vxPx: Float,
        val vyPx: Float,
        val sizeScale: Float,
        val createdAtMs: Long,
        val durationMs: Long
    )

    private val dustPuffs = ArrayDeque<DustPuffEntry>()
    private var lastBrakeDustBehaviorStartMs = Long.MIN_VALUE / 2
    private var wasGroundedForDust = true

    // 2-frame natural eye blink (every 3-5s) + subtle 0-FPS living gaze
    private var nextBlinkAtMs = 0L
    private var blinkStartedAtMs = 0L
    private var activeGaze: EyeLookDirection = EyeLookDirection.CENTER
    private var gazeEndsAtMs = 0L
    private var nextIdleGazeAtMs = 0L

    // Transient speech bubble override (for Quick Actions, Nap, Outfit Cycle)
    private var transientEmote: PetEmote = PetEmote.NONE
    private var transientEmoteEndsAtMs = 0L

    // Attention, Battery warning, and Late-Night Empathy
    private var lastUserActivityAtMs = 0L
    private var knockedThisIdlePeriod = false
    private var lastLateNightEmpathyMs = 0L
    private var lastBatteryWarnAtMs = Long.MIN_VALUE / 2

    // App-Context reaction throttling
    private var lastAppContextCategoryTriggered: AppCategory? = null
    private var lastAppContextTriggerMs = Long.MIN_VALUE / 2

    // Quick-Action rotation state
    private var petOrSnackNextIsPet = true
    private var lastTrickId: String? = null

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
        refreshOutfitIfNeeded(forceNewDayOrSlot = firstInit, nowMs = now)

        if (firstInit) {
            currentX = homeX
            currentY = homeY
            direction = homeDir
            initializedPosition = true
            quietAtCameraSinceMs = now
            lastUserActivityAtMs = now
            lastLateNightEmpathyMs = now
            activeUsageSinceMs = now
            scheduleDailyBudgets(now)
            invitation.scheduleInitial(now)
            scheduleNextBlink(now)
            scheduleNextIdleGaze(now)
            idleRestUntilMs = now + 2_500L
            hydrationTracker.onScreenStateChanged(screenOn, now)
        } else {
            currentX = clampZoneX(currentX)
            if (!zeroG.isActive) {
                currentY = homeY
            }
        }
        evaluateState(now)
    }

    fun updateSettings(newSettings: PetSettings) {
        val oldSize = settings.sizeDp
        settings = newSettings
        petSizePx = dpToPx(newSettings.sizeDp, screen.density).coerceAtLeast(24)

        if (!newSettings.liveWeatherEnabled) {
            currentWeather = WeatherCondition.NEUTRAL
        }

        if (initializedPosition) {
            currentX = clampZoneX(currentX)
            if (!zeroG.isActive) {
                currentY = statusBarAnchorY()
            }
            if (oldSize != newSettings.sizeDp && !isDragging) {
                currentX = clampZoneX(currentX)
            }
        }
        evaluateState(clockMs())
    }

    fun setPaused(paused: Boolean) {
        this.paused = paused
        val now = clockMs()
        if (paused) {
            waypoints.clear()
            pendingArrivalBehavior = null
            activeReaction = null
            cancelPortalTransition()
            miniVisitor.abort()
            tiltBall.stop()
            clearBallPortalState()
            zeroG.stop()
            invitation.cancel()
            latestZoneBall = null
            dustPuffs.clear()
            pendingBallStartAfterCheer = false
            ballSprintingNow = false
            ballCheerActive = false
            zeroGRotationDeg = 0f
            zeroGShadowScale = 1f
            resetGaze()
            if (initializedPosition) {
                currentY = statusBarAnchorY()
            }
        } else {
            lastFrameTickMs = now
            activeUsageSinceMs = now
            scheduleDailyBudgets(now)
            invitation.scheduleInitial(now)
        }
        evaluateState(now)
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
            if (activeBehavior?.category == BehaviorCategory.APP_MESSENGER && category != AppCategory.MESSENGER) {
                activeBehavior = null
            }
            if (activeBehavior?.targetState == PetState.CAMERA_SELFIE_POSE &&
                category != AppCategory.CAMERA_APP &&
                !isFrontCameraActive
            ) {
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
            typedDuringKeyboardSession = false
            activeReaction = null
            activeBehavior = null
            pendingArrivalBehavior = null
            waypoints.clear()
            cancelPortalTransition()
            miniVisitor.abort()
            tiltBall.stop()
            clearBallPortalState()
            zeroG.stop()
            invitation.cancel()
            latestZoneBall = null
            pendingBallStartAfterCheer = false
            ballSprintingNow = false
            ballCheerActive = false
            zeroGRotationDeg = 0f
            zeroGShadowScale = 1f
            lastStaminaSampleMs = now
            recordUserActivity(now)
        } else if (hadKeyboard && !hasKeyboardNow) {
            val didType = typedDuringKeyboardSession
            typedDuringKeyboardSession = false
            typingStaminaUsedMs = 0L
            keyboardExhaustedUntilMs = 0L
            if (state == PetState.KEYBOARD_ACTIVE || state == PetState.KEYBOARD_EXHAUSTED) {
                activeBehavior = null
            }
            if (appCategory == AppCategory.MESSENGER &&
                didType &&
                !passwordFocused &&
                !isFullscreenHiddenNow() &&
                settings.homebaseTriggersEnabled &&
                !paused &&
                screenOn &&
                !isNapMode &&
                !isQuietMode
            ) {
                messengerKeyboardClosedAtMs = now
                director.getBehaviorById("app_messenger_send_letter", now, respectCooldown = true)?.let {
                    startReaction(it, now)
                }
            }
        }

        if (isPasswordFocused || isFullscreenHiddenNow()) {
            cancelPortalTransition()
            miniVisitor.abort()
            tiltBall.stop()
            clearBallPortalState()
            zeroG.stop()
            invitation.cancel()
            latestZoneBall = null
            pendingBallStartAfterCheer = false
            ballSprintingNow = false
            ballCheerActive = false
            zeroGRotationDeg = 0f
            zeroGShadowScale = 1f
            resetGaze()
        } else if (packageChanged && !hasKeyboardNow && !isNapMode && !paused && screenOn) {
            triggerGaze(EyeLookDirection.DOWN, now, 1_100L)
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
                hydrationTracker.onScreenStateChanged(screenOn, now)
                if (!screenOn) {
                    waypoints.clear()
                    pendingArrivalBehavior = null
                    activeReaction = null
                    interactionKind = null
                    cancelPortalTransition()
                    miniVisitor.abort()
                    tiltBall.stop()
                    clearBallPortalState()
                    zeroG.stop()
                    invitation.cancel()
                    latestZoneBall = null
                    dustPuffs.clear()
                    pendingBallStartAfterCheer = false
                    ballSprintingNow = false
                    ballCheerActive = false
                    zeroGRotationDeg = 0f
                    zeroGShadowScale = 1f
                    callAudioState = CallAudioState.IDLE
                    blinkStartedAtMs = 0L
                    resetGaze()
                } else {
                    lastFrameTickMs = now
                    quietAtCameraSinceMs = now
                    activeUsageSinceMs = now
                    scheduleDailyBudgets(now)
                    invitation.scheduleInitial(now)
                    scheduleNextBlink(now)
                    scheduleNextIdleGaze(now)
                    recordUserActivity(now)
                }
            }

            TriggerEvent.DeviceMotionDetected -> {
                hydrationTracker.onMotionDetected(now)
            }

            TriggerEvent.UnlockPresent -> {
                recordUserActivity(now)
                refreshOutfitIfNeeded(forceNewDayOrSlot = false, nowMs = now)
                if (canRunHomebaseTrigger(now) && portalPhase == OutfitPortalPhase.NONE) {
                    pickAndStartReaction(BehaviorCategory.UNLOCK, now, isNotificationBurst = false)
                }
            }

            TriggerEvent.ReunionUnlock -> {
                recordUserActivity(now)
                refreshOutfitIfNeeded(forceNewDayOrSlot = false, nowMs = now)
                if (canRunHomebaseTrigger(now)) {
                    cancelPortalTransition()
                    director.getBehaviorById("reunion_joy", now, respectCooldown = false)?.let {
                        startReaction(it, now)
                    }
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
                if (!paused && screenOn && !isFullscreenHiddenNow() && !isPasswordFocused && !isNapMode) {
                    if (isBedtimeChargeWindow()) {
                        director.getBehaviorById("ritual_bedtime_charge", now, respectCooldown = false)?.let {
                            startReaction(it, now)
                        }
                    } else if (canRunHomebaseTrigger(now)) {
                        pickAndStartReaction(BehaviorCategory.CHARGING, now, isNotificationBurst = false)
                    }
                }
            }

            is TriggerEvent.BatteryLevelChanged -> {
                batteryPercent = event.percent
                isBatteryCharging = event.isCharging
                isFastCharging = event.isCharging && event.isFastCharging
            }

            TriggerEvent.BatteryFullReached -> {
                if (canRunHomebaseTrigger(now)) {
                    pickAndStartReaction(BehaviorCategory.BATTERY_FULL, now, isNotificationBurst = false)
                }
            }

            TriggerEvent.ShakeDetected -> {
                hydrationTracker.onMotionDetected(now)
                if (settings.shakeReactionEnabled && !paused && screenOn && !isFullscreenHiddenNow() && !isPasswordFocused && !isNapMode) {
                    recordUserActivity(now)
                    if (!maybeFulfillInvitation(setOf(InvitationKind.SHAKE_OR_ROCK), now)) {
                        director.getBehaviorById("sys_shake_dizzy", now, respectCooldown = true)?.let {
                            startReaction(it, now)
                        }
                    }
                }
            }

            is TriggerEvent.TiltDetected -> {
                hydrationTracker.onMotionDetected(now)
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

            is TriggerEvent.TiltGravityUpdate -> {
                currentTiltGravityX = event.normalizedX.coerceIn(-1f, 1f)
                return
            }

            TriggerEvent.GentleRockDetected -> {
                hydrationTracker.onMotionDetected(now)
                if (canRunHomebaseTrigger(now) && !zeroG.isActive) {
                    recordUserActivity(now)
                    if (!maybeFulfillInvitation(setOf(InvitationKind.SHAKE_OR_ROCK), now)) {
                        director.getBehaviorById("sys_gentle_rock", now, respectCooldown = true)?.let {
                            startReaction(it, now)
                        }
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
                isBluetoothAudioConnected = true
                if (canRunHomebaseTrigger(now)) {
                    pickAndStartReaction(BehaviorCategory.HARDWARE_BLUETOOTH, now, isNotificationBurst = false)
                }
            }

            is TriggerEvent.BluetoothAudioStateChanged -> {
                val prevConnected = isBluetoothAudioConnected
                isBluetoothAudioConnected = event.connected
                if (event.changedNow && prevConnected && !event.connected && canRunHomebaseTrigger(now)) {
                    director.getBehaviorById("bt_headphones_remove", now, respectCooldown = true)?.let {
                        startReaction(it, now)
                    }
                } else if (event.changedNow && !prevConnected && event.connected && canRunHomebaseTrigger(now)) {
                    pickAndStartReaction(BehaviorCategory.HARDWARE_BLUETOOTH, now, isNotificationBurst = false)
                }
            }

            is TriggerEvent.AirplaneModeChanged -> {
                val flippedOn = event.enabled && !isAirplaneMode
                isAirplaneMode = event.enabled
                if (flippedOn && canRunHomebaseTrigger(now)) {
                    lastAirplanePlaneAtMs = now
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
                if (isQuietMode) {
                    miniVisitor.abort()
                    invitation.cancel()
                }
                if (event.triggeredNow && canRunHomebaseTrigger(now) && !isNapMode) {
                    director.getBehaviorById("sys_shush_quiet", now, respectCooldown = true)?.let {
                        startReaction(it, now)
                    }
                }
            }

            is TriggerEvent.SPenStateChanged -> {
                isSPenOut = event.isOut
                if (!event.isOut && activeBehavior?.targetState == PetState.SPEN_ACTIVE) {
                    activeBehavior = null
                }
                if (event.changedNow && canRunHomebaseTrigger(now)) {
                    recordUserActivity(now)
                    val id = if (event.isOut) "spen_pulled_celebrate" else "spen_docked_wave"
                    director.getBehaviorById(id, now, respectCooldown = true)?.let {
                        startReaction(it, now)
                    }
                    lastSPenAmbientAtMs = now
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
                typedDuringKeyboardSession = true
                recordUserActivity(now)
                if (lastStaminaSampleMs == 0L) lastStaminaSampleMs = now
            }

            TriggerEvent.ScrollActivity -> {
                recordUserActivity(now)
                if (canRunHomebaseTrigger(now) && !zeroG.isActive && !tiltBall.isActive) {
                    triggerGaze(EyeLookDirection.DOWN, now, 1_050L)
                }
            }

            is TriggerEvent.WeatherChanged -> {
                currentWeather = if (settings.liveWeatherEnabled) event.condition else WeatherCondition.NEUTRAL
            }

            TriggerEvent.LightShadowStart -> {
                if (canRunHomebaseTrigger(now) && !zeroG.isActive && !tiltBall.isActive && !isQuietMode) {
                    director.getBehaviorById("light_shadow_flashlight", now, respectCooldown = true)?.let {
                        startReaction(it, now)
                    }
                }
            }

            TriggerEvent.LightPeekabooReveal -> {
                if (canRunHomebaseTrigger(now) && !zeroG.isActive && !tiltBall.isActive && !isQuietMode) {
                    director.getBehaviorById("light_peekaboo_giggle", now, respectCooldown = false)?.let {
                        startReaction(it, now)
                    }
                }
            }

            TriggerEvent.LightDarkExplore -> {
                if (canRunHomebaseTrigger(now) && !zeroG.isActive && !tiltBall.isActive && !isQuietMode && !miniVisitor.isActive) {
                    director.getBehaviorById("light_dark_explore", now, respectCooldown = true)?.let {
                        startAmbientBehavior(it, now)
                    }
                }
            }

            TriggerEvent.LightBrightSun -> {
                if (canRunHomebaseTrigger(now) && !zeroG.isActive && !tiltBall.isActive) {
                    director.getBehaviorById("light_bright_sun", now, respectCooldown = true)?.let {
                        startReaction(it, now)
                    }
                }
            }

            TriggerEvent.ScreenshotTaken -> {
                if (canRunHomebaseTrigger(now) && !zeroG.isActive && !tiltBall.isActive) {
                    val id = if (random.nextBoolean()) "sys_screenshot_blush" else "sys_screenshot_peace"
                    director.getBehaviorById(id, now, respectCooldown = true)?.let {
                        startReaction(it, now)
                    }
                }
            }

            is TriggerEvent.CallStateChanged -> {
                val prevCall = callAudioState
                callAudioState = event.state
                when (event.state) {
                    CallAudioState.RINGING -> {
                        if (canRunHomebaseTrigger(now) && !isNapMode) {
                            cancelPortalTransition()
                            tiltBall.stop()
                            clearBallPortalState()
                            zeroG.stop()
                            invitation.cancel()
                            latestZoneBall = null
                            director.getBehaviorById("call_ringing_phone", now, respectCooldown = false)?.let {
                                startReaction(it, now)
                            }
                        }
                    }

                    CallAudioState.IN_CALL -> {
                        if (prevCall == CallAudioState.RINGING && activeReaction?.targetState == PetState.CALL_RINGING) {
                            activeReaction = null
                        }
                        if (canRunHomebaseTrigger(now) && !isNapMode) {
                            cancelPortalTransition()
                            tiltBall.stop()
                            clearBallPortalState()
                            zeroG.stop()
                            invitation.cancel()
                            latestZoneBall = null
                            director.getBehaviorById("call_in_progress_notes", now, respectCooldown = false)?.let {
                                startAmbientBehavior(it, now)
                            }
                        }
                    }

                    CallAudioState.IDLE -> {
                        if (activeReaction?.targetState == PetState.CALL_RINGING ||
                            activeReaction?.targetState == PetState.CALL_IN_PROGRESS
                        ) {
                            activeReaction = null
                        }
                        if (activeBehavior?.targetState == PetState.CALL_RINGING ||
                            activeBehavior?.targetState == PetState.CALL_IN_PROGRESS
                        ) {
                            activeBehavior = null
                        }
                    }
                }
            }

            TriggerEvent.VolumeRapidTap -> {
                if (canRunHomebaseTrigger(now) && !zeroG.isActive) {
                    director.getBehaviorById("sys_volume_bounce", now, respectCooldown = true)?.let {
                        startReaction(it, now)
                    }
                }
            }

            TriggerEvent.VolumeMaxReached -> {
                if (canRunHomebaseTrigger(now) && !zeroG.isActive) {
                    director.getBehaviorById("sys_volume_loud", now, respectCooldown = true)?.let {
                        startReaction(it, now)
                    }
                }
            }

            TriggerEvent.MediaTrackChanged -> {
                if (canRunHomebaseTrigger(now) && isMusicPlaying && settings.musicHeadphonesEnabled && !zeroG.isActive) {
                    director.getBehaviorById("music_song_skip_stumble", now, respectCooldown = true)?.let {
                        startReaction(it, now)
                    }
                }
            }

            is TriggerEvent.ClipboardVisualAction -> {
                if (canRunHomebaseTrigger(now) && !zeroG.isActive && !tiltBall.isActive) {
                    val id = if (event.isPaste) "sys_paste_drop_note" else "sys_copy_grab_note"
                    director.getBehaviorById(id, now, respectCooldown = true)?.let {
                        startReaction(it, now)
                    }
                }
            }

            TriggerEvent.MorningAlarmDismissed -> {
                val (hour, minute) = timeOfDayProvider()
                val mins = hour * 60 + minute
                val inMorningWindow = mins in (5 * 60)..(10 * 60 + 30)
                val today = dateProvider()
                if (inMorningWindow &&
                    !paused &&
                    screenOn &&
                    !isFullscreenHiddenNow() &&
                    !isPasswordFocused &&
                    !isNapMode &&
                    !isQuietMode &&
                    dailyEventTracker.canTriggerMorningSyncToday(today)
                ) {
                    dailyEventTracker.markMorningSyncTriggeredToday(today)
                    cancelPortalTransition()
                    tiltBall.stop()
                    clearBallPortalState()
                    zeroG.stop()
                    invitation.cancel()
                    latestZoneBall = null
                    director.getBehaviorById("ritual_morning_alarm_sync", now, respectCooldown = true)?.let {
                        startReaction(it, now)
                    }
                }
            }

            is TriggerEvent.DeviceTemperatureChanged -> {
                deviceThermalState = event.state
                if (event.react && canRunHomebaseTrigger(now) && !zeroG.isActive && !tiltBall.isActive && !isQuietMode) {
                    val thermalId = when (event.state) {
                        DeviceThermalState.WARM -> "sys_thermal_hot"
                        DeviceThermalState.COLD -> "sys_thermal_cold"
                        DeviceThermalState.NORMAL -> null
                    }
                    if (thermalId != null) {
                        director.getBehaviorById(thermalId, now, respectCooldown = true)?.let {
                            startReaction(it, now)
                        }
                    }
                }
            }

            is TriggerEvent.TypingRhythmDetected -> {
                recordUserActivity(now)
                if (isKeyboardModeActive() &&
                    !paused &&
                    screenOn &&
                    !isPasswordFocused &&
                    !isNapMode &&
                    now >= keyboardExhaustedUntilMs
                ) {
                    val kbId = when (event.kind) {
                        TypingRhythmKind.MASS_DELETE -> "kb_oops_eraser"
                        TypingRhythmKind.FAST_FLOW -> "kb_fast_flow_cheer"
                    }
                    director.getBehaviorById(kbId, now, respectCooldown = true)?.let { def ->
                        lastTypingImpulseMs = now
                        startAmbientBehavior(def, now)
                    }
                }
            }

            TriggerEvent.SteadyScrollRead -> {
                recordUserActivity(now)
                if (state == PetState.READING &&
                    activeBehavior?.id != "read_sync_page_turn" &&
                    canRunHomebaseTrigger(now) &&
                    !zeroG.isActive &&
                    !tiltBall.isActive
                ) {
                    director.getBehaviorById("read_sync_page_turn", now, respectCooldown = true)?.let {
                        startAmbientBehavior(it, now)
                    }
                }
            }

            TriggerEvent.FastFlingScroll -> {
                recordUserActivity(now)
                val allowFlingState = state == PetState.IDLE_CAMERA ||
                    state == PetState.READING ||
                    state == PetState.MICRO_ACTIVITY ||
                    state == PetState.LIVING_ROOM_ACTIVITY ||
                    state == PetState.APP_CONTEXT_REACT
                if (allowFlingState && canRunHomebaseTrigger(now) && !zeroG.isActive && !tiltBall.isActive && !isQuietMode) {
                    director.getBehaviorById("scroll_fling_wobble", now, respectCooldown = true)?.let {
                        startReaction(it, now)
                        emitDustBurst(currentX + petSizePx * 0.5f, statusBarFloorY(), count = 3, nowMs = now)
                    }
                }
            }
        }
        evaluateState(now)
    }

    fun updateWeatherCondition(condition: WeatherCondition) {
        currentWeather = if (settings.liveWeatherEnabled) condition else WeatherCondition.NEUTRAL
    }

    fun activeWeatherCondition(): WeatherCondition = currentWeather

    fun activeThermalState(): DeviceThermalState = deviceThermalState

    /**
     * Executes an instant interactive action from the floating Pixel-Pet Action Bar.
     */
    fun executeQuickCommand(command: PetQuickCommand) {
        val now = clockMs()
        if (!screenOn || paused) return
        recordUserActivity(now)

        when (command) {
            PetQuickCommand.ToggleNap -> {
                cancelPortalTransition()
                miniVisitor.abort()
                tiltBall.stop()
                clearBallPortalState()
                zeroG.stop()
                invitation.cancel()
                latestZoneBall = null
                pendingBallStartAfterCheer = false
                ballSprintingNow = false
                ballCheerActive = false
                zeroGRotationDeg = 0f
                zeroGShadowScale = 1f
                isNapMode = !isNapMode
                pendingArrivalBehavior = null
                activeReaction = null
                activeBehavior = null
                waypoints.clear()
                if (isNapMode) {
                    resetGaze()
                    val (homeX, homeY, homeDir) = computeCameraHomebase()
                    if (abs(currentX - homeX) > 4f || abs(currentY - homeY) > 4f) {
                        scheduleSmoothPathTo(homeX, homeY, homeDir)
                    } else {
                        direction = homeDir
                    }
                    triggerEmote(PetEmote.ZZZ, now, 2_400L)
                } else {
                    quietAtCameraSinceMs = now
                    startAfterglow("afterglow_nap_wake_stretch", now)
                }
            }

            PetQuickCommand.SkipNextActivity -> {
                cancelPortalTransition()
                isNapMode = false
                tiltBall.stop()
                clearBallPortalState()
                zeroG.stop()
                invitation.cancel()
                latestZoneBall = null
                pendingBallStartAfterCheer = false
                ballSprintingNow = false
                ballCheerActive = false
                zeroGRotationDeg = 0f
                zeroGShadowScale = 1f
                activeReaction = null
                transientEmote = PetEmote.NONE
                transientEmoteEndsAtMs = 0L
                val currentId = activeBehavior?.id
                activeBehavior = null
                pendingArrivalBehavior = null
                waypoints.clear()
                val today = dateProvider()
                val next = director.pickNextAfterSkip(
                    excludeId = currentId,
                    nowMs = now,
                    timeSlot = currentTimeSlot(),
                    hasCameraCutout = screen.hasCameraCutout,
                    season = SeasonAndHolidayResolver.resolveSeason(today),
                    holiday = SeasonAndHolidayResolver.resolveHoliday(today),
                    quietMode = isQuietMode
                )
                if (next != null) {
                    startAmbientBehavior(next, now)
                }
            }

            is PetQuickCommand.CoinFlip -> {
                wakeAndRunActionBarReaction(
                    if (command.isHeads) "ab_coin_heads" else "ab_coin_tails",
                    now
                )
            }

            is PetQuickCommand.DiceRoll -> {
                wakeAndRunActionBarReaction(
                    ActionAndRitualBehaviors.diceIdFor(command.value),
                    now
                )
            }

            is PetQuickCommand.RockPaperScissors -> {
                if (!maybeFulfillInvitation(setOf(InvitationKind.RPS), now)) {
                    wakeAndRunActionBarReaction(
                        ActionAndRitualBehaviors.rpsIdFor(command.choice),
                        now
                    )
                }
            }

            is PetQuickCommand.Oracle -> {
                wakeAndRunActionBarReaction(
                    ActionAndRitualBehaviors.oracleIdFor(command.answer),
                    now
                )
            }

            PetQuickCommand.PetOrSnack -> {
                if (!maybeFulfillInvitation(setOf(InvitationKind.SNACK), now)) {
                    val id = if (petOrSnackNextIsPet) {
                        "ab_pet_affection"
                    } else {
                        SNACK_POOL[random.nextInt(SNACK_POOL.size)]
                    }
                    petOrSnackNextIsPet = !petOrSnackNextIsPet
                    wakeAndRunActionBarReaction(id, now)
                }
            }

            PetQuickCommand.CycleOutfit -> {
                val oldOutfit = currentOutfit
                currentOutfit = SeasonAndHolidayResolver.nextOutfit(currentOutfit)
                outfitDate = dateProvider()
                if (oldOutfit != currentOutfit && canStartPortalTransition()) {
                    startOutfitPortalTransition(oldOutfit, now)
                } else {
                    triggerEmote(PetEmote.STAR, now, 1_800L)
                }
            }

            PetQuickCommand.TriggerTrick -> {
                val pool = TRICK_IDS.filter { it != lastTrickId }.ifEmpty { TRICK_IDS }
                val trickId = pool[random.nextInt(pool.size)]
                lastTrickId = trickId
                wakeAndRunActionBarReaction(trickId, now)
            }

            PetQuickCommand.ToggleBallGame -> {
                cancelPortalTransition()
                isNapMode = false
                zeroG.stop()
                zeroGRotationDeg = 0f
                zeroGShadowScale = 1f
                activeBehavior = null
                pendingArrivalBehavior = null
                waypoints.clear()
                if (tiltBall.isActive) {
                    tiltBall.stop()
                    clearBallPortalState()
                    latestZoneBall = null
                    pendingBallStartAfterCheer = false
                    ballSprintingNow = false
                    ballCheerActive = false
                    triggerEmote(PetEmote.STAR, now, 1_500L)
                } else if (maybeFulfillInvitation(setOf(InvitationKind.BALL), now)) {
                    clearBallPortalState()
                    pendingBallStartAfterCheer = true
                } else {
                    clearBallPortalState()
                    startTiltBallSession(now)
                }
            }

            PetQuickCommand.TriggerZeroG -> {
                cancelPortalTransition()
                isNapMode = false
                tiltBall.stop()
                clearBallPortalState()
                latestZoneBall = null
                pendingBallStartAfterCheer = false
                ballSprintingNow = false
                ballCheerActive = false
                invitation.cancel()
                activeBehavior = null
                activeReaction = null
                pendingArrivalBehavior = null
                waypoints.clear()
                zeroG.start(
                    nowMs = now,
                    currentX = currentX,
                    currentY = statusBarAnchorY(),
                    density = screen.density
                )
                zeroGRotationDeg = 0f
                zeroGShadowScale = 0f
                zeroGEmotion = PetEmotion.CURIOUS
                emitDustBurst(currentX + petSizePx * 0.5f, statusBarFloorY(), count = 3, nowMs = now)
            }
        }
        evaluateState(now)
    }

    /**
     * Triggers today's daily gift if the daily budget has not yet been used and state permits.
     */
    fun triggerDailyGiftIfAvailable(nowMs: Long = clockMs(), fromPortal: Boolean = false): Boolean {
        val today = dateProvider()
        val nightActive = director.isNightTimeActive(currentTimeSlot(), settings.nightModeEnabled)
        if (!settings.microAndRareEventsEnabled ||
            !canRunHomebaseTrigger(nowMs) ||
            isNightActiveBlocked(nightActive) ||
            isQuietMode ||
            miniVisitor.isActive ||
            !dailyEventTracker.canGiveGiftToday(today)
        ) {
            return false
        }
        val giftDef = director.pickDailyGift(nowMs) ?: return false
        dailyEventTracker.markGiftGivenToday(today)
        cancelPortalTransition()
        activeReaction = null
        activeBehavior = null
        pendingArrivalBehavior = null
        waypoints.clear()

        if (fromPortal && screen.hasCameraCutout && kotlin.math.abs(currentX - minStatusBarZoneX()) <= 30f * screen.density) {
            giftPortalPrepEndsAtMs = nowMs + 700L
            currentX = minStatusBarZoneX()
            direction = PetDirection.LEFT
            pendingArrivalBehavior = giftDef
            pendingArrivalDurationMs = director.computeDurationMs(giftDef, settings.activityLevel)
        } else {
            giftPortalPrepEndsAtMs = 0L
            startAmbientBehavior(giftDef, nowMs)
        }
        evaluateState(nowMs)
        return true
    }

    /**
     * Spawns the rare Chick/Kitten mini-visitor if today's budget is unused and environment is quiet/active.
     */
    fun triggerMiniVisitorIfAvailable(
        nowMs: Long = clockMs(),
        durationMsOverride: Long? = null
    ): Boolean {
        val today = dateProvider()
        val nightActive = director.isNightTimeActive(currentTimeSlot(), settings.nightModeEnabled)
        if (!settings.microAndRareEventsEnabled ||
            !canRunHomebaseTrigger(nowMs) ||
            nightActive ||
            isQuietMode ||
            miniVisitor.isActive ||
            !dailyEventTracker.canSpawnVisitorToday(today)
        ) {
            return false
        }
        val kind = dailyEventTracker.nextVisitorKind()
        dailyEventTracker.markVisitorSpawnedToday(today, kind)
        miniVisitor.start(
            kind = kind,
            nowMs = nowMs,
            cameraMinX = minStatusBarZoneX(),
            durationMsOverride = durationMsOverride
        )
        quietAtCameraSinceMs = nowMs
        evaluateState(nowMs)
        return true
    }

    fun isMiniVisitorActive(): Boolean = miniVisitor.isActive

    fun activeMiniVisitorKind(): VisitorKind? = if (miniVisitor.isActive) miniVisitor.kind else null

    fun isBallGameActive(): Boolean = tiltBall.isActive

    fun isZeroGActive(): Boolean = zeroG.isActive

    fun isBluetoothHeadphonesOn(): Boolean = isBluetoothAudioConnected

    fun activeInvitationKind(): InvitationKind? = invitation.activeKind

    fun triggerInvitationIfAvailable(
        nowMs: Long = clockMs(),
        kindOverride: InvitationKind? = null
    ): InvitationKind? {
        val nightActive = director.isNightTimeActive(currentTimeSlot(), settings.nightModeEnabled)
        if (!canRunHomebaseTrigger(nowMs) ||
            nightActive ||
            isQuietMode ||
            miniVisitor.isActive ||
            tiltBall.isActive ||
            zeroG.isActive
        ) {
            return null
        }
        val kind = invitation.start(nowMs, kindOverride = kindOverride)
        cancelPortalTransition()
        waypoints.clear()
        activeBehavior = null
        activeReaction = null
        evaluateState(nowMs)
        return kind
    }

    private fun startTiltBallSession(nowMs: Long, durationMsOverride: Long? = null) {
        activeReaction = null
        val minX = minStatusBarZoneX()
        val maxX = maxStatusBarZoneX()
        val floorY = statusBarFloorY()
        tiltBall.start(
            nowMs = nowMs,
            minZoneX = minX,
            maxZoneX = maxX,
            floorYPx = floorY,
            petSizePx = petSizePx,
            density = screen.density,
            durationMsOverride = durationMsOverride
        )
        latestZoneBall = tiltBall.update(
            nowMs = nowMs,
            dtSec = 0f,
            tiltGravityX = currentTiltGravityX,
            companionX = currentX,
            minZoneX = minX,
            maxZoneX = maxX,
            floorYPx = floorY,
            petSizePx = petSizePx,
            density = screen.density
        ).ball
        emitDustBurst(centerStatusBarZoneX() + petSizePx * 0.5f, floorY, count = 3, nowMs = nowMs)
    }

    private fun wakeAndRunActionBarReaction(behaviorId: String, nowMs: Long) {
        cancelPortalTransition()
        isNapMode = false
        activeBehavior = null
        pendingArrivalBehavior = null
        waypoints.clear()
        director.getBehaviorById(behaviorId, nowMs, respectCooldown = false)?.let { def ->
            startReaction(def, nowMs)
        }
    }

    fun triggerEmote(emote: PetEmote, nowMs: Long = clockMs(), durationMs: Long = DEFAULT_EMOTE_MS) {
        transientEmote = emote
        transientEmoteEndsAtMs = nowMs + durationMs.coerceIn(1_200L, 2_800L)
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
        triggerEmote(PetEmote.HEART, now, 2_200L)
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
        cancelPortalTransition()
        state = PetState.CAMERA_INTERACTION
    }

    fun onDragMoved(rawWindowX: Float, rawWindowY: Float) {
        if (!isDragging) return
        currentX = clampZoneX(rawWindowX)
        currentY = statusBarAnchorY()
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
     * Advances animation frames, zone patrol/spot walking, Zero-G, Tilt Ball physics, dust puffs,
     * portal transitions, mini-visitor, 2-frame blinking, keyboard stamina, and silent rituals.
     */
    fun tick(nowMs: Long = clockMs()): PetRenderSnapshot {
        if (lastFrameTickMs == 0L) lastFrameTickMs = nowMs
        val dtSec = ((nowMs - lastFrameTickMs).coerceIn(0L, 60L)) / 1000f
        lastFrameTickMs = nowMs

        if (initializedPosition && screenOn && !paused && !isDragging) {
            refreshOutfitIfNeeded(forceNewDayOrSlot = false, nowMs = nowMs)
            updateDustPuffs(nowMs)
            invitation.update(nowMs)
            if (pendingBallStartAfterCheer && (activeReaction == null || nowMs >= reactionEndsAtMs)) {
                pendingBallStartAfterCheer = false
                activeReaction = null
                startTiltBallSession(nowMs)
            }
            if (zeroG.isActive) {
                if (isNapMode || isPasswordFocused || isFullscreenHiddenNow() || isKeyboardModeActive()) {
                    zeroG.stop()
                    currentY = statusBarAnchorY()
                    zeroGRotationDeg = 0f
                    zeroGShadowScale = 1f
                } else {
                    updateZeroG(dtSec, nowMs)
                }
            } else if (tiltBall.isActive) {
                if (isNapMode || isPasswordFocused || isFullscreenHiddenNow() || isKeyboardModeActive()) {
                    tiltBall.stop()
                    clearBallPortalState()
                    latestZoneBall = null
                    ballSprintingNow = false
                    ballCheerActive = false
                } else {
                    updateTiltBall(dtSec, nowMs)
                }
            } else {
                advancePortalTransition(nowMs)
                advanceGiftPortalPrep(nowMs)
                advanceMovement(dtSec, nowMs)
            }
            updateMiniVisitor(dtSec, nowMs)
            updateBlink(nowMs)
            updateGaze(nowMs)
            updateKeyboardStamina(nowMs)
            maybeCheckHydrationReminder(nowMs)
            evaluateState(nowMs)
            updateAirborneDustTransitions(nowMs)
        }
        return currentSnapshot(nowMs)
    }

    private fun updateZeroG(dtSec: Float, nowMs: Long) {
        val res = zeroG.update(
            nowMs = nowMs,
            dtSec = dtSec,
            minZoneX = minStatusBarZoneX(),
            maxZoneX = maxStatusBarZoneX(),
            minTopY = minVisibleY(),
            floorAnchorY = statusBarAnchorY(),
            density = screen.density
        )
        currentX = clampZoneX(res.xPx)
        currentY = res.yPx
        zeroGRotationDeg = res.rotationDeg
        zeroGShadowScale = res.shadowScale
        zeroGEmotion = res.emotion
        if (res.justLanded) {
            currentY = statusBarAnchorY()
            zeroGRotationDeg = 0f
            zeroGShadowScale = 1f
            emitDustBurst(currentX + petSizePx * 0.5f, statusBarFloorY(), count = 4, nowMs = nowMs)
            idleRestUntilMs = nowMs + 1_500L
            startAfterglow("afterglow_zerog_giggle", nowMs)
        }
    }

    private fun updateTiltBall(dtSec: Float, nowMs: Long) {
        val wasActive = tiltBall.isActive
        val minX = minStatusBarZoneX()
        val maxX = maxStatusBarZoneX()
        val floorY = statusBarFloorY()
        val res = tiltBall.update(
            nowMs = nowMs,
            dtSec = dtSec,
            tiltGravityX = currentTiltGravityX,
            companionX = currentX,
            minZoneX = minX,
            maxZoneX = maxX,
            floorYPx = floorY,
            petSizePx = petSizePx,
            density = screen.density
        )
        latestZoneBall = res.ball
        ballCheerActive = res.cheerActive
        ballPortalSwallowed = res.portalSwallowed
        ballPortalFlashActive = res.portalFlashActive
        ballPortalConfusedActive = res.portalConfusedActive
        if (res.portalJustEjected) {
            emitDustBurst(minX + petSizePx * 0.35f, floorY, count = 4, dirSign = 1f, nowMs = nowMs)
        }
        if (wasActive && !tiltBall.isActive) {
            clearBallPortalState()
            ballSprintingNow = false
            ballCheerActive = false
            startAfterglow("afterglow_ball_hydrate", nowMs)
            return
        }
        res.sprintStartedX?.let { sx ->
            emitDustBurst(sx, floorY, count = 3, nowMs = nowMs)
        }
        res.kickedAtX?.let { kx ->
            emitDustBurst(kx, floorY, count = 4, nowMs = nowMs)
        }
        res.bouncedWallAtX?.let { wx ->
            emitDustBurst(wx, floorY, count = 2, nowMs = nowMs)
        }
        val targetX = res.companionTargetX
        if (targetX != null && dtSec > 0f && !(activeReaction != null && nowMs < reactionEndsAtMs)) {
            val dx = targetX - currentX
            val step = BALL_CHASE_SPEED_DP_SEC * screen.density * dtSec
            if (abs(dx) > 1.5f) {
                direction = if (dx >= 0f) PetDirection.RIGHT else PetDirection.LEFT
                currentX = clampZoneX(currentX + if (dx > 0f) minOf(step, dx) else maxOf(-step, dx))
                currentY = statusBarAnchorY()
                ballSprintingNow = true
            } else {
                ballSprintingNow = false
            }
        } else {
            ballSprintingNow = false
            if (res.portalConfusedActive) {
                direction = PetDirection.LEFT
            }
        }
    }

    private fun updateMiniVisitor(dtSec: Float, nowMs: Long) {
        if (!miniVisitor.isActive) return
        if (isNapMode || isQuietMode || isFullscreenHiddenNow() || isPasswordFocused || isKeyboardModeActive()) {
            miniVisitor.abort()
            return
        }
        miniVisitor.update(
            nowMs = nowMs,
            dtSec = dtSec,
            companionX = currentX,
            minZoneX = minStatusBarZoneX(),
            maxZoneX = maxStatusBarZoneX(),
            petSizePx = petSizePx,
            density = screen.density
        )
    }

    private fun advanceGiftPortalPrep(nowMs: Long) {
        if (giftPortalPrepEndsAtMs == 0L) return
        if (nowMs >= giftPortalPrepEndsAtMs) {
            giftPortalPrepEndsAtMs = 0L
            val arriving = pendingArrivalBehavior
            if (arriving != null) {
                val centerX = centerStatusBarZoneX()
                val endDir = if (centerX >= currentX) PetDirection.RIGHT else PetDirection.LEFT
                if (abs(currentX - centerX) > 6f) {
                    scheduleSmoothPathTo(centerX, statusBarAnchorY(), endDir)
                } else {
                    pendingArrivalBehavior = null
                    activeBehavior = arriving
                    behaviorStartedMs = nowMs
                    behaviorEndsAtMs = nowMs + pendingArrivalDurationMs
                    direction = endDir
                }
            }
        }
    }

    private fun maybeCheckHydrationReminder(nowMs: Long) {
        val nightActive = director.isNightTimeActive(currentTimeSlot(), settings.nightModeEnabled)
        if (!settings.homebaseTriggersEnabled) return
        val due = hydrationTracker.checkReminderDue(
            nowMs = nowMs,
            isScreenOn = screenOn,
            isQuietDnd = isQuietMode,
            isNight = nightActive,
            isNapMode = isNapMode,
            isPaused = paused
        )
        if (due && !isFullscreenHiddenNow() && !isPasswordFocused && !isKeyboardModeActive()) {
            cancelPortalTransition()
            director.pickHydrationReminder(nowMs)?.let { hydrationDef ->
                startReaction(hydrationDef, nowMs, resetQuietTimer = false)
            }
        }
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
                dailyMood = currentMood,
                isNapMode = isNapMode,
                weatherCondition = currentWeather,
                zoneOverlay = ZoneOverlaySnapshot()
            )
        }

        val timeSlot = currentTimeSlot()
        val nightActive = director.isNightTimeActive(timeSlot, settings.nightModeEnabled)
        val touchableNow = isTouchAllowedNow()
        val activeTransientEmote = if (nowMs < transientEmoteEndsAtMs) transientEmote else PetEmote.NONE
        val baseZoneOverlay = buildZoneOverlaySnapshot(nowMs)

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
                    PetAppearance(
                        pose = PetPose.HANG_CAMERA,
                        emotion = PetEmotion.CURIOUS,
                        emote = activeTransientEmote
                    )
                ),
                state = PetState.CAMERA_INTERACTION,
                activeBehaviorId = "drag",
                dailyMood = currentMood,
                isNapMode = isNapMode,
                weatherCondition = currentWeather,
                zoneOverlay = baseZoneOverlay,
                shadowScale = 0f
            )
        }

        // Camera Outfit Portal Choreography
        if (portalPhase != OutfitPortalPhase.NONE && state == PetState.PORTAL_EVENT) {
            return buildPortalSnapshot(nowMs, currentMood, touchableNow, baseZoneOverlay)
        }

        // Gift Portal Prep (briefly peeking into lens before walking to center)
        if (giftPortalPrepEndsAtMs > nowMs && state == PetState.DAILY_GIFT) {
            return PetRenderSnapshot(
                xPx = currentX,
                yPx = currentY,
                alphaMultiplier = 1f,
                visible = true,
                touchable = touchableNow,
                loopMode = LoopMode.STATIONARY_LOW_FPS,
                frameIntervalMs = 150L,
                direction = PetDirection.LEFT,
                appearance = withActiveOutfit(
                    PetAppearance(
                        pose = PetPose.PEEK_PORTAL,
                        emotion = PetEmotion.CURIOUS,
                        prop = PetProp.PORTAL_FLASH
                    )
                ),
                state = PetState.DAILY_GIFT,
                activeBehaviorId = pendingArrivalBehavior?.id ?: "gift_portal_prep",
                dailyMood = currentMood,
                isNapMode = isNapMode,
                weatherCondition = currentWeather,
                zoneOverlay = baseZoneOverlay.copy(portalFlashAtCamera = true)
            )
        }

        val visitorLoopOverride = miniVisitor.isVisitorMoving()
        val visitorAppearanceOverride = if (
            state == PetState.IDLE_CAMERA ||
            state == PetState.MICRO_ACTIVITY ||
            state == PetState.LIVING_ROOM_ACTIVITY
        ) {
            miniVisitor.companionAppearanceOverride(nowMs)
        } else {
            null
        }

        if (visitorAppearanceOverride != null) {
            val visFrameMs = if (visitorLoopOverride) 16L else 220L
            val visLoopMode = if (visitorLoopOverride) LoopMode.MOVING_60_FPS else LoopMode.STATIONARY_LOW_FPS
            return PetRenderSnapshot(
                xPx = currentX,
                yPx = currentY,
                alphaMultiplier = 1f,
                visible = true,
                touchable = touchableNow,
                loopMode = visLoopMode,
                frameIntervalMs = visFrameMs,
                direction = direction,
                appearance = withActiveOutfit(visitorAppearanceOverride),
                state = PetState.IDLE_CAMERA,
                activeBehaviorId = "mini_visitor_${miniVisitor.kind.name.lowercase()}",
                dailyMood = currentMood,
                isNapMode = isNapMode,
                weatherCondition = currentWeather,
                zoneOverlay = baseZoneOverlay
            )
        }

        return when (state) {
            PetState.ZERO_G -> PetRenderSnapshot(
                xPx = currentX,
                yPx = currentY,
                alphaMultiplier = 1f,
                visible = true,
                touchable = touchableNow,
                loopMode = LoopMode.MOVING_60_FPS,
                frameIntervalMs = 16L,
                direction = direction,
                appearance = withActiveOutfit(
                    PetAppearance(
                        pose = PetPose.IDLE,
                        emotion = zeroGEmotion,
                        prop = PetProp.ASTRONAUT_HELMET,
                        emote = if (zeroGEmotion == PetEmotion.HAPPY) PetEmote.STAR else PetEmote.EXCLAMATION
                    )
                ),
                state = PetState.ZERO_G,
                activeBehaviorId = "zero_g_float",
                dailyMood = currentMood,
                isNapMode = isNapMode,
                weatherCondition = currentWeather,
                zoneOverlay = baseZoneOverlay,
                shadowScale = zeroGShadowScale,
                rotationDeg = zeroGRotationDeg
            )

            PetState.TILT_BALL_PLAY -> {
                val ballConfused = ballPortalConfusedActive && !ballSprintingNow
                val runPose = when {
                    ballSprintingNow -> if (((nowMs / 95L) % 2L) == 0L) PetPose.WALK_A else PetPose.WALK_B
                    ballConfused -> PetPose.IDLE
                    ballCheerActive -> PetPose.WAVE_BOTH
                    else -> PetPose.IDLE_SQUISH
                }
                val ballDir = if (ballConfused) PetDirection.LEFT else direction
                val ballEmotion = when {
                    ballConfused -> PetEmotion.CURIOUS
                    ballCheerActive -> PetEmotion.HAPPY
                    else -> PetEmotion.EXCITED
                }
                val ballEmote = when {
                    ballConfused -> PetEmote.QUESTION
                    ballCheerActive -> PetEmote.STAR
                    else -> activeTransientEmote
                }
                PetRenderSnapshot(
                    xPx = currentX,
                    yPx = currentY,
                    alphaMultiplier = 1f,
                    visible = true,
                    touchable = touchableNow,
                    loopMode = LoopMode.MOVING_60_FPS,
                    frameIntervalMs = 16L,
                    direction = ballDir,
                    appearance = withActiveOutfit(
                        PetAppearance(
                            pose = runPose,
                            emotion = ballEmotion,
                            emote = ballEmote
                        )
                    ),
                    state = PetState.TILT_BALL_PLAY,
                    activeBehaviorId = "tilt_ball_play",
                    dailyMood = currentMood,
                    isNapMode = isNapMode,
                    weatherCondition = currentWeather,
                    zoneOverlay = baseZoneOverlay,
                    shadowScale = 1f
                )
            }

            PetState.INVITATION_WAITING -> {
                val wavePose = if (((nowMs / 320L) % 2L) == 0L) PetPose.IDLE_SQUISH else PetPose.WAVE_BOTH
                val invEmote = invitation.activeKind?.let { InvitationController.emoteFor(it) } ?: PetEmote.HEART
                PetRenderSnapshot(
                    xPx = currentX,
                    yPx = currentY,
                    alphaMultiplier = 1f,
                    visible = true,
                    touchable = touchableNow,
                    loopMode = LoopMode.STATIONARY_LOW_FPS,
                    frameIntervalMs = 260L,
                    direction = direction,
                    appearance = withActiveOutfit(
                        PetAppearance(
                            pose = wavePose,
                            emotion = PetEmotion.HAPPY,
                            emote = invEmote
                        )
                    ),
                    state = PetState.INVITATION_WAITING,
                    activeBehaviorId = "invitation_${invitation.activeKind?.name?.lowercase() ?: "wait"}",
                    dailyMood = currentMood,
                    isNapMode = isNapMode,
                    weatherCondition = currentWeather,
                    zoneOverlay = baseZoneOverlay,
                    shadowScale = 1f
                )
            }

            PetState.MOVING_TO_TARGET -> {
                val (pose, moveDir) = computeMovementPose(nowMs)
                val renderOutfit = if (portalPhase == OutfitPortalPhase.WALKING_TO_LENS) {
                    portalOldOutfit
                } else {
                    currentOutfit
                }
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
                        prop = if (nightActive && !isKeyboardModeActive()) PetProp.NIGHT_CAP else PetProp.NONE,
                        outfit = renderOutfit,
                        emote = activeTransientEmote,
                        wearBluetoothHeadphones = isBluetoothAudioConnected
                    ),
                    state = PetState.MOVING_TO_TARGET,
                    activeBehaviorId = pendingArrivalBehavior?.id ?: if (portalPhase == OutfitPortalPhase.WALKING_TO_LENS) "portal_outfit_walk" else null,
                    dailyMood = currentMood,
                    isNapMode = isNapMode,
                    weatherCondition = currentWeather,
                    zoneOverlay = baseZoneOverlay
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
                dailyMood = currentMood,
                isNapMode = isNapMode,
                weatherCondition = currentWeather,
                zoneOverlay = ZoneOverlaySnapshot()
            )

            PetState.NAP_SLEEPING -> PetRenderSnapshot(
                xPx = currentX,
                yPx = currentY,
                alphaMultiplier = 1f,
                visible = true,
                touchable = touchableNow,
                loopMode = LoopMode.STOPPED_0_FPS,
                frameIntervalMs = 500L,
                direction = direction,
                appearance = withActiveOutfit(
                    PetAppearance(
                        pose = PetPose.SLEEP,
                        emotion = PetEmotion.SLEEPY,
                        prop = PetProp.PIXEL_PILLOW,
                        secondaryProp = if (nightActive) PetProp.NIGHT_CAP else PetProp.NONE,
                        emote = activeTransientEmote
                    )
                ),
                state = PetState.NAP_SLEEPING,
                activeBehaviorId = "nap_sleeping",
                dailyMood = currentMood,
                isNapMode = true,
                weatherCondition = currentWeather,
                zoneOverlay = ZoneOverlaySnapshot()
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
                    direction = direction,
                    appearance = withActiveOutfit(
                        PetAppearance(
                            pose = PetPose.EXHAUSTED,
                            emotion = PetEmotion.EXHAUSTED,
                            prop = if (sweatAlt == 0) PetProp.SWEAT_DROP_A else PetProp.SWEAT_DROP_B,
                            emote = activeTransientEmote
                        )
                    ),
                    state = PetState.KEYBOARD_EXHAUSTED,
                    activeBehaviorId = "keyboard_exhausted",
                    dailyMood = currentMood,
                    isNapMode = isNapMode,
                    weatherCondition = currentWeather,
                    zoneOverlay = baseZoneOverlay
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
                            prop = if (nightActive) PetProp.NIGHT_CAP else PetProp.LOW_BATTERY_ICON,
                            emote = activeTransientEmote,
                            isBlinking = isBlink
                        )
                    ),
                    state = PetState.BATTERY_LOW,
                    activeBehaviorId = "battery_low",
                    dailyMood = currentMood,
                    isNapMode = isNapMode,
                    weatherCondition = currentWeather,
                    zoneOverlay = baseZoneOverlay
                )
            }

            PetState.CAMERA_INTERACTION -> {
                val (app, dir) = buildInteractionAppearance(nowMs)
                val resolvedEmote = if (app.emote != PetEmote.NONE) app.emote else activeTransientEmote
                PetRenderSnapshot(
                    xPx = currentX,
                    yPx = currentY,
                    alphaMultiplier = 1f,
                    visible = true,
                    touchable = touchableNow,
                    loopMode = LoopMode.STATIONARY_LOW_FPS,
                    frameIntervalMs = 220L,
                    direction = dir,
                    appearance = withActiveOutfit(app.copy(emote = resolvedEmote)),
                    state = PetState.CAMERA_INTERACTION,
                    activeBehaviorId = interactionKind?.name?.lowercase(),
                    dailyMood = currentMood,
                    isNapMode = isNapMode,
                    weatherCondition = currentWeather,
                    zoneOverlay = baseZoneOverlay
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
                            },
                            emote = activeTransientEmote
                        )
                    ),
                    state = PetState.SLEEPING,
                    activeBehaviorId = "sleeping",
                    dailyMood = currentMood,
                    isNapMode = isNapMode,
                    weatherCondition = currentWeather,
                    zoneOverlay = baseZoneOverlay
                )
            }

            PetState.IDLE_CAMERA -> {
                val baseIdleEmotion = if (nightActive) PetEmotion.SLEEPY else currentMood.defaultEmotion
                val activeBlink = currentBlinkPhase(nowMs, baseIdleEmotion)
                val idleGaze = resolveIdleGaze(nowMs, nightActive)
                val effectiveEmotion = if (idleGaze != EyeLookDirection.CENTER && activeBlink == BlinkPhase.NONE) {
                    PetEmotion.NEUTRAL
                } else {
                    baseIdleEmotion
                }
                val effectiveEyeLook = if (activeBlink == BlinkPhase.NONE) idleGaze else EyeLookDirection.CENTER
                val hasDust = baseZoneOverlay.dustPuffs.isNotEmpty()
                val loopMode = when {
                    hasDust -> LoopMode.MOVING_60_FPS
                    visitorLoopOverride -> LoopMode.MOVING_60_FPS
                    activeBlink != BlinkPhase.NONE -> LoopMode.STATIONARY_LOW_FPS
                    miniVisitor.isActive -> LoopMode.STATIONARY_LOW_FPS
                    else -> LoopMode.STOPPED_0_FPS
                }
                val frameMs = when {
                    hasDust -> 16L
                    visitorLoopOverride -> 16L
                    activeBlink != BlinkPhase.NONE -> 70L
                    miniVisitor.isActive -> 220L
                    else -> 400L
                }
                PetRenderSnapshot(
                    xPx = currentX,
                    yPx = currentY,
                    alphaMultiplier = 1f,
                    visible = true,
                    touchable = touchableNow,
                    loopMode = loopMode,
                    frameIntervalMs = frameMs,
                    direction = direction,
                    appearance = withActiveOutfit(
                        PetAppearance(
                            pose = PetPose.IDLE,
                            emotion = effectiveEmotion,
                            prop = if (nightActive) PetProp.NIGHT_CAP else PetProp.NONE,
                            emote = activeTransientEmote,
                            eyeLook = effectiveEyeLook,
                            blinkPhase = activeBlink
                        )
                    ),
                    state = PetState.IDLE_CAMERA,
                    activeBehaviorId = null,
                    dailyMood = currentMood,
                    isNapMode = isNapMode,
                    weatherCondition = currentWeather,
                    zoneOverlay = baseZoneOverlay
                )
            }

            else -> {
                val def = activeReaction ?: activeBehavior
                if (def == null) {
                    val hasDust = baseZoneOverlay.dustPuffs.isNotEmpty()
                    PetRenderSnapshot(
                        xPx = currentX,
                        yPx = currentY,
                        alphaMultiplier = 1f,
                        visible = true,
                        touchable = touchableNow,
                        loopMode = if (visitorLoopOverride || hasDust) LoopMode.MOVING_60_FPS else LoopMode.STOPPED_0_FPS,
                        frameIntervalMs = if (visitorLoopOverride || hasDust) 16L else 240L,
                        direction = direction,
                        appearance = withActiveOutfit(
                            PetAppearance(
                                pose = PetPose.IDLE,
                                emotion = currentMood.defaultEmotion,
                                emote = activeTransientEmote
                            )
                        ),
                        state = PetState.IDLE_CAMERA,
                        dailyMood = currentMood,
                        isNapMode = isNapMode,
                        weatherCondition = currentWeather,
                        zoneOverlay = baseZoneOverlay
                    )
                } else {
                    val elapsed = (nowMs - behaviorStartedMs).coerceAtLeast(0L)
                    val frame = selectKeyframe(def, elapsed)
                    var resolvedAppearance = frame.appearance

                    if (def.id == "portal_curiosity_pull" &&
                        resolvedAppearance.prop == PetProp.PORTAL_MYSTERY_DUCK
                    ) {
                        resolvedAppearance = resolvedAppearance.copy(prop = activeMysteryProp)
                    }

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
                    if (def.targetState == PetState.KEYBOARD_ACTIVE &&
                        !recentlyTyped &&
                        def.id != "kb_oops_eraser" &&
                        def.id != "kb_fast_flow_cheer"
                    ) {
                        resolvedAppearance = PetAppearance(
                            pose = PetPose.SIT,
                            emotion = currentMood.defaultEmotion,
                            prop = if (def.id == "kb_mini_laptop") PetProp.LAPTOP else PetProp.NONE
                        )
                    }

                    if (resolvedAppearance.blinkPhase == BlinkPhase.NONE && !resolvedAppearance.isBlinking) {
                        val activeBlink = currentBlinkPhase(nowMs, resolvedAppearance.emotion)
                        if (activeBlink != BlinkPhase.NONE) {
                            resolvedAppearance = resolvedAppearance.copy(blinkPhase = activeBlink)
                        }
                    }

                    if (def.targetState in PROP_TRANSITION_STATES && resolvedAppearance.prop != PetProp.NONE) {
                        val endMs = if (activeReaction === def) reactionEndsAtMs else behaviorEndsAtMs
                        val remaining = (endMs - nowMs).coerceAtLeast(0L)
                        val stage = when {
                            elapsed < 90L -> 1
                            elapsed < PROP_TRANSITION_MS -> 2
                            remaining in 1L..89L -> 1
                            remaining in 90L..PROP_TRANSITION_MS -> 2
                            else -> 0
                        }
                        if (stage != 0) {
                            resolvedAppearance = resolvedAppearance.copy(propTransitionStage = stage)
                        }
                    }

                    val resolvedEmote = resolveEmote(
                        def = def,
                        frameAppearance = resolvedAppearance,
                        elapsedMs = elapsed,
                        transientOverride = activeTransientEmote
                    )
                    resolvedAppearance = resolvedAppearance.copy(emote = resolvedEmote)

                    val shadowScale = when {
                        resolvedAppearance.pose == PetPose.PORTAL_EMPTY ||
                            resolvedAppearance.pose == PetPose.HANG_CAMERA -> 0f
                        resolvedAppearance.offsetYpx < 0 || resolvedAppearance.pose in JUMP_DUST_POSES -> 0.55f
                        else -> 1f
                    }

                    val isPatrolling = def.zoneMotion == ZoneMotionMode.PATROL_HORIZONTAL &&
                        hasHorizontalPatrolRoom()
                    val isZoneSmooth = def.id == "lr_paper_plane" ||
                        def.id == "airplane_paper_plane" ||
                        def.id == "lr_soap_bubbles" ||
                        def.id == "lr_butterfly_chase" ||
                        def.id == "idle_ladybug_encounter" ||
                        baseZoneOverlay.dustPuffs.isNotEmpty() ||
                        baseZoneOverlay.ball != null
                    val loopMode = if (isPatrolling || isZoneSmooth || visitorLoopOverride) {
                        LoopMode.MOVING_60_FPS
                    } else {
                        LoopMode.STATIONARY_LOW_FPS
                    }
                    val frameRateMs = when {
                        loopMode == LoopMode.MOVING_60_FPS -> 16L
                        def.targetState == PetState.KEYBOARD_ACTIVE &&
                            recentlyTyped &&
                            typingStaminaUsedMs >= 5_000L ->
                            (def.frameIntervalMs * 0.72f).toLong().coerceAtLeast(120L)
                        resolvedAppearance.propTransitionStage != 0 -> minOf(def.frameIntervalMs, 85L)
                        else -> def.frameIntervalMs
                    }
                    PetRenderSnapshot(
                        xPx = currentX,
                        yPx = currentY,
                        alphaMultiplier = 1f,
                        visible = true,
                        touchable = touchableNow,
                        loopMode = loopMode,
                        frameIntervalMs = frameRateMs,
                        direction = frame.direction ?: direction,
                        appearance = withActiveOutfit(resolvedAppearance, forceSuppress = def.suppressOutfit),
                        state = def.targetState,
                        activeBehaviorId = def.id,
                        dailyMood = currentMood,
                        isNapMode = isNapMode,
                        weatherCondition = currentWeather,
                        zoneOverlay = baseZoneOverlay,
                        shadowScale = shadowScale
                    )
                }
            }
        }
    }

    private fun buildPortalSnapshot(
        nowMs: Long,
        currentMood: DailyMood,
        touchableNow: Boolean,
        baseZoneOverlay: ZoneOverlaySnapshot
    ): PetRenderSnapshot {
        val elapsed = (nowMs - portalPhaseStartedMs).coerceAtLeast(0L)
        var appearance = PetAppearance(pose = PetPose.IDLE, emotion = PetEmotion.HAPPY, outfit = currentOutfit)
        var flash = false
        var dir = PetDirection.LEFT
        var shadow = 0.55f

        when (portalPhase) {
            OutfitPortalPhase.ENTERING -> {
                val hopEnd = PortalBehavior.ENTER_HOP_MS
                val shrinkAEnd = hopEnd + PortalBehavior.ENTER_SHRINK_A_MS
                val shrinkBEnd = shrinkAEnd + PortalBehavior.ENTER_SHRINK_B_MS
                appearance = when {
                    elapsed < hopEnd -> PetAppearance(
                        pose = PetPose.HOP_STRETCH,
                        emotion = PetEmotion.CURIOUS,
                        outfit = portalOldOutfit,
                        offsetXpx = -1
                    )
                    elapsed < shrinkAEnd -> PetAppearance(
                        pose = PetPose.PORTAL_SHRINK_A,
                        emotion = PetEmotion.CURIOUS,
                        outfit = portalOldOutfit,
                        offsetXpx = -2
                    )
                    elapsed < shrinkBEnd -> PetAppearance(
                        pose = PetPose.PORTAL_SHRINK_B,
                        emotion = PetEmotion.CURIOUS,
                        outfit = portalOldOutfit,
                        offsetXpx = -3
                    )
                    else -> {
                        flash = true
                        shadow = 0f
                        PetAppearance(
                            pose = PetPose.PORTAL_EMPTY,
                            emotion = PetEmotion.NEUTRAL,
                            prop = PetProp.PORTAL_FLASH,
                            outfit = portalOldOutfit
                        )
                    }
                }
            }

            OutfitPortalPhase.INSIDE -> {
                shadow = 0f
                appearance = PetAppearance(
                    pose = PetPose.PORTAL_EMPTY,
                    emotion = PetEmotion.NEUTRAL,
                    outfit = currentOutfit
                )
            }

            OutfitPortalPhase.EXITING -> {
                val flashEnd = PortalBehavior.EXIT_FLASH_MS
                val growBEnd = flashEnd + PortalBehavior.EXIT_GROW_B_MS
                appearance = when {
                    elapsed < flashEnd -> {
                        flash = true
                        shadow = 0f
                        PetAppearance(
                            pose = PetPose.PORTAL_EMPTY,
                            emotion = PetEmotion.NEUTRAL,
                            prop = PetProp.PORTAL_FLASH,
                            outfit = currentOutfit
                        )
                    }
                    elapsed < growBEnd -> PetAppearance(
                        pose = PetPose.PORTAL_SHRINK_B,
                        emotion = PetEmotion.HAPPY,
                        outfit = currentOutfit
                    )
                    else -> PetAppearance(
                        pose = PetPose.PORTAL_SHRINK_A,
                        emotion = PetEmotion.HAPPY,
                        outfit = currentOutfit
                    )
                }
            }

            OutfitPortalPhase.CHEER -> {
                dir = PetDirection.RIGHT
                shadow = 1f
                appearance = PetAppearance(
                    pose = PetPose.WAVE_BOTH,
                    emotion = PetEmotion.HAPPY,
                    outfit = currentOutfit,
                    emote = PetEmote.STAR
                )
            }

            else -> Unit
        }

        val resolvedAppearance = appearance.copy(
            wearBluetoothHeadphones = isBluetoothAudioConnected &&
                appearance.pose != PetPose.PORTAL_EMPTY
        )

        return PetRenderSnapshot(
            xPx = currentX,
            yPx = currentY,
            alphaMultiplier = 1f,
            visible = true,
            touchable = touchableNow,
            loopMode = LoopMode.STATIONARY_LOW_FPS,
            frameIntervalMs = 100L,
            direction = dir,
            appearance = resolvedAppearance,
            state = PetState.PORTAL_EVENT,
            activeBehaviorId = "portal_outfit_${portalPhase.name.lowercase()}",
            dailyMood = currentMood,
            isNapMode = isNapMode,
            weatherCondition = currentWeather,
            zoneOverlay = baseZoneOverlay.copy(portalFlashAtCamera = baseZoneOverlay.portalFlashAtCamera || flash),
            shadowScale = shadow
        )
    }

    private fun buildZoneOverlaySnapshot(nowMs: Long): ZoneOverlaySnapshot {
        val def = activeReaction ?: activeBehavior
        val elapsed = if (def != null) (nowMs - behaviorStartedMs).coerceAtLeast(0L) else 0L
        val floorY = statusBarFloorY()
        val topY = statusBarAnchorY()
        val minX = minStatusBarZoneX()
        val maxX = maxStatusBarZoneX()

        val weatherEffect = when (def?.id) {
            "weather_rain_umbrella_blue", "weather_rain_umbrella_red" -> ZoneWeatherEffect.RAIN
            "weather_strong_wind" -> ZoneWeatherEffect.WIND_LEAVES
            "weather_thunderstorm" -> if (elapsed < 1_400L) ZoneWeatherEffect.THUNDER_FLASH else ZoneWeatherEffect.NONE
            "weather_snow_snowman" -> ZoneWeatherEffect.SNOW
            else -> ZoneWeatherEffect.NONE
        }

        val paperPlane = when {
            def?.id == "lr_paper_plane" && elapsed in 2_100L..5_700L -> {
                val t = ((elapsed - 2_100f) / 3_600f).coerceIn(0f, 1f)
                val startX = minX + petSizePx * 0.9f
                val endX = (maxX + petSizePx * 0.7f).coerceAtLeast(startX + 4f)
                val px = startX + (endX - startX) * t
                val py = topY + petSizePx * 0.28f - sin(t * PI.toFloat()) * (petSizePx * 0.14f)
                ZonePlane(xPx = px, yPx = py, facingRight = true)
            }
            def?.id == "airplane_paper_plane" -> {
                val endMs = if (activeReaction === def) reactionEndsAtMs else behaviorEndsAtMs
                val totalSpan = (endMs - behaviorStartedMs).coerceAtLeast(2_000L)
                val t = (elapsed.toFloat() / totalSpan.toFloat()).coerceIn(0f, 1f)
                val startX = currentX + petSizePx * 0.85f
                val endX = (maxX + petSizePx * 0.75f).coerceAtLeast(startX + 4f)
                val px = startX + (endX - startX) * t
                val py = topY + petSizePx * 0.30f - sin(t * PI.toFloat()) * (petSizePx * 0.15f)
                ZonePlane(xPx = px, yPx = py, facingRight = true)
            }
            else -> null
        }

        val bubbles = if (def?.id == "lr_soap_bubbles") {
            val startX = currentX + petSizePx * 0.95f
            val endX = (maxX + petSizePx * 0.8f).coerceAtLeast(startX + 6f)
            val pxUnit = (petSizePx / 24f).coerceAtLeast(1.5f)
            (0 until 3).mapNotNull { idx ->
                val cycle = (elapsed + idx * 1_200L) % 3_600L
                val t = (cycle / 3_600f).coerceIn(0f, 1f)
                val x = startX + (endX - startX) * t
                val y = topY + petSizePx * (0.28f + idx * 0.12f) - sin(t * PI.toFloat() * 2f) * (2.5f * pxUnit)
                ZoneBubble(
                    xPx = x,
                    yPx = y,
                    radiusPx = (1.6f + (idx % 2) * 0.7f) * pxUnit,
                    popped = t >= 0.88f
                )
            }
        } else {
            emptyList()
        }

        val ladybug = if (def?.id == "idle_ladybug_encounter") {
            val nearX = (currentX + petSizePx * 0.95f).coerceAtMost(maxX + petSizePx * 0.6f)
            val farX = (maxX + petSizePx * 0.7f).coerceAtLeast(nearX + 4f)
            val pxUnit = (petSizePx / 24f).coerceAtLeast(1.5f)
            when {
                elapsed < 2_900L -> {
                    val t = (elapsed / 2_900f).coerceIn(0f, 1f)
                    val x = farX + (nearX - farX) * t
                    ZoneLadybug(xPx = x, yPx = floorY - pxUnit, hopping = false)
                }
                elapsed < 4_200L -> {
                    val t = ((elapsed - 2_900f) / 1_300f).coerceIn(0f, 1f)
                    val x = nearX + (farX - nearX) * (t * 0.45f)
                    val y = floorY - pxUnit - sin(t * PI.toFloat()) * (6f * pxUnit)
                    ZoneLadybug(xPx = x, yPx = y, hopping = true)
                }
                elapsed < 6_500L -> {
                    val t = ((elapsed - 4_200f) / 2_300f).coerceIn(0f, 1f)
                    val midX = nearX + (farX - nearX) * 0.45f
                    val x = midX + (farX - midX) * t
                    ZoneLadybug(xPx = x, yPx = floorY - pxUnit, hopping = false)
                }
                else -> null
            }
        } else {
            null
        }

        val butterfly = if (def?.id == "lr_butterfly_chase" && elapsed < 4_000L) {
            val t = (elapsed / 4_000f).coerceIn(0f, 1f)
            val startX = minX + petSizePx * 0.5f
            val endX = (maxX + petSizePx * 0.5f).coerceAtLeast(startX + 6f)
            val x = startX + (endX - startX) * sin(t * PI.toFloat())
            val y = topY + petSizePx * 0.25f + sin(t * PI.toFloat() * 4f) * (petSizePx * 0.12f)
            ZoneButterfly(xPx = x, yPx = y, flapFrame = ((nowMs / 140L) % 2L).toInt())
        } else {
            null
        }

        val zoneBall = if (tiltBall.isActive && !ballPortalSwallowed) {
            latestZoneBall ?: tiltBall.update(
                nowMs = nowMs,
                dtSec = 0f,
                tiltGravityX = currentTiltGravityX,
                companionX = currentX,
                minZoneX = minX,
                maxZoneX = maxX,
                floorYPx = floorY,
                petSizePx = petSizePx,
                density = screen.density
            ).ball
        } else {
            null
        }

        val frameProp = if (def != null) selectKeyframe(def, elapsed).appearance.prop else PetProp.NONE
        val portalFlash = miniVisitor.shouldPortalFlash(nowMs) ||
            frameProp == PetProp.PORTAL_FLASH ||
            giftPortalPrepEndsAtMs > nowMs ||
            ballPortalFlashActive

        return ZoneOverlaySnapshot(
            weatherEffect = weatherEffect,
            weatherTick = ((nowMs / 160L) % 10_000L).toInt(),
            visitor = miniVisitor.buildOverlaySnapshot(nowMs, floorY),
            paperPlane = paperPlane,
            bubbles = bubbles,
            ladybug = ladybug,
            butterfly = butterfly,
            portalFlashAtCamera = portalFlash,
            dustPuffs = currentDustOverlayList(nowMs),
            ball = zoneBall
        )
    }

    /**
     * Live status summary displayed at the top of the floating Pixel-Pet Action Bar.
     */
    fun liveStatus(nowMs: Long = clockMs()): PetLiveStatus = PetLiveStatus(
        outfit = currentOutfit,
        dailyMood = director.currentDailyMood(nowMs),
        isNapMode = isNapMode,
        isPaused = paused,
        isSleeping = (state == PetState.SLEEPING || state == PetState.NAP_SLEEPING),
        isSPenOut = isSPenOut,
        batteryPercent = batteryPercent,
        isBallGameActive = tiltBall.isActive,
        isZeroGActive = zeroG.isActive,
        bluetoothHeadphonesOn = isBluetoothAudioConnected
    )

    /**
     * Exact delay until the next scheduled transition when stopped at 0 FPS (pure zero-CPU rest/sleep).
     */
    fun recommendedWakeDelayMs(nowMs: Long = clockMs()): Long? {
        if (!screenOn || paused || isFullscreenHiddenNow()) return null
        val snapshot = currentSnapshot(nowMs)
        if (snapshot.loopMode != LoopMode.STOPPED_0_FPS) return null

        val delays = mutableListOf<Long>()
        if (nowMs < transientEmoteEndsAtMs) {
            delays.add((transientEmoteEndsAtMs - nowMs).coerceAtLeast(60L))
        }

        if (state == PetState.NAP_SLEEPING) {
            return delays.minOrNull()
        }

        if (state == PetState.IDLE_CAMERA) {
            if (nextBlinkAtMs > nowMs) {
                delays.add((nextBlinkAtMs - nowMs).coerceAtLeast(100L))
            }
            if (activeGaze != EyeLookDirection.CENTER && gazeEndsAtMs > nowMs) {
                delays.add((gazeEndsAtMs - nowMs).coerceAtLeast(100L))
            } else if (nextIdleGazeAtMs > nowMs) {
                delays.add((nextIdleGazeAtMs - nowMs).coerceAtLeast(100L))
            }
            if (idleRestUntilMs > nowMs) {
                if (settings.microAndRareEventsEnabled && (idleRestUntilMs - PRE_ACTION_GAZE_MS) > nowMs) {
                    delays.add(((idleRestUntilMs - PRE_ACTION_GAZE_MS) - nowMs).coerceAtLeast(100L))
                }
                delays.add((idleRestUntilMs - nowMs).coerceAtLeast(100L))
            }
            if (!shouldConsiderReading(nowMs) &&
                settings.homebaseTriggersEnabled &&
                appCategory == AppCategory.BROWSER_OR_READER
            ) {
                val readDelay = (maxOf(appEnteredAtMs, lastTypingImpulseMs) + READING_IDLE_DELAY_MS) - nowMs
                if (readDelay > 0L) delays.add(readDelay)
            }
            if (settings.homebaseTriggersEnabled &&
                appCategory == AppCategory.MESSENGER &&
                !isKeyboardModeActive() &&
                (nowMs - lastMessengerWaitAtMs) >= MESSENGER_WAIT_INTERVAL_MS
            ) {
                val waitDelay = (maxOf(appEnteredAtMs, lastTypingImpulseMs, messengerKeyboardClosedAtMs) + MESSENGER_WAIT_IDLE_DELAY_MS) - nowMs
                if (waitDelay > 0L) delays.add(waitDelay)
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

        if (settings.homebaseTriggersEnabled &&
            (state == PetState.IDLE_CAMERA || state == PetState.SLEEPING)
        ) {
            val nightActive = director.isNightTimeActive(currentTimeSlot(), settings.nightModeEnabled)
            hydrationTracker.remainingUntilDueMs(
                nowMs = nowMs,
                isScreenOn = screenOn,
                isQuietDnd = isQuietMode,
                isNight = nightActive,
                isNapMode = isNapMode,
                isPaused = paused
            )?.let { delays.add(it) }
        }

        return delays.minOrNull()
    }

    fun activeOutfit(): PetOutfit = currentOutfit

    fun zoneBoundsX(): Pair<Float, Float> = minStatusBarZoneX() to maxStatusBarZoneX()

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

        // Priority 1: Password privacy hiding immediately
        if (isPasswordFocused) {
            activeReaction = null
            activeBehavior = null
            pendingArrivalBehavior = null
            waypoints.clear()
            cancelPortalTransition()
            tiltBall.stop()
            clearBallPortalState()
            zeroG.stop()
            invitation.cancel()
            latestZoneBall = null
            resetGaze()
            state = PetState.PASSWORD_HIDE
            return
        }

        // Keep strictly inside the upper status bar band at all times (Y floats only in Zero-G)
        currentX = clampZoneX(currentX)
        if (!zeroG.isActive) {
            currentY = statusBarAnchorY()
        }

        // Priority 2: Voluntary Nap mode on pixel pillow (ignores restless triggers until woken)
        if (isNapMode) {
            cancelPortalTransition()
            tiltBall.stop()
            clearBallPortalState()
            zeroG.stop()
            invitation.cancel()
            latestZoneBall = null
            resetGaze()
            currentY = statusBarAnchorY()
            if (waypoints.isNotEmpty()) {
                state = PetState.MOVING_TO_TARGET
                return
            }
            val (homeX, _, homeDir) = computeCameraHomebase()
            if (abs(currentX - homeX) > 6f) {
                scheduleSmoothPathTo(homeX, statusBarAnchorY(), homeDir)
                state = PetState.MOVING_TO_TARGET
                return
            }
            direction = homeDir
            state = PetState.NAP_SLEEPING
            return
        }

        val today = dateProvider()
        val currentSeason = SeasonAndHolidayResolver.resolveSeason(today)
        val currentHoliday = SeasonAndHolidayResolver.resolveHoliday(today)
        val timeSlot = currentTimeSlot()

        // Priority 3: Touch interaction (only when user explicitly enabled touch toggle)
        if (interactionKind != null && nowMs < interactionEndsAtMs && isTouchAllowedNow()) {
            state = PetState.CAMERA_INTERACTION
            return
        } else {
            interactionKind = null
        }

        // Priority 3b: Zero-G micro-gravity floating in upper status bar zone
        if (zeroG.isActive) {
            cancelPortalTransition()
            state = PetState.ZERO_G
            return
        }

        // Priority 4: Transient high-priority camera / Reunion / Action-Bar / S-Pen / Ritual / Invitation Cheer / Peekaboo reactions
        val reaction = activeReaction
        if (reaction != null && nowMs < reactionEndsAtMs) {
            cancelPortalTransition()
            if (reaction.zoneMotion == ZoneMotionMode.NEXT_TO_CAMERA &&
                abs(currentX - minStatusBarZoneX()) > 6f &&
                waypoints.isEmpty()
            ) {
                scheduleSmoothPathTo(minStatusBarZoneX(), statusBarAnchorY(), PetDirection.LEFT)
            }
            if (waypoints.isNotEmpty()) {
                state = PetState.MOVING_TO_TARGET
                return
            }
            state = reaction.targetState
            return
        } else {
            activeReaction = null
        }

        // Priority 5: Keyboard typing animations directly inside upper status-bar zone (zero descent!)
        if (isKeyboardModeActive()) {
            cancelPortalTransition()
            tiltBall.stop()
            clearBallPortalState()
            zeroG.stop()
            invitation.cancel()
            latestZoneBall = null
            waypoints.clear()
            pendingArrivalBehavior = null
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

        // Priority 5a: Interactive Tilt Ball Play inside status bar zone
        if (tiltBall.isActive) {
            cancelPortalTransition()
            invitation.cancel()
            state = PetState.TILT_BALL_PLAY
            return
        }

        // Priority 5b: Outfit Camera Portal Choreography
        if (portalPhase != OutfitPortalPhase.NONE) {
            if (portalPhase == OutfitPortalPhase.WALKING_TO_LENS) {
                if (waypoints.isNotEmpty()) {
                    state = PetState.MOVING_TO_TARGET
                    return
                }
                portalPhase = OutfitPortalPhase.ENTERING
                portalPhaseStartedMs = nowMs
            }
            if (portalPhase != OutfitPortalPhase.NONE) {
                state = PetState.PORTAL_EVENT
                return
            }
        }

        // Priority 5c: Gift Portal Prep beside camera
        if (giftPortalPrepEndsAtMs > nowMs) {
            state = PetState.DAILY_GIFT
            return
        }

        // Priority 5d: Spontaneous Non-Intrusive Companion Invitation (20s window)
        if (invitation.isActive) {
            if (waypoints.isNotEmpty()) {
                state = PetState.MOVING_TO_TARGET
                return
            }
            state = PetState.INVITATION_WAITING
            return
        }

        // Walk smoothly if moving toward a living-room spot or camera anchor
        if (waypoints.isNotEmpty()) {
            state = PetState.MOVING_TO_TARGET
            return
        }

        // Activate pending arrival behavior cleanly at destination
        pendingArrivalBehavior?.let { arriving ->
            pendingArrivalBehavior = null
            activeBehavior = arriving
            behaviorStartedMs = nowMs
            behaviorEndsAtMs = nowMs + pendingArrivalDurationMs
        }

        // Priority 5e: Active Phone Call Companion (Retro ringing phone or calm call notepad)
        if (settings.homebaseTriggersEnabled && callAudioState == CallAudioState.RINGING && !isNapMode) {
            val current = activeBehavior
            if (current == null || current.targetState != PetState.CALL_RINGING || nowMs >= behaviorEndsAtMs) {
                director.getBehaviorById("call_ringing_phone", nowMs, respectCooldown = false)?.let {
                    startAmbientBehavior(it, nowMs)
                }
            }
            state = PetState.CALL_RINGING
            return
        }
        if (settings.homebaseTriggersEnabled && callAudioState == CallAudioState.IN_CALL && !isNapMode) {
            val current = activeBehavior
            if (current == null || current.targetState != PetState.CALL_IN_PROGRESS || nowMs >= behaviorEndsAtMs) {
                director.getBehaviorById("call_in_progress_notes", nowMs, respectCooldown = false)?.let {
                    startAmbientBehavior(it, nowMs)
                }
            }
            state = PetState.CALL_IN_PROGRESS
            return
        }

        // Priority 6: Active Hardware Camera / Torch checks right beside camera cutout
        if (settings.homebaseTriggersEnabled && isFrontCameraActive) {
            if (!ensureAtCameraCutoutForState()) return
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
            if (!ensureAtCameraCutoutForState()) return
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

        // Priority 7: Continuous Social Video & Music & S-Pen & Battery Low & Reading inside status bar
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

        if (isSPenOut && settings.homebaseTriggersEnabled) {
            val current = activeBehavior
            if (current != null && current.targetState == PetState.SPEN_ACTIVE && nowMs < behaviorEndsAtMs) {
                state = PetState.SPEN_ACTIVE
                return
            }
            if (nowMs - lastSPenAmbientAtMs >= SPEN_AMBIENT_INTERVAL_MS) {
                director.pickSPenAmbient(
                    nowMs = nowMs,
                    timeSlot = timeSlot,
                    season = currentSeason,
                    holiday = currentHoliday,
                    quietMode = isQuietMode
                )?.let { sPenDef ->
                    lastSPenAmbientAtMs = nowMs
                    startAmbientBehavior(sPenDef, nowMs)
                    state = PetState.SPEN_ACTIVE
                    return
                }
            }
        }

        if (batteryPercent < 15 && !isBatteryCharging) {
            if (nowMs - lastBatteryWarnAtMs >= BATTERY_WARN_INTERVAL_MS && canRunHomebaseTrigger(nowMs)) {
                lastBatteryWarnAtMs = nowMs
                director.getBehaviorById("ritual_battery_low_warn", nowMs, respectCooldown = false)?.let { warn ->
                    startReaction(warn, nowMs)
                    state = warn.targetState
                    return
                }
            }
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

        // Priority 8: Active Living-Room / Micro / Seasonal / Holiday / Weather / Portal / Gift / Rare / App Context / Roommate
        val ongoing = activeBehavior
        if (ongoing != null &&
            (ongoing.targetState == PetState.MICRO_ACTIVITY ||
                ongoing.targetState == PetState.LIVING_ROOM_ACTIVITY ||
                ongoing.targetState == PetState.RARE_EVENT ||
                ongoing.targetState == PetState.PORTAL_EVENT ||
                ongoing.targetState == PetState.WEATHER_REACTION ||
                ongoing.targetState == PetState.DAILY_GIFT ||
                ongoing.targetState == PetState.SEASONAL_EVENT ||
                ongoing.targetState == PetState.APP_CONTEXT_REACT ||
                ongoing.targetState == PetState.LIGHT_PEEKABOO ||
                ongoing.targetState == PetState.GENTLE_ROCKING ||
                ongoing.targetState == PetState.CALL_RINGING ||
                ongoing.targetState == PetState.CALL_IN_PROGRESS ||
                ongoing.targetState == PetState.MORNING_SYNC ||
                ongoing.targetState == PetState.FAST_CHARGE_CHEER ||
                ongoing.targetState == PetState.CAMERA_SELFIE_POSE ||
                ongoing.targetState == PetState.THERMAL_REACTION ||
                ongoing.targetState == PetState.AFTERGLOW_TRANSITION ||
                ongoing.targetState == PetState.SCROLL_WOBBLE)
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

        // Priority 9a: Inactivity Glass Knock (after 2-3 min without typing/scroll/touch)
        if (settings.homebaseTriggersEnabled &&
            !miniVisitor.isActive &&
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

        // Priority 9b: Sleep & Late-Night Empathy (01:00 - 05:00 while screen stays ON)
        val quietDuration = (nowMs - quietAtCameraSinceMs).coerceAtLeast(0L)
        val afterInactivityKnock = knockedThisIdlePeriod && (nowMs - lastUserActivityAtMs) >= INACTIVITY_KNOCK_DELAY_MS
        if (!miniVisitor.isActive &&
            (afterInactivityKnock ||
                director.shouldEnterSleep(quietDuration, timeSlot, settings.nightModeEnabled, settings.activityLevel))
        ) {
            if (!ensureAtCameraCutoutForState()) return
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

        // Priority 9b-2: Periodic ambient reactions (Navigation Maps, Messenger waiting, Airplane paper plane, Daytime Fast-Charge cheer)
        if (nowMs >= idleRestUntilMs && canRunHomebaseTrigger(nowMs) && !miniVisitor.isActive) {
            val nightActive = director.isNightTimeActive(timeSlot, settings.nightModeEnabled)
            if (isFastCharging &&
                !isBedtimeChargeWindow() &&
                !nightActive &&
                !isQuietMode &&
                (nowMs - lastFastChargeAtMs) >= FAST_CHARGE_AMBIENT_INTERVAL_MS
            ) {
                val id = if (random.nextBoolean()) "charge_fast_dumbbells" else "charge_fast_hamster_wheel"
                director.getBehaviorById(id, nowMs, respectCooldown = true)?.let { chargeDef ->
                    lastFastChargeAtMs = nowMs
                    startAmbientBehavior(chargeDef, nowMs)
                    if (waypoints.isNotEmpty()) {
                        state = PetState.MOVING_TO_TARGET
                        return
                    }
                    state = chargeDef.targetState
                    return
                }
            }

            if (appCategory == AppCategory.NAVIGATION_MAPS &&
                (nowMs - lastMapsAmbientAtMs) >= MAPS_AMBIENT_INTERVAL_MS
            ) {
                director.pickTriggerVariant(
                    category = BehaviorCategory.APP_MAPS,
                    nowMs = nowMs,
                    timeSlot = timeSlot,
                    hasCameraCutout = screen.hasCameraCutout,
                    season = currentSeason,
                    holiday = currentHoliday,
                    quietMode = isQuietMode
                )?.let { mapsDef ->
                    lastMapsAmbientAtMs = nowMs
                    startAmbientBehavior(mapsDef, nowMs)
                    state = mapsDef.targetState
                    return
                }
            }

            if (appCategory == AppCategory.MESSENGER &&
                !isKeyboardModeActive() &&
                !isQuietMode &&
                (nowMs - maxOf(appEnteredAtMs, lastTypingImpulseMs, messengerKeyboardClosedAtMs)) >= MESSENGER_WAIT_IDLE_DELAY_MS &&
                (nowMs - lastMessengerWaitAtMs) >= MESSENGER_WAIT_INTERVAL_MS
            ) {
                director.getBehaviorById("app_messenger_wait_reply", nowMs, respectCooldown = true)?.let { waitDef ->
                    lastMessengerWaitAtMs = nowMs
                    startAmbientBehavior(waitDef, nowMs)
                    state = waitDef.targetState
                    return
                }
            }

            if (isAirplaneMode &&
                !isQuietMode &&
                (nowMs - lastAirplanePlaneAtMs) >= AIRPLANE_AMBIENT_INTERVAL_MS
            ) {
                director.getBehaviorById("airplane_paper_plane", nowMs, respectCooldown = true)?.let { planeDef ->
                    lastAirplanePlaneAtMs = nowMs
                    startAmbientBehavior(planeDef, nowMs)
                    state = planeDef.targetState
                    return
                }
            }
        }

        // Priority 9c: Daily Gift / Rare Mini-Visitor / Spontaneous Invitation / Next Living-Room & Ambient Activity
        if (nowMs >= idleRestUntilMs && settings.microAndRareEventsEnabled) {
            val nightActive = director.isNightTimeActive(timeSlot, settings.nightModeEnabled)

            // Occasional once-daily gift
            if (canRunHomebaseTrigger(nowMs) &&
                !nightActive &&
                !isQuietMode &&
                !miniVisitor.isActive &&
                nowMs >= nextGiftEligibleAtMs &&
                dailyEventTracker.canGiveGiftToday(today) &&
                random.nextDouble() < DAILY_GIFT_TRIGGER_CHANCE
            ) {
                if (triggerDailyGiftIfAvailable(nowMs, fromPortal = random.nextBoolean())) {
                    return
                }
            }

            // Very rare once-daily Chick/Kitten Mini-Visitor
            if (canRunHomebaseTrigger(nowMs) &&
                !nightActive &&
                !isQuietMode &&
                !miniVisitor.isActive &&
                nowMs >= nextVisitorEligibleAtMs &&
                dailyEventTracker.canSpawnVisitorToday(today) &&
                random.nextDouble() < MINI_VISITOR_TRIGGER_CHANCE
            ) {
                if (triggerMiniVisitorIfAvailable(nowMs)) {
                    idleRestUntilMs = nowMs + 3_000L
                    return
                }
            }

            // Spontaneous non-intrusive invitation every few hours
            if (canRunHomebaseTrigger(nowMs) &&
                !nightActive &&
                !isQuietMode &&
                !miniVisitor.isActive &&
                !tiltBall.isActive &&
                !zeroG.isActive &&
                invitation.canTriggerRandomly(nowMs)
            ) {
                invitation.start(nowMs)
                cancelPortalTransition()
                waypoints.clear()
                activeBehavior = null
                activeReaction = null
                state = PetState.INVITATION_WAITING
                return
            }

            idleStrollCounter++
            if (idleStrollCounter % 4 == 0 && hasHorizontalPatrolRoom()) {
                val targetX = pickRandomZoneX()
                if (abs(targetX - currentX) > 6f) {
                    idleRestUntilMs = nowMs + 2_500L
                    scheduleSmoothPathTo(
                        targetX,
                        statusBarAnchorY(),
                        if (targetX >= currentX) PetDirection.RIGHT else PetDirection.LEFT
                    )
                    if (waypoints.isNotEmpty()) {
                        state = PetState.MOVING_TO_TARGET
                        return
                    }
                }
            }

            val nextBehavior = director.pickNextCameraBehavior(
                nowMs = nowMs,
                timeSlot = timeSlot,
                hasCameraCutout = screen.hasCameraCutout,
                allowMicroAndRare = settings.microAndRareEventsEnabled,
                season = currentSeason,
                holiday = currentHoliday,
                quietMode = isQuietMode,
                weatherCondition = if (settings.liveWeatherEnabled) currentWeather else WeatherCondition.NEUTRAL,
                dayKey = today.year * 1000 + today.dayOfYear
            )
            if (nextBehavior != null) {
                startAmbientBehavior(nextBehavior, nowMs)
                if (waypoints.isNotEmpty()) {
                    state = PetState.MOVING_TO_TARGET
                    return
                }
                state = nextBehavior.targetState
                return
            }
        }

        state = PetState.IDLE_CAMERA
    }

    private fun startOutfitPortalTransition(oldOutfit: PetOutfit, nowMs: Long) {
        activeReaction = null
        activeBehavior = null
        pendingArrivalBehavior = null
        waypoints.clear()
        portalOldOutfit = oldOutfit
        quietAtCameraSinceMs = nowMs

        val minX = minStatusBarZoneX()
        if (abs(currentX - minX) > 6f) {
            portalPhase = OutfitPortalPhase.WALKING_TO_LENS
            portalPhaseStartedMs = nowMs
            scheduleSmoothPathTo(minX, statusBarAnchorY(), PetDirection.LEFT)
        } else {
            currentX = minX
            direction = PetDirection.LEFT
            portalPhase = OutfitPortalPhase.ENTERING
            portalPhaseStartedMs = nowMs
        }
    }

    private fun advancePortalTransition(nowMs: Long) {
        if (portalPhase == OutfitPortalPhase.NONE || portalPhase == OutfitPortalPhase.WALKING_TO_LENS) return
        val elapsed = (nowMs - portalPhaseStartedMs).coerceAtLeast(0L)
        when (portalPhase) {
            OutfitPortalPhase.ENTERING -> {
                val totalEnter = PortalBehavior.ENTER_HOP_MS +
                    PortalBehavior.ENTER_SHRINK_A_MS +
                    PortalBehavior.ENTER_SHRINK_B_MS +
                    PortalBehavior.ENTER_FLASH_MS
                if (elapsed >= totalEnter) {
                    portalPhase = OutfitPortalPhase.INSIDE
                    portalPhaseStartedMs = nowMs
                }
            }
            OutfitPortalPhase.INSIDE -> {
                if (elapsed >= PortalBehavior.INSIDE_WAIT_MS) {
                    portalPhase = OutfitPortalPhase.EXITING
                    portalPhaseStartedMs = nowMs
                }
            }
            OutfitPortalPhase.EXITING -> {
                val totalExit = PortalBehavior.EXIT_FLASH_MS +
                    PortalBehavior.EXIT_GROW_B_MS +
                    PortalBehavior.EXIT_GROW_A_MS
                if (elapsed >= totalExit) {
                    portalPhase = OutfitPortalPhase.CHEER
                    portalPhaseStartedMs = nowMs
                    direction = PetDirection.RIGHT
                }
            }
            OutfitPortalPhase.CHEER -> {
                if (elapsed >= PortalBehavior.CHEER_MS) {
                    portalPhase = OutfitPortalPhase.NONE
                    idleRestUntilMs = nowMs + 1_800L
                }
            }
            else -> Unit
        }
    }

    private fun cancelPortalTransition() {
        portalPhase = OutfitPortalPhase.NONE
        giftPortalPrepEndsAtMs = 0L
    }

    private fun canStartPortalTransition(): Boolean =
        initializedPosition &&
            !paused &&
            screenOn &&
            !isFullscreenHiddenNow() &&
            !isPasswordFocused &&
            !isNapMode &&
            !isKeyboardModeActive()

    private fun updateBlink(nowMs: Long) {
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

    private fun scheduleNextBlink(nowMs: Long) {
        nextBlinkAtMs = nowMs + BLINK_MIN_INTERVAL_MS + random.nextLong(BLINK_MAX_INTERVAL_MS - BLINK_MIN_INTERVAL_MS + 1L)
    }

    private fun currentBlinkPhase(nowMs: Long, emotion: PetEmotion): BlinkPhase {
        if (blinkStartedAtMs == 0L || emotion !in BLINKABLE_EMOTIONS) return BlinkPhase.NONE
        val elapsed = nowMs - blinkStartedAtMs
        return when {
            elapsed < 0L -> BlinkPhase.NONE
            elapsed < BLINK_HALF_MS -> BlinkPhase.HALF
            elapsed < BLINK_TOTAL_MS -> BlinkPhase.CLOSED
            else -> BlinkPhase.NONE
        }
    }

    fun triggerGaze(
        direction: EyeLookDirection,
        nowMs: Long = clockMs(),
        durationMs: Long = 1_150L
    ) {
        activeGaze = direction
        gazeEndsAtMs = nowMs + durationMs.coerceAtLeast(300L)
    }

    private fun updateGaze(nowMs: Long) {
        if (activeGaze != EyeLookDirection.CENTER && nowMs >= gazeEndsAtMs) {
            activeGaze = EyeLookDirection.CENTER
            gazeEndsAtMs = 0L
            scheduleNextIdleGaze(nowMs)
            return
        }
        if (state == PetState.IDLE_CAMERA &&
            activeGaze == EyeLookDirection.CENTER &&
            !isNapMode &&
            !isPasswordFocused
        ) {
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

    private fun scheduleNextIdleGaze(nowMs: Long) {
        nextIdleGazeAtMs = nowMs + GAZE_MIN_INTERVAL_MS + random.nextLong(GAZE_MAX_INTERVAL_MS - GAZE_MIN_INTERVAL_MS + 1L)
    }

    private fun resetGaze() {
        activeGaze = EyeLookDirection.CENTER
        gazeEndsAtMs = 0L
    }

    private fun resolveIdleGaze(nowMs: Long, nightActive: Boolean): EyeLookDirection {
        if (nightActive) return EyeLookDirection.CENTER
        if (settings.microAndRareEventsEnabled &&
            idleRestUntilMs > nowMs &&
            (idleRestUntilMs - nowMs) <= PRE_ACTION_GAZE_MS
        ) {
            return EyeLookDirection.UP
        }
        if (activeGaze != EyeLookDirection.CENTER && nowMs < gazeEndsAtMs) {
            return activeGaze
        }
        return EyeLookDirection.CENTER
    }

    private fun clearBallPortalState() {
        ballPortalSwallowed = false
        ballPortalFlashActive = false
        ballPortalConfusedActive = false
    }

    private fun startAfterglow(id: String, nowMs: Long) {
        director.getBehaviorById(id, nowMs, respectCooldown = false)?.let { def ->
            startReaction(def, nowMs)
        }
    }

    private fun scheduleDailyBudgets(nowMs: Long) {
        nextGiftEligibleAtMs = nowMs + 90_000L + random.nextLong(180_000L)
        nextVisitorEligibleAtMs = nowMs + 180_000L + random.nextLong(300_000L)
    }

    private fun isNightActiveBlocked(nightActive: Boolean): Boolean = nightActive

    private fun ensureAtCameraCutoutForState(): Boolean {
        val (homeX, homeY, homeDir) = computeCameraHomebase()
        if (abs(currentX - homeX) > 6f || abs(currentY - homeY) > 6f) {
            scheduleSmoothPathTo(homeX, homeY, homeDir)
            state = PetState.MOVING_TO_TARGET
            return false
        }
        direction = homeDir
        return true
    }

    private fun maybeTriggerAppContextReaction(category: AppCategory, nowMs: Long) {
        val behaviorCategory = when (category) {
            AppCategory.NAVIGATION_MAPS -> BehaviorCategory.APP_MAPS
            AppCategory.SYSTEM_SETTINGS -> BehaviorCategory.APP_SETTINGS
            AppCategory.SHOPPING_BANKING -> BehaviorCategory.APP_SHOPPING
            AppCategory.CALENDAR_CLOCK -> BehaviorCategory.APP_CLOCK
            AppCategory.FITNESS_GYM -> BehaviorCategory.APP_FITNESS
            AppCategory.CAMERA_APP -> BehaviorCategory.APP_CAMERA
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
        if (category == AppCategory.NAVIGATION_MAPS) {
            lastMapsAmbientAtMs = nowMs
        }
        startReaction(def, nowMs)
    }

    private fun refreshOutfitIfNeeded(forceNewDayOrSlot: Boolean, nowMs: Long) {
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
            if (!forceNewDayOrSlot && previous != currentOutfit && canStartPortalTransition()) {
                startOutfitPortalTransition(previous, nowMs)
            }
        }
    }

    private fun withActiveOutfit(
        appearance: PetAppearance,
        forceSuppress: Boolean = false
    ): PetAppearance {
        val hideOutfit = appearance.suppressOutfit || forceSuppress
        return appearance.copy(
            outfit = currentOutfit,
            suppressOutfit = hideOutfit,
            wearBluetoothHeadphones = isBluetoothAudioConnected &&
                !hideOutfit &&
                activeReaction?.id != "bt_headphones_remove"
        )
    }

    private fun recordUserActivity(nowMs: Long) {
        lastUserActivityAtMs = nowMs
        knockedThisIdlePeriod = false
    }

    private fun isLateNightWindow(): Boolean {
        val (hour, _) = timeOfDayProvider()
        return hour in 1..4
    }

    private fun isBedtimeChargeWindow(): Boolean {
        val (hour, minute) = timeOfDayProvider()
        val mins = hour * 60 + minute
        return mins >= (22 * 60 + 30) || mins < (5 * 60)
    }

    private fun startAmbientBehavior(def: BehaviorDefinition, nowMs: Long) {
        val durationMs = director.computeDurationMs(def, settings.activityLevel)
        waypoints.clear()
        pendingArrivalBehavior = null

        if (def.id == "portal_curiosity_pull") {
            val pool = PortalBehavior.RANDOM_MYSTERY_PROPS
            activeMysteryProp = pool[random.nextInt(pool.size)]
        }

        val needsCameraEdge = def.requiresCameraCutout ||
            def.zoneMotion == ZoneMotionMode.NEXT_TO_CAMERA
        if (needsCameraEdge && abs(currentX - minStatusBarZoneX()) > 6f) {
            pendingArrivalBehavior = def
            pendingArrivalDurationMs = durationMs
            scheduleSmoothPathTo(minStatusBarZoneX(), statusBarAnchorY(), PetDirection.LEFT)
            return
        }

        if (def.zoneMotion == ZoneMotionMode.CENTER_OF_ZONE && hasHorizontalPatrolRoom()) {
            val centerX = centerStatusBarZoneX()
            if (abs(currentX - centerX) > 6f) {
                pendingArrivalBehavior = def
                pendingArrivalDurationMs = durationMs
                val endDir = if (centerX >= currentX) PetDirection.RIGHT else PetDirection.LEFT
                scheduleSmoothPathTo(centerX, statusBarAnchorY(), endDir)
                return
            }
        }

        if (def.zoneMotion == ZoneMotionMode.RANDOM_SPOT_IN_ZONE && hasHorizontalPatrolRoom()) {
            val spotX = pickRandomZoneX()
            if (abs(currentX - spotX) > 6f) {
                pendingArrivalBehavior = def
                pendingArrivalDurationMs = durationMs
                val endDir = if (spotX >= currentX) PetDirection.RIGHT else PetDirection.LEFT
                scheduleSmoothPathTo(spotX, statusBarAnchorY(), endDir)
                return
            }
        }

        if (def.zoneMotion == ZoneMotionMode.PATROL_HORIZONTAL && hasHorizontalPatrolRoom()) {
            val minX = minStatusBarZoneX()
            val maxX = maxStatusBarZoneX()
            patrolRight = abs(currentX - minX) <= abs(currentX - maxX)
            direction = if (patrolRight) PetDirection.RIGHT else PetDirection.LEFT
        }

        activeBehavior = def
        behaviorStartedMs = nowMs
        behaviorEndsAtMs = nowMs + durationMs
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
        waypoints.clear()
        pendingArrivalBehavior = null
        transientEmote = PetEmote.NONE
        transientEmoteEndsAtMs = 0L
        activeReaction = def
        behaviorStartedMs = nowMs
        reactionEndsAtMs = nowMs + director.computeDurationMs(def, settings.activityLevel)
        if (def.zoneMotion == ZoneMotionMode.NEXT_TO_CAMERA && abs(currentX - minStatusBarZoneX()) > 6f) {
            scheduleSmoothPathTo(minStatusBarZoneX(), statusBarAnchorY(), PetDirection.LEFT)
        }
        if (resetQuietTimer) {
            quietAtCameraSinceMs = nowMs
        }
    }

    private fun updateKeyboardStamina(nowMs: Long) {
        if (!isKeyboardModeActive() || isPasswordFocused || isNapMode) {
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

    private fun advanceMovement(dtSec: Float, nowMs: Long) {
        if (dtSec <= 0f) return
        val (hour, minute) = timeOfDayProvider()
        val speedScale = BehaviorDirector.movementSpeedScale(hour, minute)

        if (waypoints.isNotEmpty()) {
            val wp = waypoints.first()
            val dx = wp.first - currentX
            val dy = wp.second - currentY
            val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
            val step = HORIZONTAL_SPEED_DP_SEC * speedScale * screen.density * dtSec

            if (abs(dx) > 1f) {
                direction = if (dx >= 0f) PetDirection.RIGHT else PetDirection.LEFT
            }

            if (dist <= step) {
                currentX = clampZoneX(wp.first)
                currentY = statusBarAnchorY()
                waypoints.removeFirst()
                if (waypoints.isEmpty()) {
                    postArrivalDirection?.let { direction = it }
                    pendingArrivalBehavior?.let { arriving ->
                        pendingArrivalBehavior = null
                        activeBehavior = arriving
                        behaviorStartedMs = nowMs
                        behaviorEndsAtMs = nowMs + pendingArrivalDurationMs
                    }
                }
            } else {
                currentX = clampZoneX(currentX + (dx / dist) * step)
                currentY = statusBarAnchorY()
            }
            return
        }

        val ongoing = activeBehavior
        if (state == PetState.LIVING_ROOM_ACTIVITY &&
            ongoing != null &&
            hasHorizontalPatrolRoom()
        ) {
            // Retrieve paper plane from near maxX near end of lr_paper_plane
            if (ongoing.id == "lr_paper_plane") {
                val elapsed = (nowMs - behaviorStartedMs).coerceAtLeast(0L)
                if (elapsed in 5_600L..7_500L) {
                    val targetX = maxStatusBarZoneX()
                    val dx = targetX - currentX
                    val step = HORIZONTAL_SPEED_DP_SEC * speedScale * screen.density * dtSec
                    if (abs(dx) > 2f) {
                        direction = if (dx >= 0f) PetDirection.RIGHT else PetDirection.LEFT
                        currentX = clampZoneX(currentX + if (dx > 0f) minOf(step, dx) else maxOf(-step, dx))
                        currentY = statusBarAnchorY()
                    }
                }
                return
            }

            if (ongoing.zoneMotion == ZoneMotionMode.PATROL_HORIZONTAL) {
                val elapsed = (nowMs - behaviorStartedMs).coerceAtLeast(0L)
                val totalSpan = (behaviorEndsAtMs - behaviorStartedMs).coerceAtLeast(1L)
                // Clumsy skateboard stops rolling for final 3.0s stumble + get-up (+ braking dust)
                if (ongoing.id == "lr_skateboard_clumsy" && elapsed >= (totalSpan - 3_000L)) {
                    if (lastBrakeDustBehaviorStartMs != behaviorStartedMs) {
                        lastBrakeDustBehaviorStartMs = behaviorStartedMs
                        val facingSign = if (direction == PetDirection.RIGHT) 1f else -1f
                        emitDustBurst(
                            centerX = currentX + petSizePx * 0.5f + facingSign * (4f * screen.density),
                            floorY = statusBarFloorY(),
                            count = 4,
                            dirSign = facingSign,
                            nowMs = nowMs
                        )
                    }
                    return
                }
                // Butterfly chase stops patrolling once butterfly lands on head at 4.0s
                if (ongoing.id == "lr_butterfly_chase" && elapsed >= 4_000L) {
                    return
                }

                val minX = minStatusBarZoneX()
                val maxX = maxStatusBarZoneX()
                val patrolStep = PATROL_SPEED_DP_SEC * speedScale * screen.density * dtSec
                if (patrolRight) {
                    val nextX = currentX + patrolStep
                    if (nextX >= maxX) {
                        currentX = maxX
                        patrolRight = false
                        direction = PetDirection.LEFT
                    } else {
                        currentX = nextX
                        direction = PetDirection.RIGHT
                    }
                } else {
                    val nextX = currentX - patrolStep
                    if (nextX <= minX) {
                        currentX = minX
                        patrolRight = true
                        direction = PetDirection.RIGHT
                    } else {
                        currentX = nextX
                        direction = PetDirection.LEFT
                    }
                }
                currentY = statusBarAnchorY()
            }
        }
    }

    private fun emitDustBurst(
        centerX: Float,
        floorY: Float,
        count: Int = 3,
        dirSign: Float = 0f,
        nowMs: Long = clockMs()
    ) {
        val density = screen.density.coerceAtLeast(1f)
        val clampedCount = count.coerceIn(1, 5)
        repeat(clampedCount) {
            if (dustPuffs.size >= 24) {
                dustPuffs.removeFirst()
            }
            val xOff = (random.nextFloat() - 0.5f) * 6f * density
            val yOff = -(1f + random.nextFloat() * 2.5f) * density
            val vx = (dirSign * 22f + (random.nextFloat() - 0.5f) * 30f) * density
            val vy = -(10f + random.nextFloat() * 14f) * density
            val sizeScale = 0.75f + random.nextFloat() * 0.5f
            val durationMs = 210L + random.nextLong(130L)
            dustPuffs.add(
                DustPuffEntry(
                    xPx = centerX + xOff,
                    yPx = floorY + yOff,
                    vxPx = vx,
                    vyPx = vy,
                    sizeScale = sizeScale,
                    createdAtMs = nowMs,
                    durationMs = durationMs
                )
            )
        }
    }

    private fun updateDustPuffs(nowMs: Long) {
        if (dustPuffs.isEmpty()) return
        dustPuffs.removeAll { (nowMs - it.createdAtMs) >= it.durationMs || it.createdAtMs > nowMs }
    }

    private fun currentDustOverlayList(nowMs: Long): List<ZoneDustPuff> {
        if (dustPuffs.isEmpty()) return emptyList()
        return dustPuffs.mapNotNull { puff ->
            val age = nowMs - puff.createdAtMs
            if (age < 0L || age >= puff.durationMs) return@mapNotNull null
            val sec = age / 1000f
            val progress = (age.toFloat() / puff.durationMs.toFloat()).coerceIn(0f, 1f)
            ZoneDustPuff(
                xPx = puff.xPx + puff.vxPx * sec,
                yPx = puff.yPx + puff.vyPx * sec,
                sizeScale = puff.sizeScale,
                progress = progress
            )
        }
    }

    private fun updateAirborneDustTransitions(nowMs: Long) {
        if (zeroG.isActive || state == PetState.ZERO_G) {
            wasGroundedForDust = false
            return
        }
        val activeDef = activeReaction ?: activeBehavior
        val isAirborneNow = if (waypoints.isNotEmpty() || state == PetState.MOVING_TO_TARGET || activeDef == null) {
            false
        } else {
            val frameApp = selectKeyframe(activeDef, (nowMs - behaviorStartedMs).coerceAtLeast(0L)).appearance
            frameApp.offsetYpx < 0 || frameApp.pose in JUMP_DUST_POSES
        }
        val floorY = statusBarFloorY()
        val centerX = currentX + petSizePx * 0.5f
        if (wasGroundedForDust && isAirborneNow) {
            emitDustBurst(centerX, floorY, count = 3, nowMs = nowMs)
        } else if (!wasGroundedForDust && !isAirborneNow) {
            emitDustBurst(centerX, floorY, count = 3, nowMs = nowMs)
        }
        wasGroundedForDust = !isAirborneNow
    }

    private fun maybeFulfillInvitation(matchingKinds: Set<InvitationKind>, nowMs: Long): Boolean {
        val fulfilled = invitation.tryFulfill(matchingKinds, nowMs) ?: return false
        cancelPortalTransition()
        isNapMode = false
        activeBehavior = null
        pendingArrivalBehavior = null
        waypoints.clear()
        val cheerDef = director.getBehaviorById("invite_fulfilled_cheer", nowMs, respectCooldown = false)
        if (cheerDef != null) {
            startReaction(cheerDef, nowMs)
        } else {
            triggerEmote(InvitationController.emoteFor(fulfilled), nowMs, 2_200L)
        }
        emitDustBurst(currentX + petSizePx * 0.5f, statusBarFloorY(), count = 4, nowMs = nowMs)
        return true
    }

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
        val cx = clampZoneX(targetX)
        val cy = statusBarAnchorY()
        finalDestinationX = cx
        finalDestinationY = cy
        postArrivalDirection = endDir
        waypoints.clear()
        waypoints.addLast(cx to cy)
    }

    private fun resolveEmote(
        def: BehaviorDefinition,
        frameAppearance: PetAppearance,
        elapsedMs: Long,
        transientOverride: PetEmote
    ): PetEmote {
        if (transientOverride != PetEmote.NONE) return transientOverride
        if (frameAppearance.emote != PetEmote.NONE) {
            val allowContinuous = def.category == BehaviorCategory.ACTION_BAR ||
                def.category == BehaviorCategory.SPEN ||
                def.category == BehaviorCategory.RITUAL ||
                def.category == BehaviorCategory.REUNION ||
                def.category == BehaviorCategory.DAILY_GIFT ||
                def.category == BehaviorCategory.PORTAL ||
                def.category == BehaviorCategory.LIGHT_REACTION ||
                def.category == BehaviorCategory.INVITATION ||
                def.category == BehaviorCategory.CALL_COMPANION ||
                def.category == BehaviorCategory.CLIPBOARD_COURIER ||
                def.category == BehaviorCategory.APP_CAMERA ||
                def.category == BehaviorCategory.APP_MESSENGER ||
                elapsedMs <= 4_500L
            return if (allowContinuous) frameAppearance.emote else PetEmote.NONE
        }
        if (def.defaultEmote != PetEmote.NONE && elapsedMs <= DEFAULT_EMOTE_MS) {
            return def.defaultEmote
        }
        return PetEmote.NONE
    }

    fun computeCameraHomebase(): Triple<Float, Float, PetDirection> =
        Triple(minStatusBarZoneX(), statusBarAnchorY(), PetDirection.LEFT)

    private fun buildInteractionAppearance(nowMs: Long): Pair<PetAppearance, PetDirection> {
        return when (interactionKind) {
            InteractionKind.PETTED -> PetAppearance(
                pose = PetPose.SHY_COVER,
                emotion = PetEmotion.BLUSH,
                prop = PetProp.HEART,
                emote = PetEmote.HEART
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
            !isPortraitVideoCornerActive() &&
            !isNapMode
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

    fun minStatusBarZoneX(): Float {
        val cutoutAnchor = if (screen.hasCameraCutout && screen.cameraCutoutRightPx > 0) {
            screen.cameraCutoutRightPx.toFloat() + (4f * screen.density)
        } else {
            minVisibleX()
        }
        return cutoutAnchor.coerceAtLeast(minVisibleX()).coerceAtMost(maxVisibleX())
    }

    fun maxStatusBarZoneX(): Float {
        val limit = settings.rightZoneLimitPercent.coerceIn(
            PetSettings.MIN_RIGHT_ZONE_LIMIT,
            PetSettings.MAX_RIGHT_ZONE_LIMIT
        )
        val statusIconSafeEdge = (screen.widthPx * limit) - petSizePx
        return statusIconSafeEdge
            .coerceAtLeast(minStatusBarZoneX())
            .coerceAtMost(maxVisibleX())
    }

    fun centerStatusBarZoneX(): Float =
        (minStatusBarZoneX() + maxStatusBarZoneX()) * 0.5f

    fun rightZoneBoundaryLineX(): Float =
        (maxStatusBarZoneX() + petSizePx).coerceAtMost(screen.widthPx.toFloat() - 2f * screen.density)

    fun statusBarFloorY(): Float = statusBarAnchorY() + petSizePx

    private fun statusBarAnchorY(): Float =
        if (screen.hasCameraCutout && screen.cameraCutoutBottomPx > 0) {
            clampY(screen.cameraCutoutBottomPx - petSizePx + 2f * screen.density)
        } else {
            clampY(screen.safeTopPx.toFloat().coerceAtLeast(minVisibleY()))
        }

    private fun hasHorizontalPatrolRoom(): Boolean =
        (maxStatusBarZoneX() - minStatusBarZoneX()) >= 4f * screen.density

    private fun pickRandomZoneX(): Float {
        val minX = minStatusBarZoneX()
        val maxX = maxStatusBarZoneX()
        val span = (maxX - minX).coerceAtLeast(0f)
        if (span < 4f) return minX
        return clampZoneX(minX + random.nextFloat() * span)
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

    private fun clampZoneX(x: Float): Float = x.coerceIn(minStatusBarZoneX(), maxStatusBarZoneX())
    private fun clampY(y: Float): Float = y.coerceIn(minVisibleY(), maxVisibleY())

    private fun currentTimeSlot(): TimeOfDaySlot {
        val (h, m) = timeOfDayProvider()
        return BehaviorDirector.timeSlotFor(h, m)
    }

    private fun dpToPx(dp: Int, density: Float): Int = (dp * density + 0.5f).toInt()

    companion object {
        const val KEYBOARD_EXHAUSTION_MS = 15_000L
        const val READING_IDLE_DELAY_MS = 8_500L
        const val INACTIVITY_KNOCK_DELAY_MS = 150_000L       // 2.5 minutes quiet screen
        const val LATE_NIGHT_EMPATHY_INTERVAL_MS = 55_000L   // gentle blink/yawn between 01:00-05:00
        const val APP_CONTEXT_RETRIGGER_COOLDOWN_MS = 35_000L
        const val BATTERY_WARN_INTERVAL_MS = 180_000L
        const val SPEN_AMBIENT_INTERVAL_MS = 22_000L
        const val DEFAULT_EMOTE_MS = 2_200L
        const val HORIZONTAL_SPEED_DP_SEC = 140f
        const val BALL_CHASE_SPEED_DP_SEC = 185f
        const val PATROL_SPEED_DP_SEC = 42f
        const val MAPS_AMBIENT_INTERVAL_MS = 75_000L
        const val FAST_CHARGE_AMBIENT_INTERVAL_MS = 120_000L
        const val AIRPLANE_AMBIENT_INTERVAL_MS = 55_000L
        const val GAZE_MIN_INTERVAL_MS = 4_500L
        const val GAZE_MAX_INTERVAL_MS = 8_500L
        const val PRE_ACTION_GAZE_MS = 650L
        const val MESSENGER_WAIT_IDLE_DELAY_MS = 10_000L
        const val MESSENGER_WAIT_INTERVAL_MS = 45_000L
        const val DUST_PUFF_DURATION_MS = 280L
        const val PROP_TRANSITION_MS = 180L

        const val BLINK_MIN_INTERVAL_MS = 3_000L
        const val BLINK_MAX_INTERVAL_MS = 5_000L
        const val BLINK_HALF_MS = 70L
        const val BLINK_TOTAL_MS = 170L

        const val DAILY_GIFT_TRIGGER_CHANCE = 0.22
        const val MINI_VISITOR_TRIGGER_CHANCE = 0.04

        private val PROP_TRANSITION_STATES = setOf(
            PetState.MICRO_ACTIVITY,
            PetState.LIVING_ROOM_ACTIVITY,
            PetState.WEATHER_REACTION,
            PetState.DAILY_GIFT,
            PetState.SEASONAL_EVENT,
            PetState.FAST_CHARGE_CHEER,
            PetState.THERMAL_REACTION
        )

        private val JUMP_DUST_POSES = setOf(
            PetPose.HOP_STRETCH,
            PetPose.JUMPING_JACK_B,
            PetPose.HANDSTAND,
            PetPose.PORTAL_SHRINK_A
        )

        private val BLINKABLE_EMOTIONS = setOf(
            PetEmotion.NEUTRAL,
            PetEmotion.ATTENTIVE,
            PetEmotion.COOL,
            PetEmotion.SHY_AWAY
        )

        private val SNACK_POOL = listOf(
            "act_ramen_slurp",
            "act_pizza_snack",
            "act_morning_coffee",
            "ab_snack_popsicle"
        )

        private val TRICK_IDS = listOf(
            "ab_trick_backflip",
            "ab_trick_handstand",
            "ab_trick_wizard"
        )
    }
}
