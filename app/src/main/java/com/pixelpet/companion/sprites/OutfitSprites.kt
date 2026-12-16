package com.pixelpet.companion.sprites

import com.pixelpet.companion.engine.PetOutfit

/**
 * Modular daily, seasonal, and holiday outfit overlays drawn above the base silhouette & face.
 * Every overlay stays strictly inside 24x24 bounds and uses the monochrome outline style.
 */
object OutfitSprites {

    private fun outfit(
        slot: OutfitSlot,
        topRow: Int,
        leftCol: Int,
        vararg rows: String,
        tracksHeadOffset: Boolean = (slot == OutfitSlot.HEAD || slot == OutfitSlot.EYES)
    ): OutfitOverlay = OutfitOverlay(slot, topRow, leftCol, rows.toList(), tracksHeadOffset)

    val OVERLAYS: Map<PetOutfit, OutfitOverlay> = mapOf(
        PetOutfit.BASEBALL_CAP to outfit(
            OutfitSlot.HEAD,
            3, 5,
            "...#######....",
            "..#WWWWWWW#...",
            ".#WWWWWWWWW##.",
            ".#############"
        ),
        PetOutfit.BEANIE to outfit(
            OutfitSlot.HEAD,
            2, 6,
            ".....##.....",
            "...######...",
            "..#GGGGGG#..",
            ".#WWWWWWWW#.",
            ".##########."
        ),
        PetOutfit.NERD_GLASSES to outfit(
            OutfitSlot.EYES,
            10, 5,
            "..............",
            ".####....####.",
            ".#..######..#.",
            ".#..#....#..#.",
            ".####....####."
        ),
        PetOutfit.BOW_TIE to outfit(
            OutfitSlot.NECK,
            17, 7,
            "##....##",
            "#W####W#",
            "##....##"
        ),
        PetOutfit.HEAD_LEAF to outfit(
            OutfitSlot.HEAD,
            2, 9,
            "...###",
            "..#WW#",
            ".#WW#.",
            "..#...",
            "..#..."
        ),
        PetOutfit.BANDANA to outfit(
            OutfitSlot.HEAD,
            7, 4,
            ".##############.",
            "###GGGGGGGGGG###",
            "################"
        ),
        PetOutfit.SCARF to outfit(
            OutfitSlot.NECK,
            16, 4,
            ".##############.",
            "#GGGGGGGGGGGGGG#",
            ".########WWWW##.",
            ".........#GG#...",
            ".........####..."
        ),
        PetOutfit.SPRING_FLOWER to outfit(
            OutfitSlot.HEAD,
            2, 14,
            "..##...",
            ".#WW#..",
            "##GG##.",
            ".#WW#..",
            "..##..."
        ),
        PetOutfit.SUMMER_SUN_HAT to outfit(
            OutfitSlot.HEAD,
            2, 2,
            "......########......",
            ".....#WWWWWWWW#.....",
            ".....#GGGGGGGG#.....",
            ".##################.",
            "####################"
        ),
        PetOutfit.SUMMER_SUNGLASSES to outfit(
            OutfitSlot.EYES,
            10, 5,
            "..............",
            "##############",
            ".#####..#####.",
            "..###....###..",
            ".............."
        ),
        PetOutfit.WINTER_KNIT_HAT_SCARF to outfit(
            OutfitSlot.HEAD,
            2, 4,
            ".......##.......",
            ".....######.....",
            "....#WWWWWW#....",
            "...#GGGGGGGG#...",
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
            ".##############.",
            "#GGGGGGGGGGGGGG#",
            ".########WW####.",
            ".........##....."
        ),
        PetOutfit.PARTY_HAT to outfit(
            OutfitSlot.HEAD,
            0, 8,
            "...##...",
            "..#WW#..",
            "..#GG#..",
            ".#WWWW#.",
            ".#GGGG#.",
            "#WWWWWW#",
            "########"
        ),
        PetOutfit.SANTA_HAT to outfit(
            OutfitSlot.HEAD,
            0, 5,
            "......######..",
            ".....#GGGGGG#.",
            "....#GGGGGG##.",
            "...#GGGGGGG#..",
            "..#WWWWWWWW#..",
            ".###########.."
        ),
        PetOutfit.HALLOWEEN_WITCH_HAT to outfit(
            OutfitSlot.HEAD,
            0, 3,
            "........###.......",
            ".......#GGG#......",
            "......#GGGGG#.....",
            ".....#WWWWWWW#....",
            ".################.",
            "##################"
        ),
        PetOutfit.HALLOWEEN_GHOST_SHEET to outfit(
            OutfitSlot.BODY,
            5, 3,
            "...##........##...",
            "..#WW#......#WW#..",
            "..#WWW######WWW#..",
            ".#WWWWWWWWWWWWWW#.",
            ".#WWWWWWWWWWWWWW#.",
            ".#W............W#.",
            ".#W............W#.",
            ".#W............W#.",
            ".#W............W#.",
            ".#W............W#.",
            ".#W............W#.",
            ".#SWWWWWWWWWWWWS#.",
            ".#WWWWWWWWWWWWWW#.",
            ".#WWWWWWWWWWWWWW#.",
            ".#WWWWWWWWWWWWWW#.",
            ".#WW#WWWWWWWW#WW#.",
            ".#WW##WW##WW##WW#.",
            ".###..##..##..###."
        ),
        PetOutfit.VALENTINE_HEARTS to outfit(
            OutfitSlot.HEAD,
            0, 4,
            ".##.##....##.##.",
            "#WW#WW#..#WW#WW#",
            ".#WWW#....#WWW#.",
            "..###......###.."
        ),
        PetOutfit.APRIL_FOOLS_MUSTACHE to outfit(
            OutfitSlot.EYES,
            13, 6,
            "..###..###..",
            ".#WW####WW#.",
            "####....####"
        ),
        PetOutfit.EASTER_BUNNY_EARS to outfit(
            OutfitSlot.HEAD,
            0, 5,
            ".###......###.",
            "#WWW#....#WWW#",
            "#WGW#....#WGW#",
            "#WGW#....#WGW#",
            "#WWW#....#WWW#",
            ".###......###."
        )
    )
}
