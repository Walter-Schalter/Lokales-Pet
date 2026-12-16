package com.pixelpet.companion.engine

/**
 * Top-level state machine modes for the Phase 2/3/4 companion.
 */
enum class PetState {
    IDLE_CAMERA,
    MOVING_TO_TARGET,
    MICRO_ACTIVITY,
    KEYBOARD_ACTIVE,
    KEYBOARD_EXHAUSTED,
    PASSWORD_HIDE,
    MUSIC_VIBING,
    READING,
    DOOMSCROLL_SHOCK,
    CHARGING_REACTION,
    BATTERY_LOW,
    UNLOCK_GREETING,
    NOTIFICATION_REACT,
    VOLUME_SHOCK,
    DIZZY,
    CAMERA_INTERACTION,
    SLEEPING,
    RARE_EVENT,
    HIDDEN_FULLSCREEN,
    PORTRAIT_VIDEO_CORNER
}

/**
 * Controls render cadence for strict 60 FPS / low-FPS / 0-FPS separation.
 */
enum class LoopMode {
    MOVING_60_FPS,
    STATIONARY_LOW_FPS,
    STOPPED_0_FPS
}

/**
 * Fixed camera cutout resting side chosen by the user.
 */
enum class CameraSide {
    LEFT,
    RIGHT
}

/**
 * Semantic location anchor for the companion.
 */
enum class PetEdge {
    TOP,
    LEFT,
    RIGHT,
    BOTTOM,
    UI_LEDGE
}

/**
 * Subtle rotating mood of the day adjusting default face & weights.
 */
enum class DailyMood(val defaultEmotion: PetEmotion) {
    ACTIVE(PetEmotion.HAPPY),
    RELAXED(PetEmotion.NEUTRAL),
    PLAYFUL(PetEmotion.PLAYFUL),
    SLEEPY(PetEmotion.ANNOYED)
}

/**
 * Time-of-day window for context-weighted idle activities.
 */
enum class TimeOfDaySlot {
    MORNING,    // 06:00 - 09:30
    MIDDAY,     // 12:00 - 14:30
    DAYTIME,    // 09:30 - 12:00, 14:30 - 21:00
    EVENING,    // 21:00 - 23:30
    NIGHT       // 23:30 - 06:00
}

/**
 * Functional grouping for registry lookup and anti-repeat tracking.
 */
enum class BehaviorCategory {
    UNLOCK,
    NOTIFICATION,
    MUSIC,
    CHARGING,
    READING,
    KEYBOARD,
    SYSTEM_REACTION,
    CAMERA_FURNITURE,
    IDLE_SPORT,
    IDLE_CHILL,
    IDLE_CREATIVE,
    IDLE_TIME,
    RARE_EVENT,
    SLEEP,
    INTERACTION
}

enum class EyeLookDirection {
    CENTER,
    DOWN,
    LEFT,
    RIGHT,
    UP
}

enum class PetDirection {
    LEFT,
    RIGHT
}

/**
 * Grounded 24x24 body postures (all grounded poses touch row 23).
 */
enum class PetPose {
    IDLE,
    IDLE_SQUISH,
    WALK_A,
    WALK_B,
    CLIMB_A,
    CLIMB_B,
    SLIDE,
    SIT,
    SIT_DANGLE,
    LEAN_CAMERA,
    PEEK_BEHIND_CAMERA,
    HANG_CAMERA,
    STRETCH,
    CURL_DUMBBELL,
    JUMPING_JACK_A,
    JUMPING_JACK_B,
    HANDSTAND,
    SHADOW_BOX_A,
    SHADOW_BOX_B,
    YOYO,
    GAMING_HANDHELD,
    EATING,
    DRINKING,
    MEDITATE_FLOAT,
    PAINTING,
    SWEEPING,
    RUBIKS_CUBE,
    READ,
    TYPING_LEFT,
    TYPING_RIGHT,
    COVER_EYES,
    COVER_EARS,
    SHY_COVER,
    FLEX_MUSCLES,
    DUCK_DODGE,
    CLING_PANIC,
    PET_CAT,
    EXHAUSTED,
    SLEEP
}

