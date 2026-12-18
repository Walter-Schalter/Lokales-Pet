package com.pixelpet.companion.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Roadmap points 4 + 7: throttled checks bring finds (jar) and furniture upgrades. */
class HomeSceneTest {

    private val hour = 3_600_000L

    @Test
    fun firstCheckStampsCreationAndIsThrottled() {
        val r = HomeScene.check(HomeInventory(), 0L, 10 * hour, Random(1))
        assertEquals(10 * hour, r.inventory.createdAtMs)
        assertEquals(10 * hour, r.checkedAtMs)
        val again = HomeScene.check(r.inventory, r.checkedAtMs, 10 * hour + 60_000L, Random(1))
        assertNull(again.event)
        assertEquals(r.checkedAtMs, again.checkedAtMs)
    }

    @Test
    fun hourlyChecksOverWeeksFillTheHomeWithoutPenalties() {
        val rnd = Random(7)
        var inv = HomeInventory()
        var last = 0L
        var finds = 0
        for (h in 0 until 24 * 60) {
            val r = HomeScene.check(inv, last, 1L + h * hour, rnd)
            inv = r.inventory; last = r.checkedAtMs
            if (r.event is HomeEvent.Found) finds++
        }
        assertTrue("finds=$finds", finds in 3..40)
        assertTrue(inv.items.size <= HomeCollector.MAX_ITEMS)
        assertNotNull(HomeInventory.parse(inv.serialize()))
    }

    @Test
    fun checksOverMonthsAlsoUpgradeFurniture() {
        val rnd = Random(3)
        var inv = HomeInventory()
        var last = 0L
        var upgrades = 0
        for (h in 0 until 24 * 120) {
            val r = HomeScene.check(inv, last, 1L + h * hour, rnd)
            inv = r.inventory; last = r.checkedAtMs
            if (r.event is HomeEvent.Upgraded) upgrades++
        }
        assertEquals(upgrades, inv.upgradeSteps)
        assertTrue("upgrades=$upgrades", upgrades in 4..24)
    }
}
