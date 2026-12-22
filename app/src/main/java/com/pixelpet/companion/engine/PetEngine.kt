package com.pixelpet.companion.engine

import com.pixelpet.companion.behaviors.ActionAndRitualBehaviors
import com.pixelpet.companion.behaviors.BalconyBehaviors
import com.pixelpet.companion.behaviors.VoiceChatBehaviors
import com.pixelpet.companion.behaviors.BehaviorDefinition
import com.pixelpet.companion.behaviors.BehaviorKeyframe
import com.pixelpet.companion.behaviors.InvitationController
import com.pixelpet.companion.behaviors.MiniVisitorController
import com.pixelpet.companion.behaviors.PortalBehavior
import com.pixelpet.companion.behaviors.RoomBehaviors
import com.pixelpet.companion.behaviors.RoutineBehaviors
import com.pixelpet.companion.behaviors.SeasonalBehaviors
import com.pixelpet.companion.behaviors.SmallWinBehaviors
import com.pixelpet.companion.behaviors.TiltBallController
import com.pixelpet.companion.behaviors.ZoneBehaviors
import com.pixelpet.companion.behaviors.ZeroGController
import com.pixelpet.companion.state.AppCategory
import com.pixelpet.companion.state.BalconyBreak
import com.pixelpet.companion.state.LedgeBounds
import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.triggers.DailyEventTracker
import com.pixelpet.companion.triggers.HydrationMovementTracker
import com.pixelpet.companion.triggers.LowBatteryNotice
import com.pixelpet.companion.triggers.LiveChipTracker
import com.pixelpet.companion.triggers.NotificationIconEstimator
import com.pixelpet.companion.triggers.SeasonAndHolidayResolver
import com.pixelpet.companion.triggers.TriggerEvent
import com.pixelpet.companion.triggers.TypingRhythmKind
import java.time.LocalDate
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure-Kotlin state machine & status-bar zone motion engine for the Pixel-Pet companion (v0.8.0).
 *
 * Guarantees:
 * - Companion lives permanently inside the upper status bar, in one of two zones beside the camera
 *   cutout (see [ZoneGeometry]): HOME left of the camera, LOOKOUT right of it up to
 *   [screenWidth * rightZoneEndPercent - petSize]. It never descends onto the keyboard and never
 *   overlaps status icons or the cutout; it changes sides only through the camera (portal crossing).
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
    private val tiltBall: TiltBallController = TiltBallController(random),
    /** Point 4 "Eigenes Zuhause": collected items, persisted by the service. */
    private val home: HomeKeeper = HomeKeeper(),
    /** Point 5 "Alltag lernen": usual wake-up / first app / "Handy weg" times, persisted by the service. */
    private val routine: DailyRoutine = DailyRoutine(),
    private val lowBattery: LowBatteryNotice = LowBatteryNotice()
) {
    /** Point 6 "Kleine Erfolge mitfeiern" (in memory only, wall-clock times). */
    private val wins = SmallWinTracker()
    /** Uptime of the last screen-on: right after it the unlock (not the idle loop) gets a pending win. */
    private var screenOnAtMs = 0L
    private var fireworks: FireworkShow? = null
    private var fireworksShownYear = 0
    /** Idea 10: the balcony right of the camera, only there while the pet is out. */
    private val balcony = BalconyStage()
    /** Came over just to look at the clock: no balcony for that. */
    private var clockVisit = false
    private var lastBalconyId: String? = null
    private val breakTimer = BreakTimer(random)
    /** On the way out for the break; it starts as soon as the pet stands on the balcony. */
    private var breakPending = false
    private var pigeon: PigeonVisit? = null
    private var nextPigeonAtMs = Long.MIN_VALUE / 2
    /** Midnight has come: the show waits until the pet stands on the balcony (0 = nothing planned). */
    private var fireworksPlannedAtMs = 0L
    /** Test runs: the scene in progress, and what the real music does meanwhile. */
    private var balconyTest: BalconyTestKind? = null
    private var balconyTestEndsAtMs = 0L
    private var musicReallyPlaying = false

    /** Until when an unlock is answered with the "already waiting" morning greeting (uptime ms). */
    private var routineMorningGreetingUntilMs = 0L

    private var settings = PetSettings()
    /** Bounds as Android reports them; [screen] has the user's camera calibration applied. */
    private var rawScreen = PetScreenBounds(widthPx = 1080, heightPx = 2400, density = 3f)
    private var screen = rawScreen
    private var petSizePx = 105

    // Two zones beside the camera: HOME (left) and LOOKOUT (right), see ZoneGeometry
    private var currentZone = PetZone.HOME
    private val notificationIcons = NotificationIconEstimator()
    private val liveChips = LiveChipTracker()
    private var liveChipShown = false
    /** The live chip just went away: walk home right away (even out of the lookout sit), the room is back. */
    private var liveChipReturnPending = false
    private var cachedIconCount = 0
    private val geometry = ZoneGeometry(
        screen = { screen },
        petSizePx = { petSizePx },
        settings = { settings },
        activeZone = { currentZone },
        notificationIconCount = { cachedIconCount }
    )
    private var lookoutPurpose = LookoutPurpose.NONE
    private var lookoutUntilMs = 0L
    private var zoneEnteredAtMs = 0L
    /** Last return home from the lookout (not app start): basis of the home dwell time. */
    private var cameHomeThroughCameraAtMs = Long.MIN_VALUE / 2

    // Point 7 rooms: the one room shown in the home zone and the room change through the room door.
    private var currentRoom = PetRoom.LIVING
    private var currentRoomReason = RoomPlanner.Reason.DEFAULT
    private var roomEnteredAtMs = Long.MIN_VALUE / 2
    private var roomInitialized = false
    private var lastRoomPlanAtMs = Long.MIN_VALUE / 2
    private var roomDoorTo: PetRoom? = null
    private var roomDoorReason = RoomPlanner.Reason.DEFAULT
    private var roomDoor: RoomDoorAnimator? = null
    private var screenOffAtMs = Long.MIN_VALUE / 2
    private var learnedRoomKey = Long.MIN_VALUE
    private var learnedRoomCache: LearnedRoutine? = null
    private var zoneCrossingTo: PetZone? = null
    /** Non-portal crossing (tunnel, door, under, jump): walking to the camera until [crossingAnimator] runs. */
    private var crossingPlan: ZoneCrossingPlan? = null
    private var crossingAnimator: ZoneCrossingAnimator? = null
    private var lastClockCheckHourKey = -1
    private var clockCheckPending = false
    private var lastIconPokeAtMs = Long.MIN_VALUE / 2
    private var nextCasualLookoutAtMs = 0L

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
    /** Dec. 2026: another app records from the microphone (voice message); the pet talks along. */
    private var micRecording = false
    private var voiceChatTurn = 0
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

    // Dec. 2026 „Möbel-Interaktionen“: what the pet switched / opened stays that way for a while.
    /** Floor lamp in the living room: 0 = off … 3 = bright. */
    private var lampLevel = 2
    /** > 0: the oven bakes until then (kitchen); afterwards the pet takes the food out. */
    private var ovenOnUntilMs = 0L
    /** > 0: the fridge stands open; when the time is up the pet goes back and closes it. */
    private var fridgeOpenUntilMs = 0L
    /** > 0: night light on since then (bedroom), [nightLightRed] = red instead of orange. */
    private var nightLightOnAtMs = 0L
    private var nightLightRed = false
    /** [behaviorStartedMs] of the activation whose switch moment was already applied. */
    private var interactionAppliedFor = -1L
    /** Tucked in: raised blanket over the pet (from [seated]), with the frame time it was computed. */
    /** Test run only: oven / fridge timers of 20 s instead of minutes. */
    private var shortInteractionTimers = false
    private var idleRestUntilMs = 0L
    private var quietAtCameraSinceMs = 0L
    private var idleStrollCounter = 0
    /** Audit 10: next calm stroll to the left end of the home zone. */
    private var nextLeftStrollAtMs = 0L
    /** The current walk is a stroll: slow steps instead of the usual pace. */
    private var calmWalk = false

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

    private val dust = DustPuffSystem(random)
    private var lastBrakeDustBehaviorStartMs = Long.MIN_VALUE / 2

    // 2-frame natural eye blink (every 3-5s) + subtle 0-FPS living gaze
    private val eyes = EyeController(random)

    // Transient speech bubble override (for Quick Actions, Nap, Outfit Cycle)
    private var transientEmote: PetEmote = PetEmote.NONE
    private var transientEmoteEndsAtMs = 0L

    // Attention, Battery warning, and Late-Night Empathy
    private var lastUserActivityAtMs = 0L
    private var knockedThisIdlePeriod = false
    /** Use without touching: video, music, reading, phone call. */
    private var lastPassiveUseAtMs = 0L
    /** Day naps (point 1): start of the running nap (0 = awake) and when the last one ended. */
    private var dayNapStartedAtMs = 0L
    private var lastDayNapEndedAtMs = 0L
    private var lastLateNightEmpathyMs = 0L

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
        rawScreen = bounds
        screen = ZoneCalibration.calibrate(bounds, settings)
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
            zoneEnteredAtMs = now
            lastClockCheckHourKey = currentHourKey()
            nextCasualLookoutAtMs = now + CASUAL_LOOKOUT_FIRST_DELAY_MS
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
        val wardrobeChanged = settings.wardrobeOutfit != newSettings.wardrobeOutfit ||
            settings.wardrobeHolidayOverride != newSettings.wardrobeHolidayOverride
        settings = newSettings
        screen = ZoneCalibration.calibrate(rawScreen, newSettings)
        if (wardrobeChanged) {
            applyWardrobeChange(clockMs())
        }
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
            stopAllPlay(visitorLeaves = true, forgetPlanned = true)
            dust.clear()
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
            notificationIcons.onAppOpened(packageName)
            cachedIconCount = notificationIcons.iconCount(now)
            appEnteredAtMs = now
            recordUserActivity(now)
            onRoutineAppOpened(packageName, now)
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
            stopAllPlay(visitorLeaves = true, forgetPlanned = true)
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
            stopAllPlay(visitorLeaves = true, forgetPlanned = true)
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
                onRoutineScreenPower(screenOn, now)
                if (screenOn) wins.onScreenOn(epochClockMs()) else wins.onScreenOff(epochClockMs())
                if (screenOn) {
                    if (now - screenOffAtMs >= ROOM_SNAP_AFTER_OFF_MS && roomsActive()) snapRoom(now)
                    screenOnAtMs = now
                    breakTimer.skipMissed(now)
                } else {
                    screenOffAtMs = now
                    breakPending = false
                    fireworksPlannedAtMs = 0L
                    endBalconyTest()
                    if (currentZone == PetZone.HOME && (lookoutPurpose == LookoutPurpose.BREAK || lookoutPurpose == LookoutPurpose.NEW_YEAR)) {
                        lookoutPurpose = LookoutPurpose.NONE
                    }
                }
                if (!screenOn) {
                    waypoints.clear()
                    pendingArrivalBehavior = null
                    activeReaction = null
                    interactionKind = null
                    stopAllPlay(visitorLeaves = true, forgetPlanned = true)
                    dust.clear()
                    callAudioState = CallAudioState.IDLE
                    eyes.cancelBlink()
                    resetGaze()
                } else {
                    lastFrameTickMs = now
                    quietAtCameraSinceMs = now
                    activeUsageSinceMs = now
                    returnHomeQuietlyAfterScreenOff()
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
                if (maybePlayRoutineMorningGreeting(now)) {
                    // The learned wake-up greeting replaces the generic unlock reaction.
                } else if (maybeCelebrate(wins.takeBreakWin(epochClockMs()) ?: wins.pollAlarmWin(epochClockMs()), now)) {
                    // Back after a break from long scrolling (or up without snoozing): a little happy jump instead.
                } else if (canRunHomebaseTrigger(now) && portalPhase == OutfitPortalPhase.NONE) {
                    pickAndStartReaction(BehaviorCategory.UNLOCK, now, isNotificationBurst = false)
                }
            }

            TriggerEvent.ReunionUnlock -> {
                recordUserActivity(now)
                refreshOutfitIfNeeded(forceNewDayOrSlot = false, nowMs = now)
                wins.takeBreakWin(epochClockMs()) // a long absence is celebrated by the reunion itself
                if (maybePlayRoutineMorningGreeting(now)) {
                    // Morning reunion at the usual time: "it was already waiting" instead of the plain joy.
                } else if (canRunHomebaseTrigger(now)) {
                    cancelPortalTransition()
                    director.getBehaviorById("reunion_joy", now, respectCooldown = false)?.let {
                        startReaction(it, now)
                    }
                }
            }

            is TriggerEvent.LiveChipNotification -> {
                liveChips.onChipNotification(event.packageName, event.kind, now)
            }

            is TriggerEvent.NotificationIconPosted -> {
                onNotificationIconPosted(event.packageName, now)
            }

            is TriggerEvent.NotificationArrived -> {
                // A fresh icon at home was already answered by walking over and poking it.
                if (endBreakForNotification(now)) {
                    evaluateState(now)
                } else if (canRunHomebaseTrigger(now) && now - lastIconPokeAtMs > ICON_POKE_REPLACES_REACTION_MS) {
                    pickAndStartReaction(
                        BehaviorCategory.NOTIFICATION,
                        now,
                        isNotificationBurst = event.isBurst
                    )
                }
            }

            is TriggerEvent.MusicPlaybackChanged -> {
                musicReallyPlaying = event.isPlaying
                if (balconyTest != BalconyTestKind.DODGE_MUSIC) applyMusic(event.isPlaying)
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
                lowBattery.onBatteryLevel(batteryPercent, isCharging = true)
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
                lowBattery.onBatteryLevel(event.percent, event.isCharging)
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

            TriggerEvent.LongScrollDetected -> {
                recordUserActivity(now)
                if (canRunHomebaseTrigger(now)) {
                    director.getBehaviorById("sys_scroll_along", now, respectCooldown = true)?.let {
                        startReaction(it, now)
                    }
                }
            }

            TriggerEvent.TypingImpulse -> {
                lastTypingImpulseMs = now
                typedDuringKeyboardSession = true
                recordUserActivity(now)
                if (lastStaminaSampleMs == 0L) lastStaminaSampleMs = now
                // „Du hast Vorrang“: it watches what you type.
                if (!isNapMode && !zeroG.isActive && !tiltBall.isActive) triggerGaze(EyeLookDirection.DOWN, now, 900L)
            }

            is TriggerEvent.MicRecordingChanged -> {
                micRecording = event.active
                if (event.active) {
                    recordUserActivity(now)
                    startVoiceChat(now)
                } else if (activeReaction?.id in VoiceChatBehaviors.IDS) {
                    // Recording over: back to whatever it was doing (an own activity continues where it was).
                    activeReaction = null
                    triggerEmote(PetEmote.HEART, now, 1_200L)
                }
            }

            TriggerEvent.ScrollActivity -> {
                recordUserActivity(now)
                wins.onScroll(epochClockMs())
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
                liveChips.inCall = event.state == CallAudioState.IN_CALL
                when (event.state) {
                    CallAudioState.RINGING -> {
                        if (canRunHomebaseTrigger(now) && !isNapMode) {
                            stopAllPlay()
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
                            stopAllPlay()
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

            TriggerEvent.AlarmAlertShown -> {
                wins.onAlarmShown(epochClockMs())
            }

            TriggerEvent.MorningAlarmDismissed -> {
                liveChips.onAlarmEnded()
                val (hour, minute) = timeOfDayProvider()
                val mins = hour * 60 + minute
                val inMorningWindow = mins in (5 * 60)..(10 * 60 + 30)
                wins.onAlarmDismissed(epochClockMs(), morning = inMorningWindow)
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
                    stopAllPlay()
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
                stopAllPlay(visitorLeaves = true, forgetPlanned = true)
                isNapMode = !isNapMode
                dayNapStartedAtMs = 0L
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
                stopAllPlay(forgetPlanned = true)
                isNapMode = false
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
                    quietMode = isQuietMode,
                    allow = ::roomAllows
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

            is PetQuickCommand.TestHome -> {
                val event = home.forceEvent(epochClockMs(), random, command.upgrade)
                if (event == null) {
                    triggerEmote(PetEmote.QUESTION, now, 1_500L)
                    return
                }
                if (currentZone != PetZone.HOME || !canStartPortalTransition() || zoneCrossingTo != null ||
                    !startHomeEvent(event, now)
                ) {
                    triggerEmote(PetEmote.STAR, now, 1_800L)
                    return
                }
                activeReaction = null
                evaluateState(now)
            }

            is PetQuickCommand.TestRoom -> {
                cancelPortalTransition()
                testRoomChange(command.room, now)
                evaluateState(now)
            }

            is PetQuickCommand.TestSeat -> {
                cancelPortalTransition()
                testSeat(command.behaviorId, now)
                evaluateState(now)
            }

            PetQuickCommand.TestLeftStroll -> {
                cancelPortalTransition()
                activeReaction = null
                if (!startLeftStroll(now)) triggerEmote(PetEmote.QUESTION, now, 1_500L)
                evaluateState(now)
            }

            is PetQuickCommand.TestRoutine -> {
                val id = if (command.evening) RoutineBehaviors.EVENING_YAWN else RoutineBehaviors.MORNING_WAITING
                if (!startRoutineBehavior(id, now)) triggerEmote(PetEmote.QUESTION, now, 1_500L)
                evaluateState(now)
            }

            is PetQuickCommand.TestSmallWin -> {
                if (!startRoutineBehavior(SmallWinBehaviors.idFor(command.win), now)) {
                    triggerEmote(PetEmote.QUESTION, now, 1_500L)
                }
                evaluateState(now)
            }

            PetQuickCommand.TestFireworks -> {
                if (isPasswordFocused || isFullscreenHiddenNow()) return
                cancelPortalTransition()
                activeReaction = null
                planFireworks(now)
                evaluateState(now)
            }

            is PetQuickCommand.TestBalcony -> {
                if (!startBalconyTest(command.kind, now)) triggerEmote(PetEmote.QUESTION, now, 1_500L)
                evaluateState(now)
            }

            is PetQuickCommand.TestZoneCrossing -> {
                if (!geometry.hasHomeZone() || !canStartPortalTransition() || zoneCrossingTo != null) {
                    triggerEmote(PetEmote.QUESTION, now, 1_500L)
                    return
                }
                stopAllPlay(visitorLeaves = true)
                activeReaction = null
                val target = if (currentZone == PetZone.HOME) PetZone.LOOKOUT else PetZone.HOME
                if (target == PetZone.LOOKOUT) {
                    lookoutPurpose = LookoutPurpose.CASUAL
                    lookoutUntilMs = now + DRAGGED_LOOKOUT_STAY_MS
                }
                startZoneCrossing(target, now, command.plan)
                state = crossingStartState()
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
                stopAllPlay(forgetPlanned = true)
                isNapMode = false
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

        if (fromPortal && screen.hasCameraCutout && kotlin.math.abs(currentX - cameraEdgeX()) <= 30f * screen.density) {
            giftPortalPrepEndsAtMs = nowMs + 700L
            currentX = cameraEdgeX()
            direction = towardCameraDirection()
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
            cameraMinX = cameraEdgeX(),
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
        val portalOnRight = geometry.cameraOnRight()
        latestZoneBall = tiltBall.update(
            nowMs = nowMs,
            dtSec = 0f,
            tiltGravityX = currentTiltGravityX,
            companionX = currentX,
            minZoneX = minX,
            maxZoneX = maxX,
            floorYPx = floorY,
            petSizePx = petSizePx,
            density = screen.density,
            portalOnRight = portalOnRight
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
        if (geometry.hasHomeZone() && zoneCrossingTo == null) {
            val petCenter = rawWindowX + petSizePx * 0.5f
            val cameraCenter = (screen.cameraCutoutLeftPx + screen.cameraCutoutRightPx) * 0.5f
            val draggedZone = if (petCenter < cameraCenter) PetZone.HOME else PetZone.LOOKOUT
            if (draggedZone != currentZone) {
                enterZone(draggedZone, clockMs())
                if (draggedZone == PetZone.LOOKOUT) {
                    lookoutPurpose = LookoutPurpose.CASUAL
                    lookoutUntilMs = clockMs() + DRAGGED_LOOKOUT_STAY_MS
                }
            }
        }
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
            maybeStartNewYearFireworks(nowMs)
            if (balconyTest != null && nowMs >= balconyTestEndsAtMs) endBalconyTest()
            evaluateState(nowMs)
        }
        updateBalcony(nowMs)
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
            density = screen.density,
            portalOnRight = geometry.cameraOnRight()
        )
        latestZoneBall = res.ball
        ballCheerActive = res.cheerActive
        ballPortalSwallowed = res.portalSwallowed
        ballPortalFlashActive = res.portalFlashActive
        ballPortalConfusedActive = res.portalConfusedActive
        if (res.portalJustEjected) {
            if (geometry.cameraOnRight()) {
                emitDustBurst(maxX + petSizePx * 0.65f, floorY, count = 4, dirSign = -1f, nowMs = nowMs)
            } else {
                emitDustBurst(minX + petSizePx * 0.35f, floorY, count = 4, dirSign = 1f, nowMs = nowMs)
            }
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
                direction = towardCameraDirection()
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
            density = screen.density,
            cameraOnRight = geometry.cameraOnRight()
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
        if (!settings.homebaseTriggersEnabled || !settings.hydrationReminderEnabled) return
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
        val snap = animatedForBalcony(animatedForFireworks(seated(buildSnapshot(nowMs))), nowMs)
        // A crossing frame carries its own camera clip (tunnel edges / hole), which already keeps the
        // pet off the hole; everything else is pushed beside the hole.
        if (snap.cameraClip != null) return snap
        val safeX = geometry.keepOffCameraHoleX(snap.xPx, snap.yPx)
        return if (safeX == snap.xPx) snap else snap.copy(xPx = safeX)
    }

    /** The fireworks also move while the pet itself rests or sleeps. */
    private fun animatedForFireworks(snap: PetRenderSnapshot): PetRenderSnapshot = when {
        snap.zoneOverlay.fireworks == null || snap.loopMode == LoopMode.MOVING_60_FPS -> snap
        else -> snap.copy(
            loopMode = LoopMode.STATIONARY_LOW_FPS,
            frameIntervalMs = minOf(snap.frameIntervalMs, FireworkShow.FRAME_MS)
        )
    }

    /** Once a year in the first minutes after midnight; hidden (password, full screen, open shade) it waits or lapses. */
    private fun maybeStartNewYearFireworks(nowMs: Long) {
        fireworks?.let { if (it.isOver(nowMs)) fireworks = null }
        maybeStartPlannedFireworks(nowMs)
        val today = dateProvider()
        if (today.year == fireworksShownYear) return
        val (hour, minute) = timeOfDayProvider()
        if (!SeasonAndHolidayResolver.isNewYearFireworksTime(today, hour, minute)) return
        if (isPasswordFocused || isFullscreenHiddenNow()) return
        fireworksShownYear = today.year
        planFireworks(nowMs)
    }

    /** Awake and with room for a balcony the pet goes out first; otherwise the show starts where it is. */
    private fun planFireworks(nowMs: Long) {
        val awake = !isNapMode && state != PetState.SLEEPING && state != PetState.NAP_SLEEPING
        if (!awake || !balconyFits() || !canRunHomebaseTrigger(nowMs) || callAudioState != CallAudioState.IDLE ||
            lookoutPurpose == LookoutPurpose.BATTERY
        ) {
            startFireworks(nowMs)
            return
        }
        fireworksPlannedAtMs = nowMs
        if (!mustStayRight()) {
            lookoutPurpose = LookoutPurpose.NEW_YEAR
            clockVisit = false
            clockCheckPending = false
            lookoutUntilMs = nowMs + FIREWORKS_WAIT_MS + FireworkShow.DURATION_MS
        }
    }

    private fun maybeStartPlannedFireworks(nowMs: Long) {
        if (fireworksPlannedAtMs == 0L || isPasswordFocused || isFullscreenHiddenNow()) return
        val outside = currentZone == PetZone.LOOKOUT && zoneCrossingTo == null && balcony.isOpen && !balcony.isMoving(nowMs)
        if (!outside && nowMs - fireworksPlannedAtMs < FIREWORKS_WAIT_MS) return
        fireworksPlannedAtMs = 0L
        if (lookoutPurpose == LookoutPurpose.NEW_YEAR) lookoutUntilMs = if (outside) nowMs + FireworkShow.DURATION_MS + 1_000L else nowMs
        startFireworks(nowMs)
    }

    /** Rockets in the zone the pet is in; it waves its sparkler unless it is busy with the user or naps on purpose. */
    private fun startFireworks(nowMs: Long) {
        fireworks = FireworkShow(
            startedAtMs = nowMs,
            leftPx = minStatusBarZoneX(),
            rightPx = maxStatusBarZoneX() + petSizePx,
            floorYPx = statusBarFloorY(),
            unitPx = roomUnit()
        )
        val busy = (activeReaction != null && nowMs < reactionEndsAtMs) || micRecording || zeroG.isActive || tiltBall.isActive ||
            callAudioState == CallAudioState.RINGING || callAudioState == CallAudioState.IN_CALL
        if (busy || !canRunHomebaseTrigger(nowMs)) return
        director.getBehaviorById(SeasonalBehaviors.NEW_YEAR_SPARKLER, nowMs, respectCooldown = false)?.let {
            startReaction(it, nowMs, resetQuietTimer = false)
        }
    }

    /** The balcony grows and sinks smoothly even while the pet stands still. */
    private fun animatedForBalcony(snap: PetRenderSnapshot, nowMs: Long): PetRenderSnapshot =
        when {
            !snap.visible || snap.loopMode == LoopMode.MOVING_60_FPS -> snap
            balcony.isMoving(nowMs) || pigeon?.isFlying(nowMs) == true ->
                snap.copy(loopMode = LoopMode.MOVING_60_FPS, frameIntervalMs = 16L)
            pigeon != null ->
                snap.copy(loopMode = LoopMode.STATIONARY_LOW_FPS, frameIntervalMs = minOf(snap.frameIntervalMs, 200L))
            else -> snap
        }

    /** Seat used by [snap] right now: a furniture behaviour at its seat, or sleeping in the bed. */
    private fun activeSeat(snap: PetRenderSnapshot): FurnitureSeat? {
        if (!snap.visible || roomDoorTo != null) return null
        if (waypoints.isNotEmpty() || pendingArrivalBehavior != null) return null
        val seat = when (snap.state) {
            PetState.SLEEPING, PetState.NAP_SLEEPING -> FurnitureSeats.SLEEP
            else -> FurnitureSeats.forBehavior(snap.activeBehaviorId) ?: return null
        }
        val x = seatStandX(seat) ?: return null
        return if (abs(snap.xPx - x) <= 6f) seat else null
    }

    /**
     * Dec. 2026 "Möbel benutzen": on a couch / bed / tub / stool / deckchair the pet is lifted as far as the status bar
     * allows and its lower part is hidden behind the furniture's front ([SeatClip]), so it sits *in* the furniture.
     */
    private fun seated(snap: PetRenderSnapshot): PetRenderSnapshot {
        val seat = activeSeat(snap) ?: return snap
        val placed = seatPlacement(seat) ?: return snap
        val floor = statusBarFloorY()
        val p = FurnitureSeats.place(seat, placed.unit, floor, snap.yPx - geometry.minVisibleY())
        val appearance = snap.appearance.let { a ->
            // The couch and the TV are the room's now: no armchair/TV prop, no pillow prop in the real bed.
            val strip = a.prop == PetProp.ARMCHAIR_TV_A || a.prop == PetProp.ARMCHAIR_TV_B || a.prop == PetProp.PIXEL_PILLOW
            if (strip) a.copy(prop = PetProp.NONE) else a
        }
        var hideBelow = p.hideBelowY
        var blanket: ZoneBlanket? = null
        if (seat.tucked) {
            // Pulled the blue blanket up to just below the eyes: hide the body under it, the overlay draws the blanket.
            val petUnit = petSizePx / 24f
            val tuckY = floor - p.liftPx - FurnitureSeats.TUCK_COVER_PET_PX * petUnit
            hideBelow = minOf(hideBelow ?: floor, tuckY)
            blanket = ZoneBlanket(placed.x + 14f * placed.unit, placed.x + 45f * placed.unit, tuckY)
        }
        return snap.copy(
            yPx = snap.yPx - p.liftPx,
            appearance = appearance,
            direction = when (seat.faceLeft) {
                true -> PetDirection.LEFT
                false -> PetDirection.RIGHT
                null -> snap.direction
            },
            shadowScale = 0f,
            // In the same frame: a sleeping pet is drawn once and then the loop stops.
            zoneOverlay = if (blanket == null) {
                snap.zoneOverlay
            } else {
                snap.zoneOverlay.copy(room = snap.zoneOverlay.room?.copy(blanket = blanket))
            },
            seatClip = hideBelow?.let { SeatClip(placed.x, placed.right, it) }
        )
    }

    private fun buildSnapshot(nowMs: Long): PetRenderSnapshot {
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
        if (state == PetState.ZONE_CROSSING) {
            crossingAnimator?.let { return buildCrossingSnapshot(it, nowMs, currentMood, baseZoneOverlay) }
            roomDoor?.let { return buildRoomDoorSnapshot(it, nowMs, currentMood, baseZoneOverlay) }
        }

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
                    outfitOutside()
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
                    activeBehaviorId = pendingArrivalBehavior?.id ?: when {
                        portalPhase != OutfitPortalPhase.WALKING_TO_LENS -> null
                        zoneCrossingTo != null -> "zone_crossing_walk"
                        else -> "portal_outfit_walk"
                    },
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
                zoneOverlay = if (roomsActive()) baseZoneOverlay else ZoneOverlaySnapshot()  // the bed stays visible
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
                            // At the lookout it leans tiredly against the real battery icon.
                            pose = if (isLeaningOnBatteryIcon()) PetPose.LEAN_CAMERA else PetPose.EXHAUSTED,
                            emotion = PetEmotion.SLEEPY,
                            prop = when {
                                nightActive -> PetProp.NIGHT_CAP
                                isLeaningOnBatteryIcon() -> PetProp.NONE
                                else -> PetProp.LOW_BATTERY_ICON
                            },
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
                        resolvedAppearance.offsetYpx < 0 || resolvedAppearance.pose in AIRBORNE_POSES -> 0.55f
                        else -> 1f
                    }

                    val isPatrolling = def.zoneMotion == ZoneMotionMode.PATROL_HORIZONTAL &&
                        hasHorizontalPatrolRoom()
                    val isZoneSmooth = def.id == "lr_paper_plane" ||
                        def.id == "airplane_paper_plane" ||
                        def.id == "lr_soap_bubbles" ||
                        def.id == RoomBehaviors.BATH_FOAM ||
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
        var dir = towardCameraDirection()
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
                dir = awayFromCameraDirection()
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
            activeBehaviorId = if (zoneCrossingTo != null) {
                "zone_crossing_${portalPhase.name.lowercase()}"
            } else {
                "portal_outfit_${portalPhase.name.lowercase()}"
            },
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
            // On the balcony it already rains.
            "weather_rain_umbrella_blue", "weather_rain_umbrella_red" ->
                if (balcony.isOpen && isRainingOutside()) ZoneWeatherEffect.NONE else ZoneWeatherEffect.RAIN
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

        val bubbles = if (def?.id == "lr_soap_bubbles" || def?.id == RoomBehaviors.BATH_FOAM) {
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
            // Only counts while it rains/snows …: a running counter redraws the whole overlay every 160 ms.
            weatherTick = if (weatherEffect != ZoneWeatherEffect.NONE) ((nowMs / 160L) % 10_000L).toInt() else 0,
            visitor = miniVisitor.buildOverlaySnapshot(nowMs, floorY),
            paperPlane = paperPlane,
            bubbles = bubbles,
            ladybug = ladybug,
            butterfly = butterfly,
            portalFlashAtCamera = portalFlash,
            dustPuffs = currentDustOverlayList(nowMs),
            ball = zoneBall,
            room = buildRoomSnapshot(nowMs),
            balcony = buildBalconySnapshot(nowMs),
            pigeon = pigeon?.frame(nowMs),
            fireworks = fireworks?.takeUnless { it.isOver(nowMs) }?.frame(nowMs)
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
        // New Year's Eve: even a sleeping pet's loop is awake at midnight.
        timeOfDayProvider().let { (h, m) -> SeasonAndHolidayResolver.newYearWakeDelayMs(dateProvider(), h, m) }?.let(delays::add)
        if (nowMs < transientEmoteEndsAtMs) {
            delays.add((transientEmoteEndsAtMs - nowMs).coerceAtLeast(60L))
        }

        if (state == PetState.NAP_SLEEPING || state == PetState.SLEEPING) {
            // Day naps end by themselves; at night this only looks whether the morning has come.
            val napEnd = if (dayNapStartedAtMs != 0L) dayNapStartedAtMs else nowMs
            delays.add((napEnd + BehaviorDirector.DAY_NAP_MAX_MS - nowMs).coerceAtLeast(100L))
        }
        if (state == PetState.NAP_SLEEPING) {
            return delays.minOrNull()
        }

        if (state == PetState.IDLE_CAMERA) {
            eyes.addWakeDelays(nowMs, delays)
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
            val sleepAtMs = if (currentTimeSlot() == TimeOfDaySlot.NIGHT) {
                quietAtCameraSinceMs + director.nightSleepThresholdMs(settings.nightModeEnabled, settings.activityLevel)
            } else {
                unusedSinceMs() + BehaviorDirector.DAY_SLEEP_AFTER_UNUSED_MS
            }
            val sleepDelay = sleepAtMs - nowMs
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
            settings.hydrationReminderEnabled &&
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

        // Two zones: wake to walk home after a lookout stay, for the full-hour clock check and
        // when an estimated notification icon expires (home gets roomier again).
        if (geometry.hasHomeZone() && (state == PetState.IDLE_CAMERA || state == PetState.BATTERY_LOW)) {
            if (currentZone == PetZone.LOOKOUT && lookoutUntilMs > nowMs) {
                delays.add((lookoutUntilMs - nowMs).coerceAtLeast(100L))
            }
            if (settings.homebaseTriggersEnabled) {
                val (_, minute) = timeOfDayProvider()
                delays.add(((60 - minute).coerceAtLeast(1) * 60_000L).coerceAtLeast(1_000L))
            }
            notificationIcons.nextExpiryInMs(nowMs)?.let { delays.add(it.coerceAtLeast(1_000L)) }
            if (settings.balconyBreak != BalconyBreak.OFF) breakTimer.waitMs(nowMs).takeIf { it > 0L }?.let(delays::add)
        }

        return delays.minOrNull()
    }

    fun activeOutfit(): PetOutfit = currentOutfit

    fun zoneBoundsX(): Pair<Float, Float> = minStatusBarZoneX() to maxStatusBarZoneX()

    private fun evaluateState(nowMs: Long) {
        if (!initializedPosition) return
        if (!screenOn || paused || isFullscreenHiddenNow()) {
            breakTimer.skipMissed(nowMs)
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
            stopAllPlay()
            resetGaze()
            state = PetState.PASSWORD_HIDE
            return
        }

        // Keep strictly inside the upper status bar band at all times (Y floats only in Zero-G)
        currentX = clampZoneX(currentX)
        if (!zeroG.isActive) {
            currentY = statusBarAnchorY()
        }

        if (isNapMode && dayNapIsOver(nowMs)) {
            isNapMode = false
            endDayNap(nowMs)
        }

        // Priority 2: Voluntary Nap mode on pixel pillow (ignores restless triggers until woken)
        if (isNapMode) {
            // A room door already on its way keeps running: the nap happens in the bedroom (Dec. 2026).
            stopAllPlay(keepRoomChange = roomsActive())
            resetGaze()
            currentY = statusBarAnchorY()
            if (waypoints.isNotEmpty()) {
                state = PetState.MOVING_TO_TARGET
                return
            }
            when (prepareBedSleep(nowMs)) {
                false -> return
                true -> {
                    state = PetState.NAP_SLEEPING
                    return
                }
                null -> Unit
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

        // Priority 3c: voice recording – it talks along for as long as the microphone is in use.
        if (micRecording && activeReaction?.id !in VoiceChatBehaviors.IDS) startVoiceChat(nowMs)

        // Priority 4: Transient high-priority camera / Reunion / Action-Bar / S-Pen / Ritual / Invitation Cheer / Peekaboo reactions
        val reaction = activeReaction
        if (reaction != null && nowMs < reactionEndsAtMs) {
            cancelPortalTransition()
            if (reaction.zoneMotion == ZoneMotionMode.NEXT_TO_CAMERA &&
                abs(currentX - cameraEdgeX()) > 6f &&
                waypoints.isEmpty()
            ) {
                scheduleSmoothPathTo(cameraEdgeX(), statusBarAnchorY(), towardCameraDirection())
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
            stopAllPlay()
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

        // Priority 5b-0: Side change with a crossing variant (tunnel, door, under, jump)
        if (crossingPlan != null && zoneCrossingTo != null) {
            if (crossingAnimator == null) {
                if (resumeWalkToCamera()) {
                    state = PetState.MOVING_TO_TARGET
                    return
                }
                startCrossingAnimator(nowMs)
            }
            crossingAnimator?.let { anim ->
                anim.takeDustCues(nowMs).forEach { cue ->
                    emitDustBurst(cue.centerX, cue.floorY, cue.count, cue.dirSign, nowMs)
                }
                if (anim.isDone(nowMs)) {
                    finishCrossing(nowMs)
                } else {
                    state = PetState.ZONE_CROSSING
                    return
                }
            }
        }

        // Priority 5b-1: Room change through the room door (point 7)
        if (runRoomChange(nowMs)) return

        // Priority 5b: Outfit Camera Portal Choreography
        if (portalPhase != OutfitPortalPhase.NONE) {
            if (portalPhase == OutfitPortalPhase.WALKING_TO_LENS) {
                if (resumeWalkToCamera()) {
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

        // Priority 5d-2: Two zones (home left / lookout right of the camera), side changes via the camera
        if (manageZones(nowMs)) return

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
            lastPassiveUseAtMs = nowMs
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
            lastPassiveUseAtMs = nowMs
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
            lastPassiveUseAtMs = nowMs
            val current = activeBehavior
            if (balcony.isOpen) {
                // Outside it leans, sits, drinks coffee and mostly sways along instead of only wearing headphones.
                val busy = current != null && nowMs < behaviorEndsAtMs &&
                    (current.category == BehaviorCategory.MUSIC || RoomActivities.of(current.id)?.room == PetRoom.BALCONY)
                if (!busy && maybeBalconyBreak(nowMs)) return
                val ownLife = isRainingOutside() || random.nextDouble() < BALCONY_LIFE_CHANCE
                if (busy || (ownLife && startBalconyActivity(nowMs))) {
                    state = if (waypoints.isNotEmpty()) PetState.MOVING_TO_TARGET else activeBehavior?.targetState ?: PetState.MUSIC_VIBING
                    return
                }
            }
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

        if (lowBattery.isDue() && canRunHomebaseTrigger(nowMs)) {
            lowBattery.markShown(nowMs)
            director.getBehaviorById("ritual_battery_low_warn", nowMs, respectCooldown = false)?.let { warn ->
                startReaction(warn, nowMs)
                state = warn.targetState
                return
            }
        }
        if (lowBattery.isLeaning(nowMs)) {
            if (currentZone == PetZone.LOOKOUT && geometry.hasHomeZone()) {
                val leanX = geometry.farEdgeX()
                if (abs(currentX - leanX) > 6f) {
                    scheduleSmoothPathTo(leanX, statusBarAnchorY(), PetDirection.RIGHT)
                    state = PetState.MOVING_TO_TARGET
                    return
                }
                direction = PetDirection.RIGHT
            }
            state = PetState.BATTERY_LOW
            return
        }

        if (shouldConsiderReading(nowMs)) {
            quietAtCameraSinceMs = nowMs
            lastPassiveUseAtMs = nowMs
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
                // The break is over: back inside.
                if (lookoutPurpose == LookoutPurpose.BREAK) lookoutUntilMs = minOf(lookoutUntilMs, nowMs + BREAK_LINGER_MS)
                idleRestUntilMs = nowMs + if (balcony.isOpen) {
                    BALCONY_REST_MIN_MS + random.nextLong(BALCONY_REST_EXTRA_MS)
                } else {
                    director.idleRestDurationMs(settings.activityLevel, timeSlot, settings.nightModeEnabled, isQuietMode)
                }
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

        // Priority 9a-2: small win (point 6) – up without snoozing; may wake the pet for a short happy jump.
        if (!miniVisitor.isActive &&
            nowMs - screenOnAtMs >= WIN_UNLOCK_GRACE_MS &&
            maybeCelebrate(wins.pollAlarmWin(epochClockMs()), nowMs)
        ) {
            return
        }

        // Priority 9b: Sleep & Late-Night Empathy (01:00 - 05:00 while screen stays ON)
        val quietDuration = (nowMs - quietAtCameraSinceMs).coerceAtLeast(0L)
        val afterInactivityKnock = timeSlot == TimeOfDaySlot.NIGHT &&
            knockedThisIdlePeriod &&
            (nowMs - lastUserActivityAtMs) >= INACTIVITY_KNOCK_DELAY_MS
        val sleepDue = afterInactivityKnock || director.shouldEnterSleep(
            quietDurationAtCameraMs = quietDuration,
            unusedDurationMs = nowMs - unusedSinceMs(),
            timeSlot = timeSlot,
            nightModeEnabled = settings.nightModeEnabled,
            activityLevel = settings.activityLevel
        )
        if (!sleepDue) dayNapStartedAtMs = 0L
        if (!miniVisitor.isActive && sleepDue) {
            if (dayNapIsOver(nowMs)) {
                endDayNap(nowMs)
                activeReaction?.let { state = it.targetState }
                return
            }
            // Dec. 2026: with rooms the pet always sleeps in its bed (bedroom first), else at the camera as before.
            val inBed = prepareBedSleep(nowMs)
            if (inBed == false) return
            if (inBed == null && !ensureAtCameraCutoutForState()) return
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
            breakTimer.skipMissed(nowMs)
            state = PetState.SLEEPING
            return
        }

        // Priority 9b-2: Periodic ambient reactions (Navigation Maps, Messenger waiting, Airplane paper plane, Daytime Fast-Charge cheer)
        if (nowMs >= idleRestUntilMs && canRunHomebaseTrigger(nowMs) && !miniVisitor.isActive) {
            if (maybeRoutineEveningYawn(nowMs)) return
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
        if ((nowMs >= idleRestUntilMs || (fireworks != null && balcony.isOpen)) && settings.microAndRareEventsEnabled) {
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

            if (maybeBalconyBreak(nowMs)) return
            if (balcony.isOpen && (fireworks != null || isRainingOutside() || random.nextDouble() < BALCONY_LIFE_CHANCE) && startBalconyActivity(nowMs)) return
            if (maybeRoomChore(nowMs)) return
            if (maybeChangeRoom(nowMs)) return
            if (maybeRunHomeCheck(nowMs, nightActive)) return
            if (maybeStartCasualLookout(nowMs, nightActive)) return

            if (maybeStrollLeft(nowMs)) return

            idleStrollCounter++
            if (idleStrollCounter % 4 == 0 && hasHorizontalPatrolRoom()) {
                val targetX = pickRandomZoneX()
                if (abs(targetX - currentX) > 6f) {
                    idleRestUntilMs = nowMs + calmWalkMs(targetX) + 2_000L
                    scheduleSmoothPathTo(
                        targetX,
                        statusBarAnchorY(),
                        if (targetX >= currentX) PetDirection.RIGHT else PetDirection.LEFT,
                        calm = true
                    )
                    if (waypoints.isNotEmpty()) {
                        state = PetState.MOVING_TO_TARGET
                        return
                    }
                }
            }

            // „Du hast Vorrang“ (Dec. 2026): while you are busy on the phone it mostly sits and watches instead of
            // starting something new; its own life goes on in the calmer moments.
            val watchingUser = nowMs - lastUserActivityAtMs < WATCH_USER_MS && random.nextDouble() < WATCH_INSTEAD_CHANCE
            if (watchingUser) idleRestUntilMs = nowMs + WATCH_RECHECK_MS
            val nextBehavior = if (watchingUser) null else director.pickNextCameraBehavior(
                nowMs = nowMs,
                timeSlot = timeSlot,
                hasCameraCutout = screen.hasCameraCutout,
                allowMicroAndRare = settings.microAndRareEventsEnabled,
                season = currentSeason,
                holiday = currentHoliday,
                quietMode = isQuietMode,
                weatherCondition = if (settings.liveWeatherEnabled) currentWeather else WeatherCondition.NEUTRAL,
                dayKey = today.year * 1000 + today.dayOfYear,
                allow = ::roomAllows,
                weightOf = BehaviorRooms::weightScale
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

        val edgeX = cameraEdgeX()
        if (abs(currentX - edgeX) > 6f) {
            portalPhase = OutfitPortalPhase.WALKING_TO_LENS
            portalPhaseStartedMs = nowMs
            scheduleSmoothPathTo(edgeX, statusBarAnchorY(), towardCameraDirection())
        } else {
            currentX = edgeX
            direction = towardCameraDirection()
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
                    // Zone crossing: inside the camera the pet changes sides.
                    zoneCrossingTo?.let { target ->
                        enterZone(target, nowMs)
                        currentX = cameraEdgeX()
                        currentY = statusBarAnchorY()
                        direction = towardCameraDirection()
                    }
                }
            }
            OutfitPortalPhase.INSIDE -> {
                val insideMs = if (zoneCrossingTo != null) ZONE_CROSSING_INSIDE_MS else PortalBehavior.INSIDE_WAIT_MS
                if (elapsed >= insideMs) {
                    portalPhase = OutfitPortalPhase.EXITING
                    portalPhaseStartedMs = nowMs
                }
            }
            OutfitPortalPhase.EXITING -> {
                val totalExit = PortalBehavior.EXIT_FLASH_MS +
                    PortalBehavior.EXIT_GROW_B_MS +
                    PortalBehavior.EXIT_GROW_A_MS
                if (elapsed >= totalExit) {
                    if (zoneCrossingTo != null) {
                        zoneCrossingTo = null
                        portalPhase = OutfitPortalPhase.NONE
                        direction = awayFromCameraDirection()
                        idleRestUntilMs = nowMs + 1_200L
                        onArrivedInZone(nowMs)
                    } else {
                        portalPhase = OutfitPortalPhase.CHEER
                        portalPhaseStartedMs = nowMs
                        direction = awayFromCameraDirection()
                    }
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

    private fun cancelPortalTransition(keepRoomChange: Boolean = false) {
        settleCrossing()
        portalPhase = OutfitPortalPhase.NONE
        giftPortalPrepEndsAtMs = 0L
        zoneCrossingTo = null
        crossingPlan = null
        crossingAnimator = null
        if (!keepRoomChange) abortRoomChange()
    }

    /**
     * The one clean-up for everything playful: side, room and outfit changes, tilt ball, zero-G and invitations end.
     * What differs between the callers stays with them (gaze, dust, walking) or is a parameter:
     * [visitorLeaves] = the mini visitor goes too; otherwise it may stay (calls, morning alarm, skip …).
     * [forgetPlanned] = also drops a ball game that waits for the invitation cheer and the last ball / zero-G look;
     * a call or the alarm only interrupts, so the promised game may still start afterwards.
     * [keepRoomChange] = a room door on its way keeps running (nap in the bedroom).
     */
    private fun stopAllPlay(
        visitorLeaves: Boolean = false,
        forgetPlanned: Boolean = false,
        keepRoomChange: Boolean = false
    ) {
        cancelPortalTransition(keepRoomChange)
        if (visitorLeaves) miniVisitor.abort()
        tiltBall.stop()
        clearBallPortalState()
        zeroG.stop()
        invitation.cancel()
        latestZoneBall = null
        if (forgetPlanned) {
            pendingBallStartAfterCheer = false
            ballSprintingNow = false
            ballCheerActive = false
            zeroGRotationDeg = 0f
            zeroGShadowScale = 1f
        }
    }

    /**
     * A side change is interrupted (keyboard, reaction, display off …): the pet stays where it is on screen right
     * now, on the side its body is on, instead of jumping back to where the animation began.
     */
    private fun settleCrossing() {
        val anim = crossingAnimator ?: return
        val f = anim.frame(clockMs())
        val bodyX = f.glowEyes?.xPx ?: (f.x + petSizePx * 0.5f)
        val holeCenter = (screen.cameraCutoutLeftPx + screen.cameraCutoutRightPx) * 0.5f
        val side = if (bodyX < holeCenter) PetZone.HOME else PetZone.LOOKOUT
        if (side != currentZone) enterZone(side, clockMs())
        currentX = clampZoneX(f.x)
        currentY = statusBarAnchorY()
        direction = f.direction
        crossingAnimator = null
        crossingPlan = null
        zoneCrossingTo = null
    }

    /** A reaction takes over: a side or room change that is already animating ends where the pet is. */
    private fun settleForReaction() {
        settleCrossing()
        if (roomDoor != null) abortRoomChange()
        if (zoneCrossingTo != null && portalPhase != OutfitPortalPhase.NONE &&
            portalPhase != OutfitPortalPhase.WALKING_TO_LENS
        ) {
            // Old camera portal: the side was already taken over inside the camera.
            zoneCrossingTo = null
            portalPhase = OutfitPortalPhase.NONE
        }
    }

    /** The walk to the camera was interrupted: true while it still has to be finished before the animation starts. */
    private fun resumeWalkToCamera(): Boolean {
        if (waypoints.isEmpty() && abs(currentX - cameraEdgeX()) > 6f) {
            scheduleSmoothPathTo(cameraEdgeX(), statusBarAnchorY(), towardCameraDirection())
        }
        return waypoints.isNotEmpty()
    }

    private fun canStartPortalTransition(): Boolean =
        initializedPosition &&
            !paused &&
            screenOn &&
            !isFullscreenHiddenNow() &&
            !isPasswordFocused &&
            !isNapMode &&
            !isKeyboardModeActive()

    // ---------------------------------------------------------------- eyes (see EyeController)

    private fun updateBlink(nowMs: Long) = eyes.updateBlink(nowMs)

    private fun scheduleNextBlink(nowMs: Long) = eyes.scheduleNextBlink(nowMs)

    private fun currentBlinkPhase(nowMs: Long, emotion: PetEmotion): BlinkPhase =
        eyes.currentBlinkPhase(nowMs, emotion)

    fun triggerGaze(
        direction: EyeLookDirection,
        nowMs: Long = clockMs(),
        durationMs: Long = 1_150L
    ) = eyes.triggerGaze(direction, nowMs, durationMs)

    private fun updateGaze(nowMs: Long) = eyes.updateGaze(
        nowMs,
        idleGazeAllowed = state == PetState.IDLE_CAMERA && !isNapMode && !isPasswordFocused
    )

    private fun scheduleNextIdleGaze(nowMs: Long) = eyes.scheduleNextIdleGaze(nowMs)

    private fun resetGaze() = eyes.resetGaze()

    private fun resolveIdleGaze(nowMs: Long, nightActive: Boolean): EyeLookDirection =
        eyes.resolveIdleGaze(
            nowMs,
            nightActive,
            lookUpBeforeAction = settings.microAndRareEventsEnabled &&
                idleRestUntilMs > nowMs &&
                (idleRestUntilMs - nowMs) <= PRE_ACTION_GAZE_MS
        )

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
            AppCategory.GAMES -> BehaviorCategory.APP_GAMES
            AppCategory.WORK_PRODUCTIVITY -> BehaviorCategory.APP_WORK
            AppCategory.PHOTOS_GALLERY -> BehaviorCategory.APP_GALLERY
            AppCategory.FOOD_DELIVERY -> BehaviorCategory.APP_FOOD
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
            currentOutfit = SeasonAndHolidayResolver.resolveWardrobeOutfit(
                wardrobeOutfit = settings.wardrobeOutfit,
                holidayOverride = settings.wardrobeHolidayOverride,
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

    /**
     * The user changed the wardrobe in the settings: re-resolve the outfit for the current slot
     * right away and show the change with the camera portal when the pet is free to walk there.
     */
    private fun applyWardrobeChange(nowMs: Long) {
        if (outfitDate == null) return // not initialized yet; the first refresh picks it up
        val (hour, _) = timeOfDayProvider()
        val slot = if (hour < 14) 0 else 1
        val previous = currentOutfit
        currentOutfit = SeasonAndHolidayResolver.resolveWardrobeOutfit(
            wardrobeOutfit = settings.wardrobeOutfit,
            holidayOverride = settings.wardrobeHolidayOverride,
            date = dateProvider(),
            slotIndex = slot,
            previousOutfit = previous,
            random = random
        )
        outfitDate = dateProvider()
        outfitSlotIndex = slot
        if (initializedPosition && previous != currentOutfit && canStartPortalTransition()) {
            startOutfitPortalTransition(previous, nowMs)
        }
    }

    /** Snow on the balcony: not without something warm on the head. */
    private fun outfitOutside(): PetOutfit {
        val cold = balcony.isOpen && settings.liveWeatherEnabled && currentWeather == WeatherCondition.SNOW
        return if (cold && currentOutfit !in WARM_OUTFITS) PetOutfit.BEANIE else currentOutfit
    }

    private fun withActiveOutfit(
        appearance: PetAppearance,
        forceSuppress: Boolean = false
    ): PetAppearance {
        val hideOutfit = appearance.suppressOutfit || forceSuppress
        return appearance.copy(
            outfit = outfitOutside(),
            suppressOutfit = hideOutfit,
            wearBluetoothHeadphones = isBluetoothAudioConnected &&
                !hideOutfit &&
                activeReaction?.id != "bt_headphones_remove"
        )
    }

    /** Since when nobody has used the phone; waking from a day nap starts a new waiting time as well. */
    private fun unusedSinceMs(): Long = maxOf(lastUserActivityAtMs, lastPassiveUseAtMs, lastDayNapEndedAtMs)

    /** Starts the nap timer on the first call by day; true once the nap has lasted long enough. Never at night. */
    private fun dayNapIsOver(nowMs: Long): Boolean {
        if (currentTimeSlot() == TimeOfDaySlot.NIGHT) {
            dayNapStartedAtMs = 0L
            return false
        }
        if (dayNapStartedAtMs == 0L) dayNapStartedAtMs = nowMs
        return nowMs - dayNapStartedAtMs >= BehaviorDirector.DAY_NAP_MAX_MS
    }

    private fun endDayNap(nowMs: Long) {
        dayNapStartedAtMs = 0L
        lastDayNapEndedAtMs = nowMs
        quietAtCameraSinceMs = nowMs
        startAfterglow("afterglow_nap_wake_stretch", nowMs)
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

        // Dec. 2026: sitting / lying behaviours go to their seat on the furniture.
        FurnitureSeats.forBehavior(def.id)?.let { seat -> seatStandX(seat)?.let { seat to it } }?.let { (seat, spotX) ->
            val dir = when (seat.faceLeft) {
                true -> PetDirection.LEFT
                false -> PetDirection.RIGHT
                null -> if (spotX < currentX) PetDirection.LEFT else PetDirection.RIGHT
            }
            startBehaviorAt(def, spotX, dir, nowMs)
            return
        }
        // Point 7: room activities happen at their piece of furniture.
        val beside = RoomActivities.of(def.id)?.beside == true
        furnitureFor(def.id)?.let { furnitureStandX(it, beside) }?.let { spotX ->
            val faceLeft = spotX < currentX || beside
            startBehaviorAt(def, spotX, if (faceLeft) PetDirection.LEFT else PetDirection.RIGHT, nowMs)
            return
        }

        val needsCameraEdge = def.requiresCameraCutout ||
            def.zoneMotion == ZoneMotionMode.NEXT_TO_CAMERA
        if (needsCameraEdge && abs(currentX - cameraEdgeX()) > 6f) {
            pendingArrivalBehavior = def
            pendingArrivalDurationMs = durationMs
            scheduleSmoothPathTo(cameraEdgeX(), statusBarAnchorY(), towardCameraDirection())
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

    /**
     * Dec. 2026 „Du hast Vorrang“: the user records a voice message → the pet interrupts its own activity and talks
     * along (not during a phone call, in the camera app, while hidden or napping). Variants take turns.
     */
    private fun startVoiceChat(nowMs: Long) {
        if (!micRecording || paused || !screenOn || isFullscreenHiddenNow() || isPasswordFocused || isNapMode) return
        if (callAudioState != CallAudioState.IDLE || appCategory == AppCategory.CAMERA_APP) return
        if (state == PetState.ZONE_CROSSING || roomDoorTo != null) return
        val ids = listOf(VoiceChatBehaviors.TALK_ALONG, VoiceChatBehaviors.LISTEN_NOD, VoiceChatBehaviors.TALK_ALONG, VoiceChatBehaviors.TINY_MIC)
        val id = ids[voiceChatTurn % ids.size]
        voiceChatTurn++
        val def = director.getBehaviorById(id, nowMs, respectCooldown = false) ?: return
        // Only the games end here, not stopAllPlay(): startReaction settles a side or room change itself.
        tiltBall.stop()
        zeroG.stop()
        invitation.cancel()
        startReaction(def, nowMs)
        triggerGaze(EyeLookDirection.DOWN, nowMs, 1_200L)
    }

    private fun startReaction(
        def: BehaviorDefinition,
        nowMs: Long,
        resetQuietTimer: Boolean = true
    ) {
        settleForReaction()
        waypoints.clear()
        pendingArrivalBehavior = null
        transientEmote = PetEmote.NONE
        transientEmoteEndsAtMs = 0L
        activeReaction = def
        behaviorStartedMs = nowMs
        reactionEndsAtMs = nowMs + director.computeDurationMs(def, settings.activityLevel)
        if (def.zoneMotion == ZoneMotionMode.NEXT_TO_CAMERA && abs(currentX - cameraEdgeX()) > 6f) {
            scheduleSmoothPathTo(cameraEdgeX(), statusBarAnchorY(), towardCameraDirection())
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
            val speed = if (calmWalk) STROLL_SPEED_DP_SEC else HORIZONTAL_SPEED_DP_SEC
            val step = speed * speedScale * screen.density * dtSec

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

    // ---------------------------------------------------------------- dust (see DustPuffSystem)

    private fun emitDustBurst(
        centerX: Float,
        floorY: Float,
        count: Int = 3,
        dirSign: Float = 0f,
        nowMs: Long = clockMs()
    ) = dust.emitBurst(centerX, floorY, screen.density, count, dirSign, nowMs)

    private fun updateDustPuffs(nowMs: Long) = dust.update(nowMs)

    private fun currentDustOverlayList(nowMs: Long): List<ZoneDustPuff> = dust.overlayList(nowMs)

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
        val ticks = (nowMs / (if (calmWalk) 230L else 130L)).toInt()
        val walkPose = if (ticks % 2 == 0) PetPose.WALK_A else PetPose.WALK_B
        val walkDir = if (abs(dx) > 2f) {
            if (dx >= 0f) PetDirection.RIGHT else PetDirection.LEFT
        } else {
            direction
        }
        return walkPose to walkDir
    }

    private fun scheduleSmoothPathTo(targetX: Float, targetY: Float, endDir: PetDirection, calm: Boolean = false) {
        calmWalk = calm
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

    // ---------------------------------------------------------------- two zones (home / lookout)

    fun activeZone(): PetZone = geometry.effectiveZone()

    fun activeLookoutPurpose(): LookoutPurpose = lookoutPurpose

    /** Exact live-chip notifications from the notification listener (null = no access). */
    fun updateLiveChipNotifications(chips: Map<String, com.pixelpet.companion.triggers.LiveChipKind>?) {
        liveChips.setListenerChips(chips)
    }

    /** Packages whose notifications really show an icon (names only); null = no notification access, keep guessing. */
    fun updateNotificationPackages(packages: Set<String>?) {
        val now = clockMs()
        notificationIcons.setExactPackages(packages, now)
        cachedIconCount = notificationIcons.iconCount(now)
    }

    fun hasHomeZone(): Boolean = geometry.hasHomeZone()

    fun homeZoneBoundsX(): Pair<Float, Float> = geometry.homeZoneMinX() to geometry.homeZoneMaxX()

    fun lookoutZoneBoundsX(): Pair<Float, Float> = geometry.lookoutZoneMinX() to geometry.lookoutZoneMaxX()

    fun leftZoneBoundaryLineX(): Float = geometry.leftZoneBoundaryLineX()

    /** Screen bounds with the camera calibration applied (overlay height, guide lines). */
    fun calibratedScreenBounds(): PetScreenBounds = screen

    fun calibrationGuides(): CalibrationGuides = geometry.calibrationGuides()

    fun cameraOnRight(): Boolean = geometry.cameraOnRight()

    /** Outer edge of the pet on the camera side, where camera flashes are drawn. */
    fun cameraSideSpriteEdgeX(): Float = geometry.cameraSideSpriteEdgeX()

    fun notificationIconCount(): Int = cachedIconCount

    fun isZoneCrossingActive(): Boolean = zoneCrossingTo != null

    private fun cameraEdgeX(): Float = geometry.cameraEdgeX()

    private fun towardCameraDirection(): PetDirection = geometry.towardCameraDirection()

    private fun awayFromCameraDirection(): PetDirection = geometry.awayFromCameraDirection()

    private fun enterZone(zone: PetZone, nowMs: Long) {
        if (zone == PetZone.HOME && currentZone == PetZone.LOOKOUT) cameHomeThroughCameraAtMs = nowMs
        currentZone = zone
        zoneEnteredAtMs = nowMs
        if (zone == PetZone.HOME) {
            lookoutPurpose = LookoutPurpose.NONE
        }
        if (zone == PetZone.HOME) breakPending = false
        clockVisit = zone == PetZone.LOOKOUT && lookoutPurpose == LookoutPurpose.CLOCK
    }

    private fun isLeaningOnBatteryIcon(): Boolean =
        currentZone == PetZone.LOOKOUT &&
            geometry.hasHomeZone() &&
            waypoints.isEmpty() &&
            abs(currentX - geometry.farEdgeX()) <= 6f

    private fun currentHourKey(): Int {
        val (hour, _) = timeOfDayProvider()
        return dateProvider().dayOfYear * 24 + hour
    }

    /** Arms the clock check once per hour, in the first minutes after the full hour while in use. */
    private fun updateClockCheck(nowMs: Long) {
        val (hour, minute) = timeOfDayProvider()
        val key = dateProvider().dayOfYear * 24 + hour
        if (clockCheckPending && minute > CLOCK_CHECK_WINDOW_MINUTES) {
            clockCheckPending = false
        }
        if (key == lastClockCheckHourKey || minute > CLOCK_CHECK_WINDOW_MINUTES) return
        lastClockCheckHourKey = key
        val nightActive = director.isNightTimeActive(currentTimeSlot(), settings.nightModeEnabled)
        if (settings.homebaseTriggersEnabled &&
            !nightActive &&
            !isQuietMode &&
            (nowMs - lastUserActivityAtMs) <= CLOCK_CHECK_RECENT_USE_MS &&
            // Anti-hectic: just came home through the camera → skip this hour's clock check.
            !(currentZone == PetZone.HOME && nowMs - cameHomeThroughCameraAtMs < MIN_HOME_DWELL_MS)
        ) {
            clockCheckPending = true
        }
    }

    /**
     * Decides which zone the pet belongs in and starts a camera crossing when it is on the wrong side.
     * Returns true when it took over this frame (crossing started or zone walk scheduled).
     */
    private fun manageZones(nowMs: Long): Boolean {
        cachedIconCount = notificationIcons.iconCount(nowMs)
        // Sound of an open video app (Reels, TikTok …) is no chip on the left: the pet stays home.
        liveChips.musicFromForegroundApp = appCategory == AppCategory.PORTRAIT_VIDEO
        liveChipShown = liveChips.isShown(nowMs)
        if (!geometry.hasHomeZone()) {
            lookoutPurpose = LookoutPurpose.NONE
            clockCheckPending = false
            return false
        }
        if (!canStartPortalTransition() ||
            portalPhase != OutfitPortalPhase.NONE ||
            zoneCrossingTo != null ||
            roomDoorTo != null ||
            tiltBall.isActive ||
            zeroG.isActive ||
            miniVisitor.isActive ||
            invitation.isActive ||
            // A call shows a live chip on the left: then the pet may still move over to the lookout.
            (callAudioState != CallAudioState.IDLE && !liveChipShown) ||
            isFrontCameraActive ||
            giftPortalPrepEndsAtMs > nowMs ||
            (activeReaction != null && nowMs < reactionEndsAtMs)
        ) {
            return false
        }
        updateClockCheck(nowMs)

        val batteryLow = lowBattery.isLeaning(nowMs) && settings.homebaseTriggersEnabled
        // Show the low-battery warning where the pet is first; afterwards it walks over to the battery icon.
        if (lowBattery.isDue() && currentZone == PetZone.HOME && canRunHomebaseTrigger(nowMs)) {
            return false
        }
        val crowded = geometry.isHomeCrowded()
        when {
            batteryLow -> lookoutPurpose = LookoutPurpose.BATTERY
            lookoutPurpose == LookoutPurpose.BATTERY -> {
                lookoutPurpose = LookoutPurpose.NONE
                lookoutUntilMs = 0L
            }
        }
        if (crowded && lookoutPurpose != LookoutPurpose.BATTERY) {
            lookoutPurpose = LookoutPurpose.CROWDED
        } else if (!crowded && lookoutPurpose == LookoutPurpose.CROWDED) {
            // Icons are gone: linger a little, then go home.
            lookoutPurpose = LookoutPurpose.CASUAL
            lookoutUntilMs = nowMs + CROWDED_LINGER_MS
        }
        // Live chip (music, call, timer, navigation) on the left: stay at the lookout until it is gone.
        // liveChipShown is debounced, so a short music pause does not send the pet back and forth.
        if (liveChipShown && lookoutPurpose != LookoutPurpose.BATTERY) {
            lookoutPurpose = LookoutPurpose.LIVE_CHIP
            liveChipReturnPending = false
        } else if (!liveChipShown && lookoutPurpose == LookoutPurpose.LIVE_CHIP) {
            lookoutPurpose = LookoutPurpose.CASUAL
            lookoutUntilMs = nowMs + LIVE_CHIP_LINGER_MS
            liveChipReturnPending = true
        }
        if (currentZone == PetZone.HOME || lookoutPurpose == LookoutPurpose.BATTERY ||
            lookoutPurpose == LookoutPurpose.CROWDED
        ) {
            liveChipReturnPending = false
        }
        if (clockCheckPending && lookoutPurpose != LookoutPurpose.BATTERY &&
            lookoutPurpose != LookoutPurpose.BREAK && lookoutPurpose != LookoutPurpose.NEW_YEAR
        ) {
            if (currentZone == PetZone.LOOKOUT) {
                if (activeBehavior == null || nowMs >= behaviorEndsAtMs ||
                    activeBehavior?.id == ZoneBehaviors.LOOKOUT_SIT
                ) {
                    startClockCheck(nowMs)
                    state = if (waypoints.isNotEmpty()) PetState.MOVING_TO_TARGET else PetState.MICRO_ACTIVITY
                    return true
                }
            } else if (lookoutPurpose != LookoutPurpose.CROWDED && lookoutPurpose != LookoutPurpose.LIVE_CHIP) {
                lookoutPurpose = LookoutPurpose.CLOCK
                lookoutUntilMs = nowMs + CLOCK_LOOKOUT_STAY_MS
            }
        }

        val desired = when (lookoutPurpose) {
            LookoutPurpose.BATTERY, LookoutPurpose.CROWDED, LookoutPurpose.LIVE_CHIP -> PetZone.LOOKOUT
            LookoutPurpose.CASUAL, LookoutPurpose.CLOCK, LookoutPurpose.BREAK, LookoutPurpose.NEW_YEAR ->
                if (nowMs < lookoutUntilMs) PetZone.LOOKOUT else PetZone.HOME
            LookoutPurpose.NONE -> PetZone.HOME
        }
        if (desired == PetZone.HOME && lookoutPurpose != LookoutPurpose.NONE && nowMs >= lookoutUntilMs) {
            lookoutPurpose = LookoutPurpose.NONE
        }

        if (desired == currentZone) {
            // At home: step aside when new notification icons take the spot the pet stands on.
            if (currentZone == PetZone.HOME &&
                currentX < geometry.homeZoneMinX() - 2f &&
                waypoints.isEmpty()
            ) {
                scheduleSmoothPathTo(geometry.homeZoneMinX(), statusBarAnchorY(), PetDirection.LEFT)
                state = PetState.MOVING_TO_TARGET
                return true
            }
            return false
        }

        val urgent = lookoutPurpose == LookoutPurpose.BATTERY ||
            lookoutPurpose == LookoutPurpose.CROWDED ||
            lookoutPurpose == LookoutPurpose.LIVE_CHIP ||
            (lookoutPurpose == LookoutPurpose.NEW_YEAR && desired == PetZone.LOOKOUT) ||
            (liveChipReturnPending && desired == PetZone.HOME)
        val busy = activeBehavior != null && nowMs < behaviorEndsAtMs
        if (busy && !urgent) return false
        // Anti-hectic: casual/clock visits leave home only after a minimum stay (urgent reasons always may).
        if (!urgent && currentZone == PetZone.HOME && nowMs - cameHomeThroughCameraAtMs < MIN_HOME_DWELL_MS) return false

        startZoneCrossing(desired, nowMs)
        state = crossingStartState()
        return true
    }

    private fun pickCrossingPlan(): ZoneCrossingPlan =
        ZoneCrossingPlanner.pick(random, timeOfDayProvider().first, currentWeather)

    /** State right after [startZoneCrossing]: walking, a crossing variant, or the portal. */
    private fun crossingStartState(): PetState = when {
        waypoints.isNotEmpty() -> PetState.MOVING_TO_TARGET
        crossingAnimator != null -> PetState.ZONE_CROSSING
        else -> PetState.PORTAL_EVENT
    }

    /**
     * Walks to the camera and changes sides with [plan] (roadmap point 3). Tunnel, door, under and
     * jump run on a [ZoneCrossingAnimator]; PORTAL reuses the outfit-portal animation.
     */
    private fun startZoneCrossing(target: PetZone, nowMs: Long, plan: ZoneCrossingPlan = pickCrossingPlan()) {
        if (plan.variant != ZoneCrossingVariant.PORTAL) {
            activeBehavior = null
            pendingArrivalBehavior = null
            waypoints.clear()
            zoneCrossingTo = target
            crossingPlan = plan
            crossingAnimator = null
            val edgeX = cameraEdgeX()
            if (abs(currentX - edgeX) > 6f) {
                scheduleSmoothPathTo(edgeX, statusBarAnchorY(), towardCameraDirection())
            } else {
                startCrossingAnimator(nowMs)
            }
            return
        }
        crossingPlan = null
        crossingAnimator = null
        activeBehavior = null
        pendingArrivalBehavior = null
        waypoints.clear()
        portalOldOutfit = currentOutfit
        zoneCrossingTo = target
        val edgeX = cameraEdgeX()
        if (abs(currentX - edgeX) > 6f) {
            portalPhase = OutfitPortalPhase.WALKING_TO_LENS
            portalPhaseStartedMs = nowMs
            scheduleSmoothPathTo(edgeX, statusBarAnchorY(), towardCameraDirection())
        } else {
            currentX = edgeX
            direction = towardCameraDirection()
            portalPhase = OutfitPortalPhase.ENTERING
            portalPhaseStartedMs = nowMs
        }
    }

    private fun startCrossingAnimator(nowMs: Long) {
        val target = zoneCrossingTo ?: return
        val plan = crossingPlan ?: return
        currentX = cameraEdgeX()
        currentY = statusBarAnchorY()
        direction = towardCameraDirection()
        val s = screen
        crossingAnimator = ZoneCrossingAnimator(
            plan = plan,
            g = CrossingGeometry(
                fromX = currentX,
                toX = geometry.cameraEdgeX(target),
                anchorY = statusBarAnchorY(),
                floorY = statusBarFloorY(),
                holeLeft = s.cameraCutoutLeftPx.toFloat(),
                holeRight = s.cameraCutoutRightPx.toFloat(),
                holeBottom = s.cameraCutoutBottomPx.toFloat(),
                petSize = petSizePx.toFloat(),
                density = s.density
            ),
            startMs = nowMs
        )
    }

    private fun finishCrossing(nowMs: Long) {
        val target = zoneCrossingTo
        zoneCrossingTo = null
        crossingPlan = null
        crossingAnimator = null
        if (target != null) enterZone(target, nowMs)
        currentX = cameraEdgeX()
        currentY = statusBarAnchorY()
        direction = awayFromCameraDirection()
        idleRestUntilMs = nowMs + 1_200L
        onArrivedInZone(nowMs)
    }

    private fun buildCrossingSnapshot(
        anim: ZoneCrossingAnimator,
        nowMs: Long,
        mood: DailyMood,
        baseZoneOverlay: ZoneOverlaySnapshot
    ): PetRenderSnapshot {
        val f = anim.frame(nowMs)
        return PetRenderSnapshot(
            xPx = f.x,
            yPx = f.y,
            alphaMultiplier = 1f,
            visible = true,
            touchable = false,
            loopMode = LoopMode.MOVING_60_FPS,
            frameIntervalMs = 16L,
            direction = f.direction,
            appearance = withActiveOutfit(PetAppearance(pose = f.pose, emotion = f.emotion, emote = f.emote)),
            state = PetState.ZONE_CROSSING,
            activeBehaviorId = "zone_crossing_${anim.plan.variant.name.lowercase()}",
            dailyMood = mood,
            isNapMode = isNapMode,
            weatherCondition = currentWeather,
            zoneOverlay = baseZoneOverlay.copy(
                door = f.door,
                glowEyes = f.glowEyes,
                ladybug = f.ladybug ?: baseZoneOverlay.ladybug
            ),
            shadowScale = f.shadowScale,
            rotationDeg = f.rotationDeg,
            cameraClip = f.clip
        )
    }

    private fun onArrivedInZone(nowMs: Long) {
        if (currentZone != PetZone.LOOKOUT) return
        when (lookoutPurpose) {
            LookoutPurpose.CLOCK -> if (clockCheckPending) startClockCheck(nowMs)
            LookoutPurpose.BREAK -> {
                updateBalcony(nowMs)
                if (!breakPending || !balcony.isOpen || !startBalconyBreak(nowMs)) lookoutUntilMs = nowMs
            }
            LookoutPurpose.CASUAL, LookoutPurpose.CROWDED, LookoutPurpose.LIVE_CHIP, LookoutPurpose.NEW_YEAR -> {
                updateBalcony(nowMs)
                if (balcony.isOpen && startBalconyActivity(nowMs)) return
                director.getBehaviorById(ZoneBehaviors.LOOKOUT_SIT, nowMs, respectCooldown = false)?.let { sit ->
                    val spanX = geometry.lookoutZoneMaxX() - geometry.lookoutZoneMinX()
                    val spotX = geometry.lookoutZoneMinX() + spanX * (0.35f + random.nextFloat() * 0.5f)
                    startBehaviorAt(sit, spotX, PetDirection.RIGHT, nowMs)
                }
            }
            else -> Unit
        }
    }

    /** At the lookout: walks up to the status icons and looks over at the clock. */
    private fun startClockCheck(nowMs: Long) {
        clockCheckPending = false
        val def = director.getBehaviorById(ZoneBehaviors.CLOCK_CHECK, nowMs, respectCooldown = false) ?: return
        startBehaviorAt(def, geometry.farEdgeX(), PetDirection.RIGHT, nowMs)
        lookoutPurpose = LookoutPurpose.CASUAL
        lookoutUntilMs = maxOf(lookoutUntilMs, nowMs + CLOCK_CHECK_THEN_STAY_MS)
        quietAtCameraSinceMs = nowMs
    }

    /** Starts [def] at [targetX] (walking there first), facing [endDir]. */
    private fun startBehaviorAt(
        def: BehaviorDefinition,
        targetX: Float,
        endDir: PetDirection,
        nowMs: Long,
        calm: Boolean = false
    ) {
        val durationMs = director.computeDurationMs(def, settings.activityLevel)
        waypoints.clear()
        pendingArrivalBehavior = null
        if (abs(currentX - clampZoneX(targetX)) > 6f) {
            pendingArrivalBehavior = def
            pendingArrivalDurationMs = durationMs
            scheduleSmoothPathTo(targetX, statusBarAnchorY(), endDir, calm)
        } else {
            direction = endDir
            activeBehavior = def
            behaviorStartedMs = nowMs
            behaviorEndsAtMs = nowMs + durationMs
        }
    }

    /** How long a calm walk to [targetX] takes. */
    private fun calmWalkMs(targetX: Float): Long {
        val (hour, minute) = timeOfDayProvider()
        val pxPerSec = STROLL_SPEED_DP_SEC * BehaviorDirector.movementSpeedScale(hour, minute) * screen.density
        return (abs(targetX - currentX) / pxPerSec.coerceAtLeast(1f) * 1_000f).toLong()
    }

    /**
     * Audit 10: every few minutes, in a calm moment, the pet strolls to the far left end of its home (or next to the
     * notification icons), looks around and sits down for a while. Not while you are busy: then it watches you.
     */
    private fun maybeStrollLeft(nowMs: Long): Boolean {
        if (nextLeftStrollAtMs == 0L) nextLeftStrollAtMs = nowMs + LEFT_STROLL_FIRST_DELAY_MS
        if (nowMs < nextLeftStrollAtMs || nowMs - lastUserActivityAtMs < WATCH_USER_MS) return false
        return startLeftStroll(nowMs)
    }

    private fun startLeftStroll(nowMs: Long): Boolean {
        if (currentZone != PetZone.HOME || !geometry.hasHomeZone() || !hasHorizontalPatrolRoom()) return false
        val def = director.getBehaviorById(ZoneBehaviors.LEFT_END_REST, nowMs, respectCooldown = false) ?: return false
        nextLeftStrollAtMs = nowMs + LEFT_STROLL_MIN_GAP_MS + random.nextLong(LEFT_STROLL_EXTRA_GAP_MS + 1L)
        activeBehavior = null
        startBehaviorAt(def, geometry.homeZoneMinX(), PetDirection.LEFT, nowMs, calm = true)
        state = if (waypoints.isNotEmpty()) PetState.MOVING_TO_TARGET else def.targetState
        return true
    }

    private fun maybeStartCasualLookout(nowMs: Long, nightActive: Boolean): Boolean {
        if (!geometry.hasHomeZone() ||
            currentZone != PetZone.HOME ||
            lookoutPurpose != LookoutPurpose.NONE ||
            nightActive ||
            isQuietMode ||
            nowMs < nextCasualLookoutAtMs
        ) {
            return false
        }
        nextCasualLookoutAtMs = nowMs + CASUAL_LOOKOUT_MIN_GAP_MS +
            random.nextLong(CASUAL_LOOKOUT_EXTRA_GAP_MS + 1L)
        if (random.nextDouble() >= CASUAL_LOOKOUT_CHANCE) return false
        lookoutPurpose = LookoutPurpose.CASUAL
        lookoutUntilMs = nowMs + CASUAL_LOOKOUT_MIN_STAY_MS +
            random.nextLong(CASUAL_LOOKOUT_EXTRA_STAY_MS + 1L)
        return manageZones(nowMs)
    }

    // ------------------------------------------------------------------ daily routine (point 5)

    private fun routineClock(): Triple<LocalDate, Int, Int> {
        val (h, m) = timeOfDayProvider()
        return Triple(dateProvider(), h, m)
    }

    /** "Vergessen" in the settings: the running pet must not keep (or save again) what it had learned. */
    fun forgetRoutine() {
        val (d, h, _) = routineClock()
        routine.forget(d, h)
        routineMorningGreetingUntilMs = 0L
        learnedRoomKey = Long.MIN_VALUE
        learnedRoomCache = null
    }

    private fun onRoutineScreenPower(on: Boolean, nowMs: Long) {
        val (d, h, m) = routineClock()
        if (!on) {
            routine.onScreenOff(d, h, m)
            return
        }
        if (routine.onScreenOn(d, h, m) && routine.isNearUsualWake(d, h, m)) {
            routineMorningGreetingUntilMs = nowMs + ROUTINE_GREETING_WINDOW_MS
        }
    }

    private fun onRoutineAppOpened(packageName: String, nowMs: Long) {
        if (packageName.isEmpty()) return
        val (d, h, m) = routineClock()
        // "Wie immer": the usual first app of the morning gets a small knowing heart.
        if (routine.onAppOpened(packageName, d, h, m) && screenOn && !paused) {
            triggerEmote(PetEmote.HEART, nowMs, 1_800L)
        }
    }

    private fun maybePlayRoutineMorningGreeting(nowMs: Long): Boolean {
        if (nowMs >= routineMorningGreetingUntilMs) return false
        routineMorningGreetingUntilMs = 0L
        if (!canRunHomebaseTrigger(nowMs)) return false
        return startRoutineBehavior(RoutineBehaviors.MORNING_WAITING, nowMs)
    }

    private fun maybeRoutineEveningYawn(nowMs: Long): Boolean {
        val (d, h, m) = routineClock()
        if (isQuietMode || !routine.shouldYawnNow(d, h, m)) return false
        routine.markYawned(d, h)
        return startRoutineBehavior(RoutineBehaviors.EVENING_YAWN, nowMs)
    }

    private fun startRoutineBehavior(id: String, nowMs: Long): Boolean {
        val def = director.getBehaviorById(id, nowMs, respectCooldown = false) ?: return false
        cancelPortalTransition()
        activeBehavior = null
        startReaction(def, nowMs, resetQuietTimer = true)
        state = def.targetState
        return true
    }

    // ------------------------------------------------------------------ small wins (point 6)

    /** Short happy jump for [win]; skipped (and dropped) when the pet should not react right now. */
    private fun maybeCelebrate(win: SmallWin?, nowMs: Long): Boolean {
        win ?: return false
        if (!canRunHomebaseTrigger(nowMs) || isQuietMode) return false
        return startRoutineBehavior(SmallWinBehaviors.idFor(win), nowMs)
    }

    // ------------------------------------------------------------------ own home (point 4 → jar & upgrades, point 7)

    /** Idle at home: throttled find/upgrade check (wall clock), plays the matching behavior. */
    private fun maybeRunHomeCheck(nowMs: Long, nightActive: Boolean): Boolean {
        if (!geometry.hasHomeZone() ||
            currentZone != PetZone.HOME ||
            nightActive ||
            isQuietMode ||
            !canRunHomebaseTrigger(nowMs)
        ) {
            return false
        }
        val event = home.check(epochClockMs(), random) ?: return false
        return startHomeEvent(event, nowMs)
    }

    /** Find → the pet carries it to the treasure jar (living room); upgrade → admires the improved piece. */
    private fun startHomeEvent(event: HomeEvent, nowMs: Long): Boolean {
        val id = when (event) {
            is HomeEvent.Found -> ZoneBehaviors.HOME_FIND
            is HomeEvent.Upgraded -> ZoneBehaviors.HOME_UPGRADE
        }
        val def = director.getBehaviorById(id, nowMs, respectCooldown = false) ?: return false
        val piece = when (event) {
            is HomeEvent.Found -> RoomFurniture.JAR
            is HomeEvent.Upgraded -> RoomFurniture.pieceForStep(event.step)
        }
        val targetX = piece?.let { furnitureStandX(it) } ?: currentX
        activeBehavior = null
        startBehaviorAt(def, targetX, if (targetX < currentX) PetDirection.LEFT else PetDirection.RIGHT, nowMs)
        quietAtCameraSinceMs = nowMs
        idleRestUntilMs = nowMs + 3_000L
        return true
    }

    // ------------------------------------------------------------------ rooms (point 7)

    /** Rooms need the home zone and enough room for the pet plus the room door left of the camera. */
    private fun roomsActive(): Boolean =
        geometry.hasHomeZone() &&
            geometry.homeZoneMaxX() - geometry.homeZoneBaseMinX() >= RoomDoorAnimator.neededWidth(petSizePx.toFloat())

    /** Room shown right now: during a room change the old one until the pet is inside the door. */
    private fun displayedRoom(nowMs: Long): PetRoom =
        roomDoor?.let { if (it.frame(nowMs).showNewRoom) it.to else it.from } ?: currentRoom

    private fun roomUnit(): Float = petSizePx / 24f

    /** The status bar is the upper limit for furniture: from the floor up to the screen top (minus 1 dp air). */
    private fun roomLayout(room: PetRoom): RoomPlacement = permanentRoomLayout(room).let {
        val tree = room == PetRoom.LIVING && SeasonAndHolidayResolver.isChristmasTreeSeason(dateProvider())
        if (tree) RoomLayout.withChristmasTree(it, geometry.homeZoneMinX()) else it
    }

    private fun permanentRoomLayout(room: PetRoom): RoomPlacement = RoomLayout.place(
        room = room,
        stripStart = geometry.homeZoneBaseMinX(),
        stripEnd = geometry.homeZoneMaxX() + petSizePx,
        blockedUntilX = geometry.homeZoneMinX(),
        petUnit = roomUnit(),
        maxHeightPx = statusBarFloorY() - screen.density
    )

    /** Pet x in front of (or right [beside]) [piece] when it is shown in the current room, else null. */
    private fun furnitureStandX(piece: RoomFurniture, beside: Boolean = false): Float? {
        val placed = piecesHere(piece.room).firstOrNull { it.piece == piece } ?: return null
        // Narrower than the pet (e.g. the tree): stand to the right of it instead of in front.
        val x = if (beside) placed.right - 3f * placed.unit else placed.centerX - petSizePx / 2f
        return x.coerceIn(minStatusBarZoneX(), maxStatusBarZoneX())
    }

    /** Furniture of [room] the pet can walk to right now: the room it is in, or the balcony while it is out there. */
    private fun piecesHere(room: PetRoom): List<PlacedFurniture> = when {
        room != roomHere() -> emptyList()
        room == PetRoom.BALCONY -> balconyLayout()?.pieces.orEmpty()
        else -> roomLayout(room).pieces
    }

    /** The room the pet is in, [PetRoom.BALCONY] outside, null without rooms or balcony. */
    private fun roomHere(): PetRoom? = when {
        currentZone == PetZone.HOME -> currentRoom.takeIf { roomsActive() }
        balcony.isOpen -> PetRoom.BALCONY
        else -> null
    }

    private fun seatPlacement(seat: FurnitureSeat): PlacedFurniture? =
        piecesHere(seat.piece.room).firstOrNull { it.piece == seat.piece }

    /** Pet x on [seat] when its piece is shown in the current room, else null. */
    private fun seatStandX(seat: FurnitureSeat): Float? {
        val placed = seatPlacement(seat) ?: return null
        return (placed.x + seat.centerPx * placed.unit - petSizePx / 2f)
            .coerceIn(minStatusBarZoneX(), maxStatusBarZoneX())
    }

    // ------------------------------------------------------------------ balcony (idea 10)

    private fun balconyLayout(): RoomPlacement? = BalconyLayout.place(
        stripStart = geometry.lookoutZoneMinX(),
        stripEnd = geometry.lookoutStripEnd(),
        petUnit = roomUnit(),
        maxHeightPx = statusBarFloorY() - screen.density
    )

    private fun balconyFits(): Boolean = geometry.hasHomeZone() && balconyLayout() != null

    /** On the way home and already inside the tunnel, door or portal. */
    private fun isGoingInside(): Boolean = zoneCrossingTo == PetZone.HOME &&
        (crossingAnimator != null || (portalPhase != OutfitPortalPhase.NONE && portalPhase != OutfitPortalPhase.WALKING_TO_LENS))

    /**
     * Follows the pet instead of being switched on and off: whatever interrupts a visit or a crossing, the balcony is
     * only there while the pet is outside. Looking at the clock and leaning on the battery need none.
     */
    private fun updateBalcony(nowMs: Long) {
        if (lookoutPurpose == LookoutPurpose.CROWDED || lookoutPurpose == LookoutPurpose.LIVE_CHIP) clockVisit = false
        val out = currentZone == PetZone.LOOKOUT && screenOn && !isPasswordFocused && balconyFits()
        val wanted = when {
            !out || isGoingInside() || clockVisit || tiltBall.isActive || zeroG.isActive -> false
            else -> when (lookoutPurpose) {
                LookoutPurpose.CASUAL, LookoutPurpose.CROWDED, LookoutPurpose.LIVE_CHIP, LookoutPurpose.BREAK,
                LookoutPurpose.NEW_YEAR -> true
                LookoutPurpose.CLOCK, LookoutPurpose.BATTERY -> false
                // Time to go home: it stays until the pet is inside.
                LookoutPurpose.NONE -> balcony.isOpen
            }
        }
        balcony.update(wanted, nowMs, atOnce = !out)
        pigeon?.let {
            // Nobody watches it any more: off it goes, and nothing stays behind without the balcony.
            if ((pendingArrivalBehavior ?: activeBehavior)?.id != BalconyBehaviors.PIGEON) it.leave(nowMs)
            if (it.isOver(nowMs) || (!balcony.isOpen && !balcony.isMoving(nowMs))) pigeon = null
        }
    }

    /** Leaning, sitting, coffee, looking into the distance …: the pet is never just parked on the balcony. */
    private fun startBalconyActivity(nowMs: Long): Boolean {
        if (fireworks != null || fireworksPlannedAtMs != 0L) return startOnBalcony(BalconyBehaviors.WATCH_SKY, nowMs)
        if (maybeStartPigeon(nowMs)) return true
        val id = BalconyBehaviors.pick(
            random = random,
            last = lastBalconyId,
            raining = isRainingOutside(),
            music = isMusicPlaying && settings.musicHeadphonesEnabled,
            hour = timeOfDayProvider().first,
            allowed = ::roomAllows
        )
        return startOnBalcony(id, nowMs)
    }

    private fun roomForPigeon(): Boolean =
        geometry.lookoutStripEnd() - geometry.lookoutZoneMinX() >= PigeonVisit.MIN_STRIP_UNITS * roomUnit()

    /** Rarely, by day and in dry weather, a pigeon lands on the rail at the free end; the pet watches it. */
    private fun maybeStartPigeon(nowMs: Long): Boolean {
        val test = balconyTest == BalconyTestKind.PIGEON && nextPigeonAtMs <= nowMs
        val snowing = settings.liveWeatherEnabled && currentWeather == WeatherCondition.SNOW
        val dueByChance = !test && nowMs >= nextPigeonAtMs && timeOfDayProvider().first in 7..18 && !snowing &&
            !isRainingOutside() && random.nextDouble() < PigeonVisit.CHANCE
        if (pigeon != null || !(test || dueByChance) || !roomForPigeon()) return false
        val unit = balconyLayout()?.unit ?: return false
        val def = director.getBehaviorById(BalconyBehaviors.PIGEON, nowMs, respectCooldown = false) ?: return false
        nextPigeonAtMs = nowMs + PigeonVisit.MIN_GAP_MS
        val left = geometry.lookoutZoneMinX()
        val right = geometry.lookoutStripEnd()
        // The pet goes to the nearer end, the pigeon takes the other one.
        val petLeft = currentX + petSizePx / 2f <= (left + right) / 2f
        activeBehavior = null
        startBehaviorAt(def, if (petLeft) minStatusBarZoneX() else maxStatusBarZoneX(),
            if (petLeft) PetDirection.RIGHT else PetDirection.LEFT, nowMs, calm = true)
        val width = PigeonVisit.WIDTH_UNITS * unit
        pigeon = PigeonVisit(
            startedAtMs = nowMs,
            spotXPx = if (petLeft) right - width - unit else left + unit,
            railYPx = statusBarFloorY() - PigeonVisit.RAIL_UNITS * unit,
            unit = unit,
            facingLeft = petLeft,
            stripLeft = left,
            stripRight = right
        )
        state = if (waypoints.isNotEmpty()) PetState.MOVING_TO_TARGET else def.targetState
        return true
    }

    private fun applyMusic(playing: Boolean) {
        isMusicPlaying = playing
        liveChips.musicActive = playing
        if (!playing && activeBehavior?.category == BehaviorCategory.MUSIC) activeBehavior = null
    }

    /** Test runs; false = not possible right now (no room, hidden, in a call …). */
    private fun startBalconyTest(kind: BalconyTestKind, nowMs: Long): Boolean {
        endBalconyTest()
        if (!balconyFits() || isPasswordFocused || isFullscreenHiddenNow() || !canRunHomebaseTrigger(nowMs) ||
            callAudioState != CallAudioState.IDLE || lookoutPurpose == LookoutPurpose.BATTERY ||
            (kind == BalconyTestKind.PIGEON && !roomForPigeon())
        ) {
            return false
        }
        stopAllPlay(visitorLeaves = true)
        activeReaction = null
        activeBehavior = null
        pendingArrivalBehavior = null
        waypoints.clear()
        // The minimum stay at home does not apply to a test.
        cameHomeThroughCameraAtMs = nowMs - MIN_HOME_DWELL_MS
        balconyTest = kind
        balconyTestEndsAtMs = nowMs + (if (kind.ms > 0L) kind.ms else BREAK_MAX_MS)
        clockVisit = false
        clockCheckPending = false
        if (kind == BalconyTestKind.DODGE_MUSIC) applyMusic(true)
        if (kind == BalconyTestKind.PIGEON) nextPigeonAtMs = nowMs
        if (!mustStayRight()) {
            lookoutPurpose = if (kind == BalconyTestKind.SMOKE) LookoutPurpose.BREAK else LookoutPurpose.CASUAL
            lookoutUntilMs = balconyTestEndsAtMs
        }
        if (kind == BalconyTestKind.SMOKE) breakPending = true
        // Already outside: the scene starts right away.
        updateBalcony(nowMs)
        if (balcony.isOpen) {
            if (kind == BalconyTestKind.SMOKE) startBalconyBreak(nowMs) else startBalconyActivity(nowMs)
        }
        return true
    }

    private fun endBalconyTest() {
        if (balconyTest == BalconyTestKind.DODGE_MUSIC) applyMusic(musicReallyPlaying)
        balconyTest = null
    }

    private fun startOnBalcony(id: String, nowMs: Long): Boolean {
        val def = director.getBehaviorById(id, nowMs, respectCooldown = false) ?: return false
        lastBalconyId = id
        activeBehavior = null
        if (FurnitureSeats.forBehavior(id) != null) {
            startAmbientBehavior(def, nowMs)
        } else {
            val span = maxStatusBarZoneX() - minStatusBarZoneX()
            val spotX = minStatusBarZoneX() + span * (0.3f + random.nextFloat() * 0.7f)
            startBehaviorAt(def, spotX, PetDirection.RIGHT, nowMs, calm = true)
        }
        state = if (waypoints.isNotEmpty()) PetState.MOVING_TO_TARGET else def.targetState
        return true
    }

    /** Every 30 to 60 minutes, only awake with the display on: out for a cigarette (or coffee), also while dodging. */
    private fun maybeBalconyBreak(nowMs: Long): Boolean {
        if (breakPending && balcony.isOpen) return startBalconyBreak(nowMs)
        if (settings.balconyBreak == BalconyBreak.OFF || !breakTimer.isDue(nowMs) || callAudioState != CallAudioState.IDLE) return false
        if (balcony.isOpen) return startBalconyBreak(nowMs)
        if (currentZone != PetZone.HOME || lookoutPurpose != LookoutPurpose.NONE || !balconyFits() ||
            nowMs - cameHomeThroughCameraAtMs < MIN_HOME_DWELL_MS
        ) {
            return false
        }
        lookoutPurpose = LookoutPurpose.BREAK
        lookoutUntilMs = nowMs + BREAK_MAX_MS
        breakPending = true
        if (manageZones(nowMs)) return true
        breakPending = false
        if (lookoutPurpose == LookoutPurpose.BREAK) lookoutPurpose = LookoutPurpose.NONE
        return false
    }

    private fun startBalconyBreak(nowMs: Long): Boolean {
        breakPending = false
        breakTimer.taken(nowMs)
        val cigarette = settings.balconyBreak == BalconyBreak.SMOKE || balconyTest == BalconyTestKind.SMOKE
        if (!startOnBalcony(BalconyBehaviors.breakFor(cigarette, isRainingOutside(), timeOfDayProvider().first), nowMs)) return false
        if (!mustStayRight()) lookoutUntilMs = maxOf(lookoutUntilMs, nowMs + BREAK_MAX_MS)
        return true
    }

    private fun mustStayRight(): Boolean = lookoutPurpose == LookoutPurpose.CROWDED ||
        lookoutPurpose == LookoutPurpose.LIVE_CHIP || lookoutPurpose == LookoutPurpose.BATTERY

    /** You come first: a notification ends the break. Puts the cigarette out and goes in, unless it has to stay right. */
    private fun endBreakForNotification(nowMs: Long): Boolean {
        if (breakPending) {
            breakPending = false
            breakTimer.taken(nowMs)
            lookoutUntilMs = nowMs
            return false
        }
        val id = (pendingArrivalBehavior ?: activeBehavior)?.id
        if (id == BalconyBehaviors.STUB_OUT) return true
        val smoking = id in BalconyBehaviors.SMOKE_IDS
        if (!balcony.isOpen || !(smoking || (lookoutPurpose == LookoutPurpose.BREAK && id != null))) return false
        val lit = smoking && pendingArrivalBehavior == null
        pendingArrivalBehavior = null
        waypoints.clear()
        activeBehavior = null
        val stubOut = if (lit) director.getBehaviorById(BalconyBehaviors.STUB_OUT, nowMs, respectCooldown = false) else null
        stubOut?.let { startBehaviorAt(it, currentX, direction, nowMs) }
        if (!mustStayRight()) {
            lookoutPurpose = LookoutPurpose.BREAK
            lookoutUntilMs = nowMs + (stubOut?.maxDurationMs ?: 0L)
        }
        return true
    }

    private fun isRainingOutside(): Boolean = balconyTest == BalconyTestKind.RAIN || (settings.liveWeatherEnabled &&
        (currentWeather == WeatherCondition.RAIN || currentWeather == WeatherCondition.THUNDERSTORM))

    private fun balconySky(): RoomSky {
        val (h, _) = timeOfDayProvider()
        return when {
            isRainingOutside() -> RoomSky.RAIN
            h >= 20 || h < 6 -> RoomSky.STARS
            settings.liveWeatherEnabled && currentWeather == WeatherCondition.CLEAR_SUN -> RoomSky.SUN
            else -> RoomSky.NONE
        }
    }

    private fun buildBalconySnapshot(nowMs: Long): ZoneRoomSnapshot? {
        val appear = balcony.appear(nowMs)
        if (appear <= 0f) return null
        val placement = balconyLayout() ?: return null
        val steps = home.inventory.upgradeSteps
        val usedPiece = activeBehavior?.id?.let(::furnitureFor)
            ?.takeIf { pendingArrivalBehavior == null && waypoints.isEmpty() }
        val sky = balconySky()
        return ZoneRoomSnapshot(
            room = PetRoom.BALCONY,
            furniture = placement.pieces.map { placed ->
                ZoneFurniture(
                    piece = placed.piece,
                    x = placed.x,
                    dy = placed.dy,
                    widthUnits = placed.widthUnits,
                    level = RoomFurniture.levelFor(placed.piece, steps),
                    inUse = placed.piece == usedPiece
                )
            },
            unit = placement.unit,
            sky = sky,
            tick = if (sky != RoomSky.NONE) ((nowMs / 160L) % 10_000L).toInt() else 0,
            stripLeft = geometry.lookoutZoneMinX(),
            stripRight = geometry.lookoutStripEnd(),
            idleAlpha = settings.furnitureOpacityPercent.coerceIn(0, 100) * 255 / 100,
            appear = appear
        )
    }

    /**
     * Dec. 2026: sleeping (night and naps) is always in bed while the rooms are shown. Walks to the bedroom first
     * (one room door), then onto the bed. null = no rooms here (old spot at the camera), false = still on the way,
     * true = lying in bed now.
     */
    private fun prepareBedSleep(nowMs: Long): Boolean? {
        if (!roomsActive() || currentZone != PetZone.HOME) return null
        if (roomDoorTo != null) {
            if (runRoomChange(nowMs)) return false
        }
        if (currentRoom != PetRoom.BEDROOM) {
            if (!initializedPosition || paused || !screenOn || isFullscreenHiddenNow() || isKeyboardModeActive()) return null
            startRoomChange(PetRoom.BEDROOM, RoomPlanner.Reason.NIGHT, nowMs)
            return false
        }
        val bedX = seatStandX(FurnitureSeats.SLEEP) ?: return null
        activeBehavior = null
        pendingArrivalBehavior = null
        if (abs(currentX - bedX) > 6f) {
            if (waypoints.isEmpty()) scheduleSmoothPathTo(bedX, statusBarAnchorY(), PetDirection.LEFT)
            state = PetState.MOVING_TO_TARGET
            return false
        }
        waypoints.clear()
        direction = PetDirection.LEFT
        return true
    }

    private fun learnedRoutineForRooms(): LearnedRoutine? {
        val (d, h, _) = routineClock()
        val key = d.toEpochDay() * 24 + h
        if (key != learnedRoomKey) {
            learnedRoomKey = key
            learnedRoomCache = runCatching { routine.learned(d, h) }.getOrNull()
        }
        return learnedRoomCache
    }

    private fun wantedRoom(): RoomPlanner.Choice {
        val (h, m) = timeOfDayProvider()
        val learned = learnedRoutineForRooms()
        return RoomPlanner.choose(
            RoomPlanner.Input(
                hour = h,
                minute = m,
                wakeClockMin = learned?.wakeClockMin,
                bedClockMin = learned?.bedClockMin,
                app = appCategory
            )
        )
    }

    /** Without the pet watching (first start, screen off for a while): the room just is the right one. */
    private fun snapRoom(nowMs: Long) {
        val choice = wantedRoom()
        currentRoom = choice.room
        currentRoomReason = choice.reason
        roomEnteredAtMs = nowMs
        roomInitialized = true
    }

    /**
     * Idle at home: changes the room through the room door when the wanted room differs and the pet has
     * stayed long enough (anti-hectic: [MIN_ROOM_DWELL_MS], app reasons [MIN_ROOM_DWELL_APP_MS]).
     */
    private fun maybeChangeRoom(nowMs: Long): Boolean {
        if (!roomsActive()) return false
        if (!roomInitialized) {
            snapRoom(nowMs)
            return false
        }
        if (currentZone != PetZone.HOME || nowMs - lastRoomPlanAtMs < ROOM_PLAN_INTERVAL_MS) return false
        lastRoomPlanAtMs = nowMs
        val choice = wantedRoom()
        if (choice.room == currentRoom) {
            currentRoomReason = choice.reason
            return false
        }
        val dwell = if (choice.reason == RoomPlanner.Reason.APP) MIN_ROOM_DWELL_APP_MS else MIN_ROOM_DWELL_MS
        if (nowMs - roomEnteredAtMs < dwell || !canStartPortalTransition() || !canRunHomebaseTrigger(nowMs)) return false
        startRoomChange(choice.room, choice.reason, nowMs)
        return true
    }

    private fun startRoomChange(to: PetRoom, reason: RoomPlanner.Reason, nowMs: Long) {
        activeBehavior = null
        pendingArrivalBehavior = null
        waypoints.clear()
        roomDoorTo = to
        roomDoorReason = reason
        roomDoor = null
        val edgeX = cameraEdgeX()
        if (abs(currentX - edgeX) > 6f) {
            scheduleSmoothPathTo(edgeX, statusBarAnchorY(), towardCameraDirection())
            state = PetState.MOVING_TO_TARGET
        } else {
            startRoomDoorAnimator(nowMs)
            state = PetState.ZONE_CROSSING
        }
    }

    private fun startRoomDoorAnimator(nowMs: Long) {
        val to = roomDoorTo ?: return
        val s = screen
        currentX = cameraEdgeX()
        currentY = statusBarAnchorY()
        roomDoor = RoomDoorAnimator(
            from = currentRoom,
            to = to,
            g = RoomDoorAnimator.Geometry(
                restX = currentX,
                anchorY = statusBarAnchorY(),
                floorY = statusBarFloorY(),
                petSize = petSizePx.toFloat(),
                homeMinX = geometry.homeZoneMinX(),
                holeLeft = s.cameraCutoutLeftPx.toFloat(),
                holeRight = s.cameraCutoutRightPx.toFloat(),
                holeBottom = s.cameraCutoutBottomPx.toFloat()
            ),
            startMs = nowMs
        )
    }

    /** Evaluate-state step for a running room change; true while it owns the pet. */
    private fun runRoomChange(nowMs: Long): Boolean {
        if (roomDoorTo == null) return false
        if (roomDoor == null) {
            if (resumeWalkToCamera()) {
                state = PetState.MOVING_TO_TARGET
                return true
            }
            startRoomDoorAnimator(nowMs)
        }
        val anim = roomDoor ?: return false
        if (anim.takeDustCue(nowMs)) emitDustBurst(anim.dustCenterX, statusBarFloorY(), 4, 0f, nowMs)
        if (!anim.isDone(nowMs)) {
            state = PetState.ZONE_CROSSING
            return true
        }
        finishRoomChange(nowMs)
        return false
    }

    private fun finishRoomChange(nowMs: Long) {
        val anim = roomDoor
        val to = roomDoorTo ?: return
        currentRoom = to
        currentRoomReason = roomDoorReason
        roomEnteredAtMs = nowMs
        roomDoor = null
        roomDoorTo = null
        if (anim != null) currentX = anim.standX
        currentY = statusBarAnchorY()
        direction = PetDirection.RIGHT
        idleRestUntilMs = nowMs + 1_200L
        startRoomArrival(nowMs)
    }

    /** Room specials right after coming in: teeth in the morning bath, a look around. */
    private fun startRoomArrival(nowMs: Long) {
        if (isQuietMode) return
        val (id, piece) = when {
            currentRoom == PetRoom.BATH && currentRoomReason == RoomPlanner.Reason.MORNING &&
                furnitureVisibleFor("act_morning_brush_teeth") ->
                "act_morning_brush_teeth" to RoomFurniture.SINK
            else -> RoomBehaviors.ROOM_ARRIVE_LOOK to null
        }
        val def = director.getBehaviorById(id, nowMs, respectCooldown = true)
            ?: director.getBehaviorById(RoomBehaviors.ROOM_ARRIVE_LOOK, nowMs, respectCooldown = false)
            ?: return
        val targetX = piece?.let { furnitureStandX(it) } ?: currentX
        startBehaviorAt(def, targetX, if (targetX < currentX) PetDirection.LEFT else PetDirection.RIGHT, nowMs)
    }

    /**
     * A cancel in the middle of a room change: the pet stays where it is on screen, in the room that is shown right
     * now. With the display off nobody sees a change, so then it simply is in the new room.
     */
    private fun abortRoomChange() {
        val to = roomDoorTo ?: return
        roomDoor?.let { anim ->
            val f = anim.frame(clockMs())
            if (f.showNewRoom || !screenOn) {
                currentRoom = to
                currentRoomReason = roomDoorReason
                roomEnteredAtMs = clockMs()
            }
            currentX = clampZoneX(f.x)
            currentY = statusBarAnchorY()
            direction = f.direction
        }
        roomDoor = null
        roomDoorTo = null
    }

    /** Room + time filter for own activities (no room = the pet is at the lookout without a balcony). */
    private fun roomAllows(id: String): Boolean {
        val here = roomHere()
        if (!BehaviorRooms.allows(id, here, here != null || roomsActive())) return false
        if (here == PetRoom.BALCONY && isRainingOutside() && id !in BalconyBehaviors.RAIN_IDS &&
            RoomActivities.of(id)?.room == PetRoom.BALCONY
        ) {
            return false
        }
        if (!interactionAllows(id)) return false
        if (!furnitureVisibleFor(id)) return false
        val (hour, minute) = timeOfDayProvider()
        return BehaviorRooms.fitsTime(id, hour * 60 + minute)
    }

    /**
     * Notification icons hide furniture from the left: no watching TV without the TV, no eating without the table.
     * Furniture of another room (or no rooms at all) is not needed, there the behaviour brings its own props.
     */
    private fun furnitureVisibleFor(id: String): Boolean {
        val here = roomHere() ?: return true
        val needed = listOfNotNull(
            furnitureFor(id),
            RoomFurniture.TV_LOWBOARD.takeIf { id in FurnitureSeats.TV_BEHAVIORS }
        ).filter { it.room == here }
        if (needed.isEmpty()) return true
        val visible = piecesHere(here)
        return needed.all { piece -> visible.any { it.piece == piece } }
    }

    /** Dec. 2026: switch / open behaviours only make sense when the thing is not already on / open; chores never at random. */
    private fun interactionAllows(id: String): Boolean = when (id) {
        in BehaviorRooms.CHORES -> false
        RoomBehaviors.NIGHT_LIGHT_ON -> nightLightOnAtMs == 0L
        RoomBehaviors.OVEN_ON -> ovenOnUntilMs == 0L
        RoomBehaviors.KITCHEN_FRIDGE -> fridgeOpenUntilMs == 0L
        // Never two trees at once: presents under the big one when it is in view, otherwise the mini tree in the hand.
        SeasonalBehaviors.CHRISTMAS_TREE_GIFT -> furnitureStandX(RoomFurniture.CHRISTMAS_TREE) != null
        SeasonalBehaviors.CHRISTMAS_HAND_TREE -> furnitureStandX(RoomFurniture.CHRISTMAS_TREE) == null
        else -> true
    }

    /**
     * Dec. 2026 „Möbel-Interaktionen“: applies the switch moment of the running behaviour once (lamp dimmer / brighter,
     * oven on / off, fridge left open / closed, night light on) and lets things run out on their own.
     */
    private fun updateRoomInteractions(nowMs: Long) {
        val def = activeBehavior
        if (def != null && pendingArrivalBehavior == null && waypoints.isEmpty() && behaviorStartedMs != interactionAppliedFor) {
            val at = RoomBehaviors.SWITCH_AT_MS[def.id]
            if (at != null && nowMs - behaviorStartedMs >= at) {
                interactionAppliedFor = behaviorStartedMs
                when (def.id) {
                    RoomBehaviors.LAMP_ADJUST -> lampLevel = nextLampLevel()
                    RoomBehaviors.OVEN_ON -> ovenOnUntilMs = nowMs +
                        if (shortInteractionTimers) TEST_TIMER_MS else OVEN_MIN_MS + random.nextLong(OVEN_EXTRA_MS)
                    RoomBehaviors.OVEN_OFF -> ovenOnUntilMs = 0L
                    RoomBehaviors.KITCHEN_FRIDGE -> fridgeOpenUntilMs = nowMs +
                        if (shortInteractionTimers) TEST_TIMER_MS else FRIDGE_OPEN_MIN_MS + random.nextLong(FRIDGE_OPEN_EXTRA_MS)
                    RoomBehaviors.FRIDGE_CLOSE -> fridgeOpenUntilMs = 0L
                    RoomBehaviors.NIGHT_LIGHT_ON -> switchNightLightOn(nowMs)
                }
                shortInteractionTimers = false
            }
        }
        val (hour, _) = timeOfDayProvider()
        // Going to bed at night switches the night light on (red) if the pet has not done it yet.
        if (state == PetState.SLEEPING && currentRoom == PetRoom.BEDROOM && nightLightOnAtMs == 0L && (hour >= 20 || hour < 6)) {
            nightLightOnAtMs = nowMs
            nightLightRed = true
        }
        if (nightLightOnAtMs > 0L && hour in 7..17 && nowMs - nightLightOnAtMs > NIGHT_LIGHT_MIN_ON_MS) nightLightOnAtMs = 0L
        // Away from the kitchen nobody waits for the oven: it switches itself off a while after the food is done.
        if (ovenOnUntilMs > 0L && nowMs - ovenOnUntilMs > OVEN_SELF_OFF_MS) ovenOnUntilMs = 0L
        if (fridgeOpenUntilMs > 0L && currentRoom != PetRoom.KITCHEN) fridgeOpenUntilMs = 0L
    }

    private fun switchNightLightOn(nowMs: Long) {
        val (hour, _) = timeOfDayProvider()
        nightLightOnAtMs = nowMs
        nightLightRed = hour >= 23 || hour < 5 || random.nextDouble() < 0.3
    }

    private fun nextLampLevel(): Int {
        val (hour, _) = timeOfDayProvider()
        val evening = hour >= 18 || hour < 6
        val options = (if (evening) listOf(1, 2, 3) else listOf(0, 1, 2)).filter { it != lampLevel }
        return options[random.nextInt(options.size)]
    }

    /** Kitchen chores in the idle: close the fridge that was left open, take the food out of the done oven. */
    private fun maybeRoomChore(nowMs: Long): Boolean {
        if (currentZone != PetZone.HOME || !roomsActive() || currentRoom != PetRoom.KITCHEN || roomDoorTo != null) return false
        val id = when {
            fridgeOpenUntilMs in 1L..nowMs -> RoomBehaviors.FRIDGE_CLOSE
            ovenOnUntilMs in 1L..nowMs -> RoomBehaviors.OVEN_OFF
            else -> return false
        }
        if (!furnitureVisibleFor(id)) {
            // Hidden behind notification icons: nothing to walk to, it simply is closed / off again.
            if (id == RoomBehaviors.FRIDGE_CLOSE) fridgeOpenUntilMs = 0L else ovenOnUntilMs = 0L
            return false
        }
        val def = director.getBehaviorById(id, nowMs, respectCooldown = false) ?: return false
        startAmbientBehavior(def, nowMs)
        state = if (waypoints.isNotEmpty()) PetState.MOVING_TO_TARGET else def.targetState
        return true
    }

    /** Room-bound activities happen at their piece of furniture (table [RoomActivities]). */
    private fun furnitureFor(id: String): RoomFurniture? = RoomActivities.of(id)?.piece

    /**
     * Dec. 2026: pieces the pet is using right now (arrived at them, not walking): its seat or bed, the furniture of
     * a room activity, the TV while watching, the jar when it brings a find. These are drawn fully opaque.
     */
    private fun furnitureInUse(room: PetRoom, activeId: String?, tvOn: Boolean): Set<RoomFurniture> {
        if (currentZone != PetZone.HOME || pendingArrivalBehavior != null || waypoints.isNotEmpty()) return emptySet()
        val used = mutableSetOf<RoomFurniture>()
        if ((state == PetState.SLEEPING || state == PetState.NAP_SLEEPING) && room == PetRoom.BEDROOM) {
            used += FurnitureSeats.SLEEP.piece
        }
        activeId?.let(::furnitureFor)?.let { used += it }
        if (activeId == ZoneBehaviors.HOME_FIND) used += RoomFurniture.JAR
        if (tvOn) used += RoomFurniture.TV_LOWBOARD
        return used
    }

    private fun buildRoomSnapshot(nowMs: Long): ZoneRoomSnapshot? {
        // A live chip (music, call, timer, navigation) covers the left zone: the flat disappears until it is gone.
        if (!roomsActive() || liveChipShown) return null
        updateRoomInteractions(nowMs)
        val room = displayedRoom(nowMs)
        val steps = home.inventory.upgradeSteps
        val activeId = activeBehavior?.id
        val placement = roomLayout(room)
        // At the TV itself it lights up when the pet reaches the switch, from the couch right away.
        val tvOn = room == PetRoom.LIVING && activeId in FurnitureSeats.TV_BEHAVIORS && pendingArrivalBehavior == null &&
            nowMs - behaviorStartedMs >= (RoomBehaviors.SWITCH_AT_MS[activeId] ?: 0L)
        val inUse = furnitureInUse(room, activeId, tvOn)
        val furniture = placement.pieces.map { placed ->
            ZoneFurniture(
                piece = placed.piece,
                x = placed.x,
                dy = placed.dy,
                widthUnits = placed.widthUnits,
                level = RoomFurniture.levelFor(placed.piece, steps),
                open = (placed.piece == RoomFurniture.FRIDGE &&
                    (activeId == RoomBehaviors.KITCHEN_FRIDGE || (fridgeOpenUntilMs > 0L && room == PetRoom.KITCHEN))) ||
                    (placed.piece == RoomFurniture.TV_LOWBOARD && tvOn),
                inUse = placed.piece in inUse
            )
        }
        val door = roomDoor?.frame(nowMs)?.door
        val nightLight = room == PetRoom.BEDROOM && nightLightOnAtMs > 0L
        val bathFoam = room == PetRoom.BATH && activeId == RoomBehaviors.BATH_FOAM
        val ovenOn = room == PetRoom.KITCHEN && ovenOnUntilMs > 0L
        // Only animated rooms tick (glow, foam, oven); a still room keeps the overlay from redrawing.
        val animated = nightLight || bathFoam || tvOn || ovenOn
        return ZoneRoomSnapshot(
            room = room,
            furniture = furniture,
            unit = placement.unit,
            jarItems = home.inventory.items.sortedBy { it.foundAtMs }.map { it.kind },
            nightLight = nightLight,
            bathFoam = bathFoam,
            tick = if (animated) ((nowMs / 160L) % 10_000L).toInt() else 0,
            door = door,
            stripLeft = geometry.homeZoneBaseMinX(),
            stripRight = geometry.homeZoneMaxX() + petSizePx,
            idleAlpha = (settings.furnitureOpacityPercent.coerceIn(0, 100) * 255 / 100),
            lampLevel = lampLevel,
            nightLightRed = nightLightRed,
            ovenOn = ovenOn,
            // Slow and never a reason to render: while the pet sleeps the lights simply stay as they are.
            treeLights = if (furniture.any { it.piece == RoomFurniture.CHRISTMAS_TREE }) ((nowMs / 2_000L) % 2L).toInt() else 0
        )
    }

    private fun buildRoomDoorSnapshot(
        anim: RoomDoorAnimator,
        nowMs: Long,
        mood: DailyMood,
        baseZoneOverlay: ZoneOverlaySnapshot
    ): PetRenderSnapshot {
        val f = anim.frame(nowMs)
        return PetRenderSnapshot(
            xPx = f.x,
            yPx = f.y,
            alphaMultiplier = 1f,
            visible = true,
            touchable = false,
            loopMode = LoopMode.MOVING_60_FPS,
            frameIntervalMs = 16L,
            direction = f.direction,
            appearance = withActiveOutfit(PetAppearance(pose = f.pose, emotion = f.emotion)),
            state = PetState.ZONE_CROSSING,
            activeBehaviorId = "room_door_${anim.to.name.lowercase()}",
            dailyMood = mood,
            isNapMode = isNapMode,
            weatherCondition = currentWeather,
            zoneOverlay = baseZoneOverlay,
            cameraClip = f.clip
        )
    }

    /** Test run from the calibration card: change to [room] now (ignores dwell times). */
    /** Test run: switch straight to the seat's room (no door) and start [id] at its furniture. */
    private fun testSeat(id: String, nowMs: Long) {
        val seat = FurnitureSeats.forBehavior(id)
        // Dec. 2026: also the furniture interactions (lamp, oven, fridge, night light).
        val piece = furnitureFor(id)
        if (!roomsActive() || piece == null || piece.room !in PetRoom.HOME || currentZone != PetZone.HOME) {
            triggerEmote(PetEmote.QUESTION, nowMs, 1_500L)
            return
        }
        if (!roomInitialized) snapRoom(nowMs)
        if (currentRoom != piece.room) {
            currentRoom = piece.room
            currentRoomReason = RoomPlanner.Reason.DEFAULT
            roomEnteredAtMs = nowMs
        }
        activeReaction = null
        val def = director.getBehaviorById(id, nowMs, respectCooldown = false)
        if (def == null || (seat != null && seatStandX(seat) == null)) {
            triggerEmote(PetEmote.QUESTION, nowMs, 1_500L)
            return
        }
        // Test run: oven and open fridge run out after 20 s, so the follow-up (food out / door shut) shows quickly.
        shortInteractionTimers = id == RoomBehaviors.OVEN_ON || id == RoomBehaviors.KITCHEN_FRIDGE
        if (id == RoomBehaviors.NIGHT_LIGHT_ON) nightLightOnAtMs = 0L
        startAmbientBehavior(def, nowMs)
    }

    private fun testRoomChange(room: PetRoom, nowMs: Long) {
        if (!roomsActive() || room !in PetRoom.HOME) {
            triggerEmote(PetEmote.QUESTION, nowMs, 1_500L)
            return
        }
        if (!roomInitialized) snapRoom(nowMs)
        if (room == currentRoom || currentZone != PetZone.HOME || !canStartPortalTransition() ||
            zoneCrossingTo != null || roomDoorTo != null
        ) {
            currentRoom = room
            currentRoomReason = RoomPlanner.Reason.DEFAULT
            roomEnteredAtMs = nowMs
            triggerEmote(PetEmote.STAR, nowMs, 1_800L)
            return
        }
        activeReaction = null
        startRoomChange(room, RoomPlanner.Reason.DEFAULT, nowMs)
    }

    private fun onNotificationIconPosted(packageName: String, nowMs: Long) {
        // An app that is open right now rarely leaves an icon behind.
        if (packageName == activePackage) return
        val isNew = notificationIcons.onNotificationPosted(packageName, nowMs)
        cachedIconCount = notificationIcons.iconCount(nowMs)
        if (!isNew ||
            currentZone != PetZone.HOME ||
            !geometry.hasHomeZone() ||
            geometry.isHomeCrowded() ||
            !canRunHomebaseTrigger(nowMs) ||
            isQuietMode ||
            portalPhase != OutfitPortalPhase.NONE ||
            zoneCrossingTo != null ||
            tiltBall.isActive ||
            zeroG.isActive ||
            miniVisitor.isActive ||
            invitation.isActive ||
            (activeReaction != null && nowMs < reactionEndsAtMs)
        ) {
            return
        }
        val id = if (random.nextFloat() < ICON_POKE_SHARE) ZoneBehaviors.ICON_POKE else ZoneBehaviors.ICON_SIT_BESIDE
        val def = director.getBehaviorById(id, nowMs, respectCooldown = false) ?: return
        activeBehavior = null
        startBehaviorAt(def, geometry.newestIconEdgeX(), PetDirection.LEFT, nowMs)
        lastIconPokeAtMs = nowMs
        quietAtCameraSinceMs = nowMs
        evaluateState(nowMs)
    }

    private fun returnHomeQuietlyAfterScreenOff() {
        if (currentZone != PetZone.LOOKOUT || !geometry.hasHomeZone()) return
        if (lookoutPurpose == LookoutPurpose.BATTERY ||
            lookoutPurpose == LookoutPurpose.CROWDED ||
            lookoutPurpose == LookoutPurpose.LIVE_CHIP
        ) return
        enterZone(PetZone.HOME, clockMs())
        currentX = cameraEdgeX()
        direction = towardCameraDirection()
    }

    fun computeCameraHomebase(): Triple<Float, Float, PetDirection> =
        Triple(cameraEdgeX(), statusBarAnchorY(), towardCameraDirection())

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

    // ---------------------------------------------------------------- zone geometry (see ZoneGeometry)

    fun minVisibleX(): Float = geometry.minVisibleX()

    fun maxVisibleX(): Float = geometry.maxVisibleX()

    fun minStatusBarZoneX(): Float = geometry.minStatusBarZoneX()

    fun maxStatusBarZoneX(): Float = geometry.maxStatusBarZoneX()

    fun centerStatusBarZoneX(): Float = geometry.centerStatusBarZoneX()

    fun rightZoneBoundaryLineX(): Float = geometry.rightZoneBoundaryLineX()

    fun statusBarFloorY(): Float = geometry.statusBarFloorY()

    private fun statusBarAnchorY(): Float = geometry.statusBarAnchorY()

    private fun hasHorizontalPatrolRoom(): Boolean = geometry.hasHorizontalPatrolRoom()

    private fun pickRandomZoneX(): Float {
        val minX = minStatusBarZoneX()
        val maxX = maxStatusBarZoneX()
        val span = (maxX - minX).coerceAtLeast(0f)
        if (span < 4f) return minX
        return clampZoneX(minX + random.nextFloat() * span)
    }

    fun minVisibleY(): Float = geometry.minVisibleY()

    fun maxVisibleY(): Float = geometry.maxVisibleY()

    private fun clampZoneX(x: Float): Float = geometry.clampZoneX(x)

    private fun clampY(y: Float): Float = geometry.clampY(y)

    private fun currentTimeSlot(): TimeOfDaySlot {
        val (h, m) = timeOfDayProvider()
        return BehaviorDirector.timeSlotFor(h, m)
    }

    private fun dpToPx(dp: Int, density: Float): Int = (dp * density + 0.5f).toInt()

    companion object {
        // Dec. 2026 „Möbel-Interaktionen“
        private const val OVEN_MIN_MS = 4L * 60_000L
        private const val OVEN_EXTRA_MS = 4L * 60_000L
        private const val OVEN_SELF_OFF_MS = 10L * 60_000L
        private const val FRIDGE_OPEN_MIN_MS = 2L * 60_000L
        private const val FRIDGE_OPEN_EXTRA_MS = 2L * 60_000L
        private const val NIGHT_LIGHT_MIN_ON_MS = 30L * 60_000L
        private const val TEST_TIMER_MS = 20_000L
        /** Recent touch/typing/scroll/voice: it prefers watching you over starting an own activity. */
        const val WATCH_USER_MS = 5_000L
        const val WATCH_INSTEAD_CHANCE = 0.7
        const val WATCH_RECHECK_MS = 3_000L
        /** After a usual-time first screen-on, the next unlock within this window gets the morning greeting. */
        private const val ROUTINE_GREETING_WINDOW_MS = 10L * 60_000L
        /** Minimum time at home before a non-urgent (casual/clock) visit to the lookout. */
        const val MIN_HOME_DWELL_MS = 2L * 60_000L
        /** Point 7: minimum stay in a room (anti-hectic); app-driven rooms (delivery → kitchen) may switch sooner. */
        const val MIN_ROOM_DWELL_MS = 10L * 60_000L
        const val MIN_ROOM_DWELL_APP_MS = 90_000L
        const val ROOM_PLAN_INTERVAL_MS = 20_000L
        /** Screen off at least this long → the room is simply the right one again when the pet is seen next. */
        const val ROOM_SNAP_AFTER_OFF_MS = 5L * 60_000L
        /** After screen-on the idle loop leaves a due alarm win to the unlock for this long. */
        private const val WIN_UNLOCK_GRACE_MS = 20_000L
        // Two zones (home / lookout)
        const val ZONE_CROSSING_INSIDE_MS = 450L
        const val CLOCK_CHECK_WINDOW_MINUTES = 2
        const val CLOCK_CHECK_RECENT_USE_MS = 3L * 60_000L
        /** On the balcony: share of its own balcony life, and the short pauses in between (idea 10). */
        const val BALCONY_LIFE_CHANCE = 0.75
        /** Longest stay outside for one break, and how long it stays after the cigarette. */
        const val BREAK_MAX_MS = 60_000L
        const val BREAK_LINGER_MS = 1_200L
        /** So long the fireworks wait for the pet to get outside. */
        const val FIREWORKS_WAIT_MS = 20_000L
        private val WARM_OUTFITS = setOf(PetOutfit.BEANIE, PetOutfit.WINTER_KNIT_HAT_SCARF, PetOutfit.SANTA_HAT)
        const val BALCONY_REST_MIN_MS = 2_000L
        const val BALCONY_REST_EXTRA_MS = 5_000L
        const val CLOCK_LOOKOUT_STAY_MS = 25_000L
        const val CLOCK_CHECK_THEN_STAY_MS = 14_000L
        const val CROWDED_LINGER_MS = 8_000L
        const val DRAGGED_LOOKOUT_STAY_MS = 45_000L
        /** After a live chip is gone (already debounced), the pet sits a moment before going home. */
        const val LIVE_CHIP_LINGER_MS = 4_000L
        const val CASUAL_LOOKOUT_FIRST_DELAY_MS = 3L * 60_000L
        const val CASUAL_LOOKOUT_MIN_GAP_MS = 4L * 60_000L
        const val CASUAL_LOOKOUT_EXTRA_GAP_MS = 5L * 60_000L
        const val CASUAL_LOOKOUT_CHANCE = 0.45
        const val CASUAL_LOOKOUT_MIN_STAY_MS = 20_000L
        const val CASUAL_LOOKOUT_EXTRA_STAY_MS = 25_000L
        const val ICON_POKE_SHARE = 0.6f
        const val ICON_POKE_REPLACES_REACTION_MS = 1_500L

        const val KEYBOARD_EXHAUSTION_MS = 15_000L
        const val READING_IDLE_DELAY_MS = 8_500L
        const val INACTIVITY_KNOCK_DELAY_MS = 150_000L       // 2.5 minutes quiet screen
        const val LATE_NIGHT_EMPATHY_INTERVAL_MS = 55_000L   // gentle blink/yawn between 01:00-05:00
        const val APP_CONTEXT_RETRIGGER_COOLDOWN_MS = 35_000L
        const val SPEN_AMBIENT_INTERVAL_MS = 22_000L
        const val DEFAULT_EMOTE_MS = 2_200L
        const val HORIZONTAL_SPEED_DP_SEC = 140f
        const val BALL_CHASE_SPEED_DP_SEC = 185f
        const val PATROL_SPEED_DP_SEC = 42f
        /** Calm strolls (audit 10): about a third of the normal pace. */
        const val STROLL_SPEED_DP_SEC = 46f
        const val LEFT_STROLL_FIRST_DELAY_MS = 60_000L
        const val LEFT_STROLL_MIN_GAP_MS = 2L * 60_000L
        const val LEFT_STROLL_EXTRA_GAP_MS = 2L * 60_000L
        const val MAPS_AMBIENT_INTERVAL_MS = 75_000L
        const val FAST_CHARGE_AMBIENT_INTERVAL_MS = 120_000L
        const val AIRPLANE_AMBIENT_INTERVAL_MS = 55_000L
        const val PRE_ACTION_GAZE_MS = 650L
        const val MESSENGER_WAIT_IDLE_DELAY_MS = 10_000L
        const val MESSENGER_WAIT_INTERVAL_MS = 45_000L
        const val DUST_PUFF_DURATION_MS = 280L
        const val PROP_TRANSITION_MS = 180L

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

        private val AIRBORNE_POSES = setOf(
            PetPose.HOP_STRETCH,
            PetPose.JUMPING_JACK_B,
            PetPose.HANDSTAND,
            PetPose.PORTAL_SHRINK_A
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
