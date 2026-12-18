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
import com.pixelpet.companion.engine.LoopMode
import com.pixelpet.companion.engine.PetEngine
import com.pixelpet.companion.engine.PetLiveStatus
import com.pixelpet.companion.engine.PetQuickCommand
import com.pixelpet.companion.engine.PetRenderSnapshot
import com.pixelpet.companion.engine.PetScreenBounds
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
    private var currentSideGutterPx: Int = 0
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

    private val choreographerCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            choreographerActive = false
            if (!isOverlayAttached || !isScreenOn || PetWorldState.paused.value) {
                return
            }
            val snapshot = petEngine.tick(SystemClock.uptimeMillis())
            applyRenderSnapshot(snapshot)
            scheduleLoopForSnapshot(snapshot)
        }
    }

    private val lowFpsRunnable = Runnable {
        lowFpsScheduled = false
        if (!isOverlayAttached || !isScreenOn || PetWorldState.paused.value) {
            return@Runnable
        }
        val snapshot = petEngine.tick(SystemClock.uptimeMillis())
        applyRenderSnapshot(snapshot)
        scheduleLoopForSnapshot(snapshot)
    }

    private val wakeRunnable = Runnable {
        wakeTimerScheduled = false
        if (!isOverlayAttached || !isScreenOn || PetWorldState.paused.value) {
            return@Runnable
        }
        val snapshot = petEngine.tick(SystemClock.uptimeMillis())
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
            clockMs = { SystemClock.uptimeMillis() },
            dailyEventTracker = dailyEventTracker
        )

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
                    val snap = petEngine.currentSnapshot(SystemClock.uptimeMillis())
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

        targetWm.addView(view, params)
        petView = view
        layoutParams = params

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
        targetWm.addView(zoneView, zoneParams)
        zoneOverlayView = zoneView
        zoneLayoutParams = zoneParams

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
                        refreshRenderNow()
                    }

                    is WorldSignal.ScrollImpulse -> {
                        petEngine.onTrigger(TriggerEvent.ScrollActivity)
                        val cadence = scrollTracker.recordScrollCadence(signal.uptimeMs, signal.deltaYPx)
                        if (cadence.doomscrollTriggered) {
                            petEngine.onTrigger(TriggerEvent.DoomscrollDetected)
                        }
                        if (cadence.steadyReadTriggered) {
                            petEngine.onTrigger(TriggerEvent.SteadyScrollRead)
                        }
                        if (cadence.fastFlingTriggered) {
                            petEngine.onTrigger(TriggerEvent.FastFlingScroll)
                        }
                        refreshRenderNow()
                    }

                    is WorldSignal.TypingRhythmPulse -> {
                        petEngine.onTrigger(TriggerEvent.TypingRhythmDetected(signal.kind))
                        refreshRenderNow()
                    }

                    is WorldSignal.NotificationPulse -> {
                        signal.iconPackage?.let { iconPkg ->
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
                }
            }
        }

        serviceScope.launch {
            PetWorldState.openActionBarRequests.collect {
                if (!isOverlayAttached || !isScreenOn) return@collect
                val bounds = readScreenBounds()
                val status = petEngine.liveStatus(SystemClock.uptimeMillis())
                PetWorldState.updateLiveStatus(status)
                if (actionBarController.isShowing()) {
                    actionBarController.dismiss()
                } else {
                    actionBarController.show(bounds.safeTopPx, status)
                }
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
        if (currentSettings.rightZoneLimitPercent != calibration.rightLimitPercent ||
            currentSettings.leftZoneStartPercent != calibration.leftStartPercent
        ) {
            currentSettings = currentSettings.copy(
                rightZoneLimitPercent = calibration.rightLimitPercent,
                leftZoneStartPercent = calibration.leftStartPercent
            )
            petEngine.updateSettings(currentSettings)
        }
        if (calibration.isDragging) {
            cancelCalibrationTimers()
            calibrationVisible = true
            calibrationAlpha = 1f
            zoneOverlayView?.updateCalibration(visible = true, alpha = 1f)
            refreshZoneOverlayMetrics(petEngine.currentSnapshot(SystemClock.uptimeMillis()))
            syncZoneOverlayWindowVisibility()
        } else if (calibrationVisible) {
            mainHandler.removeCallbacks(calibrationDelayRunnable)
            mainHandler.removeCallbacks(calibrationFadeRunnable)
            mainHandler.postDelayed(calibrationDelayRunnable, 800L)
        }
    }

    private fun startCalibrationFadeOut() {
        calibrationFadeStep = 0
        mainHandler.removeCallbacks(calibrationFadeRunnable)
        mainHandler.post(calibrationFadeRunnable)
    }

    private fun cancelCalibrationTimers() {
        mainHandler.removeCallbacks(calibrationDelayRunnable)
        mainHandler.removeCallbacks(calibrationFadeRunnable)
        calibrationVisible = false
        calibrationAlpha = 0f
    }

    private fun computeZoneOverlayHeightPx(bounds: PetScreenBounds): Int {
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
            boundaryLineXPx = petEngine.rightZoneBoundaryLineX(),
            leftBoundaryLineXPx = if (petEngine.hasHomeZone()) petEngine.leftZoneBoundaryLineX() else -1f,
            cameraEdgeXPx = petEngine.cameraSideSpriteEdgeX(),
            cameraOnRight = petEngine.cameraOnRight()
        )
    }

    private fun syncZoneOverlayWindowVisibility() {
        val zv = zoneOverlayView ?: return
        val shouldShow = isOverlayAttached && isScreenOn && (!PetWorldState.paused.value || calibrationVisible) && zv.hasAnythingToDraw()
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
                if (!isScreenOn) {
                    reunionTracker.onScreenOff(System.currentTimeMillis())
                }
                petEngine.onTrigger(event)
                updateSensorActivation()
                if (!isScreenOn) {
                    if (::actionBarController.isInitialized) {
                        actionBarController.dismiss()
                    }
                    cancelAllLoops()
                    cancelCalibrationTimers()
                    applyRenderSnapshot(petEngine.currentSnapshot(SystemClock.uptimeMillis()))
                } else {
                    petEngine.updateScreenBounds(readScreenBounds())
                    refreshRenderNow()
                }
            }

            TriggerEvent.UnlockPresent -> {
                val cal = Calendar.getInstance()
                val isReunion = reunionTracker.onUnlock(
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
            listenStillness = triggersOn,
            listenBallTilt = activeDisplay && ballGameActive,
            listenRocking = activeDisplay && (currentSettings.shakeReactionEnabled || currentSettings.homebaseTriggersEnabled)
        )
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

    private fun refreshRenderNow() {
        if (!isOverlayAttached) return
        val now = SystemClock.uptimeMillis()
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

        val targetVisibility = if (snapshot.visible) View.VISIBLE else View.GONE
        if (view.visibility != targetVisibility) {
            view.visibility = targetVisibility
        }

        view.render(
            appearance = snapshot.appearance,
            direction = snapshot.direction,
            emoteOnLeft = emoteOnLeft,
            shadowScale = snapshot.shadowScale,
            rotationDeg = snapshot.rotationDeg
        )

        zoneOverlayView?.let { zv ->
            refreshZoneOverlayMetrics(snapshot)
            zv.updateZoneOverlay(snapshot.zoneOverlay)
            val zoneTargetHeight = maxOf(
                zv.height,
                computeZoneOverlayHeightPx(readScreenBounds())
            )
            zoneLayoutParams?.let { zp ->
                if (zp.height != zoneTargetHeight) {
                    zp.height = zoneTargetHeight
                    runCatching { (activeWindowManager ?: windowManager).updateViewLayout(zv, zp) }
                }
            }
            val shouldShowZone = (snapshot.visible || calibrationVisible) && isScreenOn && zv.hasAnythingToDraw()
            val zoneVis = if (shouldShowZone) View.VISIBLE else View.GONE
            if (zv.visibility != zoneVis) {
                zv.visibility = zoneVis
            }
        }

        val liveStatus = petEngine.liveStatus(SystemClock.uptimeMillis())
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

        if (!isOverlayAttached || !isScreenOn || PetWorldState.paused.value || !snapshot.visible) {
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
                val wakeDelay = petEngine.recommendedWakeDelayMs(SystemClock.uptimeMillis())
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

    private fun readScreenBounds(): PetScreenBounds {
        val density = resources.displayMetrics.density
        val isLandscape =
            resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val bounds = metrics.bounds
            val insets = metrics.windowInsets
            val navInsets = insets.getInsets(WindowInsets.Type.navigationBars())
            val cutout = insets.displayCutout
            val topCutout = cutout?.boundingRects
                ?.filter { it.top < bounds.height() / 4 }
                ?.minByOrNull { it.top }

            val safeTopPx = cutout?.safeInsetTop ?: insets.getInsets(WindowInsets.Type.statusBars()).top
            val safeBottomPx = maxOf(navInsets.bottom, cutout?.safeInsetBottom ?: 0)
            val safeLeftPx = maxOf(navInsets.left, cutout?.safeInsetLeft ?: 0)
            val safeRightPx = maxOf(navInsets.right, cutout?.safeInsetRight ?: 0)

            return PetScreenBounds(
                widthPx = bounds.width(),
                heightPx = bounds.height(),
                density = density,
                safeTopPx = safeTopPx,
                safeBottomPx = safeBottomPx,
                safeLeftPx = safeLeftPx,
                safeRightPx = safeRightPx,
                cameraCutoutLeftPx = topCutout?.left ?: 0,
                cameraCutoutRightPx = topCutout?.right ?: 0,
                cameraCutoutBottomPx = topCutout?.bottom ?: 0,
                hasCameraCutout = topCutout != null && topCutout.width() > 0,
                isLandscape = isLandscape
            )
        }

        val dm = resources.displayMetrics
        return PetScreenBounds(
            widthPx = dm.widthPixels,
            heightPx = dm.heightPixels,
            density = density,
            safeTopPx = (28f * density).toInt(),
            safeBottomPx = (48f * density).toInt(),
            isLandscape = isLandscape
        )
    }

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
