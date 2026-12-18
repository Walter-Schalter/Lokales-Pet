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

/**
 * Furniture in pet size (sprite pixels, the pet is 24 tall), max. 4 per room, fixed places. [order] is the
 * position from left (0) to right; the room is right-aligned towards the camera. Sizes must match
 * [com.pixelpet.companion.sprites.RoomSprites] (checked by a test).
 */
enum class RoomFurniture(val room: PetRoom, val order: Int, val widthPx: Int, val heightPx: Int) {
    PLANT(PetRoom.LIVING, 0, 6, 11),
    TV(PetRoom.LIVING, 1, 10, 10),
    JAR(PetRoom.LIVING, 2, 7, 9),
    SOFA(PetRoom.LIVING, 3, 14, 8),
    WARDROBE(PetRoom.BEDROOM, 0, 9, 13),
    NIGHT_LAMP(PetRoom.BEDROOM, 1, 5, 10),
    BED(PetRoom.BEDROOM, 2, 16, 7),
    TOWELS(PetRoom.BATH, 0, 5, 10),
    SINK(PetRoom.BATH, 1, 8, 13),
    BATHTUB(PetRoom.BATH, 2, 14, 7),
    TABLE(PetRoom.KITCHEN, 0, 10, 7),
    FRIDGE(PetRoom.KITCHEN, 1, 8, 15),
    STOVE(PetRoom.KITCHEN, 2, 9, 9),
    FLOWER_BOX(PetRoom.BALCONY, 0, 8, 6),
    RAILING(PetRoom.BALCONY, 1, 14, 5),
    DECKCHAIR(PetRoom.BALCONY, 2, 10, 7);

    companion object {
        const val MAX_LEVEL = 2

        /** Upgrade order: rooms take turns, every piece reaches level 1 before any reaches level 2. */
        private val UPGRADE_ORDER: List<RoomFurniture> = run {
            val perLevel = entries.sortedWith(compareBy({ it.order }, { it.room.ordinal }))
            perLevel + perLevel
        }
        val MAX_UPGRADE_STEPS: Int = UPGRADE_ORDER.size

        /** Which piece upgrade number [step] (1-based) improved. */
        fun pieceForStep(step: Int): RoomFurniture? = UPGRADE_ORDER.getOrNull(step - 1)

        fun levelFor(piece: RoomFurniture, upgradeSteps: Int): Int =
            UPGRADE_ORDER.take(upgradeSteps.coerceIn(0, MAX_UPGRADE_STEPS)).count { it == piece }.coerceAtMost(MAX_LEVEL)

        fun of(room: PetRoom): List<RoomFurniture> = entries.filter { it.room == room }.sortedBy { it.order }
    }
}

/** A piece placed in the home strip: left edge [x] in screen px, [unit] = screen px per sprite pixel. */
data class PlacedFurniture(val piece: RoomFurniture, val x: Float, val unit: Float) {
    val right: Float get() = x + piece.widthPx * unit
    val centerX: Float get() = x + piece.widthPx * unit / 2f
}

object RoomLayout {
    const val GAP_UNITS = 2f
    /** The pet's resting spot at the camera covers the right end; furniture ends this many units before it. */
    const val CAMERA_MARGIN_UNITS = 8f

    /**
     * Right-aligned towards the camera ([stripEnd]), fixed order. Pieces that would reach into the
     * notification icons ([blockedUntilX]) or beyond [stripStart] are left out – nothing is ever pushed around.
     */
    fun place(room: PetRoom, stripStart: Float, stripEnd: Float, blockedUntilX: Float, unit: Float): List<PlacedFurniture> {
        if (unit <= 0f || stripEnd <= stripStart) return emptyList()
        val limit = maxOf(stripStart, blockedUntilX)
        var right = stripEnd - CAMERA_MARGIN_UNITS * unit
        val out = ArrayList<PlacedFurniture>(4)
        for (piece in RoomFurniture.of(room).sortedByDescending { it.order }) {
            val x = right - piece.widthPx * unit
            if (x < limit) break
            out += PlacedFurniture(piece, x, unit)
            right = x - GAP_UNITS * unit
        }
        return out.sortedBy { it.x }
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
 */
object BehaviorRooms {

    private val LIVING = setOf(
        "lr_armchair_tv", "lr_mini_desk", "lr_domino", "lr_mini_easel", "lr_rubiks_cube_solve", "lr_cardboard_box",
        "lr_yoyo_blue", "lr_vacuum", "act_gaming_handheld", "act_rubiks_cube", "act_paint_statusbar",
    )
    private val SPORT = setOf(
        "lr_pullups", "lr_skateboard", "lr_jogging", "lr_jump_rope", "lr_mini_trampoline", "lr_hula_hoop",
        "lr_pushups_and_stretch", "lr_ball_kick_camera", "act_balance_ball",
    )
    private val KITCHEN = setOf(
        "lr_cooking", "act_pizza_snack", "act_ramen_slurp", "act_morning_coffee", ROOM_KITCHEN_FRIDGE,
    )
    private val BATH = setOf("act_morning_brush_teeth", "lr_soap_bubbles", ROOM_BATH_FOAM)
    private val BEDROOM = setOf("act_evening_candle", "act_stretch_yawn", "act_meditate_float")
    private val BALCONY = setOf(
        "lr_hammock", "lr_watering_plant", "lr_telescope", "lr_fishing", "lr_swing", "lr_campfire_marshmallow",
        "lr_butterfly_chase", "lr_paper_plane", "act_look_binoculars", "act_sunglasses_chill",
        "act_paper_plane_throw", ROOM_BALCONY_DECKCHAIR,
    )

    const val ROOM_BATH_FOAM = "room_bath_foam"
    const val ROOM_KITCHEN_FRIDGE = "room_kitchen_fridge"
    const val ROOM_BALCONY_DECKCHAIR = "room_balcony_deckchair"

    /** Rooms [id] belongs to; empty = everywhere. Weather reactions are outdoor (balcony) behaviors. */
    fun roomsOf(id: String): Set<PetRoom> = buildSet {
        if (id in LIVING) add(PetRoom.LIVING)
        if (id in SPORT) { add(PetRoom.LIVING); add(PetRoom.BALCONY) }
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
        if (!roomsActive) return !id.startsWith("room_")
        val rooms = roomsOf(id)
        if (rooms.isEmpty()) return true
        if (room == null) return id.startsWith("weather_")
        return room in rooms
    }
}
