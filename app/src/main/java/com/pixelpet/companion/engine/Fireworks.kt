package com.pixelpet.companion.engine

/** One rocket of the New Year fireworks, screen px. [burst] 0 = still rising, otherwise 0..1 = the sparks fly apart. */
data class ZoneFirework(
    val xPx: Float,
    val yPx: Float,
    val radiusPx: Float,
    val burst: Float,
    val colorIndex: Int,
)

/**
 * Small fireworks at midnight on New Year's Eve: a handful of rockets one after another inside one zone (never over
 * the camera hole, the zone ends beside it). Pure function of the elapsed time, coarse steps save redraws.
 */
class FireworkShow(
    val startedAtMs: Long,
    private val leftPx: Float,
    private val rightPx: Float,
    private val floorYPx: Float,
    unitPx: Float,
) {
    private val radius = minOf(RADIUS_UNITS * unitPx, floorYPx * 0.27f, (rightPx - leftPx) / 2f).coerceAtLeast(1f)

    fun isOver(nowMs: Long): Boolean = nowMs - startedAtMs >= DURATION_MS

    fun frame(nowMs: Long): List<ZoneFirework> {
        val elapsed = (nowMs - startedAtMs).coerceAtLeast(0L) / STEP_MS * STEP_MS
        return ROCKETS.mapIndexedNotNull { i, r ->
            val t = elapsed - r.atMs
            if (t !in 0L until RISE_MS + BURST_MS) return@mapIndexedNotNull null
            val x = leftPx + radius + (rightPx - leftPx - 2f * radius) * r.x
            val top = radius + (floorYPx - 2f * radius) * 0.45f * r.depth
            if (t < RISE_MS) {
                val p = t.toFloat() / RISE_MS
                ZoneFirework(x, floorYPx + (top - floorYPx) * (1f - (1f - p) * (1f - p)), radius, 0f, i % COLORS)
            } else {
                ZoneFirework(x, top, radius, ((t - RISE_MS + STEP_MS).toFloat() / BURST_MS).coerceAtMost(1f), i % COLORS)
            }
        }
    }

    private class Rocket(val atMs: Long, val x: Float, val depth: Float)

    companion object {
        const val DURATION_MS = 16_000L
        const val FRAME_MS = 100L
        const val COLORS = 4
        private const val STEP_MS = 80L
        private const val RISE_MS = 640L
        private const val BURST_MS = 1_360L
        private const val RADIUS_UNITS = 6.5f
        private val ROCKETS = listOf(
            Rocket(200L, 0.5f, 0.2f), Rocket(2_000L, 0.15f, 0.7f), Rocket(3_600L, 0.8f, 0.1f),
            Rocket(5_400L, 0.35f, 0.5f), Rocket(6_600L, 0.95f, 0.6f), Rocket(8_400L, 0.05f, 0.1f),
            Rocket(9_800L, 0.62f, 0.8f),
            // finale
            Rocket(12_000L, 0.2f, 0.2f), Rocket(12_500L, 0.85f, 0.3f), Rocket(13_100L, 0.5f, 0f), Rocket(13_700L, 0.32f, 0.6f),
        )
    }
}
