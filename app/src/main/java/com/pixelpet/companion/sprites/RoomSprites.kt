package com.pixelpet.companion.sprites

import com.pixelpet.companion.engine.RoomFurniture

/**
 * Point 7 "Räume": furniture pixel art (chars of [RoomPalette], '.' = transparent), built from simple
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

        /** Rectangle edged with the darker shade of [ch] (no black outline: that is reserved for the pet). */
        fun box(x: Int, y: Int, bw: Int, bh: Int, ch: Char) {
            fill(x, y, bw, bh, RoomPalette.shadeOf(ch))
            if (bw > 2 && bh > 2) fill(x + 1, y + 1, bw - 2, bh - 2, ch)
        }

        /** Rectangle in [ch] with only a darker bottom row (soft volume, calmer than a full edge). */
        fun slab(x: Int, y: Int, bw: Int, bh: Int, ch: Char) {
            fill(x, y, bw, bh, ch)
            hline(x, y, bw, RoomPalette.shadeOf(ch))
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
            RoomFurniture.TV_LOWBOARD -> tvLowboard(g, level, open)
            RoomFurniture.JAR -> jar(g, level)
            RoomFurniture.LIVING_RUG -> rug(g, level, 'O')
            RoomFurniture.PICTURE -> picture(g, level)
            RoomFurniture.CHRISTMAS_TREE -> christmasTree(g)
            RoomFurniture.BED -> bed(g, level)
            RoomFurniture.NIGHT_LAMP -> nightLamp(g, level)
            RoomFurniture.WARDROBE -> wardrobe(g, level)
            RoomFurniture.BED_RUG -> rug(g, level, 'B')
            RoomFurniture.WINDOW -> window(g, level)
            RoomFurniture.BATHTUB -> bathtub(g, level)
            RoomFurniture.SINK -> sink(g, level)
            RoomFurniture.TOWELS -> towels(g, level)
            RoomFurniture.TILES -> tiles(g, level)
            RoomFurniture.BATH_MAT -> { g.hline(0, 0, g.w, 'L'); if (level >= 1) { g.px(0, 0, 'l'); g.px(g.w - 1, 0, 'l') } }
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

    /** Couch: backrest, seat (top at 11), two arms; plain fabric, the seat line is the only detail. */
    private fun sofa(g: Grid, level: Int) {
        g.fill(3, 0, 2, 2, 'd'); g.fill(43, 0, 2, 2, 'd')
        g.box(4, 9, 40, 9, 'C')          // backrest
        g.box(0, 2, 48, 9, 'C')          // seat, top at 11
        g.hline(6, 10, 36, 'c')          // seam where the pet sits
        g.box(0, 2, 6, 12, 'C'); g.box(42, 2, 6, 12, 'C')
        if (level >= 1) { g.box(7, 11, 7, 5, 'O'); g.box(34, 11, 7, 5, 'B') }   // two cushions
        if (level >= 2) g.fill(42, 6, 5, 7, 'L')   // folded blanket over the right arm
    }

    private fun floorLamp(g: Grid, level: Int) {
        g.fill(2, 0, 5, 1, 'g')
        g.vline(4, 1, 20, 'g')
        g.box(0, 20, 9, 8, if (level >= 1) 'Y' else 'W')
        if (level >= 2) g.hline(1, 21, 7, 'O')
    }

    /** Low TV board with a flat screen on a little stand (top at 19); [on] = screen glows (pet is watching). */
    private fun tvLowboard(g: Grid, level: Int, on: Boolean) {
        g.px(1, 0, 'd'); g.px(11, 0, 'd')
        g.box(0, 1, 13, 6, 'D')          // board, top at 7
        g.vline(6, 2, 4, 'd')            // two doors
        g.fill(5, 7, 3, 1, 'g')          // stand
        g.box(0, 8, 13, 11, 'G')         // screen frame
        g.fill(1, 9, 11, 9, if (on) 'I' else 'T')
        if (on) { g.fill(1, 9, 11, 2, 'i'); g.fill(2, 14, 4, 3, 'W') }
        if (level >= 1) { g.px(4, 4, 'Y'); g.px(8, 4, 'Y') }
        if (level >= 2) { g.fill(9, 7, 3, 1, 'L'); g.px(10, 8, 'L') }
    }

    /** The jar stands on the side table: its left edge and floor in the piece's coordinates. */
    private const val JAR_X = 1
    private const val JAR_Y = 12

    /** Interior cells of the jar (x, y from the floor) – filled with finds by the overlay. */
    private val JAR_INTERIOR: List<Pair<Int, Int>> =
        (1..6).flatMap { y -> (2..5).map { x -> (x + JAR_X) to (y + JAR_Y) } }

    /** Small side table next to the couch with the treasure jar on top. */
    private fun jar(g: Grid, level: Int) {
        g.vline(1, 0, 10, 'd'); g.vline(8, 0, 10, 'd')
        g.hline(1, 3, 8, 'd')
        g.slab(0, 10, 10, 2, 'D')
        if (level >= 1) g.fill(3, 4, 3, 2, 'B')
        // jar: glass edge in the dark glass shade, interior pale
        val x0 = JAR_X; val y0 = JAR_Y
        g.fill(x0 + 1, y0, 6, 8, 'i')
        g.fill(x0, y0 + 1, 8, 6, 'i')
        JAR_INTERIOR.forEach { (x, y) -> g.px(x, y, 'I') }
        g.px(x0 + 1, y0 + 2, 'I'); g.px(x0 + 6, y0 + 2, 'I'); g.px(x0 + 1, y0 + 5, 'I'); g.px(x0 + 6, y0 + 5, 'I')
        g.px(x0 + 2, y0 + 5, 'W')
        g.box(x0 + 2, y0 + 7, 4, 3, if (level >= 1) 'R' else 'D')
        if (level >= 2) g.hline(x0 + 2, y0 + 8, 4, 'Y')
    }

    /** Plain rug in one colour; upgrades only add tassels at the ends (no dotted patterns). */
    private fun rug(g: Grid, level: Int, main: Char) {
        g.hline(1, 0, g.w - 2, RoomPalette.shadeOf(main)); g.hline(1, 1, g.w - 2, main)
        if (level >= 1) { g.px(0, 0, 'W'); g.px(g.w - 1, 0, 'W') }
        if (level >= 2) { g.px(0, 1, 'W'); g.px(g.w - 1, 1, 'W') }
    }

    private fun picture(g: Grid, level: Int) {
        g.box(0, 0, g.w, g.h, if (level >= 1) 'D' else 'w')
        g.fill(1, 1, g.w - 2, g.h - 2, 'I')
        g.fill(1, 1, 10, 2, 'L'); g.fill(3, 3, 4, 1, 'L'); g.px(8, 4, 'Y')
        if (level >= 2) g.px(9, 4, 'Y')
    }

    /** Three tiers of branches in a pot, star on top. */
    private fun christmasTree(g: Grid) {
        g.box(4, 0, 5, 3, 'R')
        g.px(6, 3, 'd')
        TREE_HALF_WIDTHS.forEachIndexed { i, half -> g.hline(6 - half, 4 + i, 2 * half + 1, 'L') }
        TREE_STAR.forEach { (x, y) -> g.px(x, y, 'Y') }
    }

    private val TREE_HALF_WIDTHS = intArrayOf(6, 6, 5, 5, 4, 4, 3, 5, 5, 4, 4, 3, 2, 4, 3, 3, 2, 1, 1)

    /** Star cells (x, y from the floor); drawn yellow by the overlay. */
    val TREE_STAR: List<Pair<Int, Int>> = listOf(6 to 23, 5 to 24, 6 to 24, 7 to 24, 6 to 25)

    /** Fairy lights on the tree; the overlay lights up every other one in turns. */
    val TREE_LIGHTS: List<Pixel> = listOf(
        Pixel(3, 5, 'R'), Pixel(9, 6, 'I'), Pixel(6, 8, 'Y'), Pixel(4, 12, 'I'), Pixel(8, 13, 'R'),
        Pixel(6, 15, 'Y'), Pixel(4, 17, 'R'), Pixel(7, 19, 'I'), Pixel(6, 21, 'Y'),
    )

    // ------------------------------------------------------------------ bedroom

    private fun bed(g: Grid, level: Int) {
        g.fill(1, 0, 2, 2, 'd'); g.fill(45, 0, 2, 2, 'd')
        g.box(0, 0, 4, 16, 'D')          // headboard (left, next to the nightstand)
        g.box(44, 0, 4, 9, 'D')          // footboard
        g.slab(3, 2, 42, 5, 'D')         // frame
        g.slab(4, 6, 40, 4, 'W')         // mattress, top at 10
        g.box(5, 9, 9, 4, 'W')           // pillow
        g.slab(16, 6, 28, 4, 'B')        // blanket
        g.hline(16, 9, 28, 'b')
        if (level >= 1) g.fill(16, 6, 3, 4, 'S')   // folded-back edge of the blanket
        if (level >= 2) { g.box(36, 9, 5, 4, 'C'); g.px(37, 11, '#'); g.px(39, 11, '#') }  // little plush
    }

    private fun nightLamp(g: Grid, level: Int) {
        g.box(0, 0, 9, 10, 'D')
        g.hline(1, 5, 7, 'd'); g.px(4, 3, 'y'); g.px(4, 7, 'y')
        g.fill(3, 10, 3, 1, 'g'); g.vline(4, 11, 3, 'g')
        g.box(1, 14, 7, 5, if (level >= 2) 'C' else 'W')
        if (level >= 1) g.fill(6, 10, 2, 1, 'R')
    }

    private fun wardrobe(g: Grid, level: Int) {
        g.fill(1, 0, 2, 1, 'd'); g.fill(12, 0, 2, 1, 'd')
        g.box(0, 1, 15, 26, 'D')
        g.vline(7, 2, 24, 'd')
        g.px(5, 13, if (level >= 1) 'Y' else 'd'); g.px(9, 13, if (level >= 1) 'Y' else 'd')
        if (level >= 2) g.box(4, 22, 7, 4, 'O')
    }

    private fun window(g: Grid, level: Int) {
        g.box(0, 0, g.w, g.h, 'I')
        g.vline(g.w / 2, 1, g.h - 2, 'w'); g.hline(1, g.h / 2, g.w - 2, 'w')
        g.px(10, 7, 'W')                 // moon
        if (level >= 1) { g.fill(0, 1, 2, g.h - 1, 'C'); g.fill(g.w - 2, 1, 2, g.h - 1, 'C') }
        if (level >= 2) g.px(4, 7, 'Y')
    }

    // ------------------------------------------------------------------ bath

    private fun bathtub(g: Grid, level: Int) {
        g.fill(3, 0, 3, 2, if (level >= 1) 'Y' else 'g'); g.fill(40, 0, 3, 2, if (level >= 1) 'Y' else 'g')
        g.box(0, 2, 46, 10, 'W')         // rim at 12
        g.hline(2, 10, 42, 'I')          // water
        g.fill(42, 12, 2, 2, 'g'); g.px(41, 13, 'g')  // faucet
        if (level >= 2) { g.fill(30, 11, 3, 2, 'Y'); g.px(29, 12, 'y') }   // rubber duck
    }

    /** Vanity: a solid cabinet with the basin as its top (15), mirror right above the tap on the tiled wall. */
    private fun sink(g: Grid, level: Int) {
        g.box(1, 0, 12, 13, 'W')         // cabinet
        g.vline(7, 1, 10, 'w')           // two doors
        g.px(5, 7, 'g'); g.px(9, 7, 'g') // knobs
        g.box(0, 12, 14, 3, 'W')         // counter + basin, top at 15
        g.hline(3, 13, 8, 'I')
        g.fill(6, 15, 2, 2, 'g')         // tap
        g.box(2, 17, 10, 7, 'I')         // mirror, right above the tap
        g.px(4, 20, 'W')
        if (level >= 1) { g.fill(11, 15, 2, 2, 'C'); g.px(1, 15, 'L') }
        if (level >= 2) { g.hline(2, 23, 10, 'y'); g.hline(2, 17, 10, 'y') }
    }

    /** Low open shelf with two stacks of folded towels. */
    private fun towels(g: Grid, level: Int) {
        g.fill(0, 0, 10, 13, 'd')
        g.fill(1, 1, 8, 11, 's')
        g.slab(1, 1, 8, 4, 'B')                          // lower stack
        g.hline(1, 5, 8, 'd')                            // middle board
        g.slab(1, 6, 8, 4, 'C')                          // upper stack
        if (level >= 1) g.fill(2, 10, 6, 2, 'Y')         // little basket on top
        if (level >= 2) g.px(4, 12, 'L')
    }

    /** Tiled wall: large calm tiles (drawn faded behind the furniture). */
    private fun tiles(g: Grid, level: Int) {
        g.fill(0, 0, g.w, g.h, 'I')
        for (y in 0 until g.h step 6) g.hline(0, y, g.w, 'i')
        for (x in 0 until g.w step 8) g.vline(x, 0, g.h, 'i')
        if (level >= 1) g.hline(0, g.h - 1, g.w, 'W')
        if (level >= 2) g.hline(0, g.h - 2, g.w, 'B')
    }

    // ------------------------------------------------------------------ kitchen

    private fun stove(g: Grid, level: Int) {
        g.box(0, 0, 24, 22, 'W')         // body, top at 22
        g.box(2, 3, 20, 11, 'G')         // oven door
        g.fill(4, 6, 16, 5, 'g'); g.fill(5, 7, 14, 3, 'o')
        g.hline(4, 12, 16, 'W')          // handle
        for (x in listOf(4, 9, 14, 19)) g.px(x, 18, '#')  // knobs
        g.fill(3, 22, 7, 1, 'g'); g.fill(14, 22, 7, 1, 'g') // burners
        g.box(21, 22, 3, 3, 'G')         // back panel
        if (level >= 1) { g.box(13, 22, 9, 3, 'R'); g.hline(12, 24, 2, 'r') }  // pot
        if (level >= 2) g.box(2, 22, 6, 3, 'B')
    }

    private fun fridge(g: Grid, level: Int, open: Boolean) {
        g.box(0, 0, 16, 29, 'W')
        g.hline(1, 18, 14, 'w')          // freezer line
        g.vline(13, 20, 6, 'g'); g.vline(13, 8, 8, 'g')
        if (level >= 1) { g.px(4, 24, 'R'); g.px(7, 23, 'Y') }
        if (level >= 2) g.box(3, 7, 7, 6, 'I')
        if (open) {
            g.fill(1, 1, 14, 17, 'I')     // lit inside
            g.hline(1, 6, 14, 'i'); g.hline(1, 12, 14, 'i')
            g.box(2, 7, 4, 4, 'R'); g.box(8, 7, 3, 5, 'L'); g.box(3, 13, 5, 3, 'Y'); g.box(10, 13, 3, 4, 'W')
        }
    }

    /** Table (top at 12) with a stool on the right (seat at 8) where the pet sits to eat. */
    private fun table(g: Grid, level: Int) {
        g.fill(1, 0, 1, 11, 'd'); g.fill(14, 0, 1, 11, 'd')   // table legs
        g.slab(0, 10, 16, 3, 'D')                            // table top at 13 (+rim)
        g.fill(18, 0, 1, 6, 'd'); g.fill(21, 0, 1, 6, 'd')   // stool
        g.slab(17, 6, 5, 2, 'D')
        if (level >= 1) g.fill(1, 9, 14, 2, 'R')             // table cloth
        if (level >= 2) g.fill(7, 12, 2, 1, 'B')                // a cup
        if (level >= 2) g.hline(17, 7, 5, 'O')               // stool cushion
    }

    private fun shelf(g: Grid, level: Int) {
        g.hline(0, 0, g.w, 'D'); g.px(1, 1, 'd'); g.px(g.w - 2, 1, 'd')
        g.box(2, 1, 3, 4, 'O'); g.box(6, 1, 3, 3, 'L')
        if (level >= 1) g.box(10, 1, 3, 4, 'R')
        if (level >= 2) g.px(7, 4, 'W')
    }

    // ------------------------------------------------------------------ balcony

    private fun deckchair(g: Grid, level: Int) {
        // wooden legs, a fabric seat (top at 7) and a backrest rising on the left
        g.vline(5, 0, 4, 'd'); g.vline(36, 0, 4, 'd')
        g.box(3, 3, 36, 4, 'B')
        for (i in 0 until 8) {
            g.px(1 + i, 6 + i, 'b'); g.fill(2 + i, 6 + i, 3, 1, 'B'); g.px(5 + i, 6 + i, 'b')
        }
        g.hline(9, 13, 4, 'b')
        if (level >= 1) g.hline(4, 5, 34, 'W')                // one calm stripe
        if (level >= 2) g.box(3, 9, 5, 4, 'Y')                // cushion at the head end
    }

    /** Solid little side table (top at 10) with a drink, so it reads in front of the railing. */
    private fun sideTable(g: Grid, level: Int) {
        g.fill(3, 0, 3, 8, 'd')
        g.fill(1, 0, 7, 1, 'd')
        g.slab(0, 8, 9, 2, 'O')          // top at 10
        g.box(3, 10, 3, 1, 'C')
        if (level >= 1) g.vline(5, 10, 1, 'L')
        if (level >= 2) g.px(2, 10, 'Y')
    }

    private fun palm(g: Grid, level: Int) {
        g.box(3, 0, 8, 7, 'O')
        g.vline(6, 7, 15, 'D'); g.vline(7, 9, 13, 'd')
        // fronds
        g.fill(1, 22, 12, 2, 'L'); g.fill(0, 21, 3, 1, 'l'); g.fill(11, 21, 3, 1, 'l')
        g.fill(3, 24, 8, 2, 'L'); g.fill(5, 26, 4, 2, 'L'); g.px(6, 28, 'L')
        g.px(0, 20, 'l'); g.px(13, 20, 'l')
        if (level >= 1) { g.fill(2, 26, 2, 1, 'L'); g.fill(10, 26, 2, 1, 'L') }
        if (level >= 2) { g.fill(5, 20, 2, 2, 'D'); g.fill(8, 20, 2, 2, 'D') }
    }

    /**
     * Railing behind everything (drawn faded): handrail, base and bars every 4 px, so it repeats seamlessly when it
     * spans a wider balcony (width 76 = 19 × 4).
     */
    private fun railing(g: Grid, level: Int) {
        g.hline(0, 10, g.w, 'G')
        g.hline(0, 0, g.w, 'G')
        for (x in 0 until g.w step 4) g.vline(x, 1, 9, 'g')
        if (level >= 1) g.hline(0, 9, g.w, 'D')
        if (level >= 2) g.hline(0, 10, g.w, 'D')
    }

    // ------------------------------------------------------------------ public API

    private val rowCache = HashMap<Triple<RoomFurniture, Int, Boolean>, List<String>>()
    private val pixelCache = HashMap<Triple<RoomFurniture, Int, Boolean>, List<Pixel>>()

    private fun key(piece: RoomFurniture, level: Int, open: Boolean) =
        Triple(piece, level.coerceIn(0, RoomFurniture.MAX_LEVEL), open && (piece == RoomFurniture.FRIDGE || piece == RoomFurniture.TV_LOWBOARD))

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
