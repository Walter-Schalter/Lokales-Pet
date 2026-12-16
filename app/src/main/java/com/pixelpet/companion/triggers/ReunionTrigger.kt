package com.pixelpet.companion.triggers

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Pure-Kotlin tracker detecting genuine long-absence reunions:
 * - Screen was OFF for at least 2 hours before unlock (`ACTION_USER_PRESENT`), OR
 * - First morning unlock (05:00-11:59) after overnight screen-off.
 *
 * Uses wall-clock epoch time (System.currentTimeMillis) so Android deep sleep is counted accurately.
 */
class ReunionTriggerTracker(
    private val loadLastScreenOffEpochMs: () -> Long = { 0L },
    private val saveLastScreenOffEpochMs: (Long) -> Unit = {},
    private val loadLastScreenOffDateIso: () -> String = { "" },
    private val saveLastScreenOffDateIso: (String) -> Unit = {},
    private val loadLastMorningReunionDateIso: () -> String = { "" },
    private val saveLastMorningReunionDateIso: (String) -> Unit = {}
) {
    private var lastScreenOffEpochMs: Long = loadLastScreenOffEpochMs()
    private var lastScreenOffDateIso: String = loadLastScreenOffDateIso()
    private var lastMorningReunionDateIso: String = loadLastMorningReunionDateIso()

    fun onScreenOff(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()) {
        lastScreenOffEpochMs = epochMs
        val dateIso = Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDate().toString()
        lastScreenOffDateIso = dateIso
        saveLastScreenOffEpochMs(epochMs)
        saveLastScreenOffDateIso(dateIso)
    }

    fun onUnlock(
        epochMs: Long,
        today: LocalDate,
        localHour: Int
    ): Boolean {
        val offEpoch = lastScreenOffEpochMs
        if (offEpoch <= 0L || epochMs <= offEpoch) return false

        val elapsedOffMs = epochMs - offEpoch
        val todayIso = today.toString()

        if (elapsedOffMs >= REUNION_THRESHOLD_MS) {
            if (localHour in MORNING_START_HOUR..MORNING_END_HOUR) {
                lastMorningReunionDateIso = todayIso
                saveLastMorningReunionDateIso(todayIso)
            }
            lastScreenOffEpochMs = 0L
            saveLastScreenOffEpochMs(0L)
            return true
        }

        val isMorningFirstUnlock = localHour in MORNING_START_HOUR..MORNING_END_HOUR &&
            lastMorningReunionDateIso != todayIso &&
            lastScreenOffDateIso.isNotBlank() &&
            lastScreenOffDateIso != todayIso &&
            elapsedOffMs >= MIN_OVERNIGHT_OFF_MS

        if (isMorningFirstUnlock) {
            lastMorningReunionDateIso = todayIso
            saveLastMorningReunionDateIso(todayIso)
            lastScreenOffEpochMs = 0L
            saveLastScreenOffEpochMs(0L)
            return true
        }

        return false
    }

    companion object {
        const val REUNION_THRESHOLD_MS = 2L * 60L * 60L * 1000L
        const val MIN_OVERNIGHT_OFF_MS = 20L * 60L * 1000L
        const val MORNING_START_HOUR = 5
        const val MORNING_END_HOUR = 11
    }
}
