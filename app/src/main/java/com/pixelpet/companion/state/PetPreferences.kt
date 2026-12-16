package com.pixelpet.companion.state

import android.content.Context

enum class PetParkMode {
    ALTERNATING,
    CAMERA_ONLY,
    SIDE_ONLY,
}

enum class ActivityLevel {
    CALM,
    NORMAL,
    HYPERACTIVE,
}

data class PetSettings(
    val sizeDp: Int = PetPreferences.DEFAULT_SIZE_DP,
    val opacityPercent: Int = PetPreferences.DEFAULT_OPACITY_PERCENT,
    val autoGhostEnabled: Boolean = PetPreferences.DEFAULT_AUTO_GHOST,
    val parkMode: PetParkMode = PetPreferences.DEFAULT_PARK_MODE,
    val activityLevel: ActivityLevel = PetPreferences.DEFAULT_ACTIVITY_LEVEL,
    val touchInteractionEnabled: Boolean = PetPreferences.DEFAULT_TOUCH_INTERACTION,
    val freeRoamEnabled: Boolean = PetPreferences.DEFAULT_FREE_ROAM,
    val keyboardModeEnabled: Boolean = PetPreferences.DEFAULT_KEYBOARD_MODE,
    val musicHeadphonesEnabled: Boolean = PetPreferences.DEFAULT_MUSIC_HEADPHONES,
    val shakeReactionEnabled: Boolean = PetPreferences.DEFAULT_SHAKE_REACTION,
    val nightModeEnabled: Boolean = PetPreferences.DEFAULT_NIGHT_MODE,
    val fullscreenAutoHideEnabled: Boolean = PetPreferences.DEFAULT_FULLSCREEN_AUTO_HIDE,
    val microAndRareEventsEnabled: Boolean = PetPreferences.DEFAULT_MICRO_AND_RARE_EVENTS,
) {
    val clampedSizeDp: Int
        get() = sizeDp.coerceIn(PetPreferences.MIN_SIZE_DP, PetPreferences.MAX_SIZE_DP)

    val clampedOpacityPercent: Int
        get() = opacityPercent.coerceIn(PetPreferences.MIN_OPACITY_PERCENT, PetPreferences.MAX_OPACITY_PERCENT)

    val baseAlpha: Float
        get() = clampedOpacityPercent / 100f

    fun normalized(): PetSettings {
        return copy(
            sizeDp = clampedSizeDp,
            opacityPercent = clampedOpacityPercent,
        )
    }
}

/**
 * SharedPreferences storage for live-editable Micro-Companion display, parking,
 * touch click-through, and Phase 2 behavior toggles.
 */
object PetPreferences {
    const val MIN_SIZE_DP = 24
    const val MAX_SIZE_DP = 56
    const val DEFAULT_SIZE_DP = 30

    const val MIN_OPACITY_PERCENT = 30
    const val MAX_OPACITY_PERCENT = 100
    const val DEFAULT_OPACITY_PERCENT = 100

    const val DEFAULT_AUTO_GHOST = true
    const val AUTO_GHOST_ALPHA = 0.45f
    const val AUTO_GHOST_RESTORE_DELAY_MS = 2_000L
    val DEFAULT_PARK_MODE = PetParkMode.ALTERNATING

    val DEFAULT_ACTIVITY_LEVEL = ActivityLevel.NORMAL
    const val DEFAULT_TOUCH_INTERACTION = false
    const val DEFAULT_FREE_ROAM = true
    const val DEFAULT_KEYBOARD_MODE = true
    const val DEFAULT_MUSIC_HEADPHONES = true
    const val DEFAULT_SHAKE_REACTION = true
    const val DEFAULT_NIGHT_MODE = true
    const val DEFAULT_FULLSCREEN_AUTO_HIDE = true
    const val DEFAULT_MICRO_AND_RARE_EVENTS = true