/**
 * Swappable 12x6 eye/mouth face layers.
 */
enum class PetEmotion {
    NEUTRAL,
    HAPPY,
    BLUSH,
    ANNOYED,
    SHOCKED,
    EXHAUSTED,
    DIZZY,
    SLEEPY,
    PLAYFUL,
    CURIOUS,
    COOL,
    FOCUSED,
    PANIC,
    SINGING,
    GREETING,
    OVERWHELMED,
    SHY_AWAY
}

/**
 * Modular 1-bit/2-bit prop overlays composited onto the 24x24 grid.
 */
enum class PetProp {
    NONE,
    HEADPHONES,
    MUSIC_NOTE_A,
    MUSIC_NOTE_B,
    BOOK,
    NEWSPAPER,
    READING_GLASSES,
    SCROLL,
    COFFEE_CUP,
    COFFEE_STEAM,
    ENERGY_DRINK,
    LIGHTNING_BOLT,
    POWER_AURA_A,
    POWER_AURA_B,
    NIGHT_CAP,
    ZZZ_SMALL,
    ZZZ_LARGE,
    SWEAT_DROP_A,
    SWEAT_DROP_B,
    HEART,
    EXCLAMATION,
    ENVELOPE,
    BINOCULARS,
    SOUND_WAVES,
    SUNGLASSES,
    GUITAR,
    DJ_DECK,
    BATON,
    LAPTOP,
    DUMBBELL,
    YOYO_DOWN,
    GAMEBOY,
    BUBBLEGUM_SMALL,
    BUBBLEGUM_BIG,
    PIZZA_SLICE,
    RAMEN_BOWL,
    BALANCE_BALL,
    PAINT_BRUSH,
    PAPER_PLANE_OUT,
    BROOM,
    RUBIKS_CUBE,
    TOOTHBRUSH,
    CANDLE_A,
    CANDLE_B,
    POPCORN_BAG,
    UFO_BEAM,
    CAMPFIRE_MARSHMALLOW,
    PIXEL_CAT,
    WIZARD_CROWN,
    INCOMING_PLANE,
    GLITCH_OVERLAY
}

data class PetRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
}

/**
 * Complete declarative visual description of one rendered frame.
 */
data class PetAppearance(
    val pose: PetPose = PetPose.IDLE,
    val emotion: PetEmotion = PetEmotion.HAPPY,
    val prop: PetProp = PetProp.NONE,
    val secondaryProp: PetProp = PetProp.NONE,
    val eyeLook: EyeLookDirection = EyeLookDirection.CENTER,
    val isBlinking: Boolean = false,
    val offsetXpx: Int = 0,
    val offsetYpx: Int = 0
)

/**
 * Display and cutout metrics in pixels. All visible movement clamps strictly inside.
 */
data class PetScreenBounds(
    val widthPx: Int,
    val heightPx: Int,
    val density: Float,
    val safeTopPx: Int = 0,
    val safeBottomPx: Int = 0,
    val safeLeftPx: Int = 0,
    val safeRightPx: Int = 0,
    val cameraCutoutLeftPx: Int = 0,
    val cameraCutoutRightPx: Int = 0,
    val cameraCutoutBottomPx: Int = 0,
    val hasCameraCutout: Boolean = false,
    val isLandscape: Boolean = false
)

/**
 * Immutable snapshot emitted by PetEngine to PetOverlayService.
 */
data class PetRenderSnapshot(
    val xPx: Float = 0f,
    val yPx: Float = 0f,
    val alphaMultiplier: Float = 1f,
    val visible: Boolean = true,
    val touchable: Boolean = false,
    val loopMode: LoopMode = LoopMode.STOPPED_0_FPS,
    val frameIntervalMs: Long = 160L,
    val direction: PetDirection = PetDirection.RIGHT,
    val appearance: PetAppearance = PetAppearance(),
    val state: PetState = PetState.IDLE_CAMERA,
    val activeBehaviorId: String? = null,
    val dailyMood: DailyMood = DailyMood.ACTIVE
)
