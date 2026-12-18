package com.pixelpet.companion.sprites

import com.pixelpet.companion.engine.RoomFurniture

/**
 * Point 7 "Räume": furniture pixel art (same palette chars as the pet, '.' = transparent).
 * Each piece has a base raster and two upgrade patches (same size, '.' = unchanged) that make it nicer
 * over the weeks. Rows go top → bottom; the last row stands on the status-bar floor.
 */
object RoomSprites {

    /** One opaque pixel, relative to the piece's bottom-left corner (dy counts upwards from the floor). */
    data class Pixel(val dx: Int, val dyFromFloor: Int, val ch: Char)

    private class Art(val base: List<String>, val level1: List<String>, val level2: List<String>)

    private val ART: Map<RoomFurniture, Art> = mapOf(
        RoomFurniture.SOFA to Art(
            base = listOf(
                ".############.",
                "#CCCCCCCCCCCC#",
                "#CCCCCCCCCCCC#",
                "#C##########C#",
                "#CCOOOOOOOOCC#",
                "#CCCCCCCCCCCC#",
                "##############",
                ".D..........D."
            ),
            level1 = listOf(
                "..............",
                "..............",
                "...YY....YY...",
                "..............",
                "..............",
                "..............",
                "..............",
                ".............."
            ),
            level2 = listOf(
                "..............",
                "..............",
                "..............",
                "..............",
                "..LLLLLL......",
                "..LLLLLL......",
                "..............",
                ".............."
            )
        ),
        RoomFurniture.TV to Art(
            base = listOf(
                "##########",
                "#GGGGGGGG#",
                "#GBBBBBBG#",
                "#GBBBBBBG#",
                "#GBBBBBBG#",
                "#GGGGGGGG#",
                "##########",
                "....##....",
                ".DDDDDDDD.",
                ".D......D."
            ),
            level1 = listOf(
                "..........",
                "..........",
                "...YY.....",
                "..LLLLI...",
                "..........",
                "..........",
                "..........",
                "..........",
                "..........",
                ".........."
            ),
            level2 = listOf(
                "..........",
                ".......R..",
                "..........",
                "..........",
                "..........",
                "..........",
                "..........",
                "..........",
                "..OO..OO..",
                ".........."
            )
        ),
        RoomFurniture.PLANT to Art(
            base = listOf(
                "..LL..",
                ".LLLL.",
                "LL.LLL",
                ".LLLL.",
                "..LL..",
                "...L..",
                "..L...",
                "######",
                "#OOOO#",
                ".#OO#.",
                ".####."
            ),
            level1 = listOf(
                "..RR..",
                "......",
                "......",
                "......",
                "......",
                "......",
                "......",
                "......",
                "......",
                "......",
                "......"
            ),
            level2 = listOf(
                "......",
                "....Y.",
                ".Y....",
                "......",
                "......",
                "......",
                "......",
                "......",
                "..YY..",
                "......",
                "......"
            )
        ),
        RoomFurniture.JAR to Art(
            base = listOf(
                ".#####.",
                ".#DDD#.",
                "#.....#",
                "#W....#",
                "#W....#",
                "#.....#",
                "#.....#",
                "#.....#",
                ".#####."
            ),
            level1 = listOf(
                ".......",
                "..YYY..",
                ".......",
                ".......",
                ".......",
                ".......",
                ".......",
                ".......",
                "......."
            ),
            level2 = listOf(
                ".......",
                "...R...",
                ".......",
                ".......",
                ".......",
                ".......",
                ".......",
                ".......",
                "......."
            )
        ),
        RoomFurniture.BED to Art(
            base = listOf(
                "###.............",
                "#D#.............",
                "#D#WWW..........",
                "#D##############",
                "#DBBBBBBBBBBBBB#",
                "################",
                ".D............D."
            ),
            level1 = listOf(
                "................",
                "................",
                "................",
                "................",
                "....I..I..I..I..",
                "................",
                "................"
            ),
            level2 = listOf(
                "................",
                "..........YY....",
                "..........YY....",
                "................",
                "................",
                "................",
                "................"
            )
        ),
        RoomFurniture.NIGHT_LAMP to Art(
            base = listOf(
                ".###.",
                "#YYY#",
                "#YYY#",
                ".###.",
                "..#..",
                "..#..",
                "#####",
                "#DDD#",
                "#DDD#",
                "#####"
            ),
            level1 = listOf(
                ".....",
                ".O.O.",
                ".....",
                ".....",
                ".....",
                ".....",
                ".....",
                ".....",
                ".....",
                "....."
            ),
            level2 = listOf(
                ".....",
                ".....",
                ".....",
                ".....",
                ".....",
                ".....",
                ".....",
                "..R..",
                ".....",
                "....."
            )
        ),
        RoomFurniture.WARDROBE to Art(
            base = listOf(
                "#########",
                "#DDD#DDD#",
                "#DDD#DDD#",
                "#DDD#DDD#",
                "#DDD#DDD#",
                "#DDD#DDD#",
                "#DDY#YDD#",
                "#DDD#DDD#",
                "#DDD#DDD#",
                "#DDD#DDD#",
                "#DDD#DDD#",
                "#########",
                ".D.....D."
            ),
            level1 = listOf(
                ".........",
                ".OOO.OOO.",
                ".........",
                ".........",
                ".........",
                ".........",
                ".........",
                ".........",
                ".........",
                ".........",
                ".OOO.OOO.",
                ".........",
                "........."
            ),
            level2 = listOf(
                ".........",
                ".........",
                ".........",
                ".II......",
                ".II......",
                ".II......",
                ".........",
                ".II......",
                ".II......",
                ".........",
                ".........",
                ".........",
                "........."
            )
        ),
        RoomFurniture.BATHTUB to Art(
            base = listOf(
                "#.............",
                "#G............",
                "#GG...........",
                "##############",
                "#WWWWWWWWWWWW#",
                ".#WWWWWWWWWW#.",
                ".G..........G."
            ),
            level1 = listOf(
                "..............",
                "..............",
                "..........YY..",
                "..............",
                "..............",
                "..............",
                ".............."
            ),
            level2 = listOf(
                "..............",
                "..............",
                "..............",
                "..............",
                "..............",
                "..............",
                "...CCCCCCCC..."
            )
        ),
        RoomFurniture.SINK to Art(
            base = listOf(
                ".######.",
                ".#IIII#.",
                ".#IWII#.",
                ".#IIII#.",
                ".######.",
                "........",
                "...G....",
                "########",
                "#WWWWWW#",
                ".#WWWW#.",
                "..#WW#..",
                "...##...",
                "..####.."
            ),
            level1 = listOf(
                "........",
                "........",
                "........",
                "........",
                "........",
                "........",
                ".....OL.",
                "........",
                "........",
                "........",
                "........",
                "........",
                "........"
            ),
            level2 = listOf(
                ".YYYYYY.",
                "........",
                "........",
                "........",
                ".YYYYYY.",
                "........",
                "........",
                "........",
                "........",
                "........",
                "........",
                "........",
                "........"
            )
        ),
        RoomFurniture.TOWELS to Art(
            base = listOf(
                "G...G",
                "GGGGG",
                ".CCC.",
                ".CCC.",
                ".CWC.",
                ".CCC.",
                ".....",
                ".....",
                "#####",
                "#BBB#"
            ),
            level1 = listOf(
                ".....",
                ".....",
                ".....",
                ".....",
                ".....",
                ".....",
                ".....",
                ".....",
                ".....",
                "#IBI#"
            ),
            level2 = listOf(
                ".....",
                ".....",
                ".LLL.",
                ".....",
                ".....",
                ".LLL.",
                ".....",
                ".....",
                ".....",
                "....."
            )
        ),
        RoomFurniture.FRIDGE to Art(
            base = listOf(
                "########",
                "#WWWWWW#",
                "#WWWWWG#",
                "#WWWWWG#",
                "#WWWWWW#",
                "########",
                "#WWWWWW#",
                "#WWWWWG#",
                "#WWWWWG#",
                "#WWWWWG#",
                "#WWWWWW#",
                "#WWWWWW#",
                "#WWWWWW#",
                "########",
                ".G....G."
            ),
            level1 = listOf(
                "........",
                "........",
                "..R.Y...",
                "........",
                "........",
                "........",
                "........",
                "........",
                "........",
                "........",
                "........",
                "........",
                "........",
                "........",
                "........"
            ),
            level2 = listOf(
                "........",
                "........",
                "........",
                "........",
                "........",
                "........",
                "........",
                "..CC....",
                "..CC....",
                "........",
                "........",
                "........",
                "........",
                "........",
                "........"
            )
        ),
        RoomFurniture.STOVE to Art(
            base = listOf(
                "...###...",
                "..#GGG#..",
                "#########",
                "#WWWWWWW#",
                "#W#####W#",
                "#W#GGG#W#",
                "#W#####W#",
                "#WWWWWWW#",
                "#########"
            ),
            level1 = listOf(
                ".........",
                "...RRR...",
                ".........",
                ".........",
                ".........",
                ".........",
                ".........",
                ".........",
                "........."
            ),
            level2 = listOf(
                ".........",
                ".........",
                ".........",
                "..Y.Y.Y..",
                ".........",
                ".........",
                ".........",
                ".........",
                "........."
            )
        ),
        RoomFurniture.TABLE to Art(
            base = listOf(
                "..........",
                "##########",
                "#DDDDDDDD#",
                "##########",
                ".D......D.",
                ".D......D.",
                ".D......D."
            ),
            level1 = listOf(
                "...RR.....",
                "..........",
                "..........",
                "..........",
                "..........",
                "..........",
                ".........."
            ),
            level2 = listOf(
                "......L...",
                "......Y...",
                "..C.C.C.C.",
                "..........",
                "..........",
                "..........",
                ".........."
            )
        ),
        RoomFurniture.DECKCHAIR to Art(
            base = listOf(
                "#.........",
                "#O#.......",
                ".#O#......",
                "..#O######",
                "...#OYOYO#",
                "...D....D.",
                "..D......D"
            ),
            level1 = listOf(
                "..........",
                "..........",
                "..........",
                "..........",
                "....YOYOY.",
                "..........",
                ".........."
            ),
            level2 = listOf(
                "..........",
                "..........",
                "..........",
                "......CC..",
                "..........",
                "..........",
                ".........."
            )
        ),
        RoomFurniture.FLOWER_BOX to Art(
            base = listOf(
                ".R.Y.R..",
                "LLLLLLL.",
                ".L.L.L..",
                "########",
                "#DDDDDD#",
                "########"
            ),
            level1 = listOf(
                ".......Y",
                "......LL",
                "........",
                "........",
                "........",
                "........"
            ),
            level2 = listOf(
                "...C....",
                "........",
                "........",
                "........",
                "..O..O..",
                "........"
            )
        ),
        RoomFurniture.RAILING to Art(
            base = listOf(
                "DDDDDDDDDDDDDD",
                "D..D..D..D..D.",
                "D..D..D..D..D.",
                "D..D..D..D..D.",
                "DDDDDDDDDDDDDD"
            ),
            level1 = listOf(
                "..............",
                "..............",
                "..............",
                "..............",
                ".............."
            ),
            level2 = listOf(
                "..L.......L...",
                ".LL......LL...",
                "..............",
                "..............",
                ".............."
            )
        )
    )

