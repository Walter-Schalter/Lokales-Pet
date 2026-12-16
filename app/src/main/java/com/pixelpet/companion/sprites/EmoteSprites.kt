package com.pixelpet.companion.sprites

import com.pixelpet.companion.engine.PetEmote

/**
 * Modular 9x9 monochrome 1-bit pixel speech bubbles displayed beside the companion's head.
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
            "#W#####W#",
            "#W#####W#",
            "#WW###WW#",
            "#WWW#WWW#"
        ),
        PetEmote.EXCLAMATION to bubble(
            "#WWW#WWW#",
            "#WWW#WWW#",
            "#WWW#WWW#",
            "#WWWWWWW#",
            "#WWW#WWW#"
        ),
        PetEmote.QUESTION to bubble(
            "#WW###WW#",
            "#W#WWW#W#",
            "#WWWW##W#",
            "#WWWWWWW#",
            "#WWW#WWW#"
        ),
        PetEmote.MUSIC_NOTE to bubble(
            "#WWW###W#",
            "#WWW#W#W#",
            "#WWW#WWW#",
            "#W###WWW#",
            "#WW##WWW#"
        ),
        PetEmote.ZZZ to bubble(
            "#W#####W#",
            "#WWWW#WW#",
            "#WWW#WWW#",
            "#WW#WWWW#",
            "#W#####W#"
        ),
        PetEmote.STAR to bubble(
            "#WWW#WWW#",
            "#W#####W#",
            "#WW###WW#",
            "#W##W##W#",
            "#W#WWW#W#"
        ),
        PetEmote.DOTS to bubble(
            "#WWWWWWW#",
            "#WWWWWWW#",
            "#W#W#W#W#",
            "#WWWWWWW#",
            "#WWWWWWW#"
        )
    )

    fun rowsFor(emote: PetEmote, tailOnRight: Boolean): List<String> {
        val template = TEMPLATES[emote] ?: return emptyList()
        return if (tailOnRight) template.rightTailRows else template.leftTailRows
    }

    fun composeEmotePixels(emote: PetEmote, tailOnRight: Boolean): IntArray {
        val pixels = IntArray(EMOTE_SIZE * EMOTE_SIZE) { SpritePalette.TRANSPARENT }
        val rows = rowsFor(emote, tailOnRight)
        for (y in 0 until EMOTE_SIZE) {
            val row = rows.getOrNull(y) ?: continue
            for (x in 0 until EMOTE_SIZE) {
                val ch = row.getOrNull(x) ?: continue
                pixels[y * EMOTE_SIZE + x] = when (ch) {
                    '#' -> SpritePalette.BLACK
                    'W' -> SpritePalette.WHITE
                    else -> SpritePalette.TRANSPARENT
                }
            }
        }
        return pixels
    }

    fun allDefinedEmotes(): Set<PetEmote> = TEMPLATES.keys
}
