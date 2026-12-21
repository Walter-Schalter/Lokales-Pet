package com.pixelpet.companion.engine

import com.pixelpet.companion.state.PetSettings
import kotlin.math.roundToInt

/** The five calibration values, in the order they appear in the app. */
enum class CalibrationLine {
    LEFT_ZONE_START,
    CAMERA_LEFT,
    CAMERA_RIGHT,
    CAMERA_BOTTOM,
    RIGHT_ZONE_END
}

/** Ways to change sides (roadmap point 3). PORTAL is the old outfit-portal look, test button only. */
enum class ZoneCrossingVariant(val label: String) {
    TUNNEL("Tunnel"),
    DOOR("Tür"),
    UNDER("Untendurch"),
    JUMP("Drübersprung"),
    PORTAL("Kamera-Portal")
}

/** All five calibration values in screen pixels (what the sliders show). */
data class CalibrationPx(
    val leftZoneStartPx: Int,
    val cameraLeftPx: Int,
    val cameraRightPx: Int,
    val cameraBottomPx: Int,
    val rightZoneEndPx: Int
) {
    fun valueOf(line: CalibrationLine): Int = when (line) {
        CalibrationLine.LEFT_ZONE_START -> leftZoneStartPx
        CalibrationLine.CAMERA_LEFT -> cameraLeftPx
        CalibrationLine.CAMERA_RIGHT -> cameraRightPx
        CalibrationLine.CAMERA_BOTTOM -> cameraBottomPx
        CalibrationLine.RIGHT_ZONE_END -> rightZoneEndPx
    }
}

/** Pixel range a slider may cover for [line] on a screen of the given size. */
data class CalibrationRange(val fromPx: Int, val toPx: Int)

/**
 * Pure helpers for the status-bar calibration (roadmap point 2).
 *
 * Zone edges are stored as fractions of the screen width (survive resolution switches), the camera
 * hole as dp overrides ([PetSettings.CAMERA_AUTO] = take the Android display cutout). The engine works
 * on [calibrate]d screen bounds, so every geometry query uses the user's camera values.
 */
object ZoneCalibration {
    /** How long the guide lines stay after the last change before fading. */
    const val LINES_HOLD_MS = 2_500L

    /** Guide lines only right after a real calibration change, and never while the display is off. */
    fun shouldShowLines(isDragging: Boolean, lastInteractionMs: Long, nowMs: Long, screenOn: Boolean): Boolean =
        screenOn && lastInteractionMs > 0L && (isDragging || nowMs - lastInteractionMs < LINES_HOLD_MS)


    /** Screen bounds with the user's camera overrides applied (portrait only; landscape stays raw). */
    fun calibrate(raw: PetScreenBounds, settings: PetSettings): PetScreenBounds {
        if (raw.isLandscape || !settings.hasCameraOverride()) return raw
        val d = raw.density
        val left = settings.cameraLeftDp.takeIf { it >= 0f }?.let { (it * d).roundToInt() } ?: raw.cameraCutoutLeftPx
        val right = settings.cameraRightDp.takeIf { it >= 0f }?.let { (it * d).roundToInt() } ?: raw.cameraCutoutRightPx
        val bottom = settings.cameraBottomDp.takeIf { it >= 0f }?.let { (it * d).roundToInt() } ?: raw.cameraCutoutBottomPx
        val validX = right > left && left > 0 && right < raw.widthPx
        if (!validX || bottom <= 0) return raw
        return raw.copy(
            cameraCutoutLeftPx = left,
            cameraCutoutRightPx = right,
            cameraCutoutBottomPx = bottom,
            hasCameraCutout = true
        )
    }

    /** Current values in px. Missing cutout → camera guessed in the screen centre below the status bar. */
    fun currentPx(raw: PetScreenBounds, settings: PetSettings): CalibrationPx {
        val s = calibrate(raw, settings)
        val w = s.widthPx
        val hasCam = s.hasCameraCutout && s.cameraCutoutRightPx > s.cameraCutoutLeftPx
        val fallbackHalf = (FALLBACK_CAMERA_DP * s.density / 2f).roundToInt()
        return CalibrationPx(
            leftZoneStartPx = (w * settings.leftZoneStartPercent).roundToInt(),
            cameraLeftPx = if (hasCam) s.cameraCutoutLeftPx else w / 2 - fallbackHalf,
            cameraRightPx = if (hasCam) s.cameraCutoutRightPx else w / 2 + fallbackHalf,
            cameraBottomPx = if (hasCam && s.cameraCutoutBottomPx > 0) {
                s.cameraCutoutBottomPx
            } else {
                s.safeTopPx.coerceAtLeast((FALLBACK_CAMERA_DP * s.density).roundToInt())
            },
            rightZoneEndPx = (w * settings.rightZoneEndPercent).roundToInt()
        )
    }

