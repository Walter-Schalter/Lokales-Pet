package com.pixelpet.companion.engine

/**
 * Top-level state machine modes for the Pixel-Pet companion.
 * The companion lives permanently inside the upper status-bar zone beside the front camera cutout
 * (left of status icons) and never descends to the keyboard.
 */
enum class PetState {
    IDLE_CAMERA,
    /** Changing sides with a [ZoneCrossingAnimator] variant (tunnel, door, under, jump). */
    ZONE_CROSSING,
    MOVING_TO_TARGET,
    MICRO_ACTIVITY,
    LIVING_ROOM_ACTIVITY,
    KEYBOARD_ACTIVE,
    KEYBOARD_EXHAUSTED,
    PASSWORD_HIDE,
    MUSIC_VIBING,
    READING,
    SCROLL_ALONG,
    CHARGING_REACTION,
    BEDTIME_CHARGE,
    BATTERY_LOW,
    BATTERY_LOW_WARN,
    BATTERY_FULL,
    HYDRATION_REMINDER,
    UNLOCK_GREETING,
    REUNION_JOY,
    DAILY_GIFT,
    NOTIFICATION_REACT,
    VOLUME_SHOCK,
    DIZZY,
    CAMERA_INTERACTION,
    ACTION_BAR_REACTION,
    SPEN_ACTIVE,
    NAP_SLEEPING,
    SLEEPING,
    RARE_EVENT,
    PORTAL_EVENT,
    WEATHER_REACTION,
    HIDDEN_FULLSCREEN,
    SOCIAL_VIDEO_MODE,
    CAMERA_SELFIE_POSE,
    CAMERA_SNAP,
    TORCH_REACTION,
    BLUETOOTH_READY,
    AIRPLANE_MODE,
    NETWORK_LOST,
    QUIET_SHUSH,
    APP_CONTEXT_REACT,
    TILT_REACTION,
    GLASS_KNOCK,
    LATE_NIGHT_EMPATHY,
    SEASONAL_EVENT,
    // v0.7.0 Aktiver Mitbewohner & Polish
    TILT_BALL_PLAY,
    ZERO_G,
    GENTLE_ROCKING,
    INVITATION_WAITING,
    INVITATION_CHEER,
    LIGHT_PEEKABOO,
    CALL_RINGING,
    CALL_IN_PROGRESS,
    MORNING_SYNC,
    FAST_CHARGE_CHEER,
    THERMAL_REACTION,
    AFTERGLOW_TRANSITION,
    SCROLL_WOBBLE
}

/**
 * Small modular pixel speech bubbles rendered beside the companion's head.
 */
enum class PetEmote {
    NONE,
    HEART,       // ♥
    EXCLAMATION, // !
    QUESTION,    // ?
    MUSIC_NOTE,  // ♪
    ZZZ,         // zZ
    STAR,        // ★
    DOTS,        // ...
    INVITE_RPS,  // Schere-Stein-Papier Einladung
    INVITE_SNACK,// Snack Einladung
    INVITE_BALL, // Ball-Spiel Einladung
    INVITE_ROCK  // Schüttel-/Wiege-Einladung
}

enum class CallAudioState {
    IDLE,
    RINGING,
    IN_CALL
}

enum class DeviceThermalState {
    NORMAL,
    WARM,
    COLD
}

enum class InvitationKind {
    RPS,
    SNACK,
    BALL,
    SHAKE_OR_ROCK
}

/**
 * The two areas beside the camera cutout. HOME = left of the camera (largest free area, notification
 * icons arrive here as "visitors"), LOOKOUT = right of the camera (short stays up to the status icons).
 * Without a usable left area (no cutout / camera too far left) the pet always lives in LOOKOUT.
 */
enum class PetZone {
    HOME,
    LOOKOUT
}

/** Why the pet is currently staying at the lookout. */
enum class LookoutPurpose {
    NONE,
    CASUAL,
    CLOCK,
    BATTERY,
    CROWDED,
    /** A live chip (music, call, timer, navigation) occupies the left of the status bar. */
    LIVE_CHIP,
    /** Idea 10: just out for a cigarette or a coffee on the balcony. */
    BREAK,
    /** Watches the New Year fireworks from the balcony. */
    NEW_YEAR
}

/**
 * Controls how a living-room or idle activity uses the horizontal status-bar zone.
 */
