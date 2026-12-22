package com.pixelpet.companion.engine

import com.pixelpet.companion.state.AppCategory

/** Point 7: the home zone left of the camera always shows exactly ONE room. All rooms exist from day one. */
enum class PetRoom(val germanLabel: String) {
    LIVING("Wohnzimmer"),
    BEDROOM("Schlafzimmer"),
    BATH("Badezimmer"),
    KITCHEN("Küche"),
    BALCONY("Balkon"),
}

/** Real furniture vs. quiet decoration (rug, picture, window, tiles, shelf, railing). Max. 4 pieces per room. */
enum class FurnitureKind { PIECE, DECOR }

/**
 * Size table (point 7, scale fix): sizes in sprite pixels where the pet is [PET_UNITS] = 24 wide and tall, as if
 * the pet were knee-high to a person. [surfacePx] = seat / mattress / table top / tub rim height (0 = none).
 * The sprites in [com.pixelpet.companion.sprites.RoomSprites] are drawn at exactly these sizes (checked by a test),
 * the rules (couch 2–2.5 pets long, seat ~½ pet, lamp taller than the pet, fridge/stove ≥ pet …) by `RoomsTest`.
 */
enum class RoomFurniture(
    val room: PetRoom,
    val widthPx: Int,
    val heightPx: Int,
    val surfacePx: Int = 0,
    val kind: FurnitureKind = FurnitureKind.PIECE,
    /** Quiet backdrop (tiles, railing): drawn paler so it stays behind the furniture. */
    val faded: Boolean = false,
    /** Stretches over the whole room when the room spreads out (balcony railing). */
    val spans: Boolean = false,
    /** Only there for some weeks: not part of the composition and never upgraded (saved upgrade steps stay valid). */
    val seasonal: Boolean = false,
) {
    // Living room: sofa = anchor on a rug, floor lamp behind its arm, side table with the treasure jar next to it,
    // TV on a low board across the room (left), facing the couch.
    SOFA(PetRoom.LIVING, 48, 18, surfacePx = 11),
    FLOOR_LAMP(PetRoom.LIVING, 9, 28),
    /** Low TV board (top at 7) with a flat screen; the screen glows while the pet watches from the couch. */
    TV_LOWBOARD(PetRoom.LIVING, 13, 19, surfacePx = 7),
    /** Small side table (top at 12) with the treasure jar on it. */
    JAR(PetRoom.LIVING, 10, 22, surfacePx = 12),
    LIVING_RUG(PetRoom.LIVING, 54, 2, kind = FurnitureKind.DECOR),
    PICTURE(PetRoom.LIVING, 12, 7, kind = FurnitureKind.DECOR),
    /** 1 December – 6 January, stands behind the gap between TV and floor lamp ([RoomLayout.withChristmasTree]). */
    CHRISTMAS_TREE(PetRoom.LIVING, 13, 26, seasonal = true),

    // Bedroom: bed = anchor on a rug, nightstand with lamp at its head, tall wardrobe, window above the bed.
    BED(PetRoom.BEDROOM, 48, 16, surfacePx = 10),
    NIGHT_LAMP(PetRoom.BEDROOM, 9, 19, surfacePx = 10),
    WARDROBE(PetRoom.BEDROOM, 15, 27),
    BED_RUG(PetRoom.BEDROOM, 44, 2, kind = FurnitureKind.DECOR),
    WINDOW(PetRoom.BEDROOM, 14, 10, kind = FurnitureKind.DECOR),

    // Bath: tub = anchor, vanity sink with mirror on the tiled wall, low towel shelf, bath mat.
    BATHTUB(PetRoom.BATH, 46, 14, surfacePx = 12),
    SINK(PetRoom.BATH, 14, 24, surfacePx = 15),
    /** Low open shelf with folded towels. */
    TOWELS(PetRoom.BATH, 10, 13, surfacePx = 13),
    TILES(PetRoom.BATH, 59, 12, kind = FurnitureKind.DECOR, faded = true),
    BATH_MAT(PetRoom.BATH, 12, 1, kind = FurnitureKind.DECOR),

    // Kitchen: stove = anchor, fridge right next to it, table with stool, wall shelf above the table.
    STOVE(PetRoom.KITCHEN, 24, 25, surfacePx = 22),
    FRIDGE(PetRoom.KITCHEN, 16, 29),
    TABLE(PetRoom.KITCHEN, 22, 13, surfacePx = 12),
    SHELF(PetRoom.KITCHEN, 14, 5, kind = FurnitureKind.DECOR),

    // Balcony: deckchair = anchor, side table with a drink, tall palm, railing behind everything.
    DECKCHAIR(PetRoom.BALCONY, 40, 14, surfacePx = 7),
    SIDE_TABLE(PetRoom.BALCONY, 9, 11, surfacePx = 11),
    PALM(PetRoom.BALCONY, 14, 29),
    RAILING(PetRoom.BALCONY, 76, 11, kind = FurnitureKind.DECOR, faded = true, spans = true);

    companion object {
        const val MAX_LEVEL = 2
        const val PET_UNITS = 24

        /** Upgrade order: rooms take turns (anchors first), every piece reaches level 1 before any reaches level 2. */
        private val UPGRADE_ORDER: List<RoomFurniture> by lazy {
            val perRoom = PetRoom.entries.map { room -> RoomCompositions.of(room).slots.map { it.piece }.sortedWith(
                compareBy({ it.kind }, { RoomCompositions.of(room).anchor != it })
            ) }
            val perLevel = ArrayList<RoomFurniture>()
            val depth = perRoom.maxOf { it.size }
            for (i in 0 until depth) perRoom.forEach { list -> list.getOrNull(i)?.let(perLevel::add) }
            perLevel + perLevel
        }
        val MAX_UPGRADE_STEPS: Int get() = UPGRADE_ORDER.size

        /** Which piece upgrade number [step] (1-based) improved. */
        fun pieceForStep(step: Int): RoomFurniture? = UPGRADE_ORDER.getOrNull(step - 1)

        fun levelFor(piece: RoomFurniture, upgradeSteps: Int): Int =
            UPGRADE_ORDER.take(upgradeSteps.coerceIn(0, MAX_UPGRADE_STEPS)).count { it == piece }.coerceAtMost(MAX_LEVEL)

        /** Permanent furniture of [room] (without seasonal pieces). */
        fun of(room: PetRoom): List<RoomFurniture> = entries.filter { it.room == room && !it.seasonal }
    }
}

