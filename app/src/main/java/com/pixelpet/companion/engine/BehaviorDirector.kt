package com.pixelpet.companion.engine

import com.pixelpet.companion.state.ActivityLevel
import com.pixelpet.companion.state.AppCategory
import com.pixelpet.companion.state.PetParkMode
import com.pixelpet.companion.state.PetSettings
import kotlin.math.roundToLong
import kotlin.random.Random

data class BehaviorContext(
    val currentState: PetState,
    val currentEdge: PetEdge,
    val currentParkSpot: PetParkSpot,
    val isOnLedge: Boolean,
    val hasValidLedge: Boolean,
    val keyboardVisible: Boolean,
    val isTypingActive: Boolean,
    val isPasswordFocused: Boolean,
    val isMusicActive: Boolean,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val appCategory: AppCategory,
    val isLandscape: Boolean,
    val isSystemStatusBarHidden: Boolean,
    val hourOfDay: Int,
    val minuteOfHour: Int,
    val timeSinceLastTypingMs: Long,
    val settings: PetSettings,
    val pendingShake: Boolean = false,
    val pendingPowerConnected: Boolean = false,
    val pendingDoomscroll: Boolean = false,
)

sealed class DirectedAction(val key: String) {
    data object HideFullscreen : DirectedAction("hidden_fullscreen")
    data object HidePassword : DirectedAction("password_hide")
    data object StartDizzy : DirectedAction("dizzy")
    data object StartBatteryCharge : DirectedAction("battery_charge")
    data object StartKeyboardTyping : DirectedAction("keyboard_typing")
    data object StartDoomscrollShock : DirectedAction("doomscroll_shock")
    data object StartVideoPopcorn : DirectedAction("video_popcorn")
    data object StartMusicVibing : DirectedAction("music_vibing")
    data object StartBatteryLow : DirectedAction("battery_low")
    data object StartReading : DirectedAction("reading")
    data object StartSleeping : DirectedAction("sleeping")
    data object StartRoamEdge : DirectedAction("roam_edge")
    data object StartClimbEdge : DirectedAction("climb_edge")
    data object StartSlideEdge : DirectedAction("slide_edge")
    data object StartCrossRope : DirectedAction("cross_rope")
    data object StartCrossParachute : DirectedAction("cross_parachute")
    data object StartCrossSprint : DirectedAction("cross_sprint")
    data object StartUiPerch : DirectedAction("ui_perch")
    data class StartMicroActivity(val type: MicroActivityType) :
        DirectedAction("micro_${type.name.lowercase()}")

    data class StartRareEvent(val type: RareEventType) :
        DirectedAction("rare_${type.name.lowercase()}")

    data object StayIdle : DirectedAction("idle")
}

/**
 * Central behavior decision engine with strict priority overrides, per-action cooldowns,
 * weighted random selection, anti-repeat protection, and activity-level pacing.
 */
