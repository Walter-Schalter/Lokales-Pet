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
        assertTrue(keeper.forceEvent(t0, Random(1), upgrade = false) is HomeEvent.Found)
        val ev = keeper.forceEvent(t0, Random(1), upgrade = true)
        assertTrue(ev is HomeEvent.Upgraded)
        assertEquals(1, keeper.inventory.upgradeSteps)
        assertEquals(1, keeper.inventory.items.size)
        repeat(RoomFurniture.MAX_UPGRADE_STEPS) { keeper.forceEvent(t0, Random(1), upgrade = true) }
        assertNull("fully upgraded", keeper.forceEvent(t0, Random(1), upgrade = true))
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
    fun testRunPutsTheFindIntoTheJarAndPlaysFindBehavior() {
        val now = longArrayOf(10_000L)
        val e = engine(now, HomeKeeper())
        val room = e.tick(now[0]).zoneOverlay.room
        assertNotNull(room)
        assertTrue(room!!.jarItems.isEmpty())

        e.executeQuickCommand(PetQuickCommand.TestHome(upgrade = false))
        var sawFind = false
        var last: ZoneRoomSnapshot? = null
        repeat(600) {
            now[0] += 16L
            val snap = e.tick(now[0])
            if (snap.activeBehaviorId == ZoneBehaviors.HOME_FIND) sawFind = true
            last = snap.zoneOverlay.room
            CameraSafety.assertOffHole(snap)
        }
        assertTrue("find behavior played", sawFind)
        assertEquals(1, last!!.jarItems.size)
        assertEquals(PetRoom.LIVING, last!!.room)
        assertTrue(last!!.furniture.any { it.piece == RoomFurniture.JAR })
        val u = last!!.unit
        last!!.furniture.forEach { assertTrue("furniture left of the camera", it.x >= 216 && it.x + it.piece.widthPx * u <= 500) }
    }

    @Test
    fun savedHomeShowsUpImmediately() {
        val stored = HomeKeeper().apply {
            forceEvent(t0, Random(1), false)
            forceEvent(t0, Random(2), false)
            forceEvent(t0, Random(2), true)
        }
        val raw = "0|" + stored.inventory.serialize()
        val now = longArrayOf(10_000L)
        val room = engine(now, HomeKeeper(load = { raw })).tick(now[0]).zoneOverlay.room
        assertNotNull(room)
        assertEquals(2, room!!.jarItems.size)
        val upgraded = RoomFurniture.pieceForStep(1)!!
        if (upgraded.room == PetRoom.LIVING) assertEquals(1, room.furniture.first { it.piece == upgraded }.level)
    }
}
