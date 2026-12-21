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

    /** Runs [minutes] of idle life; returns own furniture activities as id → pieces visible at that moment. */
    private fun ownFurnitureActivities(icons: Int, minutes: Int, hour: Int): List<Pair<String, Set<RoomFurniture>>> {
        val now = longArrayOf(60_000L)
        val engine = newEngine({ now[0] }, hour)
        engine.updateNotificationPackages((1..icons).map { "app.n$it" }.toSet())
        runUntil(engine, now, 20_000L) { false }
        val seen = mutableListOf<Pair<String, Set<RoomFurniture>>>()
        var last: String? = null
        val end = now[0] + minutes * 60_000L
        while (now[0] < end) {
            now[0] += 100L
            // Somebody uses the phone now and then, so the pet does not fall asleep.
            if (now[0] % 120_000L == 0L) engine.onTrigger(com.pixelpet.companion.triggers.TriggerEvent.ScrollActivity)
            val snap = engine.tick(now[0])
            val id = snap.activeBehaviorId
            val room = snap.zoneOverlay.room
            if (id != last && id != null && room != null) seen += id to room.furniture.map { it.piece }.toSet()
            last = id
        }
        return seen
    }

    @Test
    fun activitiesNeedTheirFurnitureToBeVisible() {
        // Without icons the TV is there and gets used ...
        val free = ownFurnitureActivities(icons = 0, minutes = 90, hour = 15)
        assertTrue("watches TV when it is there", free.any { it.first in FurnitureSeats.TV_BEHAVIORS })
        // ... with icons the TV is hidden: no watching TV, but a visible couch is still used.
        for (icons in 1..2) {
            val seen = ownFurnitureActivities(icons, minutes = 90, hour = 15)
            assertTrue("something is hidden", seen.any { RoomFurniture.TV_LOWBOARD !in it.second })
            seen.forEach { (id, visible) ->
                if (id in FurnitureSeats.TV_BEHAVIORS) assertTrue("$id without TV", RoomFurniture.TV_LOWBOARD in visible)
                val seat = FurnitureSeats.forBehavior(id)?.piece ?: return@forEach
                assertTrue("$id without $seat", seat in visible)
            }
            // One icon hides only the TV, two also hide the couch (this screen's zone is narrow).
            if (seen.all { RoomFurniture.SOFA in it.second }) {
                assertTrue("visible couch still used", seen.any { FurnitureSeats.forBehavior(it.first)?.piece == RoomFurniture.SOFA })
            } else {
                assertEquals("couch hidden", 2, icons)
            }
        }
    }

    @Test
    fun firstSleepFrameAlreadyHasTheBlanket() {
        val now = longArrayOf(60_000L)
        val engine = newEngine({ now[0] })
        runUntil(engine, now, 2_000L) { false }
        assertNull("no blanket while awake", engine.tick(now[0]).zoneOverlay.room?.blanket)
        engine.executeQuickCommand(PetQuickCommand.ToggleNap)
        // Sleep stops the render loop, so the very first frame has to be complete.
        val snap = runUntil(engine, now, 60_000L) { it.state == PetState.NAP_SLEEPING }
        assertEquals(PetState.NAP_SLEEPING, snap.state)
        val blanket = snap.zoneOverlay.room?.blanket
        assertNotNull("blanket in the first sleep frame", blanket)
        assertEquals("pet hidden from the blanket edge on", blanket!!.topY, snap.seatClip!!.topPx, 0.5f)
        // Awake again: gone in the same frame.
        engine.executeQuickCommand(PetQuickCommand.ToggleNap)
        now[0] += 16L
        val awake = engine.tick(now[0])
        if (awake.state != PetState.NAP_SLEEPING) assertNull(awake.zoneOverlay.room?.blanket)
    }
}
