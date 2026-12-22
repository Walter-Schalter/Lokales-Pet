package com.pixelpet.companion.engine

import com.pixelpet.companion.state.PetSettings

/**
 * Pixel geometry of the status-bar strip the pet lives in.
 *
 * Two zones beside the camera cutout (S25 Ultra: camera centered, status icons right):
 * - [PetZone.HOME]: left of the camera, from [PetSettings.leftZoneStartPercent] (after the clock) up
 *   to the left cutout edge. Notification icons grow into it from the left, so its start is pushed
 *   right by [notificationIconCount] icon slots.
 * - [PetZone.LOOKOUT]: right of the camera up to [PetSettings.rightZoneEndPercent] (status icons).
 *
 * The screen passed in is already calibrated ([ZoneCalibration.calibrate]): camera values may be the user's.
 *
 * All "zone" queries without an explicit zone answer for the zone the pet is in right now
 * ([effectiveZone]), so existing behaviors work unchanged on either side. Without a usable home
 * zone (no cutout, camera too far left) everything falls back to LOOKOUT.
 *
 * Reads the current screen, pet size, settings, zone and icon count through providers so it can
 * never fall out of sync with [PetEngine], which owns those values.
 */
class ZoneGeometry(
    private val screen: () -> PetScreenBounds,
    private val petSizePx: () -> Int,
    private val settings: () -> PetSettings,
    private val activeZone: () -> PetZone = { PetZone.LOOKOUT },
    private val notificationIconCount: () -> Int = { 0 }
) {

    fun minVisibleX(): Float {
        val s = screen()
        val marginPx = 4f * s.density
        return maxOf(marginPx, s.safeLeftPx.toFloat()).coerceAtMost(maxVisibleX())
    }

    fun maxVisibleX(): Float {
        val s = screen()
        val size = petSizePx()
        val marginPx = 4f * s.density
        val raw = minOf(
            s.widthPx - size - marginPx,
            s.widthPx - s.safeRightPx - size.toFloat()
        )
        return raw.coerceAtLeast(marginPx)
    }

    // ------------------------------------------------------------------ zone selection

    /** True when there is a real camera cutout with at least one pet width of room left of it. */
    fun hasHomeZone(): Boolean {
        val s = screen()
        if (!s.hasCameraCutout || s.cameraCutoutLeftPx <= 0 || s.isLandscape) return false
        return (homeZoneMaxX() - homeZoneBaseMinX()) >= petSizePx().toFloat()
    }

    fun effectiveZone(): PetZone =
        if (activeZone() == PetZone.HOME && hasHomeZone()) PetZone.HOME else PetZone.LOOKOUT

    /** Camera lies to the right of the pet (pet is at home). */
    fun cameraOnRight(zone: PetZone = effectiveZone()): Boolean =
        zone == PetZone.HOME && hasHomeZone()

    fun towardCameraDirection(zone: PetZone = effectiveZone()): PetDirection =
        if (cameraOnRight(zone)) PetDirection.RIGHT else PetDirection.LEFT

    fun awayFromCameraDirection(zone: PetZone = effectiveZone()): PetDirection =
        if (cameraOnRight(zone)) PetDirection.LEFT else PetDirection.RIGHT

    // ------------------------------------------------------------------ home (left of camera)

    /** Left edge of the home zone ignoring notification icons (right after the clock). */
    fun homeZoneBaseMinX(): Float {
        val start = settings().leftZoneStartPercent.coerceIn(
            PetSettings.MIN_LEFT_ZONE_START,
            PetSettings.MAX_LEFT_ZONE_START
        )
        return (screen().widthPx * start).coerceAtLeast(minVisibleX())
    }

    /** Left edge of the walkable home area, pushed right by the estimated notification icons. */
    fun homeZoneMinX(): Float {
        val s = screen()
        return (homeZoneBaseMinX() + notificationsWidthPx()).coerceAtMost(homeZoneMaxX())
    }

    /** Right edge for the pet's left x at home: the pet never overlaps the camera hole. */
    fun homeZoneMaxX(): Float {
        val s = screen()
        val raw = s.cameraCutoutLeftPx - CAMERA_GAP_DP * s.density - petSizePx()
        return raw.coerceIn(minVisibleX(), maxVisibleX())
    }

    /** Notification icons leave less than a third of a pet width: time to dodge to the lookout. */
    fun isHomeCrowded(): Boolean {
        if (!hasHomeZone()) return false
        if (settings().notificationsAsDot) return false
        val free = homeZoneMaxX() - (homeZoneBaseMinX() + notificationsWidthPx())
        return free < petSizePx() * 0.34f
    }

    /**
     * Width the notifications take at the left of the home: one icon slot per app, or a single small dot
     * when the status bar shows notifications as a dot ([PetSettings.notificationsAsDot]).
     */
    fun notificationsWidthPx(): Float {
        val icons = notificationIconCount().coerceIn(0, MAX_COUNTED_ICONS)
        if (icons == 0) return 0f
        val dp = if (settings().notificationsAsDot) NOTIFICATION_DOT_DP else icons * NOTIFICATION_ICON_STEP_DP
        return dp * screen().density
    }

    /** x of the left home boundary line for the calibration preview. */
    fun leftZoneBoundaryLineX(): Float = homeZoneBaseMinX()

    /** Where the newest notification icon ends: the pet sits/pokes right next to it. */
    fun newestIconEdgeX(): Float = homeZoneMinX()

    // ------------------------------------------------------------------ lookout (right of camera)

    fun lookoutZoneMinX(): Float {
        val s = screen()
        val cutoutAnchor = if (s.hasCameraCutout && s.cameraCutoutRightPx > 0) {
            s.cameraCutoutRightPx.toFloat() + (CAMERA_GAP_DP * s.density)
        } else {
            minVisibleX()
        }
        return cutoutAnchor.coerceAtLeast(minVisibleX()).coerceAtMost(maxVisibleX())
    }

    fun lookoutZoneMaxX(): Float {
        val limit = settings().rightZoneEndPercent.coerceIn(
            PetSettings.MIN_RIGHT_ZONE_END,
            PetSettings.MAX_RIGHT_ZONE_END
        )
        val statusIconSafeEdge = (screen().widthPx * limit) - petSizePx()
        return statusIconSafeEdge
            .coerceAtLeast(lookoutZoneMinX())
            .coerceAtMost(maxVisibleX())
    }

    /** Where the status icons begin: right end of what may be drawn at the lookout, even if the pet is wider. */
    fun lookoutStripEnd(): Float {
        val limit = settings().rightZoneEndPercent.coerceIn(
            PetSettings.MIN_RIGHT_ZONE_END,
            PetSettings.MAX_RIGHT_ZONE_END
        )
        return (screen().widthPx * limit).coerceAtMost(maxVisibleX() + petSizePx())
    }

    // ------------------------------------------------------------------ active zone

    fun minStatusBarZoneX(zone: PetZone = effectiveZone()): Float =
        if (zone == PetZone.HOME && hasHomeZone()) homeZoneMinX() else lookoutZoneMinX()

    fun maxStatusBarZoneX(zone: PetZone = effectiveZone()): Float =
        if (zone == PetZone.HOME && hasHomeZone()) homeZoneMaxX() else lookoutZoneMaxX()

    fun centerStatusBarZoneX(): Float =
        (minStatusBarZoneX() + maxStatusBarZoneX()) * 0.5f

    /** The pet's x when standing right beside the camera cutout in [zone]. */
    fun cameraEdgeX(zone: PetZone = effectiveZone()): Float =
        if (cameraOnRight(zone)) homeZoneMaxX() else lookoutZoneMinX()

    /** The zone edge furthest from the camera (lookout: next to the status icons). */
    fun farEdgeX(zone: PetZone = effectiveZone()): Float =
        if (cameraOnRight(zone)) homeZoneMinX() else lookoutZoneMaxX()

    /** Outer edge of the pet sprite on the camera side: where camera flashes are drawn. */
    fun cameraSideSpriteEdgeX(zone: PetZone = effectiveZone()): Float =
        if (cameraOnRight(zone)) homeZoneMaxX() + petSizePx() else lookoutZoneMinX()

    fun rightZoneBoundaryLineX(): Float {
        val s = screen()
        return (lookoutZoneMaxX() + petSizePx()).coerceAtMost(s.widthPx.toFloat() - 2f * s.density)
    }

    /**
     * The pet is never drawn over the camera hole: a sprite overlapping the hole (horizontally and
     * vertically) is pushed to the nearer side of it.
     */
    fun keepOffCameraHoleX(x: Float, y: Float): Float {
        val s = screen()
        if (!s.hasCameraCutout || s.isLandscape) return x
        val holeL = s.cameraCutoutLeftPx.toFloat()
        val holeR = s.cameraCutoutRightPx.toFloat()
        if (holeR <= holeL || s.cameraCutoutBottomPx <= 0) return x
        val size = petSizePx().toFloat()
        if (y >= s.cameraCutoutBottomPx || x + size <= holeL || x >= holeR) return x
        return if (x + size * 0.5f < (holeL + holeR) * 0.5f) holeL - size else holeR
    }

    /** Where the five calibration lines are drawn. */
    fun calibrationGuides(): CalibrationGuides {
        val s = screen()
        return CalibrationGuides(
            leftZoneStartX = homeZoneBaseMinX(),
            cameraLeftX = s.cameraCutoutLeftPx.toFloat(),
            cameraRightX = s.cameraCutoutRightPx.toFloat(),
            cameraBottomY = s.cameraCutoutBottomPx.toFloat(),
            rightZoneEndX = s.widthPx * settings().rightZoneEndPercent.coerceIn(
                PetSettings.MIN_RIGHT_ZONE_END,
                PetSettings.MAX_RIGHT_ZONE_END
            ),
            hasCamera = s.hasCameraCutout && s.cameraCutoutRightPx > s.cameraCutoutLeftPx && !s.isLandscape
        )
    }

    fun statusBarFloorY(): Float = statusBarAnchorY() + petSizePx()

    /** Top edge of the pet when standing: just below the camera cutout, else the safe top inset. */
    fun statusBarAnchorY(): Float {
        val s = screen()
        return if (s.hasCameraCutout && s.cameraCutoutBottomPx > 0) {
            clampY(s.cameraCutoutBottomPx - petSizePx() + 2f * s.density)
        } else {
            clampY(s.safeTopPx.toFloat().coerceAtLeast(minVisibleY()))
        }
    }

    fun hasHorizontalPatrolRoom(): Boolean =
        (maxStatusBarZoneX() - minStatusBarZoneX()) >= 4f * screen().density

    fun minVisibleY(): Float = (2f * screen().density).coerceAtMost(maxVisibleY())

    fun maxVisibleY(): Float {
        val s = screen()
        val size = petSizePx()
        val marginPx = 4f * s.density
        val raw = minOf(
            s.heightPx - size - marginPx,
            s.heightPx - s.safeBottomPx - size.toFloat()
        )
        return raw.coerceAtLeast(2f * s.density)
    }

    /**
     * Hard clamp for the pet's position. At home the hard limit ignores notification icons, so a new
     * icon never teleports the pet: the engine walks it aside instead ([minStatusBarZoneX] does count
     * icons and is what targets and patrols use).
     */
    fun clampZoneX(x: Float): Float {
        val zone = effectiveZone()
        val hardMin = if (zone == PetZone.HOME) homeZoneBaseMinX().coerceAtMost(homeZoneMaxX()) else lookoutZoneMinX()
        return x.coerceIn(hardMin, maxStatusBarZoneX(zone))
    }

    fun clampY(y: Float): Float = y.coerceIn(minVisibleY(), maxVisibleY())

    companion object {
        /** Gap between the pet and the camera hole. */
        const val CAMERA_GAP_DP = 4f

        /** Width of one notification icon slot in the status bar (icon + spacing). */
        const val NOTIFICATION_ICON_STEP_DP = 17f
        /** Notifications as a dot: the dot plus a little air. */
        const val NOTIFICATION_DOT_DP = 8f

        /** The status bar shows a handful of icons, then only a dot. */
        const val MAX_COUNTED_ICONS = 5
    }
}