/**
 * A fixed place in a room: [x] from the composition's left edge, [dy] above the floor (wall decoration), in units.
 * [group] = furniture group (left to right). Groups move apart when the home zone is wider than the compact room.
 */
data class RoomSlot(val piece: RoomFurniture, val x: Int, val dy: Int = 0, val group: Int = 0)

/**
 * A room's composition (point 7, scale fix): one anchor, the rest grouped around it with different heights,
 * slight overlaps for depth (list order = back to front), a gap as walking path, one quiet wall element.
 */
data class RoomComposition(val room: PetRoom, val anchor: RoomFurniture, val slots: List<RoomSlot>) {
    val widthUnits: Int = slots.maxOf { it.x + it.piece.widthPx }
    val heightUnits: Int = slots.maxOf { it.dy + it.piece.heightPx }
    val groupCount: Int = slots.maxOf { it.group } + 1
}

object RoomCompositions {
    private fun s(p: RoomFurniture, x: Int, dy: Int = 0, group: Int = 0) = RoomSlot(p, x, dy, group)

    private val ALL: Map<PetRoom, RoomComposition> = listOf(
        RoomComposition(
            PetRoom.LIVING, RoomFurniture.SOFA, listOf(
                s(RoomFurniture.TV_LOWBOARD, 0),
                s(RoomFurniture.PICTURE, 46, dy = 20, group = 1),
                s(RoomFurniture.LIVING_RUG, 25, group = 1),
                s(RoomFurniture.FLOOR_LAMP, 21, group = 1),
                s(RoomFurniture.SOFA, 28, group = 1),
                s(RoomFurniture.JAR, 74, group = 1),
            )
        ),
        RoomComposition(
            PetRoom.BEDROOM, RoomFurniture.BED, listOf(
                s(RoomFurniture.WARDROBE, 0),
                s(RoomFurniture.WINDOW, 52, dy = 17, group = 1),
                s(RoomFurniture.BED_RUG, 32, group = 1),
                s(RoomFurniture.NIGHT_LAMP, 23, group = 1),
                s(RoomFurniture.BED, 30, group = 1),
            )
        ),
        RoomComposition(
            PetRoom.BATH, RoomFurniture.BATHTUB, listOf(
                s(RoomFurniture.TOWELS, 0),
                s(RoomFurniture.TILES, 18, dy = 12, group = 1),
                s(RoomFurniture.SINK, 18, group = 1),
                s(RoomFurniture.BATHTUB, 31, group = 1),
                s(RoomFurniture.BATH_MAT, 19, group = 1),
            )
        ),
        RoomComposition(
            PetRoom.KITCHEN, RoomFurniture.STOVE, listOf(
                s(RoomFurniture.SHELF, 3, dy = 19),
                s(RoomFurniture.TABLE, 0),
                s(RoomFurniture.FRIDGE, 30, group = 1),
                s(RoomFurniture.STOVE, 45, group = 1),
            )
        ),
        RoomComposition(
            PetRoom.BALCONY, RoomFurniture.DECKCHAIR, listOf(
                s(RoomFurniture.RAILING, 0),
                s(RoomFurniture.PALM, 0),
                s(RoomFurniture.SIDE_TABLE, 22, group = 1),
                s(RoomFurniture.DECKCHAIR, 30, group = 1),
            )
        ),
    ).associateBy { it.room }

