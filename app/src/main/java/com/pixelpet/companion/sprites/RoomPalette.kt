package com.pixelpet.companion.sprites

/**
 * Furniture colours (Dec. 2026, "gedämpft"): warm, muted tones so the room stays calm and the cream-white pet with its
 * black outline is the one thing that stands out. Same letters as [PetPalette] (sprites stay readable), but:
 * - no black outline: '#' is a soft dark brown-grey, used only for tiny details (knobs, burners, pillow face);
 * - lower-case letters are the darker shade of the same colour – [RoomSprites] edges every shape with it
 *   instead of a black outline.
 * Everything is darker than the pet's body ([PetPalette.BODY_CREAM]) so the pet is always the brightest pixel.
 */
object RoomPalette {
    private val COLORS: Map<Char, Int> = mapOf(
        '#' to 0xFF463C36.toInt(),
        'W' to 0xFFD8CEC1.toInt(), 'w' to 0xFFB3A797.toInt(),   // warm off-white (ceramic, mattress)
        'S' to 0xFFC5B9AA.toInt(), 's' to 0xFFA89C8D.toInt(),   // light shade
        'D' to 0xFF7B6253.toInt(), 'd' to 0xFF5E4B40.toInt(),   // wood
        'C' to 0xFFAE8170.toInt(), 'c' to 0xFF8C6557.toInt(),   // dusty terracotta fabric (couch)
        'O' to 0xFFB5876A.toInt(), 'o' to 0xFF93694F.toInt(),   // clay / terracotta
        'R' to 0xFF9E6A60.toInt(), 'r' to 0xFF7E524A.toInt(),   // muted brick
        'Y' to 0xFFC4A673.toInt(), 'y' to 0xFFA2875A.toInt(),   // ochre / brass
        'L' to 0xFF83957A.toInt(), 'l' to 0xFF66775F.toInt(),   // sage
        'B' to 0xFF74848F.toInt(), 'b' to 0xFF5B6A74.toInt(),   // dusty blue-grey
        'I' to 0xFFA3B3B5.toInt(), 'i' to 0xFF859698.toInt(),   // pale glass / water
        'G' to 0xFF7C756E.toInt(), 'g' to 0xFF615A54.toInt(),   // warm grey (metal)
        'T' to 0xFF3A3533.toInt(),                              // switched-off TV screen
    )

    val VALID_CHARS: Set<Char> = COLORS.keys + '.'

    fun charToColor(ch: Char): Int = COLORS[ch] ?: PetPalette.TRANSPARENT

    /** Darker shade of [ch] (edge colour of a shape). */
    fun shadeOf(ch: Char): Char = when {
        ch == 'T' || ch == '#' -> '#'
        ch.isUpperCase() && COLORS.containsKey(ch.lowercaseChar()) -> ch.lowercaseChar()
        else -> ch
    }

    /** True for [color] values brighter than any furniture colour may be (the pet's body). */
    fun isDarkerThanPet(color: Int): Boolean = luminance(color) < luminance(PetPalette.BODY_CREAM)

    fun luminance(color: Int): Float {
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    fun allColors(): Collection<Int> = COLORS.values
}
