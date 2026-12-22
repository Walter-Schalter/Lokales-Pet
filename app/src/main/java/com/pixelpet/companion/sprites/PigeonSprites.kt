package com.pixelpet.companion.sprites

import com.pixelpet.companion.engine.PigeonFrame

/** Idea 10: the pigeon that rarely lands on the balcony rail, facing right. Bottom row = its feet. */
object PigeonSprites {
    const val WIDTH = 11
    const val HEIGHT = 9

    private val FRAMES: Map<PigeonFrame, List<String>> = mapOf(
        PigeonFrame.SIT to listOf(
            "......###..",
            ".....#GGG#.",
            ".....#GWGO#",
            ".....#GGG#.",
            "..###LLL#..",
            "##GGGGSS#..",
            "#GGSSSSS#..",
            ".#######...",
            "...O.O....."
        ),
        PigeonFrame.PECK to listOf(
            "...........",
            "...........",
            "..####.....",
            ".#GGGG###..",
            "#GGGGSSGG#.",
            "#GGSSSSWG#.",
            ".#SSSS#GGO.",
            "..####.##..",
            "...O.O....."
        ),
        PigeonFrame.FLY_A to listOf(
            ".##........",
            "#GG#.......",
            "#GGG#.###..",
            ".#GGG#GGG#.",
            "..#GGGGWGO#",
            "###GGSSGG#.",
            "#GGSSSS##..",
            ".######....",
            "..........."
        ),
        PigeonFrame.FLY_B to listOf(
            "...........",
            "......###..",
            ".....#GGG#.",
            "###..#GWGO#",
            "#GG##SSGG#.",
            ".#GGGGSS#..",
            ".#GGGG##...",
            "#GG##......",
            ".##........"
        )
    )

    fun rows(frame: PigeonFrame): List<String> = FRAMES.getValue(frame)
}