    fun of(room: PetRoom): RoomComposition = ALL.getValue(room)

    /** Tallest thing in any room: all rooms share one scale, so a fridge is as tall in every room. */
    val MAX_HEIGHT_UNITS: Int = ALL.values.maxOf { it.heightUnits }
}

/**
 * A piece placed in the home strip: left edge [x] in screen px, [dy] units above the floor, [unit] = px per sprite
 * px, [widthUnits] = drawn width (only a spanning railing is wider than its sprite; it repeats).
 */
data class PlacedFurniture(
    val piece: RoomFurniture,
    val x: Float,
    val unit: Float,
    val dy: Int = 0,
    val widthUnits: Int = piece.widthPx,
) {
    val right: Float get() = x + widthUnits * unit
    val centerX: Float get() = x + widthUnits * unit / 2f
}

data class RoomPlacement(val unit: Float, val pieces: List<PlacedFurniture>)

object RoomLayout {
    /** Composition ends this many units before the camera-side end of the strip. */
    const val RIGHT_MARGIN_UNITS = 2f
    /** Furniture may shrink to this share of the pet's scale to fit a narrow strip; beyond that pieces drop out. */
    const val MIN_SCALE = 0.7f
    /** When the zone is wider than the compact room, each gap between groups grows by at most this (1¼ pets). */
    const val MAX_GAP_GROWTH_UNITS = 30f

    /**
     * Right-aligned towards the camera ([stripEnd]). Furniture uses the pet's scale ([petUnit]) unless the status
     * bar ([maxHeightPx] above the floor) or the strip is too small: then everything shrinks together (ratios stay).
     * Pieces that would still reach into the notifications ([blockedUntilX]) drop out on the left – never pushed.
     * Spare width spreads the furniture groups apart (each gap ≤ [MAX_GAP_GROWTH_UNITS]), so the room fills the
     * zone from the notifications to the camera without getting crowded; a spanning railing grows along.
     */
    fun place(
        room: PetRoom,
        stripStart: Float,
        stripEnd: Float,
        blockedUntilX: Float,
        petUnit: Float,
        maxHeightPx: Float = Float.MAX_VALUE,
    ): RoomPlacement {
        if (petUnit <= 0f || stripEnd <= stripStart) return RoomPlacement(petUnit, emptyList())
        val comp = RoomCompositions.of(room)
        val limit = maxOf(stripStart, blockedUntilX)
        val heightUnit = maxHeightPx / RoomCompositions.MAX_HEIGHT_UNITS
        var unit = minOf(petUnit, heightUnit)
        val available = stripEnd - limit
        val widthUnit = available / (comp.widthUnits + RIGHT_MARGIN_UNITS)
        if (widthUnit < unit) unit = maxOf(widthUnit, minOf(unit, petUnit * MIN_SCALE))
        if (unit <= 0f) return RoomPlacement(petUnit, emptyList())
        val gaps = comp.groupCount - 1
        val spare = (available / unit - comp.widthUnits - RIGHT_MARGIN_UNITS).coerceAtLeast(0f)
        val gapGrowth = if (gaps > 0) minOf(MAX_GAP_GROWTH_UNITS, spare / gaps) else 0f
        // Group g moves right by (g - gaps) * gapGrowth relative to the compact layout: the right group stays put.
        val shift = { group: Int -> (group - gaps) * gapGrowth }
        val left = stripEnd - (RIGHT_MARGIN_UNITS + comp.widthUnits) * unit
        val out = comp.slots.mapNotNull { slot ->
            val xu = slot.x + shift(slot.group)
            val x = left + xu * unit
            if (x < limit - 0.01f) return@mapNotNull null
            val width = if (slot.piece.spans) {
                (comp.widthUnits - xu).toInt().coerceAtLeast(slot.piece.widthPx)
            } else {
                slot.piece.widthPx
            }
            PlacedFurniture(slot.piece, x, unit, slot.dy, width)
        }
        return RoomPlacement(unit, out)
    }

