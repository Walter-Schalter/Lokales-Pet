package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.BehaviorCategory

/**
 * Central behavior registry indexed by ID and category across triggers, app contexts,
 * seasonal/holiday specials, weather reactions, portal events, reunion, gifts, clumsy moments,
 * idle micro-activities, living-room activities, and ultra-rare events.
 */
object BehaviorRegistry {

    private val CLUMSY_SUBSTITUTE_IDS = setOf(
        "lr_cooking_clumsy",
        "lr_skateboard_clumsy",
        "lr_ball_kick_clumsy"
    )

    val ALL: List<BehaviorDefinition> =
        TriggerBehaviors.ALL +
            AppContextBehaviors.ALL +
            SeasonalBehaviors.ALL +
            IdleActivityBehaviors.ALL +
            LivingRoomBehaviors.ALL +
            ActionAndRitualBehaviors.ALL +
            RareEventBehaviors.ALL +
            PortalBehavior.ULTRA_RARE_EVENTS +
            WeatherBehaviors.ALL +
            ReunionAndGiftBehaviors.ALL +
            ActiveRoommateBehaviors.ALL +
            ZoneBehaviors.ALL +
            RoutineBehaviors.ALL +
            SmallWinBehaviors.ALL +
            RoomBehaviors.ALL +
            BalconyBehaviors.ALL +
            VoiceChatBehaviors.ALL

    val BY_ID: Map<String, BehaviorDefinition> = ALL.associateBy { it.id }

    val BY_CATEGORY: Map<BehaviorCategory, List<BehaviorDefinition>> = ALL.groupBy { it.category }

    fun get(id: String): BehaviorDefinition? = BY_ID[id]

    fun byCategory(category: BehaviorCategory): List<BehaviorDefinition> =
        BY_CATEGORY[category].orEmpty()

    val ALL_ULTRA_RARE_EVENTS: List<BehaviorDefinition> =
        RareEventBehaviors.ALL + PortalBehavior.ULTRA_RARE_EVENTS

    val ALL_CAMERA_MICRO_ACTIVITIES: List<BehaviorDefinition> =
        (byCategory(BehaviorCategory.CAMERA_FURNITURE) +
            byCategory(BehaviorCategory.IDLE_SPORT) +
            byCategory(BehaviorCategory.IDLE_CHILL) +
            byCategory(BehaviorCategory.IDLE_CREATIVE) +
            byCategory(BehaviorCategory.IDLE_TIME) +
            byCategory(BehaviorCategory.LIVING_ROOM_SPORT) +
            byCategory(BehaviorCategory.LIVING_ROOM_CHILL) +
            byCategory(BehaviorCategory.LIVING_ROOM_PLAY) +
            byCategory(BehaviorCategory.SEASONAL) +
            byCategory(BehaviorCategory.HOLIDAY))
            .filter { it.id !in CLUMSY_SUBSTITUTE_IDS }
}
