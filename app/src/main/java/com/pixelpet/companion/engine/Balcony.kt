package com.pixelpet.companion.engine

import kotlin.random.Random

/**
 * Idea 10: the balcony right of the camera. It fills the calibrated lookout strip (from beside the camera hole to where
 * the status icons begin) and is never wider than that, so it hides neither the camera nor the icons.
 */
object BalconyLayout {
    /** Narrower strips have no balcony at all: the pet just stands there as before. */
    const val MIN_PET_WIDTHS = 1.25f
    /** From these widths on (units) there is room for more than railing and pet. */
    const val PALM_FROM_UNITS = 44
    const val DECKCHAIR_FROM_UNITS = 56
    const val TABLE_FROM_UNITS = 66

    /** Pieces from the back to the front, or null when the strip is too narrow for a balcony. */
    fun place(stripStart: Float, stripEnd: Float, petUnit: Float, maxHeightPx: Float = Float.MAX_VALUE): RoomPlacement? {
        val width = stripEnd - stripStart
        if (petUnit <= 0f || width < petUnit * RoomFurniture.PET_UNITS * MIN_PET_WIDTHS) return null
        val unit = minOf(petUnit, maxHeightPx / RoomCompositions.MAX_HEIGHT_UNITS)
        if (unit <= 0f) return null
        // The railing has a bar every 4 px; it ends with one.
        val units = (((width / unit).toInt() - 1) / 4 * 4 + 1).coerceAtLeast(1)
        fun at(piece: RoomFurniture, x: Int, w: Int = piece.widthPx) = PlacedFurniture(piece, stripStart + x * unit, unit, 0, w)
        val pieces = buildList {
            add(at(RoomFurniture.RAILING, 0, units))
            if (units >= PALM_FROM_UNITS) add(at(RoomFurniture.PALM, units - RoomFurniture.PALM.widthPx))
            if (units >= TABLE_FROM_UNITS) add(at(RoomFurniture.SIDE_TABLE, RoomFurniture.DECKCHAIR.widthPx + 1))
            if (units >= DECKCHAIR_FROM_UNITS) add(at(RoomFurniture.DECKCHAIR, 0))
        }
        return RoomPlacement(unit, pieces)
    }
}

/** The balcony grows out of the floor when the pet comes out and sinks back when it goes in. */
class BalconyStage {
    var isOpen = false
        private set
    private var from = 0f
    private var changedAtMs = 0L

    /** [atOnce] = nobody saw the pet leave (screen off, dragged away): nothing may be left standing. */
    fun update(open: Boolean, nowMs: Long, atOnce: Boolean = false) {
        if (open != isOpen) {
            from = appear(nowMs)
            isOpen = open
            changedAtMs = nowMs
        }
        if (atOnce && !open) from = 0f
    }

    /** 0 = not there, 1 = complete. */
    fun appear(nowMs: Long): Float {
        val step = (nowMs - changedAtMs).coerceAtLeast(0L).toFloat() / GROW_MS
        return if (isOpen) minOf(1f, from + step) else maxOf(0f, from - step)
    }

    fun isMoving(nowMs: Long): Boolean = appear(nowMs) != (if (isOpen) 1f else 0f)

    companion object {
        const val GROW_MS = 420L
    }
}

/**
 * When the next balcony break is due: at random every 30 to 60 minutes. One that falls into sleep, a dark display or a
 * hidden pet is simply gone ([skipMissed]); only while the pet is busy it waits a moment ([GRACE_MS]).
 */
class BreakTimer(private val random: Random) {
    private var nextAtMs = 0L

    fun isDue(nowMs: Long): Boolean {
        if (nextAtMs == 0L) taken(nowMs)
        if (nowMs - nextAtMs > GRACE_MS) skipMissed(nowMs)
        return nowMs >= nextAtMs
    }

    fun taken(nowMs: Long) {
        nextAtMs = nowMs + gap()
    }

    fun skipMissed(nowMs: Long) {
        if (nextAtMs == 0L) taken(nowMs)
        while (nextAtMs <= nowMs) nextAtMs += gap()
    }

    fun waitMs(nowMs: Long): Long = nextAtMs - nowMs

    private fun gap() = MIN_GAP_MS + random.nextLong(MAX_GAP_MS - MIN_GAP_MS + 1L)

