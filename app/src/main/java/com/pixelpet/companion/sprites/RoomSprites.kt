package com.pixelpet.companion.sprites

import com.pixelpet.companion.engine.RoomFurniture

/**
 * Point 7 "Räume": furniture pixel art (palette chars as for the pet, '.' = transparent), built from simple
 * shapes at exactly the sizes of the table in [RoomFurniture]. Upgrade levels 1 and 2 add details on top, so a
 * piece gets nicer over the weeks without changing its size. Coordinates in the builders count from the floor up.
 */
object RoomSprites {

    /** One opaque pixel, relative to the piece's bottom-left corner (dy counts upwards from the floor). */
    data class Pixel(val dx: Int, val dyFromFloor: Int, val ch: Char)

    /** Drawing surface, y = 0 is the floor row. */
    private class Grid(val w: Int, val h: Int) {
        private val c = Array(h) { CharArray(w) { '.' } }

        fun px(x: Int, y: Int, ch: Char) {
            if (x in 0 until w && y in 0 until h) c[h - 1 - y][x] = ch
        }

        fun fill(x: Int, y: Int, fw: Int, fh: Int, ch: Char) {
            for (yy in y until y + fh) for (xx in x until x + fw) px(xx, yy, ch)
        }

        /** Rectangle with a dark outline and [ch] inside. */
        fun box(x: Int, y: Int, bw: Int, bh: Int, ch: Char) {
            fill(x, y, bw, bh, '#')
            if (bw > 2 && bh > 2) fill(x + 1, y + 1, bw - 2, bh - 2, ch)
        }

        fun hline(x: Int, y: Int, len: Int, ch: Char) = fill(x, y, len, 1, ch)
        fun vline(x: Int, y: Int, len: Int, ch: Char) = fill(x, y, 1, len, ch)

        fun rows(): List<String> = c.map { String(it) }
    }

    private fun draw(piece: RoomFurniture, level: Int, open: Boolean): Grid {
        val g = Grid(piece.widthPx, piece.heightPx)
        when (piece) {
            RoomFurniture.SOFA -> sofa(g, level)
            RoomFurniture.FLOOR_LAMP -> floorLamp(g, level)
            RoomFurniture.PLANT -> plant(g, level)
            RoomFurniture.JAR -> jar(g, level)
            RoomFurniture.LIVING_RUG -> rug(g, level, 'R', 'Y')
            RoomFurniture.PICTURE -> picture(g, level)
            RoomFurniture.BED -> bed(g, level)
            RoomFurniture.NIGHT_LAMP -> nightLamp(g, level)
            RoomFurniture.WARDROBE -> wardrobe(g, level)
            RoomFurniture.BED_RUG -> rug(g, level, 'B', 'I')
            RoomFurniture.WINDOW -> window(g, level)
            RoomFurniture.BATHTUB -> bathtub(g, level)
            RoomFurniture.SINK -> sink(g, level)
            RoomFurniture.TOWELS -> towels(g, level)
            RoomFurniture.TILES -> tiles(g, level)
            RoomFurniture.BATH_MAT -> { g.hline(0, 0, g.w, 'L'); if (level >= 1) for (x in 1 until g.w step 3) g.px(x, 0, 'W') }
            RoomFurniture.STOVE -> stove(g, level)
            RoomFurniture.FRIDGE -> fridge(g, level, open)
            RoomFurniture.TABLE -> table(g, level)
            RoomFurniture.SHELF -> shelf(g, level)
            RoomFurniture.DECKCHAIR -> deckchair(g, level)
            RoomFurniture.SIDE_TABLE -> sideTable(g, level)
            RoomFurniture.PALM -> palm(g, level)
            RoomFurniture.RAILING -> railing(g, level)
        }
        return g
    }

    // ------------------------------------------------------------------ living room

    private fun sofa(g: Grid, level: Int) {
        // legs, backrest, seat, arms (back to front)
        g.fill(3, 0, 2, 2, 'D'); g.fill(43, 0, 2, 2, 'D')
        g.box(4, 9, 40, 9, 'C')
        g.box(0, 2, 48, 9, 'C')
        g.hline(1, 3, 46, 'S')
        g.box(0, 2, 6, 12, 'C'); g.box(42, 2, 6, 12, 'C')
        g.vline(24, 4, 6, 'S')
        if (level >= 1) {
            g.box(8, 10, 8, 6, 'Y'); g.box(32, 10, 8, 6, 'B')
            g.px(11, 12, 'O'); g.px(35, 12, 'I')
        }
        if (level >= 2) {
            g.fill(43, 5, 4, 8, 'L')
            for (y in 6..12 step 2) g.hline(43, y, 4, 'W')
            for (x in 9..39 step 6) g.px(x, 7, 'W')
        }
    }

