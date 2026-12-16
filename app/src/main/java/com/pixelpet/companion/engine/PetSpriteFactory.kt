package com.pixelpet.companion.engine

import android.graphics.Bitmap
import android.graphics.Color

/**
 * Abstraction for sprite frames so Phase 2 can swap procedural placeholders
 * for sprite-sheet atlases without touching [com.pixelpet.companion.ui.PetView].
 */
interface PetSpriteProvider {
    fun getBitmap(frame: PetSpriteFrame): Bitmap
    fun release()
}

/**
 * Generates crisp 16x16 procedural pixel-art bitmaps directly in code with zero external PNG assets.
 * Bottom-most paws of standing/sitting frames sit on row 15 so `y = ledge.top - petSizePx` aligns flush.
 */
class ProceduralPetSpriteProvider : PetSpriteProvider {

    private val cache = HashMap<PetSpriteFrame, Bitmap>(PetSpriteFrame.entries.size)

    override fun getBitmap(frame: PetSpriteFrame): Bitmap {
        return cache.getOrPut(frame) {
            buildBitmap(SPRITE_GRIDS.getValue(frame))
        }
    }

    override fun release() {
        cache.values.forEach { bitmap ->
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
        cache.clear()
    }

    private fun buildBitmap(rows: List<String>): Bitmap {
        val bitmap = Bitmap.createBitmap(GRID_SIZE, GRID_SIZE, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(GRID_SIZE * GRID_SIZE)
        for (y in 0 until GRID_SIZE) {
            val row = rows[y]
            for (x in 0 until GRID_SIZE) {
                pixels[y * GRID_SIZE + x] = PALETTE[row[x]] ?: Color.TRANSPARENT
            }
        }
        bitmap.setPixels(pixels, 0, GRID_SIZE, 0, 0, GRID_SIZE, GRID_SIZE)
        return bitmap
    }

    companion object {
        const val GRID_SIZE = 16

        internal val PALETTE: Map<Char, Int> = mapOf(
            '.' to Color.TRANSPARENT,
            '#' to 0xFF181A24.toInt(), // Crisp dark outline
            'O' to 0xFFFF9F43.toInt(), // Warm amber fur
            'H' to 0xFFFFBE76.toInt(), // Light amber highlight
            'C' to 0xFFFFF5E4.toInt(), // Cream belly / snout
            'E' to 0xFF14161F.toInt(), // Eye dark
            'W' to 0xFFFFFFFF.toInt(), // Eye highlight
            'P' to 0xFFFF6B81.toInt(), // Rosy cheek
        )

        // All frames face RIGHT by default; PetView flips horizontally for LEFT.
        internal val SPRITE_GRIDS: Map<PetSpriteFrame, List<String>> = mapOf(
            PetSpriteFrame.IDLE to listOf(
                "..##........##..",
                ".#OH#......#HO#.",
                ".#OOH######HOO#.",
                ".#OOOHHHHHHOOO#.",
                "#OOOOOOOOOOOOOO#",
                "#OOWEOOOOOOWEOO#",
                "#OOEEOOOOOOEEOO#",
                "#OPOOCCCCCCOOOP#",
                ".#OOCCCCCCCCOO#.",
                ".#OOCCCCCCCCOO#.",
                "##OOCCCCCCCCOO#.",
                "#O##OOOOOOOOOO#.",
                ".#..#OOOOOOOO#..",
                "....#OO##OO##...",
                "....#CC##CC#....",
                "....########....",
            ),
            PetSpriteFrame.WALK_1 to listOf(
                "..##........##..",
                ".#OH#......#HO#.",
                ".#OOH######HOO#.",
                ".#OOOHHHHHHOOO#.",
                "#OOOOOOOOOOOOOO#",
                "#OOWEOOOOOOWEOO#",
                "#OOEEOOOOOOEEOO#",
                "#OPOOCCCCCCOOOP#",
                ".#OOCCCCCCCCOO#.",
                ".#OOCCCCCCCCOO#.",
                "##OOCCCCCCCCOO#.",
                "#O##OOOOOOOOOO#.",
                ".#..#OOOOOOO#...",
                "...#OO#..#OO#...",
                "...#CC#..#CC#...",
                "...####..####...",
            ),
            PetSpriteFrame.WALK_2 to listOf(
                "................",
                "..##........##..",
                ".#OH#......#HO#.",
                ".#OOH######HOO#.",
                ".#OOOHHHHHHOOO#.",
                "#OOOOOOOOOOOOOO#",
                "#OOWEOOOOOOWEOO#",
                "#OOEEOOOOOOEEOO#",
                "#OPOOCCCCCCOOOP#",
                ".#OOCCCCCCCCOO#.",
                "##OOCCCCCCCCOO#.",
                "#O##OOOOOOOOOO#.",
                ".#..#OOOOOOO#...",
                "....#OO##OO#....",
                "....#CC##CC#....",
                "....########....",
            ),
            PetSpriteFrame.FALL to listOf(
                ".##..........##.",
                "#OH#........#HO#",
                "#OOH########HOO#",
                ".#OOHHHHHHHHOO#.",
                "#OOOOOOOOOOOOOO#",
                "#OOWEOOOOOOWEOO#",
                "#OOEEOOOOOOEEOO#",
                "#OPOOCCCCCCOOOP#",
                "#OOOCCCCCCCCOOO#",
                ".#OOCCCCCCCCOO#.",
                ".#OOCCCCCCCCOO#.",
                "..##OOOOOOOO##..",
                "...#OO#..#OO#...",
                "...#CC#..#CC#...",
                "...####..####...",
                "................",
            ),
            PetSpriteFrame.DRAG to listOf(
                "..##........##..",
                ".#OH#......#HO#.",
                ".#OOH######HOO#.",
                ".#OOOHHHHHHOOO#.",
                "#OOOOOOOOOOOOOO#",
                "#OOWEOOOOOOWEOO#",
                "#OOEEOOOOOOEEOO#",
                "#OPOOCCCCCCOOOP#",
                ".#OOCCCCCCCCOO#.",
                ".#OOCCCCCCCCOO#.",
                "##OOCCCCCCCCOO#.",
                "#O##OOOOOOOO##..",
                ".#..#OO##OO#....",
                "....#OO##OO#....",
                "....#CC##CC#....",
                "....###..###....",
            ),
            PetSpriteFrame.SIT to listOf(
                "................",
                "..##........##..",
                ".#OH#......#HO#.",
                ".#OOH######HOO#.",
                ".#OOOHHHHHHOOO#.",
                "#OOOOOOOOOOOOOO#",
                "#OOWEOOOOOOWEOO#",
                "#OOEEOOOOOOEEOO#",
                "#OPOOCCCCCCOOOP#",
                ".#OOCCCCCCCCOO#.",
                "##OOCCCCCCCCOO#.",
                "#O##CCCCCCCCOO#.",
                ".#..#OOOOOOO#...",
                "...#CCOOOOOCC#..",
                "...#CC####CC#...",
                "...##########...",
            ),
        )
    }
}
