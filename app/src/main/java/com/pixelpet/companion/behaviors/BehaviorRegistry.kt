package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.BehaviorCategory

/**
 * Central behavior registry indexed by ID and category.
 * Eliminates scattered behavioral if/else & when trees across engine/services.
 */
object BehaviorRegistry {

    val ALL: List<BehaviorDefinition> =
        TriggerBehaviors.ALL +
            IdleActivityBehaviors.ALL +
            RareEventBehaviors.ALL

    val BY_ID: Map<String, BehaviorDefinition> = ALL.associateBy { it.id }

    val BY_CATEGORY: Map<BehaviorCategory, List<BehaviorDefinition>> = ALL.groupBy { it.category }

    fun get(id: String): BehaviorDefinition? = BY_ID[id]

    fun byCategory(category: BehaviorCategory): List<BehaviorDefinition> =
        BY_CATEGORY[category].orEmpty()

    val ALL_CAMERA_MICRO_ACTIVITIES: List<BehaviorDefinition> =
        byCategory(BehaviorCategory.CAMERA_FURNITURE) +
            byCategory(BehaviorCategory.IDLE_SPORT) +
            byCategory(BehaviorCategory.IDLE_CHILL) +
            byCategory(BehaviorCategory.IDLE_CREATIVE) +
            byCategory(BehaviorCategory.IDLE_TIME)
}
