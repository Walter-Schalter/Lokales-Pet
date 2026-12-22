package com.pixelpet.companion.triggers

import com.pixelpet.companion.engine.Holiday
import com.pixelpet.companion.engine.PetOutfit
import com.pixelpet.companion.engine.Season
import java.time.LocalDate
import kotlin.random.Random

/**
 * Pure-Kotlin resolver for astronomical/calendar seasons, fixed & movable holidays
 * (Gauss Gregorian Easter algorithm), and daily + seasonal + holiday outfit rotation.
 */
object SeasonAndHolidayResolver {

    val EVERYDAY_OUTFITS: List<PetOutfit> = listOf(
        PetOutfit.NONE,
        PetOutfit.BASEBALL_CAP,
        PetOutfit.BEANIE,
        PetOutfit.NERD_GLASSES,
        PetOutfit.BOW_TIE,
        PetOutfit.HEAD_LEAF,
        PetOutfit.BANDANA,
        PetOutfit.SCARF
    )

    fun nextOutfit(current: PetOutfit): PetOutfit {
        val idx = EVERYDAY_OUTFITS.indexOf(current)
        return if (idx < 0) EVERYDAY_OUTFITS[1] else EVERYDAY_OUTFITS[(idx + 1) % EVERYDAY_OUTFITS.size]
    }

    fun resolveSeason(date: LocalDate): Season = when (date.monthValue) {
        3, 4, 5 -> Season.SPRING
        6, 7, 8 -> Season.SUMMER
        9, 10, 11 -> Season.AUTUMN
        else -> Season.WINTER
    }

    /**
     * Anonymous Gregorian / Gauss Easter Sunday calculation (valid for all Gregorian years).
     */
    fun computeEasterSunday(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = ((h + l - 7 * m + 114) % 31) + 1
        return LocalDate.of(year, month, day)
    }

    fun resolveHoliday(date: LocalDate): Holiday {
        val month = date.monthValue
        val day = date.dayOfMonth

        // Movable Easter checked before April Fools if dates coincide (e.g. 2018 / 2029)
        val easterSunday = computeEasterSunday(date.year)
        val easterMonday = easterSunday.plusDays(1)
        if (date == easterSunday || date == easterMonday) {
            return Holiday.EASTER
        }

        return when {
            month == 6 && day == 21 -> Holiday.BIRTHDAY
            month == 12 && day in 24..26 -> Holiday.CHRISTMAS
            (month == 12 && day == 31) || (month == 1 && day == 1) -> Holiday.NEW_YEAR
            month == 10 && day == 31 -> Holiday.HALLOWEEN
            month == 2 && day == 14 -> Holiday.VALENTINES
            month == 4 && day == 1 -> Holiday.APRIL_FOOLS
            month == 12 && day == 6 -> Holiday.NIKOLAUS
            else -> Holiday.NONE
        }
    }

    /** The Christmas tree stands in the living room from 1 December to 6 January. */
    fun isChristmasTreeSeason(date: LocalDate): Boolean =
        date.monthValue == 12 || (date.monthValue == 1 && date.dayOfMonth <= 6)

    /** First minutes of the new year: a bit of slack for a phone that is switched on just after midnight. */
    fun isNewYearFireworksTime(date: LocalDate, hour: Int, minute: Int): Boolean =
        date.monthValue == 1 && date.dayOfMonth == 1 && hour == 0 && minute < 5

    /** On New Year's Eve: how long a stopped render loop may rest; looks every second in the last minute. Else null. */
    fun newYearWakeDelayMs(date: LocalDate, hour: Int, minute: Int): Long? {
        if (date.monthValue != 12 || date.dayOfMonth != 31) return null
        val minutesUntilLast = 23 * 60 + 59 - (hour * 60 + minute)
        return if (minutesUntilLast <= 0) 1_000L else minutesUntilLast * 60_000L
    }

    /**
     * Picks the outfit for a given day and slot (0 = morning/first unlock, 1 = afternoon).
     * Special holidays immediately override normal daily/seasonal rotation.
     */
    fun pickOutfitForSlot(
        date: LocalDate,
        slotIndex: Int,
        previousOutfit: PetOutfit? = null,
        random: Random = Random.Default
    ): PetOutfit {
        val holiday = resolveHoliday(date)
        if (holiday != Holiday.NONE) {
            return holidayOutfitFor(holiday, slotIndex, random)
        }

        val season = resolveSeason(date)
        val weightedPool = buildWeightedPool(season)
        val filtered = if (previousOutfit != null && weightedPool.size > 1) {
            weightedPool.filter { it.first != previousOutfit }
        } else {
            weightedPool
        }
        val activePool = filtered.ifEmpty { weightedPool }

        val totalWeight = activePool.sumOf { it.second }
        var roll = random.nextDouble() * totalWeight
        for ((outfit, weight) in activePool) {
            roll -= weight
            if (roll <= 0.0) return outfit
        }
        return activePool.last().first
    }

