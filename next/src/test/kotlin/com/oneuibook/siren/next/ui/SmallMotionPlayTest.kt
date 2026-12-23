package com.oneuibook.siren.next.ui

import android.os.SystemClock
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.layout.Box as LBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** ⏯ on the player and on the folded bar turns from one of its shapes to the other (docs/SMALL_MOTION_PLAN.md 4). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class SmallMotionPlayTest : SmallMotionRig() {
    private fun flip(on: Boolean) = app.store.update {
        it.copy(playback = it.playback.copy(playing = on, positionMs = it.playback.positionAt(SystemClock.elapsedRealtime()), reportedAtMs = SystemClock.elapsedRealtime()))
    }

    /** ⏯ drawn at [p] turns both ways in 200 ms, small step by small step, and round again on its way from where it is. */
    private fun turns(what: String, p: Pair<Float, Float>, r: Float) {
        val box = LBox(p.first - r, p.second - r, p.first + r, p.second + r)
        flip(true); settle(900); val bars = look(box)
        flip(false); settle(900); val tri = look(box)
        val whole = bars.off(tri)
        assertTrue("$what: two shapes $whole", whole > 4f)
        fun way(): Float = look(box).off(tri) / whole
        /** Frames until it stands as [to]; every step small, never the other way. */
        fun run(to: Look, up: Boolean, from: Float): Int {
            var last = from; var n = 0
            while (n < 60) {
                frame(); n++
                val l = look(box); val k = l.off(tri) / whole
                // (the frame that learns of the press still has the last step in)
                if (n > 1) assertTrue("$what, frame $n: $last to $k", if (up) k >= last - 0.03f else k <= last + 0.03f)
                assertTrue("$what, frame $n: $last to $k at once", kotlin.math.abs(k - last) < 0.45f)
                last = k
                // (the card's own glow under it moves a little while a song plays)
                if (l.off(to) < whole * 0.012f) return n
            }
            return n
        }
        flip(true); val a = run(bars, true, 0f)
        assertTrue("$what: bars after $a frames", a in 14..28)
        flip(false); val b = run(tri, false, way())
        assertTrue("$what: the triangle after $b frames", b in 14..28)
        // pressed again while it turns
        flip(true); frame(5); val mid = way()
        assertTrue("$what: on its way $mid", mid in 0.15f..0.99f)
        flip(false); val c = run(tri, false, mid)
        assertTrue("$what: back after $c frames", c in 10..28)
    }

    @Test fun thePlayButton() {
        start()
        at(1f); settle(900)
        val p = textAt(str(R.string.a11y_pause))!!
        // (the player's own: by a finger, as it is pressed)
        turns("player", p, 15f)
        assertEquals(p.first, textAt(str(R.string.a11y_play))!!.first, 0.5f)
        at(0f); app.browse.select(Tab.HOME); settle(900)
        val mini = bar().mini!!
        turns("bar", mini.r - 34f to mini.cy, 13f)
    }
}
