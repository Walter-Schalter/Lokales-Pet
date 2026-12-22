package com.pixelpet.companion.service

/**
 * Tells bars, the pulled-down notification shade / quick settings and small system popups (volume, heads-up)
 * apart by size, and derives "app is fullscreen" from that. Pure Kotlin; only geometry and "is it SystemUI?" go in.
 */
object SystemWindows {

    enum class Kind { BAR, LARGE_PANEL, SMALL_POPUP }

    fun classify(width: Int, height: Int, screenW: Int, screenH: Int, density: Float): Kind {
        val maxBar = MAX_BAR_THICKNESS_DP * density
        val spansWidth = width >= screenW * 0.95f
        val spansHeight = height >= screenH * 0.95f
        return when {
            spansWidth && height <= maxBar -> Kind.BAR // status bar, navigation bar below
            spansHeight && width <= maxBar -> Kind.BAR // navigation bar at the side (landscape)
            width >= screenW * 0.9f && height >= screenH * 0.5f -> Kind.LARGE_PANEL
            else -> Kind.SMALL_POPUP
        }
    }

    /**
     * A visible bar means "not fullscreen"; a volume or heads-up window says nothing about it. While a large
     * panel hides the app from the window list, or the list is briefly empty, the last known value stays.
     */
    fun isFullscreen(
        barVisible: Boolean,
        appWindowSeen: Boolean,
        appCoversScreen: Boolean,
        keyboardVisible: Boolean,
        largePanel: Boolean,
        keyguardLocked: Boolean,
        previous: Boolean
    ): Boolean = when {
        barVisible || keyboardVisible -> false
        largePanel -> previous && !keyguardLocked
        appWindowSeen -> appCoversScreen
        else -> previous && !keyguardLocked
    }

    private const val MAX_BAR_THICKNESS_DP = 64f
}

/**
 * The lock screen and the open shade are the same SystemUI window, only the keyguard state differs. Right after
 * unlocking that window is still listed for a moment; [graceMs] keeps the pet from blinking then.
 */
class ShadeTracker(private val graceMs: Long = 700L) {
    private var lastLockedAtMs = Long.MIN_VALUE / 2

    /** Look again after this many ms, because a large window was ignored for the grace period; 0 = no need. */
    var recheckInMs = 0L
        private set

    fun update(largePanel: Boolean, keyguardLocked: Boolean, nowMs: Long): Boolean {
        recheckInMs = 0L
        if (keyguardLocked) {
            lastLockedAtMs = nowMs
            return false
        }
        if (!largePanel) return false
        val left = lastLockedAtMs + graceMs - nowMs
        if (left > 0L) {
            recheckInMs = left
            return false
        }
        return true
    }
}

/** The pet's clock: stands still while the shade covers it, so it goes on exactly where it was. */
class FreezableClock(private val source: () -> Long) {
    private var skippedMs = 0L
    private var frozenAtMs: Long? = null

    val isFrozen: Boolean get() = frozenAtMs != null

    fun now(): Long = (frozenAtMs ?: source()) - skippedMs

    fun freeze() {
        if (frozenAtMs == null) frozenAtMs = source()
    }

    fun resume() {
        val since = frozenAtMs ?: return
        skippedMs += source() - since
        frozenAtMs = null
    }
}
