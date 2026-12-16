package com.pixelpet.companion.sprites

/**
 * Pure Kotlin sprite grid constants and layered pixel art containers (JVM-testable).
 */
object SpritePalette {
    const val GRID_SIZE = 24
    const val FACE_WIDTH = 12
    const val FACE_HEIGHT = 6

    const val TRANSPARENT: Int = 0x00000000
    const val BLACK: Int = 0xFF000000.toInt()
    const val WHITE: Int = 0xFFFFFFFF.toInt()
    const val LIGHT_GRAY: Int = 0xFFD9D9D9.toInt()
    const val MID_GRAY: Int = 0xFF707070.toInt()

    fun charToColor(ch: Char): Int = when (ch) {
        '#' -> BLACK
        'W' -> WHITE
        'S' -> LIGHT_GRAY
        'G' -> MID_GRAY
        '.' -> TRANSPARENT
        else -> TRANSPARENT
    }
}

/**
 * 24x24 base silhouette layer with facial anchor coordinates.
 */
data class BodyLayer(
    val rows: List<String>,
    val faceLeft: Int = 6,
    val faceTop: Int = 10,
    val drawFace: Boolean = true
)

/**
 * 12x6 facial expression layer ('.' leaves the underlying body pixel visible).
 */
data class FaceLayer(
    val rows: List<String>
)

/**
 * Bounding-box prop overlay composited on top of body + face.
 */
data class PropOverlay(
    val topRow: Int,
    val leftCol: Int,
    val rows: List<String>
)

/**
 * Slot classification for automatic outfit collision suppression with props.
 */
enum class OutfitSlot {
    HEAD,
    EYES,
    NECK,
    BODY
}

/**
 * Modular daily / seasonal / holiday outfit overlay rendered over base body + face.
 */
data class OutfitOverlay(
    val slot: OutfitSlot,
    val topRow: Int,
    val leftCol: Int,
    val rows: List<String>,
    val tracksHeadOffset: Boolean = slot == OutfitSlot.HEAD || slot == OutfitSlot.EYES
)
