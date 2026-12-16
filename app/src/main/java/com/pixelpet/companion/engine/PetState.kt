package com.pixelpet.companion.engine

/**
 * Behavioral states for the Phase 2 Free-Roam Micro-Companion.
 */
enum class PetState {
    IDLE,
    ROAMING_EDGE,
    CLIMBING,
    SLIDING,
    CROSSING_ROPE,
    CROSSING_PARACHUTE,
    CROSSING_SPRINT,
    UI_PERCH,
    MICRO_ACTIVITY,
    KEYBOARD_TYPING,
    KEYBOARD_EXHAUSTED,
    PASSWORD_HIDE,
    MUSIC_VIBING,
    READING,
    DOOMSCROLL_SHOCK,
    BATTERY_LOW,
    BATTERY_CHARGE,
    DIZZY,
    SLEEPING,
    RARE_EVENT,
    HIDDEN_FULLSCREEN,
    VIDEO_POPCORN,
    FALLING,
    DRAGGING,
    ANNOYED_HIDE,
}

/**
 * Three-tier execution cadence separating 60 FPS movement from low-FPS animations and 0 FPS rest.
 */
enum class LoopMode {
    STOPPED_0_FPS,
    EVENT_DRIVEN,
    STATIONARY_7_FPS,
    ACTIVE_60_FPS,
}

enum class PetEdge {
    TOP,
    LEFT,
    RIGHT,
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

enum class MicroActivityType {
    JUGGLE,
    KICK_PEBBLE,
    STRETCH_YAWN,
    PUSHUPS,
    BINOCULARS,
    CURIOUS_LOOK,
}

enum class RareEventType {
    CAMERA_SLIP,
    PIXEL_INSECT,
    COFFEE_BREAK,
    PIXEL_TOWER,
    FISHING,
}

enum class KeyboardSubMode {
    BONGO_POUND,
    KEY_SPRINT,
}

enum class EyeLookDirection {
    CENTER,
    LEFT,
    RIGHT,
    DOWN,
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
 * Body pose layer (Layer 1) selected by state / animation phase.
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
    CLIMB_1,
    CLIMB_2,
    SLIDE,
    SWING_ROPE,
    SPRINT_1,
    SPRINT_2,
    SIT_DANGLE_1,
    SIT_DANGLE_2,
    BONGO_LEFT,
    BONGO_RIGHT,
    EXHAUSTED,
    COVER_EYES,
    VIBE_UP,
    VIBE_DOWN,
    STRETCH,
    PUSHUP_UP,
    PUSHUP_DOWN,
    HANG_EDGE,
    DRAG_TIRED_1,
    DRAG_TIRED_2,
}

/**
 * Facial expression layer (Layer 2) decoupled from body pose.
 */
enum class PetEmotion {
    IDLE,
    HAPPY,
    CURIOUS,
    SURPRISED,
    WINK,
    SHY,
    SLEEPY,
    ANNOYED,
    EXHAUSTED,
    DIZZY,
    SEASICK,
    TIRED,
    YAWN,
}

/**
 * Modular 1-bit/2-bit pixel prop overlays (Layer 3).
 */
enum class PetProp {
    HEADPHONES,
    BOOK,
    BOOK_FLIP,
    COFFEE,
    PARACHUTE,
    ROPE,
    NIGHTCAP,
    BINOCULARS,
    FISHING_ROD,
    POPCORN,
    SWEAT_DROPS,
    ZZZ,
    MUSIC_NOTES,
    HEART,
    LIGHTNING,
    JUGGLE_DOTS,
    PEBBLE,
    INSECT,
    BLOCK_TOWER,
}

enum class PetDirection {
    LEFT,
    RIGHT,
}

/**
 * Complete visual descriptor passed to [PetSpriteProvider] to composite
 * Layer 1 (Body) + Layer 2 (Face) + Layer 3 (Props).
 */
data class PetAppearance(
    val pose: PetPose,
    val emotion: PetEmotion,
    val isBlinking: Boolean = false,
    val showZzz: Boolean = false,
    val lookDirection: EyeLookDirection = EyeLookDirection.CENTER,
    val props: Set<PetProp> = emptySet(),
    val propFrame: Int = 0,
)

data class PetScreenBounds(
    val widthPx: Int,
    val heightPx: Int,
    val topInsetPx: Int = 0,
    val bottomInsetPx: Int = 0,
    val cutoutRect: PetRect? = null,
) {
    val isLandscape: Boolean
        get() = widthPx > heightPx
}

data class PetRenderSnapshot(
    val x: Int,
    val y: Int,
    val state: PetState,
    val direction: PetDirection,
    val appearance: PetAppearance,
    val alphaMultiplier: Float = 1f,
    val sizeScale: Float = 1f,
    val isVisible: Boolean = true,
    val forceNotTouchable: Boolean = false,
    val loopMode: LoopMode = LoopMode.EVENT_DRIVEN,
)