class BehaviorDirector(
    private val random: Random = Random.Default,
) {
    private val cooldownUntilMs = HashMap<String, Long>()
    var lastActionKey: String? = null
        private set

    fun isOnCooldown(key: String, nowMs: Long): Boolean {
        return (cooldownUntilMs[key] ?: Long.MIN_VALUE) > nowMs
    }

    fun markCooldown(key: String, nowMs: Long, durationMs: Long) {
        cooldownUntilMs[key] = nowMs + durationMs
    }

    fun clearCooldowns() {
        cooldownUntilMs.clear()
        lastActionKey = null
    }

    fun evaluatePriorityOverride(context: BehaviorContext, nowMs: Long): DirectedAction? {
        if (shouldAutoHideFullscreen(context)) {
            return DirectedAction.HideFullscreen
        }

        if (context.isPasswordFocused) {
            return DirectedAction.HidePassword
        }

        // Preserve active touch reactions except fullscreen/password security overrides
        if (context.currentState == PetState.DRAGGING || context.currentState == PetState.ANNOYED_HIDE) {
            return null
        }

        if (context.pendingShake && context.settings.shakeReactionEnabled && !isOnCooldown(KEY_DIZZY, nowMs)) {
            markCooldown(KEY_DIZZY, nowMs, COOLDOWN_DIZZY_MS)
            return DirectedAction.StartDizzy
        }

        if (context.pendingPowerConnected && !isOnCooldown(KEY_CHARGE, nowMs)) {
            markCooldown(KEY_CHARGE, nowMs, COOLDOWN_CHARGE_MS)
            return DirectedAction.StartBatteryCharge
        }

        if (context.settings.keyboardModeEnabled && context.keyboardVisible && context.isTypingActive) {
            if (context.currentState == PetState.KEYBOARD_EXHAUSTED) {
                return null
            }
            return DirectedAction.StartKeyboardTyping
        }

        if (context.pendingDoomscroll && !isOnCooldown(KEY_DOOMSCROLL, nowMs)) {
            markCooldown(KEY_DOOMSCROLL, nowMs, COOLDOWN_DOOMSCROLL_MS)
            return DirectedAction.StartDoomscrollShock
        }

        if (shouldShowPortraitPopcorn(context)) {
            return DirectedAction.StartVideoPopcorn
        }

        return null
    }

    fun chooseNextAutonomousAction(context: BehaviorContext, nowMs: Long): DirectedAction {
        val settings = context.settings
        val isNight = settings.nightModeEnabled && isNightTime(context.hourOfDay, context.minuteOfHour)

        val weightedPool = ArrayList<WeightedCandidate>()

        // 1. Contextual triggers
        if (context.isMusicActive && settings.musicHeadphonesEnabled && !isOnCooldown(KEY_MUSIC, nowMs)) {
            val weight = if (lastActionKey == KEY_MUSIC) 14 else 65
            weightedPool += WeightedCandidate(DirectedAction.StartMusicVibing, weight)
        }

        if (context.batteryPercent in 1 until LOW_BATTERY_THRESHOLD &&
            !context.isCharging &&
            !isOnCooldown(KEY_BATTERY_LOW, nowMs)
        ) {
            weightedPool += WeightedCandidate(DirectedAction.StartBatteryLow, 45)
        }

        if (context.appCategory == AppCategory.BROWSER_OR_READER &&
            context.timeSinceLastTypingMs >= READING_IDLE_THRESHOLD_MS &&
            !isOnCooldown(KEY_READING, nowMs)
        ) {
            weightedPool += WeightedCandidate(DirectedAction.StartReading, 42)
        }

        // 2. Micro-activities (every 15-40s during edge rest)
        if (settings.microAndRareEventsEnabled) {
            for (microType in MicroActivityType.entries) {
                val key = "micro_${microType.name.lowercase()}"
                if (isOnCooldown(key, nowMs)) continue
                val baseWeight = when (microType) {
                    MicroActivityType.JUGGLE -> 12
                    MicroActivityType.KICK_PEBBLE -> 12
                    MicroActivityType.STRETCH_YAWN -> if (isNight) 24 else 11
                    MicroActivityType.PUSHUPS -> if (isNight) 4 else 10
                    MicroActivityType.BINOCULARS -> 11
                    MicroActivityType.CURIOUS_LOOK -> 14
                }
                weightedPool += WeightedCandidate(DirectedAction.StartMicroActivity(microType), baseWeight)
            }
        }

        // 3. Free-Roam & Crossings
        if (settings.freeRoamEnabled) {
            if (!isOnCooldown(KEY_ROAM, nowMs)) {
                weightedPool += WeightedCandidate(DirectedAction.StartRoamEdge, 18)
            }

            if (settings.parkMode != PetParkMode.CAMERA_ONLY) {
                if (!isOnCooldown(KEY_CLIMB, nowMs)) {
                    weightedPool += WeightedCandidate(DirectedAction.StartClimbEdge, 13)
                }
                if (!isOnCooldown(KEY_SLIDE, nowMs)) {
                    weightedPool += WeightedCandidate(DirectedAction.StartSlideEdge, 12)
                }
                if (!isOnCooldown(KEY_CROSS_ROPE, nowMs)) {
                    weightedPool += WeightedCandidate(DirectedAction.StartCrossRope, 10)
                }
                if (!isOnCooldown(KEY_CROSS_PARACHUTE, nowMs)) {
                    weightedPool += WeightedCandidate(DirectedAction.StartCrossParachute, 10)
                }
                if (!isOnCooldown(KEY_CROSS_SPRINT, nowMs)) {
                    weightedPool += WeightedCandidate(DirectedAction.StartCrossSprint, 10)
                }
            }

            if (context.hasValidLedge && !isOnCooldown(KEY_UI_PERCH, nowMs)) {
                weightedPool += WeightedCandidate(DirectedAction.StartUiPerch, 16)
            }
        }

        // 4. Rare events (low probability, high cooldown)
        if (settings.microAndRareEventsEnabled && !isOnCooldown(KEY_RARE_GLOBAL, nowMs)) {
            val eligibleRare = RareEventType.entries.filter { rareType ->
                val key = "rare_${rareType.name.lowercase()}"
                if (isOnCooldown(key, nowMs)) return@filter false
                if (settings.parkMode == PetParkMode.SIDE_ONLY && rareType == RareEventType.CAMERA_SLIP) {
                    return@filter false
                }
                true
            }
            if (eligibleRare.isNotEmpty()) {
                val chosenRare = eligibleRare[random.nextInt(eligibleRare.size)]
                weightedPool += WeightedCandidate(DirectedAction.StartRareEvent(chosenRare), 4)
            }
        }

        // 5. Sleeping
        if (!isOnCooldown(KEY_SLEEPING, nowMs)) {
            val sleepWeight = if (isNight) 38 else 11
            weightedPool += WeightedCandidate(DirectedAction.StartSleeping, sleepWeight)
        }

        if (weightedPool.isEmpty()) {
            return DirectedAction.StayIdle
        }

        val nonRepeating = weightedPool.filter { it.action.key != lastActionKey }
        val candidates = if (nonRepeating.isNotEmpty()) nonRepeating else weightedPool

        val totalWeight = candidates.sumOf { it.weight }.coerceAtLeast(1)
        var roll = random.nextInt(totalWeight)
        var picked = candidates.last().action
        for (candidate in candidates) {
            roll -= candidate.weight
            if (roll < 0) {
                picked = candidate.action
                break
            }
        }

        recordAction(picked, nowMs)
        return picked
    }

    fun recordAction(action: DirectedAction, nowMs: Long) {
        lastActionKey = action.key
        when (action) {
            is DirectedAction.StartMusicVibing -> markCooldown(KEY_MUSIC, nowMs, COOLDOWN_MUSIC_MS)
            is DirectedAction.StartBatteryLow -> markCooldown(KEY_BATTERY_LOW, nowMs, COOLDOWN_BATTERY_LOW_MS)
            is DirectedAction.StartReading -> markCooldown(KEY_READING, nowMs, COOLDOWN_READING_MS)
            is DirectedAction.StartSleeping -> markCooldown(KEY_SLEEPING, nowMs, COOLDOWN_SLEEP_MS)
            is DirectedAction.StartRoamEdge -> markCooldown(KEY_ROAM, nowMs, COOLDOWN_ROAM_MS)
            is DirectedAction.StartClimbEdge -> markCooldown(KEY_CLIMB, nowMs, COOLDOWN_CLIMB_MS)
            is DirectedAction.StartSlideEdge -> markCooldown(KEY_SLIDE, nowMs, COOLDOWN_SLIDE_MS)
            is DirectedAction.StartCrossRope -> markCooldown(KEY_CROSS_ROPE, nowMs, COOLDOWN_CROSS_MS)
            is DirectedAction.StartCrossParachute -> markCooldown(KEY_CROSS_PARACHUTE, nowMs, COOLDOWN_CROSS_MS)
            is DirectedAction.StartCrossSprint -> markCooldown(KEY_CROSS_SPRINT, nowMs, COOLDOWN_CROSS_MS)
            is DirectedAction.StartUiPerch -> markCooldown(KEY_UI_PERCH, nowMs, COOLDOWN_UI_PERCH_MS)
            is DirectedAction.StartMicroActivity -> markCooldown(action.key, nowMs, COOLDOWN_MICRO_MS)
            is DirectedAction.StartRareEvent -> {
                markCooldown(KEY_RARE_GLOBAL, nowMs, COOLDOWN_RARE_GLOBAL_MS)
                markCooldown(action.key, nowMs, COOLDOWN_RARE_SINGLE_MS)
            }
            else -> Unit
        }
    }

    fun nextBlinkDelayMs(): Long = random.nextLong(2_600L, 5_400L)

    fun nextRestDurationMs(activityLevel: ActivityLevel, isNight: Boolean, state: PetState): Long {
        val baseMs = when (state) {
            PetState.SLEEPING -> if (isNight) {
                random.nextLong(22_000L, 40_000L)
            } else {
                random.nextLong(15_000L, 28_000L)
            }
            PetState.MUSIC_VIBING -> random.nextLong(14_000L, 26_000L)
            PetState.READING -> random.nextLong(10_000L, 20_000L)
            else -> random.nextLong(15_000L, 35_000L)
        }

        val levelFactor = when (activityLevel) {
            ActivityLevel.CALM -> 1.7f
            ActivityLevel.NORMAL -> 1.0f
            ActivityLevel.HYPERACTIVE -> 0.45f
        }
        val nightFactor = if (isNight && state != PetState.SLEEPING) 0.65f else 1.0f
        return (baseMs * levelFactor * nightFactor).roundToLong().coerceAtLeast(3_500L)
    }

    fun nextMicroActivityDurationMs(type: MicroActivityType, activityLevel: ActivityLevel): Long {
        val baseMs = when (type) {
            MicroActivityType.PUSHUPS -> 6_200L
            MicroActivityType.STRETCH_YAWN -> random.nextLong(5_500L, 8_000L)
            else -> random.nextLong(6_500L, 12_000L)
        }
        val levelFactor = when (activityLevel) {
            ActivityLevel.CALM -> 1.25f
            ActivityLevel.NORMAL -> 1.0f
            ActivityLevel.HYPERACTIVE -> 0.75f
        }
        return (baseMs * levelFactor).roundToLong().coerceAtLeast(4_000L)
    }

    fun nextExhaustedPauseMs(): Long = random.nextLong(5_000L, 8_001L)

    fun nextSidePeekHeightFraction(): Float = 0.14f + random.nextFloat() * 0.28f

    fun chooseTapReactionEmotion(): PetEmotion {
        val options = listOf(
            PetEmotion.HAPPY,
            PetEmotion.WINK,
            PetEmotion.SHY,
            PetEmotion.CURIOUS,
        )
        return options[random.nextInt(options.size)]
    }

    private fun shouldAutoHideFullscreen(context: BehaviorContext): Boolean {
        if (!context.settings.fullscreenAutoHideEnabled) return false
        if (context.isLandscape) {
            return context.isSystemStatusBarHidden ||
                context.appCategory == AppCategory.FULLSCREEN_VIDEO_OR_GAME ||
                context.appCategory == AppCategory.PORTRAIT_VIDEO
        }
        return context.isSystemStatusBarHidden && context.appCategory == AppCategory.FULLSCREEN_VIDEO_OR_GAME
    }

    private fun shouldShowPortraitPopcorn(context: BehaviorContext): Boolean {
        if (!context.settings.fullscreenAutoHideEnabled) return false
        return !context.isLandscape &&
            !context.keyboardVisible &&
            context.appCategory == AppCategory.PORTRAIT_VIDEO
    }

    private data class WeightedCandidate(
        val action: DirectedAction,
        val weight: Int,
    )

    companion object {
        private const val LOW_BATTERY_THRESHOLD = 15
        private const val READING_IDLE_THRESHOLD_MS = 8_000L

        private const val KEY_DIZZY = "dizzy"
        private const val KEY_CHARGE = "charge"
        private const val KEY_DOOMSCROLL = "doomscroll"
        private const val KEY_MUSIC = "music_vibing"
        private const val KEY_BATTERY_LOW = "battery_low"
        private const val KEY_READING = "reading"
        private const val KEY_SLEEPING = "sleeping"
        private const val KEY_ROAM = "roam_edge"
        private const val KEY_CLIMB = "climb_edge"
        private const val KEY_SLIDE = "slide_edge"
        private const val KEY_CROSS_ROPE = "cross_rope"
        private const val KEY_CROSS_PARACHUTE = "cross_parachute"
        private const val KEY_CROSS_SPRINT = "cross_sprint"
        private const val KEY_UI_PERCH = "ui_perch"
        private const val KEY_RARE_GLOBAL = "rare_global"

        private const val COOLDOWN_DIZZY_MS = 8_000L
        private const val COOLDOWN_CHARGE_MS = 10_000L
        private const val COOLDOWN_DOOMSCROLL_MS = 25_000L
        private const val COOLDOWN_MUSIC_MS = 35_000L
        private const val COOLDOWN_BATTERY_LOW_MS = 18_000L
        private const val COOLDOWN_READING_MS = 25_000L
        private const val COOLDOWN_SLEEP_MS = 30_000L
        private const val COOLDOWN_ROAM_MS = 12_000L
        private const val COOLDOWN_CLIMB_MS = 16_000L
        private const val COOLDOWN_SLIDE_MS = 18_000L
        private const val COOLDOWN_CROSS_MS = 22_000L
        private const val COOLDOWN_UI_PERCH_MS = 35_000L
        private const val COOLDOWN_MICRO_MS = 25_000L
        private const val COOLDOWN_RARE_GLOBAL_MS = 120_000L
        private const val COOLDOWN_RARE_SINGLE_MS = 360_000L

        fun isNightTime(hourOfDay: Int, minuteOfHour: Int): Boolean {
            return (hourOfDay == 23 && minuteOfHour >= 30) || hourOfDay in 0..5
        }
    }
}
