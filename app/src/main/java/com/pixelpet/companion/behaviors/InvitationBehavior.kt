package com.pixelpet.companion.behaviors

import com.pixelpet.companion.engine.InvitationKind
import com.pixelpet.companion.engine.PetEmote
import kotlin.random.Random

/**
 * Pure-Kotlin spontaneous invitation controller (every ~2.5-4.5 hours, 20s window, zero punishment).
 * Companion waves playfully and shows an idea bubble (RPS, Snack, Ball, or Shake/Rock).
 */
class InvitationController(
    private val random: Random = Random.Default
) {
    var activeKind: InvitationKind? = null
        private set

    var expiresAtMs: Long = 0L
        private set

    private var nextEligibleAtMs: Long = 0L

    val isActive: Boolean get() = activeKind != null

    fun scheduleInitial(nowMs: Long) {
        if (nextEligibleAtMs == 0L) {
            nextEligibleAtMs = nowMs + INITIAL_MIN_DELAY_MS + random.nextLong(INITIAL_SPAN_MS)
        }
    }

    fun canTriggerRandomly(nowMs: Long): Boolean {
        if (nextEligibleAtMs == 0L) scheduleInitial(nowMs)
        return !isActive && nowMs >= nextEligibleAtMs
    }

    fun start(
        nowMs: Long,
        kindOverride: InvitationKind? = null,
        durationMs: Long = DEFAULT_WAIT_DURATION_MS
    ): InvitationKind {
        val kinds = InvitationKind.values()
        val chosen = kindOverride ?: kinds[random.nextInt(kinds.size)]
        activeKind = chosen
        expiresAtMs = nowMs + durationMs
        nextEligibleAtMs = nowMs + COOLDOWN_MIN_MS + random.nextLong(COOLDOWN_SPAN_MS)
        return chosen
    }

    fun update(nowMs: Long) {
        if (isActive && nowMs >= expiresAtMs) {
            cancel()
        }
    }

    fun tryFulfill(matchingKinds: Set<InvitationKind>, nowMs: Long): InvitationKind? {
        val current = activeKind ?: return null
        if (nowMs >= expiresAtMs) {
            cancel()
            return null
        }
        if (current in matchingKinds) {
            cancel()
            return current
        }
        return null
    }

    fun cancel() {
        activeKind = null
        expiresAtMs = 0L
    }

    companion object {
        const val DEFAULT_WAIT_DURATION_MS = 20_000L
        const val INITIAL_MIN_DELAY_MS = 25L * 60_000L
        const val INITIAL_SPAN_MS = 20L * 60_000L
        const val COOLDOWN_MIN_MS = 150L * 60_000L // 2.5 hours
        const val COOLDOWN_SPAN_MS = 120L * 60_000L // + up to 2h

        fun emoteFor(kind: InvitationKind): PetEmote = when (kind) {
            InvitationKind.RPS -> PetEmote.INVITE_RPS
            InvitationKind.SNACK -> PetEmote.INVITE_SNACK
            InvitationKind.BALL -> PetEmote.INVITE_BALL
            InvitationKind.SHAKE_OR_ROCK -> PetEmote.INVITE_ROCK
        }
    }
}
