package com.pixelpet.companion.triggers

import java.util.Locale

enum class ClipboardVisualSignal {
    COPY,
    PASTE
}

/**
 * Privacy-first pure-Kotlin detector for visual system cues in Accessibility events:
 * - Samsung SmartCapture / system screenshot overlay detection
 * - Music / media notification update detection (package-level ONLY, zero text read)
 * - Clock / alarm dismissal overlay detection
 * - Copy: only when the system shows a clipboard window of its own. Paste: a larger insertion after such a copy.
 *   NEVER calls ClipboardManager, NEVER reads button labels or text.
 */
object ClipboardActionDetector {

    private val MEDIA_PLAYER_EXACT = setOf(
        "com.spotify.music",
        "com.google.android.apps.youtube.music",
        "com.apple.android.music",
        "com.sec.android.app.music",
        "com.soundcloud.android",
        "deezer.android.app",
        "com.aspiro.tidal",
        "com.amazon.mp3",
        "org.videolan.vlc",
        "com.maxmpz.audioplayer",
        "au.com.shiftyjelly.pocketcasts",
        "com.audible.application",
        "com.google.android.apps.podcasts"
    )

    private val MEDIA_PLAYER_KEYWORDS = listOf(
        "spotify",
        "music",
        "audioplayer",
        "podcast",
        "soundcloud",
        "tidal",
        "deezer"
    )

    private val CLOCK_ALARM_PACKAGES = setOf(
        "com.sec.android.app.clockpackage",
        "com.google.android.deskclock",
        "com.android.deskclock",
        "com.oneplus.deskclock"
    )

    fun detectScreenshotWindow(packageName: String?, className: String?): Boolean {
        val pkg = packageName?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val cls = className?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (pkg == "com.pixelpet.companion" || pkg.endsWith(".settings")) return false
        if (pkg == "com.samsung.android.app.smartcapture") return true
        return cls.contains("screenshot") ||
            cls.contains("smartcapture") ||
            pkg.contains("smartcapture")
    }

    fun detectMediaNotificationPackage(packageName: String?): Boolean {
        val pkg = packageName?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (pkg.isBlank() || pkg == "com.pixelpet.companion") return false
        if (pkg in MEDIA_PLAYER_EXACT) return true
        return MEDIA_PLAYER_KEYWORDS.any { pkg.contains(it) }
    }

    fun detectClockAlarmPackage(packageName: String?): Boolean {
        val pkg = packageName?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (pkg.isBlank()) return false
        return pkg in CLOCK_ALARM_PACKAGES
    }

    fun detectClockAlarmAlertWindow(packageName: String?, className: String?): Boolean {
        if (!detectClockAlarmPackage(packageName)) return false
        val cls = className?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return cls.contains("alarm") || cls.contains("alert")
    }

    fun detectClipboardVisualEvent(
        isWindowEvent: Boolean,
        isTextChangedEvent: Boolean,
        packageName: String?,
        className: String?,
        addedCount: Int,
        removedCount: Int,
        isPassword: Boolean,
        hasCopiedPaper: Boolean
    ): ClipboardVisualSignal? {
        val pkg = packageName?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (pkg == "com.pixelpet.companion") return null
        val cls = className?.trim()?.lowercase(Locale.ROOT).orEmpty()

        if (isWindowEvent) {
            if (pkg.contains("clipboard") ||
                pkg.contains("smartclip") ||
                cls.contains("clipboard")
            ) {
                return ClipboardVisualSignal.COPY
            }
        }

        if (isTextChangedEvent && !isPassword && hasCopiedPaper) {
            if (addedCount >= 4 && addedCount > removedCount + 3) {
                return ClipboardVisualSignal.PASTE
            }
        }

        return null
    }
}