    private const val PREFS_NAME = "pixel_pet_prefs"
    private const val KEY_SIZE_DP = "pet_size_dp"
    private const val KEY_OPACITY_PERCENT = "pet_opacity_percent"
    private const val KEY_AUTO_GHOST = "auto_ghost_enabled"
    private const val KEY_PARK_MODE = "pet_park_mode"
    private const val KEY_ACTIVITY_LEVEL = "pet_activity_level"
    private const val KEY_TOUCH_INTERACTION = "touch_interaction_enabled"
    private const val KEY_FREE_ROAM = "free_roam_enabled"
    private const val KEY_KEYBOARD_MODE = "keyboard_mode_enabled"
    private const val KEY_MUSIC_HEADPHONES = "music_headphones_enabled"
    private const val KEY_SHAKE_REACTION = "shake_reaction_enabled"
    private const val KEY_NIGHT_MODE = "night_mode_enabled"
    private const val KEY_FULLSCREEN_AUTO_HIDE = "fullscreen_auto_hide_enabled"
    private const val KEY_MICRO_AND_RARE_EVENTS = "micro_and_rare_events_enabled"

    fun load(context: Context): PetSettings {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val parkModeName = prefs.getString(KEY_PARK_MODE, DEFAULT_PARK_MODE.name)
        val parkMode = PetParkMode.entries.firstOrNull { it.name == parkModeName } ?: DEFAULT_PARK_MODE

        val activityLevelName = prefs.getString(KEY_ACTIVITY_LEVEL, DEFAULT_ACTIVITY_LEVEL.name)
        val activityLevel = ActivityLevel.entries.firstOrNull { it.name == activityLevelName }
            ?: DEFAULT_ACTIVITY_LEVEL

        return PetSettings(
            sizeDp = prefs.getInt(KEY_SIZE_DP, DEFAULT_SIZE_DP),
            opacityPercent = prefs.getInt(KEY_OPACITY_PERCENT, DEFAULT_OPACITY_PERCENT),
            autoGhostEnabled = prefs.getBoolean(KEY_AUTO_GHOST, DEFAULT_AUTO_GHOST),
            parkMode = parkMode,
            activityLevel = activityLevel,
            touchInteractionEnabled = prefs.getBoolean(KEY_TOUCH_INTERACTION, DEFAULT_TOUCH_INTERACTION),
            freeRoamEnabled = prefs.getBoolean(KEY_FREE_ROAM, DEFAULT_FREE_ROAM),
            keyboardModeEnabled = prefs.getBoolean(KEY_KEYBOARD_MODE, DEFAULT_KEYBOARD_MODE),
            musicHeadphonesEnabled = prefs.getBoolean(KEY_MUSIC_HEADPHONES, DEFAULT_MUSIC_HEADPHONES),
            shakeReactionEnabled = prefs.getBoolean(KEY_SHAKE_REACTION, DEFAULT_SHAKE_REACTION),
            nightModeEnabled = prefs.getBoolean(KEY_NIGHT_MODE, DEFAULT_NIGHT_MODE),
            fullscreenAutoHideEnabled = prefs.getBoolean(KEY_FULLSCREEN_AUTO_HIDE, DEFAULT_FULLSCREEN_AUTO_HIDE),
            microAndRareEventsEnabled = prefs.getBoolean(
                KEY_MICRO_AND_RARE_EVENTS,
                DEFAULT_MICRO_AND_RARE_EVENTS,
            ),
        ).normalized()
    }

    fun save(context: Context, settings: PetSettings) {
        val normalized = settings.normalized()
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_SIZE_DP, normalized.sizeDp)
            .putInt(KEY_OPACITY_PERCENT, normalized.opacityPercent)
            .putBoolean(KEY_AUTO_GHOST, normalized.autoGhostEnabled)
            .putString(KEY_PARK_MODE, normalized.parkMode.name)
            .putString(KEY_ACTIVITY_LEVEL, normalized.activityLevel.name)
            .putBoolean(KEY_TOUCH_INTERACTION, normalized.touchInteractionEnabled)
            .putBoolean(KEY_FREE_ROAM, normalized.freeRoamEnabled)
            .putBoolean(KEY_KEYBOARD_MODE, normalized.keyboardModeEnabled)
            .putBoolean(KEY_MUSIC_HEADPHONES, normalized.musicHeadphonesEnabled)
            .putBoolean(KEY_SHAKE_REACTION, normalized.shakeReactionEnabled)
            .putBoolean(KEY_NIGHT_MODE, normalized.nightModeEnabled)
            .putBoolean(KEY_FULLSCREEN_AUTO_HIDE, normalized.fullscreenAutoHideEnabled)
            .putBoolean(KEY_MICRO_AND_RARE_EVENTS, normalized.microAndRareEventsEnabled)
            .apply()
    }
}
