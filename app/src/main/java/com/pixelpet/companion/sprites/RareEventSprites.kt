package com.pixelpet.companion.sprites

import com.pixelpet.companion.engine.PetProp

/**
 * High-detail overlays for Phase 4 Ultra-Rare Events (1-2x/day).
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
        )
    )
}