    /**
     * Adds the Christmas tree to a placed living room: centred between the TV and the floor lamp, behind everything
     * (in a compact room its lower branches disappear a little behind both). Nothing moves, shrinks or drops out
     * for it; when notifications leave no space ([limitX]) there is simply no tree.
     */
    fun withChristmasTree(living: RoomPlacement, limitX: Float): RoomPlacement {
        val tree = RoomFurniture.CHRISTMAS_TREE
        val lamp = living.pieces.firstOrNull { it.piece == RoomFurniture.FLOOR_LAMP } ?: return living
        val from = living.pieces.firstOrNull { it.piece == RoomFurniture.TV_LOWBOARD }?.right ?: limitX
        val x = (from + lamp.x - tree.widthPx * living.unit) / 2f
        if (x < limitX) return living
        return living.copy(pieces = listOf(PlacedFurniture(tree, x, living.unit)) + living.pieces)
    }
}

/**
 * Which room the pet wants to be in. Pure function of time, learned habits (point 5), the open app and the
 * weather; balcony visits use fixed 40-minute blocks so the choice never flickers within a block.
 */
object RoomPlanner {

    data class Input(
        val hour: Int,
        val minute: Int,
        val wakeClockMin: Int? = null,
        val bedClockMin: Int? = null,
        val app: AppCategory = AppCategory.GENERAL,
        val weather: WeatherCondition = WeatherCondition.NEUTRAL,
        val dayKey: Int = 0,
    )

    /** Why the room was chosen; app reasons may switch sooner than the others (see engine dwell times). */
    enum class Reason { APP, MORNING, NIGHT, MEAL, WEATHER, DEFAULT }

    data class Choice(val room: PetRoom, val reason: Reason)

    private const val DAY = 24 * 60

    fun choose(i: Input): Choice {
        val now = i.hour * 60 + i.minute
        when (i.app) {
            AppCategory.FOOD_DELIVERY -> return Choice(PetRoom.KITCHEN, Reason.APP)
            AppCategory.PORTRAIT_VIDEO, AppCategory.GAMES -> return Choice(PetRoom.LIVING, Reason.APP)
            else -> Unit
        }
        val bed = i.bedClockMin ?: (22 * 60)
        if (inWindow(now, bed - 45, 4 * 60)) return Choice(PetRoom.BEDROOM, Reason.NIGHT)
        val wake = i.wakeClockMin ?: (6 * 60 + 40)
        if (inWindow(now, wake - 10, wake + 25)) return Choice(PetRoom.BATH, Reason.MORNING)
        if (inWindow(now, wake + 25, wake + 55)) return Choice(PetRoom.KITCHEN, Reason.MORNING)
        if (inWindow(now, 12 * 60, 12 * 60 + 45) || inWindow(now, 18 * 60 + 15, 19 * 60)) {
            return Choice(PetRoom.KITCHEN, Reason.MEAL)
        }
        val block = now / 40
        val balconyBlock = (block + i.dayKey) % 3 == 0
        val wet = i.weather == WeatherCondition.THUNDERSTORM || i.weather == WeatherCondition.SNOW
        when {
            i.weather == WeatherCondition.CLEAR_SUN && now in (10 * 60) until (18 * 60) && balconyBlock ->
                return Choice(PetRoom.BALCONY, Reason.WEATHER)
            i.weather == WeatherCondition.RAIN && now in (9 * 60) until (20 * 60) && (block + i.dayKey) % 4 == 0 ->
                return Choice(PetRoom.BALCONY, Reason.WEATHER)
            !wet && i.weather != WeatherCondition.RAIN && now in (19 * 60 + 30) until (21 * 60 + 30) && balconyBlock ->
                return Choice(PetRoom.BALCONY, Reason.WEATHER)
        }
        return Choice(PetRoom.LIVING, Reason.DEFAULT)
    }

