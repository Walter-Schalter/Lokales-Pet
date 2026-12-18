package com.pixelpet.companion.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Roadmap point 4: collecting, rearranging, layout and pushing items aside – no needs, no penalties. */
class HomeCollectionTest {

    private val day = 24 * 3_600_000L

    /** Simulates hourly checks for [days] days. */
    private fun simulate(days: Int, seed: Int): HomeInventory {
        val rnd = Random(seed)
        var inv = HomeInventory(createdAtMs = 1L)
        for (h in 0 until days * 24) {
            val now = 1L + h * 3_600_000L
            HomeCollector.maybeFind(inv, now, rnd)?.let { inv = it.first }
            HomeCollector.maybeRearrange(inv, now, rnd)?.let { inv = it.first }
        }
        return inv
    }

    @Test
    fun nothingDuringSettleInAndNeverTwiceTooFast() {
        val inv = HomeInventory(createdAtMs = 0L)
        assertNull(HomeCollector.maybeFind(inv, 5 * 3_600_000L, Random(1)))
        val found = HomeInventory(createdAtMs = 1L, lastFindAtMs = 10 * day)
        repeat(100) { assertNull(HomeCollector.maybeFind(found, 10 * day + day, Random(it))) }
    }

    @Test
    fun collectsSlowlyOverWeeks() {
        repeat(20) { seed ->
            assertTrue(simulate(3, seed).items.size <= 2)
            val month = simulate(30, seed).items.size
            assertTrue("seed $seed: $month", month in 4..HomeCollector.MAX_ITEMS)
        }
    }

    @Test
    fun fullHomeNeverExceedsCapacityAndKeepsUniqueSlots() {
        val inv = simulate(365, 7)
        assertEquals(HomeCollector.MAX_ITEMS, inv.items.size)
        assertEquals(inv.items.size, inv.items.map { it.slot }.toSet().size)
    }

    @Test
    fun rearrangeChangesOrderButKeepsItems() {
        val inv = HomeInventory(
            items = listOf(HomeItem(HomeItemKind.LEAF, 0, 1), HomeItem(HomeItemKind.SHELL, 1, 2), HomeItem(HomeItemKind.KEY, 2, 3)),
            createdAtMs = 1L,
        )
        val result = (0 until 500).firstNotNullOfOrNull { HomeCollector.maybeRearrange(inv, 30 * day, Random(it)) }
        assertNotNull(result)
        val after = result!!.first
        assertEquals(inv.items.map { it.kind }.toSet(), after.items.map { it.kind }.toSet())
        assertTrue(inv.items.sortedBy { it.slot }.map { it.kind } != after.items.map { it.kind })
        assertNull(HomeCollector.maybeRearrange(after, 31 * day, Random(0)))
    }

    @Test
    fun serializeRoundTripAndLenientParse() {
        val inv = simulate(60, 3)
        assertEquals(inv, HomeInventory.parse(inv.serialize()))
        assertEquals(HomeInventory(), HomeInventory.parse(null))
        assertEquals(HomeInventory(), HomeInventory.parse("garbage"))
        val p = HomeInventory.parse("v1;5;6;7;LEAF,0,1;NOPE,1,2;PEBBLE,99,3;SHELL,2,x")
        assertEquals(listOf(HomeItemKind.LEAF, HomeItemKind.SHELL), p.items.map { it.kind })
    }

    @Test
    fun layoutKeepsSleepSpotFreeAndPushAsideAvoidsIcons() {
        val inv = HomeInventory(items = (0 until 8).map { HomeItem(HomeItemKind.SHELL, it, 0) })
        val placed = HomeCollector.layout(inv, homeStartX = 100, homeEndX = 300, sleepSpotWidthPx = 80, scale = 3)
        assertTrue(placed.isNotEmpty())
        placed.forEach { (item, x) -> assertTrue(x >= 100 && x + item.kind.widthPx * 3 <= 220) }
        val blocked = listOf(110..140)
        val moved = HomeCollector.pushAside(placed, blocked, maxX = 220, scale = 3)
        moved.forEach { (item, x) ->
            val r = x until x + item.kind.widthPx * 3
            assertTrue(r.last < 110 || r.first > 140)
            assertTrue(r.last < 220)
        }
        for (i in 1 until moved.size) assertTrue(moved[i].second >= moved[i - 1].second + moved[i - 1].first.kind.widthPx * 3)
    }
}
