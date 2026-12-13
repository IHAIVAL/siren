package com.oneuibook.prism

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration

/**
 * U1 6.3 / 6.5: the boundary between two areas, 24dp wide to touch. While the finger is down only the boundary follows
 * it (this view, moved by translation, drawn as a line or as the black band); the owner lays both sides out once when
 * it is let go. Shows a short grip when [grip] is on.
 *
 * Let go (user 2026-12-02, foldable motion cleanup): the boundary glides on a spring to the stop it will rest at,
 * carrying the finger's speed, and only then are both sides laid out (still once). A quick flick between two stops goes
 * on to the next stop that way ([pick]).
 */
internal class SplitHandle(context: Context, private val owner: Owner) : View(context) {
    interface Owner {
        /** Keeps the boundary (its centre, in the parent's coordinates) where it may go while dragged. */
        fun clampX(x: Float): Float
        /** Let go with the boundary's centre at [x] (the parent's coordinates). */
        fun settle(x: Float)
        /** A drag started (true) or ended. */
        fun dragChanged(on: Boolean)
        /**
         * Where a boundary let go at [x] moving at [vx] px/s will rest (its centre, the parent's coordinates), for the
         * glide there; NaN: no glide, [settle] at [x] at once (e.g. a drag far enough to take the whole window).
         */
        fun snapTarget(x: Float, vx: Float): Float
    }

    /** An owner whose two sides follow the boundary while it moves (dragged and gliding), not only once it rests. */
    interface LiveOwner : Owner {
        /** The boundary's centre is at [x] (the parent's coordinates) now. */
        fun live(x: Float)
    }

    private fun live(x: Float) { (owner as? LiveOwner)?.live(x) }

