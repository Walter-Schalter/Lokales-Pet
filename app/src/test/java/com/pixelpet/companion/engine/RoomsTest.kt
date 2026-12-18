package com.pixelpet.companion.engine

import com.pixelpet.companion.behaviors.BehaviorRegistry
import com.pixelpet.companion.behaviors.RoomBehaviors
import com.pixelpet.companion.sprites.RoomSprites
import com.pixelpet.companion.state.AppCategory
import com.pixelpet.companion.state.PetSettings
import com.pixelpet.companion.triggers.TriggerEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/** Roadmap point 7: rooms instead of floor items. */
class RoomsTest {

    // ---------------------------------------------------------------- furniture & sprites

    @Test
    fun spritesMatchFurnitureSizesOnEveryLevel() {
        for (piece in RoomFurniture.entries) {
            for (level in 0..RoomFurniture.MAX_LEVEL) {
                val rows = RoomSprites.rows(piece, level)
                assertEquals("$piece L$level height", piece.heightPx, rows.size)
                rows.forEach { assertEquals("$piece L$level width", piece.widthPx, it.length) }
                assertTrue("pet-size furniture", piece.heightPx in 5..16)
                RoomSprites.pixels(piece, level).forEach { assertTrue(it.ch != '.') }
            }
        }
        val open = RoomSprites.rows(RoomFurniture.FRIDGE, 0, open = true)
        assertEquals(RoomFurniture.FRIDGE.heightPx, open.size)
        open.forEach { assertEquals(RoomFurniture.FRIDGE.widthPx, it.length) }
    }

    @Test
    fun everyRoomHasThreeOrFourPiecesAndUpgradesReachEveryPiece() {
        for (room in PetRoom.entries) assertTrue("$room", RoomFurniture.of(room).size in 3..4)
        val steps = RoomFurniture.MAX_UPGRADE_STEPS
        for (piece in RoomFurniture.entries) {
            assertEquals(0, RoomFurniture.levelFor(piece, 0))
            assertEquals(RoomFurniture.MAX_LEVEL, RoomFurniture.levelFor(piece, steps))
        }
        // Every piece reaches level 1 before any piece reaches level 2.
        val half = RoomFurniture.entries.size
        RoomFurniture.entries.forEach { assertEquals(1, RoomFurniture.levelFor(it, half)) }
    }

    @Test
    fun layoutIsRightAlignedFixedAndNeverPushedAround() {
        val unit = 4.5f
        val placed = RoomLayout.place(PetRoom.LIVING, 216f, 488f, 216f, unit)
        assertEquals(listOf(RoomFurniture.PLANT, RoomFurniture.TV, RoomFurniture.JAR, RoomFurniture.SOFA), placed.map { it.piece })
        assertEquals(488f - RoomLayout.CAMERA_MARGIN_UNITS * unit, placed.last().right, 0.01f)
        for (i in 1 until placed.size) assertTrue(placed[i].x >= placed[i - 1].right)
        // Notification icons on the left: the leftmost pieces go away, the others stay where they were.
        val crowded = RoomLayout.place(PetRoom.LIVING, 216f, 488f, 300f, unit)
        assertTrue(crowded.size < placed.size)
        crowded.forEach { c -> assertEquals(placed.first { it.piece == c.piece }.x, c.x, 0.01f) }
        crowded.forEach { assertTrue(it.x >= 300f) }
        assertTrue(RoomLayout.place(PetRoom.BATH, 0f, 0f, 0f, unit).isEmpty())
    }

    // ---------------------------------------------------------------- room choice

    private fun choose(h: Int, m: Int, wake: Int? = null, bed: Int? = null, app: AppCategory = AppCategory.GENERAL,
                       weather: WeatherCondition = WeatherCondition.NEUTRAL, day: Int = 0) =
        RoomPlanner.choose(RoomPlanner.Input(h, m, wake, bed, app, weather, day))

