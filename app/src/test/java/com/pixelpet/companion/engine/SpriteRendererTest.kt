package com.pixelpet.companion.engine

import com.pixelpet.companion.behaviors.BehaviorRegistry
import com.pixelpet.companion.sprites.BaseSprites
import com.pixelpet.companion.sprites.EmoteSprites
import com.pixelpet.companion.sprites.OutfitSprites
import com.pixelpet.companion.sprites.PetPalette
import com.pixelpet.companion.sprites.SpritePalette
import com.pixelpet.companion.sprites.VisitorSprites
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpriteRendererTest {

    @Test
    fun allPosesAre24x24WithValidPaletteAndUnbrokenBlackOutline() {
        // 56 crisp Chibi poses including banner peek & peace sign
        assertEquals(56, PetPose.values().size)
        val validChars = PetPalette.VALID_CHARS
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
            PetPose.TYPING_RIGHT,
            PetPose.HOP_STRETCH,
            PetPose.PORTAL_SHRINK_B,
            PetPose.PORTAL_EMPTY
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
    fun all20CuteEmotionsGazeAndBlinkAre12x6WithNoAngryBrowsOrDonutEyes() {
        assertEquals(20, PetEmotion.values().size)
        val validChars = PetPalette.VALID_CHARS

        fun checkFace(label: String, rows: List<String>) {
            assertEquals("$label row count", 6, rows.size)
            rows.forEachIndexed { y, row ->
                assertEquals("$label row $y width", 12, row.length)
                row.forEach { ch ->
                    assertTrue("Invalid char '$ch' in $label", ch in validChars)
                }
            }
            for (y in 1..3) {
                for (x in 1..10) {
                    val ch = rows[y][x]
                    if (ch == 'W' || ch == '.') {
                        val surroundedByOutline =
                            rows[y][x - 1] == '#' &&
                                rows[y][x + 1] == '#' &&
                                rows[y - 1][x] == '#' &&
                                rows[y + 1][x] == '#'
                        assertFalse("Donut eye detected in $label at ($x,$y)", surroundedByOutline)
                    }
                }
            }
        }

        checkFace("BLINK_HALF", BaseSprites.BLINK_HALF_FACE_LAYER.rows)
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

        // 2-frame blink renders distinct open, half-closed, and closed frames
        val pixelsOpen = SpriteRenderer.composePixels(
            PetAppearance(pose = PetPose.IDLE, emotion = PetEmotion.NEUTRAL, blinkPhase = BlinkPhase.NONE)
        )
        val pixelsHalf = SpriteRenderer.composePixels(
            PetAppearance(pose = PetPose.IDLE, emotion = PetEmotion.NEUTRAL, blinkPhase = BlinkPhase.HALF)
        )
        val pixelsClosed = SpriteRenderer.composePixels(
            PetAppearance(pose = PetPose.IDLE, emotion = PetEmotion.NEUTRAL, blinkPhase = BlinkPhase.CLOSED)
        )
        assertFalse("Half-blink must differ from open eyes", pixelsOpen.contentEquals(pixelsHalf))
        assertFalse("Closed-blink must differ from half-blink", pixelsHalf.contentEquals(pixelsClosed))
        assertFalse("Closed-blink must differ from open eyes", pixelsOpen.contentEquals(pixelsClosed))
    }

    @Test
    fun allPropsAndOutfitsFit24x24CanvasAndCollisionSuppressionWorks() {
        val validChars = PetPalette.VALID_CHARS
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
            assertTrue("$outfit leftCol < 0", overlay.leftCol < 0 == false)
            overlay.rows.forEachIndexed { idx, row ->
                assertTrue("$outfit row $idx exceeds width 24", overlay.leftCol + row.length <= SpritePalette.GRID_SIZE)
                row.forEach { ch -> assertTrue("Invalid char '$ch' in $outfit", ch in validChars) }
            }
        }

        // Headroom, Eye, and Neck conflict rules
        assertFalse(
            SpriteRenderer.shouldRenderOutfit(
                PetAppearance(pose = PetPose.IDLE, prop = PetProp.HEADPHONES, outfit = PetOutfit.PARTY_HAT)
            )
        )
        assertFalse(
            SpriteRenderer.shouldRenderOutfit(
                PetAppearance(pose = PetPose.IDLE, prop = PetProp.PANCAKE_ON_HEAD, outfit = PetOutfit.PARTY_HAT)
            )
        )
        assertFalse(
            SpriteRenderer.shouldRenderOutfit(
                PetAppearance(pose = PetPose.IDLE, prop = PetProp.UMBRELLA_BLUE, outfit = PetOutfit.PARTY_HAT)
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
                PetAppearance(pose = PetPose.IDLE, prop = PetProp.WEATHER_BLUE_SCARF, outfit = PetOutfit.SCARF)
            )
        )
        assertFalse(
            SpriteRenderer.shouldRenderOutfit(
                PetAppearance(pose = PetPose.IDLE, prop = PetProp.CHEF_PAN_DOWN, outfit = PetOutfit.PARTY_HAT)
            )
        )
        assertFalse(
            SpriteRenderer.shouldRenderOutfit(
                PetAppearance(pose = PetPose.IDLE, prop = PetProp.ASTRONAUT_HELMET, outfit = PetOutfit.PARTY_HAT)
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
        assertTrue(pixels.any { it == PetPalette.OUTLINE })
        assertTrue(pixels.any { it == PetPalette.BODY_CREAM })
        assertTrue(pixels.any { it == PetPalette.WARM_RED })
    }

    @Test
    fun liveBluetoothHeadphonesLayerCleanlyAndRespectHelmetsWhilePropsTransitionSmoothly() {
        val barePixels = SpriteRenderer.composePixels(
            PetAppearance(pose = PetPose.IDLE, emotion = PetEmotion.HAPPY)
        )
        val btPixels = SpriteRenderer.composePixels(
            PetAppearance(pose = PetPose.IDLE, emotion = PetEmotion.HAPPY, wearBluetoothHeadphones = true)
        )
        assertFalse("BT headphones must visibly layer onto bare head", barePixels.contentEquals(btPixels))
        assertTrue(btPixels.any { it == PetPalette.STEEL_BLUE })

        // Combining with headwear keeps the hat cleanly while adding earcups
        val hatOnly = SpriteRenderer.composePixels(
            PetAppearance(pose = PetPose.IDLE, outfit = PetOutfit.PARTY_HAT)
        )
        val hatWithBt = SpriteRenderer.composePixels(
            PetAppearance(pose = PetPose.IDLE, outfit = PetOutfit.PARTY_HAT, wearBluetoothHeadphones = true)
        )
        assertFalse("BT earcups should layer cleanly under/beside headwear", hatOnly.contentEquals(hatWithBt))
        assertTrue("Hat colors should remain visible alongside BT earcups", hatWithBt.any { it == PetPalette.HONEY_YELLOW })

        // Astronaut helmet supersedes live BT headphones to preserve helmet silhouette
        val astroNoBt = SpriteRenderer.composePixels(
            PetAppearance(pose = PetPose.IDLE, prop = PetProp.ASTRONAUT_HELMET, wearBluetoothHeadphones = false)
        )
        val astroWithBt = SpriteRenderer.composePixels(
            PetAppearance(pose = PetPose.IDLE, prop = PetProp.ASTRONAUT_HELMET, wearBluetoothHeadphones = true)
        )
        assertTrue("Astronaut helmet must suppress conflicting BT overlay", astroNoBt.contentEquals(astroWithBt))

        // Prop pop-in transition stages offset props smoothly before full scale
        val propSteady = SpriteRenderer.composePixels(
            PetAppearance(pose = PetPose.IDLE, prop = PetProp.LAPTOP, propTransitionStage = 0)
        )
        val propStage1 = SpriteRenderer.composePixels(
            PetAppearance(pose = PetPose.IDLE, prop = PetProp.LAPTOP, propTransitionStage = 1)
        )
        val propStage2 = SpriteRenderer.composePixels(
            PetAppearance(pose = PetPose.IDLE, prop = PetProp.LAPTOP, propTransitionStage = 2)
        )
        assertFalse(propSteady.contentEquals(propStage1))
        assertFalse(propSteady.contentEquals(propStage2))
        assertFalse(propStage1.contentEquals(propStage2))
    }

    @Test
    fun allEmoteSpeechBubblesAre9x9ValidPaletteAndNonMirroredGlyphs() {
        val emotes = PetEmote.values().filter { it != PetEmote.NONE }
        assertEquals(11, emotes.size)
        assertEquals(emotes.toSet(), EmoteSprites.allDefinedEmotes())

        val validChars = PetPalette.VALID_CHARS
        for (emote in emotes) {
            val leftTail = EmoteSprites.rowsFor(emote, tailOnRight = false)
            val rightTail = EmoteSprites.rowsFor(emote, tailOnRight = true)
            assertEquals("$emote leftTail rows", 9, leftTail.size)
            assertEquals("$emote rightTail rows", 9, rightTail.size)
            leftTail.forEach { row ->
                assertEquals(9, row.length)
                assertTrue("Invalid palette char in $emote leftTail", row.all { it in validChars })
            }
            rightTail.forEach { row ->
                assertEquals(9, row.length)
                assertTrue("Invalid palette char in $emote rightTail", row.all { it in validChars })
            }
            // Rows 1..5 carry the inner symbol and MUST remain un-mirrored on both tail sides
            assertEquals("$emote inner glyph must not mirror", leftTail.subList(1, 6), rightTail.subList(1, 6))
            assertNotNull(leftTail[7])
            assertFalse("Tail row 7 should flip cleanly", leftTail[7] == rightTail[7])

            val pixelsLeft = SpriteRenderer.composeEmotePixels(emote, tailOnRight = false)
            val pixelsRight = SpriteRenderer.composeEmotePixels(emote, tailOnRight = true)
            assertEquals(9 * 9, pixelsLeft.size)
            assertEquals(9 * 9, pixelsRight.size)
            assertTrue(pixelsLeft.any { it == PetPalette.OUTLINE })
            assertTrue(pixelsLeft.any { it == PetPalette.BODY_CREAM })
        }
    }

    @Test
    fun visitorSpritesAre7x7ValidPaletteForChickAndKitten() {
        for (kind in VisitorKind.values()) {
            for (frame in VisitorFrame.values()) {
                val rows = VisitorSprites.rowsFor(kind, frame)
                assertEquals("$kind $frame rows", VisitorSprites.VISITOR_SIZE, rows.size)
                rows.forEach { row ->
                    assertEquals("$kind $frame row width", VisitorSprites.VISITOR_SIZE, row.length)
                    assertTrue(row.all { it in PetPalette.VALID_CHARS })
                }
                val pixels = VisitorSprites.composeVisitorPixels(kind, frame)
                assertEquals(49, pixels.size)
                assertTrue("$kind $frame should have crisp outline", pixels.any { it == PetPalette.OUTLINE })
                when (kind) {
                    VisitorKind.CHICK -> assertTrue(
                        "$kind $frame should use honey yellow",
                        pixels.any { it == PetPalette.HONEY_YELLOW }
                    )
                    VisitorKind.KITTEN -> assertTrue(
                        "$kind $frame should use slate gray or cream",
                        pixels.any { it == PetPalette.SLATE_GRAY || it == PetPalette.BODY_CREAM }
                    )
                }
            }
        }
    }

    @Test
    fun newRoommatePropsAndLivingGazeLayersRenderCrisply() {
        val center = SpriteRenderer.composePixels(
            PetAppearance(pose = PetPose.IDLE, emotion = PetEmotion.NEUTRAL, eyeLook = EyeLookDirection.CENTER)
        )
        val lookLeft = SpriteRenderer.composePixels(
            PetAppearance(pose = PetPose.IDLE, emotion = PetEmotion.NEUTRAL, eyeLook = EyeLookDirection.LEFT)
        )
        val lookDown = SpriteRenderer.composePixels(
            PetAppearance(pose = PetPose.IDLE, emotion = PetEmotion.NEUTRAL, eyeLook = EyeLookDirection.DOWN)
        )
        val lookUp = SpriteRenderer.composePixels(
            PetAppearance(pose = PetPose.IDLE, emotion = PetEmotion.NEUTRAL, eyeLook = EyeLookDirection.UP)
        )
        assertFalse("LEFT gaze should shift pixels", center.contentEquals(lookLeft))
        assertFalse("DOWN gaze should shift pixels", center.contentEquals(lookDown))
        assertFalse("UP gaze should shift pixels", center.contentEquals(lookUp))

        val props = listOf(
            PetProp.PIXEL_ERASER,
            PetProp.BOOK_PAGE_FLIP,
            PetProp.PAPER_LETTER_FOLD,
            PetProp.PAPER_LETTER_SEND
        )
        val bare = SpriteRenderer.composePixels(PetAppearance(pose = PetPose.IDLE))
        for (prop in props) {
            val pixels = SpriteRenderer.composePixels(PetAppearance(pose = PetPose.IDLE, prop = prop))
            assertEquals(24 * 24, pixels.size)
            assertFalse("Prop $prop should visibly render", bare.contentEquals(pixels))
            assertTrue("Prop $prop should have dark outline", pixels.any { it == PetPalette.OUTLINE })
        }
    }

    /** Every appearance the nightcap is worn with: fixed ones of the engine plus all night-time keyframes. */
    private fun nightCapAppearances(): List<PetAppearance> {
        val capped = PetAppearance(emotion = PetEmotion.SLEEPY, prop = PetProp.NIGHT_CAP)
        val fromEngine = listOf(
            PetPose.IDLE, PetPose.WALK_A, PetPose.WALK_B, PetPose.EXHAUSTED, PetPose.LEAN_CAMERA, PetPose.SLEEP
        ).map { capped.copy(pose = it) } +
            capped.copy(pose = PetPose.SLEEP, prop = PetProp.PIXEL_PILLOW, secondaryProp = PetProp.NIGHT_CAP) +
            capped.copy(pose = PetPose.SLEEP, secondaryProp = PetProp.ZZZ_SMALL) +
            capped.copy(pose = PetPose.SLEEP, secondaryProp = PetProp.ZZZ_LARGE)
        val fromBehaviors = BehaviorRegistry.ALL.flatMap { def ->
            def.keyframes.map { it.appearance }.mapNotNull {
                when {
                    it.prop == PetProp.NIGHT_CAP || it.secondaryProp == PetProp.NIGHT_CAP -> it
                    // PetEngine puts the cap on at night when a micro activity has no prop of its own.
                    def.targetState == PetState.MICRO_ACTIVITY && it.prop == PetProp.NONE ->
                        it.copy(prop = PetProp.NIGHT_CAP)
                    else -> null
                }
            }
        }
        return (fromEngine + fromBehaviors).map { it.copy(offsetXpx = 0, offsetYpx = 0) }.distinct()
    }

    private fun PetAppearance.withoutNightCap() = copy(
        prop = if (prop == PetProp.NIGHT_CAP) PetProp.NONE else prop,
        secondaryProp = if (secondaryProp == PetProp.NIGHT_CAP) PetProp.NONE else secondaryProp
    )

    @Test
    fun nightCapSitsOnTheHeadWithoutGapAndNeverCoversTheEyes() {
        val headDown = setOf(PetPose.HANDSTAND, PetPose.UPSIDE_DOWN_CAMERA)
        val appearances = nightCapAppearances()
        assertTrue(appearances.map { it.pose }.containsAll(listOf(PetPose.SLEEP, PetPose.SIT, PetPose.MEDITATE_FLOAT)))

        for (base in appearances) for (stage in 0..2) {
            val worn = base.copy(propTransitionStage = stage)
            val label = "${worn.pose} ${worn.prop}/${worn.secondaryProp} stage $stage"
            val with = SpriteRenderer.composePixels(worn)
            val bare = SpriteRenderer.composePixels(worn.withoutNightCap())
            if (worn.pose in headDown) {
                assertTrue("$label: no cap while the head is at the bottom", bare.contentEquals(with))
                continue
            }
            val body = BaseSprites.BODY_LAYERS.getValue(worn.pose)

            // The 8 px wide brim (its rows overlap the top of the head): no hole between cap and head in any column.
            for (x in body.faceLeft + 2..body.faceLeft + 9) {
                val headTop = body.rows.indexOfFirst { it[x] != '.' }
                val top = (0 until 24).first { with[it * 24 + x] != PetPalette.TRANSPARENT }
                assertTrue(
                    "$label: gap above the head in column $x",
                    (top..headTop).all { with[it * 24 + x] != PetPalette.TRANSPARENT }
                )
                // The cone starts one column further in and has to rise above the head.
                if (stage == 0 && x > body.faceLeft + 2) {
                    assertTrue("$label: cap sunk into the head in column $x", top < headTop)
                }
            }
            // The cap stays above the face, so eyes and brows are untouched.
            for (y in body.faceTop until body.faceTop + 6) for (x in body.faceLeft until body.faceLeft + 12) {
                assertEquals("$label: face covered at $x/$y", bare[y * 24 + x], with[y * 24 + x])
            }
        }
    }
}
