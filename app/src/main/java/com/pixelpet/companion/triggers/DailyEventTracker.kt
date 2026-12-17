package com.pixelpet.companion.triggers

import com.pixelpet.companion.engine.VisitorKind
import java.time.LocalDate

/**
 * Tracks once-per-day voluntary budgets (Daily Gift & Rare Mini-Visitor) cleanly
 * with persisted calendar-date guards.
 */
class DailyEventTracker(
    private val loadLastGiftDateIso: () -> String = { "" },
    private val saveLastGiftDateIso: (String) -> Unit = {},
    private val loadLastVisitorDateIso: () -> String = { "" },
    private val saveLastVisitorDateIso: (String) -> Unit = {},
    private val loadLastVisitorKind: () -> VisitorKind? = { null },
    private val saveLastVisitorKind: (VisitorKind) -> Unit = {},
    private val loadLastMorningSyncDateIso: () -> String = { "" },
    private val saveLastMorningSyncDateIso: (String) -> Unit = {}
) {
    private var lastGiftDateIso: String = loadLastGiftDateIso()
    private var lastVisitorDateIso: String = loadLastVisitorDateIso()
    private var lastVisitorKind: VisitorKind? = loadLastVisitorKind()
    private var lastMorningSyncDateIso: String = loadLastMorningSyncDateIso()

    fun canGiveGiftToday(today: LocalDate): Boolean = lastGiftDateIso != today.toString()

    fun markGiftGivenToday(today: LocalDate) {
        val iso = today.toString()
        lastGiftDateIso = iso
        saveLastGiftDateIso(iso)
    }

    fun canSpawnVisitorToday(today: LocalDate): Boolean = lastVisitorDateIso != today.toString()

    fun nextVisitorKind(): VisitorKind = when (lastVisitorKind) {
        VisitorKind.CHICK -> VisitorKind.KITTEN
        VisitorKind.KITTEN, null -> VisitorKind.CHICK
    }

    fun markVisitorSpawnedToday(today: LocalDate, kind: VisitorKind) {
        val iso = today.toString()
        lastVisitorDateIso = iso
        lastVisitorKind = kind
        saveLastVisitorDateIso(iso)
        saveLastVisitorKind(kind)
    }

    fun canTriggerMorningSyncToday(today: LocalDate): Boolean =
        lastMorningSyncDateIso != today.toString()

    fun markMorningSyncTriggeredToday(today: LocalDate) {
        val iso = today.toString()
        lastMorningSyncDateIso = iso
        saveLastMorningSyncDateIso(iso)
    }
}
