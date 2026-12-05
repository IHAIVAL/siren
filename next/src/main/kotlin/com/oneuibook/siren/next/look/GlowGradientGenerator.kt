package com.oneuibook.siren.next.look

import android.graphics.Color
import android.graphics.RadialGradient
import android.graphics.Shader

/**
 * MusicBackgroundEffect, layer 2: several radial glows in the cover's colours ([GlowConfig]), not one gradient.
 *
 * - Primary: the cover's main colour, the widest and strongest ([PRIMARY_RADIUS], [PRIMARY_ALPHA]).
 * - Secondary: its second colour, elsewhere, wide and soft.
 * - Accent: its most vivid colour, small and faint, a point of colour.
 *
 * Upright, the primary comes in from the right side half way down, the secondary from the bottom left and the accent
 * from the top left, so the colours run diagonally into one another around the cover (as in the reference, where mint,
 * green and teal meet). Wide, the cover is on the left: the primary comes from the top right, the secondary from the
 * bottom right and the accent from the middle, so the colour reaches across the right side where the title and controls
 * are, laid out for that shape rather than the upright one stretched.
 *
 * Each glow fades along (1 - t²)² from its middle to nothing at its radius: no slope left at the edge, so no ring or
 * line shows anywhere. Values are the starting values of the brief, tuned by eye against the reference screenshots.
 */
object GlowGradientGenerator {
    // (the brief's starting values were 0.45 / 0.35 / 0.25: next to the reference screenshots the blur's mean colour
    // swallowed them and the background read as one muddy green; still see-through, so the blur shows under them)
    const val PRIMARY_ALPHA = 0.62f
    const val SECONDARY_ALPHA = 0.54f
    const val ACCENT_ALPHA = 0.40f
    /** Shares of the background's longer side. */
    const val PRIMARY_RADIUS = 0.9f
    const val SECONDARY_RADIUS = 0.75f
    const val ACCENT_RADIUS = 0.55f

    /** Stops of the fall-off ([STOPS] + 1 of them). */
    private const val STOPS = 8
    private val POS = FloatArray(STOPS + 1) { it / STOPS.toFloat() }
    private val FALL = FloatArray(STOPS + 1) { val t = it / STOPS.toFloat(); val q = 1f - t * t; q * q }

    /**
     * A cover colour as light: brighter and clearer than the cover's pixel, the same hue (a grey stays grey). The
     * reference's glows are its cover's colours lit up (mint, lime, teal), not its darker greens.
     */
    @JvmStatic
    fun luminous(col: Int): Int {
        val h = FloatArray(3)
        Color.colorToHSV(col, h)
        if (h[1] >= 0.12f) h[1] = (h[1] * 1.1f).coerceIn(0.38f, 0.72f)
        h[2] = maxOf(h[2], LUMINOUS_V).coerceAtMost(0.95f)
        return Color.HSVToColor(h)
    }
    const val LUMINOUS_V = 0.86f

    @JvmStatic
    fun generate(e: ExtractedColors): GlowConfig {
        val c = ExtractedColors(luminous(e.primary), luminous(e.secondary), luminous(e.accent), e.background)
        return place(c)
    }

    private fun place(c: ExtractedColors): GlowConfig = GlowConfig(
        portrait = listOf(
            GlowSpot(c.primary, 1.05f, 0.52f, PRIMARY_RADIUS, PRIMARY_ALPHA),
            GlowSpot(c.secondary, -0.05f, 1.0f, SECONDARY_RADIUS, SECONDARY_ALPHA),
            GlowSpot(c.accent, 0.08f, 0.14f, ACCENT_RADIUS, ACCENT_ALPHA),
        ),
        landscape = listOf(
            GlowSpot(c.primary, 0.92f, -0.05f, PRIMARY_RADIUS, PRIMARY_ALPHA),
            GlowSpot(c.secondary, 0.80f, 1.05f, SECONDARY_RADIUS, SECONDARY_ALPHA),
            GlowSpot(c.accent, 0.45f, 0.62f, ACCENT_RADIUS, ACCENT_ALPHA),
        ),
    )

    @JvmStatic
    fun generate(c: ExtractedColors, coverKey: String): GlowConfig {
        BlurBitmapCache.glows.get(coverKey)?.let { return it }
        val g = generate(c)
        BlurBitmapCache.glows.put(coverKey, g)
        return g
    }

    /** The shader of [s] over a background at ([left], [top]), [w] x [h]; [k] multiplies its strength. */
    @JvmStatic
    fun shader(s: GlowSpot, left: Float, top: Float, w: Float, h: Float, k: Float = 1f): RadialGradient {
        val r = maxOf(w, h) * s.radius
        val a = (s.alpha * k).coerceIn(0f, 1f) * Color.alpha(s.color) / 255f
        val cols = IntArray(STOPS + 1) { Ui.alpha(s.color or 0xFF000000.toInt(), a * FALL[it]) }
        return RadialGradient(left + w * s.x, top + h * s.y, maxOf(1f, r), cols, POS, Shader.TileMode.CLAMP)
    }
}
