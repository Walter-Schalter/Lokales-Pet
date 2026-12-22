package com.pixelpet.companion.engine

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Roadmap point 5 "Alltag lernen": remembers, per day, when the phone first came on in the morning, which app
 * was opened first and when the phone was put away in the evening. Only package names and minutes, only local.
 *
 * A "routine day" starts at 04:00, so 23:30 and 01:00 belong to the same evening. Minutes are counted from
 * 04:00 ([routineMinute]), which keeps medians across midnight simple (01:00 = 1260, 23:30 = 1170).
 */
data class RoutineDay(
    val day: LocalDate,
    /** Routine minute of the first screen-on in the morning window, -1 = none yet. */
    val firstOnMin: Int = -1,
    /** First app opened shortly after [firstOnMin]; empty = none yet. */
    val firstApp: String = "",
    /** Routine minute of the last screen-off in the evening window, -1 = none yet. */
    val lastOffMin: Int = -1,
)

data class RoutineLog(val days: List<RoutineDay> = emptyList()) {

    fun serialize(): String = buildString {
        append("r1")
        days.forEach { d ->
            append(';').append(d.day).append(',').append(d.firstOnMin).append(',').append(d.firstApp)
                .append(',').append(d.lastOffMin)
        }
    }

    companion object {
        /** Lenient: broken entries are dropped, a broken header yields an empty log. */
        fun parse(raw: String?): RoutineLog {
            if (raw.isNullOrBlank()) return RoutineLog()
            val parts = raw.split(';')
            if (parts[0] != "r1") return RoutineLog()
            val days = parts.drop(1).mapNotNull { entry ->
                val f = entry.split(',')
                if (f.size != 4) return@mapNotNull null
                val day = runCatching { LocalDate.parse(f[0]) }.getOrNull() ?: return@mapNotNull null
                RoutineDay(
                    day = day,
                    firstOnMin = f[1].toIntOrNull()?.takeIf { it in -1 until DailyRoutine.DAY_MIN } ?: -1,
                    firstApp = f[2].takeIf { DailyRoutine.isPlainPackage(it) }.orEmpty(),
                    lastOffMin = f[3].toIntOrNull()?.takeIf { it in -1 until DailyRoutine.DAY_MIN } ?: -1,
                )
            }.distinctBy { it.day }.sortedBy { it.day }.takeLast(DailyRoutine.KEEP_DAYS)
            return RoutineLog(days)
        }
    }
}

/** What the pet has learned so far; null = not enough days yet. Times are clock minutes (0..1439). */
data class LearnedRoutine(
    val wakeClockMin: Int?,
    val bedClockMin: Int?,
    val firstApp: String?,
    val daysObserved: Int,
)

/**
 * Pure Kotlin, persisted through [load]/[save] (string pref in the service). All inputs are local
 * date + hour/minute, so the engine passes its providers and tests can fake any day.
 */
