package com.oneuibook.siren.next.look

/**
 * MusicBackgroundEffect: the colours one cover gives the background (opaque ARGB).
 *
 * - [primary]: the cover's most present colour, the widest glow.
 * - [secondary]: a second colour of the cover, clearly apart from [primary], the second glow.
 * - [accent]: the cover's most vivid colour apart from both, the small glow.
 * - [background]: the cover's overall tone, the base under everything and the hue of the tint.
 *
 * (The module lives in `musicbackground/`, in the app's package as the project's rules ask for new Kotlin files.)
 */
data class ExtractedColors(
    val primary: Int,
    val secondary: Int,
    val accent: Int,
    val background: Int,
) {
    companion object {
        /** No cover (or one that could not be read): a neutral dark grey, so nothing of another song shows. */
        @JvmField
        val NONE = ExtractedColors(0xFF3A3A40.toInt(), 0xFF2C2C32.toInt(), 0xFF46464E.toInt(), 0xFF1E1E22.toInt())
    }
}
