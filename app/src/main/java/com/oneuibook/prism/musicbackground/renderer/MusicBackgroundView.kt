package com.oneuibook.prism

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View

/**
 * MusicBackgroundEffect for a player that does not draw its own background: put this view behind the player's content
 * (first child of a FrameLayout, matching its size) and call [setTrack] with the song's id and cover. It never takes
 * touches or focus and is not read out, so everything over it works as before.
 *
 * The layers can be switched off one by one ([renderer]). Size changes (folding, rotating, a split) ask for the state of
 * the new size, the old one stretched to fit until it is there.
 */
class MusicBackgroundView(context: Context) : View(context) {
    @JvmField val renderer = MusicBackgroundRenderer()
    @JvmField val transition = BackgroundTransition { invalidate() }
    private val rect = RectF()
    private var trackId: String? = null
    private var cover: Bitmap? = null

    init {
        isClickable = false
        isFocusable = false
        isLongClickable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        setWillNotDraw(false)
    }

    /** The song now playing and its cover (null: none, the background stays as it is). */
    fun setTrack(trackId: String?, cover: Bitmap?) {
        this.trackId = trackId
        this.cover = cover
        request(animate = true)
    }

    private fun request(animate: Boolean) {
        val b = cover ?: return
        if (b.isRecycled || width <= 0 || height <= 0) return
        val id = transition.begin()
        MusicBackgroundEffect.request(trackId, b, width, height, resources.displayMetrics.density, Ui.dark,
            { s -> if (s != null) transition.show(s, id, animate) },
            { transition.isLatest(id) })
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // the same song at the new size: no fade, the old size's picture stretched until the new one is there
        request(animate = false)
    }

    override fun onDraw(c: Canvas) {
        val cur = transition.current ?: return
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        renderer.drawTransition(c, rect, transition.previous, cur, transition.progress)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent?): Boolean = false

    override fun dispatchTouchEvent(event: MotionEvent?): Boolean = false

    override fun onDetachedFromWindow() {
        transition.finish()
        super.onDetachedFromWindow()
    }
}
