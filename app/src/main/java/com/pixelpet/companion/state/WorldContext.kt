package com.pixelpet.companion.state

import java.util.Locale

data class KeyboardBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val isVisible: Boolean get() = bottom > top && right > left
}

enum class AppCategory {
    GENERAL,
    BROWSER_OR_READER,
    PORTRAIT_VIDEO
}

/**
 * Classifies foreground application package names for Reading Mode & Portrait Video Popcorn Mode.
 */
object AppCategoryClassifier {

    private val READER_AND_BROWSER_EXACT = setOf(
        "app.mihon",
        "eu.kanade.tachiyomi",
        "eu.kanade.tachiyomi.sy",
        "eu.kanade.tachiyomi.j2k",
        "eu.kanade.tachiyomi.az",
        "com.rajarsheechatterjee.lnreader",
        "com.android.chrome",
        "com.chrome.beta",
        "com.chrome.dev",
        "com.sec.android.app.sbrowser",
        "org.mozilla.firefox",
        "org.mozilla.fenix",
        "com.brave.browser",
        "com.reddit.frontpage",
        "com.opera.browser",
        "com.microsoft.emmx",
        "org.cromite.cromite",
        "app.vanadium.browser",
        "com.duckduckgo.mobile.android",
        "com.amazon.kindle",
        "com.faultexception.reader",
        "org.koreader.launcher",
        "com.flyersoft.moonreader",
        "com.pocket.android",
        "com.instapaper.android",
        "io.github.gedoor.legado",
        "org.readera",
        "com.google.android.apps.books"
    )

    private val READER_AND_BROWSER_KEYWORDS = listOf(
        "browser",
        "reader",
        "mihon",
        "tachiyomi",
        "lnreader",
        "kindle",
        "ebook",
        "manga",
        "novel",
        "webtoon",
        "comic",
        "reddit"
    )

    private val PORTRAIT_VIDEO_EXACT = setOf(
        "com.google.android.youtube",
        "app.revanced.android.youtube",
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.instagram.android",
        "org.schabi.newpipe",
        "app.libre.tube",
        "tv.twitch.android.app",
        "com.netflix.mediaclient",
        "com.vimeo.android.videoapp"
    )

    private val PORTRAIT_VIDEO_KEYWORDS = listOf(
        "tiktok",
        "youtube",
        "reels",
        "shorts",
        "twitch",
        "netflix"
    )

    fun classify(packageName: String?): AppCategory {
        if (packageName.isNullOrBlank()) return AppCategory.GENERAL
        val lower = packageName.trim().lowercase(Locale.ROOT)
        if (lower == "com.pixelpet.companion") return AppCategory.GENERAL

        if (lower in READER_AND_BROWSER_EXACT ||
            READER_AND_BROWSER_KEYWORDS.any { lower.contains(it) }
        ) {
            return AppCategory.BROWSER_OR_READER
        }

        if (lower in PORTRAIT_VIDEO_EXACT ||
            PORTRAIT_VIDEO_KEYWORDS.any { lower.contains(it) }
        ) {
            return AppCategory.PORTRAIT_VIDEO
        }

        return AppCategory.GENERAL
    }

    fun isReaderOrBrowser(packageName: String?): Boolean =
        classify(packageName) == AppCategory.BROWSER_OR_READER

    fun isPortraitVideoApp(packageName: String?): Boolean =
        classify(packageName) == AppCategory.PORTRAIT_VIDEO
}
