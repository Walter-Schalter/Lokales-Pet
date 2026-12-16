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
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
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
import com.pixelpet.companion.engine.PetEngine
import com.pixelpet.companion.engine.PetRect
import com.pixelpet.companion.engine.PetScreenBounds
import com.pixelpet.companion.engine.PetState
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
import kotlin.math.roundToInt

/**
 * Foreground overlay service hosting the floating Micro-Companion [PetView] (default 30dp).
 * Uses [Choreographer.FrameCallback] for display-synced 60 FPS movement decoupled from retro
 * sprite-frame cadence, drops to 0 FPS / 0% CPU when resting, paused, or on ACTION_SCREEN_OFF,
 * and exposes an interactive Pause/Enable toggle directly in its ongoing notification.
 */
class PetOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var notificationManager: NotificationManager
    private lateinit var overlayParams: WindowManager.LayoutParams
    private lateinit var petView: PetView
    private lateinit var engine: PetEngine

    private val mainHandler = Handler(Looper.getMainLooper())
    private val choreographer: Choreographer by lazy { Choreographer.getInstance() }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var density: Float = 1f
    private var petSizePx: Int = 0
    private var currentSettings: PetSettings = PetSettings()
    private var isOverlayAttached: Boolean = false
    private var isReceiverRegistered: Boolean = false
    private var isScreenOn: Boolean = true
    private var isPaused: Boolean = false
    private var isGhostActive: Boolean = false
    private var isFrameCallbackRegistered: Boolean = false
    private var isEventScheduled: Boolean = false
    private var isGhostRestoreScheduled: Boolean = false
    private var lastFrameNanos: Long = 0L

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenOn = false
                    stopLoopAndTimers()
                }

                Intent.ACTION_SCREEN_ON -> {
                    isScreenOn = true
                    syncRuntimeState()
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

            engine.step(dtSec)
            applySnapshotAndSchedule()
        }
    }

    private val eventRunnable = Runnable {
        isEventScheduled = false
        if (!isScreenOn || isPaused || !isOverlayAttached) return@Runnable
        engine.onScheduledEventFired()
        lastFrameNanos = 0L
        applySnapshotAndSchedule()
    }

    private val ghostRestoreRunnable = Runnable {
        isGhostRestoreScheduled = false
        isGhostActive = false
        if (!isScreenOn || isPaused || !isOverlayAttached) return@Runnable
        petView.animate().cancel()
        petView.animate()
            .alpha(currentSettings.baseAlpha)
            .setDuration(GHOST_FADE_IN_MS)
            .start()
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
        notificationManager = getSystemService(NotificationManager::class.java)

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
            initialParkMode = currentSettings.parkMode,
        )

        overlayParams = createOverlayLayoutParams(engine.snapshot().x, engine.snapshot().y)
        petView = PetView(this).apply {
            alpha = currentSettings.baseAlpha
            windowOriginProvider = { overlayParams.x to overlayParams.y }
            interactionListener = object : PetView.PetInteractionListener {
                override fun onTouchDown() {
                    stopLoopAndTimers()
                    restoreAlphaImmediately()
                    engine.onTouchDown()
                    applySnapshotToWindowAndView()
                }

                override fun onDragStarted() {
                    stopLoopAndTimers()
                    restoreAlphaImmediately()
                    engine.onDragStart()
                    applySnapshotToWindowAndView()
                }

                override fun onDragMoved(newXPx: Float, newYPx: Float) {
                    engine.onDragMove(newXPx, newYPx)
                    applySnapshotToWindowAndView()
                }

                override fun onDragEnded(throwVxPxPerSec: Float, throwVyPxPerSec: Float) {
                    cancelEventTimer()
                    engine.onDragEnd(throwVxPxPerSec, throwVyPxPerSec)
                    lastFrameNanos = 0L
                    applySnapshotAndSchedule()
                }

                override fun onTapped() {
                    cancelEventTimer()
                    engine.onTapped()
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
        syncRuntimeState()
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!isOverlayAttached) return
        density = resources.displayMetrics.density
        engine.updateScreenBounds(readScreenBounds())
        applySnapshotAndSchedule()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        serviceScope.cancel()
        stopLoopAndTimers()

        if (isReceiverRegistered) {
            try {
                unregisterReceiver(screenStateReceiver)
            } catch (_: IllegalArgumentException) {
            }
            isReceiverRegistered = false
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
        overlayParams.width = petSizePx
        overlayParams.height = petSizePx
        overlayParams.x = snapshot.x
        overlayParams.y = snapshot.y
        petView.alpha = currentSettings.baseAlpha
        petView.visibility = if (isPaused) View.GONE else View.VISIBLE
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
                    syncRuntimeState()
                    PetTileService.requestTileUpdate(this@PetOverlayService)
                }
            }
        }

        serviceScope.launch {
            PetWorldState.activeLedge.collect { ledge ->
                cancelEventTimer()
                engine.updateActiveLedge(ledge)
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
                if (uptimeMs > 0L) {
                    onTypingActivityObserved()
                }
            }
        }
    }

    private fun applyLiveSettings(newSettings: PetSettings) {
        val newSizePx = dpToPx(newSettings.clampedSizeDp)
        val sizeChanged = newSizePx != petSizePx
        val parkModeChanged = newSettings.parkMode != currentSettings.parkMode
        currentSettings = newSettings

        if (sizeChanged) {
            petSizePx = newSizePx
            engine.updatePetSize(newSizePx)
            val snapshot = engine.snapshot()
            overlayParams.width = newSizePx
            overlayParams.height = newSizePx
            overlayParams.x = snapshot.x
            overlayParams.y = snapshot.y
            if (isOverlayAttached) {
                try {
                    windowManager.updateViewLayout(petView, overlayParams)
                } catch (_: IllegalArgumentException) {
                }
            }
        }

        if (parkModeChanged) {
            cancelEventTimer()
            engine.updateParkMode(newSettings.parkMode)
            if (isOverlayAttached && isScreenOn && !isPaused) {
                lastFrameNanos = 0L
                applySnapshotAndSchedule()
            }
        }

        if (!newSettings.autoGhostEnabled && isGhostActive) {
            cancelGhostTimer()
            isGhostActive = false
        }

        petView.animate().cancel()
        petView.alpha = effectiveTargetAlpha()
    }

    private fun onTypingActivityObserved() {
        if (!currentSettings.autoGhostEnabled ||
            !isScreenOn ||
            isPaused ||
            !isOverlayAttached ||
            engine.state == PetState.DRAGGING
        ) {
            return
        }

        isGhostActive = true
        val targetGhostAlpha = minOf(currentSettings.baseAlpha, PetPreferences.AUTO_GHOST_ALPHA)
        petView.animate().cancel()
        petView.animate()
            .alpha(targetGhostAlpha)
            .setDuration(GHOST_FADE_OUT_MS)
            .start()

        cancelGhostTimer()
        isGhostRestoreScheduled = true
        mainHandler.postDelayed(ghostRestoreRunnable, PetPreferences.AUTO_GHOST_RESTORE_DELAY_MS)
    }

    private fun restoreAlphaImmediately() {
        cancelGhostTimer()
        isGhostActive = false
        petView.animate().cancel()
        petView.alpha = currentSettings.baseAlpha
    }

    private fun effectiveTargetAlpha(): Float {
        return if (isGhostActive && currentSettings.autoGhostEnabled) {
            minOf(currentSettings.baseAlpha, PetPreferences.AUTO_GHOST_ALPHA)
        } else {
            currentSettings.baseAlpha
        }
    }

    private fun syncRuntimeState() {
        if (!isOverlayAttached) return

        if (!isScreenOn || isPaused) {
            stopLoopAndTimers()
            if (petView.visibility != View.GONE) {
                petView.visibility = View.GONE
            }
            return
        }

        if (petView.visibility != View.VISIBLE) {
            petView.visibility = View.VISIBLE
        }
        petView.alpha = effectiveTargetAlpha()
        lastFrameNanos = 0L
        applySnapshotAndSchedule()
    }

    private fun applySnapshotAndSchedule() {
        if (!isOverlayAttached) return
        applySnapshotToWindowAndView()

        if (!isScreenOn || isPaused) {
            stopLoopAndTimers()
            return
        }

        if (engine.isAnimating) {
            cancelEventTimer()
            if (!isFrameCallbackRegistered) {
                isFrameCallbackRegistered = true
                choreographer.postFrameCallback(frameCallback)
            }
        } else {
            cancelFrameLoop()
            val eventDelayMs = engine.nextScheduledEventDelayMs()
            if (eventDelayMs != null) {
                if (!isEventScheduled) {
                    isEventScheduled = true
                    mainHandler.postDelayed(eventRunnable, eventDelayMs)
                }
            } else {
                cancelEventTimer()
            }
        }
    }

    private fun applySnapshotToWindowAndView() {
        val snapshot = engine.snapshot()
        if (overlayParams.x != snapshot.x ||
            overlayParams.y != snapshot.y ||
            overlayParams.width != petSizePx ||
            overlayParams.height != petSizePx
        ) {
            overlayParams.width = petSizePx
            overlayParams.height = petSizePx
            overlayParams.x = snapshot.x
            overlayParams.y = snapshot.y
            if (isOverlayAttached) {
                try {
                    windowManager.updateViewLayout(petView, overlayParams)
                } catch (_: IllegalArgumentException) {
                }
            }
        }
        petView.render(snapshot.appearance, snapshot.direction)
    }

    private fun stopLoopAndTimers() {
        cancelFrameLoop()
        cancelEventTimer()
        cancelGhostTimer()
        isGhostActive = false
        if (::petView.isInitialized) {
            petView.animate().cancel()
            petView.alpha = currentSettings.baseAlpha
        }
    }

    private fun cancelFrameLoop() {
        if (isFrameCallbackRegistered) {
            choreographer.removeFrameCallback(frameCallback)
            isFrameCallbackRegistered = false
        }
        lastFrameNanos = 0L
    }

    private fun cancelEventTimer() {
        if (isEventScheduled) {
            mainHandler.removeCallbacks(eventRunnable)
            isEventScheduled = false
        }
    }

    private fun cancelGhostTimer() {
        if (isGhostRestoreScheduled) {
            mainHandler.removeCallbacks(ghostRestoreRunnable)
            isGhostRestoreScheduled = false
        }
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * density).roundToInt().coerceAtLeast(16)
    }

    private fun registerScreenStateReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(
            this,
            screenStateReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        isReceiverRegistered = true
    }

    private fun createOverlayLayoutParams(initialX: Int, initialY: Int): WindowManager.LayoutParams {
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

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
                ?.minByOrNull { kotlin.math.abs(it.centerX() - screenCenterX) }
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
        private const val NANOS_PER_SECOND = 1_000_000_000.0
        private const val GHOST_FADE_OUT_MS = 160L
        private const val GHOST_FADE_IN_MS = 450L

        fun createStartIntent(context: Context): Intent {
            return Intent(context, PetOverlayService::class.java).setAction(ACTION_START)
        }

        fun createStopIntent(context: Context): Intent {
            return Intent(context, PetOverlayService::class.java).setAction(ACTION_STOP)
        }
    }
}
