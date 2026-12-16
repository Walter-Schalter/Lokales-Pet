package com.pixelpet.companion.sprites

/**
 * Central cozy color palette for the 35dp "Lebendiger Begleiter" pixel companion.
 * Muted, cohesive cozy tones with zero harsh neon; every outline uses crisp #141414.
 */
object PetPalette {
    const val TRANSPARENT: Int = 0x00000000
    const val OUTLINE: Int = 0xFF141414.toInt()       // '#' - deep crisp outline & solid eyes
    const val BODY_CREAM: Int = 0xFFFFFDF7.toInt()    // 'W' - warm cream-white body & paper/bubble fill
    const val BODY_SHADOW: Int = 0xFFE2E6EC.toInt()   // 'S' - subtle 1px bottom shadow & light shading

    const val STEEL_BLUE: Int = 0xFF4A7FA7.toInt()    // 'B' - scarf, beanie, cap, umbrella, blue yoyo
    const val ICE_BLUE: Int = 0xFF8BB8D9.toInt()      // 'I' - raindrops, soap bubbles, tractor beam, glass
    const val WARM_RED: Int = 0xFFD95B5B.toInt()      // 'R' - santa hat, heart, ladybug, red umbrella, red yoyo
    const val CORAL_BLUSH: Int = 0xFFF29C9C.toInt()   // 'C' - blush cheeks, flower, bubblegum, hula hoop
    const val SAGE_GREEN: Int = 0xFF6BA376.toInt()    // 'L' - head leaf, potted plant, clover, net/nature
    const val HONEY_YELLOW: Int = 0xFFE8B948.toInt()  // 'Y' - stars, chick, campfire core, pancake, lightning
    const val WARM_ORANGE: Int = 0xFFE0874B.toInt()   // 'O' - campfire flame, carrot nose, autumn leaf, butterfly
    const val WARM_WOOD: Int = 0xFF8C6A52.toInt()     // 'D' - armchair, desk, easel, box, guitar, logs
    const val SLATE_GRAY: Int = 0xFF5A6270.toInt()    // 'G' - telescope, dumbbells, TV, laptop, UFO, kitten

    val VALID_CHARS: Set<Char> = setOf(
        '.', '#', 'W', 'S',
        'B', 'I', 'R', 'C', 'L', 'Y', 'O', 'D', 'G'
    )

    fun charToColor(ch: Char): Int = when (ch) {
        '.' -> TRANSPARENT
        '#' -> OUTLINE
        'W' -> BODY_CREAM
        'S' -> BODY_SHADOW
        'B' -> STEEL_BLUE
        'I' -> ICE_BLUE
        'R' -> WARM_RED
        'C' -> CORAL_BLUSH
        'L' -> SAGE_GREEN
        'Y' -> HONEY_YELLOW
        'O' -> WARM_ORANGE
        'D' -> WARM_WOOD
        'G' -> SLATE_GRAY
        else -> TRANSPARENT
    }
}
