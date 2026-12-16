package com.pixelpet.companion.engine

import com.pixelpet.companion.state.LedgeBounds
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
    private val bounds = PetScreenBounds(
        widthPx = 1080,
        heightPx = 2400,
        topInsetPx = 120,
        bottomInsetPx = 60,
    )

    private class DeterministicPolicy(
        private val blinkDelayMs: Long = 3_000L,
        private val ambientDelayMs: Long = 5_000L,
        private val walkDurationSec: Float = 1.0f,
        private val nextActivity: AmbientActivity = AmbientActivity.WALK,
        private val tapReaction: PetEmotion = PetEmotion.HAPPY,
    ) : PetBehaviorPolicy {
        var activityQueue: ArrayDeque<AmbientActivity> = ArrayDeque()

        override fun nextBlinkDelayMs(): Long = blinkDelayMs

        override fun nextAmbientDecisionDelayMs(state: PetState): Long = ambientDelayMs

        override fun nextWalkDurationSec(): Float = walkDurationSec

        override fun nextWalkDirection(
            current: PetDirection,
            xPx: Int,
            maxXPx: Int,
        ): PetDirection = current

        override fun chooseNextIdleActivity(onLedge: Boolean): AmbientActivity {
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
        assertEquals(1.0f, defaults.baseAlpha, 0.001f)
        assertEquals(0.45f, PetPreferences.AUTO_GHOST_ALPHA, 0.001f)

        val tooSmall = PetSettings(sizeDp = 10, opacityPercent = 5, autoGhostEnabled = false)
        assertEquals(24, tooSmall.clampedSizeDp)
        assertEquals(30, tooSmall.clampedOpacityPercent)
        assertEquals(0.30f, tooSmall.baseAlpha, 0.001f)

        val tooLarge = PetSettings(sizeDp = 99, opacityPercent = 150)
        assertEquals(56, tooLarge.clampedSizeDp)
        assertEquals(100, tooLarge.clampedOpacityPercent)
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
                assertTrue(
                    "Grounded pose $pose must touch row 23",
                    body.grid[23].any { it != '.' },
                )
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

        assertEquals(9, MicroCompanionSpriteProvider.ZZZ_OVERLAY_LAYER.size)
        MicroCompanionSpriteProvider.ZZZ_OVERLAY_LAYER.forEach { row ->
            assertEquals(9, row.length)
        }

        // Verify every (pose, emotion, blink, zzz) combination composites cleanly
        for (pose in PetPose.entries) {
            for (emotion in PetEmotion.entries) {
                val openPixels = MicroCompanionSpriteProvider.composePixels(
                    PetAppearance(pose = pose, emotion = emotion, isBlinking = false, showZzz = false),
                )
                assertEquals(24 * 24, openPixels.size)
                MicroCompanionSpriteProvider.composePixels(
                    PetAppearance(pose = pose, emotion = emotion, isBlinking = true, showZzz = true),
                )
            }
        }

        // Verify swapping emotions on the same body pose modifies the rendered pixels
        val idlePixels = MicroCompanionSpriteProvider.composePixels(
            PetAppearance(PetPose.PEEKING, PetEmotion.IDLE),
        )
        val surprisedPixels = MicroCompanionSpriteProvider.composePixels(
            PetAppearance(PetPose.PEEKING, PetEmotion.SURPRISED),
        )
        assertNotEquals(idlePixels.toList(), surprisedPixels.toList())
    }

    @Test
    fun gravityAndParachuteDropsPetSlowlyToFloorAtZeroFps() {
        val engine = PetEngine(petSizePx, density, bounds, DeterministicPolicy())
        assertEquals(PetState.FALLING, engine.state)
        assertTrue(engine.isAnimating)
        assertEquals(PetPose.FALLING, engine.snapshot().appearance.pose)

        repeat(400) {
            if (engine.state == PetState.IDLE) return@repeat
            engine.step(0.04f)
            if (engine.state == PetState.FALLING) {
                assertTrue(
                    "Parachute terminal fall speed exceeded",
                    engine.vyPxPerSec <= 180f * density + 1f,
                )
            }
        }

        val expectedFloorY = bounds.heightPx - bounds.bottomInsetPx - petSizePx
        assertEquals(PetState.IDLE, engine.state)
        assertEquals(expectedFloorY, engine.snapshot().y)
        assertFalse(engine.isAnimating)
        assertNotNull(engine.nextScheduledEventDelayMs())
    }

    @Test
    fun landingOnLedgeEntersPeekingPoseFlushAndTracksVerticalShifts() {
        val engine = PetEngine(petSizePx, density, bounds, DeterministicPolicy())
        val ledge = LedgeBounds(100, 1500, 980, 1620, "com.whatsapp", true)
        engine.updateActiveLedge(ledge)

        repeat(300) {
            if (engine.state == PetState.PEEKING) return@repeat
            engine.step(0.03f)
        }

        assertEquals(PetState.PEEKING, engine.state)
        assertEquals(PetPose.PEEKING, engine.snapshot().appearance.pose)
        assertEquals(ledge.top - petSizePx, engine.snapshot().y)
        assertFalse(engine.isAnimating)

        val shiftedLedge = LedgeBounds(100, 1280, 980, 1400, "com.whatsapp", true)
        engine.updateActiveLedge(shiftedLedge)
        assertEquals(PetState.PEEKING, engine.state)
        assertEquals(1280 - petSizePx, engine.snapshot().y)

        engine.updateActiveLedge(null)
        assertEquals(PetState.FALLING, engine.state)
        assertTrue(engine.isParachuteOpen)
        assertEquals(PetPose.FALLING, engine.snapshot().appearance.pose)
    }

    @Test
    fun walkingUsesThreeFrameCycleAndBouncesAtScreenEdges() {
        val policy = DeterministicPolicy(
            blinkDelayMs = 10_000L,
            ambientDelayMs = 1_000L,
            walkDurationSec = 1.2f,
            nextActivity = AmbientActivity.WALK,
        )
        val engine = PetEngine(petSizePx, density, bounds, policy)
        repeat(400) {
            if (engine.state == PetState.IDLE) return@repeat
            engine.step(0.04f)
        }
        assertEquals(PetState.IDLE, engine.state)

        // Consume post-parachute HAPPY settle emote if present, then fire ambient event to walk
        if (engine.emotion != PetEmotion.IDLE) {
            engine.onScheduledEventFired()
        }
        engine.onScheduledEventFired()
        assertEquals(PetState.WALKING, engine.state)
        assertTrue(engine.isAnimating)

        val seenPoses = mutableSetOf<PetPose>()
        repeat(40) {
            if (engine.state == PetState.IDLE) return@repeat
            seenPoses.add(engine.snapshot().appearance.pose)
            engine.step(0.05f)
        }

        assertTrue(seenPoses.contains(PetPose.WALK_1))
        assertTrue(seenPoses.contains(PetPose.WALK_2))
        assertTrue(seenPoses.contains(PetPose.WALK_3))
        assertEquals(PetState.IDLE, engine.state)

        // Verify walking reverses direction at the right screen boundary
        engine.onDragStart()
        engine.onDragMove((bounds.widthPx - petSizePx - 5).toFloat(), (bounds.heightPx - bounds.bottomInsetPx - petSizePx).toFloat())
        engine.onDragEnd(0f, 0f)
        repeat(20) {
            if (engine.state == PetState.IDLE) return@repeat
            engine.step(0.03f)
        }
        if (engine.emotion != PetEmotion.IDLE) {
            engine.onScheduledEventFired()
        }
        engine.onScheduledEventFired()
        assertEquals(PetState.WALKING, engine.state)
        assertEquals(PetDirection.RIGHT, engine.direction)
        repeat(15) { engine.step(0.04f) }
        assertEquals(PetDirection.LEFT, engine.direction)
    }

    @Test
    fun grabShowsSurprisedAndThrowOpensParachuteWithWallBounce() {
        val engine = PetEngine(petSizePx, density, bounds, DeterministicPolicy())
        engine.onTouchDown()
        assertEquals(PetEmotion.SURPRISED, engine.snapshot().appearance.emotion)

        engine.onDragStart()
        assertEquals(PetState.DRAGGING, engine.state)
        assertEquals(PetPose.DRAGGING, engine.snapshot().appearance.pose)
        assertEquals(PetEmotion.SURPRISED, engine.snapshot().appearance.emotion)
        assertFalse(engine.isAnimating)
        assertNull(engine.nextScheduledEventDelayMs())

        engine.onDragMove(-50f, 400f)
        assertEquals(0, engine.snapshot().x)

        engine.onDragMove(80f, 400f)
        engine.onDragEnd(throwVxPxPerSec = -2200f, throwVyPxPerSec = -400f)
        assertEquals(PetState.FALLING, engine.state)
        assertTrue(engine.isParachuteOpen)
        assertEquals(PetPose.FALLING, engine.snapshot().appearance.pose)
        assertEquals(PetEmotion.SURPRISED, engine.snapshot().appearance.emotion)

        var bouncedRight = false
        repeat(60) {
            engine.step(0.03f)
            if (engine.vxPxPerSec > 0f) {
                bouncedRight = true
                return@repeat
            }
        }
        assertTrue(bouncedRight)
        assertEquals(PetDirection.RIGHT, engine.direction)
    }

    @Test
    fun tapReactionPreservesLedgeAndCyclesSurpriseThenHappyThenIdle() {
        val policy = DeterministicPolicy(tapReaction = PetEmotion.WINK)
        val engine = PetEngine(petSizePx, density, bounds, policy)
        val ledge = LedgeBounds(100, 1600, 980, 1720, "com.whatsapp", true)
        engine.updateActiveLedge(ledge)
        repeat(300) {
            if (engine.state == PetState.PEEKING) return@repeat
            engine.step(0.03f)
        }
        assertEquals(PetState.PEEKING, engine.state)

        engine.onTouchDown()
        engine.onTapped()
        assertEquals(PetState.PEEKING, engine.state)
        assertEquals(ledge.top - petSizePx, engine.snapshot().y)
        assertEquals(PetEmotion.SURPRISED, engine.snapshot().appearance.emotion)
        assertEquals(500L, engine.nextScheduledEventDelayMs())

        engine.onScheduledEventFired()
        assertEquals(PetEmotion.WINK, engine.snapshot().appearance.emotion)
        assertEquals(1_600L, engine.nextScheduledEventDelayMs())

        engine.onScheduledEventFired()
        assertEquals(PetEmotion.IDLE, engine.snapshot().appearance.emotion)
        assertEquals(PetState.PEEKING, engine.state)
    }

    @Test
    fun discreteBlinkAndAmbientReadingSleepingWorkAtZeroFps() {
        val policy = DeterministicPolicy(blinkDelayMs = 3_000L, ambientDelayMs = 8_000L)
        val engine = PetEngine(petSizePx, density, bounds, policy)
        repeat(400) {
            if (engine.state == PetState.IDLE) return@repeat
            engine.step(0.04f)
        }
        assertEquals(PetState.IDLE, engine.state)

        // Wait through parachute HAPPY settle emote
        if (engine.emotion != PetEmotion.IDLE) {
            engine.onScheduledEventFired()
        }
        assertEquals(PetEmotion.IDLE, engine.emotion)
        assertEquals(3_000L, engine.nextScheduledEventDelayMs())

        // Blink start -> Blink end
        engine.onScheduledEventFired()
        assertTrue(engine.snapshot().appearance.isBlinking)
        assertEquals(140L, engine.nextScheduledEventDelayMs())

        engine.onScheduledEventFired()
        assertFalse(engine.snapshot().appearance.isBlinking)
        assertFalse(engine.isAnimating)

        // Queue READING then SLEEP
        policy.activityQueue.addLast(AmbientActivity.READ)
        policy.activityQueue.addLast(AmbientActivity.SLEEP)

        // Advance until ambient event fires -> READING
        var safety = 0
        while (engine.state != PetState.READING && safety < 10) {
            engine.onScheduledEventFired()
            safety++
        }
        assertEquals(PetState.READING, engine.state)
        assertEquals(PetPose.READING, engine.snapshot().appearance.pose)
        assertFalse(engine.isAnimating)

        // Finish reading -> back to IDLE -> SLEEP
        safety = 0
        while (engine.state != PetState.SLEEPING && safety < 10) {
            engine.onScheduledEventFired()
            safety++
        }
        assertEquals(PetState.SLEEPING, engine.state)
        assertEquals(PetPose.SLEEPING, engine.snapshot().appearance.pose)
        assertEquals(PetEmotion.SLEEPY, engine.snapshot().appearance.emotion)
        assertTrue(engine.snapshot().appearance.showZzz)
        assertFalse(engine.isAnimating)
    }

    @Test
    fun updatePetSizeRealignsFloorAndLedgeAnchorCleanly() {
        val engine = PetEngine(petSizePx, density, bounds, DeterministicPolicy())
        repeat(400) {
            if (engine.state == PetState.IDLE) return@repeat
            engine.step(0.04f)
        }
        val floorBottom = bounds.heightPx - bounds.bottomInsetPx
        assertEquals(floorBottom - 90, engine.snapshot().y)

        engine.updatePetSize(150) // 50dp * 3
        assertEquals(floorBottom - 150, engine.snapshot().y)

        val ledge = LedgeBounds(100, 1500, 980, 1620, "com.whatsapp", true)
        engine.updateActiveLedge(ledge)
        repeat(200) {
            if (engine.state == PetState.PEEKING) return@repeat
            engine.step(0.03f)
        }
        assertEquals(ledge.top - 150, engine.snapshot().y)

        engine.updatePetSize(72) // 24dp * 3
        assertEquals(PetState.PEEKING, engine.state)
        assertEquals(ledge.top - 72, engine.snapshot().y)
    }
}
