package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.layout.LayoutInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.layout.Box as LBox
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration

/**
 * docs/SMALL_MOTION_PLAN.md: the whole app on the 폴드 울트라's cover screen, driven by a finger and looked at frame by
 * frame, 8 ms each (120 Hz). Each test of it has a JVM of its own ([BehaviourTest]'s reason).
 */
abstract class SmallMotionRig : BehaviourRig() {
    // (nothing here is about likes: none are read)
    override val likedIo: java.util.concurrent.Executor? = java.util.concurrent.Executor { }
    protected val dd get() = act.resources.displayMetrics.density

    protected fun start() {
        boot(391f, 960f)
        device("fold_ultra_cover", 960f, 391f)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(FRAME_MS))
    }

    protected fun frame(n: Int = 1) = repeat(n) {
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(FRAME_MS))
    }

    // ---- the finger (dp)
    private var downAt = 0L
    protected var finger = 0f to 0f
        private set
    private fun touch(action: Int, x: Float, y: Float) {
        if (action == MotionEvent.ACTION_DOWN) downAt = SystemClock.uptimeMillis()
        finger = x to y
        val e = MotionEvent.obtain(downAt, SystemClock.uptimeMillis(), action, x * dd, y * dd, 0).also { it.source = InputDevice.SOURCE_TOUCHSCREEN }
        act.window.decorView.dispatchTouchEvent(e)
        e.recycle()
    }
    protected fun down(p: Pair<Float, Float>) = touch(MotionEvent.ACTION_DOWN, p.first, p.second)
    protected fun up() = touch(MotionEvent.ACTION_UP, finger.first, finger.second)
    /** The system takes the touch away. */
    protected fun taken() = touch(MotionEvent.ACTION_CANCEL, finger.first, finger.second)
    /** The finger goes [dx], [dy] dp further in [frames] frames, evenly; [each] after every one. */
    protected fun move(dx: Float, dy: Float, frames: Int, each: () -> Unit = {}) = repeat(frames) {
        frame()
        touch(MotionEvent.ACTION_MOVE, finger.first + dx / frames, finger.second + dy / frames)
        each()
    }
    /** A quick tap: down, 40 ms, up; nothing after it. */
    protected fun press(p: Pair<Float, Float>) { down(p); frame(5); up() }

    protected fun str(id: Int) = app.getString(id)

    /** Where the node tagged [tag] is drawn, dp. */
    protected fun placeOf(tag: String): LBox? = nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag }?.boundsInRoot
        ?.let { LBox(it.left / dd, it.top / dd, it.right / dd, it.bottom / dd) }

    /** Whether the words [says] picks are drawn as part of one picture now: a layer round them is drawn apart. */
    protected fun pictured(says: (String) -> Boolean): Boolean {
        fun apart(layer: Any): Boolean = layer.javaClass.declaredFields.filter { it.type == GraphicsLayer::class.java }
            .any { it.isAccessible = true; (it.get(layer) as GraphicsLayer?)?.compositingStrategy == CompositingStrategy.Offscreen }
        var at: LayoutInfo? = nodes().firstOrNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { says(it.text) } == true }?.layoutInfo
        while (at != null) { if (at.getModifierInfo().any { i -> i.extra?.let(::apart) == true }) return true; at = at.parentInfo }
        return false
    }

    // ---- what is drawn
    /** A part of the window as drawn now; looked at in the window's dp. */
    protected class Look(val box: LBox, val b: Bitmap, val d: Float) {
        fun at(x: Float, y: Float): Int = b.getPixel(((x - box.l) * d).toInt().coerceIn(0, b.width - 1), ((y - box.t) * d).toInt().coerceIn(0, b.height - 1))
        /** Every pixel, with where it is (dp). */
        inline fun each(f: (Float, Float, Int) -> Unit) {
            val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
            for (i in px.indices) f(box.l + (i % b.width + 0.5f) / d, box.t + (i / b.width + 0.5f) / d, px[i])
        }
        /** Mean difference (0..255) from [o], the same part of the window. */
        fun off(o: Look): Float {
            val p = IntArray(b.width * b.height); b.getPixels(p, 0, b.width, 0, 0, b.width, b.height)
            val q = IntArray(p.size); o.b.getPixels(q, 0, b.width, 0, 0, b.width, b.height)
            var sum = 0L
            for (i in p.indices) sum += apart(p[i], q[i])
            return sum / (3f * p.size)
        }
    }
    protected fun look(box: LBox): Look {
        val b = Bitmap.createBitmap((box.w * dd).toInt(), (box.h * dd).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.translate(-box.l * dd, -box.t * dd)
        act.window.decorView.draw(c)
        return Look(box, b, dd)
    }

    companion object {
        const val FRAME_MS = 8L
        /** How far two colours are from each other: the sum over red, green and blue. */
        fun apart(p: Int, q: Int) = kotlin.math.abs((p shr 16 and 255) - (q shr 16 and 255)) + kotlin.math.abs((p shr 8 and 255) - (q shr 8 and 255)) + kotlin.math.abs((p and 255) - (q and 255))
    }
}
