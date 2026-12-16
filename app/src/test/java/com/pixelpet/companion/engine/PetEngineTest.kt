package com.pixelpet.companion.engine

import com.pixelpet.companion.state.LedgeBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PetEngineTest {

    private val density = 3f
    private val petSizePx = 192 // 64dp * 3
    private val bounds = PetScreenBounds(
        widthPx = 1080,
        heightPx = 2400,
        topInsetPx = 120,
        bottomInsetPx = 60,
    )

    private class DeterministicPolicy(
        private val idleDelayMs: Long = 2_000L,
        private val walkDurationSec: Float = 1.0f,
    ) : PetBehaviorPolicy {
        override fun nextIdleDelayMs(mood: PetMood): Long = idleDelayMs
        override fun nextWalkDurationSec(mood: PetMood): Float = walkDurationSec
        override fun nextWalkDirection(
            current: PetDirection,
            xPx: Int,
            maxXPx: Int,
        ): PetDirection = current
    }

    @Test
    fun gravityDropsPetToFloorAndStopsAnimatingAtZeroFps() {
        val engine = PetEngine(petSizePx, density, bounds, DeterministicPolicy())
        assertEquals(PetState.FALL, engine.state)
        assertTrue(engine.isAnimating)

        repeat(200) {
            if (engine.state == PetState.IDLE) return@repeat
            engine.step(0.05f)
        }

        val expectedFloorY = bounds.heightPx - bounds.bottomInsetPx - petSizePx
        assertEquals(PetState.IDLE, engine.state)
        assertEquals(expectedFloorY, engine.snapshot().y)
        assertFalse(engine.isAnimating)
        assertNotNull(engine.nextRestWakeDelayMs())
    }

    @Test
    fun fallingPetLandsPixelExactOnActiveLedgeAndRestsAtZeroFps() {
        val engine = PetEngine(petSizePx, density, bounds, DeterministicPolicy())
        val ledge = LedgeBounds(
            left = 100,
            top = 1500,
            right = 980,
            bottom = 1620,
            sourcePackage = "com.whatsapp",
            isFocused = true,
        )
        engine.updateActiveLedge(ledge)

        repeat(150) {
            if (engine.state == PetState.SIT_ON_LEDGE) return@repeat
            engine.step(0.03f)
        }

        assertEquals(PetState.SIT_ON_LEDGE, engine.state)
        assertEquals(ledge.top - petSizePx, engine.snapshot().y)
        assertFalse(engine.isAnimating)
        assertNull(engine.nextRestWakeDelayMs())
    }

    @Test
    fun removingLedgeWhileSittingTransitionsToFallUntilFloor() {
        val engine = PetEngine(petSizePx, density, bounds, DeterministicPolicy())
        val ledge = LedgeBounds(
            left = 120,
            top = 1400,
            right = 960,
            bottom = 1520,
            sourcePackage = "com.google.android.apps.bard",
        )
        engine.updateActiveLedge(ledge)
        repeat(150) {
            if (engine.state == PetState.SIT_ON_LEDGE) return@repeat
            engine.step(0.03f)
        }
        assertEquals(PetState.SIT_ON_LEDGE, engine.state)

        engine.updateActiveLedge(null)
        assertEquals(PetState.FALL, engine.state)
        assertTrue(engine.isAnimating)

        repeat(150) {
            if (engine.state == PetState.IDLE) return@repeat
            engine.step(0.03f)
        }
        assertEquals(PetState.IDLE, engine.state)
        assertEquals(bounds.heightPx - bounds.bottomInsetPx - petSizePx, engine.snapshot().y)
    }

    @Test
    fun shiftingLedgeTracksVerticalKeyboardMovement() {
        val engine = PetEngine(petSizePx, density, bounds, DeterministicPolicy())
        val initialLedge = LedgeBounds(80, 1900, 1000, 2040, "com.whatsapp", true)
        engine.updateActiveLedge(initialLedge)
        repeat(200) {
            if (engine.state == PetState.SIT_ON_LEDGE) return@repeat
            engine.step(0.03f)
        }
        assertEquals(1900 - petSizePx, engine.snapshot().y)

        val shiftedLedge = LedgeBounds(80, 1280, 1000, 1420, "com.whatsapp", true)
        engine.updateActiveLedge(shiftedLedge)
        assertEquals(PetState.SIT_ON_LEDGE, engine.state)
        assertEquals(1280 - petSizePx, engine.snapshot().y)
    }

    @Test
    fun dragClampsToBoundsAndThrowBouncesOffScreenEdge() {
        val engine = PetEngine(petSizePx, density, bounds, DeterministicPolicy())
        engine.onDragStart()
        assertEquals(PetState.DRAG, engine.state)
        assertFalse(engine.isAnimating)

        engine.onDragMove(-150f, -50f)
        assertEquals(0, engine.snapshot().x)
        assertEquals(bounds.topInsetPx, engine.snapshot().y)

        engine.onDragMove(100f, 500f)
        engine.onDragEnd(throwVxPxPerSec = -2000f, throwVyPxPerSec = -300f)
        assertEquals(PetState.FALL, engine.state)
        assertTrue(engine.isAnimating)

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
    fun wakeFromIdleWalksAnimatesFramesAndReturnsToIdle() {
        val engine = PetEngine(petSizePx, density, bounds, DeterministicPolicy(walkDurationSec = 0.6f))
        repeat(200) {
            if (engine.state == PetState.IDLE) return@repeat
            engine.step(0.05f)
        }
        assertEquals(PetState.IDLE, engine.state)

        val startX = engine.snapshot().x
        engine.onWakeUpFromRest()
        assertEquals(PetState.WALK, engine.state)
        assertTrue(engine.isAnimating)

        val seenFrames = mutableSetOf<PetSpriteFrame>()
        repeat(30) {
            if (engine.state == PetState.IDLE) return@repeat
            engine.step(0.05f)
            seenFrames.add(engine.snapshot().frame)
        }

        assertEquals(PetState.IDLE, engine.state)
        assertTrue(engine.snapshot().x != startX)
        assertTrue(seenFrames.contains(PetSpriteFrame.WALK_1))
    }

    @Test
    fun newLedgeWhileIdleTriggersHopArcOntoLedge() {
        val engine = PetEngine(petSizePx, density, bounds, DeterministicPolicy())
        repeat(200) {
            if (engine.state == PetState.IDLE) return@repeat
            engine.step(0.05f)
        }
        assertEquals(PetState.IDLE, engine.state)

        val ledge = LedgeBounds(120, 1750, 960, 1890, "com.android.chrome", true)
        engine.updateActiveLedge(ledge)
        assertEquals(PetState.FALL, engine.state)

        repeat(150) {
            if (engine.state == PetState.SIT_ON_LEDGE) return@repeat
            engine.step(0.025f)
        }
        assertEquals(PetState.SIT_ON_LEDGE, engine.state)
        assertEquals(ledge.top - petSizePx, engine.snapshot().y)
    }

    @Test
    fun allProceduralSpriteGridsAre16x16WithValidPaletteCharsAndBottomFeet() {
        assertEquals(PetSpriteFrame.entries.size, ProceduralPetSpriteProvider.SPRITE_GRIDS.size)

        ProceduralPetSpriteProvider.SPRITE_GRIDS.forEach { (frame, rows) ->
            assertEquals("Frame $frame height", 16, rows.size)
            rows.forEachIndexed { rowIdx, row ->
                assertEquals("Frame $frame row $rowIdx length", 16, row.length)
                row.forEach { ch ->
                    assertTrue(
                        "Invalid palette char '$ch' in $frame row $rowIdx",
                        ch in ProceduralPetSpriteProvider.PALETTE,
                    )
                }
            }

            if (frame == PetSpriteFrame.IDLE ||
                frame == PetSpriteFrame.WALK_1 ||
                frame == PetSpriteFrame.WALK_2 ||
                frame == PetSpriteFrame.SIT
            ) {
                assertTrue(
                    "Frame $frame must touch row 15 for flush ledge alignment",
                    rows[15].any { it != '.' },
                )
            }
        }
    }
}
