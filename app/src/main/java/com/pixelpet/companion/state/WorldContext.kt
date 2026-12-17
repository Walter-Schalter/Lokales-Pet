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
    PORTRAIT_VIDEO,
    NAVIGATION_MAPS,
    SYSTEM_SETTINGS,
    SHOPPING_BANKING,
    CALENDAR_CLOCK,
    FITNESS_GYM,
    CAMERA_APP,
    MESSENGER,
    GAMES,
    WORK_PRODUCTIVITY,
    PHOTOS_GALLERY,
    FOOD_DELIVERY
}

/**
 * Classifies foreground application package names for Reading, Social Video,
 * and everyday App-Context reactions (never accesses UI text).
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
        "musically",
        "youtube",
        "reels",
        "shorts",
        "twitch",
        "netflix",
        "insta"
    )

    private val MAPS_EXACT = setOf(
        "com.google.android.apps.maps",
        "com.waze",
        "net.osmand",
        "net.osmand.plus",
        "com.here.app.maps"
    )

    private val MAPS_KEYWORDS = listOf(
        "maps",
        "waze",
        "osmand",
        "navigation"
    )

    private val SETTINGS_EXACT = setOf(
        "com.android.settings",
        "com.samsung.android.settings"
    )

    private val SHOPPING_BANKING_EXACT = setOf(
        "com.amazon.mShop.android.shopping",
        "de.amazon.mShop.android.shopping",
        "com.paypal.android.p2pmobile",
        "de.c24.bank",
        "com.starfinanz.smob.android.sfinanzstatus",
        "com.ebay.mobile",
        "com.myklarnamobile",
        "com.google.android.apps.walletnfcrel"
    )

    private val SHOPPING_BANKING_KEYWORDS = listOf(
        "amazon",
        "paypal",
        "sparkasse",
        "bank",
        "shop",
        "ebay",
        "klarna",
        "wallet",
        "trade"
    )

    private val CALENDAR_CLOCK_EXACT = setOf(
        "com.google.android.calendar",
        "com.google.android.deskclock",
        "com.samsung.android.calendar",
        "com.sec.android.app.clockpackage"
    )

    private val CALENDAR_CLOCK_KEYWORDS = listOf(
        "calendar",
        "clock",
        "alarm",
        "timer"
    )

    private val FITNESS_EXACT = setOf(
        "com.yazio.android",
        "com.garmin.android.apps.connectmobile",
        "com.strava",
        "com.sec.android.app.shealth",
        "com.google.android.apps.fitness"
    )

    private val FITNESS_KEYWORDS = listOf(
        "yazio",
        "garmin",
        "strava",
        "fitness",
        "gym",
        "health",
        "tracker",
        "workout"
    )

    private val CAMERA_EXACT = setOf(
        "com.sec.android.app.camera",
        "com.android.camera",
        "com.android.camera2",
        "com.google.android.googlecamera",
        "net.sourceforge.opencamera",
        "com.oneplus.camera",
        "com.motorola.camera3",
        "com.huawei.camera"
    )

    fun classify(packageName: String?): AppCategory {
        if (packageName.isNullOrBlank()) return AppCategory.GENERAL
        val lower = packageName.trim().lowercase(Locale.ROOT)
        if (lower == "com.pixelpet.companion") return AppCategory.GENERAL

        if (lower in CAMERA_EXACT || lower.endsWith(".camera")) {
            return AppCategory.CAMERA_APP
        }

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

        if (lower in MAPS_EXACT || MAPS_KEYWORDS.any { lower.contains(it) }) {
            return AppCategory.NAVIGATION_MAPS
        }

        if (lower in SETTINGS_EXACT || lower.endsWith(".settings") || lower.contains(".settings.")) {
            return AppCategory.SYSTEM_SETTINGS
        }

        if (lower in SHOPPING_BANKING_EXACT ||
            SHOPPING_BANKING_KEYWORDS.any { lower.contains(it) }
        ) {
            return AppCategory.SHOPPING_BANKING
        }

        if (lower in CALENDAR_CLOCK_EXACT ||
            CALENDAR_CLOCK_KEYWORDS.any { lower.contains(it) }
        ) {
            return AppCategory.CALENDAR_CLOCK
        }

        if (lower in FITNESS_EXACT || FITNESS_KEYWORDS.any { lower.contains(it) }) {
            return AppCategory.FITNESS_GYM
        }

        if (lower in MESSENGER_EXACT || MESSENGER_KEYWORDS.any { lower.contains(it) }) {
            return AppCategory.MESSENGER
        }

        // Newer categories are checked last so they never change an existing classification.
        if (lower in GAMES_EXACT || GAMES_KEYWORDS.any { lower.contains(it) }) {
            return AppCategory.GAMES
        }

        if (lower in WORK_EXACT || WORK_KEYWORDS.any { lower.contains(it) }) {
            return AppCategory.WORK_PRODUCTIVITY
        }

        if (lower in GALLERY_EXACT || GALLERY_KEYWORDS.any { lower.contains(it) }) {
            return AppCategory.PHOTOS_GALLERY
        }

        if (lower in FOOD_EXACT || FOOD_KEYWORDS.any { lower.contains(it) }) {
            return AppCategory.FOOD_DELIVERY
        }

        return AppCategory.GENERAL
    }

    private val MESSENGER_EXACT = setOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "org.telegram.messenger",
        "org.telegram.messenger.web",
        "org.telegram.plus",
        "org.thoughtcrime.securesms",
        "com.discord",
        "ch.threema.app",
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.facebook.orca",
        "com.viber.voip",
        "jp.naver.line.android"
    )

    private val MESSENGER_KEYWORDS = listOf(
        "whatsapp",
        "telegram",
        "signal",
        "threema",
        "discord",
        "messenger"
    )

    // Exact sets hold lower-case names: classify() lower-cases before comparing.
    private val GAMES_EXACT = setOf(
        "com.supercell.clashofclans",
        "com.supercell.clashroyale",
        "com.supercell.brawlstars",
        "com.king.candycrushsaga",
        "com.mojang.minecraftpe",
        "com.roblox.client",
        "com.innersloth.spacemafia",
        "com.nianticlabs.pokemongo",
        "com.kiloo.subwaysurf",
        "com.mihoyo.genshinimpact",
        "com.chess",
        "com.valvesoftware.android.steam.community"
    )

    private val GAMES_KEYWORDS = listOf(
        "game",
        "supercell",
        "roblox",
        "minecraft",
        "puzzle",
        "solitaire",
        "sudoku"
    )

    private val WORK_EXACT = setOf(
        "com.google.android.gm",
        "com.google.android.apps.docs",
        "com.google.android.apps.docs.editors.docs",
        "com.google.android.apps.docs.editors.sheets",
        "com.google.android.apps.docs.editors.slides",
        "com.google.android.keep",
        "com.microsoft.office.outlook",
        "com.microsoft.office.officehubrow",
        "com.microsoft.office.word",
        "com.microsoft.office.excel",
        "com.microsoft.office.powerpoint",
        "com.microsoft.teams",
        "com.microsoft.todos",
        "com.slack",
        "com.notion.id",
        "md.obsidian",
        "com.todoist",
        "ch.protonmail.android",
        "com.samsung.android.email.provider",
        "com.samsung.android.app.notes"
    )

    private val WORK_KEYWORDS = listOf(
        "mail",
        "office",
        "outlook",
        "slack",
        "teams",
        "notes",
        "todo"
    )

    private val GALLERY_EXACT = setOf(
        "com.google.android.apps.photos",
        "com.sec.android.gallery3d",
        "com.android.gallery3d",
        "com.miui.gallery",
        "com.oneplus.gallery",
        "com.coloros.gallery3d",
        "com.adobe.lrmobile",
        "com.adobe.psmobile",
        "com.niksoftware.snapseed",
        "com.vsco.cam"
    )

    private val GALLERY_KEYWORDS = listOf(
        "gallery",
        "photo"
    )

    private val FOOD_EXACT = setOf(
        "com.ubercab.eats",
        "com.wolt.android",
        "com.dd.doordash",
        "com.deliveroo.orderapp"
    )

    private val FOOD_KEYWORDS = listOf(
        "lieferando",
        "takeaway",
        "wolt",
        "doordash",
        "deliveroo",
        "foodpanda",
        "food",
        "pizza"
    )

    fun isReaderOrBrowser(packageName: String?): Boolean =
        classify(packageName) == AppCategory.BROWSER_OR_READER

    fun isPortraitVideoApp(packageName: String?): Boolean =
        classify(packageName) == AppCategory.PORTRAIT_VIDEO
}
