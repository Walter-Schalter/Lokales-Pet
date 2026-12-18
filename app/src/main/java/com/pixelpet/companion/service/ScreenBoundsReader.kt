package com.pixelpet.companion.service

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.view.WindowInsets
import android.view.WindowManager
import com.pixelpet.companion.engine.PetScreenBounds

/**
 * Reads screen size, insets and the top camera cutout as Android reports them (uncalibrated).
 * Shared by [PetOverlayService] and the calibration UI, which uses the cutout as starting values.
 */
object ScreenBoundsReader {

    fun read(context: Context, windowManager: WindowManager): PetScreenBounds {
        val resources = context.resources
        val density = resources.displayMetrics.density
        val isLandscape =
            resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val bounds = metrics.bounds
            val insets = metrics.windowInsets
            val navInsets = insets.getInsets(WindowInsets.Type.navigationBars())
            val cutout = insets.displayCutout
            val topCutout = cutout?.boundingRects
                ?.filter { it.top < bounds.height() / 4 }
                ?.minByOrNull { it.top }

            val safeTopPx = cutout?.safeInsetTop ?: insets.getInsets(WindowInsets.Type.statusBars()).top
            val safeBottomPx = maxOf(navInsets.bottom, cutout?.safeInsetBottom ?: 0)
            val safeLeftPx = maxOf(navInsets.left, cutout?.safeInsetLeft ?: 0)
            val safeRightPx = maxOf(navInsets.right, cutout?.safeInsetRight ?: 0)

            return PetScreenBounds(
                widthPx = bounds.width(),
                heightPx = bounds.height(),
                density = density,
                safeTopPx = safeTopPx,
                safeBottomPx = safeBottomPx,
                safeLeftPx = safeLeftPx,
                safeRightPx = safeRightPx,
                cameraCutoutLeftPx = topCutout?.left ?: 0,
                cameraCutoutRightPx = topCutout?.right ?: 0,
                cameraCutoutBottomPx = topCutout?.bottom ?: 0,
                hasCameraCutout = topCutout != null && topCutout.width() > 0,
                isLandscape = isLandscape
            )
        }

        val dm = resources.displayMetrics
        return PetScreenBounds(
            widthPx = dm.widthPixels,
            heightPx = dm.heightPixels,
            density = density,
            safeTopPx = (28f * density).toInt(),
            safeBottomPx = (48f * density).toInt(),
            isLandscape = isLandscape
        )
    }
}
