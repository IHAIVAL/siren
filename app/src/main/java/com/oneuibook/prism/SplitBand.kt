package com.oneuibook.prism

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View

/**
 * U1 6.3: the black band between the pages and the player's side panel, drawn over both so they read as two cards with
 * round corners. Draws only (touches go through); [SplitHandle] takes the drag.
 *
 * Two looks for the user to pick from (U1 6.3, 11 대기 3); the one not picked is removed then:
 * [STYLE_INNER] (가) only the band, with round corners on its two sides; [STYLE_FRAME] (나) both cards round at all four
 * corners, with a thin black margin along the window's edges too.
 */
internal class SplitBand(context: Context) : View(context) {
    companion object {
        const val STYLE_INNER = 0
        const val STYLE_FRAME = 1
        /** The look shown until the user picks (U1 6.3). */
        @JvmField var style = STYLE_INNER
        const val RADIUS_DP = 22f
        const val FRAME_DP = 4f
    }

    /** The handle that drags the band: while it does, only it draws the band (at the finger). */
    var handle: SplitHandle? = null

    private var leftPx = -1f
    private var alphaK = 0f
    private var anim: ValueAnimator? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF000000.toInt() }
    private val path = Path()
    private val cut = Path()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        isClickable = false
        setWillNotDraw(false)
    }

    /** The band's left edge in px (the pages end there), or a negative value: no side panel, no band. */
    fun setBandLeft(px: Float) {
        val show = px >= 0f
        if (show) leftPx = px
        val to = if (show) 1f else 0f
        anim?.cancel()
        if (!isAttachedToWindow || !isShown) {
            alphaK = to
            if (!show) leftPx = -1f
            invalidate()
            return
        }
        anim = Ui.animate(alphaK, to, 300, Ui.STANDARD) { a ->
            alphaK = a.animatedValue as Float
            if (alphaK <= 0f && !show) leftPx = -1f
            invalidate()
        }
    }

    /** Where the band starts now (negative: none). */
    fun bandLeft(): Float = if (alphaK > 0f) leftPx else -1f

    override fun onDraw(c: Canvas) {
        if (leftPx < 0f || alphaK <= 0.001f || handle?.dragging == true) return
        val w = width.toFloat()
        val h = height.toFloat()
        val band = Ui.dpf(SplitRatio.BAND_DP)
        val r = Ui.dpf(RADIUS_DP)
        val x0 = leftPx
        val x1 = leftPx + band
        paint.alpha = (255 * alphaK).toInt()
        c.drawRect(x0, 0f, x1, h, paint)
        if (style == STYLE_FRAME) {
            val m = Ui.dpf(FRAME_DP)
            c.drawRect(0f, 0f, w, m, paint)
            c.drawRect(0f, h - m, w, h, paint)
            c.drawRect(0f, 0f, m, h, paint)
            c.drawRect(w - m, 0f, w, h, paint)
            // pages card [m, m, x0, h - m], player card [x1, m, w - m, h - m]
            corner(c, m, m, 1f, 1f, r)
            corner(c, m, h - m, 1f, -1f, r)
            corner(c, x0, m, -1f, 1f, r)
            corner(c, x0, h - m, -1f, -1f, r)
            corner(c, x1, m, 1f, 1f, r)
            corner(c, x1, h - m, 1f, -1f, r)
            corner(c, w - m, m, -1f, 1f, r)
            corner(c, w - m, h - m, -1f, -1f, r)
        } else {
            // only the corners beside the band
            corner(c, x0, 0f, -1f, 1f, r)
            corner(c, x0, h, -1f, -1f, r)
            corner(c, x1, 0f, 1f, 1f, r)
            corner(c, x1, h, 1f, -1f, r)
        }
    }

    /** Fills the outside of a round corner at ([x], [y]) of a card that lies towards ([dx], [dy]). */
    private fun corner(c: Canvas, x: Float, y: Float, dx: Float, dy: Float, r: Float) {
        path.reset()
        path.moveTo(x, y)
        path.lineTo(x + dx * r, y)
        path.lineTo(x + dx * r, y + dy * r)
        path.lineTo(x, y + dy * r)
        path.close()
        cut.reset()
        cut.addCircle(x + dx * r, y + dy * r, r, Path.Direction.CW)
        path.op(cut, Path.Op.DIFFERENCE)
        c.drawPath(path, paint)
    }
}
