package com.pixelpet.companion.engine

import kotlin.random.Random

/**
 * Roadmap point 4, part 3 (reshaped by point 7): throttles find/upgrade checks; the engine may call
 * [check] on every idle tick. Items go into the treasure jar, so there is no floor layout any more.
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
        HomeCollector.maybeUpgrade(base, nowMs, random)?.let { (next, ev) -> return CheckResult(next, ev, nowMs) }
        return CheckResult(base, null, nowMs)
    }
}

/**
 * Android-free owner of the home inventory inside [PetEngine]: loads/saves it through callbacks
 * (string pref in the service) and runs throttled [HomeScene.check]s.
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

    /** Throttled find/upgrade check; persists every change. Returns the event, if any. */
    fun check(nowEpochMs: Long, random: Random): HomeEvent? {
        val r = HomeScene.check(inventory, lastCheckMs, nowEpochMs, random)
        val changed = r.inventory != inventory || r.checkedAtMs != lastCheckMs
        inventory = r.inventory
        lastCheckMs = r.checkedAtMs
        if (changed) persist()
        return r.event
    }

    /** Test run: find something right now, or upgrade the next piece of furniture ([upgrade]). */
    fun forceEvent(nowEpochMs: Long, random: Random, upgrade: Boolean): HomeEvent? {
        val base = if (inventory.createdAtMs == 0L) inventory.copy(createdAtMs = nowEpochMs) else inventory
        val result: Pair<HomeInventory, HomeEvent>? =
            if (upgrade) HomeCollector.upgrade(base, nowEpochMs) else HomeCollector.find(base, nowEpochMs, random)
        result ?: return null
        inventory = result.first
        persist()
        return result.second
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
