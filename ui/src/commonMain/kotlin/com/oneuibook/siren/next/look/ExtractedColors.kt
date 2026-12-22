package com.oneuibook.siren.next.look

/**
 * MusicBackgroundEffect: the colours one cover gives the background (opaque ARGB).
 *
 * - [primary]: the cover's most present colour, the widest glow.
 * - [secondary]: a second colour of the cover, clearly apart from [primary], the second glow.
 * - [accent]: the cover's most vivid colour apart from both, the small glow.
 * - [background]: the cover's overall tone, the base under everything and the hue of the tint.
 * - [dark]: the share of the cover that is near black (0..1). User 12-15 "블러 색 확인좀. 내 생각엔 까만톤이 되어야 하는데"
 *   (Spider-Verse: a black cover with red and lavender eyes gave a pink background): the glows are as strong as the
 *   cover is coloured ([GlowGradientGenerator.lit]).
 *
 * (The module lives in `musicbackground/`, in the app's package as the project's rules ask for new Kotlin files.)
 */
data class ExtractedColors(
    val primary: Int,
    val secondary: Int,
    val accent: Int,
    val background: Int,
    val dark: Float = 0f,
) {
    companion object {
        /** No cover (or one that could not be read): a neutral dark grey, so nothing of another song shows. */
        @JvmField
        val NONE = ExtractedColors(0xFF3A3A40.toInt(), 0xFF2C2C32.toInt(), 0xFF46464E.toInt(), 0xFF1E1E22.toInt())
    }
}