    @Test
    fun plannerFollowsTimeHabitsAppAndWeather() {
        assertEquals(PetRoom.LIVING, choose(15, 30).room)
        assertEquals(PetRoom.KITCHEN, choose(15, 30, app = AppCategory.FOOD_DELIVERY).room)
        assertEquals(RoomPlanner.Reason.APP, choose(23, 0, app = AppCategory.PORTRAIT_VIDEO).reason)
        assertEquals(PetRoom.LIVING, choose(23, 0, app = AppCategory.PORTRAIT_VIDEO).room)
        // Evening: bedroom 45 min before the usual phone-away time (learned 23:30), not before.
        assertEquals(PetRoom.BEDROOM, choose(22, 50, bed = 23 * 60 + 30).room)
        assertFalse(choose(22, 30, bed = 23 * 60 + 30).room == PetRoom.BEDROOM)
        assertEquals(PetRoom.BEDROOM, choose(1, 30).room)
        // Morning around the learned wake time (7:30): bath, then kitchen.
        assertEquals(PetRoom.BATH, choose(7, 25, wake = 7 * 60 + 30).room)
        assertEquals(RoomPlanner.Reason.MORNING, choose(7, 25, wake = 7 * 60 + 30).reason)
        assertEquals(PetRoom.KITCHEN, choose(8, 0, wake = 7 * 60 + 30).room)
        assertEquals(PetRoom.KITCHEN, choose(12, 20).room)
        // Sunny afternoon: the balcony now and then, never at night.
        val sunny = (10 * 60 until 18 * 60 step 10).map { choose(it / 60, it % 60, weather = WeatherCondition.CLEAR_SUN).room }
        assertTrue(PetRoom.BALCONY in sunny)
        assertTrue(PetRoom.LIVING in sunny)
        assertFalse(choose(3, 0, weather = WeatherCondition.CLEAR_SUN).room == PetRoom.BALCONY)
    }

    @Test
    fun balconyChoiceIsStableWithinItsBlock() {
        for (day in 0 until 5) {
            var changes = 0
            var prev: PetRoom? = null
            for (min in 13 * 60 until 17 * 60) {
                val r = choose(min / 60, min % 60, weather = WeatherCondition.CLEAR_SUN, day = day).room
                if (prev != null && r != prev) changes++
                prev = r
            }
            assertTrue("day $day changes=$changes", changes <= 4)
        }
    }

    @Test
    fun behaviorsLiveInTheirRooms() {
        assertTrue(BehaviorRooms.allows("lr_cooking", PetRoom.KITCHEN))
        assertFalse(BehaviorRooms.allows("lr_cooking", PetRoom.BEDROOM))
        assertTrue(BehaviorRooms.allows("act_morning_brush_teeth", PetRoom.BATH))
        assertFalse(BehaviorRooms.allows("weather_rain_umbrella_blue", PetRoom.LIVING))
        assertTrue(BehaviorRooms.allows("weather_rain_umbrella_blue", PetRoom.BALCONY))
        assertTrue("weather at the lookout", BehaviorRooms.allows("weather_rain_umbrella_blue", null))
        assertFalse(BehaviorRooms.allows("lr_cooking", null))
        assertTrue("untagged runs everywhere", BehaviorRooms.allows("idle_ladybug_encounter", PetRoom.BATH))
        // Without a home zone nothing changes, except that room-only behaviors never run.
        assertTrue(BehaviorRooms.allows("lr_cooking", null, roomsActive = false))
        assertFalse(BehaviorRooms.allows(RoomBehaviors.BATH_FOAM, null, roomsActive = false))
        // Every tagged id exists.
        val ids = BehaviorRegistry.ALL.map { it.id }.toSet()
        listOf(RoomBehaviors.BATH_FOAM, RoomBehaviors.KITCHEN_FRIDGE, RoomBehaviors.BALCONY_DECKCHAIR, RoomBehaviors.ROOM_ARRIVE_LOOK)
            .forEach { assertTrue(it, it in ids) }
    }

    // ---------------------------------------------------------------- room door

    private val doorGeometry = RoomDoorAnimator.Geometry(
        restX = 380f, anchorY = 2f, floorY = 110f, petSize = 108f, homeMinX = 216f,
        holeLeft = 500f, holeRight = 580f, holeBottom = 110f
    )

    @Test
    fun doorIsOnlyLeftOfTheCameraAndPetComesBackThroughIt() {
        val anim = RoomDoorAnimator(PetRoom.LIVING, PetRoom.BEDROOM, doorGeometry, 0L)
        assertTrue(anim.doorRight <= 500f)
        var switched = 0
        var prevNew = false
        var t = 0L
        var dust = 0
        while (t <= anim.totalMs) {
            val f = anim.frame(t)
            f.door?.let { assertTrue("door left of the hole", it.rightPx <= 500f && it.leftPx >= 216f) }
            assertTrue("hole always clipped", f.clip.leftPx <= 500f && f.clip.rightPx >= 580f && f.clip.bottomPx >= 110f)
            if (f.showNewRoom && !prevNew) switched++
            prevNew = f.showNewRoom
            if (anim.takeDustCue(t)) dust++
            t += 16L
        }
        assertEquals(1, switched)
        assertEquals(1, dust)
        assertTrue(anim.isDone(anim.totalMs))
        assertEquals(anim.standX, anim.frame(anim.totalMs).x, 0.01f)
        assertTrue(anim.standX >= 216f)
    }

