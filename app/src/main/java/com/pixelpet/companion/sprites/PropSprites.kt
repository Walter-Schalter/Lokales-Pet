package com.pixelpet.companion.sprites

import com.pixelpet.companion.engine.PetProp

/**
 * Prop overlays for music, keyboard, social video, hardware, system triggers, and app contexts.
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
        PetProp.BOOMBOX to prop(
            16, 15,
            "..#####.",
            ".#######",
            "#W#G#W#.",
            "#G###G#.",
            "#W#G#W#.",
            "#######."
        ),
        PetProp.MICROPHONE to prop(
            11, 17,
            ".###.",
            "#GGG#",
            "#GGG#",
            ".###.",
            "..#..",
            "..#..",
            "..#.."
        ),
        PetProp.BONGOS to prop(
            17, 2,
            "######....######",
            "#WWWW#....#WWWW#",
            "#GGGG#....#GGGG#",
            "#WWWW#....#WWWW#",
            "######....######"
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
        PetProp.QUILL_NOTEPAD to prop(
            15, 5,
            "..........##..",
            ".........#W#..",
            "#######.#W#...",
            "#WWWWW###.....",
            "#WGGGW#.......",
            "#WWWWW#.......",
            "#######......."
        ),
        PetProp.POMPOMS to prop(
            12, 1,
            ".###..............###.",
            "#W#W#............#W#W#",
            "#G#G#............#G#G#",
            ".###..............###."
        ),
        PetProp.POPCORN_BAG to prop(
            14, 16,
            ".#WW#WW.",
            "##WWWW##",
            "#W#GG#W#",
            "#W#GG#W#",
            "#W#GG#W#",
            "########"
        ),
        PetProp.SODA_STRAW to prop(
            12, 17,
            "....##.",
            "...#...",
            ".#####.",
            "#WWWWW#",
            "#WGGGW#",
            "#WWWWW#",
            ".#####."
        ),
        PetProp.CINEMA_3D_GLASSES to prop(
            10, 5,
            "..............",
            "##############",
            "#GGGG####WWWW#",
            "#GGGG####WWWW#",
            ".####....####."
        ),
        PetProp.THUMBS_UP to prop(
            0, 16,
            "...##..",
            "..#WW#.",
            ".#WWW#.",
            "#####W#",
            "######."
        ),
        PetProp.PIXEL_PILLOW to prop(
            18, 1,
            ".####################.",
            "#WWWWGGGGGGGGGGGGWWWW#",
            "#WWWWWWWWWWWWWWWWWWWW#",
            ".####################."
        ),
        PetProp.MINI_CAMERA to prop(
            13, 15,
            "..####..",
            "########",
            "#WW##WW#",
            "#W#GG#W#",
            "#WW##WW#",
            "########"
        ),
        PetProp.CAMERA_FLASH to prop(
            9, 17,
            "..#..",
            "#.#.#",
            ".###.",
            "#.#.#",
            "..#.."
        ),
        PetProp.LANTERN_A to prop(
            11, 17,
            "..###..",
            ".#...#.",
            ".#####.",
            "#WWWWW#",
            "#WWGWW#",
            "#WWWWW#",
            ".#####."
        ),
        PetProp.LANTERN_B to prop(
            10, 15,
            "...###...",
            ".#.....#.",
            "..#####..",
            ".#WWWWWW#",
            "#W#WWWW#.",
            ".#WWWWWW#",
            "..#####.."
        ),
        PetProp.PILOT_GOGGLES to prop(
            9, 5,
            ".############.",
            "#WWWW####WWWW#",
            "#WGGW####WGGW#",
            ".####....####."
        ),
        PetProp.ANTENNA_SEARCH to prop(
            2, 17,
            ".#.#.",
            "..#..",
            "..#..",
            "..#..",
            "#####",
            "#WWW#",
            "#####"
        ),
        PetProp.QUESTION_MARK to prop(
            0, 10,
            ".###.",
            "#W#W#",
            "..#W#",
            ".#W#.",
            ".##.."
        ),
        PetProp.CONFETTI_A to prop(
            0, 2,
            "#...##........##...#",
            "......#......#......",
            "..#............#....",
            "........#..#........",
            ".#................#."
        ),
        PetProp.CONFETTI_B to prop(
            1, 2,
            "...#....#..#....#...",
            "#..................#",
            "....#..........#....",
            "..##............##..",
            "......#......#......"
        ),
        PetProp.LIGHTBULB_ON to prop(
            0, 10,
            ".###.",
            "#WWW#",
            "#WGW#",
            ".###.",
            ".#G#."
        ),
        PetProp.KNOCK_RING to prop(
            11, 19,
            "..#..",
            "#.#.#",
            ".###.",
            "#.#.#",
            "..#.."
        ),
        PetProp.MAP_FOLDED to prop(
            14, 3,
            "##################",
            "#WWW#WGGW#W##WWWW#",
            "#W#W#WWWW#WW#WGGW#",
            "#WWW#WGGW#WWWWWWW#",
            "##################"
        ),
        PetProp.COMPASS to prop(
            14, 16,
            "..####..",
            ".#WWWW#.",
            "#WW##WW#",
            "#W#GG#W#",
            ".#WWWW#.",
            "..####.."
        ),
        PetProp.HARD_HAT to prop(
            2, 4,
            ".....######.....",
            "...##WWWWWW##...",
            "..#WWWW##WWWW#..",
            ".##############.",
            "################"
        ),
        PetProp.WRENCH to prop(
            12, 17,
            ".#..#.",
            ".####.",
            "..##..",
            "..##..",
            "..##..",
            ".####."
        ),
        PetProp.EMPTY_WALLET to prop(
            14, 16,
            ".######.",
            "#WWWWWW#",
            "#......#",
            "#WWWWWW#",
            ".######."
        ),
        PetProp.TINY_FLY to prop(
            8, 19,
            ".#..",
            "#G#.",
            ".#.."
        ),
        PetProp.POCKET_WATCH to prop(
            13, 17,
            "..##..",
            ".#WW#.",
            "#W#WW#",
            "#W##W#",
            ".#WW#.",
            "..##.."
        ),
        PetProp.CHEER_FLAGS to prop(
            7, 1,
            "###................###",
            "#W#................#W#",
            "#G#................#G#",
            ".#..................#.",
            ".#..................#.",
            ".#..................#."
        )
    )
}
