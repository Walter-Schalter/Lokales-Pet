package com.pixelpet.companion.engine

import kotlin.random.Random

/**
 * Roadmap point 4 ("Eigenes Zuhause"): the pet slowly collects tiny pixel items over weeks and
 * rearranges them now and then – without any user involvement. Deliberately NOT a Tamagotchi:
 * there are no needs, no decay, no penalties; time without finds simply means nothing happens.
 *
 * Pure Kotlin (no Android), persisted as a compact string via [HomeInventory.serialize].
 */
enum class HomeItemKind(val weight: Int, val widthPx: Int) {
    PEBBLE(18, 3),
    LEAF(16, 3),
    BUTTON(12, 3),
    FEATHER(10, 2),
    ACORN(10, 3),
    SHELL(8, 4),
    FLOWER(8, 3),
    MARBLE(6, 2),
    MUSHROOM(5, 3),
    COIN(4, 3),
    KEY(2, 4),
    STAR_SHARD(1, 3),
}

data class HomeItem(
    val kind: HomeItemKind,
    /** Slot index 0 until [HomeCollector.MAX_ITEMS]; slot order = left-to-right order in the home. */
    val slot: Int,
    val foundAtMs: Long,
)

data class HomeInventory(
    val items: List<HomeItem> = emptyList(),
    val lastFindAtMs: Long = 0L,
    val lastRearrangeAtMs: Long = 0L,
    /** Set when the pet is first seen; finds only start after a short settling-in period. */
    val createdAtMs: Long = 0L,
) {
    fun serialize(): String = buildString {
        append("v1;").append(createdAtMs).append(';').append(lastFindAtMs).append(';').append(lastRearrangeAtMs)
        items.forEach { append(';').append(it.kind.name).append(',').append(it.slot).append(',').append(it.foundAtMs) }
    }

    companion object {
        /** Lenient: unknown kinds/garbage entries are dropped, a broken header yields an empty home. */
        fun parse(raw: String?): HomeInventory {
            if (raw.isNullOrBlank()) return HomeInventory()
            val parts = raw.split(';')
            if (parts.size < 4 || parts[0] != "v1") return HomeInventory()
            val created = parts[1].toLongOrNull() ?: return HomeInventory()
            val lastFind = parts[2].toLongOrNull() ?: 0L
            val lastRearrange = parts[3].toLongOrNull() ?: 0L
            val items = parts.drop(4).mapNotNull { entry ->
                val f = entry.split(',')
                if (f.size != 3) return@mapNotNull null
                val kind = HomeItemKind.entries.firstOrNull { it.name == f[0] } ?: return@mapNotNull null
                val slot = f[1].toIntOrNull()?.takeIf { it in 0 until HomeCollector.MAX_ITEMS } ?: return@mapNotNull null
                HomeItem(kind, slot, f[2].toLongOrNull() ?: 0L)
            }.distinctBy { it.slot }.take(HomeCollector.MAX_ITEMS)
            return HomeInventory(items, lastFind, lastRearrange, created)
        }
    }
}

sealed interface HomeEvent {
    data class Found(val item: HomeItem, val replaced: HomeItem?) : HomeEvent
    data class Rearranged(val before: List<HomeItem>, val after: List<HomeItem>) : HomeEvent
}

object HomeCollector {
    const val MAX_ITEMS = 8
    private const val HOUR_MS = 3_600_000L
    const val SETTLE_IN_MS = 24 * HOUR_MS
    /** Roughly one find every 2–4 days -> a full home after a few weeks. */
    const val MIN_FIND_INTERVAL_MS = 40 * HOUR_MS
    const val FIND_CHANCE_PER_CHECK = 0.08
    const val MIN_REARRANGE_INTERVAL_MS = 5 * 24 * HOUR_MS
    const val REARRANGE_CHANCE_PER_CHECK = 0.05

    /** Called occasionally (e.g. when the pet is at home and idle). Returns the new inventory + event, or null. */
    fun maybeFind(inv: HomeInventory, nowMs: Long, random: Random): Pair<HomeInventory, HomeEvent.Found>? {
        val base = if (inv.createdAtMs == 0L) inv.copy(createdAtMs = nowMs) else inv
        if (nowMs - base.createdAtMs < SETTLE_IN_MS) return null
        if (base.lastFindAtMs != 0L && nowMs - base.lastFindAtMs < MIN_FIND_INTERVAL_MS) return null
        if (random.nextDouble() >= FIND_CHANCE_PER_CHECK) return null
        return find(base, nowMs, random)
    }

