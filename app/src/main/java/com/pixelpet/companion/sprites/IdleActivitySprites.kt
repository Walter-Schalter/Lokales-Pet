package com.pixelpet.companion.sprites

import com.pixelpet.companion.engine.PetProp

/**
 * Prop overlays for camera micro-activities and seasonal ambient sprites.
 */
object IdleActivitySprites {

    private fun prop(topRow: Int, leftCol: Int, vararg rows: String): PropOverlay =
        PropOverlay(topRow, leftCol, rows.toList())

    val OVERLAYS: Map<PetProp, PropOverlay> = mapOf(
        PetProp.DUMBBELL to prop(
            12, 18,
            "##..##",
            "#W##W#",
            "#WWWW#",
            "#W##W#",
            "##..##"
        ),
        PetProp.YOYO_DOWN to prop(
            19, 20,
            ".#..",
            ".#..",
            "###.",
            "#W#.",
            "###."
        ),
        PetProp.GAMEBOY to prop(
            14, 6,
            ".##########.",
            "#WWWWWWWWWW#",
            "#W#GGGGGG#W#",
            "#W########W#",
            "#WW#W##W#WW#",
            "#WWWWWWWWWW#",
            ".##########."
        ),
        PetProp.BUBBLEGUM_SMALL to prop(
            13, 10,
            ".##.",
            "#WW#",
            ".##."
        ),
        PetProp.BUBBLEGUM_BIG to prop(
            11, 8,
            "..####..",
            ".#WWWW#.",
            "#WWSSWW#",
            ".#WWWW#.",
            "..####.."
        ),
        PetProp.PIZZA_SLICE to prop(
            14, 16,
            ".######.",
            "#GGGGGG#",
            ".#WWWW#.",
            "..#WW#..",
            "...##..."
        ),
        PetProp.RAMEN_BOWL to prop(
            14, 16,
            "..#...#.",
            ".#######",
            "#WWWWWW#",
            "#GGGGGG#",
            ".######."
        ),
        PetProp.BALANCE_BALL to prop(
            0, 9,
            ".####.",
            "#WGWG#",
            "#GWGW#",
            "#WGWG#",
            ".####."
        ),
        PetProp.PAINT_BRUSH to prop(
            8, 19,
            "..###",
            ".#GG#",
            ".#W#.",
            "#W#..",
            "##..."
        ),
        PetProp.PAPER_PLANE_OUT to prop(
            4, 17,
            "....###",
            "..##WW#",
            "##WWWW#",
            ".#####."
        ),
        PetProp.BROOM to prop(
            14, 16,
            "....##..",
            "...#W#..",
            "..#W#...",
            ".###....",
            "#GGG#...",
            "#WWW#...",
            "#####..."
        ),
        PetProp.RUBIKS_CUBE to prop(
            15, 8,
            ".######.",
            "#WG#GW#.",
            "#GW#WG#.",
            "#WG#GW#.",
            ".######."
        ),
        PetProp.TOOTHBRUSH to prop(
            13, 15,
            ".###.....",
            "#WWW#####",
            "#########"
        ),
        PetProp.CANDLE_A to prop(
            11, 18,
            "..#..",
            ".#W#.",
            "..#..",
            ".###.",
            "#WWW#",
            "#WWW#",
            "#####"
        ),
        PetProp.CANDLE_B to prop(
            11, 18,
            ".#...",
            "#W#..",
            "..#..",
            ".###.",
            "#WWW#",
            "#WWW#",
            "#####"
        ),
        PetProp.BUTTERFLY_A to prop(
            1, 17,
            "#...#.",
            "#W#W#.",
            ".###..",
            "#W#W#.",
            "#...#."
        ),
        PetProp.BUTTERFLY_B to prop(
            2, 18,
            ".#.#.",
            "#W#W#",
            ".###.",
            ".#.#."
        ),
        PetProp.POPSICLE to prop(
            11, 18,
            ".###.",
            "#WWW#",
            "#GGG#",
            "#WWW#",
            ".###.",
            "..#..",
            "..#.."
        ),
        PetProp.FALLING_LEAF_A to prop(
            2, 18,
            "..##.",
            ".#WW#",
            "#GG#.",
            ".##.."
        ),
        PetProp.FALLING_LEAF_B to prop(
            6, 19,
            ".##.",
            "#WW#",
            ".#G#",
            "..#."
        ),
        PetProp.SNOWFLAKES_A to prop(
            1, 1,
            "#..........#..........",
            "..#...........#.......",
            ".....#................",
            "................#....."
        ),
        PetProp.SNOWFLAKES_B to prop(
            3, 1,
            ".....#............#...",
            "#..........#..........",
            "................#.....",
            "..#..................."
        )
    )
}
