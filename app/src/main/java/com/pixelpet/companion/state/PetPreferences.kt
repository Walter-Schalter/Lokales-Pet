package com.pixelpet.companion.state

import android.content.Context
import android.content.SharedPreferences
import com.pixelpet.companion.engine.CameraSide
import com.pixelpet.companion.engine.PetOutfit
import com.pixelpet.companion.engine.VisitorKind

/**
 * Controls average pauses between idle activities and subtle micro-motions.
 */
enum class ActivityLevel(val pauseScale: Float) {
    CALM(1.45f),
    NORMAL(1.0f),
    HYPERACTIVE(0.60f)
}

/** Idea 10: what the pet goes out on the balcony for, every 30 to 60 minutes. */
enum class BalconyBreak { SMOKE, COFFEE, OFF }

/**
 * Persistent user settings for the v0.6.0 companion.
 * Note: Opacity never drops automatically on scroll/typing; user controls base opacity here.
 * Touch interaction defaults strictly to OFF (FLAG_NOT_TOUCHABLE active).
 */
data class PetSettings(
    val sizeDp: Int = DEFAULT_SIZE_DP,
    val opacityPercent: Int = MAX_OPACITY_PERCENT,
    /** Right end of the lookout zone (fraction of screen width): where the status icons begin. */
    val rightZoneEndPercent: Float = DEFAULT_RIGHT_ZONE_END,
    /** Where the left "home" zone starts (fraction of screen width), i.e. right after the clock. */
    val leftZoneStartPercent: Float = DEFAULT_LEFT_ZONE_START,
    /** Camera hole calibration in dp; [CAMERA_AUTO] = use the Android display cutout. */
    val cameraLeftDp: Float = CAMERA_AUTO,
    val cameraRightDp: Float = CAMERA_AUTO,
    val cameraBottomDp: Float = CAMERA_AUTO,
    val cameraSide: CameraSide = CameraSide.RIGHT,
    val activityLevel: ActivityLevel = ActivityLevel.NORMAL,
    val touchInteractionEnabled: Boolean = false,
    val keyboardModeEnabled: Boolean = true,
    val musicHeadphonesEnabled: Boolean = true,
    val shakeReactionEnabled: Boolean = true,
    val nightModeEnabled: Boolean = true,
    val fullscreenAutoHideEnabled: Boolean = true,
    val portraitVideoPopcornEnabled: Boolean = true,
    val microAndRareEventsEnabled: Boolean = true,
    val homebaseTriggersEnabled: Boolean = true,
    /** Drink/stretch reminder after a long time of screen use (needs [homebaseTriggersEnabled]). */
    val hydrationReminderEnabled: Boolean = true,
    /** The status bar shows notifications as one small dot (Samsung: „Punkt“), not as app icons. */
    val notificationsAsDot: Boolean = false,
    /** Notice that another app records from the microphone (only whether, never the sound). */
    val micRecordingEnabled: Boolean = true,
    /** Dec. 2026: how visible furniture is while the pet does not use it (100 % while in use). */
    val furnitureOpacityPercent: Int = DEFAULT_FURNITURE_OPACITY_PERCENT,
    val balconyBreak: BalconyBreak = BalconyBreak.SMOKE,
    /** Learn daily habits (wake-up, first app, "Handy weg"); off = nothing new is recorded. */
    val routineLearningEnabled: Boolean = true,
    val liveWeatherEnabled: Boolean = false,
    val weatherCity: String = "",
    val weatherLat: Double? = null,
    val weatherLon: Double? = null,
    val weatherResolvedLabel: String = "",
    /** Wardrobe: null = automatic daily/seasonal rotation, otherwise the outfit the user picked. */
    val wardrobeOutfit: PetOutfit? = null,
    /** When a fixed outfit is chosen, holidays (Christmas, Halloween, ...) may still override it. */
    val wardrobeHolidayOverride: Boolean = true
) {
    fun hasCameraOverride(): Boolean = cameraLeftDp >= 0f || cameraRightDp >= 0f || cameraBottomDp >= 0f

    companion object {
        const val CAMERA_AUTO = -1f
        const val MIN_SIZE_DP = 24
        const val DEFAULT_SIZE_DP = 35
        const val MAX_SIZE_DP = 56
        const val MIN_OPACITY_PERCENT = 30
        const val MAX_OPACITY_PERCENT = 100
        const val DEFAULT_FURNITURE_OPACITY_PERCENT = 70
        const val MIN_FURNITURE_OPACITY_PERCENT = 0
        const val MIN_RIGHT_ZONE_END = 0.50f
        const val DEFAULT_RIGHT_ZONE_END = 0.72f
        const val MAX_RIGHT_ZONE_END = 0.95f
        const val MIN_LEFT_ZONE_START = 0.02f
        const val DEFAULT_LEFT_ZONE_START = 0.20f
        const val MAX_LEFT_ZONE_START = 0.45f
    }
}

