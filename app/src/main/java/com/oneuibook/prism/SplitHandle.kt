package com.oneuibook.prism

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration

/**
 * U1 6.3 / 6.5: the boundary between two areas, 24dp wide to touch. While the finger is down only the boundary follows
 * it (this view, moved by translation, drawn as a line or as the black band); the owner lays both sides out once when
 * it is let go. Shows a short grip when [grip] is on.
 */
internal class SplitHandle(context: Context, private val owner: Owner) : View(context) {
    interface Owner {
        /** Keeps the boundary (its centre, in the parent's coordinates) where it may go while dragged. */
        fun clampX(x: Float): Float
        /** Let go with the boundary's centre at [x] (the parent's coordinates). */
        fun settle(x: Float)
        /** A drag started (true) or ended. */
        fun dragChanged(on: Boolean)
    }

    /** Draw the short grip (only where the boundary can be dragged). */
    var grip = false
        set(v) { field = v; invalidate() }

    /** Width of the black band drawn under the grip (0: none, only a line while dragging). */
    var bandPx = 0f
        set(v) { field = v; invalidate() }

    var dragging = false
        private set

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downRawX = 0f

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = e.rawX
                dragging = false
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.rawX - downRawX
                if (!dragging && Math.abs(dx) > slop) { dragging = true; owner.dragChanged(true) }
                if (dragging) {
                    val c = left + width / 2f
                    translationX = owner.clampX(c + dx) - c
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    dragging = false
                    val at = left + width / 2f + translationX
                    translationX = 0f
                    invalidate()
                    owner.dragChanged(false)
                    if (e.actionMasked == MotionEvent.ACTION_UP) owner.settle(at)
                }
                return true
            }
        }
        return true
    }

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        if (bandPx > 0f) {
            paint.color = 0xFF000000.toInt()
            c.drawRect(cx - bandPx / 2f, 0f, cx + bandPx / 2f, height.toFloat(), paint)
        } else if (dragging) {
            paint.color = 0x66FFFFFF
            c.drawRect(cx - Ui.dpf(1f), 0f, cx + Ui.dpf(1f), height.toFloat(), paint)
        }
        if (grip || dragging) {
            val len = Ui.dpf(24f)
            val w = Ui.dpf(4f)
            r.set(cx - w / 2f, height / 2f - len / 2f, cx + w / 2f, height / 2f + len / 2f)
            paint.color = if (dragging) 0xCCFFFFFF.toInt() else 0x80FFFFFF.toInt()
            c.drawRoundRect(r, w / 2f, w / 2f, paint)
        }
    }
}
