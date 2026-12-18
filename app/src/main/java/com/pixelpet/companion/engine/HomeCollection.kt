package com.pixelpet.companion.engine

import kotlin.random.Random

/**
 * Roadmap point 4 ("Eigenes Zuhause"), reshaped by point 7: the pet slowly collects tiny pixel items over
 * weeks; they go into the treasure jar in the living room (no items lying around any more). Every few days
 * one piece of furniture gets a little nicer instead ([HomeInventory.upgradeSteps], see [RoomFurniture]).
 * No user involvement. Deliberately NOT a Tamagotchi:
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
    /** Slot index 0 until [HomeCollector.MAX_ITEMS] = order of the items in the treasure jar. */
    val slot: Int,
    val foundAtMs: Long,
)

data class HomeInventory(
    val items: List<HomeItem> = emptyList(),
    val lastFindAtMs: Long = 0L,
    val lastUpgradeAtMs: Long = 0L,
    /** Set when the pet is first seen; finds only start after a short settling-in period. */
    val createdAtMs: Long = 0L,
    /** Furniture upgrades so far (0 .. [RoomFurniture.MAX_UPGRADE_STEPS]). */
    val upgradeSteps: Int = 0,
) {
    fun serialize(): String = buildString {
        append("v2;").append(createdAtMs).append(';').append(lastFindAtMs).append(';').append(lastUpgradeAtMs)
            .append(';').append(upgradeSteps)
        items.forEach { append(';').append(it.kind.name).append(',').append(it.slot).append(',').append(it.foundAtMs) }
    }

    companion object {
        /** Lenient: unknown kinds/garbage entries are dropped, a broken header yields an empty home. Reads v1 too. */
        fun parse(raw: String?): HomeInventory {
            if (raw.isNullOrBlank()) return HomeInventory()
            val parts = raw.split(';')
            val headerSize = when (parts[0]) { "v1" -> 4; "v2" -> 5; else -> return HomeInventory() }
            if (parts.size < headerSize) return HomeInventory()
            val created = parts[1].toLongOrNull() ?: return HomeInventory()
            val lastFind = parts[2].toLongOrNull() ?: 0L
            val lastUpgrade = parts[3].toLongOrNull() ?: 0L
            val steps = if (headerSize == 5) {
                (parts[4].toIntOrNull() ?: 0).coerceIn(0, RoomFurniture.MAX_UPGRADE_STEPS)
            } else 0
            val items = parts.drop(headerSize).mapNotNull { entry ->
                val f = entry.split(',')
                if (f.size != 3) return@mapNotNull null
                val kind = HomeItemKind.entries.firstOrNull { it.name == f[0] } ?: return@mapNotNull null
                val slot = f[1].toIntOrNull()?.takeIf { it in 0 until HomeCollector.MAX_ITEMS } ?: return@mapNotNull null
                HomeItem(kind, slot, f[2].toLongOrNull() ?: 0L)
            }.distinctBy { it.slot }.take(HomeCollector.MAX_ITEMS)
            return HomeInventory(items, lastFind, lastUpgrade, created, steps)
        }
    }
}

sealed interface HomeEvent {
    data class Found(val item: HomeItem, val replaced: HomeItem?) : HomeEvent
    /** Furniture upgrade number [step] (1-based), see [RoomFurniture.pieceForStep]. */
    data class Upgraded(val step: Int) : HomeEvent
}

object HomeCollector {
    const val MAX_ITEMS = 8
    private const val HOUR_MS = 3_600_000L
    const val SETTLE_IN_MS = 24 * HOUR_MS
    /** Roughly one find every 2–4 days -> a full jar after a few weeks. */
    const val MIN_FIND_INTERVAL_MS = 40 * HOUR_MS
    const val FIND_CHANCE_PER_CHECK = 0.08
    const val MIN_UPGRADE_INTERVAL_MS = 5 * 24 * HOUR_MS
    const val UPGRADE_CHANCE_PER_CHECK = 0.05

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
            // Full jar: the oldest, most common item makes room (no loss of rare treasures).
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

    /** Every ≥ 5 days (5 % per check, after settling in) one piece of furniture gets nicer, until all are maxed. */
    fun maybeUpgrade(inv: HomeInventory, nowMs: Long, random: Random): Pair<HomeInventory, HomeEvent.Upgraded>? {
        if (inv.createdAtMs == 0L || nowMs - inv.createdAtMs < SETTLE_IN_MS) return null
        if (inv.lastUpgradeAtMs != 0L && nowMs - inv.lastUpgradeAtMs < MIN_UPGRADE_INTERVAL_MS) return null
        if (random.nextDouble() >= UPGRADE_CHANCE_PER_CHECK) return null
        return upgrade(inv, nowMs)
    }

    /** Unconditional upgrade (test run); null when everything is already at the top level. */
    fun upgrade(inv: HomeInventory, nowMs: Long): Pair<HomeInventory, HomeEvent.Upgraded>? {
        if (inv.upgradeSteps >= RoomFurniture.MAX_UPGRADE_STEPS) return null
        val next = inv.upgradeSteps + 1
        return inv.copy(upgradeSteps = next, lastUpgradeAtMs = nowMs) to HomeEvent.Upgraded(next)
    }
}
