package com.pixelpet.companion.engine

import com.pixelpet.companion.sprites.BaseSprites
import com.pixelpet.companion.sprites.OutfitSprites
import com.pixelpet.companion.sprites.SpritePalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpriteRendererTest {

    @Test
    fun allPosesAre24x24WithValidPaletteAndUnbrokenBlackOutline() {
        assertEquals(42, PetPose.values().size)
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
    fun groundedPosesTouchRow23() {
        val nonBottomAnchored = setOf(
            PetPose.HANG_CAMERA,
            PetPose.UPSIDE_DOWN_CAMERA,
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
    fun all18CuteEmotionsGazeAndBlinkAre12x6WithNoAngryBrows() {
        assertEquals(18, PetEmotion.values().size)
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

        // DailyMood must exclusively select gentle/happy faces
        val allowedDailyFaces = setOf(PetEmotion.HAPPY, PetEmotion.NEUTRAL, PetEmotion.RELAXED_CLOSED)
        DailyMood.values().forEach { mood ->
            assertTrue("Mood $mood must use friendly face", mood.defaultEmotion in allowedDailyFaces)
        }
    }

    @Test
    fun allPropsAndOutfitsFit24x24CanvasAndCollisionSuppressionWorks() {
        val validChars = setOf('.', '#', 'W', 'S', 'G')
        for (prop in PetProp.values()) {
            if (prop == PetProp.NONE) continue
            val overlay = SpriteRenderer.findPropOverlay(prop)
            assertNotNull("Missing PropOverlay for $prop", overlay)
            overlay!!
            assertTrue("$prop topRow out of bounds", overlay.topRow >= 0)
            assertTrue("$prop extends past bottom", overlay.topRow + overlay.rows.size <= SpritePalette.GRID_SIZE)
            assertTrue("$prop leftCol out of bounds", overlay.leftCol >= 0)
            overlay.rows.forEachIndexed { idx, row ->
                assertTrue("$prop row $idx exceeds width 24", overlay.leftCol + row.length <= SpritePalette.GRID_SIZE)
                row.forEach { ch -> assertTrue("Invalid char '$ch' in $prop", ch in validChars) }
            }
        }

        assertEquals(18, OutfitSprites.OVERLAYS.size)
        for (outfit in PetOutfit.values()) {
            if (outfit == PetOutfit.NONE) continue
            val overlay = OutfitSprites.OVERLAYS[outfit]
            assertNotNull("Missing OutfitOverlay for $outfit", overlay)
            overlay!!
            assertTrue("$outfit topRow < 0", overlay.topRow >= 0)
            assertTrue("$outfit extends past bottom", overlay.topRow + overlay.rows.size <= SpritePalette.GRID_SIZE)
            assertTrue("$outfit leftCol < 0", overlay.leftCol >= 0)
            overlay.rows.forEachIndexed { idx, row ->
                assertTrue("$outfit row $idx exceeds width 24", overlay.leftCol + row.length <= SpritePalette.GRID_SIZE)
                row.forEach { ch -> assertTrue("Invalid char '$ch' in $outfit", ch in validChars) }
            }
        }

        // Head outfits hide when Headphones are worn, Eye outfits hide when Sunglasses worn, Neck scarves stay visible
        assertFalse(
            SpriteRenderer.shouldRenderOutfit(
                PetAppearance(pose = PetPose.IDLE, prop = PetProp.HEADPHONES, outfit = PetOutfit.PARTY_HAT)
            )
        )
        assertFalse(
            SpriteRenderer.shouldRenderOutfit(
                PetAppearance(pose = PetPose.IDLE, prop = PetProp.SUNGLASSES, outfit = PetOutfit.NERD_GLASSES)
            )
        )
        assertTrue(
            SpriteRenderer.shouldRenderOutfit(
                PetAppearance(pose = PetPose.IDLE, prop = PetProp.HEADPHONES, outfit = PetOutfit.SCARF)
            )
        )
        assertFalse(
            SpriteRenderer.shouldRenderOutfit(
                PetAppearance(pose = PetPose.IDLE, prop = PetProp.CHEF_PAN_DOWN, outfit = PetOutfit.PARTY_HAT)
            )
        )

        val pixels = SpriteRenderer.composePixels(
            PetAppearance(
                pose = PetPose.IDLE,
                emotion = PetEmotion.HAPPY,
                outfit = PetOutfit.SANTA_HAT,
                prop = PetProp.CHRISTMAS_GIFT
            )
        )
        assertEquals(24 * 24, pixels.size)
        assertTrue(pixels.any { it == SpritePalette.BLACK })
        assertTrue(pixels.any { it == SpritePalette.WHITE })
    }

    @Test
    fun allEmoteSpeechBubblesAre9x9ValidPaletteAndNonMirroredGlyphs() {
        val emotes = PetEmote.values().filter { it != PetEmote.NONE }
        assertEquals(7, emotes.size)
        assertEquals(emotes.toSet(), com.pixelpet.companion.sprites.EmoteSprites.allDefinedEmotes())

        val validChars = setOf('.', '#', 'W')
        for (emote in emotes) {
            val leftTail = com.pixelpet.companion.sprites.EmoteSprites.rowsFor(emote, tailOnRight = false)
            val rightTail = com.pixelpet.companion.sprites.EmoteSprites.rowsFor(emote, tailOnRight = true)
            assertEquals("$emote leftTail rows", 9, leftTail.size)
            assertEquals("$emote rightTail rows", 9, rightTail.size)
            leftTail.forEach { row ->
                assertEquals(9, row.length)
                assertTrue(row.all { it in validChars })
            }
            rightTail.forEach { row ->
                assertEquals(9, row.length)
                assertTrue(row.all { it in validChars })
            }
            // Rows 1..5 carry the inner symbol and MUST remain un-mirrored on both tail sides
            assertEquals("$emote inner glyph must not mirror", leftTail.subList(1, 6), rightTail.subList(1, 6))
            assertNotNull(leftTail[7])
            assertFalse("Tail row 7 should flip cleanly", leftTail[7] == rightTail[7])

            val pixelsLeft = SpriteRenderer.composeEmotePixels(emote, tailOnRight = false)
            val pixelsRight = SpriteRenderer.composeEmotePixels(emote, tailOnRight = true)
            assertEquals(9 * 9, pixelsLeft.size)
            assertEquals(9 * 9, pixelsRight.size)
            assertTrue(pixelsLeft.any { it == SpritePalette.BLACK })
            assertTrue(pixelsLeft.any { it == SpritePalette.WHITE })
        }
    }
}
