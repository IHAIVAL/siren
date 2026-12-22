package com.oneuibook.siren.next.ui

import android.os.SystemClock
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * b25 (user 12-05 "홈 스크롤이 안됨", "걍 모든 터치가 먹통"): the bottom bar sat over the whole page and took every tap
 * and drag. Taps and drags over the pages must reach the pages; a tap on the music bar still opens the player.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TouchThroughTest {
    @Before fun pace() = Frames.pace()

    @Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
    @Test fun pagesGetTouchesBarGetsItsOwn() {
        val app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true } // (2.5.0 round C1: a Connect device keeps the session now; Robolectric has no service to bind)
        app.store.update {
            it.copy(track = Track(TrackId("spotify:touch"), "Song", "Artist", "Album", 200_000),
                playback = Playback(playing = false, positionMs = 1_000, durationMs = 200_000),
                output = OutputDevice("tv", "TV", OutputDevice.Kind.CONNECT))
        }
        var pageTaps = 0
        var pageDrag = 0f
        var opened = 0
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().clickable { pageTaps++ }.pointerInput(Unit) { detectVerticalDragGestures { _, d -> pageDrag += d } })
                BottomBar(app, app.browse, 411f, 891f, fold = rememberBarFold(false), bottomInset = 24f, tablet = false, onOpenPlayer = { opened++ },
                    modifier = Modifier.fillMaxSize())
            }
        }
        Frames.run(800)
        val d = act.resources.displayMetrics.density
        val root = act.window.decorView

        tap(root, 200f * d, 300f * d)
        Frames.run(100)
        assertEquals("a tap on the page reaches it", 1, pageTaps)

        drag(root, 200f * d, 500f * d, 200f * d, 200f * d)
        Frames.run(100)
        assertTrue("a drag on the page scrolls it ($pageDrag)", pageDrag < -100f * d)

        // the music bar: above the tabs at the foot (tabs 71 + gap 8 + bar 71 over the inset and raise)
        val g = Dock.geometry(411f, 891f, 24f, false, app.browse.nav.places.value.size + 1, 1f, 0f)
        val mini = g.mini!!
        tap(root, mini.cx * d, mini.cy * d)
        Frames.run(100)
        assertEquals("a tap on the music bar opens the player", 1, opened)
        assertEquals("…and not the page under it", 1, pageTaps)
    }

    private fun ev(action: Int, down: Long, x: Float, y: Float) =
        MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0)

    private fun tap(v: android.view.View, x: Float, y: Float) {
        val t = SystemClock.uptimeMillis()
        v.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN, t, x, y))
        Frames.run(48)
        v.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, t, x, y))
    }

    private fun drag(v: android.view.View, x0: Float, y0: Float, x1: Float, y1: Float) {
        val t = SystemClock.uptimeMillis()
        v.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN, t, x0, y0))
        for (i in 1..10) {
            Frames.run(16)
            v.dispatchTouchEvent(ev(MotionEvent.ACTION_MOVE, t, x0 + (x1 - x0) * i / 10f, y0 + (y1 - y0) * i / 10f))
        }
        v.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, t, x1, y1))
    }
}
