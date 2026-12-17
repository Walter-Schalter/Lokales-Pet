package com.pixelpet.companion.sprites

import com.pixelpet.companion.engine.PetEmote

/**
 * Modular 9x9 pixel speech bubbles displayed beside the companion's head.
 * Uses PetPalette cozy colors on warm cream fill (#FFFDF7) with #141414 outline.
 * Provides explicit left-tail and right-tail variants so inner glyphs never mirror when flipped.
 */
object EmoteSprites {

    const val EMOTE_SIZE = 9

    private data class EmoteTemplate(
        val leftTailRows: List<String>,
        val rightTailRows: List<String>
    )

    private fun bubble(
        r1: String,
        r2: String,
        r3: String,
        r4: String,
        r5: String
    ): EmoteTemplate {
        val top = ".#######."
        val left = listOf(top, r1, r2, r3, r4, r5, ".#WW####.", ".#W#.....", ".##......")
        val right = listOf(top, r1, r2, r3, r4, r5, ".####WW#.", ".....#W#.", "......##.")
        return EmoteTemplate(left, right)
    }

    private val TEMPLATES: Map<PetEmote, EmoteTemplate> = mapOf(
        PetEmote.HEART to bubble(
            "#WW#W#WW#",
            "#WRRWRRW#",
            "#WRRRRRW#",
            "#WWRRRWW#",
            "#WWWRWWW#"
        ),
        PetEmote.EXCLAMATION to bubble(
            "#WWWRWWW#",
            "#WWWRWWW#",
            "#WWWRWWW#",
            "#WWWWWWW#",
            "#WWWRWWW#"
        ),
        PetEmote.QUESTION to bubble(
            "#WWBBBWW#",
            "#WBWWWBW#",
            "#WWWWBBW#",
            "#WWWWWWW#",
            "#WWWBWWW#"
        ),
        PetEmote.MUSIC_NOTE to bubble(
            "#WWWBBBW#",
            "#WWWBWBW#",
            "#WWWBWWW#",
            "#WBBBWWW#",
            "#WWBBWWW#"
        ),
        PetEmote.ZZZ to bubble(
            "#WBBBBBW#",
            "#WWWWBWW#",
            "#WWWBWWW#",
            "#WWBWWWW#",
            "#WBBBBBW#"
        ),
        PetEmote.STAR to bubble(
            "#WWWYWWW#",
            "#WYYYYYW#",
            "#WWYYYWW#",
            "#WYYWYYW#",
            "#WYWWWYW#"
        ),
        PetEmote.DOTS to bubble(
            "#WWWWWWW#",
            "#WWWWWWW#",
            "#WGWGWGW#",
            "#WWWWWWW#",
            "#WWWWWWW#"
        ),
        PetEmote.INVITE_RPS to bubble(
            "#WBWWWBW#",
            "#WWBWBWW#",
            "#WWWGWWW#",
            "#WBBWBBW#",
            "#WBWWWBW#"
        ),
        PetEmote.INVITE_SNACK to bubble(
            "#WWWRWWW#",
            "#WOOOOOW#",
            "#WOOOOOW#",
            "#WWDDDWW#",
            "#WWDDDWW#"
        ),
        PetEmote.INVITE_BALL to bubble(
            "#WW###WW#",
            "#W#WRW#W#",
            "#W#RRR#W#",
            "#W#RBR#W#",
            "#WW###WW#"
        ),
        PetEmote.INVITE_ROCK to bubble(
            "#WWCCCWW#",
            "#WBWWWBW#",
            "#BWWBWWB#",
            "#WBWWWBW#",
            "#WWWWWWW#"
        )
    )

    fun rowsFor(emote: PetEmote, tailOnRight: Boolean): List<String> {
        val template = TEMPLATES[emote] ?: return emptyList()
        return if (tailOnRight) template.rightTailRows else template.leftTailRows
    }

    fun composeEmotePixels(emote: PetEmote, tailOnRight: Boolean): IntArray {
        val pixels = IntArray(EMOTE_SIZE * EMOTE_SIZE) { PetPalette.TRANSPARENT }
        val rows = rowsFor(emote, tailOnRight)
        for (y in 0 until EMOTE_SIZE) {
            val row = rows.getOrNull(y) ?: continue
            for (x in 0 until EMOTE_SIZE) {
                val ch = row.getOrNull(x) ?: continue
                val color = PetPalette.charToColor(ch)
                if (color != PetPalette.TRANSPARENT) {
                    pixels[y * EMOTE_SIZE + x] = color
                }
            }
        }
        return pixels
    }

    fun allDefinedEmotes(): Set<PetEmote> = TEMPLATES.keys
}
