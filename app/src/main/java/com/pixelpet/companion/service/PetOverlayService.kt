package com.pixelpet.companion.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.pixelpet.companion.R
import com.pixelpet.companion.engine.LoopMode
import com.pixelpet.companion.engine.PetEngine
import com.pixelpet.companion.engine.PetRect
import com.pixelpet.companion.engine.PetScreenBounds
import com.pixelpet.companion.engine.PetState
import com.pixelpet.companion.engine.ScrollTracker
import com.pixelpet.companion.engine.ShakeDetector
import com.pixelpet.companion.state.PetPreferences
import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.state.PetWorldState
import com.pixelpet.companion.ui.MainActivity
import com.pixelpet.companion.ui.PetView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Foreground overlay service hosting the Phase 2 Free-Roam Micro-Companion [PetView].
 *
 * Strictly enforces:
 * - Default click-through via [WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE] (and always non-touchable in keyboard mode)
 * - Three-tier loop cadence: 60 FPS Choreographer for x/y movement, ~7 FPS Handler for stationary props, 0 FPS / 0% CPU when resting/paused/screen-off
 * - Battery-safe dynamic registration of accelerometer, audio callback, and battery receiver ONLY while screen ON & active
 */
class PetOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var notificationManager: NotificationManager
    private lateinit var audioManager: AudioManager
    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null

    private lateinit var overlayParams: WindowManager.LayoutParams
    private lateinit var petView: PetView
    private lateinit var engine: PetEngine

    private val mainHandler = Handler(Looper.getMainLooper())
    private val choreographer: Choreographer by lazy { Choreographer.getInstance() }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val shakeDetector = ShakeDetector()
    private val scrollTracker = ScrollTracker()

    private var density: Float = 1f
    private var petSizePx: Int = 0
    private var currentSettings: PetSettings = PetSettings()
    private var isOverlayAttached: Boolean = false
    private var isScreenReceiverRegistered: Boolean = false
    private var isBatteryReceiverRegistered: Boolean = false
    private var isAccelerometerRegistered: Boolean = false
    private var isAudioCallbackRegistered: Boolean = false

    private var isScreenOn: Boolean = true
    private var isPaused: Boolean = false
    private var isGhostActive: Boolean = false

    private var isFrameCallbackRegistered: Boolean = false
    private var isStationaryScheduled: Boolean = false
    private var isEventScheduled: Boolean = false
    private var lastScheduledEventDelayMs: Long = -1L
    private var isGhostRestoreScheduled: Boolean = false
    private var isAudioPollScheduled: Boolean = false
    private var isTimeSyncScheduled: Boolean = false
    private var lastFrameNanos: Long = 0L

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val now = SystemClock.uptimeMillis()
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenOn = false
                    stopAllLoopsAndMonitors()
                    if (isOverlayAttached && petView.visibility != View.GONE) {
                        petView.visibility = View.GONE
                    }
                }

                Intent.ACTION_SCREEN_ON -> {
                    isScreenOn = true
                    syncRuntimeState(now)
                }

                Intent.ACTION_POWER_CONNECTED -> {
                    if (isScreenOn && !isPaused) {
                        val (pct, _) = readCurrentBatteryState()
                        engine.updateBatteryState(pct, charging = true, justConnectedPower = true, nowMs = now)
                        applySnapshotAndSchedule()
                    }
                }

                Intent.ACTION_POWER_DISCONNECTED -> {
                    if (isScreenOn && !isPaused) {
                        val (pct, _) = readCurrentBatteryState()
                        engine.updateBatteryState(pct, charging = false, justConnectedPower = false, nowMs = now)
                        applySnapshotAndSchedule()
                    }
                }
            }
        }
    }

    private val batteryChangedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (!isScreenOn || isPaused || intent?.action != Intent.ACTION_BATTERY_CHANGED) return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
            val pct = if (level >= 0) (level * 100) / scale else 100
            val charging = plugged != 0 ||
                status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            engine.updateBatteryState(pct, charging, justConnectedPower = false, nowMs = SystemClock.uptimeMillis())
            applySnapshotAndSchedule()
        }
    }

    private val shakeListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent?) {
            if (event == null || !isScreenOn || isPaused || !currentSettings.shakeReactionEnabled) return
            val now = SystemClock.uptimeMillis()
            if (shakeDetector.onAcceleration(event.values[0], event.values[1], event.values[2], now)) {
                engine.onShakeDetected(now)
                lastFrameNanos = 0L
                applySnapshotAndSchedule()
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val audioPlaybackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            if (!isScreenOn || isPaused || !currentSettings.musicHeadphonesEnabled) return
            mainHandler.post {
                if (isScreenOn && !isPaused && isOverlayAttached) {
                    syncAudioState(SystemClock.uptimeMillis())
                    lastFrameNanos = 0L
                    applySnapshotAndSchedule()
                }
            }
        }
    }

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            isFrameCallbackRegistered = false
            if (!isScreenOn || isPaused || !isOverlayAttached) {
                lastFrameNanos = 0L
                return
            }

            val dtSec = if (lastFrameNanos == 0L) {
                DEFAULT_DT_SEC
            } else {
                ((frameTimeNanos - lastFrameNanos) / NANOS_PER_SECOND).toFloat()
            }
            lastFrameNanos = frameTimeNanos

            engine.step(dtSec, SystemClock.uptimeMillis())
            applySnapshotAndSchedule()
        }
    }

    private val stationaryRunnable = Runnable {
        isStationaryScheduled = false
        if (!isScreenOn || isPaused || !isOverlayAttached) return@Runnable
        engine.stepStationaryFrame(STATIONARY_DT_SEC, SystemClock.uptimeMillis())
        applySnapshotAndSchedule()
    }

    private val eventRunnable = Runnable {
        isEventScheduled = false
        lastScheduledEventDelayMs = -1L
        if (!isScreenOn || isPaused || !isOverlayAttached) return@Runnable
        engine.onScheduledEventFired(SystemClock.uptimeMillis())
        lastFrameNanos = 0L
        applySnapshotAndSchedule()
    }

    private val ghostRestoreRunnable = Runnable {
        isGhostRestoreScheduled = false
        isGhostActive = false
        if (!isScreenOn || isPaused || !isOverlayAttached) return@Runnable
        val targetAlpha = computeEffectiveTargetAlpha(engine.snapshot().alphaMultiplier)
        petView.animate().cancel()
        petView.animate()
            .alpha(targetAlpha)
            .setDuration(GHOST_FADE_IN_MS)
            .start()
    }

    private val audioPollRunnable = object : Runnable {
        override fun run() {
            isAudioPollScheduled = false
            if (!isScreenOn || isPaused || !isOverlayAttached || !currentSettings.musicHeadphonesEnabled) {
                return
            }
            val prevState = engine.state
            syncAudioState(SystemClock.uptimeMillis())
            if (engine.state != prevState) {
                lastFrameNanos = 0L
                applySnapshotAndSchedule()
            }
            scheduleAudioPoll()
        }
    }

    private val timeSyncRunnable = object : Runnable {
        override fun run() {
            isTimeSyncScheduled = false
            if (!isScreenOn || isPaused || !isOverlayAttached) return
            syncTimeOfDay()
            applySnapshotAndSchedule()
            scheduleTimeSync()
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
        notificationManager = getSystemService(NotificationManager::class.java)
        audioManager = getSystemService(AudioManager::class.java)
        sensorManager = getSystemService(SensorManager::class.java)
        accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        val powerManager = getSystemService(PowerManager::class.java)
        isScreenOn = powerManager?.isInteractive ?: true
        isPaused = PetWorldState.isPetPaused.value

        density = resources.displayMetrics.density
        currentSettings = PetPreferences.load(this)
        PetWorldState.updateSettings(currentSettings)

        petSizePx = dpToPx(currentSettings.clampedSizeDp)
        val screenBounds = readScreenBounds()

        engine = PetEngine(
            petSizePx = petSizePx,
            density = density,
            initialBounds = screenBounds,
            initialSettings = currentSettings,
        )
        syncTimeOfDay()

        val initialSnapshot = engine.snapshot()
        overlayParams = createOverlayLayoutParams(
            initialX = initialSnapshot.x,
            initialY = initialSnapshot.y,
            flags = computeOverlayFlags(initialSnapshot.forceNotTouchable),
        )

        petView = PetView(this).apply {
            alpha = currentSettings.baseAlpha
            windowOriginProvider = { overlayParams.x to overlayParams.y }
            interactionListener = object : PetView.PetInteractionListener {
                override fun onTouchDown() {
                    if (!canHandleTouchInteraction()) return
                    cancelAllMotionAndTimers()
                    restoreGhostAlphaImmediately()
                    engine.onTouchDown(SystemClock.uptimeMillis())
                    applySnapshotToWindowAndView()
                }

                override fun onPetted() {
                    if (!canHandleTouchInteraction()) return
                    cancelAllMotionAndTimers()
                    restoreGhostAlphaImmediately()
                    engine.onPetted(SystemClock.uptimeMillis())
                    applySnapshotAndSchedule()
                }

                override fun onDragStarted() {
                    if (!canHandleTouchInteraction()) return
                    cancelAllMotionAndTimers()
                    restoreGhostAlphaImmediately()
                    engine.onDragStart(SystemClock.uptimeMillis())
                    applySnapshotToWindowAndView()
                }

                override fun onDragMoved(newXPx: Float, newYPx: Float) {
                    if (!canHandleTouchInteraction()) return
                    engine.onDragMove(newXPx, newYPx)
                    applySnapshotToWindowAndView()
                }

                override fun onDragEnded(throwVxPxPerSec: Float, throwVyPxPerSec: Float) {
                    if (!canHandleTouchInteraction()) return
                    cancelEventTimer()
                    engine.onDragEnd(throwVxPxPerSec, throwVyPxPerSec, SystemClock.uptimeMillis())
                    lastFrameNanos = 0L
                    applySnapshotAndSchedule()
                }

                override fun onTapped() {
                    if (!canHandleTouchInteraction()) return
                    cancelEventTimer()
                    engine.onTapped(SystemClock.uptimeMillis())
                    applySnapshotAndSchedule()
                }
            }
        }

        registerScreenStateReceiver()
        observeWorldState()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_TOGGLE_PET -> {
                if (PetWorldState.isServiceRunning.value) {
                    PetWorldState.togglePaused()
                    return START_STICKY
                }
            }
        }

        promoteToForeground()

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        attachOverlayIfNeeded()
        PetWorldState.setServiceRunning(true)
        PetTileService.requestTileUpdate(this)
        syncRuntimeState(SystemClock.uptimeMillis())
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!isOverlayAttached) return
        density = resources.displayMetrics.density
        engine.updateScreenBounds(readScreenBounds(), SystemClock.uptimeMillis())
        applySnapshotAndSchedule()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        serviceScope.cancel()
        stopAllLoopsAndMonitors()

        if (isScreenReceiverRegistered) {
            try {
                unregisterReceiver(screenStateReceiver)
            } catch (_: IllegalArgumentException) {
            }
            isScreenReceiverRegistered = false
        }

        if (isOverlayAttached) {
            try {
                windowManager.removeViewImmediate(petView)
            } catch (_: IllegalArgumentException) {
            }
            isOverlayAttached = false
        }

        petView.release()
        PetWorldState.resetOnServiceStop()
        PetTileService.requestTileUpdate(this)
        super.onDestroy()
    }

    private fun promoteToForeground() {
        ensureNotificationChannel()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(paused = isPaused),
            fgsType,
        )
    }

    private fun attachOverlayIfNeeded() {
        if (isOverlayAttached) return
        val snapshot = engine.snapshot()
        val size = (petSizePx * snapshot.sizeScale).roundToInt().coerceAtLeast(16)
        overlayParams.width = size
        overlayParams.height = size
        overlayParams.x = snapshot.x
        overlayParams.y = snapshot.y
        overlayParams.flags = computeOverlayFlags(snapshot.forceNotTouchable)
        petView.alpha = currentSettings.baseAlpha
        petView.visibility = if (isPaused || !snapshot.isVisible) View.GONE else View.VISIBLE
        windowManager.addView(petView, overlayParams)
        isOverlayAttached = true
        petView.render(snapshot.appearance, snapshot.direction)
    }

    private fun observeWorldState() {
        serviceScope.launch {
            PetWorldState.isPetPaused.collect { paused ->
                if (isPaused != paused) {
                    isPaused = paused
                    if (PetWorldState.isServiceRunning.value) {
                        notificationManager.notify(NOTIFICATION_ID, buildNotification(paused))
                    }
                    syncRuntimeState(SystemClock.uptimeMillis())
                    PetTileService.requestTileUpdate(this@PetOverlayService)
                }
            }
        }

        serviceScope.launch {
            PetWorldState.activeLedge.collect { ledge ->
                engine.updateActiveLedge(ledge, SystemClock.uptimeMillis())
                if (isOverlayAttached && isScreenOn && !isPaused) {
                    lastFrameNanos = 0L
                    applySnapshotAndSchedule()
                }
            }
        }

        serviceScope.launch {
            PetWorldState.keyboardBounds.collect { kbBounds ->
                engine.updateKeyboardBounds(kbBounds, SystemClock.uptimeMillis())
                if (isOverlayAttached && isScreenOn && !isPaused) {
                    lastFrameNanos = 0L
                    applySnapshotAndSchedule()
                }
            }
        }

        serviceScope.launch {
            PetWorldState.isPasswordFieldFocused.collect { passwordFocused ->
                engine.setPasswordFieldFocused(passwordFocused, SystemClock.uptimeMillis())
                if (isOverlayAttached && isScreenOn && !isPaused) {
                    lastFrameNanos = 0L
                    applySnapshotAndSchedule()
                }
            }
        }

        serviceScope.launch {
            PetWorldState.activeForegroundPackage.collect { pkg ->
                engine.updateForegroundContext(
                    packageName = pkg,
                    statusBarHidden = PetWorldState.isSystemStatusBarHidden.value,
                    nowMs = SystemClock.uptimeMillis(),
                )
                if (isOverlayAttached && isScreenOn && !isPaused) {
                    lastFrameNanos = 0L
                    applySnapshotAndSchedule()
                }
            }
        }

        serviceScope.launch {
            PetWorldState.isSystemStatusBarHidden.collect { hidden ->
                engine.updateForegroundContext(
                    packageName = PetWorldState.activeForegroundPackage.value,
                    statusBarHidden = hidden,
                    nowMs = SystemClock.uptimeMillis(),
                )
                if (isOverlayAttached && isScreenOn && !isPaused) {
                    lastFrameNanos = 0L
                    applySnapshotAndSchedule()
                }
            }
        }

        serviceScope.launch {
            PetWorldState.settings.collect { newSettings ->
                applyLiveSettings(newSettings)
            }
        }

        serviceScope.launch {
            PetWorldState.lastTypingEventUptimeMs.collect { uptimeMs ->
                if (uptimeMs > 0L && isScreenOn && !isPaused && isOverlayAttached) {
                    onTypingActivityObserved(uptimeMs)
                }
            }
        }

        serviceScope.launch {
            PetWorldState.lastScrollEventUptimeMs.collect { uptimeMs ->
                if (uptimeMs > 0L && isScreenOn && !isPaused && isOverlayAttached) {
                    val result = scrollTracker.onScrollEvent(uptimeMs)
                    engine.onScrollObserved(uptimeMs, isDoomscrollBurst = result.isDoomscrollBurst)
                    lastFrameNanos = 0L
                    applySnapshotAndSchedule()
                }
            }
        }
    }

    private fun applyLiveSettings(newSettings: PetSettings) {
        val newSizePx = dpToPx(newSettings.clampedSizeDp)
        val sizeChanged = newSizePx != petSizePx
        currentSettings = newSettings

        if (sizeChanged) {
            petSizePx = newSizePx
            engine.updatePetSize(newSizePx)
        }

        engine.updateSettings(newSettings, SystemClock.uptimeMillis())

        if (!newSettings.autoGhostEnabled && isGhostActive) {
            cancelGhostTimer()
            isGhostActive = false
        }

        syncDynamicMonitors()
        if (isOverlayAttached && isScreenOn && !isPaused) {
            lastFrameNanos = 0L
            applySnapshotAndSchedule()
        }
    }

    private fun onTypingActivityObserved(uptimeMs: Long) {
        engine.onTypingImpulse(uptimeMs)

        val inKeyboardMode = engine.state == PetState.KEYBOARD_TYPING ||
            engine.state == PetState.KEYBOARD_EXHAUSTED ||
            engine.state == PetState.PASSWORD_HIDE
        if (currentSettings.autoGhostEnabled &&
            !inKeyboardMode &&
            engine.state != PetState.DRAGGING
        ) {
            isGhostActive = true
            val targetAlpha = computeEffectiveTargetAlpha(engine.snapshot().alphaMultiplier)
            petView.animate().cancel()
            petView.animate()
                .alpha(targetAlpha)
                .setDuration(GHOST_FADE_OUT_MS)
                .start()

            cancelGhostTimer()
            isGhostRestoreScheduled = true
            mainHandler.postDelayed(ghostRestoreRunnable, PetPreferences.AUTO_GHOST_RESTORE_DELAY_MS)
        } else if (inKeyboardMode && isGhostActive) {
            restoreGhostAlphaImmediately()
        }

        lastFrameNanos = 0L
        applySnapshotAndSchedule()
    }

    private fun restoreGhostAlphaImmediately() {
        cancelGhostTimer()
        isGhostActive = false
        petView.animate().cancel()
        petView.alpha = computeEffectiveTargetAlpha(engine.snapshot().alphaMultiplier)
    }

    private fun computeEffectiveTargetAlpha(snapshotMultiplier: Float): Float {
        val base = (currentSettings.baseAlpha * snapshotMultiplier).coerceIn(0.15f, 1f)
        return if (isGhostActive && currentSettings.autoGhostEnabled) {
            minOf(base, PetPreferences.AUTO_GHOST_ALPHA)
        } else {
            base
        }
    }

    private fun syncRuntimeState(nowMs: Long) {
        if (!isOverlayAttached) return

        if (!isScreenOn || isPaused) {
            stopAllLoopsAndMonitors()
            if (petView.visibility != View.GONE) {
                petView.visibility = View.GONE
            }
            return
        }

        syncTimeOfDay()
        val (pct, charging) = readCurrentBatteryState()
        engine.updateBatteryState(pct, charging, justConnectedPower = false, nowMs = nowMs)
        syncAudioState(nowMs)
        syncDynamicMonitors()
        scheduleAudioPoll()
        scheduleTimeSync()

        lastFrameNanos = 0L
        applySnapshotAndSchedule()
    }

    private fun applySnapshotAndSchedule() {
        if (!isOverlayAttached) return
        val snapshot = applySnapshotToWindowAndView()

        if (!isScreenOn || isPaused) {
            stopAllLoopsAndMonitors()
            return
        }

        syncDynamicMonitors()

        when (snapshot.loopMode) {
            LoopMode.STOPPED_0_FPS -> {
                cancelAllMotionAndTimers()
            }

            LoopMode.ACTIVE_60_FPS -> {
                cancelStationaryTimer()
                cancelEventTimer()
                if (!isFrameCallbackRegistered) {
                    isFrameCallbackRegistered = true
                    choreographer.postFrameCallback(frameCallback)
                }
            }

            LoopMode.STATIONARY_7_FPS -> {
                cancelFrameLoop()
                cancelEventTimer()
                if (!isStationaryScheduled) {
                    isStationaryScheduled = true
                    mainHandler.postDelayed(stationaryRunnable, STATIONARY_TICK_MS)
                }
            }

            LoopMode.EVENT_DRIVEN -> {
                cancelFrameLoop()
                cancelStationaryTimer()
                val delayMs = engine.nextScheduledEventDelayMs()
                if (delayMs != null) {
                    if (!isEventScheduled || delayMs < lastScheduledEventDelayMs) {
                        cancelEventTimer()
                        isEventScheduled = true
                        lastScheduledEventDelayMs = delayMs
                        mainHandler.postDelayed(eventRunnable, delayMs)
                    }
                } else {
                    cancelEventTimer()
                }
            }
        }
    }

    private fun applySnapshotToWindowAndView(): com.pixelpet.companion.engine.PetRenderSnapshot {
        val snapshot = engine.snapshot()
        val desiredVisibility = if (isScreenOn && !isPaused && snapshot.isVisible) View.VISIBLE else View.GONE
        if (petView.visibility != desiredVisibility) {
            petView.visibility = desiredVisibility
        }

        val targetAlpha = computeEffectiveTargetAlpha(snapshot.alphaMultiplier)
        if (!isGhostActive && abs(petView.alpha - targetAlpha) > 0.01f) {
            petView.animate().cancel()
            petView.alpha = targetAlpha
        }

        val targetSize = (petSizePx * snapshot.sizeScale).roundToInt().coerceAtLeast(16)
        val targetFlags = computeOverlayFlags(snapshot.forceNotTouchable)

        if (overlayParams.x != snapshot.x ||
            overlayParams.y != snapshot.y ||
            overlayParams.width != targetSize ||
            overlayParams.height != targetSize ||
            overlayParams.flags != targetFlags
        ) {
            overlayParams.width = targetSize
            overlayParams.height = targetSize
            overlayParams.x = snapshot.x
            overlayParams.y = snapshot.y
            overlayParams.flags = targetFlags
            if (isOverlayAttached) {
                try {
                    windowManager.updateViewLayout(petView, overlayParams)
                } catch (_: IllegalArgumentException) {
                }
            }
        }

        if (desiredVisibility == View.VISIBLE) {
            petView.render(snapshot.appearance, snapshot.direction)
        }
        return snapshot
    }

    private fun computeOverlayFlags(forceNotTouchable: Boolean): Int {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

        val touchAllowed = currentSettings.touchInteractionEnabled &&
            !forceNotTouchable &&
            PetWorldState.keyboardBounds.value == null
        if (!touchAllowed) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        return flags
    }

    private fun canHandleTouchInteraction(): Boolean {
        return currentSettings.touchInteractionEnabled &&
            !engine.snapshot().forceNotTouchable &&
            PetWorldState.keyboardBounds.value == null
    }

    private fun syncDynamicMonitors() {
        val active = isScreenOn && !isPaused && isOverlayAttached
        val shouldListenAccelerometer = active &&
            currentSettings.shakeReactionEnabled &&
            engine.state != PetState.HIDDEN_FULLSCREEN

        if (shouldListenAccelerometer) {
            registerAccelerometerIfNeeded()
        } else {
            unregisterAccelerometer()
        }

        if (active) {
            registerBatteryReceiverIfNeeded()
        } else {
            unregisterBatteryReceiver()
        }

        if (active && currentSettings.musicHeadphonesEnabled) {
            registerAudioCallbackIfNeeded()
        } else {
            unregisterAudioCallback()
        }
    }

    private fun registerAccelerometerIfNeeded() {
        val sensor = accelerometer ?: return
        if (isAccelerometerRegistered) return
        sensorManager?.registerListener(
            shakeListener,
            sensor,
            SensorManager.SENSOR_DELAY_NORMAL,
            mainHandler,
        )
        isAccelerometerRegistered = true
    }

    private fun unregisterAccelerometer() {
        if (!isAccelerometerRegistered) return
        sensorManager?.unregisterListener(shakeListener)
        shakeDetector.reset()
        isAccelerometerRegistered = false
    }

    private fun registerBatteryReceiverIfNeeded() {
        if (isBatteryReceiverRegistered) return
        ContextCompat.registerReceiver(
            this,
            batteryChangedReceiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        isBatteryReceiverRegistered = true
    }

    private fun unregisterBatteryReceiver() {
        if (!isBatteryReceiverRegistered) return
        try {
            unregisterReceiver(batteryChangedReceiver)
        } catch (_: IllegalArgumentException) {
        }
        isBatteryReceiverRegistered = false
    }

    private fun registerAudioCallbackIfNeeded() {
        if (isAudioCallbackRegistered) return
        audioManager.registerAudioPlaybackCallback(audioPlaybackCallback, mainHandler)
        isAudioCallbackRegistered = true
    }

    private fun unregisterAudioCallback() {
        if (!isAudioCallbackRegistered) return
        audioManager.unregisterAudioPlaybackCallback(audioPlaybackCallback)
        isAudioCallbackRegistered = false
    }

    private fun syncAudioState(nowMs: Long) {
        val active = currentSettings.musicHeadphonesEnabled && audioManager.isMusicActive
        engine.updateAudioState(active, nowMs)
    }

    private fun syncTimeOfDay() {
        val cal = Calendar.getInstance()
        engine.updateTimeOfDay(
            hour = cal.get(Calendar.HOUR_OF_DAY),
            minute = cal.get(Calendar.MINUTE),
        )
    }

    private fun readCurrentBatteryState(): Pair<Int, Boolean> {
        val batteryIntent = ContextCompat.registerReceiver(
            this,
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        ) ?: return 100 to false

        val level = batteryIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = batteryIntent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val plugged = batteryIntent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val status = batteryIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val pct = if (level >= 0) (level * 100) / scale else 100
        val charging = plugged != 0 ||
            status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return pct to charging
    }

    private fun stopAllLoopsAndMonitors() {
        cancelAllMotionAndTimers()
        cancelGhostTimer()
        cancelAudioPoll()
        cancelTimeSync()
        isGhostActive = false
        scrollTracker.reset()
        unregisterAccelerometer()
        unregisterBatteryReceiver()
        unregisterAudioCallback()
        if (::petView.isInitialized) {
            petView.animate().cancel()
            petView.alpha = currentSettings.baseAlpha
        }
    }

    private fun cancelAllMotionAndTimers() {
        cancelFrameLoop()
        cancelStationaryTimer()
        cancelEventTimer()
    }

    private fun cancelFrameLoop() {
        if (isFrameCallbackRegistered) {
            choreographer.removeFrameCallback(frameCallback)
            isFrameCallbackRegistered = false
        }
        lastFrameNanos = 0L
    }

    private fun cancelStationaryTimer() {
        if (isStationaryScheduled) {
            mainHandler.removeCallbacks(stationaryRunnable)
            isStationaryScheduled = false
        }
    }

    private fun cancelEventTimer() {
        if (isEventScheduled) {
            mainHandler.removeCallbacks(eventRunnable)
            isEventScheduled = false
        }
        lastScheduledEventDelayMs = -1L
    }

    private fun cancelGhostTimer() {
        if (isGhostRestoreScheduled) {
            mainHandler.removeCallbacks(ghostRestoreRunnable)
            isGhostRestoreScheduled = false
        }
    }

    private fun scheduleAudioPoll() {
        if (!isAudioPollScheduled && isScreenOn && !isPaused && currentSettings.musicHeadphonesEnabled) {
            isAudioPollScheduled = true
            mainHandler.postDelayed(audioPollRunnable, AUDIO_POLL_INTERVAL_MS)
        }
    }

    private fun cancelAudioPoll() {
        if (isAudioPollScheduled) {
            mainHandler.removeCallbacks(audioPollRunnable)
            isAudioPollScheduled = false
        }
    }

    private fun scheduleTimeSync() {
        if (!isTimeSyncScheduled && isScreenOn && !isPaused) {
            isTimeSyncScheduled = true
            mainHandler.postDelayed(timeSyncRunnable, TIME_SYNC_INTERVAL_MS)
        }
    }

    private fun cancelTimeSync() {
        if (isTimeSyncScheduled) {
            mainHandler.removeCallbacks(timeSyncRunnable)
            isTimeSyncScheduled = false
        }
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * density).roundToInt().coerceAtLeast(16)
    }

    private fun registerScreenStateReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        ContextCompat.registerReceiver(
            this,
            screenStateReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        isScreenReceiverRegistered = true
    }

    private fun createOverlayLayoutParams(
        initialX: Int,
        initialY: Int,
        flags: Int,
    ): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            petSizePx,
            petSizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX
            y = initialY
            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            } else {
                layoutInDisplayCutoutMode
            }
        }
    }

    private fun readScreenBounds(): PetScreenBounds {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val bounds = metrics.bounds
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.statusBars() or
                    WindowInsets.Type.navigationBars() or
                    WindowInsets.Type.displayCutout(),
            )
            val screenCenterX = bounds.width() / 2
            val topCutout = metrics.windowInsets.displayCutout
                ?.boundingRects
                ?.filter { !it.isEmpty && it.top < bounds.height() / 4 }
                ?.minByOrNull { abs(it.centerX() - screenCenterX) }
                ?.let { PetRect(it.left, it.top, it.right, it.bottom) }

            return PetScreenBounds(
                widthPx = bounds.width(),
                heightPx = bounds.height(),
                topInsetPx = insets.top,
                bottomInsetPx = insets.bottom,
                cutoutRect = topCutout,
            )
        }

        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(dm)
        return PetScreenBounds(
            widthPx = dm.widthPixels,
            heightPx = dm.heightPixels,
            topInsetPx = 0,
            bottomInsetPx = 0,
            cutoutRect = null,
        )
    }

    private fun ensureNotificationChannel() {
        val existing = notificationManager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun buildNotification(paused: Boolean): Notification {
        val openDashboardIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_CODE_OPEN_DASHBOARD,
            openDashboardIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val toggleIntent = Intent(this, PetOverlayService::class.java).setAction(ACTION_TOGGLE_PET)
        val togglePendingIntent = PendingIntent.getService(
            this,
            REQUEST_CODE_TOGGLE_PET,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = if (paused) {
            getString(R.string.notification_title_paused)
        } else {
            getString(R.string.notification_title_active)
        }
        val text = if (paused) {
            getString(R.string.notification_text_paused)
        } else {
            getString(R.string.notification_text_active)
        }
        val actionLabel = if (paused) {
            getString(R.string.notification_action_enable)
        } else {
            getString(R.string.notification_action_pause)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_pet_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(contentPendingIntent)
            .addAction(0, actionLabel, togglePendingIntent)
            .build()
    }

    companion object {
        const val ACTION_START = "com.pixelpet.companion.action.START_OVERLAY"
        const val ACTION_STOP = "com.pixelpet.companion.action.STOP_OVERLAY"
        const val ACTION_TOGGLE_PET = "com.pixelpet.companion.action.TOGGLE_PET"

        private const val CHANNEL_ID = "pixel_pet_overlay_control_channel"
        private const val NOTIFICATION_ID = 1001
        private const val REQUEST_CODE_OPEN_DASHBOARD = 0
        private const val REQUEST_CODE_TOGGLE_PET = 1
        private const val DEFAULT_DT_SEC = 1f / 60f
        private const val STATIONARY_TICK_MS = 140L
        private const val STATIONARY_DT_SEC = 0.14f
        private const val NANOS_PER_SECOND = 1_000_000_000.0
        private const val GHOST_FADE_OUT_MS = 160L
        private const val GHOST_FADE_IN_MS = 450L
        private const val AUDIO_POLL_INTERVAL_MS = 6_000L
        private const val TIME_SYNC_INTERVAL_MS = 60_000L

        fun createStartIntent(context: Context): Intent {
            return Intent(context, PetOverlayService::class.java).setAction(ACTION_START)
        }

        fun createStopIntent(context: Context): Intent {
            return Intent(context, PetOverlayService::class.java).setAction(ACTION_STOP)
        }
    }
}
