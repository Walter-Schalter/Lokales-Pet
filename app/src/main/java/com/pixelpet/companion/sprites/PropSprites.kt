package com.pixelpet.companion.sprites

import com.pixelpet.companion.engine.PetProp

/**
 * Prop overlays for system triggers, music, reading, charging, keyboard, nightcap, and notifications.
 */
object PropSprites {

    private fun prop(topRow: Int, leftCol: Int, vararg rows: String): PropOverlay =
        PropOverlay(topRow, leftCol, rows.toList())

    val OVERLAYS: Map<PetProp, PropOverlay> = mapOf(
        PetProp.HEADPHONES to prop(
            3, 0,
            ".....##############.....",
            "....#WWWWWWWWWWWWWW#....",
            "...##..............##...",
            "..#W#..............#W#..",
            "..#W#..............#W#..",
            ".#WW#..............#WW#.",
            ".#GS#..............#SG#.",
            ".#GS#..............#SG#.",
            ".#WW#..............#WW#.",
            "..##................##.."
        ),
        PetProp.MUSIC_NOTE_A to prop(
            0, 17,
            "..####.",
            "..#WW#.",
            "..#..#.",
            "###....",
            "#W#....",
            "###...."
        ),
        PetProp.MUSIC_NOTE_B to prop(
            0, 18,
            "..####",
            "..#WW#",
            "..#...",
            "###...",
            "#G#...",
            "###..."
        ),
        PetProp.BOOK to prop(
            15, 5,
            "##############",
            "#WWWW#WW#WWWW#",
            "#WGGW#WW#WGGW#",
            "#WWWW#WW#WWWW#",
            "#WGGW#WW#WGGW#",
            "#WWWWWWWWWWWW#",
            "##############"
        ),
        PetProp.NEWSPAPER to prop(
            13, 3,
            "##################",
            "#WWW#WWWWWWWW#WWW#",
            "#WGG#WGGGGGGW#GGW#",
            "#WWW#WWWWWWWW#WWW#",
            "#WGG#WGG##GGW#GGW#",
            "#WWW#WWWWWWWW#WWW#",
            "##################"
        ),
        PetProp.READING_GLASSES to prop(
            10, 6,
            "............",
            ".####..####.",
            ".#..####..#.",
            ".####..####.",
            "............",
            "............"
        ),
        PetProp.SCROLL to prop(
            15, 4,
            ".##############.",
            "#W#WWWWWWWWWW#W#",
            "#W#WGGGGGGGGW#W#",
            "#W#WWWWWWWWWW#W#",
            ".##############."
        ),
        PetProp.COFFEE_CUP to prop(
            15, 17,
            "#####..",
            "#WWW##.",
            "#WGW#W#",
            "#WWW##.",
            "#####.."
        ),
        PetProp.COFFEE_STEAM to prop(
            11, 18,
            ".#.#.",
            "#...#",
            ".#.#.",
            "..#.."
        ),
        PetProp.ENERGY_DRINK to prop(
            12, 18,
            ".####.",
            "#WWWW#",
            "#W##W#",
            "#W##W#",
            "#WWWW#",
            ".####."
        ),
        PetProp.LIGHTNING_BOLT to prop(
            0, 16,
            "..###..",
            ".#WW#..",
            "#WWWW#.",
            "..#WW#.",
            ".#WW#..",
            ".###..."
        ),
        PetProp.POWER_AURA_A to prop(
            4, 0,
            "..#..................#..",
            ".#....................#.",
            "........................",
            "#......................#",
            "........................",
            "........................",
            ".#....................#.",
            "........................",
            "........................",
            "#......................#"
        ),
        PetProp.POWER_AURA_B to prop(
            3, 0,
            "#......................#",
            "........................",
            "..#..................#..",
            "........................",
            ".#....................#.",
            "........................",
            "........................",
            "#......................#",
            "..#..................#..",
            "........................"
        ),
        PetProp.NIGHT_CAP to prop(
            0, 6,
            "........####...",
            ".......#WWWW#..",
            "......#WWWWWW#.",
            ".....#WWWW#WW#.",
            "....#WWWW#.##..",
            "...#WWWWW#.....",
            "..#GGGGGG#.....",
            "..########....."
        ),
        PetProp.ZZZ_SMALL to prop(
            1, 18,
            "####.",
            "..#..",
            ".#...",
            "####."
        ),
        PetProp.ZZZ_LARGE to prop(
            0, 16,
            "#####..",
            "...#...",
            "..#....",
            "#####.."
        ),
        PetProp.SWEAT_DROP_A to prop(
            7, 19,
            ".##.",
            "#WW#",
            "#WW#",
            ".##."
        ),
        PetProp.SWEAT_DROP_B to prop(
            10, 19,
            ".#..",
            "#W#.",
            ".#.."
        ),
        PetProp.HEART to prop(
            0, 8,
            ".##..##.",
            "#WW##WW#",
            "#WWWWWW#",
            ".#WWWW#.",
            "..#WW#..",
            "...##..."
        ),
        PetProp.EXCLAMATION to prop(
            0, 10,
            ".##.",
            "#WW#",
            "#WW#",
            ".##.",
            ".##."
        ),
        PetProp.ENVELOPE to prop(
            13, 16,
            "########",
            "#W####W#",
            "#WW##WW#",
            "#WWWWWW#",
            "########"
        ),
        PetProp.BINOCULARS to prop(
            10, 6,
            "..###..###..",
            ".#WW####WW#.",
            ".#WG####GW#.",
            "..###..###..",
            "............",
            "............"
        ),
        PetProp.SOUND_WAVES to prop(
            6, 0,
            ".#....................#.",
            "#......................#",
            "#..#................#..#",
            "#......................#",
            ".#....................#."
        ),
        PetProp.SUNGLASSES to prop(
            10, 5,
            "..............",
            "##############",
            ".#####..#####.",
            "..###....###..",
            ".............."
        ),
        PetProp.GUITAR to prop(
            13, 4,
            "..........###...",
            ".........#WW#...",
            "....####.#W#....",
            "...#WWWW###.....",
            "..#WGGWWW#......",
            "...#WWWW#.......",
            "....####........"
        ),
        PetProp.DJ_DECK to prop(
            18, 2,
            "####################",
            "#W##WW#GGGGGG#WW##W#",
            "#WWWWWW#WWWW#WWWWWW#",
            "####################"
        ),
        PetProp.BATON to prop(
            10, 17,
            ".....##",
            "....#W#",
            "...#W#.",
            "..#W#..",
            ".###..."
        ),
        PetProp.LAPTOP to prop(
            16, 4,
            "..############..",
            "..#WWWWWWWWWW#..",
            "..#WW######WW#..",
            "..#WWWWWWWWWW#..",
            ".##############.",
            "#GGGGGGGGGGGGGG#",
            "################"
        ),
        PetProp.POPCORN_BAG to prop(
            14, 16,
            ".#WW#WW.",
            "##WWWW##",
            "#W#GG#W#",
            "#W#GG#W#",
            "#W#GG#W#",
            "########"
        )
    )
}
