package com.pixelpet.companion.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.pixelpet.companion.state.KeyboardBounds
import com.pixelpet.companion.state.LedgeBounds
import com.pixelpet.companion.state.PetWorldState

/**
 * Privacy-preserving, battery-conscious AccessibilityService for Phase 2:
 * - Detects visible IME keyboard bounds (without reading any typed characters)
 * - Detects password input focus so the pet immediately turns away / hides eyes
 * - Detects typing pulses, scroll impulses, foreground app package, and status-bar fullscreen state
 * - Finds visible editable input ledges for occasional UI perching
 */
class PetAccessibilityService : AccessibilityService() {

    private var lastContentScanUptimeMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        PetWorldState.setAccessibilityConnected(true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (PetWorldState.isPetPaused.value || !PetWorldState.isServiceRunning.value) return
        if (event == null) return

        val now = SystemClock.uptimeMillis()
        val eventType = event.eventType

        // Fast path 1: Scroll impulses (auto-dim + ledge dodge + doomscroll burst tracking)
        if (eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            PetWorldState.notifyScrollActivity(now)
            return
        }

        // Fast path 2: Typing & password field detection (never reads event.text)
        if (eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED ||
            eventType == AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED ||
            eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED
        ) {
            val isPassword = isEventFromPasswordNode(event)
            if (isPassword) {
                PetWorldState.setPasswordFieldFocused(true)
                inspectWindows()
                return
            }

            if (eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED && !isEventFromEditableInput(event)) {
                PetWorldState.setPasswordFieldFocused(false)
            } else if (eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) {
                PetWorldState.setPasswordFieldFocused(false)
                PetWorldState.notifyTypingActivity(now)
            } else if (isEventFromEditableInput(event)) {
                PetWorldState.setPasswordFieldFocused(false)
            }

            if (eventType != AccessibilityEvent.TYPE_VIEW_FOCUSED &&
                PetWorldState.keyboardBounds.value != null
            ) {
                return
            }
        }

        // Fast path 3: Window layout inspection (IME keyboard + status bar visibility)
        inspectWindows()

        if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            now - lastContentScanUptimeMs < CONTENT_SCAN_THROTTLE_MS
        ) {
            return
        }
        lastContentScanUptimeMs = now

        val rootNode = resolveActiveApplicationRoot()
        if (rootNode == null) {
            PetWorldState.updateForegroundPackage(null)
            PetWorldState.updateActiveLedge(null)
            PetWorldState.setPasswordFieldFocused(false)
            return
        }

