package com.pixelpet.companion.triggers

/**
 * Low battery is mentioned once per discharge (audit point 6): one short warning plus a short lean against the
 * battery icon, then normal life goes on. "Once" survives restarts of the app through [load]/[save].
 */
class LowBatteryNotice(
    load: () -> Boolean = { false },
    private val save: (Boolean) -> Unit = {}
) {
    private var notified = load()
    private var leanUntilMs = Long.MIN_VALUE
    private var isLow = false

    fun onBatteryLevel(percent: Int, isCharging: Boolean) {
        isLow = percent < LOW_PERCENT && !isCharging
        // A short stop at the charger is no new discharge; only a noticeably fuller battery is.
        if (percent >= REARM_PERCENT && notified) {
            notified = false
            save(false)
        }
    }

    fun isDue(): Boolean = isLow && !notified

    fun markShown(nowMs: Long) {
        notified = true
        save(true)
        leanUntilMs = nowMs + LEAN_MS
    }

    /** Right after the warning: tired at the battery icon. */
    fun isLeaning(nowMs: Long): Boolean = isLow && nowMs < leanUntilMs

    companion object {
        const val LOW_PERCENT = 15
        const val REARM_PERCENT = 20
        const val LEAN_MS = 60_000L
    }
}
