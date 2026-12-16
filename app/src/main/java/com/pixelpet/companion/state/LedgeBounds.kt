package com.pixelpet.companion.state

import kotlin.math.abs

/**
 * Screen-space bounds of a detected UI ledge (for example an EditText in WhatsApp or Gemini),
 * reported in raw screen pixels matching WindowManager overlay coordinates.
 */
data class LedgeBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val sourcePackage: String,
    val isFocused: Boolean = false,
) {
    val width: Int
        get() = (right - left).coerceAtLeast(0)

    val height: Int
        get() = (bottom - top).coerceAtLeast(0)

    fun isSimilarTo(other: LedgeBounds?, tolerancePx: Int = 12): Boolean {
        if (other == null) return false
        return sourcePackage == other.sourcePackage &&
            isFocused == other.isFocused &&
            abs(left - other.left) <= tolerancePx &&
            abs(top - other.top) <= tolerancePx &&
            abs(right - other.right) <= tolerancePx &&
            abs(bottom - other.bottom) <= tolerancePx
    }
}
