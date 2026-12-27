package com.oneuibook.siren.next.look

import android.graphics.BitmapShader
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

/**
 * The mirror sheet and the melting of its edges as ONE paint: at each point the sheet's picture, less what each melt takes there
 * (docs/STUTTER_ROUND5_PLAN.md §11-5 F1). They were drawn one over the other in a layer off the screen as large as the window, on every
 * frame the stage draws, a standing player's too: on a 폴드 울트라 folded that layer is 12.6 MB, and the lyrics' way without the mirror
 * missed 2 % of its frames where it missed 42 to 63 % with it. What is seen is the same but for the rounding of the layer's 8 bits.
 *
 * One for a [Stage]. The melts are made once and only laid where they belong ([Melt.at]); a sheet brings its own picture alone.
 */
internal class MeltedSheet {
    /** A melt over a way of 1, whole at 0 and before it, gone at 1 and past it; laid by its matrix. */
    private class Melt(private val upright: Boolean) {
        private val m = Matrix()
        private var by = 1f
        var shader = make(1f)
            private set

        private fun make(k: Float): LinearGradient {
            val (cols, at) = if (upright) along() else beside(k)
            return LinearGradient(0f, 0f, if (upright) 0f else 1f, if (upright) 1f else 0f, cols, at, Shader.TileMode.CLAMP)
        }

        /** From [edge], where it is whole, over [len] px (left or up: less than 0). [k]: how much of it ([Stage]'s way between two places). True: it is another shader now. */
        fun at(edge: Float, len: Float, k: Float = 1f): Boolean {
            if (upright) m.setScale(1f, len) else m.setScale(len, 1f)
            if (upright) m.postTranslate(0f, edge) else m.postTranslate(edge, 0f)
            val anew = k != by
            if (anew) { by = k; shader = make(k) }
            shader.setLocalMatrix(m)
            return anew
        }

        /** Nothing melts: the whole pane lies before its beginning. */
        fun none(): Boolean = at(FAR, 1f, by)
    }

    private val top = Melt(true); private val bottom = Melt(true)
    private val left = Melt(false); private val right = Melt(false)
    /** The melts over and under the cover, and those with the ones beside it. */
    private val ends = ComposeShader(top.shader, bottom.shader, BlendMode.DST_IN)
    private var round: Shader? = null

    private var of: MirrorCanvas.Sheet? = null
    private var picture: BitmapShader? = null
    private var narrow: Shader? = null
    private var wide: Shader? = null

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val m = Matrix()
    private val at = RectF()

    /**
     * Draws [sheet] with its cover cell on [cover], [alpha] of 255 strong, melting to the edges of [pane]: [under] and [over] the cover as
     * [Stage] has it ([length]), and from half of the room beside [edges] on, [l] and [r] of it.
     */
    fun draw(c: Canvas, sheet: MirrorCanvas.Sheet, pane: RectF, cover: RectF, edges: RectF, under: Float, over: Float, l: Float, r: Float, alpha: Int) {
        if (cover.width() < 1f || cover.height() <= 0f) return
        // (what lies past the pane's edge melts nothing in it)
        end(bottom, cover.bottom, pane.bottom, 1f, cover.width(), under)
        end(top, cover.top, pane.top, -1f, cover.width(), over)
        val lw = pane.left - edges.left; val rw = pane.right - edges.right
        val melts = l > 0f && lw <= -1f; val meltsR = r > 0f && rw >= 1f
        val beside = melts || meltsR
        if (beside) {
            val a = if (melts) left.at(edges.left, lw, l) else left.none()
            val b = if (meltsR) right.at(edges.right, rw, r) else right.none()
            if (a || b || round == null) { round = ComposeShader(ends, ComposeShader(left.shader, right.shader, BlendMode.DST_IN), BlendMode.DST_IN); wide = null }
        }
        if (of !== sheet) {
            of = sheet; narrow = null; wide = null
            picture = BitmapShader(sheet.bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also { smooth(it) }
        }
        val p = picture!!
        MirrorCanvas.lay(sheet, cover, m)
        p.setLocalMatrix(m)
        paint.shader = if (beside) wide ?: ComposeShader(p, round!!, BlendMode.DST_IN).also { wide = it } else narrow ?: ComposeShader(p, ends, BlendMode.DST_IN).also { narrow = it }
        paint.alpha = alpha
        at.set(0f, 0f, sheet.bitmap.width.toFloat(), sheet.bitmap.height.toFloat())
        m.mapRect(at)
        c.drawRect(at, paint)
    }

    private fun end(m: Melt, edge: Float, far: Float, way: Float, width: Float, melt: Float) {
        val len = far - edge
        if (len * way < 2f || melt <= 0f) m.none() else m.at(edge, length(len, width, melt))
    }

    companion object {
        /** Before Android 13 a picture inside a joined shader is drawn unsmoothed whatever its paint says: there the layer stays. */
        val CAN: Boolean get() = Build.VERSION.SDK_INT >= 33
        private fun smooth(s: BitmapShader) { if (Build.VERSION.SDK_INT >= 33) s.filterMode = BitmapShader.FILTER_MODE_LINEAR }

        private const val BLACK = 0xFF000000.toInt()
        private const val FAR = 1e6f

        /** Over how much of [len], the room between the cover [width] px wide and the pane's edge, its mirror melts: [melt] of it, a short one whole. */
        fun length(len: Float, width: Float, melt: Float): Float = sign(len) * max(abs(len) * melt, min(abs(len), width * 0.75f))

        /** The melt over and under the cover: a smooth ease from whole to gone. */
        fun along(): Pair<IntArray, FloatArray> {
            val n = 32
            val cols = IntArray(n + 1); val at = FloatArray(n + 1)
            for (i in 0..n) {
                val u = i / n.toFloat()
                at[i] = u
                cols[i] = Ui.alpha(BLACK, 1f - u * u * (3f - 2f * u))
            }
            return cols to at
        }

        /** The melt beside it: whole up to the middle of the room, then an ease, [k] of the way. */
        fun beside(k: Float): Pair<IntArray, FloatArray> {
            val n = 9
            val cols = IntArray(n + 1); val at = FloatArray(n + 1)
            cols[0] = BLACK; at[0] = 0f
            for (i in 1..n) {
                val t = i / n.toFloat()
                at[i] = 0.5f + 0.5f * t
                cols[i] = Ui.alpha(BLACK, 1f - k * t * t * (3f - 2f * t))
            }
            return cols to at
        }
    }
}
