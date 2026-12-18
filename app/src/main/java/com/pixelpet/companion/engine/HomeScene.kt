package com.pixelpet.companion.engine

import kotlin.random.Random

/** One collected item as the zone overlay draws it: sprite of [kind], bottom-left at [x] on the floor. */
data class ZoneHomeItem(val kind: HomeItemKind, val x: Int)

/**
 * Roadmap point 4, part 3: glue between [HomeCollector] and engine/overlay, still pure Kotlin.
 * - [check] throttles find/rearrange checks (the engine may call it on every idle tick).
 * - [scene] turns the inventory into drawable items, keeping the sleeping spot free and
 *   pushing items aside around blocked ranges (e.g. estimated notification icons).
 */
object HomeScene {
    /** Minimum time between two collector checks. */
    const val CHECK_INTERVAL_MS = 30L * 60 * 1000

    data class CheckResult(val inventory: HomeInventory, val event: HomeEvent?, val checkedAtMs: Long)

    fun check(inv: HomeInventory, lastCheckMs: Long, nowMs: Long, random: Random): CheckResult {
        val base = if (inv.createdAtMs == 0L) inv.copy(createdAtMs = nowMs) else inv
        if (lastCheckMs != 0L && nowMs - lastCheckMs < CHECK_INTERVAL_MS) {
            return CheckResult(base, null, lastCheckMs)
        }
        HomeCollector.maybeFind(base, nowMs, random)?.let { (next, ev) -> return CheckResult(next, ev, nowMs) }
        HomeCollector.maybeRearrange(base, nowMs, random)?.let { (next, ev) -> return CheckResult(next, ev, nowMs) }
        return CheckResult(base, null, nowMs)
    }

    fun scene(
        inv: HomeInventory,
        homeStartX: Int,
        homeEndX: Int,
        sleepSpotWidthPx: Int,
        scale: Int,
        blocked: List<IntRange> = emptyList(),
    ): List<ZoneHomeItem> {
        if (homeEndX <= homeStartX || scale <= 0) return emptyList()
        val placed = HomeCollector.layout(inv, homeStartX, homeEndX, sleepSpotWidthPx, scale)
        val final = if (blocked.isEmpty()) placed
        else HomeCollector.pushAside(placed, blocked, homeEndX - sleepSpotWidthPx, scale)
        return final.map { (item, x) -> ZoneHomeItem(item.kind, x) }
    }
}