    /** Unconditional find (no timing/chance checks), e.g. for the calibration test run. */
    fun find(inv: HomeInventory, nowMs: Long, random: Random): Pair<HomeInventory, HomeEvent.Found>? {
        val base = if (inv.createdAtMs == 0L) inv.copy(createdAtMs = nowMs) else inv
        val kind = pickKind(base, random)
        val freeSlot = (0 until MAX_ITEMS).firstOrNull { s -> base.items.none { it.slot == s } }
        return if (freeSlot != null) {
            val item = HomeItem(kind, freeSlot, nowMs)
            base.copy(items = (base.items + item).sortedBy { it.slot }, lastFindAtMs = nowMs) to HomeEvent.Found(item, null)
        } else {
            // Full: the oldest, most common item makes room (no loss of rare treasures).
            val out = base.items.sortedWith(compareByDescending<HomeItem> { it.kind.weight }.thenBy { it.foundAtMs }).first()
            if (out.kind.weight < kind.weight) return null
            val item = HomeItem(kind, out.slot, nowMs)
            base.copy(items = base.items.map { if (it.slot == out.slot) item else it }, lastFindAtMs = nowMs) to
                HomeEvent.Found(item, out)
        }
    }

    /** Prefers kinds the pet does not own yet, so the collection gets varied. */
    fun pickKind(inv: HomeInventory, random: Random): HomeItemKind {
        val owned = inv.items.map { it.kind }.toSet()
        val weights = HomeItemKind.entries.map { k -> k to if (k in owned) k.weight / 3 + 1 else k.weight * 2 }
        var roll = random.nextInt(weights.sumOf { it.second })
        for ((k, w) in weights) {
            if (roll < w) return k
            roll -= w
        }
        return HomeItemKind.PEBBLE
    }

    fun maybeRearrange(inv: HomeInventory, nowMs: Long, random: Random): Pair<HomeInventory, HomeEvent.Rearranged>? {
        if (inv.items.size < 2) return null
        if (inv.lastRearrangeAtMs != 0L && nowMs - inv.lastRearrangeAtMs < MIN_REARRANGE_INTERVAL_MS) return null
        if (random.nextDouble() >= REARRANGE_CHANCE_PER_CHECK) return null
        val slots = inv.items.map { it.slot }
        var shuffled = slots.shuffled(random)
        if (shuffled == slots) shuffled = slots.drop(1) + slots.first()
        val after = inv.items.mapIndexed { i, it -> it.copy(slot = shuffled[i]) }.sortedBy { it.slot }
        return inv.copy(items = after, lastRearrangeAtMs = nowMs) to HomeEvent.Rearranged(inv.items, after)
    }

    /**
     * Left-to-right x positions of the items inside the home zone [homeStartX, homeEndX), keeping the
     * sleeping spot (first [sleepSpotWidthPx] px at the camera-near end) free. [scale] = px per sprite pixel.
     * Items that do not fit are left out (never drawn over the camera).
     */
    fun layout(inv: HomeInventory, homeStartX: Int, homeEndX: Int, sleepSpotWidthPx: Int, scale: Int, gapPx: Int = scale): List<Pair<HomeItem, Int>> {
        val limit = homeEndX - sleepSpotWidthPx
        var x = homeStartX
        val result = mutableListOf<Pair<HomeItem, Int>>()
        for (item in inv.items.sortedBy { it.slot }) {
            val w = item.kind.widthPx * scale
            if (x + w > limit) break
            result += item to x
            x += w + gapPx
        }
        return result
    }

    /**
     * "Sachen zur Seite räumen": shifts laid-out items so none overlaps a blocked range (e.g. a new
     * notification icon). Items move right past the block; ones pushed beyond [maxX] are hidden for now.
     */
    fun pushAside(placed: List<Pair<HomeItem, Int>>, blocked: List<IntRange>, maxX: Int, scale: Int, gapPx: Int = scale): List<Pair<HomeItem, Int>> {
        val result = mutableListOf<Pair<HomeItem, Int>>()
        var cursor = Int.MIN_VALUE
        for ((item, x0) in placed.sortedBy { it.second }) {
            val w = item.kind.widthPx * scale
            var x = maxOf(x0, cursor)
            var moved = true
            while (moved) {
                moved = false
                for (b in blocked) {
                    if (x <= b.last && x + w > b.first) {
                        x = b.last + 1 + gapPx
                        moved = true
                    }
                }
            }
            if (x + w > maxX) continue
            result += item to x
            cursor = x + w + gapPx
        }
        return result
    }
}
