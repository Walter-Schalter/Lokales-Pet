package com.pixelpet.companion.triggers

enum class TypingRhythmKind {
    MASS_DELETE,
    FAST_FLOW
}

/**
 * Privacy-safe typing cadence detector driven strictly by integer added/removed
 * character counts from AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED (never text).
 */
class TypingRhythmTracker(
    private val windowMs: Long = DEFAULT_WINDOW_MS,
    private val deleteThresholdChars: Int = DEFAULT_DELETE_THRESHOLD_CHARS,
    private val fastAddThresholdChars: Int = DEFAULT_FAST_ADD_THRESHOLD_CHARS,
    private val fastFlowMinEvents: Int = DEFAULT_FAST_FLOW_MIN_EVENTS,
    private val deleteCooldownMs: Long = DEFAULT_DELETE_COOLDOWN_MS,
    private val flowCooldownMs: Long = DEFAULT_FLOW_COOLDOWN_MS
) {
    private data class CountSample(val uptimeMs: Long, val deltaChars: Int)

    private val deleteSamples = ArrayDeque<CountSample>()
    private val addSamples = ArrayDeque<CountSample>()
    private var lastDeleteTriggerMs = -deleteCooldownMs
    private var lastFlowTriggerMs = -flowCooldownMs

    fun recordChange(
        uptimeMs: Long,
        addedCount: Int,
        removedCount: Int,
        isPasswordField: Boolean
    ): TypingRhythmKind? {
        if (isPasswordField) {
            reset()
            return null
        }

        val added = addedCount.coerceAtLeast(0)
        val removed = removedCount.coerceAtLeast(0)
        if (added == 0 && removed == 0) return null

        pruneOld(uptimeMs)

        val netDeleted = removed - added
        if (netDeleted > 0 && added <= MAX_ADDED_DURING_DELETE) {
            deleteSamples.addLast(CountSample(uptimeMs, netDeleted))
            val totalDeleted = deleteSamples.sumOf { it.deltaChars }
            if (totalDeleted >= deleteThresholdChars &&
                uptimeMs - lastDeleteTriggerMs >= deleteCooldownMs
            ) {
                lastDeleteTriggerMs = uptimeMs
                deleteSamples.clear()
                addSamples.clear()
                return TypingRhythmKind.MASS_DELETE
            }
            return null
        }

        // Ignore huge single-event programmatic pastes / field swaps when measuring typing flow.
        val netAdded = added - removed
        if (netAdded in 1..MAX_TYPING_CHUNK_CHARS) {
            addSamples.addLast(CountSample(uptimeMs, netAdded))
            val totalAdded = addSamples.sumOf { it.deltaChars }
            if (addSamples.size >= fastFlowMinEvents &&
                totalAdded >= fastAddThresholdChars &&
                uptimeMs - lastFlowTriggerMs >= flowCooldownMs
            ) {
                lastFlowTriggerMs = uptimeMs
                addSamples.clear()
                return TypingRhythmKind.FAST_FLOW
            }
        }

        return null
    }

    fun reset() {
        deleteSamples.clear()
        addSamples.clear()
    }

    private fun pruneOld(uptimeMs: Long) {
        val minTime = uptimeMs - windowMs
        while (deleteSamples.isNotEmpty() && deleteSamples.first().uptimeMs < minTime) {
            deleteSamples.removeFirst()
        }
        while (addSamples.isNotEmpty() && addSamples.first().uptimeMs < minTime) {
            addSamples.removeFirst()
        }
    }

    companion object {
        const val DEFAULT_WINDOW_MS = 3_500L
        const val DEFAULT_DELETE_THRESHOLD_CHARS = 12
        const val DEFAULT_FAST_ADD_THRESHOLD_CHARS = 22
        const val DEFAULT_FAST_FLOW_MIN_EVENTS = 8
        const val DEFAULT_DELETE_COOLDOWN_MS = 14_000L
        const val DEFAULT_FLOW_COOLDOWN_MS = 22_000L
        private const val MAX_ADDED_DURING_DELETE = 2
        private const val MAX_TYPING_CHUNK_CHARS = 12
    }
}
