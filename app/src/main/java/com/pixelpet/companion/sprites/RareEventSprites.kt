package com.pixelpet.companion.sprites

import com.pixelpet.companion.engine.PetProp

/**
 * High-detail overlays for Ultra-Rare Events and Special Holidays in cozy PetPalette colors.
 */
object RareEventSprites {

    private fun prop(topRow: Int, leftCol: Int, vararg rows: String): PropOverlay =
        PropOverlay(topRow, leftCol, rows.toList())

    val OVERLAYS: Map<PetProp, PropOverlay> = mapOf(
        PetProp.UFO_BEAM to prop(
            0, 5,
            ".....####.....",
            "...##IIII##...",
            ".##GGGGGGGG##.",
            "##############",
            "..I........I..",
            "...I......I...",
            "....I....I....",
            ".....I..I....."
        ),
        PetProp.CAMPFIRE_MARSHMALLOW to prop(
            16, 15,
            "..###....",
            ".#WWW#...",
            "..###....",
            "###..Y...",
            "....OYO..",
            "...OYOYO.",
            "..#DDDDD#",
            "..#######"
        ),
        PetProp.PIXEL_CAT to prop(
            16, 15,
            ".#....#.",
            "#G####G#",
            "#GGGGGG#",
            "#G#WW#G#",
            "#GWWWWG#",
            ".#WWWW##",
            ".#G##G#.",
            ".######."
        ),
        PetProp.WIZARD_CROWN to prop(
            0, 6,
            ".....##.....",
            "....#YY#....",
            "...#YYYY#...",
            "..#Y#BB#Y#..",
            ".#YYYYYYYY#.",
            "############"
        ),
        PetProp.INCOMING_PLANE to prop(
            3, 15,
            "...#####",
            ".##WWWW#",
            "###III#.",
            "..####.."
        ),
        PetProp.GLITCH_OVERLAY to prop(
            3, 0,
            "BBB...IIIIII....RRR.....",
            "........................",
            "....GGGGG.......YYYYYYY.",
            "........................",
            "......III...BBBB........",
            "........................",
            "RR..........GGGGGGGG....",
            "........................",
            "...BBBBBBB.....IIII....."
        ),
        PetProp.BIRTHDAY_CAKE to prop(
            14, 15,
            "....Y...",
            "...#R#..",
            "..#####.",
            ".#CCCCC#",
            ".#WWWWW#",
            ".#DDDDD#",
            ".#######"
        ),
        PetProp.CHRISTMAS_GIFT to prop(
            16, 16,
            ".Y...Y..",
            "#######.",
            "#RR#RR#.",
            "#YY#YY#.",
            "#RR#RR#.",
            "#######."
        ),
        PetProp.MINI_TREE to prop(
            13, 17,
            "...Y...",
            "..#L#..",
            ".#LLL#.",
            "#LLRLL#",
            ".#LLL#.",
            "...D..."
        ),
        PetProp.SPARKLER_A to prop(
            6, 17,
            ".Y.Y.Y.",
            "..#Y#..",
            "#YY#YY#",
            "..#Y#..",
            "...D...",
            "...D..."
        ),
        PetProp.SPARKLER_B to prop(
            6, 17,
            "Y.....Y",
            ".Y.Y.Y.",
            "..#Y#..",
            ".Y.Y.Y.",
            "...D...",
            "...D..."
        ),
        PetProp.PUMPKIN to prop(
            16, 16,
            "...LL...",
            ".######.",
            "#O#YY#O#",
            "#OOOOOO#",
            "#O####O#",
            ".######."
        ),
        PetProp.EASTER_EGG to prop(
            16, 17,
            "..###..",
            ".#CCC#.",
            "#YYYYY#",
            "#IIIII#",
            ".#CCC#.",
            "..###.."
        ),
        PetProp.NIKOLAUS_BOOT to prop(
            15, 16,
            ".#####.",
            ".#WWW#.",
            ".#RRR#.",
            ".#RRRR#",
            "######.",
            "#######"
        )
    )
}
