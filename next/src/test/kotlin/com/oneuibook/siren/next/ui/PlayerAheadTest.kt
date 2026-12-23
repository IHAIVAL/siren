package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.ci.FrameStats
import com.oneuibook.siren.next.ci.LyricsProbe
import com.oneuibook.siren.next.look.Without
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** 3.15.0: the shut player is drawn once, unseen, as a finger touches the music bar, so its opening does not start with it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayerAheadTest : PlayerRig() {
    /** Where the song's name in the player is, in the window. */
    private fun title(): Rect = all(root(act.window.decorView)!!.semanticsOwner.rootSemanticsNode)
        .first { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "곡 12" } == true }.boundsInRoot

    private fun picture(): Bitmap { draw(); return bmp.copy(Bitmap.Config.ARGB_8888, false) }

    private fun farthest(a: Bitmap, b: Bitmap): Int {
        val p = IntArray(a.width * a.height); val q = IntArray(p.size)
        a.getPixels(p, 0, a.width, 0, 0, a.width, a.height); b.getPixels(q, 0, a.width, 0, 0, a.width, a.height)
        var most = 0
        for (i in p.indices) for (s in intArrayOf(0, 8, 16, 24)) most = maxOf(most, abs((p[i] shr s and 255) - (q[i] shr s and 255)))
        return most
    }

    private fun shut() { motion.run(motion.open, 0f); settle(80); assertEquals(0f, motion.open.value, 0f) }

    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun drawnOnceInItsPlaceAndUnseen() {
        open(12, 391f, 960f, 2.5f)
        val rest = title()
        shut()
        val before = picture()
        FrameStats.report(true)
        motion.drawAhead(); motion.drawAhead()
        var frames = 0
        repeat(12) {
            step()
            if (motion.ahead) {
                frames++
                assertEquals("drawn where it will stand", rest, title())
                assertTrue("no eye sees it", farthest(before, picture()) <= 1)
            }
            assertEquals("the player stays shut", 0f, motion.open.value, 0f)
        }
        assertTrue("drawn for a frame, or two ($frames)", frames in 1..2)
        assertFalse(motion.ahead)
        assertEquals("nothing is left of it", 0, farthest(before, picture()))
        assertTrue(FrameStats.report(true).contains("  player drawn ahead x1: "))
    }

    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun notWhileItIsOpenOrOnItsWayOrLeftOut() {
        drawn = false
        open(12, 391f, 960f, 2.5f)
        fun never(why: String) { motion.drawAhead(); repeat(6) { step(); assertFalse(why, motion.ahead) } }
        never("open: it is drawn already")
        motion.run(motion.open, 0f); settle(5)
        never("on its way")
        settle(80)
        try { LyricsProbe.without(Without.AHEAD, true); never("left out for a record") } finally { LyricsProbe.withAll() }
        // (the finger lifted at once: the opening does not wait for it, and it is over by then)
        motion.drawAhead(); motion.run(motion.open, 1f); settle(80)
        assertEquals(1f, motion.open.value, 0f); assertFalse(motion.ahead)
    }

    @Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
    @Test fun onlyATouchThatOpensThePlayerAsksForIt() {
        app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true }
        app.store.update { it.copy(track = Track(TrackId("spotify:ahead"), "Song", "Artist", "Album", 200_000), playback = Playback(playing = false, positionMs = 1_000, durationMs = 200_000)) }
        var asked = 0; var opened = 0
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().also { ctl = it }.get()
        act.setContent {
            BottomBar(app, app.browse, 411f, 891f, fold = rememberBarFold(false), bottomInset = 24f, tablet = false, onOpenPlayer = { opened++ },
                modifier = Modifier.fillMaxSize(), onMiniDown = { asked++ })
        }
        Frames.run(800)
        val d = act.resources.displayMetrics.density
        val g = Dock.geometry(411f, 891f, 24f, false, app.browse.nav.places.value.size + 1, 1f, 0f)
        val mini = g.mini!!
        val at = android.os.SystemClock.uptimeMillis()
        fun send(what: Int, x: Float, y: Float) = act.window.decorView.dispatchTouchEvent(MotionEvent.obtain(at, android.os.SystemClock.uptimeMillis(), what, x * d, y * d, 0))
        fun touch(x: Float, y: Float, down: Int) {
            send(MotionEvent.ACTION_DOWN, x, y); assertEquals("asked at the touch, not at the let-go", down, asked)
            send(MotionEvent.ACTION_UP, x, y); Frames.run(100)
        }
        touch(mini.cx, mini.cy, 1)
        assertEquals(1, opened)
        touch(mini.r - 30f, mini.cy, 1) // ▶
        touch(g.pill.cx, g.pill.cy, 1) // the tabs
        assertEquals(1, opened)
    }
}
