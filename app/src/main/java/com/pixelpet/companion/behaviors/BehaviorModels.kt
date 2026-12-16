package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.BehaviorCategory
import com.pixelpet.companion.engine.DailyMood
import com.pixelpet.companion.engine.PetAppearance
import com.pixelpet.companion.engine.PetDirection
import com.pixelpet.companion.engine.PetState
import com.pixelpet.companion.engine.TimeOfDaySlot

/**
 * Single animated frame within a declarative behavior definition.
 */
data class BehaviorKeyframe(
    val appearance: PetAppearance,
    val direction: PetDirection? = null,
    val durationMs: Long = 220L
)

/**
 * Encapsulated behavior variant, micro-activity, or ultra-rare event.
 * Pure Kotlin (JVM-testable) with duration, cooldown, context weights, and keyframes.
 */
data class BehaviorDefinition(
    val id: String,
    val category: BehaviorCategory,
    val targetState: PetState,
    val minDurationMs: Long,
    val maxDurationMs: Long,
    val cooldownMs: Long,
    val weight: Double = 1.0,
    val frameIntervalMs: Long = 180L,
    val loopKeyframes: Boolean = true,
    val requiresCameraCutout: Boolean = false,
    val requiresNotificationBurst: Boolean = false,
    val allowedTimeSlots: Set<TimeOfDaySlot>? = null,
    val timeBoosts: Map<TimeOfDaySlot, Double> = emptyMap(),
    val moodBoosts: Map<DailyMood, Double> = emptyMap(),
    val keyframes: List<BehaviorKeyframe>
) {
    fun effectiveWeight(timeSlot: TimeOfDaySlot, mood: DailyMood): Double {
        if (allowedTimeSlots != null && timeSlot !in allowedTimeSlots) {
            return 0.0
        }
        val timeMultiplier = timeBoosts[timeSlot] ?: 1.0
        val moodMultiplier = moodBoosts[mood] ?: 1.0
        return (weight * timeMultiplier * moodMultiplier).coerceAtLeast(0.0)
    }
}