class DailyRoutine(
    private val load: () -> String? = { null },
    private val save: (String) -> Unit = {},
    /** False while the pet is paused or learning is switched off: nothing is recorded then. */
    private val mayLearn: () -> Boolean = { true },
) {
    var log: RoutineLog = RoutineLog.parse(load())
        private set

    /** Routine day on which the evening yawn already played (once per evening). */
    private var yawnedOn: LocalDate? = null

    /**
     * Routine day whose morning was (partly) not observed. Its real first screen-on is unknown, so a later
     * one must not be mistaken for the wake-up time. Only in memory.
     */
    private var morningMissedOn: LocalDate? = null

    /** "Vergessen": drops everything learned; learning starts over with the next morning or evening. */
    fun forget(date: LocalDate, hour: Int) {
        log = RoutineLog()
        yawnedOn = null
        morningMissedOn = routineDay(date, hour)
        save("")
    }

    /** Records a screen-on. Returns true for the first screen-on of the day inside the morning window. */
    fun onScreenOn(date: LocalDate, hour: Int, minute: Int): Boolean {
        val day = routineDay(date, hour)
        val m = routineMinute(hour, minute)
        if (m !in MORNING_WINDOW) return false
        if (!mayLearn()) morningMissedOn = day
        if (morningMissedOn == day) return false
        val today = dayRecord(day)
        if (today.firstOnMin >= 0) return false
        update(today.copy(firstOnMin = m))
        return true
    }

    /**
     * Records the first app of the morning (within [FIRST_APP_WINDOW_MIN] after the first screen-on).
     * Returns true when it is the app the pet already knows as the usual first one.
     */
    fun onAppOpened(packageName: String, date: LocalDate, hour: Int, minute: Int): Boolean {
        if (!isPlainPackage(packageName) || isIgnoredPackage(packageName)) return false
        val day = routineDay(date, hour)
        if (!mayLearn()) morningMissedOn = day
        if (morningMissedOn == day) return false
        val today = log.days.firstOrNull { it.day == day } ?: return false
        if (today.firstOnMin < 0 || today.firstApp.isNotEmpty()) return false
        if (routineMinute(hour, minute) - today.firstOnMin !in 0..FIRST_APP_WINDOW_MIN) return false
        val usual = learned(date, hour).firstApp
        update(today.copy(firstApp = packageName))
        return usual == packageName
    }

    /** Records a screen-off; the last one inside the evening window counts as "Handy weg". */
    fun onScreenOff(date: LocalDate, hour: Int, minute: Int) {
        val m = routineMinute(hour, minute)
        if (m !in EVENING_WINDOW || !mayLearn()) return
        val day = routineDay(date, hour)
        update(dayRecord(day).copy(lastOffMin = m))
    }

    /**
     * Learned habits, preferring days of the same kind (weekday/weekend) when there are enough of them.
     * [weekend] = null means the kind of today.
     */
    fun learned(date: LocalDate, hour: Int, weekend: Boolean? = null): LearnedRoutine {
        val today = routineDay(date, hour)
        val wantWeekend = weekend ?: isWeekend(today)
        val recent = log.days.filter { it.day < today && it.day >= today.minusDays(LOOKBACK_DAYS) }
        val sameKind = recent.filter { isWeekend(it.day) == wantWeekend }
        fun pick(sel: (RoutineDay) -> Int): Int? {
            val own = sameKind.map(sel).filter { it >= 0 }
            val all = recent.map(sel).filter { it >= 0 }
            val src = if (own.size >= MIN_DAYS) own else all
            return if (src.size >= MIN_DAYS) toClockMinute(median(src)) else null
        }
        val apps = recent.map { it.firstApp }.filter { it.isNotEmpty() }
        val top = apps.groupingBy { it }.eachCount().maxByOrNull { it.value }
        val firstApp = top?.takeIf { it.value >= MIN_DAYS && it.value * 2 >= apps.size }?.key
        return LearnedRoutine(pick { it.firstOnMin }, pick { it.lastOffMin }, firstApp, recent.size)
    }

    /** True once per evening, in the half hour before (until shortly after) the usual "Handy weg" time. */
    fun shouldYawnNow(date: LocalDate, hour: Int, minute: Int): Boolean {
        val day = routineDay(date, hour)
        if (yawnedOn == day) return false
        val bed = learned(date, hour).bedClockMin ?: return false
        val delta = routineMinute(hour, minute) - routineMinute(bed / 60, bed % 60)
        return delta in -YAWN_BEFORE_MIN..YAWN_AFTER_MIN
    }

    fun markYawned(date: LocalDate, hour: Int) {
        yawnedOn = routineDay(date, hour)
    }

    /** True when the current time is close to the learned wake-up time (morning greeting "wartet schon"). */
    fun isNearUsualWake(date: LocalDate, hour: Int, minute: Int): Boolean {
        val wake = learned(date, hour).wakeClockMin ?: return false
        val delta = routineMinute(hour, minute) - routineMinute(wake / 60, wake % 60)
        return delta in -WAKE_TOLERANCE_MIN..WAKE_TOLERANCE_MIN
    }

    private fun dayRecord(day: LocalDate) = log.days.firstOrNull { it.day == day } ?: RoutineDay(day)

    private fun update(record: RoutineDay) {
        val days = (log.days.filter { it.day != record.day } + record).sortedBy { it.day }.takeLast(KEEP_DAYS)
        log = RoutineLog(days)
        save(log.serialize())
    }

    companion object {
        const val DAY_MIN = 24 * 60
        private const val DAY_START_HOUR = 4
        const val KEEP_DAYS = 21
        const val LOOKBACK_DAYS = 14L
        const val MIN_DAYS = 3
        /** 05:00–13:00: the first screen-on there counts as "aufgewacht". */
        val MORNING_WINDOW = 60..540
        /** 18:00–04:00: the last screen-off there counts as "Handy abends weg". */
        val EVENING_WINDOW = 840 until DAY_MIN
        const val FIRST_APP_WINDOW_MIN = 30
        const val YAWN_BEFORE_MIN = 30
        const val YAWN_AFTER_MIN = 10
        const val WAKE_TOLERANCE_MIN = 45

        fun routineMinute(hour: Int, minute: Int): Int =
            ((hour - DAY_START_HOUR) * 60 + minute + DAY_MIN) % DAY_MIN

        fun routineDay(date: LocalDate, hour: Int): LocalDate =
            if (hour < DAY_START_HOUR) date.minusDays(1) else date

        fun toClockMinute(routineMin: Int): Int = (routineMin + DAY_START_HOUR * 60) % DAY_MIN

        private fun isWeekend(day: LocalDate) = day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY

        private fun median(values: List<Int>): Int {
            val s = values.sorted()
            return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
        }

        /** Package names only: letters, digits, '.', '_' (keeps the log format safe). */
        fun isPlainPackage(p: String): Boolean =
            p.isNotEmpty() && p.length <= 120 && p.all { it.isLetterOrDigit() || it == '.' || it == '_' }

        /** Home screens and system UI are not "the first app". */
        fun isIgnoredPackage(p: String): Boolean =
            p == "android" || p.contains("launcher") || p.contains("systemui") || p.startsWith("com.pixelpet.")

        fun formatClock(clockMin: Int): String = "%d:%02d".format(clockMin / 60, clockMin % 60)
    }
}
