package com.pixelpet.companion.engine

import kotlin.random.Random

/**
 * Behavioral states for the Micro-Companion.
 */
enum class PetState {
    IDLE,
    WALKING,
    PEEKING,
    SLEEPING,
    FALLING,
    READING,
    DRAGGING,
}

/**
 * Body pose layer (Layer 1) selected by state / emotion.
 */
enum class PetPose {
    IDLE,
    HAPPY,
    WALK_1,
    WALK_2,
    WALK_3,
    PEEKING,
    SLEEPING,
    FALLING,
    READING,
    SHY,
    DRAGGING,
}

/**
 * Facial expression layer (Layer 2) decoupled from body pose for flexible combinations.
 */
enum class PetEmotion {
    IDLE,
    HAPPY,
    CURIOUS,
    SURPRISED,
    WINK,
    SHY,
    SLEEPY,
}

enum class PetDirection {
    LEFT,
    RIGHT,
}

/**
 * Complete visual descriptor passed to [PetSpriteProvider] to composite Layer 1 (Body) + Layer 2 (Face).
 */
data class PetAppearance(
    val pose: PetPose,
    val emotion: PetEmotion,
    val isBlinking: Boolean = false,
    val showZzz: Boolean = false,
)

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
    val appearance: PetAppearance,
)

enum class AmbientActivity {
    WALK,
    READ,
    SLEEP,
    EMOTE_CURIOUS,
    EMOTE_WINK,
    EMOTE_SHY,
    EMOTE_HAPPY,
}

/**
 * Behavior decision policy separated from [PetEngine] physics so idle cadence,
 * blinking, sleeping/reading frequencies, and tap reactions remain cleanly customizable.
 */
interface PetBehaviorPolicy {
    fun nextBlinkDelayMs(): Long
    fun nextAmbientDecisionDelayMs(state: PetState): Long
    fun nextWalkDurationSec(): Float
    fun nextWalkDirection(current: PetDirection, xPx: Int, maxXPx: Int): PetDirection
    fun chooseNextIdleActivity(onLedge: Boolean): AmbientActivity
    fun chooseTapReactionEmotion(): PetEmotion
}

class DefaultPetBehaviorPolicy(
    private val random: Random = Random.Default,
) : PetBehaviorPolicy {

    override fun nextBlinkDelayMs(): Long = random.nextLong(2_600L, 5_400L)

    override fun nextAmbientDecisionDelayMs(state: PetState): Long {
        return when (state) {
            PetState.SLEEPING -> random.nextLong(12_000L, 18_000L)
            PetState.READING -> random.nextLong(6_500L, 10_500L)
            PetState.PEEKING -> random.nextLong(6_000L, 10_500L)
            else -> random.nextLong(4_200L, 8_200L)
        }
    }

    override fun nextWalkDurationSec(): Float = 1.6f + random.nextFloat() * 2.0f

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

    override fun chooseNextIdleActivity(onLedge: Boolean): AmbientActivity {
        val roll = random.nextFloat()
        return if (onLedge) {
            when {
                roll < 0.25f -> AmbientActivity.READ
                roll < 0.42f -> AmbientActivity.SLEEP
                roll < 0.60f -> AmbientActivity.EMOTE_CURIOUS
                roll < 0.76f -> AmbientActivity.EMOTE_WINK
                roll < 0.90f -> AmbientActivity.EMOTE_SHY
                else -> AmbientActivity.EMOTE_HAPPY
            }
        } else {
            when {
                roll < 0.44f -> AmbientActivity.WALK
                roll < 0.62f -> AmbientActivity.READ
                roll < 0.76f -> AmbientActivity.SLEEP
                roll < 0.84f -> AmbientActivity.EMOTE_CURIOUS
                roll < 0.90f -> AmbientActivity.EMOTE_WINK
                roll < 0.95f -> AmbientActivity.EMOTE_SHY
                else -> AmbientActivity.EMOTE_HAPPY
            }
        }
    }

    override fun chooseTapReactionEmotion(): PetEmotion {
        val options = listOf(
            PetEmotion.HAPPY,
            PetEmotion.WINK,
            PetEmotion.SHY,
            PetEmotion.CURIOUS,
        )
        return options[random.nextInt(options.size)]
    }
}