    private fun floorLamp(g: Grid, level: Int) {
        g.fill(2, 0, 5, 1, '#')
        g.vline(4, 1, 20, 'G')
        g.box(0, 20, 9, 8, if (level >= 1) 'O' else 'W')
        g.hline(1, 21, 7, 'Y')
        if (level >= 2) { g.px(2, 19, 'Y'); g.px(6, 19, 'Y'); g.hline(1, 26, 7, 'R') }
    }

    private fun plant(g: Grid, level: Int) {
        g.box(2, 0, 6, 5, 'O')
        g.hline(2, 4, 6, '#')
        g.fill(4, 5, 2, 3, 'L')
        g.fill(1, 7, 3, 3, 'L'); g.fill(6, 7, 3, 3, 'L'); g.fill(3, 9, 4, 3, 'L')
        g.px(4, 12, 'L')
        if (level >= 1) { g.fill(0, 8, 1, 2, 'L'); g.fill(9, 8, 1, 2, 'L'); g.px(5, 12, 'L') }
        if (level >= 2) { g.px(4, 11, 'R'); g.px(2, 9, 'C'); g.px(7, 9, 'Y') }
    }

    /** The jar stands on the side table: its left edge and floor in the piece's coordinates. */
    private const val JAR_X = 1
    private const val JAR_Y = 12

    /** Interior cells of the jar (x, y from the floor) – filled with finds by the overlay. */
    private val JAR_INTERIOR: List<Pair<Int, Int>> =
        (1..6).flatMap { y -> (2..5).map { x -> (x + JAR_X) to (y + JAR_Y) } }

    /** Small side table next to the couch with the treasure jar on top. */
    private fun jar(g: Grid, level: Int) {
        // table: two legs, a lower shelf, the top board at 10–11
        g.vline(1, 0, 10, 'D'); g.vline(8, 0, 10, 'D')
        g.hline(1, 3, 8, 'D')
        g.box(0, 10, 10, 2, 'D')
        if (level >= 1) { g.hline(0, 11, 10, 'O'); g.fill(3, 4, 2, 2, 'B'); g.px(5, 4, 'R') }
        // jar
        val x0 = JAR_X; val y0 = JAR_Y
        g.fill(x0 + 1, y0, 6, 8, '#')
        g.fill(x0, y0 + 1, 8, 6, '#')
        JAR_INTERIOR.forEach { (x, y) -> g.px(x, y, 'I') }
        g.px(x0 + 1, y0 + 2, 'I'); g.px(x0 + 6, y0 + 2, 'I'); g.px(x0 + 1, y0 + 5, 'I'); g.px(x0 + 6, y0 + 5, 'I')
        g.px(x0 + 2, y0 + 5, 'W'); g.px(x0 + 2, y0 + 4, 'W')
        g.box(x0 + 2, y0 + 7, 4, 3, if (level >= 1) 'R' else 'D')
        if (level >= 2) { g.px(x0 + 1, y0 + 8, 'Y'); g.px(x0 + 6, y0 + 8, 'Y'); g.px(x0 + 4, y0 + 9, 'Y') }
    }

    private fun rug(g: Grid, level: Int, main: Char, accent: Char) {
        g.hline(0, 0, g.w, main); g.hline(1, 1, g.w - 2, main)
        if (level >= 1) for (x in 2 until g.w - 2 step 4) g.px(x, 1, accent)
        if (level >= 2) { g.px(0, 1, accent); g.px(g.w - 1, 1, accent); for (x in 4 until g.w - 4 step 4) g.px(x, 0, accent) }
    }

    private fun picture(g: Grid, level: Int) {
        g.box(0, 0, g.w, g.h, 'I')
        if (level >= 1) { g.fill(0, 0, g.w, 1, 'D'); g.fill(0, g.h - 1, g.w, 1, 'D'); g.fill(0, 0, 1, g.h, 'D'); g.fill(g.w - 1, 0, 1, g.h, 'D') }
        // little hills and a sun
        g.fill(1, 1, 10, 2, 'L'); g.fill(3, 3, 4, 1, 'L'); g.px(8, 4, 'Y')
        if (level >= 2) { g.px(8, 5, 'Y'); g.px(9, 4, 'Y'); g.px(4, 2, 'R') }
    }

    // ------------------------------------------------------------------ bedroom

