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

/**
 * Android-free owner of the home inventory inside [PetEngine]: loads/saves it through callbacks
 * (string pref in the service), runs throttled [HomeScene.check]s and caches the drawable scene.
 * Timestamps are wall-clock (epoch) ms, so the multi-day intervals survive reboots.
 */
class HomeKeeper(
    private val load: () -> String? = { null },
    private val save: (String) -> Unit = {},
) {
    private val initial = decode(load())
    var inventory: HomeInventory = initial.first
        private set
    private var lastCheckMs: Long = initial.second

    private var sceneKey: List<Int>? = null
    private var sceneCache: List<ZoneHomeItem> = emptyList()

    /** Throttled find/rearrange check; persists every change. Returns the event, if any. */
    fun check(nowEpochMs: Long, random: Random): HomeEvent? {
        val r = HomeScene.check(inventory, lastCheckMs, nowEpochMs, random)
        val changed = r.inventory != inventory || r.checkedAtMs != lastCheckMs
        inventory = r.inventory
        lastCheckMs = r.checkedAtMs
        if (changed) persist()
        return r.event
    }

    /** Test run: find something right now (or rearrange if [rearrange] and there are ≥ 2 items). */
    fun forceEvent(nowEpochMs: Long, random: Random, rearrange: Boolean): HomeEvent? {
        val base = if (inventory.createdAtMs == 0L) inventory.copy(createdAtMs = nowEpochMs) else inventory
        val result: Pair<HomeInventory, HomeEvent>? = if (rearrange) {
            if (base.items.size < 2) null else {
                val slots = base.items.map { it.slot }
                val shuffled = slots.drop(1) + slots.first()
                val after = base.items.mapIndexed { i, it -> it.copy(slot = shuffled[i]) }.sortedBy { it.slot }
                base.copy(items = after, lastRearrangeAtMs = nowEpochMs) to HomeEvent.Rearranged(base.items, after)
            }
        } else {
            HomeCollector.find(base, nowEpochMs, random)
        }
        result ?: return null
        inventory = result.first
        persist()
        return result.second
    }

    fun scene(homeStartX: Int, homeEndX: Int, sleepSpotWidthPx: Int, scale: Int, blocked: IntRange?): List<ZoneHomeItem> {
        if (inventory.items.isEmpty()) return emptyList()
        val key = listOf(
            inventory.items.hashCode(), homeStartX, homeEndX, sleepSpotWidthPx, scale,
            blocked?.first ?: 0, blocked?.last ?: -1
        )
        if (key != sceneKey) {
            sceneKey = key
            sceneCache = HomeScene.scene(
                inventory, homeStartX, homeEndX, sleepSpotWidthPx, scale,
                blocked = listOfNotNull(blocked?.takeIf { !it.isEmpty() })
            )
        }
        return sceneCache
    }

    private fun persist() = save("$lastCheckMs|${inventory.serialize()}")

    companion object {
        /** "lastCheckMs|inventory"; anything broken yields an empty home that has never been checked. */
        fun decode(raw: String?): Pair<HomeInventory, Long> {
            if (raw.isNullOrBlank()) return HomeInventory() to 0L
            val bar = raw.indexOf('|')
            if (bar < 0) return HomeInventory.parse(raw) to 0L
            return HomeInventory.parse(raw.substring(bar + 1)) to (raw.substring(0, bar).toLongOrNull() ?: 0L)
        }
    }
}