    companion object {
        const val MIN_GAP_MS = 30L * 60_000L
        const val MAX_GAP_MS = 60L * 60_000L
        const val GRACE_MS = 5L * 60_000L
    }
}

enum class PigeonFrame { SIT, PECK, FLY_A, FLY_B }

/** The pigeon in screen px: [xPx] = left edge, [bottomPx] = its feet. */
data class ZonePigeon(val xPx: Float, val bottomPx: Float, val unit: Float, val frame: PigeonFrame, val facingLeft: Boolean)

/**
 * Idea 10: a pigeon flies in, sits on the rail, pecks and flies off again. Pure function of time; it stays inside the
 * balcony strip, so it never covers the camera or the status icons.
 */
class PigeonVisit(
    private val startedAtMs: Long,
    private val spotXPx: Float,
    private val railYPx: Float,
    private val unit: Float,
    /** Looks at the pet, which stands on its left. */
    private val facingLeft: Boolean,
    private val stripLeft: Float,
    private val stripRight: Float,
) {
    private var leavesAtMs = startedAtMs + ARRIVES_AFTER_MS + FLIGHT_MS + SITS_MS

    fun isSitting(nowMs: Long) = nowMs >= startedAtMs + ARRIVES_AFTER_MS + FLIGHT_MS && nowMs < leavesAtMs
    fun isFlying(nowMs: Long) = frame(nowMs) != null && !isSitting(nowMs)
    fun isOver(nowMs: Long) = nowMs >= leavesAtMs + FLIGHT_MS

    /** Startled or no longer watched: flies off at once. Not landed yet = it does not come at all. */
    fun leave(nowMs: Long) {
        if (nowMs < leavesAtMs) leavesAtMs = if (isSitting(nowMs)) nowMs else nowMs - FLIGHT_MS
    }

    fun frame(nowMs: Long): ZonePigeon? {
        val landsAt = startedAtMs + ARRIVES_AFTER_MS + FLIGHT_MS
        if (isOver(nowMs) || nowMs < landsAt - FLIGHT_MS) return null
        // 1 = high up in the sky, 0 = on the rail.
        val away = when {
            nowMs < landsAt -> (landsAt - nowMs).toFloat() / FLIGHT_MS
            nowMs < leavesAtMs -> 0f
            else -> (nowMs - leavesAtMs).toFloat() / FLIGHT_MS
        }
        val side = if (facingLeft == nowMs < leavesAtMs) 1f else -1f
        val x = (spotXPx + side * away * SIDEWAYS_UNITS * unit)
            .coerceIn(stripLeft, maxOf(stripLeft, stripRight - WIDTH_UNITS * unit))
        val pose = when {
            away > 0f -> if ((nowMs / 120L) % 2L == 0L) PigeonFrame.FLY_A else PigeonFrame.FLY_B
            (nowMs - landsAt) % 3_600L in 1_500L..2_300L && (nowMs / 200L) % 2L == 0L -> PigeonFrame.PECK
            else -> PigeonFrame.SIT
        }
        // Up to where it is completely above the screen.
        val bottom = railYPx * (1f - away * away)
        return ZonePigeon(x, bottom, unit, pose, if (nowMs < leavesAtMs) facingLeft else !facingLeft)
    }

    companion object {
        const val WIDTH_UNITS = 11
        const val ARRIVES_AFTER_MS = 2_500L
        const val FLIGHT_MS = 1_200L
        const val SITS_MS = 11_000L
        const val WATCH_MS = ARRIVES_AFTER_MS + FLIGHT_MS + SITS_MS + 900L
        /** Rail height above the floor and the narrowest balcony with room for pet and pigeon. */
        const val RAIL_UNITS = 11
        const val MIN_STRIP_UNITS = 38
        /** Rare: chance per balcony activity by day without rain or snow, and the shortest time between two visits. */
        const val CHANCE = 0.08
        const val MIN_GAP_MS = 2L * 3_600_000L
        private const val SIDEWAYS_UNITS = 14f
    }
}

/** Test runs of idea 10; the scenes that are not one behaviour last [ms]. */
enum class BalconyTestKind(val ms: Long) { SMOKE(0L), DODGE_MUSIC(45_000L), RAIN(35_000L), PIGEON(30_000L) }
