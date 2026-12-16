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
import android.os.SystemClock
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.pixelpet.companion.R
import com.pixelpet.companion.engine.PetEngine
import com.pixelpet.companion.engine.PetScreenBounds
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
 * Foreground overlay service hosting the floating 64dp x 64dp [PetView].
 * Uses explicit specialUse foreground type for Android 14-17 and drops to 0% CPU when paused,
 * resting, or when the screen is off.
 */
class PetOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var notificationManager: NotificationManager
    private lateinit var overlayParams: WindowManager.LayoutParams
    private lateinit var petView: PetView
    private lateinit var engine: PetEngine

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var petSizePx: Int = 0
    private var isOverlayAttached: Boolean = false
    private var isReceiverRegistered: Boolean = false
    private var isScreenOn: Boolean = true
    private var isPaused: Boolean = false
    private var isFrameLoopScheduled: Boolean = false
    private var isWakeScheduled: Boolean = false
    private var lastFrameUptimeMs: Long = 0L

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

    private val frameRunnable = object : Runnable {
        override fun run() {
            isFrameLoopScheduled = false
            if (!isScreenOn || isPaused || !isOverlayAttached) return

            val now = SystemClock.uptimeMillis()
            val dtSec = if (lastFrameUptimeMs == 0L) {
                FRAME_INTERVAL_MS / 1000f
            } else {
                (now - lastFrameUptimeMs) / 1000f
            }
            lastFrameUptimeMs = now

            engine.step(dtSec)
            applySnapshotAndSchedule()
        }
    }

    private val wakeRunnable = Runnable {
        isWakeScheduled = false
        if (!isScreenOn || isPaused || !isOverlayAttached) return@Runnable
        engine.onWakeUpFromRest()
        lastFrameUptimeMs = SystemClock.uptimeMillis()
        applySnapshotAndSchedule()
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
        notificationManager = getSystemService(NotificationManager::class.java)

        val powerManager = getSystemService(PowerManager::class.java)
        isScreenOn = powerManager?.isInteractive ?: true
        isPaused = PetWorldState.isPetPaused.value

        val density = resources.displayMetrics.density
        petSizePx = (PET_SIZE_DP * density).roundToInt().coerceAtLeast(16)
        val screenBounds = readScreenBounds()

        engine = PetEngine(
            petSizePx = petSizePx,
            density = density,
            initialBounds = screenBounds,
        )

        overlayParams = createOverlayLayoutParams(engine.snapshot().x, engine.snapshot().y)
        petView = PetView(this).apply {
            windowOriginProvider = { overlayParams.x to overlayParams.y }
            interactionListener = object : PetView.PetInteractionListener {
                override fun onDragStarted() {
                    stopLoopAndTimers()
                    engine.onDragStart()
                    applySnapshotToWindowAndView()
                }

                override fun onDragMoved(newXPx: Float, newYPx: Float) {
                    engine.onDragMove(newXPx, newYPx)
                    applySnapshotToWindowAndView()
                }

                override fun onDragEnded(throwVxPxPerSec: Float, throwVyPxPerSec: Float) {
                    engine.onDragEnd(throwVxPxPerSec, throwVyPxPerSec)
                    lastFrameUptimeMs = SystemClock.uptimeMillis()
                    applySnapshotAndSchedule()
                }
            }
        }

        registerScreenStateReceiver()
        observeWorldState()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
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
        overlayParams.x = snapshot.x
        overlayParams.y = snapshot.y
        petView.visibility = if (isPaused) View.GONE else View.VISIBLE
        windowManager.addView(petView, overlayParams)
        isOverlayAttached = true
        petView.render(snapshot.frame, snapshot.direction)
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
                engine.updateActiveLedge(ledge)
                if (isOverlayAttached && isScreenOn && !isPaused) {
                    lastFrameUptimeMs = SystemClock.uptimeMillis()
                    applySnapshotAndSchedule()
                }
            }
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
        lastFrameUptimeMs = SystemClock.uptimeMillis()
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
            cancelWakeTimer()
            if (!isFrameLoopScheduled) {
                isFrameLoopScheduled = true
                mainHandler.postDelayed(frameRunnable, FRAME_INTERVAL_MS)
            }
        } else {
            cancelFrameLoop()
            val wakeDelayMs = engine.nextRestWakeDelayMs()
            if (wakeDelayMs != null) {
                if (!isWakeScheduled) {
                    isWakeScheduled = true
                    mainHandler.postDelayed(wakeRunnable, wakeDelayMs)
                }
            } else {
                cancelWakeTimer()
            }
        }
    }

    private fun applySnapshotToWindowAndView() {
        val snapshot = engine.snapshot()
        if (overlayParams.x != snapshot.x || overlayParams.y != snapshot.y) {
            overlayParams.x = snapshot.x
            overlayParams.y = snapshot.y
            if (isOverlayAttached) {
                try {
                    windowManager.updateViewLayout(petView, overlayParams)
                } catch (_: IllegalArgumentException) {
                }
            }
        }
        petView.render(snapshot.frame, snapshot.direction)
    }

    private fun stopLoopAndTimers() {
        cancelFrameLoop()
        cancelWakeTimer()
    }

    private fun cancelFrameLoop() {
        if (isFrameLoopScheduled) {
            mainHandler.removeCallbacks(frameRunnable)
            isFrameLoopScheduled = false
        }
        lastFrameUptimeMs = 0L
    }

    private fun cancelWakeTimer() {
        if (isWakeScheduled) {
            mainHandler.removeCallbacks(wakeRunnable)
            isWakeScheduled = false
        }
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
            return PetScreenBounds(
                widthPx = bounds.width(),
                heightPx = bounds.height(),
                topInsetPx = insets.top,
                bottomInsetPx = insets.bottom,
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
        )
    }

    private fun ensureNotificationChannel() {
        val existing = notificationManager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_MIN,
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
            setSound(null, null)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun buildNotification(paused: Boolean): Notification {
        val openDashboardIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openDashboardIntent,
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

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_pet_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(contentPendingIntent)
            .build()
    }

    companion object {
        const val ACTION_START = "com.pixelpet.companion.action.START_OVERLAY"
        const val ACTION_STOP = "com.pixelpet.companion.action.STOP_OVERLAY"

        private const val CHANNEL_ID = "pixel_pet_overlay_channel"
        private const val NOTIFICATION_ID = 1001
        private const val PET_SIZE_DP = 64
        private const val FRAME_INTERVAL_MS = 70L // ~14.3 FPS max during motion

        fun createStartIntent(context: Context): Intent {
            return Intent(context, PetOverlayService::class.java).setAction(ACTION_START)
        }

        fun createStopIntent(context: Context): Intent {
            return Intent(context, PetOverlayService::class.java).setAction(ACTION_STOP)
        }
    }
}
