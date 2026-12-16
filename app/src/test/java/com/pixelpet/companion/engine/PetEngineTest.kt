package com.pixelpet.companion.engine

import com.pixelpet.companion.state.LedgeBounds
import com.pixelpet.companion.state.PetParkMode
import com.pixelpet.companion.state.PetPreferences
import com.pixelpet.companion.state.PetSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PetEngineTest {

    private val density = 3f
    private val petSizePx = 90 // 30dp * 3
    private val cutout = PetRect(left = 495, top = 24, right = 585, bottom = 114)
    private val bounds = PetScreenBounds(
        widthPx = 1080,
        heightPx = 2400,
        topInsetPx = 120,
        bottomInsetPx = 60,
        cutoutRect = cutout,
    )

    private class DeterministicPolicy(
        private val blinkDelayMs: Long = 3_000L,
        private val ambientDelayMs: Long = 5_000L,
        private val parkSwitchDelayMs: Long = 240_000L,
        private val sideHeightFraction: Float = 0.25f,
        private val nextActivity: AmbientActivity = AmbientActivity.PEEK,
        private val tapReaction: PetEmotion = PetEmotion.HAPPY,
    ) : PetBehaviorPolicy {
        var activityQueue: ArrayDeque<AmbientActivity> = ArrayDeque()

        override fun nextBlinkDelayMs(): Long = blinkDelayMs
        override fun nextAmbientDecisionDelayMs(state: PetState): Long = ambientDelayMs
        override fun nextParkSwitchDelayMs(): Long = parkSwitchDelayMs
        override fun nextSidePeekHeightFraction(): Float = sideHeightFraction

        override fun chooseNextIdleActivity(onLedge: Boolean, parkSpot: PetParkSpot): AmbientActivity {
            return if (activityQueue.isNotEmpty()) activityQueue.removeFirst() else nextActivity
        }

        override fun chooseTapReactionEmotion(): PetEmotion = tapReaction
    }

    @Test
    fun settingsDefaultsAndClampingMatchSpec() {
        val defaults = PetSettings()
        assertEquals(30, defaults.sizeDp)
        assertEquals(100, defaults.opacityPercent)
        assertTrue(defaults.autoGhostEnabled)
        assertEquals(PetParkMode.ALTERNATING, defaults.parkMode)
        assertEquals(1.0f, defaults.baseAlpha, 0.001f)
        assertEquals(0.45f, PetPreferences.AUTO_GHOST_ALPHA, 0.001f)

        val tooSmall = PetSettings(sizeDp = 10, opacityPercent = 5, autoGhostEnabled = false, parkMode = PetParkMode.CAMERA_ONLY)
        assertEquals(24, tooSmall.clampedSizeDp)
        assertEquals(30, tooSmall.clampedOpacityPercent)
        assertEquals(PetParkMode.CAMERA_ONLY, tooSmall.parkMode)

        val tooLarge = PetSettings(sizeDp = 99, opacityPercent = 150, parkMode = PetParkMode.SIDE_ONLY)
        assertEquals(56, tooLarge.clampedSizeDp)
        assertEquals(100, tooLarge.clampedOpacityPercent)
        assertEquals(PetParkMode.SIDE_ONLY, tooLarge.parkMode)
    }

    @Test
    fun all24x24BodyAndFaceLayersHaveExactDimensionsAndSeparateComposition() {
        assertEquals(PetPose.entries.size, MicroCompanionSpriteProvider.BODY_LAYERS.size)
        assertEquals(PetEmotion.entries.size, MicroCompanionSpriteProvider.FACE_LAYERS.size)

        val groundedPoses = setOf(
            PetPose.IDLE,
            PetPose.WALK_1,
            PetPose.WALK_2,
            PetPose.WALK_3,
            PetPose.PEEKING,
            PetPose.SLEEPING,
            PetPose.READING,
            PetPose.SHY,
        )

        MicroCompanionSpriteProvider.BODY_LAYERS.forEach { (pose, body) ->
            assertEquals("Pose $pose height", 24, body.grid.size)
            body.grid.forEachIndexed { rowIdx, row ->
                assertEquals("Pose $pose row $rowIdx length", 24, row.length)
                row.forEach { ch ->
                    assertTrue(
                        "Invalid palette char '$ch' in $pose row $rowIdx",
                        ch in MicroCompanionSpriteProvider.PALETTE,
                    )
                }
            }
            if (pose in groundedPoses) {
                assertTrue("Grounded pose $pose must touch row 23", body.grid[23].any { it != '.' })
            }
        }

        val allFaceGrids = MicroCompanionSpriteProvider.FACE_LAYERS.values +
            listOf(MicroCompanionSpriteProvider.BLINK_FACE_LAYER)
        allFaceGrids.forEachIndexed { idx, faceGrid ->
            assertEquals("Face grid $idx height", 6, faceGrid.size)
            faceGrid.forEachIndexed { rowIdx, row ->
                assertEquals("Face grid $idx row $rowIdx length", 12, row.length)
                row.forEach { ch ->
                    assertTrue(
                        "Invalid palette char '$ch' in face $idx row $rowIdx",
                        ch in MicroCompanionSpriteProvider.PALETTE,
                    )
                }
            }
        }

        val idlePixels = MicroCompanionSpriteProvider.composePixels(PetAppearance(PetPose.PEEKING, PetEmotion.IDLE))
        val surprisedPixels = MicroCompanionSpriteProvider.composePixels(PetAppearance(PetPose.PEEKING, PetEmotion.SURPRISED))
        assertNotEquals(idlePixels.toList(), surprisedPixels.toList())
    }

    @Test
    fun startsDockedBesideCameraCutoutWith4dpGapAtZeroFps() {
        val engine = PetEngine(petSizePx, density, bounds, PetParkMode.ALTERNATING, DeterministicPolicy())
        assertEquals(PetState.IDLE, engine.state)
        assertFalse(engine.isAnimating)
        assertEquals(PetParkSpot.CAMERA_RIGHT, engine.currentParkSpot)

        val expectedX = cutout.right + (4 * density).toInt()
        val expectedY = cutout.centerY - petSizePx / 2
        assertEquals(expectedX, engine.snapshot().x)
        assertEquals(expectedY, engine.snapshot().y)
        assertNotNull(engine.nextScheduledEventDelayMs())
    }

    @Test
    fun sideOnlyModeParksInUpperThirdHalfPeekingWithFacingDirection() {
        val policy = DeterministicPolicy(sideHeightFraction = 0.28f)
        val engine = PetEngine(petSizePx, density, bounds, PetParkMode.SIDE_ONLY, policy)
        assertEquals(PetState.IDLE, engine.state)
        assertFalse(engine.isAnimating)
        assertEquals(PetParkSpot.SIDE_RIGHT, engine.currentParkSpot)
        assertEquals(PetDirection.LEFT, engine.direction)

        val snapshot = engine.snapshot()
        assertTrue("Side-peek right must protrude partially off-screen", snapshot.x > bounds.widthPx - petSizePx)
        assertTrue("Side-peek y must be in 20%-35% band", snapshot.y in (bounds.heightPx * 20 / 100)..(bounds.heightPx * 35 / 100))

        // Drag to left side -> snaps to SIDE_LEFT facing RIGHT
        engine.onDragStart()
        engine.onDragMove(10f, 600f)
        engine.onDragEnd(0f, 0f)
        assertEquals(PetState.GLIDING, engine.state)
        assertTrue(engine.isAnimating)

        repeat(100) {
            if (engine.state == PetState.IDLE) return@repeat
            engine.step(1f / 60f)
        }
        assertEquals(PetState.IDLE, engine.state)
        assertFalse(engine.isAnimating)
        assertEquals(PetParkSpot.SIDE_LEFT, engine.currentParkSpot)
        assertEquals(PetDirection.RIGHT, engine.direction)
        assertTrue("Side-peek left must have negative x for half-peek", engine.snapshot().x < 0)
    }

    @Test
    fun alternatingParkSwitchGlidesSmoothlyFromCameraToSideAndStopsAtZeroFps() {
        val policy = DeterministicPolicy(
            blinkDelayMs = 10_000L,
            ambientDelayMs = 10_000L,
            parkSwitchDelayMs = 1_000L,
        )
        val engine = PetEngine(petSizePx, density, bounds, PetParkMode.ALTERNATING, policy)
        assertEquals(PetParkSpot.CAMERA_RIGHT, engine.currentParkSpot)
        assertEquals(1_000L, engine.nextScheduledEventDelayMs())

        engine.onScheduledEventFired()
        assertEquals(PetState.GLIDING, engine.state)
        assertTrue(engine.isAnimating)

        repeat(120) {
            if (engine.state == PetState.IDLE) return@repeat
            engine.step(1f / 60f)
        }
        assertEquals(PetState.IDLE, engine.state)
        assertFalse(engine.isAnimating)
        assertEquals(PetParkSpot.SIDE_RIGHT, engine.currentParkSpot)
    }

    @Test
    fun dragReleaseSnapsToNearestParkSpotRespectingParkMode() {
        val engine = PetEngine(petSizePx, density, bounds, PetParkMode.ALTERNATING, DeterministicPolicy())
        engine.onDragStart()
        assertEquals(PetState.DRAGGING, engine.state)
        assertEquals(PetEmotion.SURPRISED, engine.snapshot().appearance.emotion)
        assertNull(engine.nextScheduledEventDelayMs())

        // Release near left edge -> snaps to SIDE_LEFT
        engine.onDragMove(40f, 650f)
        engine.onDragEnd(0f, 0f)
        assertEquals(PetState.GLIDING, engine.state)

        repeat(120) {
            if (engine.state == PetState.IDLE) return@repeat
            engine.step(1f / 60f)
        }
        assertEquals(PetParkSpot.SIDE_LEFT, engine.currentParkSpot)

        // Switching park mode live to CAMERA_ONLY immediately glides back to camera
        engine.updateParkMode(PetParkMode.CAMERA_ONLY)
        assertEquals(PetState.GLIDING, engine.state)
        repeat(120) {
            if (engine.state == PetState.IDLE) return@repeat
            engine.step(1f / 60f)
        }
        assertEquals(PetState.IDLE, engine.state)
        assertTrue(engine.currentParkSpot == PetParkSpot.CAMERA_LEFT || engine.currentParkSpot == PetParkSpot.CAMERA_RIGHT)
    }

    @Test
    fun ledgeExcursionPeeksFlushAndReturnsToAlternatingParkSpotWhenLedgeClears() {
        val engine = PetEngine(petSizePx, density, bounds, PetParkMode.ALTERNATING, DeterministicPolicy())
        val ledge = LedgeBounds(100, 1500, 980, 1620, "com.whatsapp", true)
        engine.updateActiveLedge(ledge)

        repeat(300) {
            if (engine.state == PetState.PEEKING) return@repeat
            engine.step(1f / 60f)
        }
        assertEquals(PetState.PEEKING, engine.state)
        assertEquals(ledge.top - petSizePx, engine.snapshot().y)
        assertFalse(engine.isAnimating)

        // Removing ledge glides to alternating park spot (SIDE_RIGHT) instead of bottom floor
        engine.updateActiveLedge(null)
        assertEquals(PetState.GLIDING, engine.state)
        repeat(150) {
            if (engine.state == PetState.IDLE) return@repeat
            engine.step(1f / 60f)
        }
        assertEquals(PetState.IDLE, engine.state)
        assertEquals(PetParkSpot.SIDE_RIGHT, engine.currentParkSpot)
    }

    @Test
    fun discreteBlinkAndCameraPeekWorkAtZeroFps() {
        val policy = DeterministicPolicy(
            blinkDelayMs = 3_000L,
            ambientDelayMs = 5_000L,
            parkSwitchDelayMs = 240_000L,
            nextActivity = AmbientActivity.PEEK,
        )
        val engine = PetEngine(petSizePx, density, bounds, PetParkMode.CAMERA_ONLY, policy)
        assertEquals(3_000L, engine.nextScheduledEventDelayMs())

        // Blink start -> Blink end
        engine.onScheduledEventFired()
        assertTrue(engine.snapshot().appearance.isBlinking)
        assertEquals(140L, engine.nextScheduledEventDelayMs())

        engine.onScheduledEventFired()
        assertFalse(engine.snapshot().appearance.isBlinking)
        assertFalse(engine.isAnimating)

        // Next event is ambient PEEK behind camera
        engine.onScheduledEventFired()
        assertEquals(PetState.PEEKING, engine.state)
        assertEquals(PetPose.PEEKING, engine.snapshot().appearance.pose)
        assertFalse(engine.isAnimating)
    }

    @Test
    fun updatePetSizeRealignsCameraAndLedgeCleanly() {
        val engine = PetEngine(petSizePx, density, bounds, PetParkMode.CAMERA_ONLY, DeterministicPolicy())
        engine.updatePetSize(120)
        assertEquals(cutout.right + (4 * density).toInt(), engine.snapshot().x)
        assertEquals(PetState.IDLE, engine.state)
    }
}
