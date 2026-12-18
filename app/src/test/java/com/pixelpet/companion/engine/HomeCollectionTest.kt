package com.pixelpet.companion.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Roadmap points 4 + 7: collecting finds for the treasure jar and slow furniture upgrades – no needs, no penalties. */
class HomeCollectionTest {

    private val day = 24 * 3_600_000L

    /** Simulates hourly checks for [days] days. */
    private fun simulate(days: Int, seed: Int): HomeInventory {
        val rnd = Random(seed)
        var inv = HomeInventory(createdAtMs = 1L)
        for (h in 0 until days * 24) {
            val now = 1L + h * 3_600_000L
            HomeCollector.maybeFind(inv, now, rnd)?.let { inv = it.first }
            HomeCollector.maybeUpgrade(inv, now, rnd)?.let { inv = it.first }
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
    fun upgradesComeSlowlyOneStepAtATimeAndStopAtTheTop() {
        val inv = HomeInventory(createdAtMs = 1L)
        assertNull("not during settle-in", HomeCollector.maybeUpgrade(inv, 1L + 3_600_000L, Random(1)))
        val first = (0 until 500).firstNotNullOfOrNull { HomeCollector.maybeUpgrade(inv, 2 * day, Random(it)) }
        assertNotNull(first)
        val after = first!!.first
        assertEquals(1, after.upgradeSteps)
        assertEquals(1, first.second.step)
        repeat(100) { assertNull(HomeCollector.maybeUpgrade(after, 2 * day + 4 * day, Random(it))) }
        val maxed = HomeInventory(createdAtMs = 1L, upgradeSteps = RoomFurniture.MAX_UPGRADE_STEPS)
        assertNull(HomeCollector.upgrade(maxed, 100 * day))
        assertTrue(simulate(30, 5).upgradeSteps in 1..6)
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
    fun oldPoint4DataStillLoads() {
        val p = HomeInventory.parse("v1;5;6;7;LEAF,0,1;SHELL,2,3")
        assertEquals(5L, p.createdAtMs)
        assertEquals(0, p.upgradeSteps)
        assertEquals(listOf(HomeItemKind.LEAF, HomeItemKind.SHELL), p.items.map { it.kind })
        val v2 = p.copy(upgradeSteps = 3, lastUpgradeAtMs = 9L)
        assertEquals(v2, HomeInventory.parse(v2.serialize()))
        assertEquals(RoomFurniture.MAX_UPGRADE_STEPS, HomeInventory.parse("v2;1;0;0;999").upgradeSteps)
    }
}
