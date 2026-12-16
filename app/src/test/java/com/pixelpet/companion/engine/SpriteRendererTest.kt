package com.pixelpet.companion.engine

import com.pixelpet.companion.sprites.BaseSprites
import com.pixelpet.companion.sprites.SpritePalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpriteRendererTest {

    @Test
    fun all39PosesAre24x24WithValidPaletteAndUnbrokenBlackOutline() {
        assertEquals(39, PetPose.values().size)
        val validChars = setOf('.', '#', 'W', 'S', 'G')
        val dirs = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)

        for (pose in PetPose.values()) {
            val layer = BaseSprites.BODY_LAYERS[pose]
            assertNotNull("Missing BodyLayer for $pose", layer)
            layer!!
            assertEquals("Expected 24 rows for $pose", 24, layer.rows.size)

            layer.rows.forEachIndexed { y, row ->
                assertEquals("Row $y length mismatch for $pose", 24, row.length)
                row.forEachIndexed { x, ch ->
                    assertTrue("Invalid char '$ch' in $pose ($x,$y)", ch in validChars)
                    if (ch == 'W' || ch == 'S') {
                        assertTrue("Fill pixel at edge ($x,$y) in $pose must have '#' outline", x in 1..22 && y in 1..22)
                        for ((dx, dy) in dirs) {
                            val neighbor = layer.rows[y + dy][x + dx]
                            assertTrue(
                                "Fill pixel '$ch' at ($x,$y) in $pose borders transparent '.' at (${x + dx},${y + dy})",
                                neighbor != '.'
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun groundedStandingAndSittingPosesTouchRow23() {
        val nonBottomAnchored = setOf(
            PetPose.HANG_CAMERA,
            PetPose.TYPING_LEFT,
            PetPose.TYPING_RIGHT
        )
        for (pose in PetPose.values()) {
            if (pose in nonBottomAnchored) continue
            val row23 = BaseSprites.BODY_LAYERS.getValue(pose).rows[23]
            assertTrue(
                "Grounded pose $pose should sit cleanly on row 23",
                row23.any { it != '.' }
            )
        }
    }

    @Test
    fun all17EmotionsGazeAndBlinkFacesAre12x6() {
        assertEquals(17, PetEmotion.values().size)
        val validChars = setOf('.', '#', 'W', 'S', 'G')

        fun checkFace(label: String, rows: List<String>) {
            assertEquals("$label row count", 6, rows.size)
            rows.forEachIndexed { y, row ->
                assertEquals("$label row $y width", 12, row.length)
                row.forEach { ch ->
                    assertTrue("Invalid char '$ch' in $label", ch in validChars)
                }
            }
        }

        checkFace("BLINK", BaseSprites.BLINK_FACE_LAYER.rows)
        for (gaze in EyeLookDirection.values()) {
            val layer = BaseSprites.GAZE_FACE_LAYERS[gaze]
            assertNotNull("Missing gaze $gaze", layer)
            checkFace("GAZE_$gaze", layer!!.rows)
        }
        for (emotion in PetEmotion.values()) {
            val layer = BaseSprites.FACE_LAYERS[emotion]
            assertNotNull("Missing emotion $emotion", layer)
            checkFace("EMOTION_$emotion", layer!!.rows)
        }
    }

    @Test
    fun allPropsHaveValidOverlaysWithin24x24Canvas() {
        val validChars = setOf('.', '#', 'W', 'S', 'G')
        for (prop in PetProp.values()) {
            if (prop == PetProp.NONE) continue
            val overlay = SpriteRenderer.findPropOverlay(prop)
            assertNotNull("Missing PropOverlay for $prop", overlay)
            overlay!!
            assertTrue("$prop topRow ${overlay.topRow} out of bounds", overlay.topRow >= 0)
            assertTrue(
                "$prop extends past bottom (${overlay.topRow + overlay.rows.size})",
                overlay.topRow + overlay.rows.size <= SpritePalette.GRID_SIZE
            )
            assertTrue("$prop leftCol ${overlay.leftCol} out of bounds", overlay.leftCol >= 0)
            overlay.rows.forEachIndexed { idx, row ->
                assertTrue(
                    "$prop row $idx exceeds width 24 (${overlay.leftCol + row.length})",
                    overlay.leftCol + row.length <= SpritePalette.GRID_SIZE
                )
                row.forEach { ch ->
                    assertTrue("Invalid char '$ch' in prop $prop", ch in validChars)
                }
            }
        }
    }

    @Test
    fun composePixelsProduces576ArgbBufferAndSupportsPropsAndOffsets() {
        val pixels = SpriteRenderer.composePixels(
            PetAppearance(
                pose = PetPose.IDLE,
                emotion = PetEmotion.SINGING,
                prop = PetProp.HEADPHONES,
                secondaryProp = PetProp.MUSIC_NOTE_A,
                offsetYpx = -1
            )
        )
        assertEquals(24 * 24, pixels.size)
        assertTrue(pixels.any { it == SpritePalette.BLACK })
        assertTrue(pixels.any { it == SpritePalette.WHITE })
    }
}
