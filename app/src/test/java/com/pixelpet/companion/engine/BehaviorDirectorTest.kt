package com.pixelpet.companion.engine

import com.pixelpet.companion.behaviors.BehaviorRegistry
import com.pixelpet.companion.behaviors.IdleActivityBehaviors
import com.pixelpet.companion.behaviors.RareEventBehaviors
import com.pixelpet.companion.behaviors.TriggerBehaviors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BehaviorDirectorTest {

    @Test
    fun registryContainsRequiredPhase3And4VarietyAndCounts() {
        assertEquals(5, TriggerBehaviors.UNLOCK_VARIANTS.size)
        assertEquals(4, TriggerBehaviors.NOTIFICATION_VARIANTS.size)
        assertEquals(5, TriggerBehaviors.MUSIC_VARIANTS.size)
        assertEquals(4, TriggerBehaviors.CHARGING_VARIANTS.size)
        assertEquals(4, TriggerBehaviors.READING_VARIANTS.size)
        assertEquals(3, TriggerBehaviors.KEYBOARD_VARIANTS.size)
        assertEquals(3, TriggerBehaviors.SYSTEM_REACTIONS.size)

        // All charging variants span 3.5-4.0s
        TriggerBehaviors.CHARGING_VARIANTS.forEach { def ->
            assertTrue("${def.id} minDuration >= 3500", def.minDurationMs >= 3500L)
            assertTrue("${def.id} maxDuration <= 4200", def.maxDurationMs <= 4200L)
        }

        // All music variants run decelerated relaxed cadence (~280-320ms)
        TriggerBehaviors.MUSIC_VARIANTS.forEach { def ->
            assertTrue("${def.id} frameInterval >= 280", def.frameIntervalMs >= 280L)
        }

        // 3 camera furniture + 22 micro-activities = 25 idle camera activities
        assertEquals(3, IdleActivityBehaviors.CAMERA_FURNITURE.size)
        assertEquals(22, BehaviorRegistry.ALL_CAMERA_MICRO_ACTIVITIES.size - 3)
        assertEquals(25, BehaviorRegistry.ALL_CAMERA_MICRO_ACTIVITIES.size)

        // 6 ultra-rare + rare_camera_slip = 7 rare events
        assertEquals(7, RareEventBehaviors.ALL.size)
    }

    @Test
    fun antiRepeatPreventsImmediateDuplicatesAcrossTriggersAndIdle() {
        val director = BehaviorDirector(Random(42))
        var now = 100_000L

        val unlockIds = mutableListOf<String>()
        repeat(6) {
            val pick = director.pickTriggerVariant(
                category = BehaviorCategory.UNLOCK,
                nowMs = now,
                timeSlot = TimeOfDaySlot.DAYTIME,
                hasCameraCutout = true
            )
            assertNotNull(pick)
            unlockIds.add(pick!!.id)
            now += 10_000L
        }
        for (i in 1 until unlockIds.size) {
            assertNotEquals("Adjacent unlock variants must differ", unlockIds[i - 1], unlockIds[i])
        }

        val idleIds = mutableListOf<String>()
        repeat(8) {
            val pick = director.pickNextCameraBehavior(
                nowMs = now,
                timeSlot = TimeOfDaySlot.MORNING,
                hasCameraCutout = true,
                allowMicroAndRare = true
            )
            assertNotNull(pick)
            idleIds.add(pick!!.id)
            now += 50_000L
        }
        for (i in 1 until idleIds.size) {
            assertNotEquals("Adjacent idle activities must differ", idleIds[i - 1], idleIds[i])
        }
    }

    @Test
    fun notificationBurstSelectsOverwhelmedVariantWithCooldown() {
        val director = BehaviorDirector(Random(7))
        val first = director.pickTriggerVariant(
            category = BehaviorCategory.NOTIFICATION,
            nowMs = 10_000L,
            timeSlot = TimeOfDaySlot.DAYTIME,
            hasCameraCutout = true,
            isNotificationBurst = true
        )
        assertEquals("notif_burst_overwhelmed", first?.id)

        // Immediate second burst falls back cleanly to normal alert instead of spamming burst
        val second = director.pickTriggerVariant(
            category = BehaviorCategory.NOTIFICATION,
            nowMs = 12_000L,
            timeSlot = TimeOfDaySlot.DAYTIME,
            hasCameraCutout = true,
            isNotificationBurst = true
        )
        assertNotNull(second)
        assertNotEquals("notif_burst_overwhelmed", second!!.id)
    }

    @Test
    fun timeSlotsAndDailyMoodRotationWorkAccurately() {
        assertEquals(TimeOfDaySlot.MORNING, BehaviorDirector.timeSlotFor(7, 30))
        assertEquals(TimeOfDaySlot.MIDDAY, BehaviorDirector.timeSlotFor(13, 0))
        assertEquals(TimeOfDaySlot.DAYTIME, BehaviorDirector.timeSlotFor(16, 45))
        assertEquals(TimeOfDaySlot.EVENING, BehaviorDirector.timeSlotFor(22, 15))
        assertEquals(TimeOfDaySlot.NIGHT, BehaviorDirector.timeSlotFor(23, 35))
        assertEquals(TimeOfDaySlot.NIGHT, BehaviorDirector.timeSlotFor(3, 15))

        val director = BehaviorDirector(Random(123))
        val t0 = 1_000L
        val m0 = director.currentDailyMood(t0)
        // Still same mood 1 hour later
        assertEquals(m0, director.currentDailyMood(t0 + 60L * 60L * 1000L))
        // Rotates cleanly after > 4 hours
        val mLater = director.currentDailyMood(t0 + 5L * 60L * 60L * 1000L)
        assertNotEquals(m0, mLater)
    }

    @Test
    fun ultraRareGlobalCooldownBlocksBackToBackRareSpawns() {
        // Triggering rare_mini_glitch locks global 4h cooldown
        val director = BehaviorDirector(Random(99))
        val glitch = director.getBehaviorById("rare_mini_glitch", 50_000L)
        assertNotNull(glitch)
        // Even calling again within 12h per-event cooldown returns null
        assertNull(director.getBehaviorById("rare_mini_glitch", 100_000L, respectCooldown = true))
    }
}