    private fun bed(g: Grid, level: Int) {
        g.fill(1, 0, 2, 2, 'D'); g.fill(45, 0, 2, 2, 'D')
        g.box(0, 0, 4, 16, 'D')          // headboard (left, next to the nightstand)
        g.box(44, 0, 4, 9, 'D')          // footboard
        g.box(3, 2, 42, 5, 'D')          // frame
        g.box(4, 6, 40, 4, 'W')          // mattress, top at 10
        g.fill(5, 7, 38, 2, 'W')
        g.box(5, 9, 9, 4, 'W')           // pillow
        g.box(16, 6, 28, 4, 'B')         // blanket
        if (level >= 1) { for (x in 18..42 step 4) g.px(x, 7, 'I'); g.px(2, 13, 'Y') }
        if (level >= 2) { g.box(36, 9, 5, 4, 'C'); g.px(37, 11, '#'); g.px(39, 11, '#') }
    }

    private fun nightLamp(g: Grid, level: Int) {
        g.box(0, 0, 9, 10, 'D')
        g.hline(1, 5, 7, '#'); g.px(4, 3, 'Y'); g.px(4, 7, 'Y')
        g.fill(3, 10, 3, 1, '#'); g.vline(4, 11, 3, 'G')
        g.box(1, 14, 7, 5, if (level >= 2) 'C' else 'W')
        g.hline(2, 15, 5, 'Y')
        if (level >= 1) { g.fill(6, 10, 2, 1, 'R'); g.fill(6, 11, 2, 1, 'B') }
    }

    private fun wardrobe(g: Grid, level: Int) {
        g.fill(1, 0, 2, 1, 'D'); g.fill(12, 0, 2, 1, 'D')
        g.box(0, 1, 15, 26, 'D')
        g.vline(7, 2, 24, '#')
        g.px(5, 13, if (level >= 1) 'Y' else '#'); g.px(9, 13, if (level >= 1) 'Y' else '#')
        g.hline(1, 6, 13, 'S')
        if (level >= 2) { g.box(4, 22, 7, 5, 'O'); g.px(7, 24, 'W') }
    }

    private fun window(g: Grid, level: Int) {
        g.box(0, 0, g.w, g.h, 'I')
        g.vline(g.w / 2, 1, g.h - 2, '#'); g.hline(1, g.h / 2, g.w - 2, '#')
        g.px(10, 7, 'W'); g.px(11, 8, 'W')   // moon
        if (level >= 1) { g.fill(0, 1, 2, g.h - 1, 'C'); g.fill(g.w - 2, 1, 2, g.h - 1, 'C') }
        if (level >= 2) { g.px(3, 7, 'Y'); g.px(5, 3, 'Y'); g.px(9, 2, 'Y') }
    }

    // ------------------------------------------------------------------ bath

    private fun bathtub(g: Grid, level: Int) {
        g.fill(3, 0, 3, 2, if (level >= 1) 'Y' else 'G'); g.fill(40, 0, 3, 2, if (level >= 1) 'Y' else 'G')
        g.box(0, 2, 46, 10, 'W')         // rim at 12
        g.hline(1, 3, 44, 'S')
        g.hline(2, 10, 42, 'I')          // water
        g.fill(42, 12, 2, 2, 'G'); g.px(41, 13, 'G')  // faucet
        if (level >= 2) { g.fill(30, 11, 3, 2, 'Y'); g.px(29, 12, 'O'); g.px(32, 12, '#') }
    }

    /** Vanity: a solid cabinet with the basin as its top (15), mirror right above the tap on the tiled wall. */
    private fun sink(g: Grid, level: Int) {
        g.box(1, 0, 12, 13, 'W')         // cabinet
        g.vline(7, 1, 10, 'S')           // two doors
        g.px(5, 7, 'G'); g.px(9, 7, 'G') // knobs
        g.box(0, 12, 14, 3, 'W')         // counter + basin, top at 15
        g.hline(3, 13, 8, 'I')
        g.fill(6, 15, 2, 2, 'G')         // tap
        g.box(2, 17, 10, 7, 'I')         // mirror, right above the tap
        g.px(4, 20, 'W'); g.px(5, 21, 'W')
        if (level >= 1) { g.fill(11, 15, 2, 2, 'C'); g.px(1, 15, 'L'); g.px(5, 7, 'Y'); g.px(9, 7, 'Y') }
        if (level >= 2) { g.hline(2, 23, 10, 'Y'); g.hline(2, 17, 10, 'Y') }
    }

