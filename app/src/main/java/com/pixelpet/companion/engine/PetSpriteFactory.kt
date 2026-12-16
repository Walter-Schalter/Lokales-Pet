package com.pixelpet.companion.engine

import android.graphics.Bitmap
import android.graphics.Color

/**
 * Abstraction for sprite frames so [com.pixelpet.companion.ui.PetView] renders any
 * [PetAppearance] (body pose + facial expression) crisply without anti-aliasing.
 */
interface PetSpriteProvider {
    fun getBitmap(appearance: PetAppearance): Bitmap
    fun release()
}

data class BodyLayer(
    val grid: List<String>,
    val faceAnchorX: Int,
    val faceAnchorY: Int,
)

/**
 * Two-layer 24x24 pixel-art renderer for the minimalist black-and-white Micro-Companion:
 * - Layer 1: Body pose silhouette (#FFFFFF fill, #D8D8D8 shading, 1px #000000 outline)
 * - Layer 2: Expressive 12x6 face layer (eyes, blink, mouth, blush) composited at the pose's face anchor
 * - Optional Layer 3: Crisp Zzz indicator when sleeping/sleepy
 *
 * Grounded poses place their bottom contact pixels on row 23 so `y = ledge.top - petSizePx`
 * aligns flush on top of detected text input ledges.
 */
class MicroCompanionSpriteProvider : PetSpriteProvider {

    private val cache = HashMap<PetAppearance, Bitmap>()

