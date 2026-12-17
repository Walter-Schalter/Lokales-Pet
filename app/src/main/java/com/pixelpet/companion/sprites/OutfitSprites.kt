package com.pixelpet.companion.sprites

import com.pixelpet.companion.engine.PetOutfit

/**
 * Modular daily, seasonal, and holiday outfit overlays drawn in cozy PetPalette colors.
 * Headwear sits strictly 1-2+ pixels above eyes (clean forehead clearance); neckwear sits
 * cleanly on the neck transition (rows 17-20) without covering mouth or blush.
 */
object OutfitSprites {

    private fun outfit(
        slot: OutfitSlot,
        topRow: Int,
        leftCol: Int,
        vararg rows: String,
        tracksHeadOffset: Boolean = (slot == OutfitSlot.HEAD || slot == OutfitSlot.EYES || slot == OutfitSlot.NECK)
    ): OutfitOverlay = OutfitOverlay(slot, topRow, leftCol, rows.toList(), tracksHeadOffset)

    val OVERLAYS: Map<PetOutfit, OutfitOverlay> = mapOf(
        PetOutfit.BASEBALL_CAP to outfit(
            OutfitSlot.HEAD,
            4, 4,
            "...########.....",
            "..#BBBBBBBB#....",
            ".#BBIIBBBBBB#...",
            ".##############."
        ),
        PetOutfit.BEANIE to outfit(
            OutfitSlot.HEAD,
            2, 6,
            ".....##.....",
            "...######...",
            "..#BBBBBB#..",
            ".#BBBBBBBB#.",
            ".#IIIIIIII#.",
            ".##########."
        ),
        PetOutfit.NERD_GLASSES to outfit(
            OutfitSlot.EYES,
            10, 5,
            ".####....####.",
            "#I...####I...#",
            "#....#..#....#",
            ".####....####."
        ),
        PetOutfit.BOW_TIE to outfit(
            OutfitSlot.NECK,
            17, 8,
            "##....##",
            "#R####R#",
            "##....##"
        ),
        PetOutfit.HEAD_LEAF to outfit(
            OutfitSlot.HEAD,
            1, 9,
            "...###",
            "..#LL#",
            ".#LL#.",
            "..##..",
            "...#..",
            "...#.."
        ),
        PetOutfit.BANDANA to outfit(
            OutfitSlot.HEAD,
            6, 4,
            "..############..",
            ".#RRRRRRRRRRRR#.",
            "################"
        ),
        PetOutfit.SCARF to outfit(
            OutfitSlot.NECK,
            17, 4,
            ".##############.",
            "#BBBBIBBBBIBBBB#",
            ".#########BBBB#.",
            ".........#BIIB#.",
            ".........######."
        ),
        PetOutfit.SPRING_FLOWER to outfit(
            OutfitSlot.HEAD,
            2, 13,
            "..##...",
            ".#CC#..",
            "##YY##.",
            ".#CC#..",
            "..##..."
        ),
        PetOutfit.SUMMER_SUN_HAT to outfit(
            OutfitSlot.HEAD,
            3, 2,
            "......########......",
            ".....#YYYYYYYY#.....",
            ".....#RRRRRRRR#.....",
            ".##################.",
            "####################"
        ),
        PetOutfit.SUMMER_SUNGLASSES to outfit(
            OutfitSlot.EYES,
            10, 5,
            "..............",
            "##############",
            ".#BI##..##BI#.",
            "..###....###.."
        ),
        PetOutfit.WINTER_KNIT_HAT_SCARF to outfit(
            OutfitSlot.HEAD,
            2, 4,
            ".......##.......",
            ".....######.....",
            "....#BBBBBB#....",
            "...#BIIIIIIB#...",
            "...##########...",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            ".##############.",
            "#BBBBIBBBBIBBBB#",
            ".#########BBBB#.",
            ".........#BIIB#.",
            ".........######."
        ),
        PetOutfit.PARTY_HAT to outfit(
            OutfitSlot.HEAD,
            0, 8,
            "...##...",
            "..#YY#..",
            "..#RR#..",
            ".#YYYY#.",
            ".#RRRR#.",
            "#YYYYYY#",
            "########"
        ),
        PetOutfit.SANTA_HAT to outfit(
            OutfitSlot.HEAD,
            1, 5,
            "......#####...",
            ".....#RRRRR##.",
            "....#RRRRRR#W#",
            "...#RRRRRRR##.",
            "..#WWWWWWWW#..",
            "..##########.."
        ),
        PetOutfit.HALLOWEEN_WITCH_HAT to outfit(
            OutfitSlot.HEAD,
            1, 3,
            "........###.......",
            ".......#GGG#......",
            "......#GGGGG#.....",
            ".....#GGGGGGG#....",
            ".....#OOOOOOO#....",
            ".################.",
            "##################"
        ),
        PetOutfit.HALLOWEEN_GHOST_SHEET to outfit(
            OutfitSlot.BODY,
            6, 2,
            "....############....",
            "..##WWWWWWWWWWWW##..",
            ".#WWWWWWWWWWWWWWWW#.",
            "#WWWWWWWWWWWWWWWWWW#",
            "#WW..............WW#",
            "#WW..............WW#",
            "#WW..............WW#",
            "#WW..............WW#",
            "#WW..............WW#",
            "#WW..............WW#",
            ".#SWWWWWWWWWWWWWWS#.",
            "..#WWWWWWWWWWWWWW#..",
            "..#WWWWWWWWWWWWWW#..",
            "..#WWWWWWWWWWWWWW#..",
            "..#SSWWWWWWWWWWSS#..",
            "..#WW#WWWWWWWW#WW#..",
            "..#WW##WW##WW##WW#..",
            "..###..##..##..###.."
        ),
        PetOutfit.VALENTINE_HEARTS to outfit(
            OutfitSlot.HEAD,
            1, 4,
            ".##.##....##.##.",
            "#RR#RR#..#RR#RR#",
            ".#RRR#....#RRR#.",
            "..###......###.."
        ),
        PetOutfit.APRIL_FOOLS_MUSTACHE to outfit(
            OutfitSlot.EYES,
            13, 6,
            "..###..###..",
            ".#DD####DD#.",
            "####....####"
        ),
        PetOutfit.EASTER_BUNNY_EARS to outfit(
            OutfitSlot.HEAD,
            0, 5,
            ".###......###.",
            "#WWW#....#WWW#",
            "#WCW#....#WCW#",
            "#WCW#....#WCW#",
            "#WWW#....#WWW#",
            ".###......###."
        )
    )

    val BLUETOOTH_HEADPHONES_FULL: OutfitOverlay = OutfitOverlay(
        slot = OutfitSlot.HEAD,
        topRow = 5,
        leftCol = 0,
        rows = listOf(
            ".....##############.....",
            "...##GGGGGGGGGGGGGG##...",
            "..#G#..............#G#..",
            ".#G#................#G#.",
            ".#G#................#G#.",
            "####................####",
            "#BI#................#IB#",
            "#BI#................#IB#",
            "#BB#................#BB#",
            "###..................###"
        ),
        tracksHeadOffset = true
    )

    val BLUETOOTH_HEADPHONES_EARCUPS_ONLY: OutfitOverlay = OutfitOverlay(
        slot = OutfitSlot.HEAD,
        topRow = 10,
        leftCol = 0,
        rows = listOf(
            "####................####",
            "#BI#................#IB#",
            "#BI#................#IB#",
            "#BB#................#BB#",
            "###..................###"
        ),
        tracksHeadOffset = true
    )
}
