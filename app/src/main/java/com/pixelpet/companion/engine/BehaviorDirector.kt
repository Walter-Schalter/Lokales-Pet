package com.pixelpet.companion.engine

import com.pixelpet.companion.behaviors.BehaviorDefinition
import com.pixelpet.companion.behaviors.BehaviorRegistry
import com.pixelpet.companion.behaviors.ReunionAndGiftBehaviors
import com.pixelpet.companion.behaviors.WeatherBehaviors
import com.pixelpet.companion.state.ActivityLevel
import kotlin.random.Random

enum class DailyPreference {
    CREATIVE,
    COZY,
    PLAYFUL,
    CURIOUS
}

/**
 * Central behavior selection engine backed by BehaviorRegistry.
 * Handles category anti-repeat history, cooldowns, rotating DailyMood (strictly cute faces),
 * invisible DailyPreference activity affinity, Silent/DND quiet weighting, Seasons/Holidays,
 * Weather reactions, Ultra-Rare Portal/Rare events, Clumsy activity twists (~11%),
 * Daily Gifts, and 25-45s continuous session rotation.
 */
class BehaviorDirector(
    private val random: Random = Random.Default
) {
    private val lastExecutedMs = mutableMapOf<String, Long>()
    private val recentByCategory = mutableMapOf<BehaviorCategory, ArrayDeque<String>>()

    private var lastGlobalRareEventMs: Long = Long.MIN_VALUE / 2
    private var currentMood: DailyMood = DailyMood.values()[random.nextInt(DailyMood.values().size)]
    private var nextMoodRotationAtMs: Long = Long.MIN_VALUE
    private var forcedPreference: DailyPreference? = null

    fun currentDailyMood(nowMs: Long): DailyMood {
        if (nextMoodRotationAtMs == Long.MIN_VALUE) {
            scheduleNextMoodRotation(nowMs)
            return currentMood
        }
        if (nowMs >= nextMoodRotationAtMs) {
            val others = DailyMood.values().filter { it != currentMood }
            currentMood = others[random.nextInt(others.size)]
            scheduleNextMoodRotation(nowMs)
        }
        return currentMood
    }

    fun currentDailyPreference(dayKey: Int): DailyPreference =
        forcedPreference ?: dailyPreferenceForDay(dayKey)

    fun forceDailyPreferenceForTest(preference: DailyPreference?) {
        forcedPreference = preference
    }

    fun forceDailyMoodForTest(mood: DailyMood, nowMs: Long) {
        currentMood = mood
        scheduleNextMoodRotation(nowMs)
    }

    private fun scheduleNextMoodRotation(nowMs: Long) {
        val span = MOOD_ROTATION_MAX_MS - MOOD_ROTATION_MIN_MS
        nextMoodRotationAtMs = nowMs + MOOD_ROTATION_MIN_MS + random.nextLong(span + 1L)
    }

    fun pickTriggerVariant(
        category: BehaviorCategory,
        nowMs: Long,
        timeSlot: TimeOfDaySlot,
        hasCameraCutout: Boolean,
        isNotificationBurst: Boolean = false,
        season: Season? = null,
        holiday: Holiday = Holiday.NONE,
        quietMode: Boolean = false
    ): BehaviorDefinition? {
        val mood = currentDailyMood(nowMs)
        val pool = BehaviorRegistry.byCategory(category)
        if (pool.isEmpty()) return null

        if (category == BehaviorCategory.NOTIFICATION && isNotificationBurst) {
            val burstDef = pool.firstOrNull { it.requiresNotificationBurst }
            if (burstDef != null && isOffCooldown(burstDef, nowMs)) {
                markExecuted(burstDef, nowMs)
                return burstDef
            }
        }

        val candidates = pool.filter { def ->
            !def.requiresNotificationBurst &&
                (!def.requiresCameraCutout || hasCameraCutout) &&
                def.effectiveWeight(timeSlot, mood, season, holiday, quietMode) > 0.0
        }
        val selected = selectWeightedWithHistory(
            category = category,
            candidates = candidates,
            nowMs = nowMs,
            timeSlot = timeSlot,
            mood = mood,
            season = season,
            holiday = holiday,
            quietMode = quietMode,
            respectCooldown = false
        ) ?: return null
        markExecuted(selected, nowMs)
        return selected
    }

    fun getBehaviorById(id: String, nowMs: Long, respectCooldown: Boolean = true): BehaviorDefinition? {
        val def = BehaviorRegistry.get(id) ?: return null
        if (respectCooldown && !isOffCooldown(def, nowMs)) {
            return null
        }
        markExecuted(def, nowMs)
        return def
    }

    fun pickNextCameraBehavior(
        nowMs: Long,
        timeSlot: TimeOfDaySlot,
        hasCameraCutout: Boolean,
        allowMicroAndRare: Boolean,
        season: Season? = null,
        holiday: Holiday = Holiday.NONE,
        quietMode: Boolean = false,
        weatherCondition: WeatherCondition = WeatherCondition.NEUTRAL,
        dayKey: Int = 0,
        /** Point 7: room filter ([BehaviorRooms.allows]); applies to weather reactions and the idle pool. */
        allow: (String) -> Boolean = { true },
        /** Extra weight per own activity ([BehaviorRooms.weightScale]: sport is rare). */
        weightOf: (String) -> Double = { 1.0 }
    ): BehaviorDefinition? {
        if (!allowMicroAndRare) return null
        val mood = currentDailyMood(nowMs)
        val preference = forcedPreference ?: if (dayKey != 0) dailyPreferenceForDay(dayKey) else null

        // Low-chance ultra-rare roll respecting global 4h & per-event cooldowns (includes Portal events)
        val rareEligible = if (nowMs - lastGlobalRareEventMs >= ULTRA_RARE_GLOBAL_COOLDOWN_MS) {
            BehaviorRegistry.ALL_ULTRA_RARE_EVENTS.filter { def ->
                // Rare events ignore the room filter, but retired ones (the old campfire) never start on their own.
                def.id !in BehaviorRooms.RETIRED &&
                    (!def.requiresCameraCutout || hasCameraCutout) &&
                    isOffCooldown(def, nowMs) &&
                    def.effectiveWeight(timeSlot, mood, season, holiday, quietMode) > 0.0
            }
        } else {
            emptyList()
        }

        if (rareEligible.isNotEmpty() && random.nextDouble() < ULTRA_RARE_TRIGGER_CHANCE) {
            val rare = selectWeightedWithHistory(
                category = BehaviorCategory.RARE_EVENT,
                candidates = rareEligible,
                nowMs = nowMs,
                timeSlot = timeSlot,
                mood = mood,
                season = season,
                holiday = holiday,
                quietMode = quietMode,
                respectCooldown = true
            )
            if (rare != null) {
                lastGlobalRareEventMs = nowMs
                markExecuted(rare, nowMs)
                return rare
            }
        }

        // Occasional live weather reaction when weather condition is active
        if (weatherCondition != WeatherCondition.NEUTRAL) {
            val weatherEligible = WeatherBehaviors.forCondition(weatherCondition).filter { def ->
                allow(def.id) &&
                    isOffCooldown(def, nowMs) &&
                    def.effectiveWeight(timeSlot, mood, season, holiday, quietMode) > 0.0
            }
            if (weatherEligible.isNotEmpty() && random.nextDouble() < WEATHER_TRIGGER_CHANCE) {
                val weatherDef = selectWeightedWithHistory(
                    category = BehaviorCategory.WEATHER,
                    candidates = weatherEligible,
                    nowMs = nowMs,
                    timeSlot = timeSlot,
                    mood = mood,
                    season = season,
                    holiday = holiday,
                    quietMode = quietMode,
                    respectCooldown = true
                )
                if (weatherDef != null) {
                    markExecuted(weatherDef, nowMs)
                    return weatherDef
                }
            }
        }

        val microPool = BehaviorRegistry.ALL_CAMERA_MICRO_ACTIVITIES.filter { def ->
            allow(def.id) &&
                (!def.requiresCameraCutout || hasCameraCutout) &&
                def.effectiveWeight(timeSlot, mood, season, holiday, quietMode) > 0.0
        }
        val selected = selectWeightedFromIdle(
            candidates = microPool,
            nowMs = nowMs,
            timeSlot = timeSlot,
            mood = mood,
            season = season,
            holiday = holiday,
            quietMode = quietMode,
            dailyPreference = preference,
            weightOf = weightOf
        ) ?: return null

        val finalChoice = maybeSubstituteClumsy(selected, nowMs)
        markExecuted(finalChoice, nowMs)
        return finalChoice
    }

    fun pickNextAfterSkip(
        excludeId: String?,
        nowMs: Long,
        timeSlot: TimeOfDaySlot,
        hasCameraCutout: Boolean,
        season: Season? = null,
        holiday: Holiday = Holiday.NONE,
        quietMode: Boolean = false,
        allow: (String) -> Boolean = { true }
    ): BehaviorDefinition? {
        val mood = currentDailyMood(nowMs)
        val pool = BehaviorRegistry.ALL_CAMERA_MICRO_ACTIVITIES.filter { def ->
            def.id != excludeId &&
                allow(def.id) &&
                (!def.requiresCameraCutout || hasCameraCutout) &&
                def.effectiveWeight(timeSlot, mood, season, holiday, quietMode) > 0.0
        }.ifEmpty {
            BehaviorRegistry.ALL_CAMERA_MICRO_ACTIVITIES.filter { allow(it.id) }
        }
        // Dec. 2026: no living-room preference any more – the room/time filter decides what fits.
        val chosen = selectWeightedFromIdle(
            candidates = pool,
            nowMs = nowMs,
            timeSlot = timeSlot,
            mood = mood,
            season = season,
            holiday = holiday,
            quietMode = quietMode
        ) ?: return null
        markExecuted(chosen, nowMs)
        return chosen
    }

    fun pickDailyGift(nowMs: Long): BehaviorDefinition? {
        val pool = ReunionAndGiftBehaviors.DAILY_GIFTS
        if (pool.isEmpty()) return null
        val chosen = pool[random.nextInt(pool.size)]
        markExecuted(chosen, nowMs)
        return chosen
    }

    fun pickHydrationReminder(nowMs: Long): BehaviorDefinition? {
        val candidates = BehaviorRegistry.byCategory(BehaviorCategory.RITUAL).filter {
            it.id.startsWith("ritual_hydration_")
        }
        val chosen = selectWeightedWithHistory(
            category = BehaviorCategory.RITUAL,
            candidates = candidates,
            nowMs = nowMs,
            timeSlot = TimeOfDaySlot.DAYTIME,
            mood = currentDailyMood(nowMs),
            season = null,
            holiday = Holiday.NONE,
            quietMode = false,
            respectCooldown = false
        ) ?: return null
        markExecuted(chosen, nowMs)
        return chosen
    }

    fun pickSPenAmbient(
        nowMs: Long,
        timeSlot: TimeOfDaySlot,
        season: Season?,
        holiday: Holiday,
        quietMode: Boolean
    ): BehaviorDefinition? {
        val candidates = BehaviorRegistry.byCategory(BehaviorCategory.SPEN).filter {
            it.id == "spen_drawing_pad" || it.id == "spen_magic_wand"
        }
        val chosen = selectWeightedWithHistory(
            category = BehaviorCategory.SPEN,
            candidates = candidates,
            nowMs = nowMs,
            timeSlot = timeSlot,
            mood = currentDailyMood(nowMs),
            season = season,
            holiday = holiday,
            quietMode = quietMode,
            respectCooldown = true
        ) ?: return null
        markExecuted(chosen, nowMs)
        return chosen
    }

    fun computeDurationMs(def: BehaviorDefinition, activityLevel: ActivityLevel): Long {
        val base = if (def.maxDurationMs <= def.minDurationMs) {
            def.minDurationMs
        } else {
            def.minDurationMs + random.nextLong(def.maxDurationMs - def.minDurationMs + 1L)
        }
        return when (def.category) {
            // Fixed reactions & 25-45s continuous session pools hold exact configured spans
            BehaviorCategory.UNLOCK,
            BehaviorCategory.REUNION,
            BehaviorCategory.DAILY_GIFT,
            BehaviorCategory.NOTIFICATION,
            BehaviorCategory.CHARGING,
            BehaviorCategory.BATTERY_FULL,
            BehaviorCategory.SYSTEM_REACTION,
            BehaviorCategory.RARE_EVENT,
            BehaviorCategory.PORTAL,
            BehaviorCategory.WEATHER,
            BehaviorCategory.MUSIC,
            BehaviorCategory.KEYBOARD,
            BehaviorCategory.SOCIAL_VIDEO,
            BehaviorCategory.READING,
            BehaviorCategory.HARDWARE_BLUETOOTH,
            BehaviorCategory.HARDWARE_CONNECTIVITY,
            BehaviorCategory.HARDWARE_QUIET,
            BehaviorCategory.TILT,
            BehaviorCategory.ATTENTION,
            BehaviorCategory.ACTION_BAR,
            BehaviorCategory.SPEN,
            BehaviorCategory.RITUAL,
            BehaviorCategory.LIGHT_REACTION,
            BehaviorCategory.CALL_COMPANION,
            BehaviorCategory.CLIPBOARD_COURIER,
            BehaviorCategory.INVITATION,
            BehaviorCategory.APP_CAMERA,
            BehaviorCategory.APP_MESSENGER,
            BehaviorCategory.ZONE_LIFE -> base
            // Own activities last a bit longer (calmer, fewer different things per hour).
            else -> (base * OWN_ACTIVITY_LENGTH_SCALE * activityLevel.pauseScale.coerceIn(0.8f, 1.35f)).toLong()
        }
    }

    fun idleRestDurationMs(
        activityLevel: ActivityLevel,
        timeSlot: TimeOfDaySlot,
        nightModeEnabled: Boolean,
        quietMode: Boolean = false
    ): Long {
        // Dec. 2026: longer calm pauses (sitting and looking) between own activities.
        val baseMin = 8_000L
        val baseMax = 16_000L
        val base = baseMin + random.nextLong(baseMax - baseMin + 1L)
        val circadianRest = when (circadianPhaseForSlot(timeSlot)) {
            CircadianPhase.MORNING_COZY -> 1.22f
            CircadianPhase.DAYTIME_ACTIVE -> 1.0f
            CircadianPhase.LATE_EVENING_CALM -> if (nightModeEnabled && timeSlot == TimeOfDaySlot.NIGHT) 1.55f else 1.35f
        }
        val quietFactor = if (quietMode) 1.3f else 1.0f
        return (base * activityLevel.pauseScale * circadianRest * quietFactor).toLong().coerceAtLeast(2_200L)
    }

    /**
     * Night: a short quiet moment at the camera is enough. By day the pet only naps once the phone has not been
     * used for [DAY_SLEEP_AFTER_UNUSED_MS] (point 1), however quiet it was itself.
     */
    fun shouldEnterSleep(
        quietDurationAtCameraMs: Long,
        unusedDurationMs: Long,
        timeSlot: TimeOfDaySlot,
        nightModeEnabled: Boolean,
        activityLevel: ActivityLevel
    ): Boolean {
        if (timeSlot != TimeOfDaySlot.NIGHT) return unusedDurationMs >= DAY_SLEEP_AFTER_UNUSED_MS
        return quietDurationAtCameraMs >= nightSleepThresholdMs(nightModeEnabled, activityLevel)
    }

    fun nightSleepThresholdMs(nightModeEnabled: Boolean, activityLevel: ActivityLevel): Long {
        val base = if (nightModeEnabled) NIGHT_SLEEP_THRESHOLD_MS else NIGHT_SLEEP_THRESHOLD_MODE_OFF_MS
        return (base * activityLevel.pauseScale).toLong()
    }

    fun isNightTimeActive(timeSlot: TimeOfDaySlot, nightModeEnabled: Boolean): Boolean =
        nightModeEnabled && timeSlot == TimeOfDaySlot.NIGHT

    fun resetHistory() {
        lastExecutedMs.clear()
        recentByCategory.clear()
        lastGlobalRareEventMs = Long.MIN_VALUE / 2
    }

    private fun maybeSubstituteClumsy(selected: BehaviorDefinition, nowMs: Long): BehaviorDefinition {
        val clumsyId = ReunionAndGiftBehaviors.clumsySubstituteId(selected.id) ?: return selected
        if (random.nextDouble() >= ReunionAndGiftBehaviors.CLUMSY_CHANCE) return selected
        val clumsyDef = BehaviorRegistry.get(clumsyId) ?: return selected
        return if (isOffCooldown(clumsyDef, nowMs)) clumsyDef else selected
    }

    private fun selectWeightedFromIdle(
        candidates: List<BehaviorDefinition>,
        nowMs: Long,
        timeSlot: TimeOfDaySlot,
        mood: DailyMood,
        season: Season?,
        holiday: Holiday,
        quietMode: Boolean,
        dailyPreference: DailyPreference? = null,
        weightOf: (String) -> Double = { 1.0 }
    ): BehaviorDefinition? {
        if (candidates.isEmpty()) return null
        val history = recentByCategory.getOrPut(BehaviorCategory.IDLE_SPORT) { ArrayDeque() }
        val maxHistory = minOf(3, (candidates.size - 1).coerceAtLeast(0))

        val offCooldownNoRepeat = candidates.filter {
            isOffCooldown(it, nowMs) && it.id !in history
        }
        val pool = when {
            offCooldownNoRepeat.isNotEmpty() -> offCooldownNoRepeat
            candidates.any { it.id !in history } -> candidates.filter { it.id !in history }
            else -> candidates
        }
        val chosen = weightedRandom(
            pool = pool,
            timeSlot = timeSlot,
            mood = mood,
            season = season,
            holiday = holiday,
            quietMode = quietMode,
            applyCircadian = true,
            dailyPreference = dailyPreference,
            weightOf = weightOf
        ) ?: return null
        history.addLast(chosen.id)
        while (history.size > maxHistory) {
            history.removeFirst()
        }
        return chosen
    }

    private fun selectWeightedWithHistory(
        category: BehaviorCategory,
        candidates: List<BehaviorDefinition>,
        nowMs: Long,
        timeSlot: TimeOfDaySlot,
        mood: DailyMood,
        season: Season?,
        holiday: Holiday,
        quietMode: Boolean,
        respectCooldown: Boolean
    ): BehaviorDefinition? {
        if (candidates.isEmpty()) return null
        val history = recentByCategory.getOrPut(category) { ArrayDeque() }
        val maxHistory = when {
            candidates.size <= 1 -> 0
            candidates.size <= 3 -> 1
            candidates.size <= 5 -> 2
            else -> 3
        }

        val offCooldown = if (respectCooldown) {
            candidates.filter { isOffCooldown(it, nowMs) }
        } else {
            candidates
        }
        val filtered = offCooldown.filter { it.id !in history }
        val pool = when {
            filtered.isNotEmpty() -> filtered
            offCooldown.isNotEmpty() -> offCooldown
            else -> candidates
        }
        val chosen = weightedRandom(
            pool = pool,
            timeSlot = timeSlot,
            mood = mood,
            season = season,
            holiday = holiday,
            quietMode = quietMode,
            applyCircadian = false
        ) ?: return null
        if (maxHistory > 0) {
            history.addLast(chosen.id)
            while (history.size > maxHistory) {
                history.removeFirst()
            }
        }
        return chosen
    }

    private fun weightedRandom(
        pool: List<BehaviorDefinition>,
        timeSlot: TimeOfDaySlot,
        mood: DailyMood,
        season: Season?,
        holiday: Holiday,
        quietMode: Boolean,
        applyCircadian: Boolean,
        dailyPreference: DailyPreference? = null,
        weightOf: (String) -> Double = { 1.0 }
    ): BehaviorDefinition? {
        if (pool.isEmpty()) return null
        if (pool.size == 1) return pool.first()

        val circadianPhase = circadianPhaseForSlot(timeSlot)
        fun score(def: BehaviorDefinition): Double {
            val base = def.effectiveWeight(timeSlot, mood, season, holiday, quietMode)
            val circadianMult = if (applyCircadian) circadianWeightMultiplier(def, circadianPhase) else 1.0
            val prefMult = if (applyCircadian && dailyPreference != null) {
                preferenceWeightMultiplier(def, dailyPreference)
            } else {
                1.0
            }
            return (base * circadianMult * prefMult * weightOf(def.id)).coerceAtLeast(0.01)
        }

        var totalWeight = 0.0
        for (def in pool) {
            totalWeight += score(def)
        }
        var roll = random.nextDouble() * totalWeight
        for (def in pool) {
            roll -= score(def)
            if (roll <= 0.0) return def
        }
        return pool.last()
    }

    private fun isOffCooldown(def: BehaviorDefinition, nowMs: Long): Boolean {
        val last = lastExecutedMs[def.id] ?: return true
        return (nowMs - last) >= def.cooldownMs
    }

    private fun markExecuted(def: BehaviorDefinition, nowMs: Long) {
        lastExecutedMs[def.id] = nowMs
    }

    enum class CircadianPhase {
        MORNING_COZY,
        DAYTIME_ACTIVE,
        LATE_EVENING_CALM
    }

    companion object {
        const val OWN_ACTIVITY_LENGTH_SCALE = 1.3
        const val ULTRA_RARE_GLOBAL_COOLDOWN_MS = 4L * 60L * 60L * 1000L
        const val ULTRA_RARE_TRIGGER_CHANCE = 0.035
        const val WEATHER_TRIGGER_CHANCE = 0.26
        const val MOOD_ROTATION_MIN_MS = 2L * 60L * 60L * 1000L
        const val MOOD_ROTATION_MAX_MS = 4L * 60L * 60L * 1000L
        const val NIGHT_SLEEP_THRESHOLD_MS = 18_000L
        const val NIGHT_SLEEP_THRESHOLD_MODE_OFF_MS = 65_000L
        const val DAY_SLEEP_AFTER_UNUSED_MS = 10L * 60_000L
        const val DAY_NAP_MAX_MS = 10L * 60_000L

        private val MORNING_COZY_IDS = setOf(
            "act_morning_coffee",
            "lr_mini_desk",
            "lr_pushups_and_stretch",
            "lr_watering_plant"
        )

        private val LATE_EVENING_CALM_IDS = setOf(
            "lr_armchair_tv",
            "lr_hammock",
            "lr_telescope",
            "lr_campfire_marshmallow",
            "lr_fishing",
            "lr_mini_easel",
            "act_meditate_float",
            "act_candle_chill",
            "cam_lean_chill"
        )

        fun timeSlotFor(hourOfDay: Int, minuteOfHour: Int): TimeOfDaySlot {
            val mins = hourOfDay.coerceIn(0, 23) * 60 + minuteOfHour.coerceIn(0, 59)
            return when {
                mins in (6 * 60) until (10 * 60) -> TimeOfDaySlot.MORNING
                mins in (12 * 60) until (14 * 60 + 30) -> TimeOfDaySlot.MIDDAY
                mins in (21 * 60 + 30) until (23 * 60 + 30) -> TimeOfDaySlot.EVENING
                mins >= (23 * 60 + 30) || mins < (6 * 60) -> TimeOfDaySlot.NIGHT
                else -> TimeOfDaySlot.DAYTIME
            }
        }

        fun circadianPhaseFor(hourOfDay: Int, minuteOfHour: Int): CircadianPhase {
            val mins = hourOfDay.coerceIn(0, 23) * 60 + minuteOfHour.coerceIn(0, 59)
            return when {
                mins in (6 * 60) until (10 * 60) -> CircadianPhase.MORNING_COZY
                mins >= (21 * 60 + 30) || mins < (6 * 60) -> CircadianPhase.LATE_EVENING_CALM
                else -> CircadianPhase.DAYTIME_ACTIVE
            }
        }

        fun circadianPhaseForSlot(timeSlot: TimeOfDaySlot): CircadianPhase = when (timeSlot) {
            TimeOfDaySlot.MORNING -> CircadianPhase.MORNING_COZY
            TimeOfDaySlot.EVENING, TimeOfDaySlot.NIGHT -> CircadianPhase.LATE_EVENING_CALM
            TimeOfDaySlot.MIDDAY, TimeOfDaySlot.DAYTIME -> CircadianPhase.DAYTIME_ACTIVE
        }

        fun movementSpeedScale(hourOfDay: Int, minuteOfHour: Int): Float =
            when (circadianPhaseFor(hourOfDay, minuteOfHour)) {
                CircadianPhase.MORNING_COZY -> 0.85f
                CircadianPhase.DAYTIME_ACTIVE -> 1.0f
                CircadianPhase.LATE_EVENING_CALM -> 0.72f
            }

        fun circadianRestScale(hourOfDay: Int, minuteOfHour: Int): Float =
            when (circadianPhaseFor(hourOfDay, minuteOfHour)) {
                CircadianPhase.MORNING_COZY -> 1.22f
                CircadianPhase.DAYTIME_ACTIVE -> 1.0f
                CircadianPhase.LATE_EVENING_CALM -> 1.45f
            }

        fun circadianWeightMultiplier(def: BehaviorDefinition, phase: CircadianPhase): Double =
            when (phase) {
                CircadianPhase.MORNING_COZY -> when {
                    def.id in MORNING_COZY_IDS -> 1.75
                    def.category == BehaviorCategory.LIVING_ROOM_SPORT ||
                        def.category == BehaviorCategory.IDLE_SPORT -> 0.75
                    else -> 1.0
                }

                CircadianPhase.DAYTIME_ACTIVE -> 1.0

                CircadianPhase.LATE_EVENING_CALM -> when {
                    def.id in LATE_EVENING_CALM_IDS -> 1.85
                    def.category == BehaviorCategory.LIVING_ROOM_SPORT ||
                        def.category == BehaviorCategory.IDLE_SPORT ||
                        def.zoneMotion == ZoneMotionMode.PATROL_HORIZONTAL -> 0.45
                    else -> 1.0
                }
            }

        const val DAILY_PREFERENCE_MULTIPLIER = 1.65

        private val PREF_CREATIVE_IDS = setOf(
            "lr_mini_easel",
            "lr_paper_plane",
            "lr_cooking",
            "lr_mini_desk",
            "act_paint_statusbar",
            "act_paper_plane_throw",
            "act_rubiks_cube",
            "lr_rubiks_cube_solve"
        )

        private val PREF_COZY_IDS = setOf(
            "lr_armchair_tv",
            "lr_hammock",
            "lr_campfire_marshmallow",
            "lr_watering_plant",
            "lr_fishing",
            "act_morning_coffee",
            "act_evening_candle",
            "act_meditate_float",
            "cam_lean_chill"
        )

        private val PREF_PLAYFUL_IDS = setOf(
            "lr_skateboard",
            "lr_mini_trampoline",
            "lr_soap_bubbles",
            "lr_yoyo_blue",
            "lr_butterfly_chase",
            "lr_hula_hoop",
            "lr_ball_kick_camera",
            "lr_domino",
            "act_yoyo",
            "act_gaming_handheld"
        )

        private val PREF_CURIOUS_IDS = setOf(
            "lr_telescope",
            "lr_cardboard_box",
            "lr_swing",
            "cam_peek_behind",
            "act_look_binoculars",
            "act_curious_gaze",
            "act_sweep_camera",
            "lr_vacuum"
        )

        fun dailyPreferenceForDay(dayKey: Int): DailyPreference {
            val values = DailyPreference.values()
            val idx = ((dayKey.toLong() * 2654435761L) ushr 16).toInt().let {
                ((it % values.size) + values.size) % values.size
            }
            return values[idx]
        }

        fun preferenceWeightMultiplier(def: BehaviorDefinition, preference: DailyPreference?): Double =
            when (preference) {
                DailyPreference.CREATIVE -> if (def.id in PREF_CREATIVE_IDS) DAILY_PREFERENCE_MULTIPLIER else 1.0
                DailyPreference.COZY -> if (def.id in PREF_COZY_IDS) DAILY_PREFERENCE_MULTIPLIER else 1.0
                DailyPreference.PLAYFUL -> if (def.id in PREF_PLAYFUL_IDS) DAILY_PREFERENCE_MULTIPLIER else 1.0
                DailyPreference.CURIOUS -> if (def.id in PREF_CURIOUS_IDS) DAILY_PREFERENCE_MULTIPLIER else 1.0
                null -> 1.0
            }
    }
}