    /** [from, to) on the clock, wrapping past midnight. */
    private fun inWindow(now: Int, from: Int, to: Int): Boolean {
        val f = ((from % DAY) + DAY) % DAY
        val t = ((to % DAY) + DAY) % DAY
        return if (f <= t) now in f until t else now >= f || now < t
    }
}

/**
 * Which idle/ambient behaviors belong to which room (point 7 clean-up: activities that used to happen
 * anywhere now live in their room). Untagged behaviors (camera furniture, generic tricks, seasonal …)
 * are allowed everywhere. At the lookout only untagged ones and weather reactions run.
 *
 * Dec. 2026 „eigenes Leben mit Sinn“: every own activity has a sensible place and time. Sport only on the
 * balcony, mornings to afternoon and rarely ([weightScale]); acrobatics and duplicates are retired ([RETIRED]);
 * morning/evening rituals only at their time of day ([fitsTime]). Reactions to the user are not filtered here.
 */
object BehaviorRooms {

    private val LIVING = setOf(
        ROOM_SOFA_SIT, ROOM_SOFA_LIE, ROOM_SOFA_TV,
        "lr_armchair_tv", "lr_mini_desk", "lr_domino", "lr_mini_easel", "lr_rubiks_cube_solve", "lr_cardboard_box",
        "lr_yoyo_blue", "lr_vacuum", "act_gaming_handheld", "act_bubblegum_pop", ROOM_LAMP_ADJUST,
    )
    /** Balcony only, 06:00–16:00, rarely. */
    private val SPORT = setOf(
        "lr_jogging", "lr_jump_rope", "lr_hula_hoop", "lr_pushups_and_stretch", "act_dumbbell_curl", "act_jumping_jacks",
    )

    /**
     * Never picked as an own activity any more: acrobatics that make no sense in a flat (handstand stays as an
     * action-bar trick, `ab_trick_handstand`) and duplicates of activities that exist in a room.
     */
    val RETIRED: Set<String> = setOf(
        "act_handstand", "lr_pullups", "lr_skateboard", "lr_skateboard_clumsy", "lr_mini_trampoline",
        "act_shadow_boxing", "lr_ball_kick_camera", "lr_ball_kick_clumsy", "act_balance_ball",
        "act_yoyo", "act_rubiks_cube", "act_paint_statusbar", "act_paper_plane_throw", "rare_campfire",
    )

    private val KITCHEN = setOf(
        "lr_cooking", "lr_cooking_clumsy", "act_pizza_snack", "act_ramen_slurp", "act_morning_coffee", ROOM_KITCHEN_FRIDGE, ROOM_TABLE_SIT,
        ROOM_OVEN_ON, ROOM_OVEN_OFF, ROOM_FRIDGE_CLOSE, ROOM_TABLE_READ,
    )
    private val BATH = setOf("act_morning_brush_teeth", "lr_soap_bubbles", ROOM_BATH_FOAM, ROOM_TUB_SOAK)
    private val BEDROOM = setOf("act_evening_candle", "act_stretch_yawn", "act_meditate_float", ROOM_BED_CUDDLE, ROOM_NIGHT_LIGHT)
    private val BALCONY = setOf(
        "lr_hammock", "lr_watering_plant", "lr_telescope", "lr_fishing", "lr_swing", "lr_campfire_marshmallow",
        "lr_butterfly_chase", "lr_paper_plane", "act_look_binoculars", "act_sunglasses_chill",
        ROOM_BALCONY_DECKCHAIR, ROOM_DECKCHAIR_LIE, ROOM_BALCONY_SMOKE,
    )

