package com.pixelpet.companion.engine

/**
 * Top-level state machine modes for the Pixel-Pet companion.
 * The companion lives permanently inside the upper status-bar zone beside the front camera cutout
 * (left of status icons) and never descends to the keyboard.
 */
enum class PetState {
    IDLE_CAMERA,
    MOVING_TO_TARGET,
    MICRO_ACTIVITY,
    LIVING_ROOM_ACTIVITY,
    KEYBOARD_ACTIVE,
    KEYBOARD_EXHAUSTED,
    PASSWORD_HIDE,
    MUSIC_VIBING,
    READING,
    DOOMSCROLL_SHOCK,
    CHARGING_REACTION,
    BEDTIME_CHARGE,
    BATTERY_LOW,
    BATTERY_LOW_WARN,
    BATTERY_FULL,
    HYDRATION_REMINDER,
    UNLOCK_GREETING,
    NOTIFICATION_REACT,
    VOLUME_SHOCK,
    DIZZY,
    CAMERA_INTERACTION,
    ACTION_BAR_REACTION,
    SPEN_ACTIVE,
    NAP_SLEEPING,
    SLEEPING,
    RARE_EVENT,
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
    SEASONAL_EVENT
}

/**
 * Small modular 1-bit pixel speech bubbles rendered beside the companion's head.
 */
enum class PetEmote {
    NONE,
    HEART,       // ♥
    EXCLAMATION, // !
    QUESTION,    // ?
    MUSIC_NOTE,  // ♪
    ZZZ,         // zZ
    STAR,        // ★
    DOTS         // ...
}

/**
 * Controls how a living-room or idle activity uses the horizontal status-bar zone.
 */
enum class ZoneMotionMode {
    STATIONARY,
    NEXT_TO_CAMERA,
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
 * Grounded 24x24 body postures (grounded poses touch row 23).
 */
enum class PetPose {
    IDLE,
    IDLE_SQUISH,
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
    UPSIDE_DOWN_CAMERA
}

/**
 * Swappable 12x6 eye/mouth face layers — strictly friendly, round & cute (zero angry brows).
 */
enum class PetEmotion {
    NEUTRAL,        // •_• round button eyes
    HAPPY,          // ^_^ cheerful arch eyes
    BLUSH,          // ^w^ + rosy cheeks
    EXCITED,        // sparkling round eyes + rosy cheeks + big smile
    ATTENTIVE,      // bright round eyes + small neat mouth
    CURIOUS,        // round attentive eye + small o
    SHOCKED,        // cute surprised o_o
    RELAXED_CLOSED, // soft chill -_-
    SLEEPY,         // soft drowsy eyes
    YAWN,           // cute round -o- yawn
    SINGING,        // happy open singing ^o^
    GREETING,       // cheerful wink ^_^ / ^_•
    COOL,           // cool round smile
    EXHAUSTED,      // soft compact >_< (short exhaustion / loud volume only)
    DIZZY,          // cute @_@ swirl
    SHY_AWAY,       // shy side glance + blush
    SHUSH,          // gentle quiet face
    BIG_GRIN        // wide cheerful selfie grin
}

/**
 * Modular 1-bit/2-bit prop overlays composited onto the 24x24 grid.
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
    // v0.5.0 Action Bar minigames, S-Pen, rituals, and status-bar living-room props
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
    VACUUM_CLEANER_A,
    VACUUM_CLEANER_B,
    SWING_ROPE_LEFT,
    SWING_ROPE_RIGHT,
    TELESCOPE,
    MINI_BALL_NEAR,
    MINI_BALL_FAR,
    FISHING_ROD_CAST,
    FISHING_ROD_TUG,
    CARDBOARD_BOX_CLOSED,
    CARDBOARD_BOX_PEEK,
    DOMINO_STANDING,
    DOMINO_FALLING,
    DOMINO_FALLEN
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
    val dailyMood: DailyMood = DailyMood.ACTIVE,
    val isNapMode: Boolean = false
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
    val batteryPercent: Int = 100
)
