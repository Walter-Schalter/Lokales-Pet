package com.pixelpet.companion.state

import android.content.Context

enum class PetParkMode {
    ALTERNATING,
    CAMERA_ONLY,
    SIDE_ONLY,
}

data class PetSettings(
    val sizeDp: Int = PetPreferences.DEFAULT_SIZE_DP,
    val opacityPercent: Int = PetPreferences.DEFAULT_OPACITY_PERCENT,
    val autoGhostEnabled: Boolean = PetPreferences.DEFAULT_AUTO_GHOST,
    val parkMode: PetParkMode = PetPreferences.DEFAULT_PARK_MODE,
) {
    val clampedSizeDp: Int
        get() = sizeDp.coerceIn(PetPreferences.MIN_SIZE_DP, PetPreferences.MAX_SIZE_DP)

    val clampedOpacityPercent: Int
        get() = opacityPercent.coerceIn(PetPreferences.MIN_OPACITY_PERCENT, PetPreferences.MAX_OPACITY_PERCENT)

    val baseAlpha: Float
        get() = clampedOpacityPercent / 100f
}

/**
 * SharedPreferences storage for live-editable Micro-Companion display, parking & Auto-Ghost settings.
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

    private const val PREFS_NAME = "pixel_pet_prefs"
    private const val KEY_SIZE_DP = "pet_size_dp"
    private const val KEY_OPACITY_PERCENT = "pet_opacity_percent"
    private const val KEY_AUTO_GHOST = "auto_ghost_enabled"
    private const val KEY_PARK_MODE = "pet_park_mode"

    fun load(context: Context): PetSettings {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val parkModeName = prefs.getString(KEY_PARK_MODE, DEFAULT_PARK_MODE.name)
        val parkMode = PetParkMode.entries.firstOrNull { it.name == parkModeName } ?: DEFAULT_PARK_MODE
        val raw = PetSettings(
            sizeDp = prefs.getInt(KEY_SIZE_DP, DEFAULT_SIZE_DP),
            opacityPercent = prefs.getInt(KEY_OPACITY_PERCENT, DEFAULT_OPACITY_PERCENT),
            autoGhostEnabled = prefs.getBoolean(KEY_AUTO_GHOST, DEFAULT_AUTO_GHOST),
            parkMode = parkMode,
        )
        return PetSettings(
            sizeDp = raw.clampedSizeDp,
            opacityPercent = raw.clampedOpacityPercent,
            autoGhostEnabled = raw.autoGhostEnabled,
            parkMode = raw.parkMode,
        )
    }

    fun save(context: Context, settings: PetSettings) {
        val clamped = PetSettings(
            sizeDp = settings.clampedSizeDp,
            opacityPercent = settings.clampedOpacityPercent,
            autoGhostEnabled = settings.autoGhostEnabled,
            parkMode = settings.parkMode,
        )
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_SIZE_DP, clamped.sizeDp)
            .putInt(KEY_OPACITY_PERCENT, clamped.opacityPercent)
            .putBoolean(KEY_AUTO_GHOST, clamped.autoGhostEnabled)
            .putString(KEY_PARK_MODE, clamped.parkMode.name)
            .apply()
    }
}
