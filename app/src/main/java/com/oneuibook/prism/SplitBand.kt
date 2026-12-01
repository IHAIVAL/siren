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
 * The user's pick (2026-11-30, 나) rounded both cards at all four corners with a black margin along the window's edges;
 * the user then asked (2026-12-01) not to force the outer rounding (the device's own screen corners stay as they are),
 * a thinner band, and gentler corners: only the four corners along the band are rounded now.
 */
internal class SplitBand(context: Context) : View(context) {
    companion object {
        const val RADIUS_DP = 10f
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
        if (alphaK == to) {
            if (!show) leftPx = -1f
            invalidate()
            return
        }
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

    /**
     * The band placed by hand at [px] with [alpha] (no fade): it slides in with the side panel. A later
     * [setBandLeft] at the same place keeps it where it is.
     */
    fun slideTo(px: Float, alpha: Float) {
        anim?.cancel()
        anim = null
        leftPx = px
        alphaK = alpha
        invalidate()
    }

    /** Where the band starts now (negative: none). */
    fun bandLeft(): Float = if (alphaK > 0f) leftPx else -1f

    override fun onDraw(c: Canvas) {
        if (leftPx < 0f || alphaK <= 0.001f || handle?.dragging == true) return
        val h = height.toFloat()
        val band = Ui.dpf(SplitRatio.BAND_DP)
        val r = Ui.dpf(RADIUS_DP)
        val x0 = leftPx
        val x1 = leftPx + band
        paint.alpha = (255 * alphaK).toInt()
        c.drawRect(x0, 0f, x1, h, paint)
        // pages [0, x0], player [x1, w]: only the corners along the band
        corner(c, x0, 0f, -1f, 1f, r)
        corner(c, x0, h, -1f, -1f, r)
        corner(c, x1, 0f, 1f, 1f, r)
        corner(c, x1, h, 1f, -1f, r)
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
