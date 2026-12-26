package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.roundToInt

/**
 * MusicBackgroundEffect: the base colour and the blurred cover, scaled from the middle to cover the whole background
 * (the small blurred copy drawn large with filtering; no work per frame but the draw).
 *
 * With the glows on, the blur and the glows over it are put together once per cover and size into one small picture
 * ([picture], [PICTURE_PX] on the longer side) and that is drawn: one smoothed bitmap per frame, as the player's
 * blurred cover was before, instead of the blur and three full-screen radial gradients. Drawn in software (the
 * screenshot tests, a window drawn without the GPU) the wide gradients and a see-through picture over the blur each
 * left 1-3 level wobbles a pixel apart, read as a faint grain where the player's mirror melts into the background
 * (ScreenChangeTest.reflectionIsSmooth, 2026-12-02); it is also three fills of the screen fewer. Blur and glow stay
 * separate layers (each made on its own, each can be switched off); only their drawing is put together.
 */
class BlurBackgroundLayer {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val base = Paint()
    private val m = Matrix()
    private val dst = RectF()
    /** Pictures by blur, glow and size (the playing cover and the one fading out). */
    private val pictures = object : java.util.LinkedHashMap<String, Bitmap>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean = size > 4
    }

    /** The cover's overall tone over [rect] (under the blur; what shows when the blur is off). */
    fun drawBase(c: Canvas, rect: RectF, color: Int, alpha: Float) {
        if (alpha <= 0.004f) return
        base.color = Ui.alpha(color or 0xFF000000.toInt(), alpha)
        c.drawRect(rect, base)
    }

    fun draw(c: Canvas, rect: RectF, blurred: Bitmap?, alpha: Float) {
        if (alpha <= 0.004f || blurred == null || blurred.isRecycled) return
        val w = rect.width()
        val h = rect.height()
        val s = maxOf(w / blurred.width, h / blurred.height)
        m.setScale(s, s)
        m.postTranslate(rect.left + (w - blurred.width * s) / 2f, rect.top + (h - blurred.height * s) / 2f)
        paint.alpha = (255 * alpha.coerceIn(0f, 1f)).toInt()
        c.save()
        c.clipRect(rect)
        c.drawBitmap(blurred, m, paint)
        c.restore()
    }

    /**
     * [blurred] with [glow] over it, as one picture (see the class), made for a background [forW] x [forH] px: another size
     * than [rect]'s while that is on its way between two (Stage.rests), so none is made for each frame of it.
     */
    fun draw(c: Canvas, rect: RectF, blurred: Bitmap?, glow: GlowConfig, alpha: Float, forW: Int = rect.width().roundToInt(), forH: Int = rect.height().roundToInt()) {
        if (alpha <= 0.004f || blurred == null || blurred.isRecycled) return
        val w = rect.width()
        val h = rect.height()
        if (w < 1f || h < 1f || forW < 1 || forH < 1) return
        val key = "${System.identityHashCode(blurred)}|${System.identityHashCode(glow)}|$forW|$forH"
        val pic = pictures.getOrPut(key) { picture(blurred, glow, forW.toFloat(), forH.toFloat()) }
        // (half a pixel of the picture past each edge: its outer pixels' centres sit on the background's edges)
        val sx = w / (pic.width - 1)
        val sy = h / (pic.height - 1)
        dst.set(rect.left - sx / 2f, rect.top - sy / 2f, rect.right + sx / 2f, rect.bottom + sy / 2f)
        paint.alpha = (255 * alpha.coerceIn(0f, 1f)).toInt()
        c.save()
        c.clipRect(rect)
        c.drawBitmap(pic, null, dst, paint)
        c.restore()
    }

    companion object {
        /** Pixels of the put-together picture on the background's longer side (the blur's own size). */
        const val PICTURE_PX = AlbumBlurGenerator.WORK_PX

        /** [blurred] filling a [w] x [h] background from the middle, and [glow] over it, painted small. */
        @JvmStatic
        fun picture(blurred: Bitmap, glow: GlowConfig, w: Float, h: Float): Bitmap {
            val k = PICTURE_PX / maxOf(w, h)
            val pw = (w * k).roundToInt().coerceAtLeast(2)
            val ph = (h * k).roundToInt().coerceAtLeast(2)
            val b = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            // the blur filling the whole picture from the middle (half a pixel off draw()'s layout at most: nothing,
            // at this blur), then the glows laid out over its pixel centres
            val s = maxOf(pw / blurred.width.toFloat(), ph / blurred.height.toFloat())
            val mm = Matrix()
            mm.setScale(s, s)
            mm.postTranslate((pw - blurred.width * s) / 2f, (ph - blurred.height * s) / 2f)
            c.drawBitmap(blurred, mm, Paint(Paint.FILTER_BITMAP_FLAG))
            val gw = (pw - 1).toFloat()
            val gh = (ph - 1).toFloat()
            GlowBackgroundLayer.paint(c, glow, w, h, 0.5f, 0.5f, gw, gh)
            return b
        }
    }
}
