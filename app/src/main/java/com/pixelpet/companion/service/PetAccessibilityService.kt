package com.pixelpet.companion.service

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.pixelpet.companion.triggers.LiveChipTracker
import com.pixelpet.companion.state.AppCategoryClassifier
import com.pixelpet.companion.state.KeyboardBounds
import com.pixelpet.companion.state.LedgeBounds
import com.pixelpet.companion.state.PetWorldState

import com.pixelpet.companion.triggers.ClipboardActionDetector
import com.pixelpet.companion.triggers.ClipboardVisualSignal
import java.lang.ref.WeakReference

/**
 * Privacy-first AccessibilityService:
 * - Reads ONLY structural window geometry, focus flags, and foreground package names.
 * - NEVER reads or logs AccessibilityEvent.text content, ClipboardManager, or notification text.
 * - Ignores own package notifications to prevent self-notification feedback loops.
 */
class PetAccessibilityService : AccessibilityService() {

    private var lastInspectUptimeMs = 0L
    private var cachedPackageName = ""
    private var hasCopiedPaperVisual = false
    private var isClockAlarmOverlayShowing = false
    private val shadeTracker = ShadeTracker()
    private var wasFullscreenApp = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val shadeRecheck = Runnable { inspectActiveWindows(force = true) }
    private var lastScreenshotPulseMs = 0L
    private var lastMediaNotifPulseMs = 0L
    private var lastClipboardPulseMs = 0L
    private val typingRhythmTracker = com.pixelpet.companion.triggers.TypingRhythmTracker()

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstanceRef = WeakReference(this)
        PetWorldState.setAccessibilityConnected(true)
        inspectActiveWindows(force = true)
        PetAutoStart.startIfWanted(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val now = SystemClock.uptimeMillis()
        val pkg = event.packageName?.toString()
        val cls = event.className?.toString()

        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                val deltaY = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    event.scrollDeltaY
                } else {
                    0
                }
                PetWorldState.recordScrollEvent(now, deltaY)
                if (now - lastInspectUptimeMs >= INSPECT_THROTTLE_MS) {
                    inspectActiveWindows(force = false)
                }
                return
            }

            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                val shortLabel = event.text?.firstOrNull()?.toString()
                    ?.takeIf { it.length <= 24 }
                    ?: event.contentDescription?.toString()?.takeIf { it.length <= 24 }
                val clipSignal = ClipboardActionDetector.detectClipboardVisualEvent(
                    isWindowOrClickEvent = true,
                    isTextChangedEvent = false,
                    packageName = pkg,
                    className = cls,
                    shortActionLabel = shortLabel,
                    addedCount = 0,
                    removedCount = 0,
                    isPassword = false,
                    hasCopiedPaper = hasCopiedPaperVisual
                )
                emitClipboardSignalIfNeeded(clipSignal, now)
                return
            }

            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED -> {
                val src = event.source
                val isPwd = src?.isPassword == true || event.isPassword
                PetWorldState.updatePasswordFocus(isPwd)
                if (isPwd) {
                    typingRhythmTracker.reset()
                } else {
                    PetWorldState.recordTypingEvent(now)
                    if (event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) {
                        typingRhythmTracker.recordChange(
                            uptimeMs = now,
                            addedCount = event.addedCount,
                            removedCount = event.removedCount,
                            isPasswordField = false
                        )?.let { rhythm ->
                            PetWorldState.recordTypingRhythmEvent(rhythm)
                        }
                    }
                }
                if (event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) {
                    val clipSignal = ClipboardActionDetector.detectClipboardVisualEvent(
                        isWindowOrClickEvent = false,
                        isTextChangedEvent = true,
                        packageName = pkg,
                        className = cls,
                        shortActionLabel = null,
                        addedCount = event.addedCount,
                        removedCount = event.removedCount,
                        isPassword = isPwd,
                        hasCopiedPaper = hasCopiedPaperVisual
                    )
                    emitClipboardSignalIfNeeded(clipSignal, now)
                }
                if (now - lastInspectUptimeMs >= TYPING_INSPECT_THROTTLE_MS) {
                    inspectFocusedLedgeOnly(src, pkg)
                    inspectActiveWindows(force = false)
                }
                return
            }

            AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED -> {
                if (!pkg.isNullOrBlank() && pkg != packageName) {
                    // Toasts also arrive here, but without a Notification payload: they leave no icon.
                    val notification = event.parcelableData as? android.app.Notification
                    // Live chip (timer/navigation): only the ongoing flag and category are read, no text.
                    val chipKind = notification?.let {
                        LiveChipTracker.classify(
                            packageName = pkg,
                            category = it.category,
                            ongoing = (it.flags and android.app.Notification.FLAG_ONGOING_EVENT) != 0
                        )
                    }
                    PetWorldState.recordNotificationEvent(
                        now,
                        iconPackage = if (notification != null) pkg else null,
                        liveChipKind = chipKind
                    )
                    if (ClipboardActionDetector.detectMediaNotificationPackage(pkg) &&
                        now - lastMediaNotifPulseMs >= MEDIA_NOTIF_THROTTLE_MS
                    ) {
                        lastMediaNotifPulseMs = now
                        PetWorldState.recordMediaTrackChangedEvent()
                    }
                }
                return
            }

            AccessibilityEvent.TYPE_VIEW_FOCUSED -> {
                val src = event.source
                PetWorldState.updatePasswordFocus(src?.isPassword == true)
                inspectFocusedLedgeOnly(src, pkg)
                inspectActiveWindows(force = true)
                return
            }

            AccessibilityEvent.TYPE_WINDOWS_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                    if (ClipboardActionDetector.detectScreenshotWindow(pkg, cls) &&
                        now - lastScreenshotPulseMs >= SCREENSHOT_THROTTLE_MS
                    ) {
                        lastScreenshotPulseMs = now
                        PetWorldState.recordScreenshotEvent()
                    }
                    val clipSignal = ClipboardActionDetector.detectClipboardVisualEvent(
                        isWindowOrClickEvent = true,
                        isTextChangedEvent = false,
                        packageName = pkg,
                        className = cls,
                        shortActionLabel = null,
                        addedCount = 0,
                        removedCount = 0,
                        isPassword = false,
                        hasCopiedPaper = hasCopiedPaperVisual
                    )
                    emitClipboardSignalIfNeeded(clipSignal, now)

                    val alarmAlertNow = ClipboardActionDetector.detectClockAlarmAlertWindow(pkg, cls)
                    if (alarmAlertNow) {
                        if (!isClockAlarmOverlayShowing) PetWorldState.recordAlarmAlertShownEvent()
                        isClockAlarmOverlayShowing = true
                    } else if (isClockAlarmOverlayShowing) {
                        isClockAlarmOverlayShowing = false
                        PetWorldState.recordAlarmDismissedEvent()
                    }
                }
                val force = event.eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                inspectActiveWindows(force = force)
            }
        }
    }

    private fun emitClipboardSignalIfNeeded(signal: ClipboardVisualSignal?, now: Long) {
        if (signal == null || now - lastClipboardPulseMs < CLIPBOARD_THROTTLE_MS) return
        lastClipboardPulseMs = now
        when (signal) {
            ClipboardVisualSignal.COPY -> {
                hasCopiedPaperVisual = true
                PetWorldState.recordClipboardVisualEvent(isPaste = false)
            }
            ClipboardVisualSignal.PASTE -> {
                hasCopiedPaperVisual = false
                PetWorldState.recordClipboardVisualEvent(isPaste = true)
            }
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (activeInstanceRef?.get() === this) {
            activeInstanceRef = null
        }
        hasCopiedPaperVisual = false
        isClockAlarmOverlayShowing = false
        mainHandler.removeCallbacks(shadeRecheck)
        typingRhythmTracker.reset()
        PetWorldState.resetAccessibilityState()
        super.onDestroy()
    }

    private fun inspectFocusedLedgeOnly(sourceNode: AccessibilityNodeInfo?, pkg: String?) {
        val node = sourceNode ?: return
        if (!node.isEditable && !node.isFocused) return
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (rect.width() <= 0 || rect.height() <= 0) return
        PetWorldState.updateFocusedLedge(
            LedgeBounds(
                left = rect.left,
                top = rect.top,
                right = rect.right,
                bottom = rect.bottom,
                sourcePackage = pkg ?: cachedPackageName,
                isFocused = true
            )
        )
    }

    /** The keyguard can change without a window event, so the overlay asks after display-on and unlock. */
    fun recheckWindows() = inspectActiveWindows(force = true)

    private fun inspectActiveWindows(force: Boolean) {
        val now = SystemClock.uptimeMillis()
        if (!force && now - lastInspectUptimeMs < INSPECT_THROTTLE_MS) {
            return
        }
        lastInspectUptimeMs = now

        val windowList = runCatching { windows }.getOrNull().orEmpty()
        var keyboardBounds: KeyboardBounds? = null
        var focusedAppWindow: AccessibilityWindowInfo? = null
        var activeAppPkg = cachedPackageName
        var hasSystemStatusOrNavBar = false
        var hasLargeSystemPanel = false
        var appWindowSeen = false
        var topMostAppCoversFullScreen = false

        val (screenW, screenH) = readScreenDimensions()

        for (win in windowList) {
            when (win.type) {
                AccessibilityWindowInfo.TYPE_INPUT_METHOD -> {
                    val rect = Rect()
                    win.getBoundsInScreen(rect)
                    if (rect.height() > 60 && rect.width() > 60) {
                        keyboardBounds = KeyboardBounds(rect.left, rect.top, rect.right, rect.bottom)
                    }
                }

                AccessibilityWindowInfo.TYPE_SYSTEM -> {
                    val rect = Rect()
                    win.getBoundsInScreen(rect)
                    when (SystemWindows.classify(rect.width(), rect.height(), screenW, screenH, resources.displayMetrics.density)) {
                        SystemWindows.Kind.BAR -> hasSystemStatusOrNavBar = true
                        // Overlays of other apps can be large as well; only SystemUI draws the shade.
                        SystemWindows.Kind.LARGE_PANEL ->
                            if (runCatching { win.root }.getOrNull()?.packageName == SYSTEM_UI_PACKAGE) hasLargeSystemPanel = true
                        SystemWindows.Kind.SMALL_POPUP -> Unit
                    }
                }

                AccessibilityWindowInfo.TYPE_APPLICATION -> {
                    val root = runCatching { win.root }.getOrNull()
                    val pkg = root?.packageName?.toString().orEmpty()
                    appWindowSeen = true
                    if (pkg.isNotBlank() && pkg != packageName) {
                        if (win.isActive || win.isFocused || focusedAppWindow == null) {
                            focusedAppWindow = win
                            activeAppPkg = pkg
                        }
                        val rect = Rect()
                        win.getBoundsInScreen(rect)
                        if (rect.width() >= screenW - 8 && rect.height() >= screenH - 8) {
                            topMostAppCoversFullScreen = true
                        }
                    }
                }
            }
        }

        if (activeAppPkg.isBlank()) {
            val fallbackRoot = runCatching { rootInActiveWindow }.getOrNull()
            val fallbackPkg = fallbackRoot?.packageName?.toString().orEmpty()
            if (fallbackPkg.isNotBlank() && fallbackPkg != packageName) {
                activeAppPkg = fallbackPkg
            }
        }

        cachedPackageName = activeAppPkg

        var focusedLedge: LedgeBounds? = null
        var isPasswordFocused = false

        val inspectRoot = runCatching { focusedAppWindow?.root ?: rootInActiveWindow }.getOrNull()
        if (inspectRoot != null) {
            val focusedInput = runCatching {
                inspectRoot.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            }.getOrNull()
            if (focusedInput != null) {
                isPasswordFocused = focusedInput.isPassword
                val r = Rect()
                focusedInput.getBoundsInScreen(r)
                if (r.width() > 0 && r.height() > 0) {
                    focusedLedge = LedgeBounds(
                        left = r.left,
                        top = r.top,
                        right = r.right,
                        bottom = r.bottom,
                        sourcePackage = activeAppPkg,
                        isFocused = true
                    )
                }
            }
        }

        val category = AppCategoryClassifier.classify(activeAppPkg)
        val locked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        val isFullscreenApp = SystemWindows.isFullscreen(
            barVisible = hasSystemStatusOrNavBar,
            appWindowSeen = appWindowSeen,
            appCoversScreen = topMostAppCoversFullScreen,
            keyboardVisible = keyboardBounds != null,
            largePanel = hasLargeSystemPanel,
            keyguardLocked = locked,
            previous = wasFullscreenApp
        )
        wasFullscreenApp = isFullscreenApp
        val isShadeOpen = shadeTracker.update(hasLargeSystemPanel, locked, now)
        mainHandler.removeCallbacks(shadeRecheck)
        if (shadeTracker.recheckInMs > 0L) mainHandler.postDelayed(shadeRecheck, shadeTracker.recheckInMs)
        val isPortraitVideo =
            category == com.pixelpet.companion.state.AppCategory.PORTRAIT_VIDEO && screenH >= screenW

        PetWorldState.updateWindowInspection(
            activePackageName = activeAppPkg,
            appCategory = category,
            keyboardBounds = keyboardBounds,
            focusedLedge = focusedLedge,
            isPasswordFieldFocused = isPasswordFocused,
            isFullscreenApp = isFullscreenApp,
            isPortraitVideoApp = isPortraitVideo,
            isShadeOpen = isShadeOpen
        )
    }

    private fun readScreenDimensions(): Pair<Int, Int> {
        val wm = getSystemService(WindowManager::class.java)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val dm = resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (activeInstanceRef?.get() === this) {
            activeInstanceRef = null
        }
        mainHandler.removeCallbacks(shadeRecheck)
        typingRhythmTracker.reset()
        PetWorldState.resetAccessibilityState()
        return super.onUnbind(intent)
    }

    companion object {
        @Volatile
        private var activeInstanceRef: WeakReference<PetAccessibilityService>? = null

        fun currentInstance(): PetAccessibilityService? = activeInstanceRef?.get()

        fun currentWindowManager(): WindowManager? =
            activeInstanceRef?.get()?.getSystemService(WINDOW_SERVICE) as? WindowManager

        private const val SYSTEM_UI_PACKAGE = "com.android.systemui"
        private const val INSPECT_THROTTLE_MS = 180L
        private const val TYPING_INSPECT_THROTTLE_MS = 120L
        private const val SCREENSHOT_THROTTLE_MS = 3_000L
        private const val MEDIA_NOTIF_THROTTLE_MS = 4_000L
        private const val CLIPBOARD_THROTTLE_MS = 1_500L
    }
}
