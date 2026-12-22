package com.pixelpet.companion.engine

import com.pixelpet.companion.behaviors.RoomBehaviors
import com.pixelpet.companion.sprites.PetPalette
import com.pixelpet.companion.sprites.RoomLineArt
import com.pixelpet.companion.sprites.RoomPalette
import com.pixelpet.companion.state.PetSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/** Dec. 2026 „Stil E“ + „Möbel-Interaktionen“: line-art furniture, and the pet switches / opens things. */
class RoomInteractionsTest {

    @Test
    fun lineArtIsDarkerThanThePetWithOnlyAFewMutedAccents() {
        RoomFurniture.entries.forEach { piece ->
            for (level in 0..RoomFurniture.MAX_LEVEL) {
                val px = RoomLineArt.pixels(piece, level, open = true)
                assertTrue("$piece L$level has pixels", px.isNotEmpty())
                px.forEach { assertTrue("$piece darker than the pet", RoomPalette.isDarkerThanPet(it.color)) }
                assertTrue("$piece has an outline", px.any { it.color == RoomLineArt.LINE || it.color == RoomLineArt.INNER })
            }
        }
        val bed = RoomLineArt.pixels(RoomFurniture.BED, 0).map { it.color }.toSet()
        assertTrue("blue blanket stays coloured", RoomLineArt.accentColor('B') in bed)
        val sofa = RoomLineArt.pixels(RoomFurniture.SOFA, 1).map { it.color }.toSet()
        assertFalse("sofa cushions are not coloured", RoomLineArt.accentColor('O') in sofa)
        assertTrue("accents are muted", RoomPalette.luminance(RoomLineArt.accentColor('Y')!!) <
            RoomPalette.luminance(PetPalette.HONEY_YELLOW))
    }

    private val screen = PetScreenBounds(
        widthPx = 1080, heightPx = 2400, density = 3f, safeTopPx = 110, safeBottomPx = 132,
        cameraCutoutLeftPx = 500, cameraCutoutRightPx = 580, cameraCutoutBottomPx = 110, hasCameraCutout = true
    )

    private fun newEngine(clock: () -> Long, hour: Int = 15): PetEngine {
        val engine = PetEngine(
            clockMs = clock,
            timeOfDayProvider = { hour to 30 },
            dateProvider = { LocalDate.of(2026, 5, 12) },
            director = BehaviorDirector(Random(11)),
            random = Random(11)
        )
        engine.updateScreenBounds(screen)
        engine.updateSettings(PetSettings(sizeDp = 36))
        return engine
    }

    private fun runUntil(engine: PetEngine, now: LongArray, maxMs: Long, done: (PetRenderSnapshot) -> Boolean): PetRenderSnapshot {
        val end = now[0] + maxMs
        var snap = engine.tick(now[0])
        while (now[0] < end && !done(snap)) {
            now[0] += 16L
            snap = engine.tick(now[0])
        }
        return snap
    }

    private fun start(id: String, hour: Int = 15): Pair<PetEngine, LongArray> {
        val now = longArrayOf(60_000L)
        val engine = newEngine({ now[0] }, hour)
        runUntil(engine, now, 2_000L) { false }
        engine.executeQuickCommand(PetQuickCommand.TestSeat(id))
        return engine to now
    }

    @Test
    fun petDimsOrBrightensTheFloorLamp() {
        val (engine, now) = start(RoomBehaviors.LAMP_ADJUST)
        val snap = runUntil(engine, now, 20_000L) { it.zoneOverlay.room?.lampLevel != 2 }
        assertEquals(PetRoom.LIVING, snap.zoneOverlay.room?.room)
        assertNotEquals("lamp changed", 2, snap.zoneOverlay.room?.lampLevel)
    }

    @Test
    fun ovenGlowsUntilThePetTakesTheFoodOut() {
        val (engine, now) = start(RoomBehaviors.OVEN_ON)
        val on = runUntil(engine, now, 20_000L) { it.zoneOverlay.room?.ovenOn == true }
        assertEquals(PetRoom.KITCHEN, on.zoneOverlay.room?.room)
        assertTrue("oven on", on.zoneOverlay.room!!.ovenOn)
        val chore = runUntil(engine, now, 90_000L) { it.activeBehaviorId == RoomBehaviors.OVEN_OFF }
        assertEquals(RoomBehaviors.OVEN_OFF, chore.activeBehaviorId)
        val off = runUntil(engine, now, 10_000L) { it.zoneOverlay.room?.ovenOn == false }
        assertFalse("food is out, oven off", off.zoneOverlay.room!!.ovenOn)
    }

    @Test
    fun fridgeStaysOpenUntilThePetClosesIt() {
        val (engine, now) = start(RoomBehaviors.KITCHEN_FRIDGE)
        runUntil(engine, now, 20_000L) { it.activeBehaviorId == RoomBehaviors.KITCHEN_FRIDGE }
        val after = runUntil(engine, now, 20_000L) { it.activeBehaviorId != RoomBehaviors.KITCHEN_FRIDGE }
        assertTrue("still open after the snack",
            after.zoneOverlay.room!!.furniture.first { it.piece == RoomFurniture.FRIDGE }.open)
        runUntil(engine, now, 90_000L) { it.activeBehaviorId == RoomBehaviors.FRIDGE_CLOSE }
        val closed = runUntil(engine, now, 10_000L) { s ->
            s.zoneOverlay.room?.furniture?.firstOrNull { it.piece == RoomFurniture.FRIDGE }?.open == false
        }
        assertFalse(closed.zoneOverlay.room!!.furniture.first { it.piece == RoomFurniture.FRIDGE }.open)
    }

