package com.pixelpet.companion.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpriteRendererTest {

    @Test
    fun all24x24BodyLayersAndGroundedPosesMatchStrictDimensionsAndPalette() {
        assertEquals(PetPose.entries.size, SpriteRenderer.BODY_LAYERS.size)

        val groundedPoses = setOf(
            PetPose.IDLE,
            PetPose.WALK_1,
            PetPose.WALK_2,
            PetPose.WALK_3,
            PetPose.PEEKING,
            PetPose.SLEEPING,
            PetPose.READING,
            PetPose.SHY,
            PetPose.BONGO_LEFT,
            PetPose.BONGO_RIGHT,
            PetPose.EXHAUSTED,
            PetPose.COVER_EYES,
            PetPose.VIBE_UP,
            PetPose.VIBE_DOWN,
            PetPose.STRETCH,
            PetPose.PUSHUP_UP,
            PetPose.PUSHUP_DOWN,
            PetPose.DRAG_TIRED_1,
            PetPose.DRAG_TIRED_2,
            PetPose.SIT_DANGLE_1,
            PetPose.SIT_DANGLE_2,
        )

        SpriteRenderer.BODY_LAYERS.forEach { (pose, body) ->
            assertEquals("Pose $pose height must be 24", 24, body.grid.size)
            body.grid.forEachIndexed { rowIdx, row ->
                assertEquals("Pose $pose row $rowIdx length must be 24", 24, row.length)
                row.forEach { ch ->
                    assertTrue(
                        "Invalid palette char '$ch' in $pose row $rowIdx",
                        ch in SpriteRenderer.PALETTE,
                    )
                }
            }
            if (pose in groundedPoses) {
                assertTrue("Grounded pose $pose must touch row 23", body.grid[23].any { it != '.' })
            }
        }
    }

    @Test
    fun all12x6FaceAndGazeLayersMatchDimensionsAndPalette() {
        assertEquals(PetEmotion.entries.size, SpriteRenderer.FACE_LAYERS.size)

        val allFaceGrids = SpriteRenderer.FACE_LAYERS.values +
            SpriteRenderer.GAZE_FACE_LAYERS.values +
            listOf(SpriteRenderer.BLINK_FACE_LAYER)

        allFaceGrids.forEachIndexed { idx, faceGrid ->
            assertEquals("Face grid $idx height must be 6", 6, faceGrid.size)
            faceGrid.forEachIndexed { rowIdx, row ->
                assertEquals("Face grid $idx row $rowIdx length must be 12", 12, row.length)
                row.forEach { ch ->
                    assertTrue(
                        "Invalid palette char '$ch' in face $idx row $rowIdx",
                        ch in SpriteRenderer.PALETTE,
                    )
                }
            }
        }

        val idle = SpriteRenderer.composePixels(PetAppearance(PetPose.IDLE, PetEmotion.IDLE))
        val lookDown = SpriteRenderer.composePixels(
            PetAppearance(PetPose.IDLE, PetEmotion.IDLE, lookDirection = EyeLookDirection.DOWN),
        )
        val dizzy = SpriteRenderer.composePixels(PetAppearance(PetPose.IDLE, PetEmotion.DIZZY))
        assertNotEquals(idle.toList(), lookDown.toList())
        assertNotEquals(idle.toList(), dizzy.toList())
    }

    @Test
    fun everyPropHasValidCharsAndProducesDistinctCompositePixels() {
        assertEquals(PetProp.entries.size, SpriteRenderer.PROP_OVERLAYS.size)

        val baseIdle = SpriteRenderer.composePixels(PetAppearance(PetPose.IDLE, PetEmotion.IDLE)).toList()
        val baseFalling = SpriteRenderer.composePixels(PetAppearance(PetPose.FALLING, PetEmotion.SURPRISED)).toList()

        SpriteRenderer.PROP_OVERLAYS.forEach { (prop, frames) ->
            assertTrue("Prop $prop must have at least 1 frame", frames.isNotEmpty())
            frames.forEachIndexed { fIdx, frame ->
                assertTrue("Prop $prop frame $fIdx must have rows", frame.grid.isNotEmpty())
                val expectedLen = frame.grid.first().length
                frame.grid.forEachIndexed { rIdx, row ->
                    assertEquals("Prop $prop frame $fIdx row $rIdx rectangular length", expectedLen, row.length)
                    row.forEach { ch ->
                        assertTrue(
                            "Invalid palette char '$ch' in prop $prop frame $fIdx row $rIdx",
                            ch in SpriteRenderer.PALETTE,
                        )
                    }
                }
            }

            val basePose = if (prop == PetProp.PARACHUTE) PetPose.FALLING else PetPose.IDLE
            val baseEmotion = if (prop == PetProp.PARACHUTE) PetEmotion.SURPRISED else PetEmotion.IDLE
            val baseline = if (prop == PetProp.PARACHUTE) baseFalling else baseIdle
            val composited = SpriteRenderer.composePixels(
                PetAppearance(
                    pose = basePose,
                    emotion = baseEmotion,
                    props = setOf(prop),
                    propFrame = 0,
                ),
            ).toList()

            assertNotEquals("Prop $prop must visibly alter pixels", baseline, composited)
        }
    }

    @Test
    fun coverEyesSuppressesFaceLayerCleanly() {
        val normalCover = SpriteRenderer.composePixels(
            PetAppearance(PetPose.COVER_EYES, PetEmotion.SHY),
        ).toList()
        val surprisedCover = SpriteRenderer.composePixels(
            PetAppearance(PetPose.COVER_EYES, PetEmotion.SURPRISED),
        ).toList()
        assertEquals(normalCover, surprisedCover)
    }
}
