package com.pixelpet.companion.engine

import com.pixelpet.companion.state.PetSettings

/**
 * Pixel geometry of the status-bar zone the pet lives in: visible screen bounds, the walkable
 * strip between the camera cutout and the status icons, and the floor line.
 *
 * Reads the current screen, pet size and settings through providers so it can never fall out of
 * sync with [PetEngine], which owns those values.
 */
class ZoneGeometry(
    private val screen: () -> PetScreenBounds,
    private val petSizePx: () -> Int,
    private val settings: () -> PetSettings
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

    fun minStatusBarZoneX(): Float {
        val s = screen()
        val cutoutAnchor = if (s.hasCameraCutout && s.cameraCutoutRightPx > 0) {
            s.cameraCutoutRightPx.toFloat() + (4f * s.density)
        } else {
            minVisibleX()
        }
        return cutoutAnchor.coerceAtLeast(minVisibleX()).coerceAtMost(maxVisibleX())
    }

    fun maxStatusBarZoneX(): Float {
        val limit = settings().rightZoneLimitPercent.coerceIn(
            PetSettings.MIN_RIGHT_ZONE_LIMIT,
            PetSettings.MAX_RIGHT_ZONE_LIMIT
        )
        val statusIconSafeEdge = (screen().widthPx * limit) - petSizePx()
        return statusIconSafeEdge
            .coerceAtLeast(minStatusBarZoneX())
            .coerceAtMost(maxVisibleX())
    }

    fun centerStatusBarZoneX(): Float =
        (minStatusBarZoneX() + maxStatusBarZoneX()) * 0.5f

    fun rightZoneBoundaryLineX(): Float {
        val s = screen()
        return (maxStatusBarZoneX() + petSizePx()).coerceAtMost(s.widthPx.toFloat() - 2f * s.density)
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

    fun clampZoneX(x: Float): Float = x.coerceIn(minStatusBarZoneX(), maxStatusBarZoneX())

    fun clampY(y: Float): Float = y.coerceIn(minVisibleY(), maxVisibleY())
}
