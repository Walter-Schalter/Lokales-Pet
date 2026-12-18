package com.pixelpet.companion.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Roadmap point 4, part 3: throttled checks and drawable home scene. */
class HomeSceneTest {

    private val hour = 3_600_000L

    private fun inv(vararg kinds: HomeItemKind) =
        HomeInventory(items = kinds.mapIndexed { i, k -> HomeItem(k, i, 0L) }, createdAtMs = 1L)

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
    fun sceneKeepsSleepSpotFreeAndAvoidsBlockedRanges() {
        val home = inv(HomeItemKind.PEBBLE, HomeItemKind.SHELL, HomeItemKind.KEY)
        val scale = 2
        val plain = HomeScene.scene(home, 0, 100, 30, scale)
        assertEquals(3, plain.size)
        plain.forEach { assertTrue(it.x + it.kind.widthPx * scale <= 70) }
        val blocked = listOf(5..20)
        val pushed = HomeScene.scene(home, 0, 100, 30, scale, blocked)
        pushed.forEach { z ->
            val r = z.x until z.x + z.kind.widthPx * scale
            assertTrue("overlap at ${z.x}", r.last < 5 || r.first > 20)
            assertTrue(r.last < 70)
        }
    }

    @Test
    fun degenerateZoneDrawsNothing() {
        assertTrue(HomeScene.scene(inv(HomeItemKind.PEBBLE), 50, 50, 0, 2).isEmpty())
        assertTrue(HomeScene.scene(inv(HomeItemKind.PEBBLE), 0, 100, 0, 0).isEmpty())
    }
}
