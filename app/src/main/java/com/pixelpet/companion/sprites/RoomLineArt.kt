package com.pixelpet.companion.sprites

import com.pixelpet.companion.engine.RoomFurniture

/**
 * Dec. 2026 „Stil E“ (Strichzeichnung mit Akzenten): furniture is drawn as calm 1-px outlines in a muted cream,
 * filled with a near-black body so it reads on any status bar and hides the pet's clipped part. Only a few small
 * parts keep a colour ([ACCENTS]: lamp shade, picture, plants, the blue blanket, glass …), muted towards the dark
 * fill so the pet stays the one bright thing. Built from the shape rasters in [RoomSprites]; cached per piece.
 */
object RoomLineArt {

    /** One opaque pixel with its final colour (dy counts upwards from the floor, like [RoomSprites.Pixel]). */
    data class Px(val dx: Int, val dyFromFloor: Int, val color: Int)

    const val LINE: Int = 0xFF968E82.toInt()        // outer outline
    const val INNER: Int = 0xFF5C5650.toInt()       // inner lines (doors, seams, shelves)
    const val FILL: Int = 0xFF161514.toInt()        // body of every piece
    private const val DARK: Int = 0xFF121214.toInt() // what accents are muted towards
    private const val MUTE = 0.35f
    private const val MUTE_SHADE = 0.55f

    /** Colour letters (upper case, see [RoomPalette]) that stay coloured, per piece. */
    private val ACCENTS: Map<RoomFurniture, String> = mapOf(
        RoomFurniture.FLOOR_LAMP to "Y",
        RoomFurniture.PICTURE to "LYI",
        RoomFurniture.JAR to "I",
        RoomFurniture.CHRISTMAS_TREE to "LR",
        RoomFurniture.SOFA to "L",
        RoomFurniture.BED to "B",
        RoomFurniture.WINDOW to "I",
        RoomFurniture.BATHTUB to "IY",
        RoomFurniture.STOVE to "R",
        RoomFurniture.SHELF to "LRO",
        RoomFurniture.FRIDGE to "RY",
        RoomFurniture.PALM to "L",
        RoomFurniture.DECKCHAIR to "Y",
        RoomFurniture.SIDE_TABLE to "L",
    )

    /** Extra accents while a piece is open / switched on (lit fridge with food, glowing TV screen). */
    private val OPEN_ACCENTS: Map<RoomFurniture, String> = mapOf(
        RoomFurniture.FRIDGE to "IRLYW",
        RoomFurniture.TV_LOWBOARD to "IW",
    )

    private val ACCENT_BASE: Map<Char, Int> = mapOf(
        'Y' to PetPalette.HONEY_YELLOW,
        'L' to PetPalette.SAGE_GREEN,
        'R' to PetPalette.WARM_RED,
        'O' to PetPalette.WARM_ORANGE,
        'B' to PetPalette.STEEL_BLUE,
        'I' to PetPalette.ICE_BLUE,
        'C' to PetPalette.CORAL_BLUSH,
        'W' to 0xFFD8CEC1.toInt(),
    )

    /** Muted accent colour of [ch] (lower case = darker shade); null if [ch] has no accent colour. */
    fun accentColor(ch: Char): Int? {
        val base = ACCENT_BASE[ch.uppercaseChar()] ?: return null
        return mix(base, DARK, if (ch.isLowerCase()) MUTE_SHADE else MUTE)
    }

    private val cache = HashMap<Triple<RoomFurniture, Int, Boolean>, List<Px>>()

    fun pixels(piece: RoomFurniture, level: Int, open: Boolean = false): List<Px> {
        val key = Triple(piece, level.coerceIn(0, RoomFurniture.MAX_LEVEL), open)
        return cache.getOrPut(key) { build(piece, key.second, open) }
    }

    private fun build(piece: RoomFurniture, level: Int, open: Boolean): List<Px> {
        val rows = RoomSprites.rows(piece, level, open)
        val h = rows.size
        val w = rows.firstOrNull()?.length ?: 0
        fun at(x: Int, y: Int): Char = if (y in 0 until h && x in 0 until w) rows[y][x] else '.'
        val accents = (ACCENTS[piece].orEmpty() + if (open) OPEN_ACCENTS[piece].orEmpty() else "").toSet()
        val out = ArrayList<Px>()
        for (y in 0 until h) for (x in 0 until w) {
            val ch = at(x, y)
            if (ch == '.') continue
            val edge = at(x - 1, y) == '.' || at(x + 1, y) == '.' || at(x, y - 1) == '.' || at(x, y + 1) == '.'
            val color = when {
                !edge && ch.uppercaseChar() in accents -> accentColor(ch) ?: FILL
                edge -> if (piece.faded) INNER else LINE
                ch.isLowerCase() || ch == '#' -> INNER
                else -> FILL
            }
            out += Px(x, h - 1 - y, color)
        }
        return out
    }

    fun mix(a: Int, b: Int, t: Float): Int {
        fun ch(shift: Int): Int {
            val x = (a shr shift) and 0xFF
            val y = (b shr shift) and 0xFF
            return (x + (y - x) * t).toInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }
}
