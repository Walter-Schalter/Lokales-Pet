package com.pixelpet.companion.engine

import com.pixelpet.companion.behaviors.BehaviorRegistry
import com.pixelpet.companion.behaviors.RoomBehaviors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Audit 15: a mistyped or removed behavior id fails silently at runtime (the pet simply does nothing).
 * This test checks every id the app uses against the registry, and the activity table against the furniture.
 */
class BehaviorIdsTest {

    private fun assertKnown(where: String, ids: Collection<String>) {
        val unknown = ids.filter { BehaviorRegistry.get(it) == null }
        assertTrue("$where: unknown behavior ids $unknown", unknown.isEmpty())
    }

    @Test
    fun everyRegisteredIdIsUniqueAndPlayable() {
        val doubled = BehaviorRegistry.ALL.groupingBy { it.id }.eachCount().filterValues { it > 1 }.keys
        assertTrue("ids registered twice: $doubled", doubled.isEmpty())
        BehaviorRegistry.ALL.forEach { def ->
            assertTrue("odd id '${def.id}'", def.id.matches(Regex("[a-z0-9]+(_[a-z0-9]+)+")))
            assertTrue("${def.id} has no frames", def.keyframes.isNotEmpty())
            assertTrue("${def.id} has an empty frame", def.keyframes.all { it.durationMs > 0L })
            assertTrue("${def.id} duration", def.minDurationMs in 1L..def.maxDurationMs)
            // 0 = never drawn directly, only as the clumsy stand-in for another activity.
            assertTrue("${def.id} weight", def.weight >= 0.0)
        }
    }

    @Test
    fun everyIdUsedInTheCodeExists() {
        // Unit tests run in app/, from an IDE sometimes in the project root.
        val root = listOf("src/main/java", "app/src/main/java").map(::File).firstOrNull { it.isDirectory }
        assertNotNull("sources not found from ${File(".").absolutePath}", root)
        val sources = root!!.walkTopDown().filter { it.extension == "kt" }.associate { it.name to it.readText() }
        val prefixes = BehaviorRegistry.ALL.map { it.id.substringBefore('_') + "_" }.toSet()
        val literal = Regex("\"([a-z0-9]+(?:_[a-z0-9]+)+)\"")
        // Only names shown in the live status or snapshot, no behaviors.
        val labels = setOf("battery_low", "tilt_ball_play", "gift_portal_prep", "portal_outfit_walk", "portal_outfit_entering",
            "portal_outfit_inside", "portal_outfit_exiting", "zone_crossing_walk", "zone_crossing_entering",
            "zone_crossing_inside", "zone_crossing_exiting", "zone_crossing_tunnel", "zone_crossing_door",
            "zone_crossing_under", "zone_crossing_jump")
        listOf("PetEngine.kt", "BehaviorDirector.kt", "Rooms.kt", "RoomActivities.kt", "CalibrationSection.kt").forEach { name ->
            val ids = literal.findAll(sources.getValue(name)).map { it.groupValues[1] }
                .filter { id -> prefixes.any(id::startsWith) && id !in labels }.toSet()
            assertKnown(name, ids)
        }
    }

    @Test
    fun activityTableFitsTheBehaviorsAndTheFurniture() {
        val rows = RoomActivities.ALL
        assertEquals("one row per activity", rows.size, rows.map { it.id }.toSet().size)
        assertKnown("table", rows.map { it.id })
        assertKnown("retired", BehaviorRooms.RETIRED)
        assertKnown("chores", BehaviorRooms.CHORES)
        assertKnown("switches", RoomBehaviors.SWITCH_AT_MS.keys)
        assertTrue("retired activities have no row", rows.none { it.id in BehaviorRooms.RETIRED })

        rows.forEach { row ->
            row.piece?.let { piece ->
                if (row.room != null) assertEquals("${row.id}: furniture in its room", row.room, piece.room)
                assertTrue("${row.id}: $piece is never placed", piece.seasonal ||
                    RoomCompositions.of(piece.room).slots.any { it.piece == piece })
            }
            row.seat?.let { assertEquals("${row.id}: seat and piece", it.piece, row.piece) }
            row.time?.let { (from, to) ->
                assertTrue("${row.id}: time $from-$to", from in 0..1439 && to in 1..1440 && from != to)
            }
            assertTrue("${row.id}: weight", row.weight > 0.0 && row.weight <= 3.0)
            if (row.tvOn) assertEquals("${row.id}: TV", PetRoom.LIVING, row.room)
        }
        // Every activity that is named after the rooms is bound to one, only the look around is not.
        val unbound = RoomBehaviors.ALL.map { it.id }.filter { RoomActivities.of(it) == null }
        assertEquals(listOf(RoomBehaviors.ROOM_ARRIVE_LOOK), unbound)
    }
}
