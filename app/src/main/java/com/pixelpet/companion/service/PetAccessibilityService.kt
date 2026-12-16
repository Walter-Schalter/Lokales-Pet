package com.pixelpet.companion.service

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.pixelpet.companion.state.AppCategoryClassifier
import com.pixelpet.companion.state.KeyboardBounds
import com.pixelpet.companion.state.LedgeBounds
import com.pixelpet.companion.state.PetWorldState

/**
 * Privacy-first AccessibilityService:
 * - Reads ONLY structural window geometry, focus flags, and foreground package names.
 * - NEVER reads or logs AccessibilityEvent.text, nodeInfo.text, or notification text.
 * - Ignores own package notifications to prevent self-notification feedback loops.
 */
class PetAccessibilityService : AccessibilityService() {

    private var lastInspectUptimeMs = 0L
    private var cachedPackageName = ""

    override fun onServiceConnected() {
        super.onServiceConnected()
        PetWorldState.setAccessibilityConnected(true)
        inspectActiveWindows(force = true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val now = SystemClock.uptimeMillis()

        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                PetWorldState.recordScrollEvent(now)
                if (now - lastInspectUptimeMs >= INSPECT_THROTTLE_MS) {
                    inspectActiveWindows(force = false)
                }
                return
            }

            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED -> {
                val src = event.source
                val isPwd = src?.isPassword == true
                PetWorldState.updatePasswordFocus(isPwd)
                if (!isPwd) {
                    PetWorldState.recordTypingEvent(now)
                }
                if (now - lastInspectUptimeMs >= TYPING_INSPECT_THROTTLE_MS) {
                    inspectFocusedLedgeOnly(src, event.packageName?.toString())
                    inspectActiveWindows(force = false)
                }
                return
            }

            AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED -> {
                val pkg = event.packageName?.toString()
                if (!pkg.isNullOrBlank() && pkg != packageName) {
                    PetWorldState.recordNotificationEvent(now)
                }
                return
            }

            AccessibilityEvent.TYPE_VIEW_FOCUSED -> {
                val src = event.source
                PetWorldState.updatePasswordFocus(src?.isPassword == true)
                inspectFocusedLedgeOnly(src, event.packageName?.toString())
                inspectActiveWindows(force = true)
                return
            }

            AccessibilityEvent.TYPE_WINDOWS_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                val force = event.eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                inspectActiveWindows(force = force)
            }
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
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
                    hasSystemStatusOrNavBar = true
                }

                AccessibilityWindowInfo.TYPE_APPLICATION -> {
                    val root = runCatching { win.root }.getOrNull()
                    val pkg = root?.packageName?.toString().orEmpty()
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
        val isFullscreenApp =
            topMostAppCoversFullScreen && !hasSystemStatusOrNavBar && keyboardBounds == null
        val isPortraitVideo =
            category == com.pixelpet.companion.state.AppCategory.PORTRAIT_VIDEO && screenH >= screenW

        PetWorldState.updateWindowInspection(
            activePackageName = activeAppPkg,
            appCategory = category,
            keyboardBounds = keyboardBounds,
            focusedLedge = focusedLedge,
            isPasswordFieldFocused = isPasswordFocused,
            isFullscreenApp = isFullscreenApp,
            isPortraitVideoApp = isPortraitVideo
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

    companion object {
        private const val INSPECT_THROTTLE_MS = 180L
        private const val TYPING_INSPECT_THROTTLE_MS = 120L
    }
}
