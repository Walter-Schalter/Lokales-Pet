package com.pixelpet.companion.engine

import com.pixelpet.companion.behaviors.BalconyBehaviors
import com.pixelpet.companion.behaviors.SeasonalBehaviors

/**
 * One row of the activity table: where, at which piece, when and how often the pet does [id] on its own.
 * The animation itself (keyframes, base weight, cooldown) stays with its `BehaviorDefinition` in `behaviors/`.
 */
data class RoomActivity(
    val id: String,
    /** The room it belongs to; null = any room. */
    val room: PetRoom?,
    /** The pet sits or lies here ([FurnitureSeats]). */
    val seat: FurnitureSeat? = null,
    /** The furniture it goes to; null = anywhere in the room. */
    val piece: RoomFurniture? = seat?.piece,
    /** Narrow pieces: stand to the right of it, facing it, instead of in front (the pet would hide it). */
    val beside: Boolean = false,
    /** Switches the TV on (and needs it in view). */
    val tvOn: Boolean = false,
    /** Time of day as [from, to) in minutes, wrapping past midnight; null = always. */
    val time: Pair<Int, Int>? = null,
    /** Factor on the behavior's own weight: 1.0 = as defined there. */
    val weight: Double = 1.0,
)

/**
 * Audit 15: the one table for everything the pet does in its rooms. A new furniture activity needs its
 * `BehaviorDefinition` (registered in `RoomBehaviors`) and one row here; [BehaviorRooms], [FurnitureSeats] and the
 * engine all read this table. Behaviors without a row are allowed everywhere (camera tricks, seasonal …).
 */
object RoomActivities {

    /** Sport is rare: living room only, mornings to afternoon. */
    const val SPORT_WEIGHT = 0.35

    private fun h(hour: Int) = hour * 60

