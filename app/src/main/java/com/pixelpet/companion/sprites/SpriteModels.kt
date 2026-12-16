package com.pixelpet.companion.sprites

/**
 * Pure Kotlin sprite grid constants and layered pixel art containers (JVM-testable).
 */
object SpritePalette {
    const val GRID_SIZE = 24
    const val FACE_WIDTH = 12
    const val FACE_HEIGHT = 6

    const val TRANSPARENT: Int = PetPalette.TRANSPARENT
    const val BLACK: Int = PetPalette.OUTLINE
    const val WHITE: Int = PetPalette.BODY_CREAM
    const val LIGHT_GRAY: Int = PetPalette.BODY_SHADOW
    const val MID_GRAY: Int = PetPalette.SLATE_GRAY

    fun charToColor(ch: Char): Int = PetPalette.charToColor(ch)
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
    val tracksHeadOffset: Boolean = slot == OutfitSlot.HEAD || slot == OutfitSlot.EYES || slot == OutfitSlot.NECK
)