    /** Low open shelf with two stacks of folded towels (no stand: nothing that looks like a drip stand). */
    private fun towels(g: Grid, level: Int) {
        g.fill(0, 0, 10, 13, 'D')        // wooden frame
        g.fill(1, 1, 8, 11, 'S')
        g.fill(1, 1, 8, 4, 'I'); g.hline(1, 3, 8, 'W')   // lower stack
        g.hline(1, 5, 8, 'D')                            // middle board
        g.fill(1, 6, 8, 4, 'C'); g.hline(1, 8, 8, 'W')   // upper stack
        if (level >= 1) g.fill(2, 10, 6, 2, 'Y')         // little basket on top
        if (level >= 2) { g.px(3, 12, 'L'); g.px(6, 12, 'L') }
    }

    /** Tiled wall: a calm grid of tiles (drawn faded behind the furniture), no dotted lines. */
    private fun tiles(g: Grid, level: Int) {
        g.fill(0, 0, g.w, g.h, 'I')
        for (y in 0 until g.h step 4) g.hline(0, y, g.w, 'S')
        for (x in 0 until g.w step 5) g.vline(x, 0, g.h, 'S')
        g.hline(0, g.h - 1, g.w, 'S')
        if (level >= 1) g.hline(0, g.h - 2, g.w, 'W')
        if (level >= 2) for (x in 2 until g.w step 10) g.px(x, 6, 'B')
    }

    // ------------------------------------------------------------------ kitchen

    private fun stove(g: Grid, level: Int) {
        g.box(0, 0, 24, 22, 'W')         // body, top at 22
        g.box(2, 3, 20, 11, 'G')         // oven door
        g.fill(4, 6, 16, 5, '#'); g.fill(5, 7, 14, 3, 'O')
        g.hline(4, 12, 16, 'W')          // handle
        for (x in listOf(4, 9, 14, 19)) g.px(x, 18, '#')  // knobs
        g.hline(1, 21, 22, 'G')
        g.fill(3, 22, 7, 1, '#'); g.fill(14, 22, 7, 1, '#') // burners
        g.box(21, 22, 3, 3, 'G')         // back panel
        if (level >= 1) { g.box(13, 22, 9, 3, 'R'); g.hline(12, 24, 2, '#') }  // pot
        if (level >= 2) { for (x in listOf(4, 9, 14, 19)) g.px(x, 18, 'Y'); g.box(2, 22, 6, 3, 'B') }
    }

    private fun fridge(g: Grid, level: Int, open: Boolean) {
        g.box(0, 0, 16, 29, 'W')
        g.hline(1, 18, 14, '#')          // freezer line
        g.vline(13, 20, 6, 'G'); g.vline(13, 8, 8, 'G')
        if (level >= 1) { g.px(4, 24, 'R'); g.px(7, 23, 'Y'); g.px(5, 12, 'B') }
        if (level >= 2) { g.box(3, 7, 7, 6, 'I'); g.px(5, 9, 'L'); g.px(7, 10, 'Y') }
        if (open) {
            g.fill(1, 1, 14, 17, 'I')     // lit inside
            g.hline(1, 6, 14, 'G'); g.hline(1, 12, 14, 'G')
            g.box(2, 7, 4, 4, 'R'); g.box(8, 7, 3, 5, 'L'); g.box(3, 13, 5, 3, 'Y'); g.box(10, 13, 3, 4, 'W')
        }
    }

    private fun table(g: Grid, level: Int) {
        g.fill(1, 0, 1, 11, 'D'); g.fill(14, 0, 1, 11, 'D')   // table legs
        g.box(0, 10, 16, 3, 'D')                             // table top at 12 (+rim)
        g.fill(18, 0, 1, 6, 'D'); g.fill(21, 0, 1, 6, 'D')   // stool
        g.box(17, 6, 5, 2, 'D')
        if (level >= 1) { g.fill(1, 9, 14, 2, 'R'); for (x in 2..14 step 3) g.px(x, 9, 'W') }
        if (level >= 2) { g.fill(7, 12, 2, 1, 'B'); g.px(7, 12, 'C'); g.px(8, 12, 'Y') }
    }

    private fun shelf(g: Grid, level: Int) {
        g.hline(0, 0, g.w, 'D'); g.px(1, 1, 'D'); g.px(g.w - 2, 1, 'D')
        g.box(2, 1, 3, 4, 'O'); g.box(6, 1, 3, 3, 'L')
        if (level >= 1) g.box(10, 1, 3, 4, 'R')
        if (level >= 2) { g.px(3, 4, 'Y'); g.px(7, 3, 'W') }
    }

    // ------------------------------------------------------------------ balcony