    @Test
    fun petSwitchesTheNightLightOn() {
        val (engine, now) = start(RoomBehaviors.NIGHT_LIGHT_ON, hour = 21)
        val snap = runUntil(engine, now, 20_000L) { it.zoneOverlay.room?.nightLight == true }
        assertEquals(PetRoom.BEDROOM, snap.zoneOverlay.room?.room)
        assertTrue(snap.zoneOverlay.room!!.nightLight)
    }

    @Test
    fun cuddlingInBedTucksThePetInUnderTheBlanket() {
        val (engine, now) = start(BehaviorRooms.ROOM_BED_CUDDLE)
        runUntil(engine, now, 20_000L) { it.activeBehaviorId == BehaviorRooms.ROOM_BED_CUDDLE && it.seatClip != null }
        val snap = runUntil(engine, now, 2_000L) { it.zoneOverlay.room?.blanket != null }
        val blanket = snap.zoneOverlay.room?.blanket
        assertNotNull("blanket pulled up", blanket)
        val clip = snap.seatClip!!
        assertEquals("pet hidden below the blanket edge", blanket!!.topY, clip.topPx, 0.5f)
        assertTrue(blanket.topY < engine.statusBarFloorY())
    }

    @Test
    fun readingAtTheTableAndSmokingOnTheBalconyLiveInTheirRooms() {
        assertEquals(setOf(PetRoom.KITCHEN), BehaviorRooms.roomsOf(RoomBehaviors.TABLE_READ))
        assertEquals(setOf(PetRoom.BALCONY), BehaviorRooms.roomsOf(RoomBehaviors.BALCONY_SMOKE))
        assertEquals(FurnitureSeats.STOOL, FurnitureSeats.forBehavior(RoomBehaviors.TABLE_READ))
        assertFalse("chores are never picked at random", BehaviorRooms.CHORES.isEmpty())
        val (engine, now) = start(RoomBehaviors.BALCONY_SMOKE)
        val snap = runUntil(engine, now, 20_000L) { it.activeBehaviorId == RoomBehaviors.BALCONY_SMOKE }
        assertEquals(PetRoom.BALCONY, snap.zoneOverlay.room?.room)
    }

    /** Audit 10: TV, wardrobe and towel shelf at the far left are destinations; the pet stands beside, not in front. */
    @Test
    fun petUsesTvWardrobeAndTowelShelf() {
        listOf(
            Triple(RoomBehaviors.TV_ZAP, RoomFurniture.TV_LOWBOARD, 15),
            Triple(RoomBehaviors.WARDROBE_TRY_ON, RoomFurniture.WARDROBE, 21),
            Triple(RoomBehaviors.TOWEL_DRY, RoomFurniture.TOWELS, 8)
        ).forEach { (id, piece, hour) ->
            val (engine, now) = start(id, hour)
            val there = runUntil(engine, now, 8_000L) { it.activeBehaviorId == id && it.state == PetState.LIVING_ROOM_ACTIVITY }
            assertEquals("$id starts", id, there.activeBehaviorId)
            val room = there.zoneOverlay.room!!
            assertEquals(piece.room, room.room)
            val placed = room.furniture.first { it.piece == piece }
            assertTrue("$piece in use", placed.inUse)
            val right = placed.x + placed.widthUnits * room.unit
            assertTrue("$id: stands right of the $piece", there.xPx in right - 4f * room.unit..right + room.unit)
            assertEquals("$id: looks at it", PetDirection.LEFT, there.direction)
            val after = runUntil(engine, now, 20_000L) { it.activeBehaviorId != id }
            assertNotEquals("$id ends", id, after.activeBehaviorId)
        }
    }

    @Test
    fun tvLightsUpWhenThePetReachesTheSwitch() {
        val (engine, now) = start(RoomBehaviors.TV_ZAP)
        fun PetRenderSnapshot.tvOn() = zoneOverlay.room!!.furniture.first { it.piece == RoomFurniture.TV_LOWBOARD }.open
        val there = runUntil(engine, now, 8_000L) { it.activeBehaviorId == RoomBehaviors.TV_ZAP && it.state == PetState.LIVING_ROOM_ACTIVITY }
        assertFalse("still dark while it reaches up", there.tvOn())
        assertTrue("on after the switch", runUntil(engine, now, 1_200L) { it.tvOn() }.tvOn())
        assertFalse("couch is not in use", engine.tick(now[0]).zoneOverlay.room!!.furniture.first { it.piece == RoomFurniture.SOFA }.inUse)
        assertFalse("off again afterwards", runUntil(engine, now, 20_000L) { it.activeBehaviorId != RoomBehaviors.TV_ZAP }.tvOn())
    }

    @Test
    fun newActivitiesAreOnlyPickedInTheirRoom() {
        listOf(RoomBehaviors.TV_ZAP to PetRoom.LIVING, RoomBehaviors.WARDROBE_TRY_ON to PetRoom.BEDROOM,
            RoomBehaviors.TOWEL_DRY to PetRoom.BATH).forEach { (id, home) ->
            PetRoom.entries.forEach { room -> assertEquals("$id in $room", room == home, BehaviorRooms.allows(id, room)) }
            val director = BehaviorDirector(Random(3))
            val picked = (0 until 300).mapNotNull { i ->
                director.pickNextCameraBehavior(
                    nowMs = 1_000_000L + i * 60_000L, timeSlot = TimeOfDaySlot.DAYTIME, hasCameraCutout = true,
                    allowMicroAndRare = true, allow = { BehaviorRooms.allows(it, home) }, weightOf = BehaviorRooms::weightScale
                )?.id
            }
            assertTrue("$id happens on its own", picked.count { it == id } in 3..90)
        }
    }
}
