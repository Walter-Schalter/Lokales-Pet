package com.pixelpet.companion.engine

import com.pixelpet.companion.behaviors.ZoneBehaviors
import com.pixelpet.companion.state.PetSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/** Point 4, Android side: persistence + engine/overlay wiring of the own home. */
class HomeKeeperTest {

    private val day = 24L * 3_600_000L
    private val t0 = 1_800_000_000_000L

    @Test
    fun checksAreThrottledAndPersisted() {
        val saved = mutableListOf<String>()
        val keeper = HomeKeeper(load = { null }, save = { saved += it })
        assertNull(keeper.check(t0, Random(1)))
        assertEquals("first check stores createdAt + check time", 1, saved.size)
        assertEquals(t0, keeper.inventory.createdAtMs)
        // Within 30 min: nothing changes, nothing is written.
        assertNull(keeper.check(t0 + 60_000L, Random(1)))
        assertEquals(1, saved.size)

        val reloaded = HomeKeeper(load = { saved.last() })
        assertEquals(keeper.inventory, reloaded.inventory)
    }

    @Test
    fun findsSomethingWithinWeeksAndSurvivesReload() {
        var raw: String? = null
        val keeper = HomeKeeper(load = { raw }, save = { raw = it })
        val rnd = Random(3)
        var now = t0
        var found: HomeEvent? = null
        while (now < t0 + 60 * day && found !is HomeEvent.Found) {
            found = keeper.check(now, rnd)
            now += HomeScene.CHECK_INTERVAL_MS
        }
        assertTrue("a find happens within 60 days", found is HomeEvent.Found)
        assertEquals(1, HomeKeeper(load = { raw }).inventory.items.size)
    }

    @Test
    fun forcedEventsForTestRun() {
        val keeper = HomeKeeper()
        assertNull("rearranging needs two items", keeper.forceEvent(t0, Random(1), rearrange = true))
        assertTrue(keeper.forceEvent(t0, Random(1), rearrange = false) is HomeEvent.Found)
        assertTrue(keeper.forceEvent(t0, Random(2), rearrange = false) is HomeEvent.Found)
        val before = keeper.inventory.items
        val ev = keeper.forceEvent(t0, Random(1), rearrange = true)
        assertTrue(ev is HomeEvent.Rearranged)
        assertEquals(before.map { it.kind }.toSet(), keeper.inventory.items.map { it.kind }.toSet())
        assertTrue(before.map { it.slot to it.kind } != keeper.inventory.items.map { it.slot to it.kind })
    }

    @Test
    fun decodeIsLenient() {
        assertEquals(HomeInventory() to 0L, HomeKeeper.decode(null))
        assertEquals(HomeInventory() to 0L, HomeKeeper.decode("garbage"))
        assertEquals(0L, HomeKeeper.decode("x|v1;5;0;0").second)
        assertEquals(5L, HomeKeeper.decode("7|v1;5;0;0").first.createdAtMs)
    }

    // ---------------------------------------------------------------- engine wiring

    private val screen = PetScreenBounds(
        widthPx = 1080, heightPx = 2400, density = 3f, safeTopPx = 110, safeBottomPx = 132,
        cameraCutoutLeftPx = 500, cameraCutoutRightPx = 580, cameraCutoutBottomPx = 110, hasCameraCutout = true
    )

    private fun engine(now: LongArray, keeper: HomeKeeper): PetEngine {
        val e = PetEngine(
            clockMs = { now[0] },
            timeOfDayProvider = { 15 to 30 },
            dateProvider = { LocalDate.of(2026, 5, 12) },
            director = BehaviorDirector(Random(7)),
            random = Random(7),
            epochClockMs = { t0 + now[0] },
            home = keeper
        )
        e.updateScreenBounds(screen)
        e.updateSettings(PetSettings(sizeDp = 36))
        return e
    }

    @Test
    fun testRunDrawsItemsInHomeAndPlaysFindBehavior() {
        val now = longArrayOf(10_000L)
        val e = engine(now, HomeKeeper())
        assertTrue(e.tick(now[0]).zoneOverlay.homeItems.isEmpty())

        e.executeQuickCommand(PetQuickCommand.TestHome(rearrange = false))
        var sawFind = false
        var items: List<ZoneHomeItem> = emptyList()
        repeat(600) {
            now[0] += 16L
            val snap = e.tick(now[0])
            if (snap.activeBehaviorId == ZoneBehaviors.HOME_FIND) sawFind = true
            items = snap.zoneOverlay.homeItems
            CameraSafety.assertOffHole(snap)
        }
        assertTrue("find behavior played", sawFind)
        assertEquals(1, items.size)
        val item = items.single()
        val scale = 5 // ceil(108 / 24)
        assertTrue("item inside the home, left of the sleeping spot", item.x >= 216 && item.x + item.kind.widthPx * scale <= 500 - 12)
    }

    @Test
    fun savedHomeShowsUpImmediately() {
        val stored = HomeKeeper().apply {
            forceEvent(t0, Random(1), false)
            forceEvent(t0, Random(2), false)
        }
        val raw = "0|" + stored.inventory.serialize()
        val now = longArrayOf(10_000L)
        val snap = engine(now, HomeKeeper(load = { raw })).tick(now[0])
        assertEquals(2, snap.zoneOverlay.homeItems.size)
        assertNotNull(snap.zoneOverlay.homeItems.firstOrNull())
        assertTrue(snap.zoneOverlay.hasAnyContent)
    }
}