enum class ZoneMotionMode {
    STATIONARY,
    NEXT_TO_CAMERA,
    CENTER_OF_ZONE,
    PATROL_HORIZONTAL,
    RANDOM_SPOT_IN_ZONE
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
 * Two-frame natural blink phase for cute button eyes.
 */
enum class BlinkPhase {
    NONE,
    HALF,
    CLOSED
}

/**
 * Live weather classifications derived from Open-Meteo weather_code and wind_speed_10m.
 */
enum class WeatherCondition {
    NEUTRAL,
    RAIN,
    STRONG_WIND,
    THUNDERSTORM,
    SNOW,
    CLEAR_SUN
}

/**
 * Subtle zone-wide particle / lightning overlay rendered cleanly inside status-bar bounds.
 */
enum class ZoneWeatherEffect {
    NONE,
    RAIN,
    WIND_LEAVES,
    THUNDER_FLASH,
    SNOW
}

/**
 * Tiny 7x7 mini-visitor companion species.
 */
enum class VisitorKind {
    CHICK,
    KITTEN
}

/**
 * Animation frame of the tiny 7x7 mini-visitor.
 */
enum class VisitorFrame {
    IDLE,
    MOVE_A,
    MOVE_B,
    SLEEP,
    WAVE
}

/**
 * Astronomical / calendar season for seasonal idle behavior and outfit weighting.
 */
enum class Season {
    SPRING,
    SUMMER,
    AUTUMN,
    WINTER
}

/**
 * Special calendar occasions & holidays overriding the normal daily outfit.
 */
enum class Holiday {
    NONE,
    VALENTINES,     // 14.02.
    APRIL_FOOLS,    // 01.04.
    EASTER,         // Easter Sunday & Monday (Gauss)
    BIRTHDAY,       // 21.06.
    HALLOWEEN,      // 31.10.
    NIKOLAUS,       // 06.12.
    CHRISTMAS,      // 24.-26.12.
    NEW_YEAR        // 31.12. & 01.01.
}

/**
 * Modular daily, seasonal, and holiday outfit overlay drawn on top of the pet silhouette.
 */
enum class PetOutfit {
    NONE,
    BASEBALL_CAP,
    BEANIE,
    NERD_GLASSES,
    BOW_TIE,
    HEAD_LEAF,
    BANDANA,
    SCARF,
    SPRING_FLOWER,
    SUMMER_SUN_HAT,
    SUMMER_SUNGLASSES,
    WINTER_KNIT_HAT_SCARF,
    PARTY_HAT,
    SANTA_HAT,
    HALLOWEEN_WITCH_HAT,
    HALLOWEEN_GHOST_SHEET,
    VALENTINE_HEARTS,
    APRIL_FOOLS_MUSTACHE,
    EASTER_BUNNY_EARS
}

/**
 * Tilt direction relative to portrait upright orientation.
 */
enum class TiltDirection {
    LEFT,
    RIGHT
}

/**
 * Subtle rotating mood of the day adjusting default face & weights (always friendly/cute).
 */
enum class DailyMood(val defaultEmotion: PetEmotion) {
    ACTIVE(PetEmotion.HAPPY),
    RELAXED(PetEmotion.NEUTRAL),
    PLAYFUL(PetEmotion.HAPPY),
    SLEEPY(PetEmotion.RELAXED_CLOSED)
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
    REUNION,
    DAILY_GIFT,
    NOTIFICATION,
    MUSIC,
    CHARGING,
    BATTERY_FULL,
    READING,
    KEYBOARD,
    SOCIAL_VIDEO,
    HARDWARE_CAMERA,
    HARDWARE_TORCH,
    HARDWARE_BLUETOOTH,
    HARDWARE_CONNECTIVITY,
    HARDWARE_QUIET,
    APP_MAPS,
    APP_SETTINGS,
    APP_SHOPPING,
    APP_CLOCK,
    APP_FITNESS,
    TILT,
    ATTENTION,
    SYSTEM_REACTION,
    CAMERA_FURNITURE,
    IDLE_SPORT,
    IDLE_CHILL,
    IDLE_CREATIVE,
    IDLE_TIME,
    LIVING_ROOM_SPORT,
    LIVING_ROOM_CHILL,
    LIVING_ROOM_PLAY,
    ACTION_BAR,
    SPEN,
    RITUAL,
    SEASONAL,
    HOLIDAY,
    WEATHER,
    PORTAL,
    RARE_EVENT,
    SLEEP,
    INTERACTION,
    LIGHT_REACTION,
    CALL_COMPANION,
    CLIPBOARD_COURIER,
    INVITATION,
    APP_CAMERA,
    APP_MESSENGER,
    APP_GAMES,
    APP_WORK,
    APP_GALLERY,
    APP_FOOD,
    /** Two-zone life: lookout visits, clock check, poking notification icons at home. */
    ZONE_LIFE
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
 * Grounded 24x24 body postures (grounded poses touch row 23).
 */
enum class PetPose {
    IDLE,
    IDLE_SQUISH,
    HOP_STRETCH,
    WAVE_BOTH,
    HOLD_UP_GIFT,
    SIT_BUMP,
    PUSHUP_DOWN,
    PUSHUP_UP,
    PORTAL_SHRINK_A,
    PORTAL_SHRINK_B,
    PORTAL_EMPTY,
    CURLED_UP,
    LEAN_WIND,
    PEEK_PORTAL,
    WALK_A,
    WALK_B,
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
    SLEEP,
    LYING_BELLY,
    LYING_BELLY_KICK,
    SELFIE_POSE,
    SHUSH_FINGER,
    KNOCK_GLASS,
    UPSIDE_DOWN_CAMERA,
    PEEK_BANNER_DOWN,
    PEACE_SIGN
}

/**
 * Swappable 12x6 eye/mouth face layers — strictly friendly, solid & cute (zero angry brows, zero donut eyes).
 */
enum class PetEmotion {
    NEUTRAL,        // solid •_• button eyes
    HAPPY,          // ^_^ cheerful arch eyes
    BLUSH,          // ^w^ + coral cheeks
    EXCITED,        // tall solid button eyes + coral cheeks + big smile
    ATTENTIVE,      // bright solid eyes + neat smile
    CURIOUS,        // larger solid oval black eyes + tiny o
    SHOCKED,        // surprised larger solid oval eyes + o mouth
    RELAXED_CLOSED, // soft chill -_-
    SLEEPY,         // soft drowsy -_-
    YAWN,           // cute -o- yawn
    SINGING,        // happy ^o^ singing
    GREETING,       // cheerful ^_• wink
    COOL,           // solid eyes + confident smile
    EXHAUSTED,      // soft compact >_< (clumsy slip / loud volume only)
    DIZZY,          // cute > < dizzy swirl (no hollow rings)
    SHY_AWAY,       // shy side glance + coral blush
    SHUSH,          // gentle quiet face
    BIG_GRIN,       // wide cheerful grin
    STAR_EYES,      // sparkling ★ ★ eyes (gift / highlight / trick)
    HEART_EYES      // loving ♥ ♥ eyes (reunion / gift / affection)
}

/**
 * Modular prop overlays composited onto the 24x24 grid using PetPalette colors.
 */
enum class PetProp {
    NONE,
    HEADPHONES,
    MUSIC_NOTE_A,
    MUSIC_NOTE_B,
    BOOMBOX,
    MICROPHONE,
    BONGOS,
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
    QUILL_NOTEPAD,
    POMPOMS,
    DUMBBELL,
    YOYO_DOWN,
    YOYO_MID,
    YOYO_BLUE_DOWN,
    YOYO_BLUE_MID,
    GAMEBOY,
    BUBBLEGUM_SMALL,
    BUBBLEGUM_BIG,
    PIZZA_SLICE,
    RAMEN_BOWL,
    BALANCE_BALL,
    PAINT_BRUSH,
    PAPER_PLANE_OUT,
    PAPER_PLANE_FOLD,
    BROOM,
    RUBIKS_CUBE,
    RUBIKS_CUBE_B,
    TOOTHBRUSH,
    CANDLE_A,
    CANDLE_B,
    /** Dec. 2026: balcony cigarette, two smoke frames. */
    CIGARETTE_A,
    CIGARETTE_B,
    /** Put out on the railing: a last wisp of smoke. */
    CIGARETTE_OUT,
    POPCORN_BAG,
    SODA_STRAW,
    CINEMA_3D_GLASSES,
    THUMBS_UP,
    PIXEL_PILLOW,
    MINI_CAMERA,
    CAMERA_FLASH,
    LANTERN_A,
    LANTERN_B,
    PILOT_GOGGLES,
    ANTENNA_SEARCH,
    QUESTION_MARK,
    CONFETTI_A,
    CONFETTI_B,
    LIGHTBULB_ON,
    KNOCK_RING,
    MAP_FOLDED,
    COMPASS,
    HARD_HAT,
    WRENCH,
    EMPTY_WALLET,
    TINY_FLY,
    POCKET_WATCH,
    CHEER_FLAGS,
    BUTTERFLY_A,
    BUTTERFLY_B,
    POPSICLE,
    FALLING_LEAF_A,
    FALLING_LEAF_B,
    SNOWFLAKES_A,
    SNOWFLAKES_B,
    BIRTHDAY_CAKE,
    CHRISTMAS_GIFT,
    MINI_TREE,
    SPARKLER_A,
    SPARKLER_B,
    PUMPKIN,
    EASTER_EGG,
    NIKOLAUS_BOOT,
    UFO_BEAM,
    CAMPFIRE_MARSHMALLOW,
    PIXEL_CAT,
    WIZARD_CROWN,
    INCOMING_PLANE,
    GLITCH_OVERLAY,
    COIN_TOSS_LOW,
    COIN_TOSS_HIGH,
    SIGN_K,
    SIGN_Z,
    DICE_ROLLING,
    DICE_1,
    DICE_2,
    DICE_3,
    DICE_4,
    DICE_5,
    DICE_6,
    COUNTDOWN_3,
    COUNTDOWN_2,
    COUNTDOWN_1,
    RPS_ROCK,
    RPS_PAPER,
    RPS_SCISSORS,
    CRYSTAL_BALL_A,
    CRYSTAL_BALL_B,
    SIGN_YES,
    SIGN_NO,
    SIGN_MAYBE,
    SPEN_STYLUS,
    MAGIC_WAND_SPARK,
    SPEN_DOODLE_A,
    SPEN_DOODLE_B,
    LOW_BATTERY_ICON,
    WATER_GLASS,
    BEDTIME_BED,
    PULLUP_BAR,
    SKATEBOARD,
    SKATEBOARD_FLIPPED,
    JUMP_ROPE_UP,
    JUMP_ROPE_DOWN,
    ARMCHAIR_TV_A,
    ARMCHAIR_TV_B,
    HAMMOCK_A,
    HAMMOCK_B,
    MINI_DESK_A,
    MINI_DESK_B,
    POTTED_PLANT_SMALL,
    POTTED_PLANT_SPROUT,
    WATERING_CAN,
    CHEF_PAN_DOWN,
    CHEF_PAN_FLIP,
    PANCAKE_ON_HEAD,
    VACUUM_CLEANER_A,
    VACUUM_CLEANER_B,
    SWING_ROPE_LEFT,
    SWING_ROPE_RIGHT,
    TELESCOPE,
    MINI_BALL_NEAR,
    MINI_BALL_FAR,
    MINI_BALL_BONK,
    FISHING_ROD_CAST,
    FISHING_ROD_TUG,
    CARDBOARD_BOX_CLOSED,
    CARDBOARD_BOX_PEEK,
    DOMINO_STANDING,
    DOMINO_FALLING,
    DOMINO_FALLEN,
    // v0.6.0 Portal, Weather, Daily Gifts, Clumsy, and New Room Activities
    PORTAL_FLASH,
    PORTAL_UFO_EMERGE,
    PORTAL_UFO_RETREAT,
    PORTAL_MYSTERY_DUCK,
    UMBRELLA_BLUE,
    UMBRELLA_RED,
    RAIN_DROPS_A,
    RAIN_DROPS_B,
    WIND_LEAVES_A,
    WIND_LEAVES_B,
    WEATHER_LIGHTNING,
    MINI_SNOWMAN_A,
    MINI_SNOWMAN_B,
    WEATHER_BLUE_SCARF,
    HAND_FAN_A,
    HAND_FAN_B,
    GIFT_FLOWER,
    GIFT_BLUE_STONE,
    GIFT_PAPER_BOAT,
    GIFT_CLOVER,
    GIFT_GOLD_STAR,
    LADYBUG_NEAR,
    LADYBUG_HOP,
    MINI_EASEL_BLANK,
    MINI_EASEL_PAINTING,
    MINI_EASEL_DONE,
    CAMPFIRE_FLAME_A,
    CAMPFIRE_FLAME_B,
    BUBBLE_WAND,
    MINI_TRAMPOLINE_FLAT,
    MINI_TRAMPOLINE_DIP,
    BUTTERFLY_NET,
    BUTTERFLY_ON_HEAD,
    HULA_HOOP_LEFT,
    HULA_HOOP_RIGHT,
    // v0.7.0 Aktiver Mitbewohner & Polish
    FLASHLIGHT_CONE_A,
    FLASHLIGHT_CONE_B,
    ASTRONAUT_HELMET,
    HEADPHONES_OFF,
    RETRO_PHONE_A,
    RETRO_PHONE_B,
    COPY_NOTE_AIR,
    COPY_NOTE_HOLD,
    COPY_NOTE_DROP,
    EXPLORER_HAT,
    BED_HEAD,
    HAMSTER_WHEEL_A,
    HAMSTER_WHEEL_B,
    PIXEL_ERASER,
    BOOK_PAGE_FLIP,
    PAPER_LETTER_FOLD,
    PAPER_LETTER_SEND
}

/**
 * Complete declarative visual description of one rendered frame.
 */
data class PetAppearance(
    val pose: PetPose = PetPose.IDLE,
    val emotion: PetEmotion = PetEmotion.HAPPY,
    val prop: PetProp = PetProp.NONE,
    val secondaryProp: PetProp = PetProp.NONE,
    val outfit: PetOutfit = PetOutfit.NONE,
    val emote: PetEmote = PetEmote.NONE,
    val suppressOutfit: Boolean = false,
    val eyeLook: EyeLookDirection = EyeLookDirection.CENTER,
    val isBlinking: Boolean = false,
    val blinkPhase: BlinkPhase = BlinkPhase.NONE,
    val offsetXpx: Int = 0,
    val offsetYpx: Int = 0,
    val wearBluetoothHeadphones: Boolean = false,
    val propTransitionStage: Int = 0
)

/**
 * Zone-wide overlay descriptors rendered crisply inside the status-bar zone.
 */
data class ZoneBubble(
    val xPx: Float,
    val yPx: Float,
    val radiusPx: Float,
    val popped: Boolean = false
)

data class ZonePlane(
    val xPx: Float,
    val yPx: Float,
    val facingRight: Boolean = true
)

data class ZoneLadybug(
    val xPx: Float,
    val yPx: Float,
    val hopping: Boolean = false
)

data class ZoneButterfly(
    val xPx: Float,
    val yPx: Float,
    val flapFrame: Int = 0
)

data class ZoneDustPuff(
    val xPx: Float,
    val yPx: Float,
    val progress: Float,
    val sizeScale: Float = 1f
)

/** Pixel door around the camera hole: posts beside it, panel below it. Never drawn over the hole. */
data class ZoneDoor(
    val holeLeftPx: Float,
    val holeRightPx: Float,
    val floorYPx: Float,
    /** Leaf beside the left post: 0 = closed, 1 = open (swings out to the left). */
    val leftOpenness: Float,
    /** Leaf beside the right post: 0 = closed, 1 = open (swings out to the right). */
    val rightOpenness: Float,
    /** Pop-in/out scale 0..1. */
    val scale: Float
)

/** Point 7: one piece of furniture as drawn: left edge [x], [level] 0..2, [open] = fridge door open. */
/** [dy] = units above the floor (wall decoration), in the room's [ZoneRoomSnapshot.unit]. */
/** [widthUnits] > sprite width only for a spanning piece (balcony railing): the sprite repeats. */
data class ZoneFurniture(
    val piece: RoomFurniture,
    val x: Float,
    val level: Int,
    val open: Boolean = false,
    val dy: Int = 0,
    val widthUnits: Int = piece.widthPx,
    /** The pet uses this piece right now: drawn fully opaque, otherwise at [ZoneRoomSnapshot.idleAlpha]. */
    val inUse: Boolean = false,
)

/** Balcony sky decoration. */
enum class RoomSky { NONE, SUN, RAIN, STARS }

/** Point 7: the one room door left of the camera (room changes only). */
data class ZoneRoomDoor(
    val leftPx: Float,
    val rightPx: Float,
    val floorYPx: Float,
    /** 0 = closed, 1 = open. */
    val openness: Float,
    /** Pop-in/out scale 0..1. */
    val scale: Float
)

data class ZoneRoomSnapshot(
    val room: PetRoom,
    val furniture: List<ZoneFurniture>,
    /** Screen px per furniture pixel: the pet's scale, or smaller when the status bar / strip is too small. */
    val unit: Float,
    /** Items in the treasure jar (living room), oldest first. */
    val jarItems: List<HomeItemKind> = emptyList(),
    val sky: RoomSky = RoomSky.NONE,
    val nightLight: Boolean = false,
    /** Foam on the bathtub during the foam bath. */
    val bathFoam: Boolean = false,
    val tick: Int = 0,
    val door: ZoneRoomDoor? = null,
    /** Strip of the room in screen px (for sky effects). */
    val stripLeft: Float = 0f,
    val stripRight: Float = 0f,
    /** Alpha (0–255) of furniture the pet does not use right now (setting „Möbel sichtbar“). */
    val idleAlpha: Int = 255,
    /** Dec. 2026 „Möbel-Interaktionen“: floor lamp brightness 0 (off) … 3 (bright), set by the pet. */
    val lampLevel: Int = 2,
    /** Colour of the night light when it is on (the pet picks orange or red). */
    val nightLightRed: Boolean = false,
    /** Oven is baking: a small orange light glows in the oven window. */
    val ovenOn: Boolean = false,
    /** The pet lies tucked in under the blue blanket (bed): drawn over its lower body. */
    val blanket: ZoneBlanket? = null,
    /** Christmas tree: which half of the fairy lights is bright (0/1), changes slowly. */
    val treeLights: Int = 0,
    /** Balcony: how far it has grown out of the floor (0..1). */
    val appear: Float = 1f
)

/** Raised part of the bed blanket over the tucked-in pet, screen px; [topY] = upper edge. */
data class ZoneBlanket(val left: Float, val right: Float, val topY: Float)

/** Two glowing eyes moving through the tunnel, drawn just below the camera hole. */
data class ZoneGlowEyes(
    val xPx: Float,
    val yPx: Float,
    val blink: Boolean
)

data class ZoneBall(
    val xPx: Float,
    val yPx: Float,
    val radiusPx: Float,
    val spinPhase: Int = 0
)

data class ZoneVisitorSnapshot(
    val kind: VisitorKind,
    val frame: VisitorFrame,
    val xPx: Float,
    val yPx: Float,
    val facingRight: Boolean,
    val emote: PetEmote = PetEmote.NONE
)

data class ZoneOverlaySnapshot(
    val weatherEffect: ZoneWeatherEffect = ZoneWeatherEffect.NONE,
    val weatherTick: Int = 0,
    val visitor: ZoneVisitorSnapshot? = null,
    val paperPlane: ZonePlane? = null,
    val bubbles: List<ZoneBubble> = emptyList(),
    val ladybug: ZoneLadybug? = null,
    val butterfly: ZoneButterfly? = null,
    val portalFlashAtCamera: Boolean = false,
    val dustPuffs: List<ZoneDustPuff> = emptyList(),
    val ball: ZoneBall? = null,
    val door: ZoneDoor? = null,
    val glowEyes: ZoneGlowEyes? = null,
    /** The room shown in the home zone (point 7): furniture, treasure jar, room door. */
    val room: ZoneRoomSnapshot? = null,
    /** Idea 10: the balcony right of the camera while the pet is out there. */
    val balcony: ZoneRoomSnapshot? = null,
    /** New Year fireworks: rockets in the air right now (empty between two rockets), null = no show. */
    val fireworks: List<ZoneFirework>? = null,
    /** The pigeon on the balcony rail. */
    val pigeon: ZonePigeon? = null
) {
    val hasAnyContent: Boolean
        get() = weatherEffect != ZoneWeatherEffect.NONE ||
            visitor != null ||
            paperPlane != null ||
            bubbles.isNotEmpty() ||
            ladybug != null ||
            butterfly != null ||
            portalFlashAtCamera ||
            dustPuffs.isNotEmpty() ||
            ball != null ||
            door != null ||
            glowEyes != null ||
            room != null ||
            balcony != null ||
            fireworks != null
}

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
    val dailyMood: DailyMood = DailyMood.ACTIVE,
    val isNapMode: Boolean = false,
    val weatherCondition: WeatherCondition = WeatherCondition.NEUTRAL,
    val zoneOverlay: ZoneOverlaySnapshot = ZoneOverlaySnapshot(),
    val shadowScale: Float = 1f,
    val rotationDeg: Float = 0f,
    /** Screen area the pet must not be drawn in (camera hole / tunnel), null = none. */
    val cameraClip: CameraClip? = null,
    /** Pet sits/lies on a piece of furniture: its pixels below the furniture's front are hidden (see [SeatClip]). */
    val seatClip: SeatClip? = null,
)

/**
 * Hides the pet's pixels with x in [leftPx, rightPx) and y < [bottomPx] (screen coordinates).
 * The calibrated camera hole, or a whole half of the screen while the pet is inside the tunnel.
 */
data class CameraClip(
    val leftPx: Float,
    val rightPx: Float,
    val bottomPx: Float
)

/**
 * Hides the pet's pixels with x in [leftPx, rightPx) and y >= [topPx] (screen coordinates): the front of the couch,
 * bed, tub … it sits in. The room is drawn below the pet, so the furniture shows through there.
 */
data class SeatClip(
    val leftPx: Float,
    val rightPx: Float,
    val topPx: Float
)

enum class RpsChoice(val germanLabel: String) {
    SCISSORS("Schere"),
    ROCK("Stein"),
    PAPER("Papier")
}

enum class OracleAnswer(val germanLabel: String) {
    YES("JA"),
    NO("NEIN"),
    MAYBE("Vielleicht")
}

/**
 * Instant commands dispatched from the floating Pixel-Pet Action Bar.
 */
sealed interface PetQuickCommand {
    data object ToggleNap : PetQuickCommand
    data object SkipNextActivity : PetQuickCommand
    data class CoinFlip(val isHeads: Boolean) : PetQuickCommand
    data class DiceRoll(val value: Int) : PetQuickCommand
    data class RockPaperScissors(val choice: RpsChoice) : PetQuickCommand
    data class Oracle(val answer: OracleAnswer) : PetQuickCommand
    data object PetOrSnack : PetQuickCommand
    data object CycleOutfit : PetQuickCommand
    data object TriggerTrick : PetQuickCommand
    data object ToggleBallGame : PetQuickCommand
    data object TriggerZeroG : PetQuickCommand
    /** Calibration test run: change sides once with exactly this plan. */
    data class TestZoneCrossing(val plan: ZoneCrossingPlan) : PetQuickCommand
    /** Calibration test run for the own home: find an item now, or upgrade the next piece of furniture ([upgrade]). */
    data class TestHome(val upgrade: Boolean) : PetQuickCommand
    /** Test run for point 7: change to [room] through the room door now. */
    data class TestRoom(val room: PetRoom) : PetQuickCommand
    /** Test run "Möbel benutzen": go to the room of [behaviorId]'s seat and start it right away. */
    data class TestSeat(val behaviorId: String) : PetQuickCommand
    /** Test run for audit 10: the calm stroll to the left end now. */
    data object TestLeftStroll : PetQuickCommand
    /** Test run for point 5: morning "already waiting" greeting, or the evening yawn ([evening]). */
    data class TestRoutine(val evening: Boolean) : PetQuickCommand
    /** Test run for point 6: play the celebration for [win] right away. */
    data class TestSmallWin(val win: SmallWin) : PetQuickCommand
    /** Test run: the New Year fireworks right now. */
    data object TestFireworks : PetQuickCommand

    /** Idea 10: shows one balcony scene right now. */
    data class TestBalcony(val kind: BalconyTestKind) : PetQuickCommand
}

/**
 * Live status header snapshot surfaced by the floating Pixel-Pet Action Bar.
 */
data class PetLiveStatus(
    val outfit: PetOutfit = PetOutfit.NONE,
    val dailyMood: DailyMood = DailyMood.ACTIVE,
    val isNapMode: Boolean = false,
    val isPaused: Boolean = false,
    val isSleeping: Boolean = false,
    val isSPenOut: Boolean = false,
    val batteryPercent: Int = 100,
    val isBallGameActive: Boolean = false,
    val isZeroGActive: Boolean = false,
    val bluetoothHeadphonesOn: Boolean = false
)
