package com.pixelpet.companion.engine

import com.pixelpet.companion.behaviors.BehaviorRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Dec. 2026 „eigenes Leben mit Sinn“: own activities only where and when they make sense. */
class OwnLifeTest {

    @Test
    fun noAcrobaticsAndSportOnlyInTheLivingRoom() {
        for (room in PetRoom.entries) {
            listOf("act_handstand", "lr_pullups", "lr_skateboard", "lr_mini_trampoline", "act_shadow_boxing",
                "lr_ball_kick_camera", "act_balance_ball", "lr_jogging", "lr_butterfly_chase").forEach { id ->
                assertFalse("$id retired ($room)", BehaviorRooms.allows(id, room))
            }
        }
        assertFalse("retired also without rooms", BehaviorRooms.allows("act_handstand", null, roomsActive = false))
        listOf("lr_jump_rope", "lr_hula_hoop", "act_dumbbell_curl", "act_jumping_jacks").forEach { id ->
            assertEquals("no space on the balcony right of the camera", setOf(PetRoom.LIVING), BehaviorRooms.roomsOf(id))
            assertFalse(BehaviorRooms.allows(id, PetRoom.KITCHEN))
            assertFalse(BehaviorRooms.allows(id, PetRoom.BALCONY))
            assertTrue(BehaviorRooms.fitsTime(id, 9 * 60))
            assertFalse("no sport in the evening", BehaviorRooms.fitsTime(id, 20 * 60))
            assertTrue(BehaviorRooms.weightScale(id) < 0.5)
        }
        assertFalse(BehaviorRooms.allows("lr_cooking", PetRoom.LIVING))
        assertTrue(BehaviorRooms.allows("lr_cooking_clumsy", PetRoom.KITCHEN))
        assertTrue(BehaviorRooms.allows("act_bubblegum_pop", PetRoom.LIVING))
        assertFalse(BehaviorRooms.allows("act_bubblegum_pop", PetRoom.BATH))
    }

    @Test
    fun retiredCampfireNeverStartsOnItsOwn() {
        val rare = mutableSetOf<String>()
        for (seed in 1..400) {
            // A fresh director has no rare-event cooldown yet, so every pick may roll one.
            val director = BehaviorDirector(Random(seed))
            for (i in 0 until 60) {
                val pick = director.pickNextCameraBehavior(
                    nowMs = 1_000_000L + i * 60_000L,
                    timeSlot = TimeOfDaySlot.EVENING,
                    hasCameraCutout = true,
                    allowMicroAndRare = true
                ) ?: continue
                if (pick.category == BehaviorCategory.RARE_EVENT) rare += pick.id
            }
        }
        assertFalse("retired campfire came back: $rare", "rare_campfire" in rare)
        assertTrue("the other rare events still happen: $rare", "rare_cat_visit" in rare && "rare_mini_ufo" in rare)
    }

    @Test
    fun ritualsOnlyAtTheirTime() {
        assertTrue(BehaviorRooms.fitsTime("act_morning_brush_teeth", 7 * 60))
        assertFalse(BehaviorRooms.fitsTime("act_morning_brush_teeth", 21 * 60))
        assertTrue(BehaviorRooms.fitsTime("act_evening_candle", 23 * 60))
        assertTrue(BehaviorRooms.fitsTime("act_evening_candle", 60))
        assertFalse(BehaviorRooms.fitsTime("act_evening_candle", 10 * 60))
        assertFalse(BehaviorRooms.fitsTime("lr_campfire_marshmallow", 11 * 60))
        assertTrue(BehaviorRooms.fitsTime("room_sofa_tv", 11 * 60))
    }

    @Test
    fun everyOwnActivityInTheKitchenFitsTheKitchen() {
        val director = BehaviorDirector(Random(3))
        var now = 1_000_000L
        val picked = mutableSetOf<String>()
        repeat(400) {
            now += 30 * 60_000L
            val def = director.pickNextCameraBehavior(
                nowMs = now,
                timeSlot = TimeOfDaySlot.MIDDAY,
                hasCameraCutout = true,
                allowMicroAndRare = true,
                allow = { id -> BehaviorRooms.allows(id, PetRoom.KITCHEN) && BehaviorRooms.fitsTime(id, 13 * 60) },
                weightOf = BehaviorRooms::weightScale
            )
            def?.let { picked += it.id }
        }
        val sporty = picked.filter { id ->
            BehaviorRegistry.get(id)?.category in setOf(BehaviorCategory.IDLE_SPORT, BehaviorCategory.LIVING_ROOM_SPORT)
        }
        assertTrue("no sport in the kitchen: $sporty", sporty.isEmpty())
        assertTrue("kitchen things happen: $picked", "lr_cooking" in picked || "act_pizza_snack" in picked)
    }
}
