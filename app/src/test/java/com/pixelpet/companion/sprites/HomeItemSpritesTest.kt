package com.pixelpet.companion.sprites

import com.pixelpet.companion.engine.HomeItemKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeItemSpritesTest {
    private val allowed = setOf('.', '#', 'W', 'S', 'B', 'I', 'R', 'C', 'L', 'Y', 'O', 'D', 'G')

    @Test
    fun everyKindHasSpriteWithMatchingWidth() {
        for (kind in HomeItemKind.values()) {
            val rows = HomeItemSprites.rows(kind)
            assertTrue("$kind height", rows.size in 1..HomeItemSprites.MAX_HEIGHT)
            rows.forEach { assertEquals("$kind width", kind.widthPx, it.length) }
            assertTrue("$kind chars", rows.joinToString("").all { it in allowed })
        }
    }

    @Test
    fun spritesStandOnTheFloor() {
        for (kind in HomeItemKind.values()) {
            val px = HomeItemSprites.pixels(kind)
            assertTrue("$kind empty", px.isNotEmpty())
            assertTrue("$kind floating", px.any { it.dyFromFloor == 0 })
            assertTrue(px.all { it.dx in 0 until kind.widthPx && it.ch != '.' })
        }
    }
}