    private fun deckchair(g: Grid, level: Int) {
        // wooden legs, a fabric seat (top at 7) and a backrest rising on the left
        g.vline(5, 0, 4, 'D'); g.vline(36, 0, 4, 'D')
        g.box(3, 3, 36, 4, 'B')
        for (i in 0 until 8) {
            g.px(1 + i, 6 + i, '#'); g.fill(2 + i, 6 + i, 3, 1, 'B'); g.px(5 + i, 6 + i, '#')
        }
        g.hline(9, 13, 4, '#')
        if (level >= 1) for (x in 5..37 step 4) g.px(x, 5, 'W')
        if (level >= 2) { g.box(3, 9, 5, 4, 'Y'); g.px(5, 11, 'O') }
    }

    /** Solid little side table (top at 10) with a drink, so it reads in front of the railing. */
    private fun sideTable(g: Grid, level: Int) {
        g.fill(3, 0, 3, 8, 'D')
        g.fill(1, 0, 7, 1, 'D')
        g.box(0, 8, 9, 2, 'O')           // top at 10
        g.hline(0, 8, 9, 'D')
        g.box(3, 10, 3, 1, 'C')
        if (level >= 1) g.vline(5, 10, 1, 'L')
        if (level >= 2) { g.px(2, 10, 'Y'); g.px(7, 10, 'R') }
    }

    private fun palm(g: Grid, level: Int) {
        g.box(3, 0, 8, 7, 'O')
        g.hline(3, 6, 8, '#')
        g.vline(6, 7, 15, 'D'); g.vline(7, 9, 13, 'D')
        for (y in 9 until 22 step 3) g.px(7, y, '#')
        // fronds
        g.fill(1, 22, 12, 2, 'L'); g.fill(0, 21, 3, 1, 'L'); g.fill(11, 21, 3, 1, 'L')
        g.fill(3, 24, 8, 2, 'L'); g.fill(5, 26, 4, 2, 'L'); g.px(6, 28, 'L')
        g.px(0, 20, 'L'); g.px(13, 20, 'L')
        if (level >= 1) { g.fill(2, 26, 2, 1, 'L'); g.fill(10, 26, 2, 1, 'L'); g.px(1, 19, 'L'); g.px(12, 19, 'L') }
        if (level >= 2) { g.fill(5, 20, 2, 2, 'D'); g.fill(8, 20, 2, 2, 'D') }
    }

    /**
     * Railing behind everything (drawn faded): handrail, base and bars every 4 px, so it repeats seamlessly when it
     * spans a wider balcony (width 76 = 19 × 4).
     */
    private fun railing(g: Grid, level: Int) {
        g.hline(0, 10, g.w, 'G')
        g.hline(0, 0, g.w, 'G')
        for (x in 0 until g.w step 4) g.vline(x, 1, 9, 'G')
        if (level >= 1) g.hline(0, 9, g.w, 'D')
        if (level >= 2) for (x in 2 until g.w step 8) g.px(x, 10, 'Y')
    }

    // ------------------------------------------------------------------ public API

    private val rowCache = HashMap<Triple<RoomFurniture, Int, Boolean>, List<String>>()
    private val pixelCache = HashMap<Triple<RoomFurniture, Int, Boolean>, List<Pixel>>()

    private fun key(piece: RoomFurniture, level: Int, open: Boolean) =
        Triple(piece, level.coerceIn(0, RoomFurniture.MAX_LEVEL), open && piece == RoomFurniture.FRIDGE)

    /** Raster of [piece] at upgrade [level] (0..2), top row first; [open] = the open fridge. */
    fun rows(piece: RoomFurniture, level: Int, open: Boolean = false): List<String> {
        val k = key(piece, level, open)
        return rowCache.getOrPut(k) { draw(k.first, k.second, k.third).rows() }
    }

    /** Opaque pixels of [piece] (cached, no allocation per frame once built). */
    fun pixels(piece: RoomFurniture, level: Int, open: Boolean = false): List<Pixel> {
        val k = key(piece, level, open)
        return pixelCache.getOrPut(k) {
            val r = rows(k.first, k.second, k.third)
            val out = ArrayList<Pixel>()
            r.forEachIndexed { y, row -> row.forEachIndexed { x, ch -> if (ch != '.') out += Pixel(x, r.size - 1 - y, ch) } }
            out
        }
    }

    /** Inside of the treasure jar (bottom first), relative to the jar: cells for the collected items. */
    val JAR_CELLS: List<Pair<Int, Int>> = JAR_INTERIOR
}
