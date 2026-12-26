package com.oneuibook.siren.next.ui

import android.os.Looper
import android.os.SystemClock
import android.view.Choreographer
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration

/**
 * docs/STUTTER_ROUND4_PLAN.md V1-b: what [live] gives is told in the frame its movement steps in, to who composes from it and to
 * who places by it alike. A step that turns at a place turns on the frame the place crosses it: never a frame after.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CiderMotionSameFrameTest {
    private lateinit var act: ComponentActivity
    private var ctl: org.robolectric.android.controller.ActivityController<ComponentActivity>? = null
    private lateinit var motion: PlayerMotion
    /** What the last frame was composed with, placed at, and composed with by a part of its own. */
    private var turned = false; private var placed = -1f; private var inner = false
    private var composed = 0

    @Before fun pace() { Frames.pace(); Frames.fresh() }
    @After fun quiet() { ctl?.pause()?.stop()?.destroy(); ctl = null; Frames.run(100) }

    @Composable private fun Screen() {
        val at = live { motion.open.value * 100f }
        val place by live { at.value + 1f }
        val past by live { place > HALF }
        val now = past
        SideEffect { turned = now; composed++ }
        Box(Modifier.fillMaxSize()
            .pointerInput(Unit) { awaitPointerEventScope { while (true) { val c = awaitPointerEvent().changes[0]; motion.dragTo(motion.open, 1f - c.position.y / size.height) } } }
            .layout { m, c -> val p = m.measure(c); placed = place; layout(p.width, p.height) { p.place(0, 0) } }) { Own { Part { place } } }
    }

    @Composable private fun Part(place: () -> Float) {
        val past by live { place() > HALF }
        val now = past
        SideEffect { inner = now }
    }

    private fun open() {
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().also { ctl = it }.get()
        act.setContent {
            val scope = rememberCoroutineScope()
            motion = remember { PlayerMotion(scope, open = false) }
            CompositionLocalProvider(LocalLives provides rememberLives()) { Screen() }
        }
        Frames.run(100)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(8))
        repeat(20) { frame() }
    }

    /** One frame as the phone's: nothing told by hand between what the finger or the clock did and the frame. */
    private fun frame() {
        var came = false
        Choreographer.getInstance().postFrameCallback { came = true }
        var ms = 0
        while (!came && ms++ < 100) shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1))
        assertTrue("a frame", came)
    }

    private fun look(what: String, seen: ArrayList<Boolean>) {
        assertEquals("$what: placed where the movement is", motion.open.value * 100f + 1f, placed, 0.001f)
        assertEquals("$what: composed as placed, at $placed", placed > HALF, turned)
        assertEquals("$what: a part of its own too, at $placed", placed > HALF, inner)
        seen += turned
    }

    @Test fun byItself() {
        open()
        for (to in listOf(1f, 0f, 1f)) {
            val seen = ArrayList<Boolean>(); composed = 0
            motion.run(motion.open, to)
            var n = 0
            while (n++ < 300 && motion.open.value != to) { frame(); look("to $to", seen) }
            assertTrue("a way: ${seen.size}", seen.size > 20)
            assertEquals("turns once", 1, seen.zipWithNext().count { it.first != it.second })
            assertEquals("composed for that alone", 1, composed)
        }
    }

    @Test fun underAFinger() {
        open()
        val v = act.window.decorView; val h = v.height.toFloat(); val t0 = SystemClock.uptimeMillis()
        fun at(k: Int, y: Float) = v.dispatchTouchEvent(MotionEvent.obtain(t0, SystemClock.uptimeMillis(), k, 40f, y, 0))
        val seen = ArrayList<Boolean>()
        at(MotionEvent.ACTION_DOWN, h * 0.95f); frame()
        val ys = (0..40).map { 0.95f - 0.9f * it / 40 }
        for (y in ys + ys.reversed()) { at(MotionEvent.ACTION_MOVE, h * y); frame(); look("finger at $y", seen) }
        at(MotionEvent.ACTION_UP, h * 0.95f); frame()
        assertEquals("there and back", 2, seen.zipWithNext().count { it.first != it.second })
    }

    private companion object { const val HALF = 47.3f }
}