        try {
            val packageName = rootNode.packageName?.toString()
            PetWorldState.updateForegroundPackage(packageName)

            val scan = scanApplicationTree(rootNode, packageName ?: "", PetWorldState.keyboardBounds.value)
            PetWorldState.setPasswordFieldFocused(scan.hasFocusedPasswordField)
            PetWorldState.updateActiveLedge(scan.bestLedge)
        } finally {
            rootNode.safeRecycle()
        }
    }

    override fun onInterrupt() {
        PetWorldState.updateActiveLedge(null)
        PetWorldState.updateKeyboardBounds(null)
        PetWorldState.setPasswordFieldFocused(false)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        PetWorldState.setAccessibilityConnected(false)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        PetWorldState.setAccessibilityConnected(false)
        super.onDestroy()
    }

    private fun inspectWindows() {
        val windowList = windows ?: return
        val density = resources.displayMetrics.density
        val displayHeight = resources.displayMetrics.heightPixels
        val minKeyboardHeightPx = (MIN_KEYBOARD_HEIGHT_DP * density).toInt()
        val maxStatusBarHeightPx = (MAX_STATUS_BAR_HEIGHT_DP * density).toInt()

        var detectedKeyboard: KeyboardBounds? = null
        var hasTopSystemBar = false
        var appCoversEntireHeight = false
        val rect = Rect()

        for (window in windowList) {
            window.getBoundsInScreen(rect)
            when (window.type) {
                AccessibilityWindowInfo.TYPE_INPUT_METHOD -> {
                    if (rect.height() >= minKeyboardHeightPx && rect.width() > 0) {
                        detectedKeyboard = KeyboardBounds(
                            left = rect.left,
                            top = rect.top,
                            right = rect.right,
                            bottom = rect.bottom,
                        )
                    }
                }

                AccessibilityWindowInfo.TYPE_SYSTEM -> {
                    if (rect.top <= 4 && rect.height() in 1..maxStatusBarHeightPx) {
                        hasTopSystemBar = true
                    }
                }

                AccessibilityWindowInfo.TYPE_APPLICATION -> {
                    if (rect.top <= 2 && rect.bottom >= displayHeight - 2) {
                        appCoversEntireHeight = true
                    }
                }
            }
        }

        PetWorldState.updateKeyboardBounds(detectedKeyboard)
        PetWorldState.setSystemStatusBarHidden(!hasTopSystemBar && appCoversEntireHeight)
    }

    private fun isEventFromPasswordNode(event: AccessibilityEvent): Boolean {
        if (event.isPassword) return true
        val source = event.source ?: return false
        return try {
            source.isPassword
        } finally {
            source.safeRecycle()
        }
    }

    private fun isEventFromEditableInput(event: AccessibilityEvent): Boolean {
        val eventClass = event.className?.toString()
        if (eventClass != null && eventClass in EDITABLE_CLASS_NAMES) {
            return true
        }
        val source = event.source
        if (source != null) {
            return try {
                source.isEditable
            } finally {
                source.safeRecycle()
            }
        }
        return event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED &&
            PetWorldState.activeLedge.value != null
    }

    private fun resolveActiveApplicationRoot(): AccessibilityNodeInfo? {
        val activeRoot = rootInActiveWindow
        if (activeRoot != null) {
            val activePkg = activeRoot.packageName?.toString()
            val windowType = activeRoot.window?.type
            if (windowType == AccessibilityWindowInfo.TYPE_APPLICATION &&
                activePkg != null &&
                activePkg != "com.android.systemui"
            ) {
                return activeRoot
            }
            activeRoot.safeRecycle()
        }

        val appWindow = windows
            ?.asSequence()
            ?.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            ?.maxByOrNull { it.layer }
            ?: return null

        return appWindow.root
    }

    private data class TreeScanResult(
        val bestLedge: LedgeBounds?,
        val hasFocusedPasswordField: Boolean,
    )

    private fun scanApplicationTree(
        root: AccessibilityNodeInfo,
        packageName: String,
        keyboard: KeyboardBounds?,
    ): TreeScanResult {
        val density = resources.displayMetrics.density
        val minWidthPx = (MIN_LEDGE_WIDTH_DP * density).toInt()
        val minHeightPx = (MIN_LEDGE_HEIGHT_DP * density).toInt()
        val minTopPx = (MIN_LEDGE_TOP_DP * density).toInt()
        val maxBottomPx = keyboard?.top ?: resources.displayMetrics.heightPixels

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        var visited = 0
        var bestCandidate: LedgeBounds? = null
        var hasFocusedPassword = false
        val rect = Rect()

        while (queue.isNotEmpty() && visited < MAX_TRAVERSAL_NODES) {
            val node = queue.removeFirst()
            visited++

            val isRoot = node === root
            try {
                if (node.isVisibleToUser) {
                    if (node.isPassword && node.isFocused) {
                        hasFocusedPassword = true
                    }
                    if (isCandidateTextField(node)) {
                        node.getBoundsInScreen(rect)
                        if (rect.width() >= minWidthPx &&
                            rect.height() >= minHeightPx &&
                            rect.top >= minTopPx &&
                            rect.bottom <= maxBottomPx
                        ) {
                            val candidate = LedgeBounds(
                                left = rect.left,
                                top = rect.top,
                                right = rect.right,
                                bottom = rect.bottom,
                                sourcePackage = packageName,
                                isFocused = node.isFocused,
                            )
                            if (isBetterCandidate(candidate, bestCandidate)) {
                                bestCandidate = candidate
                            }
                        }
                    }

                    val childCount = node.childCount
                    for (i in 0 until childCount) {
                        if (visited + queue.size >= MAX_TRAVERSAL_NODES) break
                        val child = node.getChild(i) ?: continue
                        queue.addLast(child)
                    }
                }
            } finally {
                if (!isRoot) {
                    node.safeRecycle()
                }
            }
        }

        while (queue.isNotEmpty()) {
            val remaining = queue.removeFirst()
            if (remaining !== root) {
                remaining.safeRecycle()
            }
        }

        return TreeScanResult(
            bestLedge = bestCandidate,
            hasFocusedPasswordField = hasFocusedPassword,
        )
    }

    private fun isCandidateTextField(node: AccessibilityNodeInfo): Boolean {
        if (node.isEditable) return true
        val className = node.className?.toString() ?: return false
        return className in EDITABLE_CLASS_NAMES
    }

    private fun isBetterCandidate(candidate: LedgeBounds, current: LedgeBounds?): Boolean {
        if (current == null) return true
        if (candidate.isFocused != current.isFocused) {
            return candidate.isFocused
        }
        return candidate.bottom > current.bottom
    }

    @Suppress("DEPRECATION")
    private fun AccessibilityNodeInfo.safeRecycle() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            try {
                recycle()
            } catch (_: IllegalStateException) {
            }
        }
    }

    companion object {
        private val EDITABLE_CLASS_NAMES: Set<String> = setOf(
            "android.widget.EditText",
            "androidx.appcompat.widget.AppCompatEditText",
            "android.widget.AutoCompleteTextView",
            "android.widget.MultiAutoCompleteTextView",
        )

        private const val CONTENT_SCAN_THROTTLE_MS = 220L
        private const val MAX_TRAVERSAL_NODES = 120
        private const val MIN_LEDGE_WIDTH_DP = 100f
        private const val MIN_LEDGE_HEIGHT_DP = 20f
        private const val MIN_LEDGE_TOP_DP = 48f
        private const val MIN_KEYBOARD_HEIGHT_DP = 100f
        private const val MAX_STATUS_BAR_HEIGHT_DP = 120f
    }
}