    companion object {
        /**
         * The stop among [stops] (centres, px) a boundary let go at [x] moving at [vx] px/s rests at: the nearest one;
         * a flick (over [Motion.FLING_DP_PER_S]) let go away from every stop goes to the next stop in its direction.
         */
        @JvmStatic fun pick(stops: FloatArray, x: Float, vx: Float): Float {
            if (stops.isEmpty()) return x
            var near = stops[0]
            for (s in stops) if (Math.abs(s - x) < Math.abs(near - x)) near = s
            if (Math.abs(near - x) <= Ui.dpf(Motion.ON_STOP_DP) || Math.abs(vx) < Ui.dpf(Motion.FLING_DP_PER_S)) return near
            var next = Float.NaN
            for (s in stops) {
                val ahead = if (vx > 0f) s > x else s < x
                if (ahead && (next.isNaN() || Math.abs(s - x) < Math.abs(next - x))) next = s
            }
            return if (next.isNaN()) near else next
        }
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
    private val maxFling = ViewConfiguration.get(context).scaledMaximumFlingVelocity.toFloat()
    private var downRawX = 0f
    private var downCentre = 0f
    private var vt: VelocityTracker? = null

    /** The glide to a stop after a let-go (the boundary's centre, the parent's coordinates); the band is still ours. */
    private val glide = Ui.Spring(Motion.SNAP_STIFFNESS, Motion.SNAP_DAMPING, 0.5f)
    private var glideTo = Float.NaN

    /**
     * How far the grip has grown under a finger, 0 (resting) to 1 (held) (user 2026-12-03, "애니메이션은 별로 ... 클로드
     * 안드앱 핸들 움직임이 더 나아"): as the Claude app's handle, the grip swells softly when touched, stays big and bright
     * while it is dragged, and settles back on a spring once the boundary rests, instead of popping between two looks.
     */
    private val press = Ui.Spring(Motion.PRESS_STIFFNESS, Motion.PRESS_DAMPING, 0.002f)

    /** Grown under a finger (tests). */
    val pressAmount: Float get() = press.value

    private fun hold(on: Boolean) { press.to(if (on) 1f else 0f) }

    init {
        press.onUpdate = Runnable { invalidate() }
        press.onEnd = Runnable { invalidate() }
        glide.onUpdate = Runnable { translationX = glide.value - (left + width / 2f); invalidate(); live(glide.value) }
        glide.onEnd = Runnable { endGlide() }
    }

    /** The glide is over (or cut short by a new touch): both sides are laid out at its stop. */
    private fun endGlide() {
        val to = glideTo
        if (to.isNaN()) return
        glideTo = Float.NaN
        if (glide.running) glide.snap(to)
        dragging = false
        translationX = 0f
        hold(false)
        invalidate()
        owner.dragChanged(false)
        owner.settle(to)
    }

    /** The boundary was let go at [at] moving at [vx] px/s. */
    private fun letGo(at: Float, vx: Float) {
        val to = owner.snapTarget(at, vx)
        if (to.isNaN() || !Motion.enabled() || !isAttachedToWindow || Math.abs(to - at) < 1f) {
            dragging = false
            translationX = 0f
            hold(false)
            invalidate()
            owner.dragChanged(false)
            owner.settle(if (to.isNaN()) at else to)
            return
        }
        // (still dragging as far as the band is concerned: it is drawn here, at the boundary, until the stop)
        glideTo = to
        glide.snap(at)
        glide.velocity = Ui.clamp(vx, -maxFling, maxFling)
        glide.to(to)
    }

    override fun onDetachedFromWindow() {
        endGlide()
        super.onDetachedFromWindow()
    }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // (a touch while it glides: it rests at its stop first)
                endGlide()
                downRawX = e.rawX
                downCentre = left + width / 2f
                dragging = false
                vt?.recycle()
                vt = VelocityTracker.obtain()
                trackRaw(e)
                parent?.requestDisallowInterceptTouchEvent(true)
                hold(true)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                trackRaw(e)
                val dx = e.rawX - downRawX
                if (!dragging && Math.abs(dx) > slop) { dragging = true; owner.dragChanged(true) }
                if (dragging) {
                    // (from where the boundary was when the finger came down: with a live owner the view itself may be
                    // laid out elsewhere meanwhile)
                    val at = owner.clampX(downCentre + dx)
                    translationX = at - (left + width / 2f)
                    invalidate()
                    live(at)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                var vx = 0f
                vt?.let { if (e.actionMasked == MotionEvent.ACTION_UP) { trackRaw(e); it.computeCurrentVelocity(1000); vx = it.xVelocity }; it.recycle() }
                vt = null
                if (dragging) {
                    val at = left + width / 2f + translationX
                    if (e.actionMasked == MotionEvent.ACTION_UP) letGo(at, vx)
                    else {
                        dragging = false
                        translationX = 0f
                        invalidate()
                        owner.dragChanged(false)
                        // (a live owner moved both sides: they go back where they were)
                        if (owner is LiveOwner) owner.settle(downCentre)
                    }
                }
                // (a tap, or a drag cut short: the grip settles back now; a let-go settles it when the boundary rests)
                if (glideTo.isNaN()) hold(false)
                return true
            }
        }
        return true
    }

    /** The finger in screen coordinates: the view itself moves under it while dragged. */
    private fun trackRaw(e: MotionEvent) {
        val t = vt ?: return
        val ev = MotionEvent.obtain(e)
        ev.setLocation(e.rawX, e.rawY)
        t.addMovement(ev)
        ev.recycle()
    }

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        if (bandPx > 0f) {
            paint.color = 0xFF000000.toInt()
            c.drawRect(cx - bandPx / 2f, 0f, cx + bandPx / 2f, height.toFloat(), paint)
        }
        val k = Ui.clamp(press.value, 0f, 1.2f)
        if (bandPx <= 0f && k > 0.01f) {
            // (the boundary line fades in with the grip rather than appearing at the drag's first move)
            paint.color = Ui.alpha(0xFFFFFFFF.toInt(), 0.4f * Ui.clamp(k, 0f, 1f))
            c.drawRect(cx - Ui.dpf(1f), 0f, cx + Ui.dpf(1f), height.toFloat(), paint)
        }
        if (grip || dragging || k > 0.01f) {
            // resting: a 4 x 24dp pill at half white; held: 6 x 48dp, nearly white (a little past while it springs)
            // (user 12-03 14:13, unfolded full screen, "있는데 눈에 안보이는듯": parked over the player (no black band under it)
            // the half-white pill was lost on a light cover; there it is longer, brighter and has a dark rim)
            val parked = bandPx <= 0f
            val len = Ui.dpf((if (parked) 36f else 24f) + 24f * k)
            val w = Ui.dpf((if (parked) 5f else 4f) + 2f * k)
            r.set(cx - w / 2f, height / 2f - len / 2f, cx + w / 2f, height / 2f + len / 2f)
            val rest = if (!grip) 0f else if (parked) 0.85f else 0.5f
            val a = rest + (0.9f - rest).coerceAtLeast(0f) * Ui.clamp(k, 0f, 1f)
            if (parked) {
                val o = Ui.dpf(1.5f)
                paint.color = Ui.alpha(0xFF000000.toInt(), 0.35f)
                c.drawRoundRect(r.left - o, r.top - o, r.right + o, r.bottom + o, w / 2f + o, w / 2f + o, paint)
            }
            paint.color = Ui.alpha(0xFFFFFFFF.toInt(), a)
            c.drawRoundRect(r, w / 2f, w / 2f, paint)
        }
    }
}