    // ---------------------------------------------------------------- engine

    private val screen = PetScreenBounds(
        widthPx = 1080, heightPx = 2400, density = 3f, safeTopPx = 110, safeBottomPx = 132,
        cameraCutoutLeftPx = 500, cameraCutoutRightPx = 580, cameraCutoutBottomPx = 110, hasCameraCutout = true
    )

    private fun engine(now: LongArray, hour: Int = 15): PetEngine {
        val e = PetEngine(
            clockMs = { now[0] },
            timeOfDayProvider = { hour to 30 },
            dateProvider = { LocalDate.of(2026, 5, 12) },
            director = BehaviorDirector(Random(11)),
            random = Random(11),
            epochClockMs = { 1_800_000_000_000L + now[0] }
        )
        e.updateScreenBounds(screen)
        e.updateSettings(PetSettings(sizeDp = 36))
        return e
    }

    @Test
    fun testRunChangesTheRoomThroughOneDoorAndStaysAWhile() {
        val now = longArrayOf(10_000L)
        val e = engine(now)
        repeat(20) { now[0] += 16L; e.tick(now[0]) }
        assertEquals(PetRoom.LIVING, e.tick(now[0]).zoneOverlay.room?.room)

        e.executeQuickCommand(PetQuickCommand.TestRoom(PetRoom.BEDROOM))
        var sawDoor = false
        var rooms = mutableListOf<PetRoom>()
        repeat(800) {
            now[0] += 16L
            val snap = e.tick(now[0])
            CameraSafety.assertOffHole(snap)
            snap.zoneOverlay.room?.let { r ->
                if (rooms.lastOrNull() != r.room) rooms += r.room
                r.door?.let { d ->
                    sawDoor = true
                    assertTrue("only the left door", d.rightPx <= 500f)
                }
            }
            assertTrue("no crossing door during a room change", snap.zoneOverlay.door == null || !sawDoor)
        }
        assertTrue("door shown", sawDoor)
        assertEquals(listOf(PetRoom.LIVING, PetRoom.BEDROOM), rooms)

        // 15:30 wants the living room again, but not before the minimum stay.
        val until = now[0] + PetEngine.MIN_ROOM_DWELL_MS - 60_000L
        while (now[0] < until) {
            now[0] += 200L
            assertEquals(PetRoom.BEDROOM, e.tick(now[0]).zoneOverlay.room?.room)
        }
        var back = false
        val deadline = now[0] + 30L * 60_000L
        var step = 0
        while (now[0] < deadline && !back) {
            now[0] += 100L
            step++
            // Someone keeps unlocking the phone, so the pet wakes up again (a sleeping pet does not change rooms).
            if (step % 900 == 0) e.onTrigger(TriggerEvent.UnlockPresent)
            back = e.tick(now[0]).zoneOverlay.room?.room == PetRoom.LIVING
        }
        assertTrue("goes back to the living room later", back)
    }

    @Test
    fun screenOffForAWhileSnapsToTheWantedRoom() {
        val now = longArrayOf(10_000L)
        val e = engine(now)
        e.tick(now[0])
        e.executeQuickCommand(PetQuickCommand.TestRoom(PetRoom.BALCONY))
        repeat(400) { now[0] += 16L; e.tick(now[0]) }
        e.onTrigger(TriggerEvent.ScreenPowerChanged(false))
        now[0] += PetEngine.ROOM_SNAP_AFTER_OFF_MS + 1_000L
        e.onTrigger(TriggerEvent.ScreenPowerChanged(true))
        now[0] += 16L
        assertEquals(PetRoom.LIVING, e.tick(now[0]).zoneOverlay.room?.room)
    }

    @Test
    fun noRoomsWithoutRoomForTheDoor() {
        val now = longArrayOf(10_000L)
        val e = engine(now)
        e.updateScreenBounds(screen.copy(cameraCutoutLeftPx = 0, cameraCutoutRightPx = 0, hasCameraCutout = false))
        assertEquals(null, e.tick(now[0]).zoneOverlay.room)
        assertNotNull(engine(now).tick(now[0]).zoneOverlay.room)
    }
}