    /** Fridge with the door open (kitchen fridge visit). */
    private val FRIDGE_OPEN: List<String> = listOf(
        "########",
        "#IIIIII#",
        "#IRIYII#",
        "#IIIIII#",
        "#ILLIOI#",
        "########",
        "#IIIIII#",
        "#IIIIII#",
        "#IYYIRI#",
        "#IIIIII#",
        "#IIIIII#",
        "#ILIIII#",
        "#IIIIII#",
        "########",
        ".G....G."
    )

    /** Raster of [piece] at upgrade [level] (0..2); [open] swaps in the open fridge. */
    fun rows(piece: RoomFurniture, level: Int, open: Boolean = false): List<String> {
        val art = ART.getValue(piece)
        if (open && piece == RoomFurniture.FRIDGE) return FRIDGE_OPEN
        var out = art.base
        if (level >= 1) out = overlay(out, art.level1)
        if (level >= 2) out = overlay(out, art.level2)
        return out
    }

    private fun overlay(base: List<String>, patch: List<String>): List<String> =
        base.mapIndexed { r, row ->
            String(CharArray(row.length) { c -> patch[r][c].takeIf { it != '.' } ?: row[c] })
        }

    private val cache = HashMap<Triple<RoomFurniture, Int, Boolean>, List<Pixel>>()

    /** Opaque pixels of [piece] (cached, no allocation per frame once built). */
    fun pixels(piece: RoomFurniture, level: Int, open: Boolean = false): List<Pixel> =
        cache.getOrPut(Triple(piece, level.coerceIn(0, 2), open && piece == RoomFurniture.FRIDGE)) {
            val r = rows(piece, level.coerceIn(0, 2), open)
            val px = ArrayList<Pixel>()
            r.forEachIndexed { y, row -> row.forEachIndexed { x, ch -> if (ch != '.') px += Pixel(x, r.size - 1 - y, ch) } }
            px
        }

    /** Inside of the treasure jar (bottom-left first), relative to the jar: cells for the collected items. */
    val JAR_CELLS: List<Pair<Int, Int>> = (1..6).flatMap { dy -> (1..5).map { dx -> dx to dy } }
}
