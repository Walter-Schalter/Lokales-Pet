package com.pixelpet.companion.engine

import com.pixelpet.companion.sprites.PetPalette
import com.pixelpet.companion.sprites.RoomPalette
import com.pixelpet.companion.sprites.RoomSprites
import com.pixelpet.companion.state.PetSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/** Dec. 2026: muted furniture without black outlines, and the pet sits / lies in its furniture. */
class SeatTest {

    @Test
    fun furnitureIsMutedWithoutBlackOutlinesAndDarkerThanThePet() {
        RoomFurniture.entries.forEach { piece ->
            for (level in 0..RoomFurniture.MAX_LEVEL) {
                val chars = RoomSprites.rows(piece, level, open = true).joinToString("").toSet()
                assertTrue("$piece L$level uses room colours only: $chars", RoomPalette.VALID_CHARS.containsAll(chars))
            }
        }
        RoomPalette.allColors().forEach { c ->
            assertTrue("no black: ${Integer.toHexString(c)}", RoomPalette.luminance(c) > 40f)
            assertTrue("darker than the pet: ${Integer.toHexString(c)}", RoomPalette.isDarkerThanPet(c))
        }
        // muted: clearly less saturated than the pet's accent colours
        fun sat(c: Int): Int {
            val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
            return maxOf(r, g, b) - minOf(r, g, b)
        }
        assertTrue(sat(RoomPalette.charToColor('R')) < sat(PetPalette.WARM_RED))
        assertTrue(sat(RoomPalette.charToColor('Y')) < sat(PetPalette.HONEY_YELLOW))
        assertTrue(sat(RoomPalette.charToColor('O')) < sat(PetPalette.WARM_ORANGE))
        // the TV glows only while it is on
        assertTrue(RoomSprites.rows(RoomFurniture.TV_LOWBOARD, 0, open = true) != RoomSprites.rows(RoomFurniture.TV_LOWBOARD, 0))
    }

    @Test
    fun seatsSitOnTheirPieceInTheirRoom() {
        FurnitureSeats.all.forEach { seat ->
            assertTrue("$seat centre on the piece", seat.centerPx in 0..seat.piece.widthPx)
            assertTrue("$seat height ≤ piece", seat.heightPx <= seat.piece.heightPx)
            assertTrue("$seat front ≤ piece", seat.frontPx <= seat.piece.heightPx)
            assertTrue("$seat piece placed in its room",
                RoomCompositions.of(seat.piece.room).slots.any { it.piece == seat.piece })
        }
        assertEquals(RoomFurniture.BED, FurnitureSeats.SLEEP.piece)
        assertEquals(true, FurnitureSeats.forBehavior(BehaviorRooms.ROOM_SOFA_TV)?.faceLeft)
        // the TV stands left of the couch, so facing left means watching it
        val living = RoomCompositions.of(PetRoom.LIVING).slots
        assertTrue(living.first { it.piece == RoomFurniture.TV_LOWBOARD }.x < living.first { it.piece == RoomFurniture.SOFA }.x)
        assertNull(FurnitureSeats.forBehavior("lr_cooking"))
    }

    @Test
    fun lowStatusBarHidesThePetBehindTheFrontTallOneLiftsIt() {
        val sofa = FurnitureSeats.SOFA
        val low = FurnitureSeats.place(sofa, unit = 4f, floorY = 116f, maxLiftPx = 2f)
        assertEquals(2f, low.liftPx, 0.01f)
        assertEquals(116f - sofa.frontPx * 4f, low.hideBelowY!!, 0.01f)
        val tall = FurnitureSeats.place(sofa, unit = 4f, floorY = 200f, maxLiftPx = 100f)
        assertEquals(sofa.heightPx * 4f, tall.liftPx, 0.01f)
        assertNull("lifted onto the seat: nothing to hide", tall.hideBelowY)
        assertNull(FurnitureSeats.place(FurnitureSeats.STOOL, 4f, 116f, 0f).hideBelowY)
    }

    // ------------------------------------------------------------------ engine

    private val screen = PetScreenBounds(
        widthPx = 1080,
        heightPx = 2400,
        density = 3f,
        safeTopPx = 110,
        safeBottomPx = 132,
        cameraCutoutLeftPx = 500,
        cameraCutoutRightPx = 580,
        cameraCutoutBottomPx = 110,
        hasCameraCutout = true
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

    @Test
    fun watchingTvSitsInTheCouchFacingTheGlowingTv() {
        val now = longArrayOf(60_000L)
        val engine = newEngine({ now[0] })
        runUntil(engine, now, 2_000L) { false }
        engine.executeQuickCommand(PetQuickCommand.TestSeat(BehaviorRooms.ROOM_SOFA_TV))
        val snap = runUntil(engine, now, 20_000L) { it.activeBehaviorId == BehaviorRooms.ROOM_SOFA_TV && it.seatClip != null }
        assertEquals(BehaviorRooms.ROOM_SOFA_TV, snap.activeBehaviorId)
        assertNotNull(snap.seatClip)
        val clip = snap.seatClip!!
        val room = snap.zoneOverlay.room!!
        assertEquals(PetRoom.LIVING, room.room)
        val sofa = room.furniture.first { it.piece == RoomFurniture.SOFA }
        assertEquals(sofa.x, clip.leftPx, 0.01f)
        assertTrue("front of the couch covers the pet's legs", clip.topPx < engine.statusBarFloorY())
        assertTrue("pet sits on the couch", snap.xPx + 54f > clip.leftPx && snap.xPx + 54f < clip.rightPx)
        assertEquals(PetDirection.LEFT, snap.direction)
        assertEquals(0f, snap.shadowScale, 0.001f)
        assertTrue("TV is on", room.furniture.first { it.piece == RoomFurniture.TV_LOWBOARD }.open)
        CameraSafety.assertOffHole(engine.currentSnapshot(now[0]))
    }

    @Test
    fun napIsAlwaysInBed() {
        val now = longArrayOf(60_000L)
        val engine = newEngine({ now[0] })
        runUntil(engine, now, 2_000L) { false }
        assertEquals(PetRoom.LIVING, engine.tick(now[0]).zoneOverlay.room?.room)
        engine.executeQuickCommand(PetQuickCommand.ToggleNap)
        val snap = runUntil(engine, now, 60_000L) { it.state == PetState.NAP_SLEEPING && it.seatClip != null }
        assertEquals(PetState.NAP_SLEEPING, snap.state)
        assertEquals("walked through the room door into the bedroom", PetRoom.BEDROOM, snap.zoneOverlay.room?.room)
        val bed = snap.zoneOverlay.room!!.furniture.first { it.piece == RoomFurniture.BED }
        assertEquals(bed.x, snap.seatClip!!.leftPx, 0.01f)
        assertTrue("no pixel pillow prop in a real bed", snap.appearance.prop != PetProp.PIXEL_PILLOW)
    }
}
