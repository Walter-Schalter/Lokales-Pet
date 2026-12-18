package com.pixelpet.companion.engine

/**
 * Point 7 room change: the pet steps away from the camera, ONE door pops up just left of the camera (never on
 * both sides), opens, the pet walks in (cut off at the door opening), the room changes while it is inside,
 * it comes back out through the same door into the new room, the door closes and vanishes with dust.
 * Pure Kotlin keyframes, like [ZoneCrossingAnimator].
 */
class RoomDoorAnimator(
    val from: PetRoom,
    val to: PetRoom,
    private val g: Geometry,
    private val startMs: Long,
) {
    /** [restX] = pet x at the camera; [doorRight] = right edge of the door (pet's right edge at rest). */
    data class Geometry(
        val restX: Float,
        val anchorY: Float,
        val floorY: Float,
        val petSize: Float,
        val homeMinX: Float,
        val holeLeft: Float,
        val holeRight: Float,
        val holeBottom: Float,
    )

    data class Frame(
        val x: Float,
        val y: Float,
        val pose: PetPose,
        val emotion: PetEmotion,
        val direction: PetDirection,
        val clip: CameraClip,
        val door: ZoneRoomDoor?,
        /** True once the new room is shown (the pet is inside the door). */
        val showNewRoom: Boolean,
    )

    private class Step(val ms: Long, val render: (t: Float, localMs: Long) -> Frame)

    private val unit = g.petSize / 24f
    val doorRight = g.restX + g.petSize
    val doorLeft = doorRight - DOOR_WIDTH_UNITS * unit
    private val openingLeft = doorLeft + POST_UNITS * unit
    /** Where the pet waits left of the door (clamped into the home zone). */
    val standX = maxOf(g.homeMinX, doorLeft - g.petSize - unit)
    private val insideX = openingLeft
    private val holeClip = CameraClip(g.holeLeft, g.holeRight, g.holeBottom)
    private val doorClip = CameraClip(openingLeft, BIG, BIG)

    private val steps: List<Step> = buildSteps()
    val totalMs: Long = steps.sumOf { it.ms }
    private var dustEmitted = false

    fun isDone(nowMs: Long): Boolean = nowMs - startMs >= totalMs

    fun frame(nowMs: Long): Frame {
        var local = (nowMs - startMs).coerceAtLeast(0L)
        for (step in steps) {
            if (local < step.ms) return step.render((local.toFloat() / step.ms).coerceIn(0f, 1f), local)
            local -= step.ms
        }
        return steps.last().render(1f, steps.last().ms)
    }

    /** True exactly once, when the door starts to vanish (the engine emits a dust puff there). */
    fun takeDustCue(nowMs: Long): Boolean {
        if (dustEmitted || nowMs - startMs < totalMs - VANISH_MS) return false
        dustEmitted = true
        return true
    }

    val dustCenterX: Float get() = (doorLeft + doorRight) / 2f

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
    private fun walkPose(ms: Long) = if ((ms / 140L) % 2L == 0L) PetPose.WALK_A else PetPose.WALK_B
    private fun door(open: Float, scale: Float) = ZoneRoomDoor(doorLeft, doorRight, g.floorY, open, scale)

    private fun f(
        x: Float,
        pose: PetPose = PetPose.IDLE,
        emotion: PetEmotion = PetEmotion.HAPPY,
        direction: PetDirection = PetDirection.RIGHT,
        clip: CameraClip = holeClip,
        door: ZoneRoomDoor? = null,
        newRoom: Boolean = false,
    ) = Frame(x, g.anchorY, pose, emotion, direction, clip, door, newRoom)

    private fun buildSteps(): List<Step> = listOf(
        // 1. step away from the camera so the door has room
        Step(450L) { t, ms -> f(lerp(g.restX, standX, t), walkPose(ms), direction = PetDirection.LEFT) },
        // 2. the door pops up, the pet turns towards it
        Step(320L) { t, _ -> f(standX, emotion = PetEmotion.CURIOUS, door = door(0f, t)) },
        // 3. it opens
        Step(300L) { t, _ -> f(standX, door = door(t, 1f)) },
        // 4. walk in, cut off at the opening
        Step(700L) { t, ms -> f(lerp(standX, insideX, t), walkPose(ms), clip = doorClip, door = door(1f, 1f)) },
        // 5. inside: the room changes
        Step(450L) { _, _ -> f(insideX, clip = doorClip, door = door(1f, 1f), newRoom = true) },
        // 6. come back out of the same door into the new room
        Step(700L) { t, ms ->
            f(lerp(insideX, standX, t), walkPose(ms), direction = PetDirection.LEFT, clip = doorClip, door = door(1f, 1f), newRoom = true)
        },
        // 7. the door closes behind it …
        Step(260L) { t, _ -> f(standX, direction = PetDirection.RIGHT, door = door(1f - t, 1f), newRoom = true) },
        // 8. … and vanishes with a little dust
        Step(VANISH_MS) { t, _ -> f(standX, direction = PetDirection.RIGHT, door = door(0f, 1f - t), newRoom = true) },
    )

    companion object {
        const val DOOR_WIDTH_UNITS = 12f
        const val DOOR_HEIGHT_UNITS = 20f
        const val POST_UNITS = 2f
        private const val VANISH_MS = 380L
        private const val BIG = 1_000_000f

        /**
         * Width the room change needs between the home's left edge and the pet's resting spot at the camera:
         * the door covers the right part of the resting spot, the pet waits one door width (+ a step) further left.
         */
        fun neededWidth(petSize: Float): Float = (DOOR_WIDTH_UNITS + 2f) * petSize / 24f
    }
}