    /**
     * Wardrobe-aware outfit pick: `null` keeps the automatic rotation of [pickOutfitForSlot];
     * a fixed outfit is worn every slot, unless [holidayOverride] lets a holiday outfit win.
     */
    fun resolveWardrobeOutfit(
        wardrobeOutfit: PetOutfit?,
        holidayOverride: Boolean,
        date: LocalDate,
        slotIndex: Int,
        previousOutfit: PetOutfit? = null,
        random: Random = Random.Default
    ): PetOutfit {
        if (wardrobeOutfit == null) {
            return pickOutfitForSlot(date, slotIndex, previousOutfit, random)
        }
        if (holidayOverride) {
            val holiday = resolveHoliday(date)
            if (holiday != Holiday.NONE) {
                return holidayOutfitFor(holiday, slotIndex, random)
            }
        }
        return wardrobeOutfit
    }

    fun holidayOutfitFor(
        holiday: Holiday,
        slotIndex: Int = 0,
        random: Random = Random.Default
    ): PetOutfit = when (holiday) {
        Holiday.BIRTHDAY -> PetOutfit.PARTY_HAT
        Holiday.CHRISTMAS, Holiday.NIKOLAUS -> PetOutfit.SANTA_HAT
        Holiday.NEW_YEAR -> PetOutfit.PARTY_HAT
        Holiday.HALLOWEEN -> if (slotIndex % 2 == 0 && random.nextBoolean()) {
            PetOutfit.HALLOWEEN_WITCH_HAT
        } else {
            PetOutfit.HALLOWEEN_GHOST_SHEET
        }
        Holiday.VALENTINES -> PetOutfit.VALENTINE_HEARTS
        Holiday.APRIL_FOOLS -> PetOutfit.APRIL_FOOLS_MUSTACHE
        Holiday.EASTER -> PetOutfit.EASTER_BUNNY_EARS
        Holiday.NONE -> PetOutfit.NONE
    }

    private fun buildWeightedPool(season: Season): List<Pair<PetOutfit, Double>> = when (season) {
        Season.SPRING -> listOf(
            PetOutfit.NONE to 1.0,
            PetOutfit.SPRING_FLOWER to 2.4,
            PetOutfit.HEAD_LEAF to 1.5,
            PetOutfit.BASEBALL_CAP to 1.0,
            PetOutfit.BEANIE to 0.7,
            PetOutfit.NERD_GLASSES to 1.0,
            PetOutfit.BOW_TIE to 1.0,
            PetOutfit.BANDANA to 1.1,
            PetOutfit.SCARF to 0.4
        )
        Season.SUMMER -> listOf(
            PetOutfit.NONE to 0.9,
            PetOutfit.SUMMER_SUN_HAT to 2.3,
            PetOutfit.SUMMER_SUNGLASSES to 2.3,
            PetOutfit.BASEBALL_CAP to 1.4,
            PetOutfit.BANDANA to 1.2,
            PetOutfit.NERD_GLASSES to 0.8,
            PetOutfit.BOW_TIE to 0.9,
            PetOutfit.HEAD_LEAF to 1.0
        )
        Season.AUTUMN -> listOf(
            PetOutfit.NONE to 0.9,
            PetOutfit.SCARF to 2.5,
            PetOutfit.HEAD_LEAF to 2.2,
            PetOutfit.BEANIE to 1.6,
            PetOutfit.NERD_GLASSES to 1.1,
            PetOutfit.BOW_TIE to 1.0,
            PetOutfit.BANDANA to 0.9,
            PetOutfit.BASEBALL_CAP to 0.8
        )
        Season.WINTER -> listOf(
            PetOutfit.NONE to 0.8,
            PetOutfit.WINTER_KNIT_HAT_SCARF to 2.6,
            PetOutfit.BEANIE to 2.2,
            PetOutfit.SCARF to 2.2,
            PetOutfit.NERD_GLASSES to 1.0,
            PetOutfit.BOW_TIE to 1.0,
            PetOutfit.BANDANA to 0.6,
            PetOutfit.BASEBALL_CAP to 0.5
        )
    }
}
