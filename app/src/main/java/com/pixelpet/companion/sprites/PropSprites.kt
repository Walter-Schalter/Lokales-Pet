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
        ),
        PetProp.COIN_TOSS_LOW to prop(
            10, 19,
            ".##.",
            "#WW#",
            "#WG#",
            ".##."
        ),
        PetProp.COIN_TOSS_HIGH to prop(
            1, 17,
            ".###.",
            "#WWW#",
            "#WGW#",
            "#WWW#",
            ".###."
        ),
        PetProp.SIGN_K to prop(
            11, 16,
            "########",
            "#WWWWWW#",
            "#W#WW#W#",
            "#W#W#WW#",
            "#W##WWW#",
            "#W#W#WW#",
            "#W#WW#W#",
            "########",
            "...##..."
        ),
        PetProp.SIGN_Z to prop(
            11, 16,
            "########",
            "#WWWWWW#",
            "#W####W#",
            "#WWWW#W#",
            "#WWW#WW#",
            "#WW#WWW#",
            "#W####W#",
            "########",
            "...##..."
        ),
        PetProp.DICE_ROLLING to prop(
            2, 17,
            "..##..",
            ".#WW#.",
            "#W#WW#",
            "#WW#W#",
            ".#WW#.",
            "..##.."
        ),
        PetProp.DICE_1 to prop(
            12, 16,
            ".######.",
            "#WWWWWW#",
            "#WWWWWW#",
            "#WW##WW#",
            "#WW##WW#",
            "#WWWWWW#",
            "#WWWWWW#",
            ".######."
        ),
        PetProp.DICE_2 to prop(
            12, 16,
            ".######.",
            "#WWWWWW#",
            "#W#WWWW#",
            "#WWWWWW#",
            "#WWWWWW#",
            "#WWWW#W#",
            "#WWWWWW#",
            ".######."
        ),
        PetProp.DICE_3 to prop(
            12, 16,
            ".######.",
            "#WWWWWW#",
            "#W#WWWW#",
            "#WW#WWW#",
            "#WWW#WW#",
            "#WWWW#W#",
            "#WWWWWW#",
            ".######."
        ),
        PetProp.DICE_4 to prop(
            12, 16,
            ".######.",
            "#WWWWWW#",
            "#W#WW#W#",
            "#WWWWWW#",
            "#WWWWWW#",
            "#W#WW#W#",
            "#WWWWWW#",
            ".######."
        ),
        PetProp.DICE_5 to prop(
            12, 16,
            ".######.",
            "#WWWWWW#",
            "#W#WW#W#",
            "#WWW#WW#",
            "#WW#WWW#",
            "#W#WW#W#",
            "#WWWWWW#",
            ".######."
        ),
        PetProp.DICE_6 to prop(
            12, 16,
            ".######.",
            "#WWWWWW#",
            "#W#WW#W#",
            "#W#WW#W#",
            "#W#WW#W#",
            "#WWWWWW#",
            ".######."
        ),
        PetProp.COUNTDOWN_3 to prop(
            11, 17,
            "#######",
            "#WW##W#",
            "#WWWW##",
            "#WW##W#",
            "#WWWW##",
            "#WW##W#",
            "#######",
            "...#..."
        ),
        PetProp.COUNTDOWN_2 to prop(
            11, 17,
            "#######",
            "#W###W#",
            "#WWWW#W",
            "#W###W#",
            "#W#WWW#",
            "#W###W#",
            "#######",
            "...#..."
        ),
        PetProp.COUNTDOWN_1 to prop(
            11, 17,
            "#######",
            "#WW#WW#",
            "#W##WW#",
            "#WW#WW#",
            "#WW#WW#",
            "#W###W#",
            "#######",
            "...#..."
        ),
        PetProp.RPS_ROCK to prop(
            12, 16,
            "..####..",
            ".#WWWW#.",
            "#W#WW#W#",
            "#WWWWWW#",
            "#WGWWGW#",
            ".#GGGG#.",
            "..####..",
            "........"
        ),
        PetProp.RPS_PAPER to prop(
            12, 16,
            ".######.",
            "#WWWWWW#",
            "#W####W#",
            "#WWWWWW#",
            "#W####W#",
            "#WWWWWW#",
            ".######.",
            "........"
        ),
        PetProp.RPS_SCISSORS to prop(
            12, 16,
            ".#....#.",
            ".##..##.",
            "..#..#..",
            "...##...",
            ".##..##.",
            "#W#..#W#",
            ".#....#.",
            "........"
        ),
        PetProp.CRYSTAL_BALL_A to prop(
            14, 15,
            "..#####..",
            ".#WWWWW#.",
            "#W##WWWW#",
            "#WWWWWWW#",
            "#WWWGWWW#",
            ".#GGGGG#.",
            "..#####..",
            ".#SSSSS#.",
            "#########"
        ),
        PetProp.CRYSTAL_BALL_B to prop(
            14, 15,
            "..#####..",
            ".#WWWWW#.",
            "#WWWG#WW#",
            "#WW###WW#",
            "#WWWGWWW#",
            ".#GGGGG#.",
            "..#####..",
            ".#SSSSS#.",
            "#########"
        ),
        PetProp.SIGN_YES to prop(
            11, 16,
            "########",
            "#WWWWWW#",
            "#WW###W#",
            "#WWWW#W#",
            "#W#WW#W#",
            "#WW##WW#",
            "#WWWWWW#",
            "########",
            "...##..."
        ),
        PetProp.SIGN_NO to prop(
            11, 16,
            "########",
            "#WWWWWW#",
            "#W#WW#W#",
            "#WW##WW#",
            "#WW##WW#",
            "#W#WW#W#",
            "#WWWWWW#",
            "########",
            "...##..."
        ),
        PetProp.SIGN_MAYBE to prop(
            11, 16,
            "########",
            "#WWWWWW#",
            "#W####W#",
            "#WWWW#W#",
            "#WW##WW#",
            "#WWWWWW#",
            "#WW##WW#",
            "########",
            "...##..."
        ),
        PetProp.SPEN_STYLUS to prop(
            11, 16,
            ".....###",
            "....#WW#",
            "...#WW#.",
            "..#GG#..",
            ".#WW#...",
            ".#W#....",
            "#W#.....",
            "##......",
            "#.......",
            "........"
        ),
        PetProp.MAGIC_WAND_SPARK to prop(
            9, 16,
            "...#..#.",
            "..#WWWW#",
            "...#GG#.",
            "..##.#..",
            ".#W#....",
            ".#W#....",
            "#W#.....",
            "##......",
            "........",
            "........",
            "........"
        ),
        PetProp.SPEN_DOODLE_A to prop(
            14, 15,
            ".#######.",
            "#WWWWWWW#",
            "#W#W#WWW#",
            "#WW#WWWW#",
            "#WWWWWWW#",
            "#WWWWWWW#",
            ".#######.",
            ".........",
            "........."
        ),
        PetProp.SPEN_DOODLE_B to prop(
            14, 15,
            ".#######.",
            "#WWWWWWW#",
            "#W#W#W#W#",
            "#WW###WW#",
            "#WWW#WWW#",
            "#WWWWWWW#",
            ".#######.",
            ".........",
            "........."
        ),
        PetProp.LOW_BATTERY_ICON to prop(
            10, 16,
            "..###..",
            ".#####.",
            "#WW#WW#",
            "#WW#WW#",
            "#WW#WW#",
            "#WWWWW#",
            "#WW#WW#",
            "#GGGGG#",
            "#SSSSS#",
            "#######",
            "......."
        ),
        PetProp.WATER_GLASS to prop(
            13, 17,
            ".#####.",
            "#WWWWW#",
            "#SSSSS#",
            "#WSSSW#",
            "#SSSSS#",
            ".#SSS#.",
            ".#SSS#.",
            ".#####.",
            "......."
        ),
        PetProp.BEDTIME_BED to prop(
            16, 1,
            "###................###",
            "#W##################W#",
            "#WW#WWWWWWWWWWWWWW#WW#",
            "#WW#SSSSSSSSSSSSSS#WW#",
            "#WW#GGGGGGGGGGGGGG#WW#",
            "######################",
            "#W#................#W#",
            "......................"
        )
    )
}