    /** [from, to) in minutes of the day (wrapping past midnight) for activities bound to a time of day. */
    private val TIME_WINDOWS: Map<String, Pair<Int, Int>> = buildMap {
        SPORT.forEach { put(it, 6 * 60 to 16 * 60) }
        put("act_morning_brush_teeth", 5 * 60 to 11 * 60)
        put("act_morning_coffee", 5 * 60 to 12 * 60)
        put("act_evening_candle", 18 * 60 to 2 * 60)
        put("lr_campfire_marshmallow", 18 * 60 to 24 * 60)
        put(ROOM_NIGHT_LIGHT, 18 * 60 to 3 * 60)
    }

    /** False when [id] is bound to another time of day ([minuteOfDay] = 0…1439). */
    fun fitsTime(id: String, minuteOfDay: Int): Boolean {
        val (from, to) = TIME_WINDOWS[id] ?: return true
        val m = ((minuteOfDay % 1440) + 1440) % 1440
        return if (from <= to) m in from until to else m >= from || m < to
    }

    /** Extra weight factor for own activities: sport is rare. */
    fun weightScale(id: String): Double = if (id in SPORT) SPORT_WEIGHT else 1.0

    const val SPORT_WEIGHT = 0.35

    const val ROOM_BATH_FOAM = "room_bath_foam"
    const val ROOM_KITCHEN_FRIDGE = "room_kitchen_fridge"
    const val ROOM_BALCONY_DECKCHAIR = "room_balcony_deckchair"
    const val ROOM_SOFA_SIT = "room_sofa_sit"
    const val ROOM_SOFA_LIE = "room_sofa_lie"
    const val ROOM_SOFA_TV = "room_sofa_tv"
    const val ROOM_BED_CUDDLE = "room_bed_cuddle"
    const val ROOM_TUB_SOAK = "room_tub_soak"
    const val ROOM_TABLE_SIT = "room_table_sit"
    const val ROOM_DECKCHAIR_LIE = "room_deckchair_lie"

    // Dec. 2026 „Möbel-Interaktionen“: the pet switches and opens things; the room remembers it for a while.
    const val ROOM_LAMP_ADJUST = "room_lamp_adjust"
    const val ROOM_OVEN_ON = "room_oven_on"
    /** Chore, never picked at random: takes the food out when the oven is done. */
    const val ROOM_OVEN_OFF = "room_oven_off"
    /** Chore, never picked at random: goes back and closes the fridge it left open. */
    const val ROOM_FRIDGE_CLOSE = "room_fridge_close"
    const val ROOM_TABLE_READ = "room_table_read"
    const val ROOM_BALCONY_SMOKE = "room_balcony_smoke"
    const val ROOM_NIGHT_LIGHT = "room_night_light_on"
    val CHORES: Set<String> = setOf(ROOM_OVEN_OFF, ROOM_FRIDGE_CLOSE)

    /** Rooms [id] belongs to; empty = everywhere. Weather reactions are outdoor (balcony) behaviors. */
    fun roomsOf(id: String): Set<PetRoom> = buildSet {
        if (id in LIVING) add(PetRoom.LIVING)
        if (id in SPORT) add(PetRoom.BALCONY)
        if (id in KITCHEN) add(PetRoom.KITCHEN)
        if (id in BATH) add(PetRoom.BATH)
        if (id in BEDROOM) add(PetRoom.BEDROOM)
        if (id in BALCONY || id.startsWith("weather_")) add(PetRoom.BALCONY)
    }

    /**
     * [room] = the room shown while the pet is at home, null while it is at the lookout.
     * [roomsActive] = false on phones without a home zone: then nothing is filtered.
     */
    fun allows(id: String, room: PetRoom?, roomsActive: Boolean = true): Boolean {
        if (id in RETIRED) return false
        if (!roomsActive) return !id.startsWith("room_")
        val rooms = roomsOf(id)
        if (rooms.isEmpty()) return true
        if (room == null) return id.startsWith("weather_")
        return room in rooms
    }
}

/**
 * Dec. 2026 "Möbel benutzen": where the pet sits or lies on a piece of furniture (all values in furniture units).
 * [centerPx] = the pet's centre from the piece's left edge, [heightPx] = seat / mattress height (the pet is lifted by
 * as much of it as the status bar allows), [frontPx] = how high the piece's front covers the pet: the pet is drawn
 * over the room, so its pixels below that line are clipped and the furniture shows through – it sits *in* the couch,
 * lies *in* the bed, soaks *in* the tub even when the status bar is too low to lift it. [faceLeft] = fixed viewing
 * direction (TV and table are left of the seat), null = keep the walking direction.
 */
