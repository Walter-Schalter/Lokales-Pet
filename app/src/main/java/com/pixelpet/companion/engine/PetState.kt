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
    GLIDING,
}

/**
 * Unobtrusive resting dock spots: beside the front punch-hole camera or half-peeking from a side edge.
 */
enum class PetParkSpot {
    CAMERA_LEFT,
    CAMERA_RIGHT,
    SIDE_LEFT,
    SIDE_RIGHT,
}

/**
 * Pure Kotlin screen-space rectangle (e.g. display cutout bounding rect) for JVM-testable physics.
 */
data class PetRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2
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
    val cutoutRect: PetRect? = null,
)

data class PetRenderSnapshot(
    val x: Int,
    val y: Int,
    val state: PetState,
    val direction: PetDirection,
    val appearance: PetAppearance,
)

enum class AmbientActivity {
    READ,
    SLEEP,
    PEEK,
    EMOTE_CURIOUS,
    EMOTE_WINK,
    EMOTE_SHY,
    EMOTE_HAPPY,
}

/**
 * Behavior decision policy separated from [PetEngine] physics so idle cadence,
 * blinking, sleeping/reading frequencies, park switching (3-8 min), and tap reactions remain customizable.
 */
interface PetBehaviorPolicy {
    fun nextBlinkDelayMs(): Long
    fun nextAmbientDecisionDelayMs(state: PetState): Long
    fun nextParkSwitchDelayMs(): Long
    fun nextSidePeekHeightFraction(): Float
    fun chooseNextIdleActivity(onLedge: Boolean, parkSpot: PetParkSpot): AmbientActivity
    fun chooseTapReactionEmotion(): PetEmotion
}

class DefaultPetBehaviorPolicy(
    private val random: Random = Random.Default,
) : PetBehaviorPolicy {

    override fun nextBlinkDelayMs(): Long = random.nextLong(2_600L, 5_400L)

    override fun nextAmbientDecisionDelayMs(state: PetState): Long {
        return when (state) {
            PetState.SLEEPING -> random.nextLong(14_000L, 22_000L)
            PetState.READING -> random.nextLong(7_000L, 12_000L)
            PetState.PEEKING -> random.nextLong(6_000L, 10_500L)
            else -> random.nextLong(5_000L, 9_500L)
        }
    }

    // 3 to 8 minutes between alternating park spot transitions (Camera <-> Side-Peek)
    override fun nextParkSwitchDelayMs(): Long = random.nextLong(180_000L, 480_000L)

    // Upper third of display (20%..35% height), above thumb zone & Samsung Edge Panel
    override fun nextSidePeekHeightFraction(): Float = 0.20f + random.nextFloat() * 0.15f

    override fun chooseNextIdleActivity(onLedge: Boolean, parkSpot: PetParkSpot): AmbientActivity {
        val roll = random.nextFloat()
        return when {
            onLedge -> when {
                roll < 0.26f -> AmbientActivity.READ
                roll < 0.44f -> AmbientActivity.SLEEP
                roll < 0.62f -> AmbientActivity.EMOTE_CURIOUS
                roll < 0.78f -> AmbientActivity.EMOTE_WINK
                roll < 0.90f -> AmbientActivity.EMOTE_SHY
                else -> AmbientActivity.EMOTE_HAPPY
            }

            parkSpot == PetParkSpot.CAMERA_LEFT || parkSpot == PetParkSpot.CAMERA_RIGHT -> when {
                roll < 0.28f -> AmbientActivity.SLEEP
                roll < 0.50f -> AmbientActivity.PEEK
                roll < 0.68f -> AmbientActivity.EMOTE_CURIOUS
                roll < 0.80f -> AmbientActivity.EMOTE_WINK
                roll < 0.90f -> AmbientActivity.EMOTE_SHY
                else -> AmbientActivity.EMOTE_HAPPY
            }

            else -> when {
                roll < 0.25f -> AmbientActivity.SLEEP
                roll < 0.45f -> AmbientActivity.READ
                roll < 0.65f -> AmbientActivity.EMOTE_CURIOUS
                roll < 0.80f -> AmbientActivity.EMOTE_WINK
                roll < 0.90f -> AmbientActivity.EMOTE_SHY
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
