package com.pixelpet.companion.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.pixelpet.companion.state.LedgeBounds
import com.pixelpet.companion.state.PetWorldState

/**
 * Battery-conscious AccessibilityService that inspects ONLY whitelisted foreground apps
 * to detect visible editable text inputs as perch ledges and typing events for Auto-Ghost.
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

        if (eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED ||
            eventType == AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED
        ) {
            val eventPkg = event.packageName?.toString()
            val activePkg = PetWorldState.activeForegroundPackage.value
            if (eventPkg in WHITELISTED_PACKAGES || activePkg in WHITELISTED_PACKAGES) {
                if (isTypingEventFromEditableInput(event)) {
                    PetWorldState.notifyTypingActivity(now)
                    if (PetWorldState.activeLedge.value != null) {
                        return
                    }
                }
            }
            if (PetWorldState.activeLedge.value != null) {
                return
            }
        }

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
            return
        }

        try {
            val packageName = rootNode.packageName?.toString()
            PetWorldState.updateForegroundPackage(packageName)

            if (packageName == null || packageName !in WHITELISTED_PACKAGES) {
                PetWorldState.updateActiveLedge(null)
                return
            }

            val ledge = findBestInputLedge(rootNode, packageName)
            PetWorldState.updateActiveLedge(ledge)
        } finally {
            rootNode.safeRecycle()
        }
    }

    override fun onInterrupt() {
        PetWorldState.updateActiveLedge(null)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        PetWorldState.setAccessibilityConnected(false)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        PetWorldState.setAccessibilityConnected(false)
        super.onDestroy()
    }

    private fun isTypingEventFromEditableInput(event: AccessibilityEvent): Boolean {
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

    private fun findBestInputLedge(root: AccessibilityNodeInfo, packageName: String): LedgeBounds? {
        val density = resources.displayMetrics.density
        val minWidthPx = (MIN_LEDGE_WIDTH_DP * density).toInt()
        val minHeightPx = (MIN_LEDGE_HEIGHT_DP * density).toInt()
        val minTopPx = (MIN_LEDGE_TOP_DP * density).toInt()
        val maxBottomPx = resources.displayMetrics.heightPixels

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        var visited = 0
        var bestCandidate: LedgeBounds? = null
        val rect = Rect()

        while (queue.isNotEmpty() && visited < MAX_TRAVERSAL_NODES) {
            val node = queue.removeFirst()
            visited++

            val isRoot = node === root
            try {
                val isVisible = node.isVisibleToUser
                if (isVisible) {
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

        return bestCandidate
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
        val WHITELISTED_PACKAGES: Set<String> = setOf(
            "com.whatsapp",
            "com.google.android.apps.bard",
            "com.google.android.googlequicksearchbox",
            "com.android.chrome",
        )

        private val EDITABLE_CLASS_NAMES: Set<String> = setOf(
            "android.widget.EditText",
            "androidx.appcompat.widget.AppCompatEditText",
            "android.widget.AutoCompleteTextView",
            "android.widget.MultiAutoCompleteTextView",
        )

        private const val CONTENT_SCAN_THROTTLE_MS = 180L
        private const val MAX_TRAVERSAL_NODES = 160
        private const val MIN_LEDGE_WIDTH_DP = 100f
        private const val MIN_LEDGE_HEIGHT_DP = 20f
        private const val MIN_LEDGE_TOP_DP = 48f
    }
}
