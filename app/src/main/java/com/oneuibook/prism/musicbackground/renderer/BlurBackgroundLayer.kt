package com.oneuibook.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF

/**
 * MusicBackgroundEffect: the base colour and the blurred cover, scaled from the middle to cover the whole background
 * (the small blurred copy drawn large with filtering; no work per frame but the draw).
 */
class BlurBackgroundLayer {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val base = Paint()
    private val m = Matrix()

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
}
