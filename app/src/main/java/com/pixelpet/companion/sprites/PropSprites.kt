package com.pixelpet.companion.sprites

import com.pixelpet.companion.engine.PetProp

/**
 * Prop overlays for music, keyboard, social video, hardware, weather, gifts, action bar,
 * and system triggers — all colored in the cozy PetPalette with crisp #141414 outlines.
 */
object PropSprites {

    private fun prop(topRow: Int, leftCol: Int, vararg rows: String): PropOverlay =
        PropOverlay(topRow, leftCol, rows.toList())

    val OVERLAYS: Map<PetProp, PropOverlay> = mapOf(
        PetProp.HEADPHONES to prop(
            4, 0,
            "......############......",
            "....##GGGGGGGGGGGG##....",
            "...#G#............#G#...",
            "..#G#..............#G#..",
            "..#G#..............#G#..",
            ".#BB#..............#BB#.",
            ".#BI#..............#IB#.",
            ".#BI#..............#IB#.",
            ".#BB#..............#BB#.",
            "..##................##.."
        ),
        PetProp.MUSIC_NOTE_A to prop(
            0, 17,
            "..####.",
            "..#BB#.",
            "..#..#.",
            "###....",
            "#I#....",
            "###...."
        ),
        PetProp.MUSIC_NOTE_B to prop(
            0, 18,
            "..####",
            "..#II#",
            "..#...",
            "###...",
            "#B#...",
            "###..."
        ),
        PetProp.BOOMBOX to prop(
            17, 16,
            "..#####.",
            ".#######",
            "#G#B#G#.",
            "#G#R#G#.",
            "#G#B#G#.",
            "#######."
        ),
        PetProp.MICROPHONE to prop(
            12, 18,
            ".###.",
            "#GGG#",
            "#GIG#",
            ".###.",
            "..#..",
            "..#..",
            "..#.."
        ),
        PetProp.BONGOS to prop(
            18, 2,
            "######....######",
            "#WWWW#....#WWWW#",
            "#DDDD#....#DDDD#",
            "#DDDD#....#DDDD#",
            "######....######"
        ),
        PetProp.BOOK to prop(
            16, 5,
            "##############",
            "#WWWW#BB#WWWW#",
            "#WGGW#BB#WGGW#",
            "#WWWW#BB#WWWW#",
            "#WGGW#BB#WGGW#",
            "#BBBBBBBBBBBB#",
            "##############"
        ),
        PetProp.NEWSPAPER to prop(
            14, 3,
            "##################",
            "#WWW#WWWWWWWW#WWW#",
            "#WGG#WGGGGGGW#GGW#",
            "#WWW#WWWWWWWW#WWW#",
            "#WGG#WGG##GGW#GGW#",
            "#WWW#WWWWWWWW#WWW#",
            "##################"
        ),
        PetProp.READING_GLASSES to prop(
            10, 5,
            ".####....####.",
            "#D...####D...#",
            "#....#..#....#",
            ".####....####."
        ),
        PetProp.SCROLL to prop(
            16, 4,
            ".##############.",
            "#D#WWWWWWWWWW#D#",
            "#D#WGGGGGGGGW#D#",
            "#D#WWWWWWWWWW#D#",
            ".##############."
        ),
        PetProp.COFFEE_CUP to prop(
            16, 17,
            "#####..",
            "#RRR##.",
            "#RWR#R#",
            "#RRR##.",
            "#####.."
        ),
        PetProp.COFFEE_STEAM to prop(
            12, 18,
            ".S.S.",
            "S...S",
            ".S.S.",
            "..S.."
        ),
        PetProp.ENERGY_DRINK to prop(
            13, 18,
            ".####.",
            "#BBBB#",
            "#BYYB#",
            "#BYYB#",
            "#BBBB#",
            ".####."
        ),
        PetProp.LIGHTNING_BOLT to prop(
            0, 17,
            "..###..",
            ".#YY#..",
            "#YYYY#.",
            "..#YY#.",
            ".#YY#..",
            ".###..."
        ),
        PetProp.POWER_AURA_A to prop(
            4, 0,
            "..Y..................Y..",
            ".Y....................Y.",
            "........................",
            "Y......................Y",
            "........................",
            "........................",
            ".Y....................Y.",
            "........................",
            "........................",
            "Y......................Y"
        ),
        PetProp.POWER_AURA_B to prop(
            3, 0,
            "Y......................Y",
            "........................",
            "..Y..................Y..",
            "........................",
            ".I....................I.",
            "........................",
            "........................",
            "Y......................Y",
            "..I..................I..",
            "........................"
        ),
        PetProp.NIGHT_CAP to prop(
            0, 6,
            "........####...",
            ".......#BBBB#..",
            "......#BBBBBB#.",
            ".....#BBBB#WW#.",
            "....#BBBB#.##..",
            "...#BBBBB#.....",
            "..#IIIIII#.....",
            "..########....."
        ),
        PetProp.ZZZ_SMALL to prop(
            1, 18,
            "BBBB.",
            "..B..",
            ".B...",
            "BBBB."
        ),
        PetProp.ZZZ_LARGE to prop(
            0, 16,
            "IIIII..",
            "...I...",
            "..I....",
            "IIIII.."
        ),
        PetProp.SWEAT_DROP_A to prop(
            7, 19,
            ".##.",
            "#II#",
            "#II#",
            ".##."
        ),
        PetProp.SWEAT_DROP_B to prop(
            10, 19,
            ".#..",
            "#I#.",
            ".#.."
        ),
        PetProp.HEART to prop(
            0, 8,
            ".##..##.",
            "#RR##RR#",
            "#RRRRRR#",
            ".#RRRR#.",
            "..#RR#..",
            "...##..."
        ),
        PetProp.EXCLAMATION to prop(
            0, 10,
            ".##.",
            "#RR#",
            "#RR#",
            ".##.",
            ".##."
        ),
        PetProp.ENVELOPE to prop(
            14, 16,
            "########",
            "#W####W#",
            "#WWRRWW#",
            "#WWWWWW#",
            "########"
        ),
        PetProp.BINOCULARS to prop(
            10, 6,
            "..###..###..",
            ".#GG####GG#.",
            ".#GI####IG#.",
            "..###..###.."
        ),
        PetProp.SOUND_WAVES to prop(
            6, 0,
            ".B....................B.",
            "B......................B",
            "B..I................I..B",
            "B......................B",
            ".B....................B."
        ),
        PetProp.SUNGLASSES to prop(
            10, 5,
            "..............",
            "##############",
            ".#BI##..##BI#.",
            "..###....###.."
        ),
        PetProp.GUITAR to prop(
            14, 3,
            "..........###...",
            ".........#DD#...",
            "....####.#D#....",
            "...#OOOO###.....",
            "..#ODDOOO#......",
            "...#OOOO#.......",
            "....####........"
        ),
        PetProp.DJ_DECK to prop(
            19, 2,
            "####################",
            "#G##BB#GGGGGG#RR##G#",
            "#GGGGGG#IIII#GGGGGG#",
            "####################"
        ),
        PetProp.BATON to prop(
            11, 17,
            ".....##",
            "....#W#",
            "...#W#.",
            "..#D#..",
            ".###..."
        ),
        PetProp.LAPTOP to prop(
            17, 4,
            "..############..",
            "..#IIIIIIIIII#..",
            "..#II######II#..",
            "..#IIIIIIIIII#..",
            ".##############.",
            "#GGGGGGGGGGGGGG#",
            "################"
        ),
        PetProp.QUILL_NOTEPAD to prop(
            16, 5,
            "..........##..",
            ".........#R#..",
            "#######.#R#...",
            "#WWWWW###.....",
            "#WGGGW#.......",
            "#WWWWW#.......",
            "#######......."
        ),
        PetProp.POMPOMS to prop(
            13, 0,
            ".###................###.",
            "#R#Y#..............#Y#R#",
            "#Y#R#..............#R#Y#",
            ".###................###."
        ),
        PetProp.POPCORN_BAG to prop(
            15, 16,
            ".#YY#YY.",
            "##YYYY##",
            "#R#WW#R#",
            "#R#WW#R#",
            "#R#WW#R#",
            "########"
        ),
        PetProp.SODA_STRAW to prop(
            13, 17,
            "....##.",
            "...#...",
            ".#####.",
            "#RRRRR#",
            "#RWWWR#",
            "#RRRRR#",
            ".#####."
        ),
        PetProp.CINEMA_3D_GLASSES to prop(
            10, 5,
            "..............",
            "##############",
            "#RRRR####BBBB#",
            "#RRRR####BBBB#",
            ".####....####."
        ),
        PetProp.THUMBS_UP to prop(
            0, 16,
            "...##..",
            "..#YY#.",
            ".#YYY#.",
            "#####Y#",
            "######."
        ),
        PetProp.PIXEL_PILLOW to prop(
            19, 1,
            ".####################.",
            "#BBBBIIIIIIIIIIIIBBBB#",
            "#BBBBBBBBBBBBBBBBBBBB#",
            ".####################."
        ),
        PetProp.MINI_CAMERA to prop(
            14, 15,
            "..####..",
            "########",
            "#GG##GG#",
            "#G#II#G#",
            "#GG##GG#",
            "########"
        ),
        PetProp.CAMERA_FLASH to prop(
            10, 17,
            "..Y..",
            "Y.Y.Y",
            ".YYY.",
            "Y.Y.Y",
            "..Y.."
        ),
        PetProp.LANTERN_A to prop(
            12, 17,
            "..###..",
            ".#...#.",
            ".#####.",
            "#YYYYY#",
            "#YYOYY#",
            "#YYYYY#",
            ".#####."
        ),
        PetProp.LANTERN_B to prop(
            11, 15,
            "...###...",
            ".#.....#.",
            "..#####..",
            ".#YYYYYY#",
            "Y#YOOOOY.",
            ".#YYYYYY#",
            "..#####.."
        ),
        PetProp.PILOT_GOGGLES to prop(
            9, 5,
            ".############.",
            "#IIII####IIII#",
            "#IBBI####IBBI#",
            ".####....####."
        ),
        PetProp.ANTENNA_SEARCH to prop(
            2, 17,
            ".#.#.",
            "..#..",
            "..#..",
            "..#..",
            "#####",
            "#GRG#",
            "#####"
        ),
        PetProp.QUESTION_MARK to prop(
            0, 10,
            ".###.",
            "#B#B#",
            "..#B#",
            ".#B#.",
            ".##.."
        ),
        PetProp.CONFETTI_A to prop(
            0, 2,
            "R...YY........BB...L",
            "......L......R......",
            "..B............Y....",
            "........R..L........",
            ".Y................B."
        ),
        PetProp.CONFETTI_B to prop(
            1, 2,
            "...B....Y..R....L...",
            "L..................Y",
            "....R..........B....",
            "..YY............RR..",
            "......B......L......"
        ),
        PetProp.LIGHTBULB_ON to prop(
            0, 10,
            ".###.",
            "#YYY#",
            "#YOY#",
            ".###.",
            ".#G#."
        ),
        PetProp.KNOCK_RING to prop(
            12, 19,
            "..#..",
            "#.#.#",
            ".#I#.",
            "#.#.#",
            "..#.."
        ),
        PetProp.MAP_FOLDED to prop(
            15, 3,
            "##################",
            "#LLL#WBBW#L##LLLL#",
            "#L#L#WBBW#LL#LOOL#",
            "#LLL#WBBW#LLLLLLL#",
            "##################"
        ),
        PetProp.COMPASS to prop(
            15, 16,
            "..####..",
            ".#YYYY#.",
            "#YYRRYY#",
            "#Y#GG#Y#",
            ".#YYYY#.",
            "..####.."
        ),
        PetProp.HARD_HAT to prop(
            3, 4,
            ".....######.....",
            "...##YYYYYY##...",
            "..#YYYY##YYYY#..",
            ".##############.",
            "################"
        ),
        PetProp.WRENCH to prop(
            13, 17,
            ".#..#.",
            ".####.",
            "..#G#.",
            "..#G#.",
            "..#G#.",
            ".####."
        ),
        PetProp.EMPTY_WALLET to prop(
            15, 16,
            ".######.",
            "#DDDDDD#",
            "#......#",
            "#DDDDDD#",
            ".######."
        ),
        PetProp.TINY_FLY to prop(
            8, 19,
            ".#..",
            "#G#.",
            ".#.."
        ),
        PetProp.POCKET_WATCH to prop(
            14, 17,
            "..##..",
            ".#YY#.",
            "#Y#WW#",
            "#Y##W#",
            ".#YY#.",
            "..##.."
        ),
        PetProp.CHEER_FLAGS to prop(
            8, 0,
            "###..................###",
            "#R#..................#B#",
            "#R#..................#B#",
            ".#....................#.",
            ".#....................#.",
            ".#....................#."
        ),
        PetProp.COIN_TOSS_LOW to prop(
            11, 19,
            ".##.",
            "#YY#",
            "#YO#",
            ".##."
        ),
        PetProp.COIN_TOSS_HIGH to prop(
            1, 17,
            ".###.",
            "#YYY#",
            "#YOY#",
            "#YYY#",
            ".###."
        ),
        PetProp.SIGN_K to prop(
            12, 16,
            "########",
            "#YYYYYY#",
            "#Y#YY#Y#",
            "#Y#Y#YY#",
            "#Y##YYY#",
            "#Y#Y#YY#",
            "#Y#YY#Y#",
            "########",
            "...##..."
        ),
        PetProp.SIGN_Z to prop(
            12, 16,
            "########",
            "#BBBBBB#",
            "#B####B#",
            "#BBBB#B#",
            "#BBB#BB#",
            "#BB#BBB#",
            "#B####B#",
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
            13, 16,
            ".######.",
            "#WWWWWW#",
            "#WWWWWW#",
            "#WWRRWW#",
            "#WWRRWW#",
            "#WWWWWW#",
            "#WWWWWW#",
            ".######."
        ),
        PetProp.DICE_2 to prop(
            13, 16,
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
            13, 16,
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
            13, 16,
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
            13, 16,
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
            13, 16,
            ".######.",
            "#WWWWWW#",
            "#W#WW#W#",
            "#W#WW#W#",
            "#W#WW#W#",
            "#WWWWWW#",
            ".######."
        ),
        PetProp.COUNTDOWN_3 to prop(
            12, 17,
            "#######",
            "#YY##Y#",
            "#YYYY##",
            "#YY##Y#",
            "#YYYY##",
            "#YY##Y#",
            "#######",
            "...#..."
        ),
        PetProp.COUNTDOWN_2 to prop(
            12, 17,
            "#######",
            "#I###I#",
            "#IIII#I",
            "#I###I#",
            "#I#III#",
            "#I###I#",
            "#######",
            "...#..."
        ),
        PetProp.COUNTDOWN_1 to prop(
            12, 17,
            "#######",
            "#RR#RR#",
            "#R##RR#",
            "#RR#RR#",
            "#RR#RR#",
            "#R###R#",
            "#######",
            "...#..."
        ),
        PetProp.RPS_ROCK to prop(
            13, 16,
            "..####..",
            ".#GGGG#.",
            "#G#GG#G#",
            "#GGGGGG#",
            "#GSGGSG#",
            ".#SSSS#.",
            "..####.."
        ),
        PetProp.RPS_PAPER to prop(
            13, 16,
            ".######.",
            "#WWWWWW#",
            "#WBBBBW#",
            "#WWWWWW#",
            "#WBBBBW#",
            "#WWWWWW#",
            ".######."
        ),
        PetProp.RPS_SCISSORS to prop(
            13, 16,
            ".#....#.",
            ".##..##.",
            "..#..#..",
            "...##...",
            ".##..##.",
            "#R#..#R#",
            ".#....#."
        ),
        PetProp.CRYSTAL_BALL_A to prop(
            14, 15,
            "..#####..",
            ".#IIIII#.",
            "#I##IIII#",
            "#IIIIIII#",
            "#IIIBIII#",
            ".#BBBBB#.",
            "..#####..",
            ".#DDDDD#.",
            "#########"
        ),
        PetProp.CRYSTAL_BALL_B to prop(
            14, 15,
            "..#####..",
            ".#IIIII#.",
            "#IIIY#II#",
            "#IIYYYII#",
            "#IIIYIII#",
            ".#BBBBB#.",
            "..#####..",
            ".#DDDDD#.",
            "#########"
        ),
        PetProp.SIGN_YES to prop(
            12, 16,
            "########",
            "#LLLLLL#",
            "#LL###L#",
            "#LLLL#L#",
            "#L#LL#L#",
            "#LL##LL#",
            "#LLLLLL#",
            "########",
            "...##..."
        ),
        PetProp.SIGN_NO to prop(
            12, 16,
            "########",
            "#RRRRRR#",
            "#R#RR#R#",
            "#RR##RR#",
            "#RR##RR#",
            "#R#RR#R#",
            "#RRRRRR#",
            "########",
            "...##..."
        ),
        PetProp.SIGN_MAYBE to prop(
            12, 16,
            "########",
            "#YYYYYY#",
            "#Y####Y#",
            "#YYYY#Y#",
            "#YY##YY#",
            "#YYYYYY#",
            "#YY##YY#",
            "########",
            "...##..."
        ),
        PetProp.SPEN_STYLUS to prop(
            12, 16,
            ".....###",
            "....#BB#",
            "...#BB#.",
            "..#II#..",
            ".#BB#...",
            ".#B#....",
            "#G#.....",
            "##......",
            "#......."
        ),
        PetProp.MAGIC_WAND_SPARK to prop(
            10, 16,
            "...Y..Y.",
            "..#YYYY#",
            "...#YY#.",
            "..##.Y..",
            ".#D#....",
            ".#D#....",
            "#D#.....",
            "##......"
        ),
        PetProp.SPEN_DOODLE_A to prop(
            15, 15,
            ".#######.",
            "#WWWWWWW#",
            "#W#B#WWW#",
            "#WW#WWWW#",
            "#WWWWWWW#",
            "#WWWWWWW#",
            ".#######."
        ),
        PetProp.SPEN_DOODLE_B to prop(
            15, 15,
            ".#######.",
            "#WWWWWWW#",
            "#W#R#R#W#",
            "#WWRRRWW#",
            "#WWWRWWW#",
            "#WWWWWWW#",
            ".#######."
        ),
        PetProp.LOW_BATTERY_ICON to prop(
            11, 16,
            "..###..",
            ".#####.",
            "#WW#WW#",
            "#WW#WW#",
            "#WW#WW#",
            "#WWWWW#",
            "#RRRRR#",
            "#RRRRR#",
            "#######"
        ),
        PetProp.WATER_GLASS to prop(
            14, 17,
            ".#####.",
            "#WWWWW#",
            "#IIIII#",
            "#WIIIW#",
            "#IIIII#",
            ".#III#.",
            ".#III#.",
            ".#####."
        ),
        PetProp.BEDTIME_BED to prop(
            16, 1,
            "###................###",
            "#D##################D#",
            "#DD#WWWWWWWWWWWWWW#DD#",
            "#DD#BBBBBBBBBBBBBB#DD#",
            "#DD#IIIIIIIIIIIIII#DD#",
            "######################",
            "#D#................#D#"
        ),
        // v0.6.0 Weather Props
        PetProp.UMBRELLA_BLUE to prop(
            0, 4,
            "......####......",
            "....##BBBB##....",
            "..##BBIIIIBB##..",
            ".#BBBBBBBBBBBB#.",
            "################",
            ".......#D#......",
            ".......#D#......",
            ".......#D#......",
            ".......#D#......"
        ),
        PetProp.UMBRELLA_RED to prop(
            0, 4,
            "......####......",
            "....##RRRR##....",
            "..##RRCCCCRR##..",
            ".#RRRRRRRRRRRR#.",
            "################",
            ".......#D#......",
            ".......#D#......",
            ".......#D#......",
            ".......#D#......"
        ),
        PetProp.RAIN_DROPS_A to prop(
            0, 1,
            ".I.......I..........I.",
            ".I.......I..........I.",
            "....I.........I.......",
            "....I.........I.......",
            "..........I.......I...",
            "..........I.......I..."
        ),
        PetProp.RAIN_DROPS_B to prop(
            2, 1,
            "....I.........I.......",
            "....I.........I.......",
            ".I.......I..........I.",
            ".I.......I..........I.",
            "..............I......I",
            "..............I......I"
        ),
        PetProp.WIND_LEAVES_A to prop(
            2, 1,
            ".LL.................OO",
            "LL.................OO."
        ),
        PetProp.WIND_LEAVES_B to prop(
            5, 2,
            "...OO............LL...",
            "..OO............LL...."
        ),
        PetProp.WEATHER_LIGHTNING to prop(
            0, 18,
            "..YY..",
            ".YY...",
            "YYYY..",
            "..YY..",
            ".YY...",
            "Y....."
        ),
        PetProp.MINI_SNOWMAN_A to prop(
            15, 17,
            "..###..",
            ".#WWW#.",
            ".#W#W#.",
            "..#OO#.",
            ".#WWW#.",
            "#WWBWW#",
            "#WWWWW#",
            ".#####."
        ),
        PetProp.MINI_SNOWMAN_B to prop(
            14, 17,
            "..###..",
            ".#BBB#.",
            ".#WWW#.",
            ".#W#W#.",
            "..#OO#.",
            ".#WWW#.",
            "#WWBWW#",
            "#WWWWW#",
            ".#####."
        ),
        PetProp.WEATHER_BLUE_SCARF to prop(
            17, 4,
            ".##############.",
            "#BBBBIBBBBIBBBB#",
            ".#########BBBB#.",
            ".........#BIIB#.",
            ".........######."
        ),
        PetProp.HAND_FAN_A to prop(
            11, 18,
            ".####.",
            "#IBBI#",
            "#BIWB#",
            ".####.",
            "..#D#."
        ),
        PetProp.HAND_FAN_B to prop(
            12, 18,
            ".####.",
            "#BIWB#",
            "#IBBI#",
            ".####.",
            "..#D#."
        ),
        // v0.6.0 Daily Gifts (held clearly beside/above raised hand)
        PetProp.GIFT_FLOWER to prop(
            9, 17,
            "..###..",
            ".#RRR#.",
            "#RYYYR#",
            ".#RRR#.",
            "..#L#..",
            "..#LL#.",
            "..#L#..",
            "..###.."
        ),
        PetProp.GIFT_BLUE_STONE to prop(
            11, 17,
            "..###..",
            ".#III#.",
            "#IWWBI#",
            "#IBBBI#",
            ".#BBB#.",
            "..###.."
        ),
        PetProp.GIFT_PAPER_BOAT to prop(
            11, 16,
            "...##...",
            "..#WW#..",
            ".#WWWW#.",
            "########",
            "#SSSSSS#",
            ".######."
        ),
        PetProp.GIFT_CLOVER to prop(
            10, 17,
            ".##.##.",
            "#LL#LL#",
            ".##L##.",
            "#LL#LL#",
            ".##L##.",
            "...L..."
        ),
        PetProp.GIFT_GOLD_STAR to prop(
            10, 17,
            "...#...",
            "..#Y#..",
            "###Y###",
            "#YYYYY#",
            ".#YYY#.",
            "#Y#.#Y#",
            "##...##"
        ),
        // v0.6.0 Portal & Ladybug
        PetProp.PORTAL_FLASH to prop(
            8, 0,
            "..I...",
            ".IYI..",
            "IYYWI.",
            ".IYI..",
            "..I..."
        ),
        PetProp.PORTAL_UFO_EMERGE to prop(
            0, 0,
            "..#####..",
            ".#GGGGG#.",
            "#########",
            ".#I#I#I#.",
            "..I...I..",
            "...I.I..."
        ),
        PetProp.PORTAL_UFO_RETREAT to prop(
            1, 0,
            ".####.",
            "#GGGG#",
            "######"
        ),
        PetProp.PORTAL_MYSTERY_DUCK to prop(
            12, 17,
            "..###.",
            ".#YYY#",
            "#YY#YO",
            ".#YYY#",
            "..###."
        ),
        PetProp.LADYBUG_NEAR to prop(
            20, 17,
            ".####.",
            "#R#R#R",
            "#RRRR#",
            ".####."
        ),
        PetProp.LADYBUG_HOP to prop(
            14, 18,
            ".####.",
            "#R#R#R",
            "#RRRR#",
            ".####."
        ),
        // v0.7.0 Aktiver Mitbewohner Props
        PetProp.FLASHLIGHT_CONE_A to prop(
            12, 16,
            ".....###",
            "....#YYY",
            ".####YYY",
            "#GGG#YYY",
            ".####YYY",
            "....#YYY",
            ".....###"
        ),
        PetProp.FLASHLIGHT_CONE_B to prop(
            11, 16,
            "....####",
            "...#YYWY",
            "..#YYYYY",
            ".####YYY",
            "#GGG#YYY",
            ".####YYY",
            "..#YYYYY",
            "....####"
        ),
        PetProp.ASTRONAUT_HELMET to prop(
            4, 1,
            ".....############.....",
            "...##IIIIIIIIIIII##...",
            "..#II............II#..",
            ".#I.WW............II#.",
            "#I..W..............II#",
            "#I..................I#",
            "#I..................I#",
            "#I..................I#",
            "#I..................I#",
            "#I..................I#",
            "#I..................I#",
            "#I..................I#",
            ".#GGGGGGGGGGGGGGGGGG#.",
            "..##################.."
        ),
        PetProp.HEADPHONES_OFF to prop(
            12, 16,
            "..####..",
            ".#GGGG#.",
            "#G#..#G#",
            "#BI..IB#",
            "#BB..BB#",
            ".##..##."
        ),
        PetProp.RETRO_PHONE_A to prop(
            12, 16,
            ".######.",
            "#RRWWWR#",
            ".#.##.#.",
            ".#RRRR#.",
            "#RWWWW#.",
            "#######."
        ),
        PetProp.RETRO_PHONE_B to prop(
            11, 16,
            "#.####.#",
            ".######.",
            "#RRWWWR#",
            ".#.##.#.",
            ".#RRRR#.",
            "#######."
        ),
        PetProp.COPY_NOTE_AIR to prop(
            4, 16,
            ".#####.",
            "#WWWWW#",
            "#WBBBW#",
            "#WBBBW#",
            ".#####."
        ),
        PetProp.COPY_NOTE_HOLD to prop(
            12, 17,
            ".#####.",
            "#WWWWW#",
            "#WBBBW#",
            "#WWWWW#",
            ".#####."
        ),
        PetProp.COPY_NOTE_DROP to prop(
            18, 17,
            ".#####.",
            "#WWWWW#",
            "#WBBBW#",
            ".#####."
        ),
        PetProp.EXPLORER_HAT to prop(
            2, 2,
            "......########......",
            "....##LLLLLLLL##....",
            "....#LLLLLLLLLL#....",
            ".###DDDDDDDDDDDD###.",
            "####################"
        ),
        PetProp.BED_HEAD to prop(
            2, 5,
            "..##......##..",
            ".#WW##..##WW#.",
            "..#WWWWWWWW#..",
            "...########..."
        ),
        PetProp.HAMSTER_WHEEL_A to prop(
            12, 15,
            "..#####..",
            ".#GGGGG#.",
            "#GYW#WYG#",
            "#GWW#WWG#",
            "#G##Y##G#",
            "#GWW#WWG#",
            "#GYW#WYG#",
            ".#GGGGG#.",
            "..#...#..",
            ".#######."
        ),
        PetProp.HAMSTER_WHEEL_B to prop(
            12, 15,
            "..#####..",
            ".#GGGGG#.",
            "#GWW#WWG#",
            "#GY#Y#YG#",
            "#G##W##G#",
            "#GY#Y#YG#",
            "#GWW#WWG#",
            ".#GGGGG#.",
            "..#...#..",
            ".#######."
        ),
        PetProp.PIXEL_ERASER to prop(
            13, 16,
            ".####.",
            "#CCBB#",
            "#RRII#",
            ".####.",
            "S..S.."
        ),
        PetProp.BOOK_PAGE_FLIP to prop(
            14, 15,
            "...###..",
            "..#WW#..",
            ".#W#WW#.",
            "#WW#WWB#",
            "#BB#BBB#",
            ".######."
        ),
        PetProp.PAPER_LETTER_FOLD to prop(
            14, 16,
            ".#####.",
            "#W#R#W#",
            "#WS#SW#",
            "#WWWWW#",
            ".#####."
        ),
        PetProp.PAPER_LETTER_SEND to prop(
            16, 17,
            "I......",
            ".#####.",
            "#W#R#W#",
            "#WWWWW#",
            ".#####.",
            "...S..."
        )
    )
}
