package com.pixelpet.companion.engine

import kotlin.random.Random

/**
 * Tiny dust clouds kicked up on landing, braking and jumping inside the status-bar zone.
 * Holds at most [MAX_PUFFS] short-lived puffs and turns them into [ZoneDustPuff] overlay entries.
 */
class DustPuffSystem(private val random: Random) {

    private data class Puff(
        val xPx: Float,
        val yPx: Float,
        val vxPx: Float,
        val vyPx: Float,
        val sizeScale: Float,
        val createdAtMs: Long,
        val durationMs: Long
    )

    private val puffs = ArrayDeque<Puff>()

    fun emitBurst(
        centerX: Float,
        floorY: Float,
        density: Float,
        count: Int,
        dirSign: Float,
        nowMs: Long
    ) {
        val d = density.coerceAtLeast(1f)
        val clampedCount = count.coerceIn(1, 5)
        repeat(clampedCount) {
            if (puffs.size >= MAX_PUFFS) {
                puffs.removeFirst()
            }
            val xOff = (random.nextFloat() - 0.5f) * 6f * d
            val yOff = -(1f + random.nextFloat() * 2.5f) * d
            val vx = (dirSign * 22f + (random.nextFloat() - 0.5f) * 30f) * d
            val vy = -(10f + random.nextFloat() * 14f) * d
            val sizeScale = 0.75f + random.nextFloat() * 0.5f
            val durationMs = 210L + random.nextLong(130L)
            puffs.add(
                Puff(
                    xPx = centerX + xOff,
                    yPx = floorY + yOff,
                    vxPx = vx,
                    vyPx = vy,
                    sizeScale = sizeScale,
                    createdAtMs = nowMs,
                    durationMs = durationMs
                )
            )
        }
    }

    /** Drops expired puffs. */
    fun update(nowMs: Long) {
        if (puffs.isEmpty()) return
        puffs.removeAll { (nowMs - it.createdAtMs) >= it.durationMs || it.createdAtMs > nowMs }
    }

    fun clear() {
        puffs.clear()
    }

    fun overlayList(nowMs: Long): List<ZoneDustPuff> {
        if (puffs.isEmpty()) return emptyList()
        return puffs.mapNotNull { puff ->
            val age = nowMs - puff.createdAtMs
            if (age < 0L || age >= puff.durationMs) return@mapNotNull null
            val sec = age / 1000f
            val progress = (age.toFloat() / puff.durationMs.toFloat()).coerceIn(0f, 1f)
            ZoneDustPuff(
                xPx = puff.xPx + puff.vxPx * sec,
                yPx = puff.yPx + puff.vyPx * sec,
                sizeScale = puff.sizeScale,
                progress = progress
            )
        }
    }

    companion object {
        const val MAX_PUFFS = 24
    }
}
