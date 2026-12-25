package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.PlateauRows
import com.oneuibook.siren.next.layout.PlateauRows.Part
import com.oneuibook.siren.next.state.Palette
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Audit 12-25 PLAYER2-1: the song changes, or its length comes, while a finger pulls the seek bar's thumb. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class SmallMotionSeekTest {
    @Before fun pace() { Frames.fresh(); Frames.pace() }

    private val sought = ArrayList<Long>()
    private val actions = object : PlateauActions {
        override fun toggle() {}; override fun next() {}; override fun previous() {}; override fun seek(ms: Long) { sought += ms }
        override fun shuffle() {}; override fun repeat() {}; override fun add() {}; override fun more() {}; override fun output() {}
    }
    private fun song(id: String, ms: Long) = PlayerState(track = Track(TrackId("spotify:$id"), id, "Artist", durationMs = ms),
        playback = Playback(playing = false, positionMs = 0, durationMs = ms),
        palette = Palette(0xFF101010.toInt(), listOf(0xFFE04050.toInt()), corners = List(4) { 0xFF404040.toInt() }))
    private var state by mutableStateOf(song("a", 200_000))
    private val rows = PlateauRows.of(W, 0f, PlateauRows.Form())
    private val act by lazy {
        Robolectric.buildActivity(ComponentActivity::class.java).setup().get().also { a ->
            a.setContent {
                Box(Modifier.fillMaxSize().background(Color(0xFF202838))) {
                    Plateau(state, LBox(IN, IN, IN + W, IN + rows.height), 0f, PlateauRows.Form(), OutputLabel("", Glyph.DEVICE_PHONE), actions, true, face = false,
                        accent = Color(0xFF20E040))
                }
            }
            Frames.run(100)
        }
    }
    private val d get() = act.resources.displayMetrics.density
    private val bar = PlateauRows.widen(rows, W, 1f)[Part.BAR].box.let { LBox(it.l + IN, it.t + IN, it.r + IN, it.b + IN) }

    private var down = 0L
    private fun touch(what: Int, k: Float) {
        if (what == MotionEvent.ACTION_DOWN) down = SystemClock.uptimeMillis()
        act.window.decorView.dispatchTouchEvent(MotionEvent.obtain(down, SystemClock.uptimeMillis(), what, (bar.l + bar.w * k) * d, bar.cy * d, 0))
        Frames.run(32)
    }
    private fun pull(from: Float, to: Float) {
        touch(MotionEvent.ACTION_DOWN, from)
        for (i in 1..6) touch(MotionEvent.ACTION_MOVE, from + (to - from) * i / 6f)
    }

    /** The bar is drawn as played (in the accent) at [k] of its width. */
    private fun playedAt(k: Float): Boolean {
        val v = act.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        val x = ((bar.l + bar.w * k) * d).toInt()
        return ((bar.t * d).toInt()..(bar.b * d).toInt()).any { y -> b.getPixel(x, y).let { c -> (c shr 8 and 255) > 150 && (c shr 16 and 255) < 120 } }
    }

    @Test fun anotherSongUnderTheFingerLeavesNoThumbBehind() {
        pull(0.1f, 0.6f)
        assertTrue("the thumb is where the finger is", playedAt(0.3f))
        state = song("b", 300_000)
        Frames.run(64)
        assertFalse("the new song's own place", playedAt(0.3f))
        touch(MotionEvent.ACTION_MOVE, 0.7f)
        assertFalse("the finger has nothing of the new song", playedAt(0.3f))
        touch(MotionEvent.ACTION_UP, 0.7f)
        assertEquals("the new song is not sought", emptyList<Long>(), sought)
        assertFalse(playedAt(0.3f))
        // and the next pull is the new song's
        pull(0.1f, 0.5f)
        assertTrue(playedAt(0.3f))
        touch(MotionEvent.ACTION_UP, 0.5f)
        assertEquals(1, sought.size)
        assertEquals(150_000f, sought[0].toFloat(), 6_000f)
        assertFalse(playedAt(0.3f))
    }

    @Test fun anotherSongOfTheSameLengthIsAnotherSong() {
        pull(0.1f, 0.6f)
        state = song("b", 200_000)
        Frames.run(64)
        assertFalse(playedAt(0.3f))
        touch(MotionEvent.ACTION_UP, 0.6f)
        assertEquals(emptyList<Long>(), sought)
    }

    /** The player knows the song's length better than the list did: the pull goes on. */
    @Test fun theLengthPutRightUnderTheFingerKeepsThePull() {
        pull(0.1f, 0.4f)
        state = song("a", 220_000)
        Frames.run(64)
        assertTrue(playedAt(0.3f))
        touch(MotionEvent.ACTION_MOVE, 0.5f)
        touch(MotionEvent.ACTION_UP, 0.5f)
        assertEquals(1, sought.size)
        assertEquals(110_000f, sought[0].toFloat(), 5_000f)
        assertFalse(playedAt(0.3f))
    }

    private companion object { const val W = 395f; const val IN = 8f }
}
