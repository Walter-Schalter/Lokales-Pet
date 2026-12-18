package com.pixelpet.companion.engine

import org.junit.Assert.assertTrue

/** Test helper: no visible pixel of the pet may lie inside the camera hole. */
object CameraSafety {

    fun assertOffHole(
        snap: PetRenderSnapshot,
        petSize: Float = 108f,
        holeLeft: Float = 500f,
        holeRight: Float = 580f,
        holeBottom: Float = 110f
    ) {
        if (!snap.visible) return
        // Overlap of the pet sprite with the hole (screen top down to the hole's lower edge).
        val l = maxOf(snap.xPx, holeLeft)
        val r = minOf(snap.xPx + petSize, holeRight)
        val b = minOf(snap.yPx + petSize, holeBottom)
        if (r - l <= 0.5f || b <= 0f || snap.yPx >= holeBottom) return
        val clip = snap.cameraClip
        val covered = clip != null && clip.leftPx <= l + 0.5f && clip.rightPx >= r - 0.5f && clip.bottomPx >= b - 0.5f
        assertTrue(
            "Pet drawn over the camera hole: x=${snap.xPx} y=${snap.yPx} clip=$clip state=${snap.state}",
            covered
        )
    }
}
