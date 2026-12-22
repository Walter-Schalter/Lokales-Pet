package com.pixelpet.companion.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.pixelpet.companion.R
import com.pixelpet.companion.engine.BehaviorDirector
import com.pixelpet.companion.engine.DailyRoutine
import com.pixelpet.companion.engine.HomeKeeper
import com.pixelpet.companion.engine.FrameLimiter
import com.pixelpet.companion.engine.LoopMode
import com.pixelpet.companion.engine.PetEngine
import com.pixelpet.companion.engine.PetLiveStatus
import com.pixelpet.companion.engine.PetQuickCommand
import com.pixelpet.companion.engine.PetRenderSnapshot
import com.pixelpet.companion.engine.PetScreenBounds
import com.pixelpet.companion.engine.ZoneCalibration
import com.pixelpet.companion.state.PetPreferences
import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.state.PetWorldState
import com.pixelpet.companion.state.WorldSignal
import com.pixelpet.companion.state.ZoneCalibrationState
import com.pixelpet.companion.triggers.AudioAndVolumeTriggerMonitor
import com.pixelpet.companion.triggers.BatteryAndScreenTriggerMonitor
import com.pixelpet.companion.triggers.BluetoothAudioTriggerMonitor
import com.pixelpet.companion.triggers.CameraAndTorchTriggerMonitor
import com.pixelpet.companion.triggers.ConnectivityTriggerMonitor
import com.pixelpet.companion.triggers.DailyEventTracker
import com.pixelpet.companion.triggers.LightTriggerMonitor
import com.pixelpet.companion.triggers.LowBatteryNotice
import com.pixelpet.companion.triggers.MicRecordingTriggerMonitor
import com.pixelpet.companion.triggers.NotificationBurstTracker
import com.pixelpet.companion.triggers.ReunionTriggerTracker
import com.pixelpet.companion.triggers.RingerAndDndTriggerMonitor
import com.pixelpet.companion.triggers.SPenTriggerMonitor
import com.pixelpet.companion.triggers.ScrollTracker
import com.pixelpet.companion.triggers.ShakeTriggerMonitor
import com.pixelpet.companion.triggers.TriggerEvent
import com.pixelpet.companion.triggers.WeatherTriggerMonitor
import com.pixelpet.companion.ui.MainActivity
import com.pixelpet.companion.ui.PetActionBarController
import com.pixelpet.companion.ui.PetView
import com.pixelpet.companion.ui.StatusBarZoneOverlayView
import java.time.LocalDate
import java.util.Calendar
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Foreground overlay service managing WindowManager placement, strict touch pass-through,
 * 60 FPS / low-FPS / 0-FPS lifecycle separation, floating Action Bar, and decoupled triggers.
 */
class PetOverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val choreographer: Choreographer by lazy { Choreographer.getInstance() }

    private lateinit var preferences: PetPreferences
    private lateinit var windowManager: WindowManager
    private lateinit var petEngine: PetEngine
    private lateinit var actionBarController: PetActionBarController

    private var petView: PetView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var zoneOverlayView: StatusBarZoneOverlayView? = null
    private var zoneLayoutParams: WindowManager.LayoutParams? = null
    private var activeWindowManager: WindowManager? = null
    private var activeWindowType: Int = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    private var currentSettings: PetSettings = PetSettings()
    private var isScreenOn: Boolean = true
    private var isOverlayAttached: Boolean = false

    /** Time for the engine; stands still while the shade hides the pet, see [setHiddenByShade]. */
    private val petClock = FreezableClock { SystemClock.uptimeMillis() }
    private val hiddenByShade: Boolean get() = petClock.isFrozen
    private var currentSideGutterPx: Int = 0
    private var cachedScreenBounds: PetScreenBounds? = null
    private var lastSyncedStatus: PetLiveStatus? = null

    private var calibrationVisible = false
    private var calibrationAlpha = 0f
    private var calibrationFadeStep = 0
    private val calibrationDelayRunnable = Runnable { startCalibrationFadeOut() }
    private val calibrationFadeRunnable = object : Runnable {
        override fun run() {
            calibrationFadeStep++
            val nextAlpha = (1f - calibrationFadeStep / 6f).coerceIn(0f, 1f)
            calibrationAlpha = nextAlpha
            zoneOverlayView?.updateCalibration(visible = nextAlpha > 0f, alpha = nextAlpha)
            if (nextAlpha > 0f) {
                mainHandler.postDelayed(this, 45L)
            } else {
                calibrationVisible = false
                syncZoneOverlayWindowVisibility()
            }
        }
    }

    // Decoupled triggers
    private lateinit var batteryAndScreenMonitor: BatteryAndScreenTriggerMonitor
    private lateinit var audioAndVolumeMonitor: AudioAndVolumeTriggerMonitor
    private lateinit var shakeMonitor: ShakeTriggerMonitor
    private lateinit var cameraAndTorchMonitor: CameraAndTorchTriggerMonitor
    private lateinit var bluetoothAudioMonitor: BluetoothAudioTriggerMonitor
    private lateinit var connectivityMonitor: ConnectivityTriggerMonitor
    private lateinit var ringerAndDndMonitor: RingerAndDndTriggerMonitor
    private lateinit var sPenMonitor: SPenTriggerMonitor
    private lateinit var micMonitor: MicRecordingTriggerMonitor
    private lateinit var weatherMonitor: WeatherTriggerMonitor
    private lateinit var lightMonitor: LightTriggerMonitor
    private lateinit var dailyEventTracker: DailyEventTracker
    private lateinit var reunionTracker: ReunionTriggerTracker
    private val scrollTracker = ScrollTracker()
    private val notificationBurstTracker = NotificationBurstTracker()

    private var choreographerActive = false
    private var lowFpsScheduled = false
    private var wakeTimerScheduled = false
    private var currentLoopMode: LoopMode = LoopMode.STOPPED_0_FPS
    private var currentFrameIntervalMs: Long = 180L

    private val preferenceListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            applyLoadedSettings(preferences.loadSettings())
        }

    private val frameLimiter = FrameLimiter()

    private val choreographerCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            choreographerActive = false
            if (!isOverlayAttached || !isScreenOn || hiddenByShade || PetWorldState.paused.value) {
                return
            }
            if (!frameLimiter.shouldRender(frameTimeNanos)) {
                choreographerActive = true
                choreographer.postFrameCallback(this)
                return
            }
            val snapshot = petEngine.tick(petClock.now())
            applyRenderSnapshot(snapshot)
            scheduleLoopForSnapshot(snapshot)
        }
    }

    private val lowFpsRunnable = Runnable {
        lowFpsScheduled = false
        if (!isOverlayAttached || !isScreenOn || hiddenByShade || PetWorldState.paused.value) {
            return@Runnable
        }
        val snapshot = petEngine.tick(petClock.now())
        applyRenderSnapshot(snapshot)
        scheduleLoopForSnapshot(snapshot)
    }

    private val wakeRunnable = Runnable {
        wakeTimerScheduled = false
        if (!isOverlayAttached || !isScreenOn || hiddenByShade || PetWorldState.paused.value) {
            return@Runnable
        }
        val snapshot = petEngine.tick(petClock.now())
        applyRenderSnapshot(snapshot)
        scheduleLoopForSnapshot(snapshot)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        preferences = PetPreferences(this)
        windowManager = getSystemService(WindowManager::class.java)
        dailyEventTracker = DailyEventTracker(
            loadLastGiftDateIso = { preferences.getLastGiftDateIso() },
            saveLastGiftDateIso = { preferences.setLastGiftDateIso(it) },
            loadLastVisitorDateIso = { preferences.getLastVisitorDateIso() },
            saveLastVisitorDateIso = { preferences.setLastVisitorDateIso(it) },
            loadLastVisitorKind = { preferences.getLastVisitorKind() },
            saveLastVisitorKind = { preferences.setLastVisitorKind(it) },
            loadLastMorningSyncDateIso = { preferences.getLastMorningSyncDateIso() },
            saveLastMorningSyncDateIso = { preferences.setLastMorningSyncDateIso(it) }
        )
        reunionTracker = ReunionTriggerTracker(
            loadLastScreenOffEpochMs = { preferences.getLastScreenOffEpochMs() },
            saveLastScreenOffEpochMs = { preferences.setLastScreenOffEpochMs(it) },
            loadLastScreenOffDateIso = { preferences.getLastScreenOffDateIso() },
            saveLastScreenOffDateIso = { preferences.setLastScreenOffDateIso(it) },
            loadLastMorningReunionDateIso = { preferences.getLastMorningReunionDateIso() },
            saveLastMorningReunionDateIso = { preferences.setLastMorningReunionDateIso(it) }
        )
        petEngine = PetEngine(
            clockMs = { petClock.now() },
            dailyEventTracker = dailyEventTracker,
            home = HomeKeeper(
                load = { preferences.getHomeInventoryRaw() },
                save = { preferences.setHomeInventoryRaw(it) }
            ),
            routine = DailyRoutine(
                load = { preferences.getRoutineLogRaw() },
                save = { preferences.setRoutineLogRaw(it) },
                mayLearn = { currentSettings.routineLearningEnabled && !PetWorldState.paused.value }
            ),
            lowBattery = LowBatteryNotice(
                load = { preferences.wasLowBatteryNoticed() },
                save = { preferences.setLowBatteryNoticed(it) }
            )
        )

        // Not in observeWorldState: "Vergessen" must reach the engine for as long as the service exists.
        serviceScope.launch {
            PetWorldState.forgetRoutineRequests.collect { petEngine.forgetRoutine() }
        }

        val powerManager = getSystemService(PowerManager::class.java)
        isScreenOn = powerManager?.isInteractive ?: true

        ensureNotificationChannel()

        batteryAndScreenMonitor = BatteryAndScreenTriggerMonitor(this, ::handleTriggerEvent)
        audioAndVolumeMonitor = AudioAndVolumeTriggerMonitor(this, ::handleTriggerEvent)
        shakeMonitor = ShakeTriggerMonitor(this, ::handleTriggerEvent)
        cameraAndTorchMonitor = CameraAndTorchTriggerMonitor(this, ::handleTriggerEvent)
        bluetoothAudioMonitor = BluetoothAudioTriggerMonitor(this, ::handleTriggerEvent)
        connectivityMonitor = ConnectivityTriggerMonitor(this, ::handleTriggerEvent)
        ringerAndDndMonitor = RingerAndDndTriggerMonitor(this, ::handleTriggerEvent)
        sPenMonitor = SPenTriggerMonitor(this, ::handleTriggerEvent)
        micMonitor = MicRecordingTriggerMonitor(this, ::handleTriggerEvent)
        weatherMonitor = WeatherTriggerMonitor(
            context = this,
            preferences = preferences,
            onTrigger = ::handleTriggerEvent
        )
        lightMonitor = LightTriggerMonitor(
            context = this,
            isEveningOrNightProvider = {
                val cal = Calendar.getInstance()
                val slot = BehaviorDirector.timeSlotFor(
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE)
                )
                (currentSettings.nightModeEnabled && slot == com.pixelpet.companion.engine.TimeOfDaySlot.NIGHT) ||
                    cal.get(Calendar.HOUR_OF_DAY) >= 20 ||
                    cal.get(Calendar.HOUR_OF_DAY) < 6
            },
            onTrigger = ::handleTriggerEvent
        )
        actionBarController = PetActionBarController(
            context = this,
            windowHostProvider = {
                resolveTargetWindowHost()
                    ?: (windowManager to WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
            },
            onDispatchCommand = { cmd -> executeQuickCommandSynced(cmd) },
            statusProvider = { PetWorldState.liveStatus.value }
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                if (::actionBarController.isInitialized) {
                    actionBarController.dismiss()
                }
                preferences.setOverlayDesiredActive(false)
                stopOverlayCleanly()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_TOGGLE_PET -> {
                val nextPaused = !preferences.isPetPaused()
                if (nextPaused && ::actionBarController.isInitialized) {
                    actionBarController.dismiss()
                }
                preferences.setPetPaused(nextPaused)
                PetWorldState.setPaused(nextPaused)
                petEngine.setPaused(nextPaused)
                if (!isOverlayAttached) {
                    if (!ensureOverlayStarted()) return START_NOT_STICKY
                } else {
                    refreshForegroundNotification()
                    updateSensorActivation()
                    refreshRenderNow()
                    PetTileService.requestTileUpdate(this)
                }
                return START_STICKY
            }

            else -> {
                if (!ensureOverlayStarted()) {
                    return START_NOT_STICKY
                }
                return START_STICKY
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!isOverlayAttached) return
        petEngine.updateScreenBounds(readScreenBounds())
        refreshRenderNow()
    }

    override fun onDestroy() {
        stopOverlayCleanly()
        if (::lightMonitor.isInitialized) {
            runCatching { lightMonitor.stop() }
        }
        if (::weatherMonitor.isInitialized) {
            runCatching { weatherMonitor.stop() }
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun resolveTargetWindowHost(): Pair<WindowManager, Int>? {
        val accWm = PetAccessibilityService.currentWindowManager()
        if (accWm != null) {
            return accWm to WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        }
        if (Settings.canDrawOverlays(this)) {
            return windowManager to WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }
        return null
    }

    private fun ensureOverlayStarted(): Boolean {
        val host = resolveTargetWindowHost()
        if (host == null) {
            PetWorldState.setOverlayRunning(false)
            PetTileService.requestTileUpdate(this)
            stopSelf()
            return false
        }

        val initialPaused = preferences.isPetPaused()
        currentSettings = preferences.loadSettings()
        PetWorldState.updateSettings(currentSettings)
        PetWorldState.setPaused(initialPaused)
        PetWorldState.setOverlayRunning(true)
        preferences.setOverlayDesiredActive(true)

        val notification = buildNotification(isPaused = initialPaused)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (!isOverlayAttached) {
            attachOverlayWindow(host.first, host.second)
            preferences.registerListener(preferenceListener)
            batteryAndScreenMonitor.start()
            sPenMonitor.start()
            observeWorldState()
        } else {
            maybeMigrateOverlayHost()
        }

        petEngine.updateSettings(currentSettings)
        petEngine.updateScreenBounds(readScreenBounds())
        petEngine.setPaused(initialPaused)
        petEngine.onTrigger(TriggerEvent.ScreenPowerChanged(isScreenOn))

        updateSensorActivation()
        refreshRenderNow()
        PetTileService.requestTileUpdate(this)
        return true
    }

    private fun attachOverlayWindow(targetWm: WindowManager, windowType: Int) {
        val density = resources.displayMetrics.density
        val sizePx = (currentSettings.sizeDp * density + 0.5f).toInt().coerceAtLeast(24)
        val sideGutterPx = ((sizePx * 9f) / 24f).roundToInt().coerceAtLeast(10)
        currentSideGutterPx = sideGutterPx

        val view = PetView(this).apply {
            windowOriginProvider = {
                val p = this@PetOverlayService.layoutParams
                ((p?.x ?: 0) + currentSideGutterPx) to (p?.y ?: 0)
            }
            interactionListener = object : PetView.PetInteractionListener {
                override fun onTouchDown() {
                    petEngine.onTouchDown()
                }

                override fun onPetted() {
                    petEngine.onPetted()
                    refreshRenderNow()
                }

                override fun onDragStarted() {
                    petEngine.onDragStarted()
                    refreshRenderNow()
                }

                override fun onDragMoved(newXPx: Float, newYPx: Float) {
                    petEngine.onDragMoved(newXPx, newYPx)
                    val snap = petEngine.currentSnapshot(petClock.now())
                    applyRenderSnapshot(snap)
                }

                override fun onDragEnded(throwVxPxPerSec: Float, throwVyPxPerSec: Float) {
                    petEngine.onDragEnded()
                    refreshRenderNow()
                }

                override fun onTapped() {
                    petEngine.onTapped()
                    refreshRenderNow()
                }
            }
        }

        val initialFlags = computeOverlayFlags(touchable = false)
        val params = WindowManager.LayoutParams(
            sizePx + 2 * sideGutterPx,
            sizePx,
            windowType,
            initialFlags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val zoneView = StatusBarZoneOverlayView(this).apply {
            visibility = View.GONE
        }
        val zoneHeight = computeZoneOverlayHeightPx(readScreenBounds())
        val zoneParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            zoneHeight,
            windowType,
            computeOverlayFlags(touchable = false),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        // The zone overlay (rooms, furniture, effects) is added first so it lies BELOW the pet window.
        targetWm.addView(zoneView, zoneParams)
        zoneOverlayView = zoneView
        zoneLayoutParams = zoneParams

        if (hiddenByShade) view.visibility = View.GONE
        targetWm.addView(view, params)
        petView = view
        layoutParams = params

        activeWindowManager = targetWm
        activeWindowType = windowType
        isOverlayAttached = true
    }

    private fun detachOverlayViews() {
        val currentWm = activeWindowManager ?: windowManager
        zoneOverlayView?.let { zv ->
            runCatching { currentWm.removeViewImmediate(zv) }
            zv.release()
        }
        zoneOverlayView = null
        zoneLayoutParams = null
        petView?.let { v ->
            runCatching { currentWm.removeViewImmediate(v) }
            v.release()
        }
        petView = null
        layoutParams = null
        activeWindowManager = null
        isOverlayAttached = false
    }

    private fun maybeMigrateOverlayHost() {
        if (!isOverlayAttached) return
        val target = resolveTargetWindowHost()
        if (target == null) {
            stopOverlayCleanly()
            stopSelf()
            return
        }
        val (targetWm, targetType) = target
        if (targetType == activeWindowType && targetWm === activeWindowManager) {
            return
        }
        if (::actionBarController.isInitialized) {
            actionBarController.dismiss()
        }
        detachOverlayViews()
        attachOverlayWindow(targetWm, targetType)
        if (calibrationVisible) {
            zoneOverlayView?.updateCalibration(visible = true, alpha = calibrationAlpha)
        }
    }

    private fun stopOverlayCleanly() {
        petClock.resume()
        cancelAllLoops()
        cancelCalibrationTimers()
        if (::actionBarController.isInitialized) {
            actionBarController.dismiss()
        }
        if (isOverlayAttached) {
            runCatching { preferences.unregisterListener(preferenceListener) }
            runCatching { batteryAndScreenMonitor.stop() }
            runCatching { audioAndVolumeMonitor.stop() }
            runCatching { shakeMonitor.stop() }
            runCatching { cameraAndTorchMonitor.stop() }
            runCatching { bluetoothAudioMonitor.stop() }
            runCatching { connectivityMonitor.stop() }
            runCatching { ringerAndDndMonitor.stop() }
            runCatching { sPenMonitor.stop() }
            runCatching { micMonitor.stop() }
            if (::lightMonitor.isInitialized) {
                runCatching { lightMonitor.stop() }
            }
            if (::weatherMonitor.isInitialized) {
                runCatching {
                    weatherMonitor.updateState(
                        enabled = currentSettings.liveWeatherEnabled,
                        latitude = currentSettings.weatherLat,
                        longitude = currentSettings.weatherLon,
                        isScreenOn = false,
                        isPaused = true
                    )
                }
            }
            detachOverlayViews()
        }
        scrollTracker.reset()
        notificationBurstTracker.reset()
        PetWorldState.setOverlayRunning(false)
        PetTileService.requestTileUpdate(this)
    }

    private fun observeWorldState() {
        serviceScope.launch {
            PetWorldState.paused.collectLatest { isPaused ->
                if (!isOverlayAttached) return@collectLatest
                if (preferences.isPetPaused() != isPaused) {
                    preferences.setPetPaused(isPaused)
                }
                if (isPaused && ::actionBarController.isInitialized) {
                    actionBarController.dismiss()
                }
                petEngine.setPaused(isPaused)
                refreshForegroundNotification()
                updateSensorActivation()
                refreshRenderNow()
                PetTileService.requestTileUpdate(this@PetOverlayService)
            }
        }

        serviceScope.launch {
            PetWorldState.accessibilityWorld.collectLatest { world ->
                setHiddenByShade(world.isShadeOpen && isScreenOn)
                petEngine.updateAccessibilityWorld(
                    packageName = world.activePackageName,
                    category = world.appCategory,
                    keyboard = world.keyboardBounds,
                    ledge = world.focusedLedge,
                    passwordFocused = world.isPasswordFieldFocused,
                    fullscreenApp = world.isFullscreenApp,
                    portraitVideoApp = world.isPortraitVideoApp
                )
                maybeMigrateOverlayHost()
                refreshRenderNow()
            }
        }

        serviceScope.launch {
            PetWorldState.signals.collect { signal ->
                when (signal) {
                    is WorldSignal.TypingImpulse -> {
                        petEngine.onTrigger(TriggerEvent.TypingImpulse)
                        refreshRenderUnlessAnimating()
                    }

                    is WorldSignal.ScrollImpulse -> {
                        petEngine.onTrigger(TriggerEvent.ScrollActivity)
                        val cadence = scrollTracker.recordScrollCadence(signal.uptimeMs, signal.deltaYPx)
                        if (cadence.longScrollTriggered) {
                            petEngine.onTrigger(TriggerEvent.LongScrollDetected)
                        }
                        if (cadence.steadyReadTriggered) {
                            petEngine.onTrigger(TriggerEvent.SteadyScrollRead)
                        }
                        if (cadence.fastFlingTriggered) {
                            petEngine.onTrigger(TriggerEvent.FastFlingScroll)
                        }
                        refreshRenderUnlessAnimating()
                    }

                    is WorldSignal.TypingRhythmPulse -> {
                        petEngine.onTrigger(TriggerEvent.TypingRhythmDetected(signal.kind))
                        refreshRenderNow()
                    }

                    is WorldSignal.NotificationPulse -> {
                        signal.iconPackage?.let { iconPkg ->
                            signal.liveChipKind?.let { kind ->
                                petEngine.onTrigger(TriggerEvent.LiveChipNotification(iconPkg, kind))
                            }
                            petEngine.onTrigger(TriggerEvent.NotificationIconPosted(iconPkg))
                        }
                        val decision = notificationBurstTracker.onNotificationEvent(signal.uptimeMs)
                        if (decision.shouldTrigger) {
                            petEngine.onTrigger(TriggerEvent.NotificationArrived(decision.isBurst))
                            refreshRenderNow()
                        }
                    }

                    is WorldSignal.ScreenshotPulse -> {
                        petEngine.onTrigger(TriggerEvent.ScreenshotTaken)
                        refreshRenderNow()
                    }

                    is WorldSignal.MediaTrackPulse -> {
                        petEngine.onTrigger(TriggerEvent.MediaTrackChanged)
                        refreshRenderNow()
                    }

                    is WorldSignal.ClipboardPulse -> {
                        petEngine.onTrigger(TriggerEvent.ClipboardVisualAction(isPaste = signal.isPaste))
                        refreshRenderNow()
                    }

                    is WorldSignal.AlarmDismissedPulse -> {
                        petEngine.onTrigger(TriggerEvent.MorningAlarmDismissed)
                        refreshRenderNow()
                    }

                    is WorldSignal.AlarmAlertPulse -> {
                        petEngine.onTrigger(TriggerEvent.AlarmAlertShown)
                    }
                }
            }
        }

        serviceScope.launch {
            PetWorldState.openActionBarRequests.collect {
                if (!isOverlayAttached || !isScreenOn) return@collect
                val bounds = readScreenBounds()
                val status = petEngine.liveStatus(petClock.now())
                PetWorldState.updateLiveStatus(status)
                if (actionBarController.isShowing()) {
                    actionBarController.dismiss()
                } else {
                    actionBarController.show(bounds.safeTopPx, status)
                }
            }
        }

        serviceScope.launch {
            PetWorldState.liveChipNotifications.collect { chips ->
                petEngine.updateLiveChipNotifications(chips)
            }
        }

        serviceScope.launch {
            PetWorldState.notificationPackages.collect { packages ->
                petEngine.updateNotificationPackages(packages)
                refreshRenderNow()
            }
        }

        serviceScope.launch {
            PetWorldState.quickCommands.collect { command ->
                executeQuickCommandSynced(command)
            }
        }

        serviceScope.launch {
            PetWorldState.zoneCalibration.collectLatest { calibration ->
                if (!isOverlayAttached) return@collectLatest
                handleZoneCalibrationChanged(calibration)
            }
        }
    }

    private fun handleZoneCalibrationChanged(calibration: ZoneCalibrationState) {
        if (calibration.lastInteractionUptimeMs == 0L && !calibration.isDragging) return
        val preview = calibration.settings
        if (preview != null && !ZoneCalibration.sameCalibration(currentSettings, preview)) {
            currentSettings = ZoneCalibration.copyCalibration(preview, currentSettings)
            petEngine.updateSettings(currentSettings)
        }
        val showLines = ZoneCalibration.shouldShowLines(
            isDragging = calibration.isDragging,
            lastInteractionMs = calibration.lastInteractionUptimeMs,
            nowMs = SystemClock.uptimeMillis(),
            screenOn = isScreenOn
        )
        if (!showLines) {
            hideCalibrationLines()
            return
        }
        cancelCalibrationTimers()
        calibrationVisible = true
        calibrationAlpha = 1f
        zoneOverlayView?.updateCalibration(visible = true, alpha = 1f, line = calibration.activeLine)
        refreshRenderNow()
        syncZoneOverlayWindowVisibility()
        if (!calibration.isDragging) {
            // Released or a +/- tap: keep the lines a moment so the user can check them, then fade.
            mainHandler.postDelayed(calibrationDelayRunnable, ZoneCalibration.LINES_HOLD_MS)
        }
    }

    private fun startCalibrationFadeOut() {
        calibrationFadeStep = 0
        mainHandler.removeCallbacks(calibrationFadeRunnable)
        mainHandler.post(calibrationFadeRunnable)
    }

    /** Also clears the lines in the view itself; stopping the timers alone would leave them standing. */
    private fun hideCalibrationLines() {
        cancelCalibrationTimers()
        zoneOverlayView?.updateCalibration(visible = false, alpha = 0f, line = null)
        syncZoneOverlayWindowVisibility()
    }

    private fun cancelCalibrationTimers() {
        mainHandler.removeCallbacks(calibrationDelayRunnable)
        mainHandler.removeCallbacks(calibrationFadeRunnable)
        calibrationVisible = false
        calibrationAlpha = 0f
    }

    private fun computeZoneOverlayHeightPx(rawBounds: PetScreenBounds): Int {
        val bounds = ZoneCalibration.calibrate(rawBounds, currentSettings)
        val petSizePx = (currentSettings.sizeDp * bounds.density + 0.5f).toInt().coerceAtLeast(24)
        val anchorBottom = if (bounds.hasCameraCutout && bounds.cameraCutoutBottomPx > 0) {
            bounds.cameraCutoutBottomPx + (4f * bounds.density).roundToInt()
        } else {
            bounds.safeTopPx + petSizePx + (4f * bounds.density).roundToInt()
        }
        return maxOf(bounds.safeTopPx, anchorBottom, petSizePx + (12f * bounds.density).roundToInt())
    }

    private fun refreshZoneOverlayMetrics(snapshot: PetRenderSnapshot) {
        val zv = zoneOverlayView ?: return
        val density = resources.displayMetrics.density
        val sizePx = (currentSettings.sizeDp * density + 0.5f).toInt().coerceAtLeast(24)
        val (zoneMinX, zoneMaxX) = petEngine.zoneBoundsX()
        zv.updateMetrics(
            density = density,
            petSizePx = sizePx,
            petFloorYPx = petEngine.statusBarFloorY(),
            minZoneXPx = zoneMinX,
            maxZoneXPx = zoneMaxX,
            guides = petEngine.calibrationGuides(),
            cameraEdgeXPx = petEngine.cameraSideSpriteEdgeX(),
            cameraOnRight = petEngine.cameraOnRight()
        )
    }

    private fun syncZoneOverlayWindowVisibility() {
        val zv = zoneOverlayView ?: return
        val shouldShow = isOverlayAttached && isScreenOn && !hiddenByShade && (!PetWorldState.paused.value || calibrationVisible) && zv.hasAnythingToDraw()
        val targetVis = if (shouldShow) View.VISIBLE else View.GONE
        if (zv.visibility != targetVis) {
            zv.visibility = targetVis
        }
    }

    private fun executeQuickCommandSynced(command: PetQuickCommand) {
        if (!isOverlayAttached) return
        if (PetWorldState.paused.value) {
            preferences.setPetPaused(false)
            PetWorldState.setPaused(false)
            petEngine.setPaused(false)
            refreshForegroundNotification()
            updateSensorActivation()
        }
        petEngine.executeQuickCommand(command)
        refreshRenderNow()
        PetTileService.requestTileUpdate(this)
    }

    private fun handleTriggerEvent(event: TriggerEvent) {
        if (!isOverlayAttached) return
        when (event) {
            is TriggerEvent.ScreenPowerChanged -> {
                isScreenOn = event.isScreenOn
                // Display off closes the shade; the window list may only say so after the next unlock.
                if (!isScreenOn) PetWorldState.clearShadeOpen()
                setHiddenByShade(isScreenOn && PetWorldState.accessibilityWorld.value.isShadeOpen)
                if (!isScreenOn && !PetWorldState.paused.value) {
                    reunionTracker.onScreenOff(System.currentTimeMillis())
                }
                petEngine.onTrigger(event)
                updateSensorActivation()
                if (!isScreenOn) {
                    if (::actionBarController.isInitialized) {
                        actionBarController.dismiss()
                    }
                    cancelAllLoops()
                    hideCalibrationLines()
                    applyRenderSnapshot(petEngine.currentSnapshot(petClock.now()))
                } else {
                    petEngine.updateScreenBounds(readScreenBounds())
                    refreshRenderNow()
                    PetAccessibilityService.currentInstance()?.recheckWindows()
                }
            }

            TriggerEvent.UnlockPresent -> {
                PetAccessibilityService.currentInstance()?.recheckWindows()
                val cal = Calendar.getInstance()
                val isReunion = !PetWorldState.paused.value && reunionTracker.onUnlock(
                    epochMs = System.currentTimeMillis(),
                    today = LocalDate.now(),
                    localHour = cal.get(Calendar.HOUR_OF_DAY)
                )
                petEngine.onTrigger(if (isReunion) TriggerEvent.ReunionUnlock else event)
                refreshRenderNow()
            }

            else -> {
                petEngine.onTrigger(event)
                refreshRenderNow()
            }
        }
    }

    private fun applyLoadedSettings(newSettings: PetSettings) {
        currentSettings = newSettings
        PetWorldState.updateSettings(newSettings)
        petEngine.updateSettings(newSettings)
        updateSensorActivation()
        refreshRenderNow()
    }

    private fun updateSensorActivation() {
        val activeDisplay = isOverlayAttached && isScreenOn && !PetWorldState.paused.value
        val triggersOn = activeDisplay && currentSettings.homebaseTriggersEnabled
        val ballGameActive = ::petEngine.isInitialized && petEngine.isBallGameActive()
        shakeMonitor.updateActive(
            listenShake = activeDisplay && currentSettings.shakeReactionEnabled,
            listenTilt = triggersOn,
            listenStillness = triggersOn && currentSettings.hydrationReminderEnabled,
            listenBallTilt = activeDisplay && ballGameActive,
            listenRocking = activeDisplay && (currentSettings.shakeReactionEnabled || currentSettings.homebaseTriggersEnabled)
        )
        // Also with the display off: a voice message may go on there.
        if (isOverlayAttached && currentSettings.micRecordingEnabled && !PetWorldState.paused.value) {
            micMonitor.start()
        } else {
            micMonitor.stop()
        }
        audioAndVolumeMonitor.updateActive(
            activeDisplay && (currentSettings.musicHeadphonesEnabled || currentSettings.homebaseTriggersEnabled)
        )
        cameraAndTorchMonitor.updateActive(triggersOn)
        bluetoothAudioMonitor.updateActive(triggersOn)
        connectivityMonitor.updateActive(triggersOn)
        ringerAndDndMonitor.updateActive(triggersOn)
        if (::lightMonitor.isInitialized) {
            lightMonitor.updateActive(triggersOn)
        }
        if (::weatherMonitor.isInitialized) {
            weatherMonitor.updateState(
                enabled = currentSettings.liveWeatherEnabled,
                latitude = currentSettings.weatherLat,
                longitude = currentSettings.weatherLon,
                isScreenOn = isScreenOn,
                isPaused = PetWorldState.paused.value || !isOverlayAttached
            )
        }
    }

    /** For frequent input pulses: while the 60 fps loop runs, its next frame shows the change anyway. */
    private fun refreshRenderUnlessAnimating() {
        if (!choreographerActive) refreshRenderNow()
    }

    /**
     * Shade or quick settings are open: hide both windows and stop the engine's clock. Nothing moves meanwhile,
     * so the pet comes back in the same place, in the middle of whatever it was doing.
     */
    private fun setHiddenByShade(hidden: Boolean) {
        if (hidden == hiddenByShade) return
        if (hidden) {
            petClock.freeze()
            cancelAllLoops()
            petView?.visibility = View.GONE
            syncZoneOverlayWindowVisibility()
        } else {
            petClock.resume()
            refreshRenderNow()
        }
    }

    private fun refreshRenderNow() {
        if (!isOverlayAttached || hiddenByShade) return
        val now = petClock.now()
        val snapshot = petEngine.tick(now)
        applyRenderSnapshot(snapshot)
        scheduleLoopForSnapshot(snapshot)
    }

    private fun applyRenderSnapshot(snapshot: PetRenderSnapshot) {
        val view = petView ?: return
        val params = layoutParams ?: return

        val density = resources.displayMetrics.density
        val sizePx = (currentSettings.sizeDp * density + 0.5f).toInt().coerceAtLeast(24)
        val sideGutterPx = ((sizePx * 9f) / 24f).roundToInt().coerceAtLeast(10)
        currentSideGutterPx = sideGutterPx

        val windowWidth = sizePx + 2 * sideGutterPx
        val targetX = snapshot.xPx.roundToInt() - sideGutterPx
        val targetY = snapshot.yPx.roundToInt()
        val targetFlags = computeOverlayFlags(touchable = snapshot.touchable)

        val (zoneMinX, zoneMaxX) = petEngine.zoneBoundsX()
        val emoteOnLeft = (zoneMaxX - snapshot.xPx) < sideGutterPx &&
            (snapshot.xPx - zoneMinX) >= sideGutterPx

        val targetAlpha =
            (currentSettings.opacityPercent.coerceIn(30, 100) / 100f) * snapshot.alphaMultiplier
        if (view.alpha != targetAlpha) {
            view.alpha = targetAlpha
        }

        val targetVisibility = if (snapshot.visible && !hiddenByShade) View.VISIBLE else View.GONE
        if (view.visibility != targetVisibility) {
            view.visibility = targetVisibility
        }

        view.render(
            appearance = snapshot.appearance,
            direction = snapshot.direction,
            emoteOnLeft = emoteOnLeft,
            shadowScale = snapshot.shadowScale,
            rotationDeg = snapshot.rotationDeg,
            hiddenRect = snapshot.cameraClip?.let { clip ->
                // Screen → window coordinates of the pet window.
                android.graphics.RectF(
                    clip.leftPx - targetX,
                    -100_000f,
                    clip.rightPx - targetX,
                    clip.bottomPx - targetY
                )
            },
            hiddenBelowRect = snapshot.seatClip?.let { clip ->
                android.graphics.RectF(
                    clip.leftPx - targetX,
                    clip.topPx - targetY,
                    clip.rightPx - targetX,
                    100_000f
                )
            }
        )

        zoneOverlayView?.let { zv ->
            refreshZoneOverlayMetrics(snapshot)
            zv.updateZoneOverlay(snapshot.zoneOverlay)
            val zoneTargetHeight = maxOf(
                zv.height,
                computeZoneOverlayHeightPx(cachedScreenBounds ?: readScreenBounds())
            )
            zoneLayoutParams?.let { zp ->
                if (zp.height != zoneTargetHeight) {
                    zp.height = zoneTargetHeight
                    runCatching { (activeWindowManager ?: windowManager).updateViewLayout(zv, zp) }
                }
            }
            val shouldShowZone = (snapshot.visible || calibrationVisible) && isScreenOn && !hiddenByShade && zv.hasAnythingToDraw()
            val zoneVis = if (shouldShowZone) View.VISIBLE else View.GONE
            if (zv.visibility != zoneVis) {
                zv.visibility = zoneVis
            }
        }

        val liveStatus = petEngine.liveStatus(petClock.now())
        if (liveStatus != lastSyncedStatus) {
            val ballModeChanged = lastSyncedStatus?.isBallGameActive != liveStatus.isBallGameActive
            lastSyncedStatus = liveStatus
            PetWorldState.updateLiveStatus(liveStatus)
            if (::actionBarController.isInitialized) {
                actionBarController.updateStatus(liveStatus)
            }
            if (ballModeChanged) {
                updateSensorActivation()
            }
        }

        // Strict performance rule: invoke updateViewLayout ONLY when coordinates, size, or flags changed
        val layoutChanged = params.x != targetX ||
            params.y != targetY ||
            params.width != windowWidth ||
            params.height != sizePx ||
            params.flags != targetFlags

        if (layoutChanged) {
            params.x = targetX
            params.y = targetY
            params.width = windowWidth
            params.height = sizePx
            params.flags = targetFlags
            runCatching { (activeWindowManager ?: windowManager).updateViewLayout(view, params) }
        }
    }

    private fun scheduleLoopForSnapshot(snapshot: PetRenderSnapshot) {
        currentLoopMode = snapshot.loopMode
        currentFrameIntervalMs = snapshot.frameIntervalMs

        if (!isOverlayAttached || !isScreenOn || PetWorldState.paused.value || !snapshot.visible || hiddenByShade) {
            cancelAllLoops()
            return
        }

        when (snapshot.loopMode) {
            LoopMode.MOVING_60_FPS -> {
                cancelLowFpsAndWake()
                if (!choreographerActive) {
                    choreographerActive = true
                    choreographer.postFrameCallback(choreographerCallback)
                }
            }

            LoopMode.STATIONARY_LOW_FPS -> {
                cancelChoreographer()
                cancelWakeTimer()
                if (!lowFpsScheduled) {
                    lowFpsScheduled = true
                    mainHandler.postDelayed(
                        lowFpsRunnable,
                        snapshot.frameIntervalMs.coerceIn(100L, 1000L)
                    )
                }
            }

            LoopMode.STOPPED_0_FPS -> {
                cancelChoreographer()
                cancelLowFps()
                val wakeDelay = petEngine.recommendedWakeDelayMs(petClock.now())
                cancelWakeTimer()
                if (wakeDelay != null) {
                    wakeTimerScheduled = true
                    mainHandler.postDelayed(wakeRunnable, wakeDelay.coerceAtLeast(120L))
                }
            }
        }
    }

    private fun cancelChoreographer() {
        if (choreographerActive) {
            choreographerActive = false
            choreographer.removeFrameCallback(choreographerCallback)
        }
    }

    private fun cancelLowFps() {
        if (lowFpsScheduled) {
            lowFpsScheduled = false
            mainHandler.removeCallbacks(lowFpsRunnable)
        }
    }

    private fun cancelWakeTimer() {
        if (wakeTimerScheduled) {
            wakeTimerScheduled = false
            mainHandler.removeCallbacks(wakeRunnable)
        }
    }

    private fun cancelLowFpsAndWake() {
        cancelLowFps()
        cancelWakeTimer()
    }

    private fun cancelAllLoops() {
        cancelChoreographer()
        cancelLowFps()
        cancelWakeTimer()
    }

    private fun computeOverlayFlags(touchable: Boolean): Int {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        if (!touchable) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        return flags
    }

    /** Reads the bounds from Android (slow) and keeps them for the per-frame code; re-read on every config change. */
    private fun readScreenBounds(): PetScreenBounds =
        ScreenBoundsReader.read(this, windowManager).also { cachedScreenBounds = it }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val existing = nm.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun refreshForegroundNotification() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(PetWorldState.paused.value))
    }

    private fun buildNotification(isPaused: Boolean): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, PetOverlayService::class.java).apply { action = ACTION_TOGGLE_PET },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = getString(
            if (isPaused) R.string.notification_title_paused else R.string.notification_title_active
        )
        val text = getString(
            if (isPaused) R.string.notification_text_paused else R.string.notification_text_active
        )
        val actionLabel = getString(
            if (isPaused) R.string.notification_action_enable else R.string.notification_action_pause
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_pet_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(0, actionLabel, toggleIntent)
            .build()
    }

    companion object {
        const val ACTION_START = "com.pixelpet.companion.action.START_PET"
        const val ACTION_STOP = "com.pixelpet.companion.action.STOP_PET"
        const val ACTION_TOGGLE_PET = "com.pixelpet.companion.action.TOGGLE_PET"
        const val CHANNEL_ID = "pixel_pet_overlay_control_channel"
        const val NOTIFICATION_ID = 1001

        fun createStartIntent(context: Context): Intent =
            Intent(context, PetOverlayService::class.java).apply { action = ACTION_START }

        fun createStopIntent(context: Context): Intent =
            Intent(context, PetOverlayService::class.java).apply { action = ACTION_STOP }
    }
}