    override fun getBitmap(appearance: PetAppearance): Bitmap {
        return cache.getOrPut(appearance) {
            val pixels = composePixels(appearance)
            val bitmap = Bitmap.createBitmap(GRID_SIZE, GRID_SIZE, Bitmap.Config.ARGB_8888)
            bitmap.setPixels(pixels, 0, GRID_SIZE, 0, 0, GRID_SIZE, GRID_SIZE)
            bitmap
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

    companion object {
        const val GRID_SIZE = 24
        const val FACE_WIDTH = 12
        const val FACE_HEIGHT = 6
        private const val ZZZ_X = 15
        private const val ZZZ_Y = 0
        private const val ZZZ_WIDTH = 9
        private const val ZZZ_HEIGHT = 9

        internal val PALETTE: Map<Char, Int> = mapOf(
            '.' to Color.TRANSPARENT,
            '#' to 0xFF000000.toInt(), // Continuous 1px black outline & facial features
            'W' to 0xFFFFFFFF.toInt(), // Pure white body & parachute
            'S' to 0xFFD8D8D8.toInt(), // Subtle light-gray shading
            'G' to 0xFFB0B0B0.toInt(), // Monochrome blush / book cover accent
        )

        internal fun composePixels(appearance: PetAppearance): IntArray {
            val pixels = IntArray(GRID_SIZE * GRID_SIZE)
            val body = BODY_LAYERS.getValue(appearance.pose)

            for (y in 0 until GRID_SIZE) {
                val row = body.grid[y]
                for (x in 0 until GRID_SIZE) {
                    pixels[y * GRID_SIZE + x] = PALETTE[row[x]] ?: Color.TRANSPARENT
                }
            }

            val faceGrid = if (appearance.isBlinking &&
                appearance.emotion != PetEmotion.SLEEPY &&
                appearance.emotion != PetEmotion.SURPRISED
            ) {
                BLINK_FACE_LAYER
            } else {
                FACE_LAYERS.getValue(appearance.emotion)
            }

            for (fy in 0 until FACE_HEIGHT) {
                val destY = body.faceAnchorY + fy
                if (destY !in 0 until GRID_SIZE) continue
                val faceRow = faceGrid[fy]
                for (fx in 0 until FACE_WIDTH) {
                    val ch = faceRow[fx]
                    if (ch == '.') continue
                    val destX = body.faceAnchorX + fx
                    if (destX !in 0 until GRID_SIZE) continue
                    pixels[destY * GRID_SIZE + destX] = PALETTE[ch] ?: Color.TRANSPARENT
                }
            }

            if (appearance.showZzz || appearance.emotion == PetEmotion.SLEEPY) {
                for (zy in 0 until ZZZ_HEIGHT) {
                    val destY = ZZZ_Y + zy
                    if (destY !in 0 until GRID_SIZE) continue
                    val zRow = ZZZ_OVERLAY_LAYER[zy]
                    for (zx in 0 until ZZZ_WIDTH) {
                        val ch = zRow[zx]
                        if (ch == '.') continue
                        val destX = ZZZ_X + zx
                        if (destX !in 0 until GRID_SIZE) continue
                        val idx = destY * GRID_SIZE + destX
                        if (ch == '#' || pixels[idx] == Color.TRANSPARENT) {
                            pixels[idx] = PALETTE[ch] ?: Color.TRANSPARENT
                        }
                    }
                }
            }

            return pixels
        }

        // Layer 1: Body poses (strictly 24x24). Faces sit inside interior W/S regions.
        internal val BODY_LAYERS: Map<PetPose, BodyLayer> = mapOf(
            PetPose.IDLE to BodyLayer(
                faceAnchorX = 6,
                faceAnchorY = 8,
                grid = listOf(
                    "........................",
                    "........................",
                    "........................",
                    "........########........",
                    "......##WWWWWWWW##......",
                    ".....#WWWWWWWWWWWWS#....",
                    "....#WWWWWWWWWWWWWWS#...",
                    "....#WWWWWWWWWWWWWWS#...",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "..##WWWWWWWWWWWWWWWWS##.",
                    ".#W#WWWWWWWWWWWWWWWWS#W#",
                    ".#W#WWWWWWWWWWWWWWWWS#W#",
                    ".#S#WWWWWWWWWWWWWWWWS#S#",
                    "..##WWWWWWWWWWWWWWWWS##.",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WSSSSSSSSSSSSSSSW#..",
                    "....###WWWW####WWWW###..",
                    "......#WWWW#..#WWWW#....",
                    "......#SSSS#..#SSSS#....",
                    "......######..######....",
                ),
            ),
            PetPose.HAPPY to BodyLayer(
                faceAnchorX = 6,
                faceAnchorY = 6,
                grid = listOf(
                    "........................",
                    "........########........",
                    "......##WWWWWWWW##......",
                    ".....#WWWWWWWWWWWWS#....",
                    "....#WWWWWWWWWWWWWWS#...",
                    "....#WWWWWWWWWWWWWWS#...",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    ".###WWWWWWWWWWWWWWWWS##.",
                    "#WW#WWWWWWWWWWWWWWWWS#W#",
                    "#WS#WWWWWWWWWWWWWWWWS#S#",
                    ".###WWWWWWWWWWWWWWWWS##.",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WSSSSSSSSSSSSSSSW#..",
                    "....###WWWW####WWWW###..",
                    ".....#WWWW#....#WWWW#...",
                    ".....#SSSS#....#SSSS#...",
                    ".....######....######...",
                    "........................",
                    "........................",
                    "........................",
                ),
            ),
            PetPose.WALK_1 to BodyLayer(
                faceAnchorX = 6,
                faceAnchorY = 8,
                grid = listOf(
                    "........................",
                    "........................",
                    "........................",
                    "........########........",
                    "......##WWWWWWWW##......",
                    ".....#WWWWWWWWWWWWS#....",
                    "....#WWWWWWWWWWWWWWS#...",
                    "....#WWWWWWWWWWWWWWS#...",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "..##WWWWWWWWWWWWWWWWS##.",
                    ".#W#WWWWWWWWWWWWWWWWS#W#",
                    ".#S#WWWWWWWWWWWWWWWWS#W#",
                    "..##WWWWWWWWWWWWWWWWS#S#",
                    "...#WWWWWWWWWWWWWWWWS##.",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WSSSSSSSSSSSSSSSW#..",
                    "....###WWWW####WWWW###..",
                    ".....#WWWW#....#WWWW#...",
                    "....#SSSS#......#SSSS#..",
                    "....######......######..",
                ),
            ),
            PetPose.WALK_2 to BodyLayer(
                faceAnchorX = 6,
                faceAnchorY = 7,
                grid = listOf(
                    "........................",
                    "........................",
                    "........########........",
                    "......##WWWWWWWW##......",
                    ".....#WWWWWWWWWWWWS#....",
                    "....#WWWWWWWWWWWWWWS#...",
                    "....#WWWWWWWWWWWWWWS#...",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "..##WWWWWWWWWWWWWWWWS##.",
                    ".#W#WWWWWWWWWWWWWWWWS#W#",
                    ".#W#WWWWWWWWWWWWWWWWS#W#",
                    ".#S#WWWWWWWWWWWWWWWWS#S#",
                    "..##WWWWWWWWWWWWWWWWS##.",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WSSSSSSSSSSSSSSSW#..",
                    "....###WWWW####WWWW###..",
                    "......#WWWW#..#WWWW#....",
                    "......#SSSS#..#SSSS#....",
                    "......######..######....",
                ),
            ),
            PetPose.WALK_3 to BodyLayer(
                faceAnchorX = 6,
                faceAnchorY = 8,
                grid = listOf(
                    "........................",
                    "........................",
                    "........................",
                    "........########........",
                    "......##WWWWWWWW##......",
                    ".....#WWWWWWWWWWWWS#....",
                    "....#WWWWWWWWWWWWWWS#...",
                    "....#WWWWWWWWWWWWWWS#...",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "..##WWWWWWWWWWWWWWWWS##.",
                    ".#W#WWWWWWWWWWWWWWWWS#W#",
                    ".#W#WWWWWWWWWWWWWWWWS#S#",
                    ".#S#WWWWWWWWWWWWWWWWS##.",
                    "..##WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WSSSSSSSSSSSSSSSW#..",
                    "....###WWWW####WWWW###..",
                    "......#WWWW#..#WWWW#....",
                    ".......#SSSS#..#SSSS#...",
                    ".......######..######...",
                ),
            ),
            PetPose.PEEKING to BodyLayer(
                faceAnchorX = 6,
                faceAnchorY = 14,
                grid = listOf(
                    "........................",
                    "........................",
                    "........................",
                    "........................",
                    "........................",
                    "........................",
                    "........................",
                    "........................",
                    "........................",
                    "........................",
                    "........########........",
                    "......##WWWWWWWW##......",
                    ".....#WWWWWWWWWWWWS#....",
                    "....#WWWWWWWWWWWWWWS#...",
                    "....#WWWWWWWWWWWWWWS#...",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "..###WWWWWWWWWWWWWW###..",
                    ".#WWW#WWWWWWWWWWWWS#WWW#",
                    ".#SSS#SSSSSSSSSSSSS#SSS#",
                    "########################",
                ),
            ),
            PetPose.SLEEPING to BodyLayer(
                faceAnchorX = 2,
                faceAnchorY = 15,
                grid = listOf(
                    "........................",
                    "........................",
                    "........................",
                    "........................",
                    "........................",
                    "........................",
                    "........................",
                    "........................",
                    "........................",
                    "........................",
                    "........................",
                    ".....#########..........",
                    "...##WWWWWWWWW##........",
                    "..#WWWWWWWWWWWWWS######.",
                    ".#WWWWWWWWWWWWWWWWWWWWS#",
                    ".#WWWWWWWWWWWWWWWWWWWWS#",
                    ".#WWWWWWWWWWWWWWWWWWWWS#",
                    ".#WWWWWWWWWWWWWWWWWWWWS#",
                    ".#WWWWWWWWWWWWWWWWWWWWS#",
                    ".#WWWWWWWWWWWWWWWWWWWWS#",
                    ".#WWWWWWWWWWWWWWWWWWWS##",
                    "..#WWWWWWWWWWWWWWSSSSS#.",
                    "..#SSSS##SSSSS###SSSS#..",
                    "..####################..",
                ),
            ),
            PetPose.FALLING to BodyLayer(
                faceAnchorX = 6,
                faceAnchorY = 12,
                grid = listOf(
                    ".......##########.......",
                    ".....##WWWWWWWWWWS##....",
                    "....#WWWWWW##WWWWWWS#...",
                    "...#WWWWW#WWWW#WWWWWS#..",
                    "...#WWWW#WWWWWW#WWWWS#..",
                    "...###################..",
                    "....#...............#...",
                    ".....#.............#....",
                    "......#.########.#......",
                    "......##WWWWWWWW##......",
                    ".....#WWWWWWWWWWWWS#....",
                    "....#WWWWWWWWWWWWWWS#...",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "..##WWWWWWWWWWWWWWWWS##.",
                    ".#W#WWWWWWWWWWWWWWWWS#W#",
                    ".#S#WWWWWWWWWWWWWWWWS#S#",
                    "..##WWWWWWWWWWWWWWWWS##.",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WSSSSSSSSSSSSSSSW#..",
                    "....###WWWW####WWWW###..",
                    ".....#WWWW#....#WWWW#...",
                    ".....#SSSS#....#SSSS#...",
                    ".....######....######...",
                    "........................",
                ),
            ),
            PetPose.READING to BodyLayer(
                faceAnchorX = 6,
                faceAnchorY = 8,
                grid = listOf(
                    "........................",
                    "........................",
                    "........................",
                    "........########........",
                    "......##WWWWWWWW##......",
                    ".....#WWWWWWWWWWWWS#....",
                    "....#WWWWWWWWWWWWWWS#...",
                    "....#WWWWWWWWWWWWWWS#...",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "..###WWWWWWWWWWWWWW###..",
                    ".#WW#G####WWWW####G#WW#.",
                    ".#WW#GWWWW#WW#WWWWG#WW#.",
                    ".#SS#GWWWW#WW#WWWWG#SS#.",
                    "..###GWWWW#WW#WWWWG###..",
                    "...#WGWWWW#WW#WWWWGW#...",
                    "...#WG####WWWW####GW#...",
                    "...#WGGGGGGGGGGGGGGW#...",
                    "....###WWWW####WWWW###..",
                    ".....#SSSS#....#SSSS#...",
                    ".....######....######...",
                ),
            ),
            PetPose.SHY to BodyLayer(
                faceAnchorX = 6,
                faceAnchorY = 8,
                grid = listOf(
                    "........................",
                    "........................",
                    "........................",
                    "........########........",
                    "......##WWWWWWWW##......",
                    ".....#WWWWWWWWWWWWS#....",
                    "....#WWWWWWWWWWWWWWS#...",
                    "....#WWWWWWWWWWWWWWS#...",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WW###WWWWWW###WWS#..",
                    "...#W#WWW#WWWW#WWW#WS#..",
                    "...#W#SSS#WWWW#SSS#WS#..",
                    "...#WW###WWWWWW###WWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WSSSSSSSSSSSSSSSW#..",
                    "....###WWWW####WWWW###..",
                    "......#WWWW#..#WWWW#....",
                    "......#SSSS#..#SSSS#....",
                    "......######..######....",
                ),
            ),
            PetPose.DRAGGING to BodyLayer(
                faceAnchorX = 6,
                faceAnchorY = 7,
                grid = listOf(
                    "........................",
                    "........................",
                    "........########........",
                    "......##WWWWWWWW##......",
                    ".....#WWWWWWWWWWWWS#....",
                    "....#WWWWWWWWWWWWWWS#...",
                    "....#WWWWWWWWWWWWWWS#...",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "..##WWWWWWWWWWWWWWWWS##.",
                    ".#W#WWWWWWWWWWWWWWWWS#W#",
                    ".#S#WWWWWWWWWWWWWWWWS#S#",
                    "..##WWWWWWWWWWWWWWWWS##.",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WWWWWWWWWWWWWWWWS#..",
                    "...#WSSSSSSSSSSSSSSSW#..",
                    "....###WWWW####WWWW###..",
                    ".....#WWWW#....#WWWW#...",
                    ".....#WWWW#....#WWWW#...",
                    ".....#SSSS#....#SSSS#...",
                    ".....######....######...",
                    "........................",
                ),
            ),
        )

        // Layer 2: Expressive faces (strictly 12x6, transparent background).
        internal val BLINK_FACE_LAYER: List<String> = listOf(
            "............",
            "............",
            ".##......##.",
            "....#..#....",
            ".....##.....",
            "............",
        )

        internal val FACE_LAYERS: Map<PetEmotion, List<String>> = mapOf(
            PetEmotion.IDLE to listOf(
                "............",
                ".W#......W#.",
                ".##......##.",
                "....#..#....",
                ".....##.....",
                "............",
            ),
            PetEmotion.HAPPY to listOf(
                "..#......#..",
                ".#.#....#.#.",
                "............",
                "....####....",
                ".....##.....",
                "............",
            ),
            PetEmotion.CURIOUS to listOf(
                ".W#.........",
                ".##......W#.",
                ".........##.",
                ".....##.....",
                "............",
                "............",
            ),
            PetEmotion.SURPRISED to listOf(
                ".###....###.",
                ".#W#....#W#.",
                ".###....###.",
                ".....##.....",
                ".....##.....",
                "............",
            ),
            PetEmotion.WINK to listOf(
                "............",
                ".W#......#..",
                ".##.....#.#.",
                "....#..#....",
                ".....##.....",
                "............",
            ),
            PetEmotion.SHY to listOf(
                "..#......#..",
                ".#.#....#.#.",
                "GG........GG",
                ".....##.....",
                "............",
                "............",
            ),
            PetEmotion.SLEEPY to listOf(
                "............",
                ".#.#....#.#.",
                "..#......#..",
                ".....##.....",
                "............",
                "............",
            ),
        )

        // Layer 3: Crisp Zzz badge (9x9) with white outline so it reads on both light and dark UIs.
        internal val ZZZ_OVERLAY_LAYER: List<String> = listOf(
            "..WWWWWW.",
            "..W####W.",
            "..WWW#WW.",
            "..WW#WWW.",
            "..W####W.",
            "WWWWWWW..",
            "W###W....",
            "WW#WW....",
            "W###W....",
        )
    }
}