data class CachedWeatherSnapshot(
    val fetchedAtEpochMs: Long,
    val weatherCode: Int,
    val windSpeedKmh: Float,
    /** Rounded coordinates the reading belongs to. */
    val place: String = ""
)

class PetPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Everything about when the phone is used; this file is excluded from backup and device transfer. */
    private val learned: SharedPreferences =
        context.applicationContext.getSharedPreferences(LEARNED_PREFS_NAME, Context.MODE_PRIVATE)

    init {
        moveLearnedOutOfBackup()
    }

    /** Until Dec. 2026 these values lay in the main file, which Android may back up. */
    private fun moveLearnedOutOfBackup() {
        val old = LEARNED_KEYS.filter { prefs.contains(it) }
        if (old.isEmpty()) return
        val all = prefs.all
        val target = learned.edit()
        old.filterNot { learned.contains(it) }.forEach { key ->
            when (val value = all[key]) {
                is String -> target.putString(key, value)
                is Long -> target.putLong(key, value)
            }
        }
        if (!target.commit()) return // try again next time instead of losing it
        prefs.edit().apply { old.forEach { remove(it) } }.apply()
    }

    fun loadSettings(): PetSettings {
        val sizeDp = prefs.getInt(KEY_SIZE_DP, PetSettings.DEFAULT_SIZE_DP)
            .coerceIn(PetSettings.MIN_SIZE_DP, PetSettings.MAX_SIZE_DP)
        val opacityPercent = prefs.getInt(KEY_OPACITY_PERCENT, PetSettings.MAX_OPACITY_PERCENT)
            .coerceIn(PetSettings.MIN_OPACITY_PERCENT, PetSettings.MAX_OPACITY_PERCENT)
        val rightZoneLimit = prefs.getFloat(KEY_RIGHT_ZONE_LIMIT, PetSettings.DEFAULT_RIGHT_ZONE_END)
            .coerceIn(PetSettings.MIN_RIGHT_ZONE_END, PetSettings.MAX_RIGHT_ZONE_END)
        val leftZoneStart = prefs.getFloat(KEY_LEFT_ZONE_START, PetSettings.DEFAULT_LEFT_ZONE_START)
            .coerceIn(PetSettings.MIN_LEFT_ZONE_START, PetSettings.MAX_LEFT_ZONE_START)
        val cameraSideName = prefs.getString(KEY_CAMERA_SIDE, CameraSide.RIGHT.name)
        val cameraSide = runCatching { CameraSide.valueOf(cameraSideName ?: CameraSide.RIGHT.name) }
            .getOrDefault(CameraSide.RIGHT)
        val activityLevelName = prefs.getString(KEY_ACTIVITY_LEVEL, ActivityLevel.NORMAL.name)
        val activityLevel = runCatching {
            ActivityLevel.valueOf(activityLevelName ?: ActivityLevel.NORMAL.name)
        }.getOrDefault(ActivityLevel.NORMAL)

        val hasLatLon = prefs.contains(KEY_WEATHER_LAT) && prefs.contains(KEY_WEATHER_LON)
        val lat = if (hasLatLon) Double.fromBits(prefs.getLong(KEY_WEATHER_LAT, 0L)) else null
        val lon = if (hasLatLon) Double.fromBits(prefs.getLong(KEY_WEATHER_LON, 0L)) else null

        return PetSettings(
            sizeDp = sizeDp,
            opacityPercent = opacityPercent,
            rightZoneEndPercent = rightZoneLimit,
            leftZoneStartPercent = leftZoneStart,
            cameraLeftDp = readCameraDp(KEY_CAMERA_LEFT_DP),
            cameraRightDp = readCameraDp(KEY_CAMERA_RIGHT_DP),
            cameraBottomDp = readCameraDp(KEY_CAMERA_BOTTOM_DP),
            cameraSide = cameraSide,
            activityLevel = activityLevel,
            touchInteractionEnabled = prefs.getBoolean(KEY_TOUCH_INTERACTION, false),
            keyboardModeEnabled = prefs.getBoolean(KEY_KEYBOARD_MODE, true),
            musicHeadphonesEnabled = prefs.getBoolean(KEY_MUSIC_HEADPHONES, true),
            shakeReactionEnabled = prefs.getBoolean(KEY_SHAKE_REACTION, true),
            nightModeEnabled = prefs.getBoolean(KEY_NIGHT_MODE, true),
            fullscreenAutoHideEnabled = prefs.getBoolean(KEY_FULLSCREEN_AUTO_HIDE, true),
            portraitVideoPopcornEnabled = prefs.getBoolean(KEY_PORTRAIT_POPCORN, true),
            microAndRareEventsEnabled = prefs.getBoolean(KEY_MICRO_AND_RARE_EVENTS, true),
            homebaseTriggersEnabled = prefs.getBoolean(KEY_HOMEBASE_TRIGGERS, true),
            hydrationReminderEnabled = prefs.getBoolean(KEY_HYDRATION_REMINDER, true),
            micRecordingEnabled = prefs.getBoolean(KEY_MIC_RECORDING, true),
            notificationsAsDot = prefs.getBoolean(KEY_NOTIFICATIONS_AS_DOT, false),
            furnitureOpacityPercent = prefs.getInt(KEY_FURNITURE_OPACITY, PetSettings.DEFAULT_FURNITURE_OPACITY_PERCENT)
                .coerceIn(PetSettings.MIN_FURNITURE_OPACITY_PERCENT, 100),
            balconyBreak = prefs.getString(KEY_BALCONY_BREAK, null)
                ?.let { name -> runCatching { BalconyBreak.valueOf(name) }.getOrNull() } ?: BalconyBreak.SMOKE,
            routineLearningEnabled = prefs.getBoolean(KEY_ROUTINE_LEARNING, true),
            liveWeatherEnabled = prefs.getBoolean(KEY_LIVE_WEATHER_ENABLED, false),
            weatherCity = prefs.getString(KEY_WEATHER_CITY, "").orEmpty(),
            weatherLat = lat,
            weatherLon = lon,
            weatherResolvedLabel = prefs.getString(KEY_WEATHER_RESOLVED_LABEL, "").orEmpty(),
            wardrobeOutfit = prefs.getString(KEY_WARDROBE_OUTFIT, "")
                ?.takeIf { it.isNotBlank() }
                ?.let { name -> runCatching { PetOutfit.valueOf(name) }.getOrNull() },
            wardrobeHolidayOverride = prefs.getBoolean(KEY_WARDROBE_HOLIDAY_OVERRIDE, true)
        )
    }

    private fun readCameraDp(key: String): Float =
        prefs.getFloat(key, PetSettings.CAMERA_AUTO).let { if (it.isNaN() || it < 0f) PetSettings.CAMERA_AUTO else it }

    fun saveSettings(settings: PetSettings) {
        val editor = prefs.edit()
            .putInt(
                KEY_SIZE_DP,
                settings.sizeDp.coerceIn(PetSettings.MIN_SIZE_DP, PetSettings.MAX_SIZE_DP)
            )
            .putInt(
                KEY_OPACITY_PERCENT,
                settings.opacityPercent.coerceIn(
                    PetSettings.MIN_OPACITY_PERCENT,
                    PetSettings.MAX_OPACITY_PERCENT
                )
            )
            .putFloat(
                KEY_RIGHT_ZONE_LIMIT,
                settings.rightZoneEndPercent.coerceIn(
                    PetSettings.MIN_RIGHT_ZONE_END,
                    PetSettings.MAX_RIGHT_ZONE_END
                )
            )
            .putFloat(
                KEY_LEFT_ZONE_START,
                settings.leftZoneStartPercent.coerceIn(
                    PetSettings.MIN_LEFT_ZONE_START,
                    PetSettings.MAX_LEFT_ZONE_START
                )
            )
            .putFloat(KEY_CAMERA_LEFT_DP, settings.cameraLeftDp.coerceAtLeast(PetSettings.CAMERA_AUTO))
            .putFloat(KEY_CAMERA_RIGHT_DP, settings.cameraRightDp.coerceAtLeast(PetSettings.CAMERA_AUTO))
            .putFloat(KEY_CAMERA_BOTTOM_DP, settings.cameraBottomDp.coerceAtLeast(PetSettings.CAMERA_AUTO))
            .putString(KEY_CAMERA_SIDE, settings.cameraSide.name)
            .putString(KEY_ACTIVITY_LEVEL, settings.activityLevel.name)
            .putBoolean(KEY_TOUCH_INTERACTION, settings.touchInteractionEnabled)
            .putBoolean(KEY_KEYBOARD_MODE, settings.keyboardModeEnabled)
            .putBoolean(KEY_MUSIC_HEADPHONES, settings.musicHeadphonesEnabled)
            .putBoolean(KEY_SHAKE_REACTION, settings.shakeReactionEnabled)
            .putBoolean(KEY_NIGHT_MODE, settings.nightModeEnabled)
            .putBoolean(KEY_FULLSCREEN_AUTO_HIDE, settings.fullscreenAutoHideEnabled)
            .putBoolean(KEY_PORTRAIT_POPCORN, settings.portraitVideoPopcornEnabled)
            .putBoolean(KEY_MICRO_AND_RARE_EVENTS, settings.microAndRareEventsEnabled)
            .putBoolean(KEY_HOMEBASE_TRIGGERS, settings.homebaseTriggersEnabled)
            .putBoolean(KEY_HYDRATION_REMINDER, settings.hydrationReminderEnabled)
            .putBoolean(KEY_MIC_RECORDING, settings.micRecordingEnabled)
            .putBoolean(KEY_NOTIFICATIONS_AS_DOT, settings.notificationsAsDot)
            .putInt(KEY_FURNITURE_OPACITY, settings.furnitureOpacityPercent)
            .putString(KEY_BALCONY_BREAK, settings.balconyBreak.name)
            .putBoolean(KEY_ROUTINE_LEARNING, settings.routineLearningEnabled)
            .putBoolean(KEY_LIVE_WEATHER_ENABLED, settings.liveWeatherEnabled)
            .putString(KEY_WEATHER_CITY, settings.weatherCity)
            .putString(KEY_WEATHER_RESOLVED_LABEL, settings.weatherResolvedLabel)
            .putString(KEY_WARDROBE_OUTFIT, settings.wardrobeOutfit?.name.orEmpty())
            .putBoolean(KEY_WARDROBE_HOLIDAY_OVERRIDE, settings.wardrobeHolidayOverride)

        if (settings.weatherLat != null && settings.weatherLon != null) {
            editor.putLong(KEY_WEATHER_LAT, settings.weatherLat.toBits())
            editor.putLong(KEY_WEATHER_LON, settings.weatherLon.toBits())
        } else {
            editor.remove(KEY_WEATHER_LAT)
            editor.remove(KEY_WEATHER_LON)
        }
        editor.apply()
    }

    fun isPetPaused(): Boolean = prefs.getBoolean(KEY_PAUSED, false)

    fun setPetPaused(paused: Boolean) {
        prefs.edit().putBoolean(KEY_PAUSED, paused).apply()
    }

    fun isOverlayDesiredActive(): Boolean = prefs.getBoolean(KEY_OVERLAY_DESIRED, false)

    fun setOverlayDesiredActive(active: Boolean) {
        prefs.edit().putBoolean(KEY_OVERLAY_DESIRED, active).apply()
    }

    // Weather cache persistence
    fun loadCachedWeather(): CachedWeatherSnapshot? {
        if (!prefs.contains(KEY_WEATHER_CACHE_EPOCH)) return null
        return CachedWeatherSnapshot(
            fetchedAtEpochMs = prefs.getLong(KEY_WEATHER_CACHE_EPOCH, 0L),
            weatherCode = prefs.getInt(KEY_WEATHER_CACHE_CODE, -1),
            windSpeedKmh = prefs.getFloat(KEY_WEATHER_CACHE_WIND, 0f),
            place = prefs.getString(KEY_WEATHER_CACHE_PLACE, "").orEmpty()
        )
    }

    /** Older versions only stored successful requests, hence the maximum. */
    fun getLastWeatherAttemptEpochMs(): Long =
        maxOf(prefs.getLong(KEY_WEATHER_LAST_ATTEMPT, 0L), prefs.getLong(KEY_WEATHER_CACHE_EPOCH, 0L))

    /** Written to disk right away; false = could not be stored. */
    fun setLastWeatherAttemptEpochMs(epochMs: Long): Boolean {
        val editor = prefs.edit().putLong(KEY_WEATHER_LAST_ATTEMPT, epochMs)
        if (prefs.getLong(KEY_WEATHER_CACHE_EPOCH, 0L) > epochMs) editor.putLong(KEY_WEATHER_CACHE_EPOCH, epochMs)
        return editor.commit()
    }

    fun saveCachedWeather(snapshot: CachedWeatherSnapshot) {
        prefs.edit()
            .putLong(KEY_WEATHER_CACHE_EPOCH, snapshot.fetchedAtEpochMs)
            .putInt(KEY_WEATHER_CACHE_CODE, snapshot.weatherCode)
            .putFloat(KEY_WEATHER_CACHE_WIND, snapshot.windSpeedKmh)
            .putString(KEY_WEATHER_CACHE_PLACE, snapshot.place)
            .apply()
    }

    // Own home (point 4): "lastCheckMs|inventory", see HomeKeeper
    fun getHomeInventoryRaw(): String? = prefs.getString(KEY_HOME_INVENTORY, null)

    fun setHomeInventoryRaw(raw: String) {
        prefs.edit().putString(KEY_HOME_INVENTORY, raw).apply()
    }

    // Low battery: already mentioned during this discharge? See LowBatteryNotice
    fun wasLowBatteryNoticed(): Boolean = prefs.getBoolean(KEY_LOW_BATTERY_NOTICED, false)

    fun setLowBatteryNoticed(noticed: Boolean) {
        prefs.edit().putBoolean(KEY_LOW_BATTERY_NOTICED, noticed).apply()
    }

    // Daily routine (point 5): only dates, minutes and package names, see DailyRoutine
    fun getRoutineLogRaw(): String? = learned.getString(KEY_ROUTINE_LOG, null)

    fun setRoutineLogRaw(raw: String) {
        learned.edit().putString(KEY_ROUTINE_LOG, raw).apply()
    }

    // Reunion persistence
    fun getLastScreenOffEpochMs(): Long = learned.getLong(KEY_LAST_SCREEN_OFF_EPOCH, 0L)

    fun setLastScreenOffEpochMs(epochMs: Long) {
        learned.edit().putLong(KEY_LAST_SCREEN_OFF_EPOCH, epochMs).apply()
    }

    fun getLastScreenOffDateIso(): String = learned.getString(KEY_LAST_SCREEN_OFF_DATE, "").orEmpty()

    fun setLastScreenOffDateIso(dateIso: String) {
        learned.edit().putString(KEY_LAST_SCREEN_OFF_DATE, dateIso).apply()
    }

    fun getLastMorningReunionDateIso(): String =
        learned.getString(KEY_LAST_MORNING_REUNION_DATE, "").orEmpty()

    fun setLastMorningReunionDateIso(dateIso: String) {
        learned.edit().putString(KEY_LAST_MORNING_REUNION_DATE, dateIso).apply()
    }

    // Daily Gift & Mini-Visitor persistence
    fun getLastGiftDateIso(): String = prefs.getString(KEY_LAST_GIFT_DATE, "").orEmpty()

    fun setLastGiftDateIso(dateIso: String) {
        prefs.edit().putString(KEY_LAST_GIFT_DATE, dateIso).apply()
    }

    fun getLastVisitorDateIso(): String = prefs.getString(KEY_LAST_VISITOR_DATE, "").orEmpty()

    fun setLastVisitorDateIso(dateIso: String) {
        prefs.edit().putString(KEY_LAST_VISITOR_DATE, dateIso).apply()
    }

    fun getLastVisitorKind(): VisitorKind? {
        val raw = prefs.getString(KEY_LAST_VISITOR_KIND, null) ?: return null
        return runCatching { VisitorKind.valueOf(raw) }.getOrNull()
    }

    fun setLastVisitorKind(kind: VisitorKind) {
        prefs.edit().putString(KEY_LAST_VISITOR_KIND, kind.name).apply()
    }

    fun getLastMorningSyncDateIso(): String =
        prefs.getString(KEY_LAST_MORNING_SYNC_DATE, "").orEmpty()

    fun setLastMorningSyncDateIso(dateIso: String) {
        prefs.edit().putString(KEY_LAST_MORNING_SYNC_DATE, dateIso).apply()
    }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        const val PREFS_NAME = "pixel_pet_prefs"
        /** Same name in res/xml/data_extraction_rules.xml and backup_rules.xml. */
        const val LEARNED_PREFS_NAME = "pixel_pet_learned"
        private const val KEY_SIZE_DP = "size_dp"
        private const val KEY_OPACITY_PERCENT = "opacity_percent"
        private const val KEY_RIGHT_ZONE_LIMIT = "right_zone_limit_percent"
        private const val KEY_CAMERA_SIDE = "camera_side"
        private const val KEY_BALCONY_BREAK = "balcony_break"
        private const val KEY_LEFT_ZONE_START = "left_zone_start_percent"
        private const val KEY_CAMERA_LEFT_DP = "camera_left_dp"
        private const val KEY_CAMERA_RIGHT_DP = "camera_right_dp"
        private const val KEY_CAMERA_BOTTOM_DP = "camera_bottom_dp"
        private const val KEY_ACTIVITY_LEVEL = "activity_level"
        private const val KEY_TOUCH_INTERACTION = "touch_interaction_enabled"
        private const val KEY_KEYBOARD_MODE = "keyboard_mode_enabled"
        private const val KEY_MUSIC_HEADPHONES = "music_headphones_enabled"
        private const val KEY_SHAKE_REACTION = "shake_reaction_enabled"
        private const val KEY_NIGHT_MODE = "night_mode_enabled"
        private const val KEY_FULLSCREEN_AUTO_HIDE = "fullscreen_auto_hide_enabled"
        private const val KEY_PORTRAIT_POPCORN = "portrait_video_popcorn_enabled"
        private const val KEY_MICRO_AND_RARE_EVENTS = "micro_and_rare_events_enabled"
        private const val KEY_HOMEBASE_TRIGGERS = "homebase_triggers_enabled"
        private const val KEY_NOTIFICATIONS_AS_DOT = "notifications_as_dot"
        private const val KEY_FURNITURE_OPACITY = "furniture_opacity_percent"
        private const val KEY_LIVE_WEATHER_ENABLED = "live_weather_enabled"
        private const val KEY_WEATHER_CITY = "weather_city"
        private const val KEY_WEATHER_LAT = "weather_lat_bits"
        private const val KEY_WEATHER_LON = "weather_lon_bits"
        private const val KEY_WEATHER_RESOLVED_LABEL = "weather_resolved_label"
        private const val KEY_WARDROBE_OUTFIT = "wardrobe_outfit"
        private const val KEY_WARDROBE_HOLIDAY_OVERRIDE = "wardrobe_holiday_override"
        private const val KEY_WEATHER_CACHE_EPOCH = "weather_cache_epoch"
        private const val KEY_WEATHER_CACHE_CODE = "weather_cache_code"
        private const val KEY_WEATHER_CACHE_WIND = "weather_cache_wind"
        private const val KEY_WEATHER_CACHE_PLACE = "weather_cache_place"
        private const val KEY_WEATHER_LAST_ATTEMPT = "weather_last_attempt_epoch"
        private const val KEY_MIC_RECORDING = "mic_recording_enabled"
        private const val KEY_LAST_SCREEN_OFF_EPOCH = "last_screen_off_epoch"
        private const val KEY_LAST_SCREEN_OFF_DATE = "last_screen_off_date"
        private const val KEY_LAST_MORNING_REUNION_DATE = "last_morning_reunion_date"
        private const val KEY_LAST_GIFT_DATE = "last_gift_date"
        private const val KEY_HOME_INVENTORY = "home_inventory"
        private const val KEY_HYDRATION_REMINDER = "hydration_reminder_enabled"
        private const val KEY_LOW_BATTERY_NOTICED = "low_battery_noticed"
        private const val KEY_ROUTINE_LOG = "routine_log"
        private const val KEY_ROUTINE_LEARNING = "routine_learning_enabled"
        private const val KEY_LAST_VISITOR_DATE = "last_visitor_date"
        private const val KEY_LAST_VISITOR_KIND = "last_visitor_kind"
        private const val KEY_LAST_MORNING_SYNC_DATE = "last_morning_sync_date"
        private const val KEY_PAUSED = "pet_paused"
        private const val KEY_OVERLAY_DESIRED = "overlay_desired_active"
        private val LEARNED_KEYS = listOf(
            KEY_ROUTINE_LOG,
            KEY_LAST_SCREEN_OFF_EPOCH,
            KEY_LAST_SCREEN_OFF_DATE,
            KEY_LAST_MORNING_REUNION_DATE
        )
    }
}
