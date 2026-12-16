package com.pixelpet.companion.engine

import kotlin.random.Random

/**
 * Core finite states for Phase 1. Designed to expand in Phase 2 with sleep, reactions, and mini-events.
 */
enum class PetState {
    IDLE,
    WALK,
    FALL,
    DRAG,
    SIT_ON_LEDGE,
}

enum class PetDirection {
    LEFT,
    RIGHT,
}

/**
 * Phase 2 extension hook for moods and context-aware animations.
 */
enum class PetMood {
    NEUTRAL,
    HAPPY,
    CURIOUS,
    SLEEPY,
}

enum class PetSpriteFrame {
    IDLE,
    WALK_1,
    WALK_2,
    FALL,
    DRAG,
    SIT,
}

data class PetScreenBounds(
    val widthPx: Int,
    val heightPx: Int,
    val topInsetPx: Int = 0,
    val bottomInsetPx: Int = 0,
)

data class PetRenderSnapshot(
    val x: Int,
    val y: Int,
    val state: PetState,
    val direction: PetDirection,
    val frame: PetSpriteFrame,
    val mood: PetMood,
)

/**
 * Behavior decision policy separated from [PetEngine] physics so Phase 2 can inject
 * mood modifiers, app-specific reactions, and rare random events without rewriting core physics.
 */
interface PetBehaviorPolicy {
    fun nextIdleDelayMs(mood: PetMood): Long
    fun nextWalkDurationSec(mood: PetMood): Float
    fun nextWalkDirection(current: PetDirection, xPx: Int, maxXPx: Int): PetDirection
}

class DefaultPetBehaviorPolicy(
    private val random: Random = Random.Default,
) : PetBehaviorPolicy {

    override fun nextIdleDelayMs(mood: PetMood): Long {
        return when (mood) {
            PetMood.SLEEPY -> random.nextLong(3_200L, 5_500L)
            PetMood.HAPPY, PetMood.CURIOUS -> random.nextLong(1_400L, 2_800L)
            PetMood.NEUTRAL -> random.nextLong(1_800L, 4_200L)
        }
    }

    override fun nextWalkDurationSec(mood: PetMood): Float {
        return when (mood) {
            PetMood.SLEEPY -> 1.2f + random.nextFloat() * 1.3f
            else -> 1.6f + random.nextFloat() * 2.2f
        }
    }

    override fun nextWalkDirection(current: PetDirection, xPx: Int, maxXPx: Int): PetDirection {
        if (maxXPx <= 0) return current
        return when {
            xPx <= 4 -> PetDirection.RIGHT
            xPx >= maxXPx - 4 -> PetDirection.LEFT
            random.nextFloat() < 0.65f -> current
            current == PetDirection.LEFT -> PetDirection.RIGHT
            else -> PetDirection.LEFT
        }
    }
}
