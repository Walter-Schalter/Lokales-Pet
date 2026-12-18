package com.pixelpet.companion.sprites

import com.pixelpet.companion.engine.HomeItemKind

/**
 * Tiny pixel sprites for the collected home items (roadmap point 4, "Eigenes Zuhause").
 * Each sprite is exactly [HomeItemKind.widthPx] wide and at most [MAX_HEIGHT] rows high; the last
 * row always touches the floor. Characters use the shared [PetPalette.charToColor] mapping.
 */
object HomeItemSprites {
    const val MAX_HEIGHT = 4

    /** One opaque pixel, relative to the item's bottom-left corner (dy counts upwards from the floor row). */
    data class Pixel(val dx: Int, val dyFromFloor: Int, val ch: Char)

    private val ROWS: Map<HomeItemKind, List<String>> = mapOf(
        HomeItemKind.PEBBLE to listOf(".G.", "GGG"),
        HomeItemKind.LEAF to listOf("..L", ".LL", "LD."),
        HomeItemKind.BUTTON to listOf("RRR", "R#R", "RRR"),
        HomeItemKind.FEATHER to listOf(".I", "WI", "W.", "D."),
        HomeItemKind.ACORN to listOf(".D.", "DDD", "OOO", ".O."),
        HomeItemKind.SHELL to listOf(".CC.", "CWWC", "CCCC"),
        HomeItemKind.FLOWER to listOf("Y.Y", ".R.", "YLY", ".L."),
        HomeItemKind.MARBLE to listOf("IB", "BB"),
        HomeItemKind.MUSHROOM to listOf("RWR", "RRR", ".W."),
        HomeItemKind.COIN to listOf(".Y.", "YOY", ".Y."),
        HomeItemKind.KEY to listOf("YY..", "Y#YY", "YY.Y"),
        HomeItemKind.STAR_SHARD to listOf(".Y.", "YWY", ".Y."),
    )

    fun rows(kind: HomeItemKind): List<String> = ROWS.getValue(kind)

    private val PIXELS: Map<HomeItemKind, List<Pixel>> by lazy { HomeItemKind.entries.associateWith { buildPixels(it) } }

    /** Opaque pixels of [kind], ready for `drawRect` in the zone overlay (cached, no allocation per frame). */
    fun pixels(kind: HomeItemKind): List<Pixel> = PIXELS.getValue(kind)

    private fun buildPixels(kind: HomeItemKind): List<Pixel> {
        val rows = rows(kind)
        val out = ArrayList<Pixel>()
        rows.forEachIndexed { r, row ->
            row.forEachIndexed { c, ch -> if (ch != '.') out += Pixel(c, rows.size - 1 - r, ch) }
        }
        return out
    }
}
