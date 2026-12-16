package com.pixelpet.companion.state

import android.content.Context
import android.content.SharedPreferences
import com.pixelpet.companion.engine.CameraSide

/**
 * Controls average pauses between idle activities and subtle micro-motions.
 */
enum class ActivityLevel(val pauseScale: Float) {
    CALM(1.45f),
    NORMAL(1.0f),
    HYPERACTIVE(0.60f)
}

/**
 * Persistent user settings for the Phase 2/3/4 companion.
 * Note: Opacity never drops automatically on scroll/typing; user controls base opacity here.
 * Touch interaction defaults strictly to OFF (FLAG_NOT_TOUCHABLE active).
 */
data class PetSettings(
    val sizeDp: Int = DEFAULT_SIZE_DP,
    val opacityPercent: Int = MAX_OPACITY_PERCENT,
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
    val homebaseTriggersEnabled: Boolean = true
) {
    companion object {
        const val MIN_SIZE_DP = 24
        const val DEFAULT_SIZE_DP = 36
        const val MAX_SIZE_DP = 56
        const val MIN_OPACITY_PERCENT = 30
        const val MAX_OPACITY_PERCENT = 100
    }
}

class PetPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): PetSettings {
        val sizeDp = prefs.getInt(KEY_SIZE_DP, PetSettings.DEFAULT_SIZE_DP)
            .coerceIn(PetSettings.MIN_SIZE_DP, PetSettings.MAX_SIZE_DP)
        val opacityPercent = prefs.getInt(KEY_OPACITY_PERCENT, PetSettings.MAX_OPACITY_PERCENT)
            .coerceIn(PetSettings.MIN_OPACITY_PERCENT, PetSettings.MAX_OPACITY_PERCENT)
        val cameraSideName = prefs.getString(KEY_CAMERA_SIDE, CameraSide.RIGHT.name)
        val cameraSide = runCatching { CameraSide.valueOf(cameraSideName ?: CameraSide.RIGHT.name) }
            .getOrDefault(CameraSide.RIGHT)
        val activityLevelName = prefs.getString(KEY_ACTIVITY_LEVEL, ActivityLevel.NORMAL.name)
        val activityLevel = runCatching {
            ActivityLevel.valueOf(activityLevelName ?: ActivityLevel.NORMAL.name)
        }.getOrDefault(ActivityLevel.NORMAL)

        return PetSettings(
            sizeDp = sizeDp,
            opacityPercent = opacityPercent,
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
            homebaseTriggersEnabled = prefs.getBoolean(KEY_HOMEBASE_TRIGGERS, true)
        )
    }

    fun saveSettings(settings: PetSettings) {
        prefs.edit()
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
            .apply()
    }

    fun isPetPaused(): Boolean = prefs.getBoolean(KEY_PAUSED, false)

    fun setPetPaused(paused: Boolean) {
        prefs.edit().putBoolean(KEY_PAUSED, paused).apply()
    }

    fun isOverlayDesiredActive(): Boolean = prefs.getBoolean(KEY_OVERLAY_DESIRED, false)

    fun setOverlayDesiredActive(active: Boolean) {
        prefs.edit().putBoolean(KEY_OVERLAY_DESIRED, active).apply()
    }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        const val PREFS_NAME = "pixel_pet_prefs"
        private const val KEY_SIZE_DP = "size_dp"
        private const val KEY_OPACITY_PERCENT = "opacity_percent"
        private const val KEY_CAMERA_SIDE = "camera_side"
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
        private const val KEY_PAUSED = "pet_paused"
        private const val KEY_OVERLAY_DESIRED = "overlay_desired_active"
    }
}
