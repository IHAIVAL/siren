package com.oneuibook.siren.next.ui

import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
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

    companion object { const val FRAME_MS = 8L }
}
