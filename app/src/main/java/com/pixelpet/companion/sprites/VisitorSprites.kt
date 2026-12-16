package com.pixelpet.companion.sprites

import com.pixelpet.companion.engine.VisitorFrame
import com.pixelpet.companion.engine.VisitorKind

/**
 * Tiny 7x7 cozy pixel sprites for the occasional Mini-Visitor (Chick & Kitten)
 * using PetPalette colors with crisp #141414 outlines.
 */
object VisitorSprites {

    const val VISITOR_SIZE = 7

    private val CHICK_FRAMES: Map<VisitorFrame, List<String>> = mapOf(
        VisitorFrame.IDLE to listOf(
            "..###..",
            ".#YYY#.",
            "#Y#Y#Y#",
            "#YYOYY#",
            ".#YYY#.",
            ".#YYY#.",
            "..#.#.."
        ),
        VisitorFrame.MOVE_A to listOf(
            ".###...",
            "#YYY#..",
            "#Y#Y#Y#",
            "#YYOYY#",
            ".#YYY#.",
            ".#YYY#.",
            ".#...#."
        ),
        VisitorFrame.MOVE_B to listOf(
            ".......",
            "..###..",
            ".#YYY#.",
            "#Y#Y#Y#",
            "#YYOYY#",
            ".#YYY#.",
            "..###.."
        ),
        VisitorFrame.SLEEP to listOf(
            ".......",
            ".......",
            "..###..",
            ".#YYY#.",
            "#YYYYY#",
            "#YOY#Y#",
            ".#####."
        ),
        VisitorFrame.WAVE to listOf(
            "..###..",
            ".#YYY#.",
            "#Y#Y#Y#",
            "##YOYY#",
            "#.#YY#.",
            "..#YY#.",
            "..#.#.."
        )
    )

    private val KITTEN_FRAMES: Map<VisitorFrame, List<String>> = mapOf(
        VisitorFrame.IDLE to listOf(
            ".#...#.",
            "#G###G#",
            "#G#W#G#",
            "#GWCWG#",
            ".#WWW#.",
            ".#GGG#.",
            ".##.##."
        ),
        VisitorFrame.MOVE_A to listOf(
            ".#...#.",
            "#G###G#",
            "#G#W#G#",
            "#GWCWG#",
            ".#WWW#.",
            "##GGG#.",
            ".#...#."
        ),
        VisitorFrame.MOVE_B to listOf(
            ".......",
            ".#...#.",
            "#G###G#",
            "#G#W#G#",
            "#GWCWG#",
            ".#WWW#.",
            ".#####."
        ),
        VisitorFrame.SLEEP to listOf(
            ".......",
            ".......",
            ".#...#.",
            "#G###G#",
            "#GGWGG#",
            "#G#W#G#",
            ".#####."
        ),
        VisitorFrame.WAVE to listOf(
            ".#...#.",
            "#G###G#",
            "#G#W#G#",
            "##WCWG#",
            "#.#WW#.",
            "..#GG#.",
            ".##.##."
        )
    )

    fun rowsFor(kind: VisitorKind, frame: VisitorFrame): List<String> = when (kind) {
        VisitorKind.CHICK -> CHICK_FRAMES[frame] ?: CHICK_FRAMES.getValue(VisitorFrame.IDLE)
        VisitorKind.KITTEN -> KITTEN_FRAMES[frame] ?: KITTEN_FRAMES.getValue(VisitorFrame.IDLE)
    }

    fun composeVisitorPixels(kind: VisitorKind, frame: VisitorFrame): IntArray {
        val pixels = IntArray(VISITOR_SIZE * VISITOR_SIZE) { PetPalette.TRANSPARENT }
        val rows = rowsFor(kind, frame)
        for (y in 0 until VISITOR_SIZE) {
            val row = rows.getOrNull(y) ?: continue
            for (x in 0 until VISITOR_SIZE) {
                val ch = row.getOrNull(x) ?: continue
                val color = PetPalette.charToColor(ch)
                if (color != PetPalette.TRANSPARENT) {
                    pixels[y * VISITOR_SIZE + x] = color
                }
            }
        }
        return pixels
    }
}
