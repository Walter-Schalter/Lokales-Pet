package com.pixelpet.companion.state

import kotlin.math.abs

/**
 * Pure Kotlin screen-space bounds of an active soft keyboard (IME) window.
 */
data class KeyboardBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int
        get() = (right - left).coerceAtLeast(0)

    val height: Int
        get() = (bottom - top).coerceAtLeast(0)

    fun isSimilarTo(other: KeyboardBounds?, tolerancePx: Int = 12): Boolean {
        if (other == null) return false
        return abs(left - other.left) <= tolerancePx &&
            abs(top - other.top) <= tolerancePx &&
            abs(right - other.right) <= tolerancePx &&
            abs(bottom - other.bottom) <= tolerancePx
    }
}

enum class AppCategory {
    GENERAL,
    BROWSER_OR_READER,
    PORTRAIT_VIDEO,
    FULLSCREEN_VIDEO_OR_GAME,
}

/**
 * Lightweight, privacy-preserving foreground app category classifier using only package names.
 */
object AppCategoryClassifier {

    private val BROWSER_OR_READER_PACKAGES: Set<String> = setOf(
        "com.android.chrome",
        "com.chrome.beta",
        "com.chrome.dev",
        "com.chrome.canary",
        "org.mozilla.firefox",
        "org.mozilla.firefox_beta",
        "org.mozilla.fenix",
        "com.sec.android.app.sbrowser",
        "com.sec.android.app.sbrowser.beta",
        "com.brave.browser",
        "com.microsoft.emmx",
        "com.opera.browser",
        "com.opera.mini.native",
        "com.duckduckgo.mobile.android",
        "com.vivaldi.browser",
        "com.kiwibrowser.browser",
        "com.amazon.kindle",
        "com.google.android.apps.books",
        "com.ideashower.readitlater.pro",
        "com.flyersoft.moonreader",
        "com.flyersoft.moonreaderp",
        "org.readera",
        "org.koreader.launcher",
        "org.wikipedia",
        "com.medium.reader",
        "md.obsidian",
        "com.instapaper.android",
        "io.readwise.read",
    )

    private val PORTRAIT_VIDEO_PACKAGES: Set<String> = setOf(
        "com.google.android.youtube",
        "app.revanced.android.youtube",
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.instagram.android",
        "tv.twitch.android.app",
        "com.snapchat.android",
    )

    private val FULLSCREEN_VIDEO_OR_GAME_PACKAGES: Set<String> = setOf(
        "com.netflix.mediaclient",
        "com.disney.disneyplus",
        "com.amazon.avod.thirdpartyclient",
        "com.wbd.stream",
        "com.hbo.hbonow",
        "com.cbs.app",
        "com.apple.atve.androidtv.appletv",
        "com.apple.atve.sony.appletv",
        "com.crunchyroll.crunchyroid",
        "com.plexapp.android",
        "org.videolan.vlc",
        "com.mxtech.videoplayer.ad",
        "com.mxtech.videoplayer.pro",
        "org.jellyfin.mobile",
        "org.xbmc.kodi",
    )

    private val GAME_PACKAGE_PREFIXES: List<String> = listOf(
        "com.supercell.",
        "com.miHoYo.",
        "com.HoYoverse.",
        "com.riotgames.",
        "com.mojang.",
        "com.ea.",
        "com.activision.",
        "com.tencent.",
        "com.garena.",
        "com.nianticlabs.",
        "com.epicgames.",
        "com.roblox.",
    )

    fun classify(packageName: String?): AppCategory {
        if (packageName.isNullOrBlank()) return AppCategory.GENERAL
        val normalized = packageName.trim()
        if (normalized in FULLSCREEN_VIDEO_OR_GAME_PACKAGES) {
            return AppCategory.FULLSCREEN_VIDEO_OR_GAME
        }
        if (GAME_PACKAGE_PREFIXES.any { prefix -> normalized.startsWith(prefix, ignoreCase = true) }) {
            return AppCategory.FULLSCREEN_VIDEO_OR_GAME
        }
        if (normalized in PORTRAIT_VIDEO_PACKAGES) {
            return AppCategory.PORTRAIT_VIDEO
        }
        if (normalized in BROWSER_OR_READER_PACKAGES) {
            return AppCategory.BROWSER_OR_READER
        }
        return AppCategory.GENERAL
    }
}
