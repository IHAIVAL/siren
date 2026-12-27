package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A picture drawn far under its own size (the player's cover shrinking into the album side's small one,
 * docs/COVER_TURN_PLAN.md): Android reads four of its pixels for each one drawn, so at a quarter its fine lines broke up and
 * crawled as it moved. Here it is read from its halves, one melting into the next, each made when first needed and kept for
 * the picture last drawn.
 */
class Halves {
    private var of: Bitmap? = null
    private val steps = ArrayList<Bitmap>()
    private val m = Matrix()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    private fun step(src: Bitmap, i: Int): Bitmap {
        if (of !== src) { of = src; steps.clear() }
        var b = if (i == 0) src else steps.getOrNull(min(i, steps.size) - 1) ?: src
        while (steps.size < i) { b = Bitmap.createScaledBitmap(b, max(1, b.width / 2), max(1, b.height / 2), true); steps += b }
        return b
    }

    /** The halves down to about [w] px wide made ahead, while the long press counts. */
    fun warm(src: Bitmap, w: Int) { if (!src.isRecycled) step(src, level(src.width / max(1, w).toFloat(), 1f).toInt()) }

    /** The smallest of [src] and its halves that is still [px] wide. */
    fun near(src: Bitmap, px: Float): Bitmap {
        var i = 0
        while (i < 6 && src.width / (2 shl i) >= max(1f, px)) i++
        return step(src, i)
    }

    /** [src] over [at] of [c] at strength [a], which goes on the screen [shown] times as large. */
    fun draw(c: Canvas, src: Bitmap, at: RectF, shown: Float, a: Float = 1f) {
        if (src.isRecycled || at.width() < 1f || at.height() < 1f) return
        val l = level(src.width / at.width(), shown)
        val i = l.toInt()
        one(c, step(src, i), at, a)
        if (l - i > 0.01f) one(c, step(src, i + 1), at, a * (l - i))
    }

    private fun one(c: Canvas, b: Bitmap, at: RectF, a: Float) {
        m.setScale(at.width() / b.width, at.height() / b.height)
        m.postTranslate(at.left, at.top)
        paint.alpha = (255f * a).roundToInt()
        c.drawBitmap(b, m, paint)
    }

    companion object {
        /**
         * How many halvings under the picture itself to read, for one [full] times as wide as its place, shown [shown] times as
         * large: none at its own size, whatever its pixels, as the player draws it there, so that nothing changes on the first
         * frame; from half its size on, its true measure.
         */
        fun level(full: Float, shown: Float): Float {
            val rest = max(0f, log2(max(full, 1e-3f)))
            val near = ((shown - 0.5f) / 0.5f).coerceIn(0f, 1f)
            return (log2(max(full / max(shown, 1e-3f), 1e-3f)) - rest * near).coerceIn(0f, 6f)
        }
    }
}
