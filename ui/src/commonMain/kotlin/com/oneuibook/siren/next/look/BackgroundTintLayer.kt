package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader

/**
 * The tint of one background: [color] laid over it top to bottom at [alphas] (at [BackgroundTintLayer.STOPS]).
 * [maxLum] is the brightest the tinted background gets anywhere (relative luminance), for layers drawn over it that
 * need to know (the lyrics' veil).
 */
data class TintConfig(val color: Int, val alphas: FloatArray, val maxLum: Double) {
    override fun equals(other: Any?): Boolean =
        other is TintConfig && other.color == color && other.alphas.contentEquals(alphas) && other.maxLum == maxLum
    override fun hashCode(): Int = color * 31 + alphas.contentHashCode()

    companion object {
        /** Until a background's own tint is known: a light, even darkening. */
        @JvmField val DEFAULT = TintConfig(0xFF101014.toInt(), floatArrayOf(0.1f, 0.12f, 0.25f, 0.45f, 0.6f), 0.2)
    }
}

/**
 * MusicBackgroundEffect, layer 3: a tint over blur and glow, its own layer.
 *
 * It keeps the background from getting too bright for what is drawn over it (white status bar icons, the white lyric
 * line, the controls' glass), keeps one cast over the whole (the cover's own overall tone, made dark, not black), and
 * leaves the cover's colours visible. Its strength is worked out for each background from the background itself
 * ([compute]): a dark cover gets almost none ([MIN_ALPHA]), a light one as much as it needs, more towards the bottom
 * where the controls are. The light theme allows a brighter background than the dark one.
 */
class BackgroundTintLayer {
    // (no DITHER_FLAG, as the player's own darkening before it: in software its 1-level grain added to the background
    // picture's and the mirror's own made the grain the mirror's smoothness check reads where it melts into this)
    private val paint = Paint()
    private var shader: LinearGradient? = null
    private var shaderKey = 0

    /** Draws the tint of [to] (blended from [from] by [mix] while a song changes) over [rect] at [alpha]. */
    fun draw(c: Canvas, rect: RectF, from: TintConfig?, to: TintConfig, mix: Float, alpha: Float) {
        if (alpha <= 0.004f) return
        val m = if (from == null) 1f else mix.coerceIn(0f, 1f)
        val col = if (from == null) to.color else Ui.mix(from.color, to.color, m)
        val cols = IntArray(STOPS.size) {
            val a = if (from == null) to.alphas[it] else from.alphas[it] + (to.alphas[it] - from.alphas[it]) * m
            Ui.alpha(col, a)
        }
        val key = (cols.contentHashCode() * 31 + rect.top.toBits()) * 31 + rect.bottom.toBits()
        if (shader == null || key != shaderKey) {
            shader = LinearGradient(0f, rect.top, 0f, rect.bottom, cols, STOPS, Shader.TileMode.CLAMP)
            shaderKey = key
        }
        paint.shader = shader
        paint.alpha = (255 * alpha.coerceIn(0f, 1f)).toInt()
        c.drawRect(rect, paint)
    }

    companion object {
        /** Where the tint's strengths are set, top (status bar) to bottom (controls). */
        @JvmField val STOPS = floatArrayOf(0f, 0.12f, 0.45f, 0.75f, 1f)
        /**
         * The brightest each band may be (relative luminance) under white: about 2.4:1 at the top and around the
         * cover, 3.2:1 by the title, 4.3:1 at the controls (dark theme). The light theme is brighter, close to the
         * reference's pastel background: its controls sit on the light glass card, which carries their contrast.
         */
        @JvmField val MAX_LUM_DARK = doubleArrayOf(0.40, 0.40, 0.28, 0.19, 0.16)
        @JvmField val MAX_LUM_LIGHT = doubleArrayOf(0.60, 0.60, 0.48, 0.40, 0.38)
        const val MIN_ALPHA = 0.05f
        const val MAX_ALPHA = 0.92f

        /**
         * The tint for a background whose blur and glow are drawn small in [sample] (its shape the background's), with
         * colours [colors], for the dark theme or not.
         */
        @JvmStatic
        fun compute(sample: Bitmap, colors: ExtractedColors, dark: Boolean): TintConfig {
            val hsv = FloatArray(3)
            Color.colorToHSV(colors.background, hsv)
            hsv[1] = minOf(hsv[1], 0.55f)
            hsv[2] = if (dark) 0.06f else 0.10f
            val tint = Color.HSVToColor(hsv)
            val w = sample.width
            val h = sample.height
            val px = IntArray(w * h)
            sample.getPixels(px, 0, w, 0, 0, w, h)
            val limits = if (dark) MAX_LUM_DARK else MAX_LUM_LIGHT
            val alphas = FloatArray(STOPS.size)
            var maxAfter = 0.0
            for (i in STOPS.indices) {
                val y0 = ((STOPS[i] - 0.08f) * h).toInt().coerceIn(0, h - 1)
                val y1 = ((STOPS[i] + 0.08f) * h).toInt().coerceIn(y0 + 1, h)
                // the band's brightest pixels (the blur is smooth: no stray pixel to ignore)
                var lo = MIN_ALPHA
                if (bandMax(px, w, y0, y1, tint, lo) > limits[i]) {
                    var hi = MAX_ALPHA
                    repeat(12) {
                        val mid = (lo + hi) / 2f
                        if (bandMax(px, w, y0, y1, tint, mid) > limits[i]) lo = mid else hi = mid
                    }
                    lo = hi
                }
                alphas[i] = lo
            }
            // the tint at each row as drawn (between the stops), for the brightest point after it
            for (y in 0 until h) {
                val t = (y + 0.5f) / h
                val a = alphaAt(alphas, t)
                maxAfter = maxOf(maxAfter, bandMax(px, w, y, y + 1, tint, a))
            }
            return TintConfig(tint, alphas, maxAfter)
        }

        /** The tint's strength at [t] (0 top, 1 bottom) between the stops. */
        @JvmStatic
        fun alphaAt(alphas: FloatArray, t: Float): Float {
            for (i in 1 until STOPS.size) {
                if (t <= STOPS[i]) {
                    val u = (t - STOPS[i - 1]) / (STOPS[i] - STOPS[i - 1])
                    return alphas[i - 1] + (alphas[i] - alphas[i - 1]) * u
                }
            }
            return alphas[alphas.size - 1]
        }

        private fun bandMax(px: IntArray, w: Int, y0: Int, y1: Int, tint: Int, a: Float): Double {
            var m = 0.0
            for (y in y0 until y1) for (x in 0 until w) {
                val c = Ui.mix(px[y * w + x] or 0xFF000000.toInt(), tint, a)
                m = maxOf(m, Backdrops.lum((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF))
            }
            return m
        }
    }
}
