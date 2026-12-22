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
