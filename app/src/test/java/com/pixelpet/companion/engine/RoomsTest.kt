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
    fun spritesMatchTheSizeTableOnEveryLevel() {
        for (piece in RoomFurniture.entries) {
            for (level in 0..RoomFurniture.MAX_LEVEL) {
                val rows = RoomSprites.rows(piece, level)
                assertEquals("$piece L$level height", piece.heightPx, rows.size)
                rows.forEach { assertEquals("$piece L$level width", piece.widthPx, it.length) }
                // the top and bottom rows are used: the drawn size really is the table size
                assertTrue("$piece L$level bottom row", rows.last().any { it != '.' })
                assertTrue("$piece L$level top row", rows.first().any { it != '.' })
            }
            if (!piece.seasonal) assertTrue("$piece gets nicer", RoomSprites.rows(piece, 0) != RoomSprites.rows(piece, 2))
        }
        val open = RoomSprites.rows(RoomFurniture.FRIDGE, 0, open = true)
        assertEquals(RoomFurniture.FRIDGE.heightPx, open.size)
        assertTrue(open != RoomSprites.rows(RoomFurniture.FRIDGE, 0))
        assertEquals("8 finds × 3 cells fit into the jar", 24, RoomSprites.JAR_CELLS.size)
    }

    /** The pet is knee-high to a person: sizes relative to one pet (24 sprite px). */
    @Test
    fun furnitureScaleMatchesThePet() {
        val pet = RoomFurniture.PET_UNITS.toFloat()
        fun w(p: RoomFurniture) = p.widthPx / pet
        fun h(p: RoomFurniture) = p.heightPx / pet
        fun seat(p: RoomFurniture) = p.surfacePx / pet
        assertTrue("couch 2–2.5 pets long", w(RoomFurniture.SOFA) in 2f..2.5f)
        assertTrue("couch seat ~½ pet", seat(RoomFurniture.SOFA) in 0.4f..0.6f)
        assertTrue("TV on its low board below the pet", h(RoomFurniture.TV_LOWBOARD) < 1f)
        assertTrue("tall palm ≥ pet", h(RoomFurniture.PALM) >= 1f)
        assertTrue("floor lamp taller than the pet", h(RoomFurniture.FLOOR_LAMP) > 1f)
        assertTrue("fridge ≥ pet", h(RoomFurniture.FRIDGE) >= 1f)
        assertTrue("stove ≥ pet", h(RoomFurniture.STOVE) >= 1f)
        assertTrue("wardrobe ≥ pet", h(RoomFurniture.WARDROBE) >= 1f)
        assertTrue("bed ~2 pets long", w(RoomFurniture.BED) in 1.8f..2.5f)
        assertTrue("mattress ~½ pet", seat(RoomFurniture.BED) in 0.35f..0.6f)
        assertTrue("bathtub ~2 pets long", w(RoomFurniture.BATHTUB) in 1.6f..2.2f)
        assertTrue("tub rim ~½ pet", seat(RoomFurniture.BATHTUB) in 0.4f..0.6f)
        assertTrue("table top ~½ pet", seat(RoomFurniture.TABLE) in 0.4f..0.6f)
        assertTrue("nightstand lamp below the pet", h(RoomFurniture.NIGHT_LAMP) < 1f)
        assertTrue("deckchair low", seat(RoomFurniture.DECKCHAIR) < 0.4f)
        assertTrue("jar stands on a side table at seat height", seat(RoomFurniture.JAR) in 0.4f..0.6f)
        assertTrue("side table with jar below the pet", h(RoomFurniture.JAR) < 1f)
        assertTrue("towel shelf low, no tall stand", h(RoomFurniture.TOWELS) < 0.6f)
    }

    @Test
    fun compositionHasAnchorGroupsDepthWalkwayAndOneWallElement() {
        for (room in PetRoom.entries) {
            val comp = RoomCompositions.of(room)
            val pieces = comp.slots.filter { it.piece.kind == FurnitureKind.PIECE }
            val decor = comp.slots.filter { it.piece.kind == FurnitureKind.DECOR }
            assertTrue("$room 3–4 pieces", pieces.size in 3..4)
            assertEquals("$room all furniture placed once", RoomFurniture.of(room).toSet(), comp.slots.map { it.piece }.toSet())
            assertEquals("$room anchor = widest piece", comp.anchor, pieces.maxBy { it.piece.widthPx }.piece)
            assertTrue("$room different heights", pieces.map { it.piece.heightPx }.toSet().size >= 3)
            assertEquals("$room one wall element", 1, decor.count { it.dy > 0 || it.piece == RoomFurniture.RAILING })
            assertTrue("$room fits the left zone", comp.widthUnits <= 84)
            assertTrue("$room has groups that can move apart", comp.groupCount >= 2)
            // depth: at least one pair of pieces overlaps a little (never more than a quarter of the smaller one)
            val sorted = pieces.sortedBy { it.x }
            val overlaps = sorted.zipWithNext().map { (a, b) -> a.x + a.piece.widthPx - b.x }
            assertTrue("$room slight overlap", overlaps.any { it in 1..4 })
            overlaps.zip(sorted.zipWithNext()).forEach { (o, ab) ->
                assertTrue("$room overlap too big", o <= minOf(ab.first.piece.widthPx, ab.second.piece.widthPx) / 4)
            }
            assertTrue("$room walkway gap", overlaps.any { -it >= 8 })
            // a rug lies under the bed / couch
            val anchor = comp.slots.first { it.piece == comp.anchor }
            comp.slots.filter { it.piece == RoomFurniture.LIVING_RUG || it.piece == RoomFurniture.BED_RUG }.forEach { rug ->
                val overlap = minOf(rug.x + rug.piece.widthPx, anchor.x + anchor.piece.widthPx) - maxOf(rug.x, anchor.x)
                assertTrue("$room rug under the anchor", overlap >= anchor.piece.widthPx * 3 / 4)
                assertTrue("rug is drawn first", comp.slots.indexOf(rug) < comp.slots.indexOf(anchor))
            }
            // wall decoration starts above the seat / mattress / rim of what stands in front of it (the mirror is the sink's own)
            decor.filter { it.dy > 0 }.forEach { wall ->
                pieces.filter { it.x < wall.x + wall.piece.widthPx && wall.x < it.x + it.piece.widthPx && it.piece != RoomFurniture.SINK }
                    .forEach {
                        val top = if (it.piece.surfacePx > 0) it.piece.surfacePx else it.piece.heightPx
                        assertTrue("$room ${wall.piece} above ${it.piece}", wall.dy >= top)
                    }
            }
        }
        assertTrue(listOf(PetRoom.LIVING, PetRoom.BEDROOM).all { r -> RoomCompositions.of(r).slots.any { it.piece.name.endsWith("RUG") } })
    }

    @Test
    fun upgradesReachEveryPieceOneLevelAtATime() {
        val steps = RoomFurniture.MAX_UPGRADE_STEPS
        val permanent = RoomFurniture.entries.filter { !it.seasonal }
        assertEquals("saved upgrade steps keep their meaning", 48, steps)
        for (piece in permanent) {
            assertEquals(0, RoomFurniture.levelFor(piece, 0))
            assertEquals(RoomFurniture.MAX_LEVEL, RoomFurniture.levelFor(piece, steps))
        }
        val half = permanent.size
        permanent.forEach { assertEquals(1, RoomFurniture.levelFor(it, half)) }
        // the first upgrades go to the anchors, one room after another
        val firstFive = (1..5).map { RoomFurniture.pieceForStep(it)!! }
        assertEquals(PetRoom.entries.toSet(), firstFive.map { it.room }.toSet())
        firstFive.forEach { assertEquals(RoomCompositions.of(it.room).anchor, it) }
    }

    @Test
    fun layoutUsesThePetScaleRightAlignedAndNeverPushesPieces() {
        val unit = 4.5f
        val wide = RoomLayout.place(PetRoom.LIVING, 0f, 488f, 0f, unit, maxHeightPx = 200f)
        assertEquals("pet scale when there is room", unit, wide.unit, 0.001f)
        val comp = RoomCompositions.of(PetRoom.LIVING)
        assertEquals(488f - RoomLayout.RIGHT_MARGIN_UNITS * unit, wide.pieces.maxOf { it.right }, 0.01f)
        assertEquals(comp.slots.map { it.piece }, wide.pieces.map { it.piece })
        // many notification icons on the left: shrink a little, then the leftmost pieces drop out (never pushed)
        val limit = 488f - 45f * unit
        val crowded = RoomLayout.place(PetRoom.LIVING, 0f, 488f, limit, unit, maxHeightPx = 200f)
        assertEquals(unit * RoomLayout.MIN_SCALE, crowded.unit, 0.001f)
        assertTrue(crowded.pieces.size < wide.pieces.size)
        assertTrue(crowded.pieces.any { it.piece == RoomFurniture.SOFA })
        crowded.pieces.forEach { assertTrue(it.x >= limit - 0.01f) }
        val left = 488f - (RoomLayout.RIGHT_MARGIN_UNITS + comp.widthUnits) * crowded.unit
        crowded.pieces.forEach { c ->
            assertEquals(left + comp.slots.first { it.piece == c.piece }.x * crowded.unit, c.x, 0.01f)
        }
        assertTrue(RoomLayout.place(PetRoom.BATH, 0f, 0f, 0f, unit).pieces.isEmpty())
    }

    @Test
    fun aWideZoneSpreadsTheGroupsFromTheNotificationsToTheCamera() {
        val unit = 3.5f
        val start = 106f
        val end = 690f
        for (room in PetRoom.entries) {
            val comp = RoomCompositions.of(room)
            val compact = RoomLayout.place(room, start, start + (comp.widthUnits + RoomLayout.RIGHT_MARGIN_UNITS) * unit, start, unit)
            val wide = RoomLayout.place(room, start, end, start, unit)
            assertEquals("$room pet scale", unit, wide.unit, 0.001f)
            assertEquals("$room all pieces", comp.slots.size, wide.pieces.size)
            assertEquals("$room right end at the camera", end - RoomLayout.RIGHT_MARGIN_UNITS * unit, wide.pieces.maxOf { it.right }, 0.01f)
            val spanCompact = compact.pieces.maxOf { it.right } - compact.pieces.minOf { it.x }
            val spanWide = wide.pieces.maxOf { it.right } - wide.pieces.minOf { it.x }
            assertTrue("$room spreads out", spanWide > spanCompact + 20f * unit)
            assertTrue("$room never past the notifications", wide.pieces.all { it.x >= start - 0.01f })
            // pieces of one group keep their distances; only the gaps between groups grow (up to the room's cap)
            comp.slots.groupBy { it.group }.values.forEach { group ->
                val a = group.first()
                group.forEach { b ->
                    val pa = wide.pieces.first { it.piece == a.piece }
                    val pb = wide.pieces.first { it.piece == b.piece }
                    assertEquals("$room ${b.piece}", (b.x - a.x) * unit, pb.x - pa.x, 0.01f)
                }
            }
            val growth = (spanWide - spanCompact) / unit / (comp.groupCount - 1)
            assertTrue("$room gap growth capped", growth <= RoomLayout.maxGapGrowth(room) + 0.01f)
        }
        // the balcony railing stays behind the whole balcony
        val balcony = RoomLayout.place(PetRoom.BALCONY, start, end, start, unit)
        val railing = balcony.pieces.first { it.piece == RoomFurniture.RAILING }
        assertEquals(balcony.pieces.minOf { it.x }, railing.x, 0.01f)
        assertEquals(balcony.pieces.maxOf { it.right }, railing.right, 0.01f)
        assertTrue(RoomFurniture.RAILING.faded && RoomFurniture.TILES.faded)
    }

    /** Audit 10: „Linke Zone Anfang“ at 5 % – the rooms and the walking path use the whole width. */
    @Test
    fun aZoneStartingAtFivePercentIsFurnishedUpToItsLeftEnd() {
        val screen = PetScreenBounds(
            widthPx = 1080, heightPx = 2340, density = 2.8125f, safeTopPx = 95, safeBottomPx = 132,
            cameraCutoutLeftPx = 505, cameraCutoutRightPx = 575, cameraCutoutBottomPx = 95, hasCameraCutout = true
        )
        for (sizeDp in listOf(28, 35, 40)) for (percent in listOf(0.05f, 0.12f)) {
            val size = (sizeDp * screen.density).toInt()
            val settings = PetSettings(sizeDp = sizeDp, leftZoneStartPercent = percent)
            val geo = ZoneGeometry({ screen }, { size }, { settings }, { PetZone.HOME }, { 0 })
            val end = geo.homeZoneMaxX() + size
            for (room in PetRoom.entries - PetRoom.BALCONY) {
                val p = RoomLayout.place(room, geo.homeZoneBaseMinX(), end, geo.homeZoneMinX(), size / 24f,
                    maxHeightPx = geo.statusBarFloorY() - screen.density)
                val label = "$room, $sizeDp dp, $percent"
                assertEquals("$label: nothing drops out", RoomCompositions.of(room).slots.size, p.pieces.size)
                assertEquals("$label: starts at the left end", geo.homeZoneMinX(), p.pieces.minOf { it.x }, 1f)
                assertEquals("$label: ends at the camera", end - RoomLayout.RIGHT_MARGIN_UNITS * p.unit,
                    p.pieces.maxOf { it.right }, 0.1f)
            }
        }
    }

    @Test
    fun statusBarIsTheUpperLimitAndEverythingShrinksTogether() {
        val unit = 4.5f
        val maxH = 24f * unit // status bar only as tall as the pet
        for (room in PetRoom.entries) {
            val p = RoomLayout.place(room, 0f, 2000f, 0f, unit, maxHeightPx = maxH)
            assertTrue(p.unit < unit)
            p.pieces.forEach { assertTrue("$room ${it.piece} below the top", (it.dy + it.piece.heightPx) * p.unit <= maxH + 0.01f) }
            // one scale for all pieces: ratios stay
            assertTrue(p.pieces.all { it.unit == p.unit })
        }
        // the same scale in every room (a fridge is not taller than the wardrobe because of the room)
        val units = PetRoom.entries.map { RoomLayout.place(it, 0f, 2000f, 0f, unit, maxHeightPx = maxH).unit }.toSet()
        assertEquals(1, units.size)
        // a narrow strip shrinks a little, then drops pieces on the left instead of shrinking further
        val narrow = RoomLayout.place(PetRoom.BEDROOM, 0f, 60f * unit, 0f, unit, maxHeightPx = 200f)
        assertTrue(narrow.unit >= unit * RoomLayout.MIN_SCALE - 0.001f)
        assertTrue(narrow.pieces.any { it.piece == RoomFurniture.BED })
        narrow.pieces.forEach { assertTrue(it.x >= -0.01f) }
    }

    @Test
    fun notificationsAsDotLeaveTheWholeLeftZoneToTheRoom() {
        val screen = PetScreenBounds(
            widthPx = 1080, heightPx = 2400, density = 3f, safeTopPx = 110, safeBottomPx = 132,
            cameraCutoutLeftPx = 500, cameraCutoutRightPx = 580, cameraCutoutBottomPx = 110, hasCameraCutout = true
        )
        fun geo(dot: Boolean, icons: Int) = ZoneGeometry(
            screen = { screen }, petSizePx = { 108 }, settings = { PetSettings(notificationsAsDot = dot) },
            activeZone = { PetZone.HOME }, notificationIconCount = { icons }
        )
        val icons = geo(dot = false, icons = 2)
        val dot = geo(dot = true, icons = 4)
        assertEquals(216f + 2 * 17f * 3f, icons.homeZoneMinX(), 0.01f)
        assertEquals("only the dot", 216f + ZoneGeometry.NOTIFICATION_DOT_DP * 3f, dot.homeZoneMinX(), 0.01f)
        assertEquals("no notifications, no dot", 216f, geo(dot = true, icons = 0).homeZoneMinX(), 0.01f)
        assertFalse("a dot never crowds the home", geo(dot = true, icons = 5).isHomeCrowded())
        val unit = 4.5f
        // a home zone that starts right after a short clock
        val start = 150f
        val withIcons = RoomLayout.place(PetRoom.LIVING, start, 488f, start + icons.notificationsWidthPx(), unit)
        val withDot = RoomLayout.place(PetRoom.LIVING, start, 488f, start + dot.notificationsWidthPx(), unit)
        assertTrue(withDot.pieces.size > withIcons.pieces.size)
        assertEquals(RoomCompositions.of(PetRoom.LIVING).slots.size, withDot.pieces.size)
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