    val ALL: List<RoomActivity> = buildList {
        // ---------------------------------------------------------------- living room
        val living = PetRoom.LIVING
        add(RoomActivity(BehaviorRooms.ROOM_SOFA_SIT, living, FurnitureSeats.SOFA))
        add(RoomActivity(BehaviorRooms.ROOM_SOFA_LIE, living, FurnitureSeats.SOFA))
        add(RoomActivity(BehaviorRooms.ROOM_SOFA_TV, living, FurnitureSeats.SOFA_TV, tvOn = true))
        add(RoomActivity("lr_armchair_tv", living, FurnitureSeats.SOFA_TV, tvOn = true))
        add(RoomActivity("act_gaming_handheld", living, FurnitureSeats.SOFA))
        add(RoomActivity(BehaviorRooms.ROOM_LAMP_ADJUST, living, piece = RoomFurniture.FLOOR_LAMP))
        add(RoomActivity(BehaviorRooms.ROOM_TV_ZAP, living, piece = RoomFurniture.TV_LOWBOARD, beside = true, tvOn = true))
        add(RoomActivity("lr_mini_desk", living))
        add(RoomActivity("lr_domino", living))
        add(RoomActivity("lr_mini_easel", living))
        add(RoomActivity("lr_rubiks_cube_solve", living))
        add(RoomActivity("lr_cardboard_box", living))
        add(RoomActivity("lr_yoyo_blue", living))
        add(RoomActivity("lr_vacuum", living))
        add(RoomActivity("act_bubblegum_pop", living))
        add(RoomActivity("lr_paper_plane", living))
        listOf("lr_jump_rope", "lr_hula_hoop", "lr_pushups_and_stretch", "act_dumbbell_curl", "act_jumping_jacks")
            .forEach { add(RoomActivity(it, living, time = h(6) to h(16), weight = SPORT_WEIGHT)) }

        // ---------------------------------------------------------------- bedroom
        val bedroom = PetRoom.BEDROOM
        add(RoomActivity(BehaviorRooms.ROOM_BED_CUDDLE, bedroom, FurnitureSeats.BED_TUCKED))
        add(RoomActivity("act_stretch_yawn", bedroom, FurnitureSeats.BED))
        add(RoomActivity(BehaviorRooms.ROOM_NIGHT_LIGHT, bedroom, piece = RoomFurniture.NIGHT_LAMP, time = h(18) to h(3)))
        add(RoomActivity("act_evening_candle", bedroom, piece = RoomFurniture.NIGHT_LAMP, time = h(18) to h(2)))
        add(RoomActivity(BehaviorRooms.ROOM_WARDROBE_TRY_ON, bedroom, piece = RoomFurniture.WARDROBE, beside = true))
        add(RoomActivity("act_meditate_float", bedroom))

        // ---------------------------------------------------------------- bath
        val bath = PetRoom.BATH
        add(RoomActivity(BehaviorRooms.ROOM_TUB_SOAK, bath, FurnitureSeats.TUB))
        add(RoomActivity(BehaviorRooms.ROOM_BATH_FOAM, bath, FurnitureSeats.TUB))
        add(RoomActivity(BehaviorRooms.ROOM_TOWEL_DRY, bath, piece = RoomFurniture.TOWELS, beside = true))
        add(RoomActivity("lr_soap_bubbles", bath, piece = RoomFurniture.BATHTUB))
        add(RoomActivity("act_morning_brush_teeth", bath, piece = RoomFurniture.SINK, time = h(5) to h(11)))

        // ---------------------------------------------------------------- kitchen
        val kitchen = PetRoom.KITCHEN
        add(RoomActivity(BehaviorRooms.ROOM_TABLE_SIT, kitchen, FurnitureSeats.STOOL))
        add(RoomActivity(BehaviorRooms.ROOM_TABLE_READ, kitchen, FurnitureSeats.STOOL))
        add(RoomActivity("act_pizza_snack", kitchen, FurnitureSeats.STOOL))
        add(RoomActivity("act_ramen_slurp", kitchen, FurnitureSeats.STOOL))
        add(RoomActivity("act_morning_coffee", kitchen, FurnitureSeats.STOOL, time = h(5) to h(12)))
        add(RoomActivity("lr_cooking", kitchen, piece = RoomFurniture.STOVE))
        add(RoomActivity("lr_cooking_clumsy", kitchen))
        add(RoomActivity(BehaviorRooms.ROOM_KITCHEN_FRIDGE, kitchen, piece = RoomFurniture.FRIDGE))
        add(RoomActivity(BehaviorRooms.ROOM_FRIDGE_CLOSE, kitchen, piece = RoomFurniture.FRIDGE))
        add(RoomActivity(BehaviorRooms.ROOM_OVEN_ON, kitchen, piece = RoomFurniture.STOVE))
        add(RoomActivity(BehaviorRooms.ROOM_OVEN_OFF, kitchen, piece = RoomFurniture.STOVE))

        // ---------------------------------------------------------------- balcony (right of the camera)
        val balcony = PetRoom.BALCONY
        add(RoomActivity(BehaviorRooms.ROOM_DECKCHAIR_LIE, balcony, FurnitureSeats.DECKCHAIR))
        add(RoomActivity(BehaviorRooms.ROOM_BALCONY_DECKCHAIR, balcony, FurnitureSeats.DECKCHAIR, time = h(9) to h(19)))
        add(RoomActivity("act_sunglasses_chill", balcony, FurnitureSeats.DECKCHAIR, time = h(9) to h(19)))
        add(RoomActivity(BehaviorRooms.ROOM_BALCONY_SMOKE, balcony, piece = RoomFurniture.RAILING))
        add(RoomActivity("lr_telescope", balcony, piece = RoomFurniture.RAILING))
        add(RoomActivity("act_look_binoculars", balcony, piece = RoomFurniture.RAILING))
        BalconyBehaviors.ALL.forEach { add(RoomActivity(it.id, balcony, piece = RoomFurniture.RAILING)) }
        // Brings its own flower pot, so it also works without the palm.
        add(RoomActivity("lr_watering_plant", balcony))
        add(RoomActivity("lr_campfire_marshmallow", balcony, time = h(18) to h(24)))
        add(RoomActivity("lr_hammock", balcony))
        add(RoomActivity("lr_fishing", balcony))
        add(RoomActivity("lr_swing", balcony))

        // ---------------------------------------------------------------- any room
        // The engine only allows it while the tree is in view (December, living room).
        add(RoomActivity(SeasonalBehaviors.CHRISTMAS_TREE_GIFT, null, piece = RoomFurniture.CHRISTMAS_TREE, beside = true))
    }

    private val BY_ID: Map<String, RoomActivity> = ALL.associateBy { it.id }

    fun of(id: String?): RoomActivity? = id?.let(BY_ID::get)
}