data class FurnitureSeat(
    val piece: RoomFurniture,
    val centerPx: Int,
    val heightPx: Int,
    val frontPx: Int,
    val faceLeft: Boolean? = null,
    /** Dec. 2026: the pet pulls the blanket up – its body below [TUCK_COVER_PET_PX] is under the blanket. */
    val tucked: Boolean = false,
)

object FurnitureSeats {
    val SOFA = FurnitureSeat(RoomFurniture.SOFA, centerPx = 24, heightPx = 11, frontPx = 5)
    /** Watching TV: the TV board stands left of the couch. */
    val SOFA_TV = SOFA.copy(faceLeft = true)
    /** Lying in bed, head towards the pillow (left); the frame covers the lower body. */
    val BED = FurnitureSeat(RoomFurniture.BED, centerPx = 26, heightPx = 10, frontPx = 5, faceLeft = true)
    /** Sitting in the tub: the rim covers everything but head and shoulders. */
    val TUB = FurnitureSeat(RoomFurniture.BATHTUB, centerPx = 22, heightPx = 3, frontPx = 9)
    /** On the stool right of the kitchen table, facing the table. */
    val STOOL = FurnitureSeat(RoomFurniture.TABLE, centerPx = 19, heightPx = 8, frontPx = 0, faceLeft = true)
    val DECKCHAIR = FurnitureSeat(RoomFurniture.DECKCHAIR, centerPx = 22, heightPx = 7, frontPx = 4)

    /** In bed under the blue blanket (sleeping, cuddling). */
    val BED_TUCKED = BED.copy(tucked = true)

    /** Pet pixels (from its bottom) the blanket covers when tucked in: up to just below the eyes. */
    const val TUCK_COVER_PET_PX = 5

    /** Sleeping (night and naps) is always in bed when the rooms are shown, tucked in. */
    val SLEEP = BED_TUCKED

    /** Behaviours that switch the TV on. */
    val TV_BEHAVIORS: Set<String> = setOf(BehaviorRooms.ROOM_SOFA_TV, "lr_armchair_tv")

    private val BY_BEHAVIOR: Map<String, FurnitureSeat> = buildMap {
        listOf(BehaviorRooms.ROOM_SOFA_SIT, BehaviorRooms.ROOM_SOFA_LIE, "act_gaming_handheld").forEach { put(it, SOFA) }
        TV_BEHAVIORS.forEach { put(it, SOFA_TV) }
        put("act_stretch_yawn", BED)
        put(BehaviorRooms.ROOM_BED_CUDDLE, BED_TUCKED)
        listOf(BehaviorRooms.ROOM_TUB_SOAK, BehaviorRooms.ROOM_BATH_FOAM).forEach { put(it, TUB) }
        listOf(BehaviorRooms.ROOM_TABLE_SIT, "act_pizza_snack", "act_ramen_slurp", "act_morning_coffee",
            BehaviorRooms.ROOM_TABLE_READ).forEach { put(it, STOOL) }
        listOf(BehaviorRooms.ROOM_DECKCHAIR_LIE, BehaviorRooms.ROOM_BALCONY_DECKCHAIR, "act_sunglasses_chill")
            .forEach { put(it, DECKCHAIR) }
    }

    fun forBehavior(id: String?): FurnitureSeat? = id?.let(BY_BEHAVIOR::get)

    val all: Collection<FurnitureSeat> get() = BY_BEHAVIOR.values.toSet()

    /**
     * Vertical placement on a seat: how far the pet is lifted ([liftPx]) and the screen y below which its pixels are
     * hidden ([hideBelowY], null = nothing hidden). [unit] = furniture unit in px, [floorY] = room floor,
     * [maxLiftPx] = how far the pet may go up before it would leave the screen.
     */
    data class Placement(val liftPx: Float, val hideBelowY: Float?)

    fun place(seat: FurnitureSeat, unit: Float, floorY: Float, maxLiftPx: Float): Placement {
        val lift = (seat.heightPx * unit).coerceAtMost(maxLiftPx.coerceAtLeast(0f))
        val front = seat.frontPx * unit
        return Placement(lift, if (front > lift + 0.5f) floorY - front else null)
    }
}
