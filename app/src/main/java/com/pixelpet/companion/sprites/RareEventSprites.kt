package com.pixelpet.companion.sprites

import com.pixelpet.companion.engine.PetProp

/**
 * High-detail overlays for Ultra-Rare Events and Special Holidays.
 */
object RareEventSprites {

    private fun prop(topRow: Int, leftCol: Int, vararg rows: String): PropOverlay =
        PropOverlay(topRow, leftCol, rows.toList())

    val OVERLAYS: Map<PetProp, PropOverlay> = mapOf(
        PetProp.UFO_BEAM to prop(
            0, 6,
            ".....####.....",
            "...##WWWW##...",
            ".##GGGGGGGG##.",
            "##############",
            "..#........#..",
            "...#......#...",
            "....#....#....",
            ".....#..#....."
        ),
        PetProp.CAMPFIRE_MARSHMALLOW to prop(
            17, 16,
            "...###..",
            "..#WWW#.",
            "...###..",
            "..#.#.#.",
            ".#G#W#G#",
            "##W#G#W#",
            "########"
        ),
        PetProp.PIXEL_CAT to prop(
            16, 15,
            ".#....#.",
            "#W####W#",
            "#WWWWWW#",
            "#W#WW#W#",
            "#WWWWWW#",
            ".#WWWW##",
            ".#W##W#.",
            ".######."
        ),
        PetProp.WIZARD_CROWN to prop(
            0, 6,
            ".....##.....",
            "....#WW#....",
            "...#WWWW#...",
            "..#W#WW#W#..",
            ".#WWWWWWWW#.",
            "############"
        ),
        PetProp.INCOMING_PLANE to prop(
            3, 15,
            "...#####",
            ".##WWWW#",
            "###GGG#.",
            "..####.."
        ),
        PetProp.GLITCH_OVERLAY to prop(
            3, 0,
            "###...######....###.....",
            "........................",
            "....#####.......#######.",
            "........................",
            "......###...####........",
            "........................",
            "##..........########....",
            "........................",
            "...#######.....####....."
        ),
        PetProp.BIRTHDAY_CAKE to prop(
            14, 15,
            "....#...",
            "...#W#..",
            "..#####.",
            ".#WWWWW#",
            ".#GGGGG#",
            ".#######"
        ),
        PetProp.CHRISTMAS_GIFT to prop(
            16, 16,
            ".#...#..",
            "#######.",
            "#WW#WW#.",
            "#######.",
            "#WW#WW#.",
            "#######."
        ),
        PetProp.MINI_TREE to prop(
            13, 17,
            "...#...",
            "..#W#..",
            ".#GGG#.",
            "#WWWWW#",
            ".#####.",
            "...#..."
        ),
        PetProp.SPARKLER_A to prop(
            6, 17,
            ".#.#.#.",
            "..#W#..",
            "#WW#WW#",
            "..#W#..",
            "...#...",
            "...#..."
        ),
        PetProp.SPARKLER_B to prop(
            6, 17,
            "#.....#",
            ".#.#.#.",
            "..#W#..",
            ".#.#.#.",
            "...#...",
            "...#..."
        ),
        PetProp.PUMPKIN to prop(
            16, 16,
            "...##...",
            ".######.",
            "#W#GG#W#",
            "#WWWWWW#",
            "#W####W#",
            ".######."
        ),
        PetProp.EASTER_EGG to prop(
            16, 17,
            "..###..",
            ".#WWW#.",
            "#GGGGG#",
            "#WWWWW#",
            ".#GGG#.",
            "..###.."
        ),
        PetProp.NIKOLAUS_BOOT to prop(
            15, 16,
            ".#####.",
            ".#WWW#.",
            ".#GGG#.",
            ".#GGGG#",
            "######.",
            "#######"
        )
    )
}
