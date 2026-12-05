package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.roundToInt

/**
 * MusicBackgroundEffect: the glows ([GlowConfig]) over the blur. The glows are see-through ([GlowGradientGenerator]'s
 * strengths), so the blurred cover always shows through them.
 *
 * They are painted once per glow and size into a small picture ([GLOW_PX] on its longer side) and that is drawn
 * stretched over the background, smoothed, like the blur under it. Not three full-screen radial gradients per frame:
 * those cost a fill of the whole screen each, and drawn in software (the screenshot tests, and a window drawn without
 * the GPU) a gradient that wide is quantised into steps of a few levels a pixel apart, read as faint rings where the
 * player's mirror melts into the background (ScreenChangeTest.reflectionIsSmooth, 2026-12-02). The glows are soft
 * all over (a quarter of the screen at the least), so the small picture loses nothing.
 */
class GlowBackgroundLayer {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dst = RectF()
    /** Pictures by glow config and size (the playing cover and the one fading out). */
    private val pictures = object : java.util.LinkedHashMap<String, Bitmap>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean = size > 4
    }

    fun draw(c: Canvas, rect: RectF, glow: GlowConfig, alpha: Float) {
        if (alpha <= 0.004f) return
        val w = rect.width()
        val h = rect.height()
        if (w < 1f || h < 1f) return
        val key = "${System.identityHashCode(glow)}|${glow.hashCode()}|${w.roundToInt()}|${h.roundToInt()}"
        val pic = pictures.getOrPut(key) { picture(glow, w, h) }
        paint.alpha = (255 * alpha.coerceIn(0f, 1f)).toInt()
        // (half a pixel of the picture past each edge: its outer pixels' centres sit on the background's edges)
        val sx = w / (pic.width - 1)
        val sy = h / (pic.height - 1)
        dst.set(rect.left - sx / 2f, rect.top - sy / 2f, rect.right + sx / 2f, rect.bottom + sy / 2f)
        val save = c.save()
        c.clipRect(rect)
        c.drawBitmap(pic, null, dst, paint)
        c.restoreToCount(save)
    }

    companion object {
        /**
         * The glows of [glow] for a [w] x [h] background painted on [c] over the box at ([l], [t]), [gw] x [gh] (a small
         * picture's pixel centres, from the first to the last: drawn with half a pixel past each edge, every glow lands
         * where it would be drawn at full size).
         */
        @JvmStatic
        fun paint(c: Canvas, glow: GlowConfig, w: Float, h: Float, l: Float, t: Float, gw: Float, gh: Float) {
            val p = Paint()
            for (spot in glow.spots(w, h)) {
                p.shader = GlowGradientGenerator.shader(spot, l, t, gw, gh)
                c.drawRect(0f, 0f, c.width.toFloat(), c.height.toFloat(), p)
            }
        }

        /** Pixels of the glow picture on the background's longer side. */
        const val GLOW_PX = 128

        /** [glow] for a [w] x [h] background, painted small: its pixel centres span the background edge to edge. */
        @JvmStatic
        fun picture(glow: GlowConfig, w: Float, h: Float): Bitmap {
            val s = GLOW_PX / maxOf(w, h)
            val pw = (w * s).roundToInt().coerceAtLeast(2)
            val ph = (h * s).roundToInt().coerceAtLeast(2)
            val b = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
            paint(Canvas(b), glow, w, h, 0.5f, 0.5f, (pw - 1).toFloat(), (ph - 1).toFloat())
            return b
        }
    }
}
