package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.BehaviorCategory
import com.pixelpet.companion.engine.DailyMood
import com.pixelpet.companion.engine.Holiday
import com.pixelpet.companion.engine.PetAppearance
import com.pixelpet.companion.engine.PetDirection
import com.pixelpet.companion.engine.PetEmote
import com.pixelpet.companion.engine.PetState
import com.pixelpet.companion.engine.Season
import com.pixelpet.companion.engine.TimeOfDaySlot
import com.pixelpet.companion.engine.ZoneMotionMode

/**
 * Single animated frame within a declarative behavior definition.
 */
data class BehaviorKeyframe(
    val appearance: PetAppearance,
    val direction: PetDirection? = null,
    val durationMs: Long = 220L
)

/**
 * Encapsulated behavior variant, micro-activity, app/hardware reaction, seasonal event, or rare event.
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
    val quietFriendly: Boolean = true,
    val suppressOutfit: Boolean = false,
    val zoneMotion: ZoneMotionMode = ZoneMotionMode.STATIONARY,
    val defaultEmote: PetEmote = PetEmote.NONE,
    val allowedTimeSlots: Set<TimeOfDaySlot>? = null,
    val allowedSeasons: Set<Season>? = null,
    val allowedHoliday: Holiday? = null,
    val timeBoosts: Map<TimeOfDaySlot, Double> = emptyMap(),
    val moodBoosts: Map<DailyMood, Double> = emptyMap(),
    val keyframes: List<BehaviorKeyframe>
) {
    fun effectiveWeight(
        timeSlot: TimeOfDaySlot,
        mood: DailyMood,
        season: Season? = null,
        holiday: Holiday = Holiday.NONE,
        quietMode: Boolean = false
    ): Double {
        if (allowedTimeSlots != null && timeSlot !in allowedTimeSlots) {
            return 0.0
        }
        if (allowedSeasons != null && (season == null || season !in allowedSeasons)) {
            return 0.0
        }
        if (allowedHoliday != null && holiday != allowedHoliday) {
            return 0.0
        }
        val timeMultiplier = timeBoosts[timeSlot] ?: 1.0
        val moodMultiplier = moodBoosts[mood] ?: 1.0
        val quietMultiplier = when {
            !quietMode -> 1.0
            quietFriendly -> 1.75
            else -> 0.15
        }
        return (weight * timeMultiplier * moodMultiplier * quietMultiplier).coerceAtLeast(0.0)
    }
}