    fun range(line: CalibrationLine, raw: PetScreenBounds): CalibrationRange {
        val w = raw.widthPx
        return when (line) {
            CalibrationLine.LEFT_ZONE_START -> CalibrationRange(
                (w * PetSettings.MIN_LEFT_ZONE_START).roundToInt(),
                (w * PetSettings.MAX_LEFT_ZONE_START).roundToInt()
            )
            CalibrationLine.CAMERA_LEFT, CalibrationLine.CAMERA_RIGHT -> CalibrationRange(
                (w * CAMERA_MIN_FRACTION).roundToInt(),
                (w * CAMERA_MAX_FRACTION).roundToInt()
            )
            CalibrationLine.CAMERA_BOTTOM -> CalibrationRange(
                (CAMERA_BOTTOM_MIN_DP * raw.density).roundToInt(),
                (CAMERA_BOTTOM_MAX_DP * raw.density).roundToInt()
                    .coerceAtLeast(raw.safeTopPx + (8f * raw.density).roundToInt())
            )
            CalibrationLine.RIGHT_ZONE_END -> CalibrationRange(
                (w * PetSettings.MIN_RIGHT_ZONE_END).roundToInt(),
                (w * PetSettings.MAX_RIGHT_ZONE_END).roundToInt()
            )
        }
    }

    /**
     * Stores [px] for [line]. Camera edges keep at least [MIN_CAMERA_WIDTH_DP] apart; a camera edge set
     * by the user pins the other camera values too, so the hole never mixes user and cutout values.
     */
    fun withValue(
        settings: PetSettings,
        raw: PetScreenBounds,
        line: CalibrationLine,
        px: Int
    ): PetSettings {
        val r = range(line, raw)
        val v = px.coerceIn(r.fromPx, r.toPx)
        val w = raw.widthPx.toFloat().coerceAtLeast(1f)
        val d = raw.density.coerceAtLeast(0.1f)
        val cur = currentPx(raw, settings)
        val minCam = (MIN_CAMERA_WIDTH_DP * d).roundToInt()
        fun pinned(left: Int, right: Int, bottom: Int) = settings.copy(
            cameraLeftDp = left / d,
            cameraRightDp = right / d,
            cameraBottomDp = bottom / d
        )
        return when (line) {
            CalibrationLine.LEFT_ZONE_START -> settings.copy(
                leftZoneStartPercent = (v / w).coerceIn(PetSettings.MIN_LEFT_ZONE_START, PetSettings.MAX_LEFT_ZONE_START)
            )
            CalibrationLine.RIGHT_ZONE_END -> settings.copy(
                rightZoneEndPercent = (v / w).coerceIn(PetSettings.MIN_RIGHT_ZONE_END, PetSettings.MAX_RIGHT_ZONE_END)
            )
            CalibrationLine.CAMERA_LEFT ->
                pinned(v.coerceAtMost(cur.cameraRightPx - minCam), cur.cameraRightPx, cur.cameraBottomPx)
            CalibrationLine.CAMERA_RIGHT ->
                pinned(cur.cameraLeftPx, v.coerceAtLeast(cur.cameraLeftPx + minCam), cur.cameraBottomPx)
            CalibrationLine.CAMERA_BOTTOM ->
                pinned(cur.cameraLeftPx, cur.cameraRightPx, v)
        }
    }

    /** Back to the Android cutout for the camera, zone edges to their defaults. */
    fun reset(settings: PetSettings): PetSettings = settings.copy(
        leftZoneStartPercent = PetSettings.DEFAULT_LEFT_ZONE_START,
        rightZoneEndPercent = PetSettings.DEFAULT_RIGHT_ZONE_END,
        cameraLeftDp = PetSettings.CAMERA_AUTO,
        cameraRightDp = PetSettings.CAMERA_AUTO,
        cameraBottomDp = PetSettings.CAMERA_AUTO
    )

    /** Only the five calibration fields of [from] copied onto [into]. */
    fun copyCalibration(from: PetSettings, into: PetSettings): PetSettings = into.copy(
        leftZoneStartPercent = from.leftZoneStartPercent,
        rightZoneEndPercent = from.rightZoneEndPercent,
        cameraLeftDp = from.cameraLeftDp,
        cameraRightDp = from.cameraRightDp,
        cameraBottomDp = from.cameraBottomDp
    )

    fun sameCalibration(a: PetSettings, b: PetSettings): Boolean =
        a.leftZoneStartPercent == b.leftZoneStartPercent &&
            a.rightZoneEndPercent == b.rightZoneEndPercent &&
            a.cameraLeftDp == b.cameraLeftDp &&
            a.cameraRightDp == b.cameraRightDp &&
            a.cameraBottomDp == b.cameraBottomDp

    /** Camera hole when no cutout is reported (also its default width). */
    const val FALLBACK_CAMERA_DP = 24f
    const val MIN_CAMERA_WIDTH_DP = 4f
    const val CAMERA_MIN_FRACTION = 0.25f
    const val CAMERA_MAX_FRACTION = 0.75f
    const val CAMERA_BOTTOM_MIN_DP = 8f
    const val CAMERA_BOTTOM_MAX_DP = 64f
}

/** Positions of the colored preview lines in the status bar (x for vertical, y for the camera bottom). */
data class CalibrationGuides(
    val leftZoneStartX: Float,
    val cameraLeftX: Float,
    val cameraRightX: Float,
    val cameraBottomY: Float,
    val rightZoneEndX: Float,
    val hasCamera: Boolean
)
