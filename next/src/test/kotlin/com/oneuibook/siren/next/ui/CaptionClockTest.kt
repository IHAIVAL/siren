package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsTimeline
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 2.0.1 b69 item 2 L1 (user "가사창 버벅임"): on the lyrics page only the sung line's caption reads the clock. Every caption
 * on screen read it while drawing, so all of them (and their lines' layers) were drawn again every frame. Now, while the
 * clock moves inside one line, a frame draws the sung line's caption rows only, however many captioned lines are shown.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class CaptionClockTest {
    @Before fun pace() = Frames.pace()

    private val song = Lyrics(listOf(
        Line(8000, 11000, "First line of the song", trans = "첫째 줄"),
        Line(12000, 15000, "Second line of the song", trans = "둘째 줄"),
        Line(16000, 19000, "Third line of the song", trans = "셋째 줄"),
        Line(20000, 23000, "Fourth line of the song", trans = "넷째 줄"),
        Line(24000, 27000, "Fifth line of the song", trans = "다섯째 줄"),
        Line(28000, 31000, "Sixth line of the song", trans = "여섯째 줄"),
    ), synced = true)

    private fun root(v: android.view.View): androidx.compose.ui.node.RootForTest? {
        if (v is androidx.compose.ui.node.RootForTest) return v
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    @Test
    fun onlyTheSungCaptionIsDrawnAgain() {
        val clock = mutableLongStateOf(12_300L)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val lines = LyricsTimeline.shown(song, sing = true, preview = false)
        act.setContent { Box(Modifier.fillMaxSize().background(Color(0xFF26303F))) {
            LyricsPage(lines, { clock.longValue }, {}, Modifier.padding(horizontal = 24.dp).size(363.dp, 800.dp), anchor = 200.dp)
        } }
        val d = act.resources.displayMetrics.density
        val bmp = Bitmap.createBitmap((411 * d).toInt(), (800 * d).toInt(), Bitmap.Config.ARGB_8888)
        fun frame() { root(act.window.decorView)?.measureAndLayoutForTest(); Frames.run(32); bmp.eraseColor(0); act.window.decorView.draw(Canvas(bmp)) }
        // (the library lays the lines out off the main thread: until the captions are drawn at all)
        var tries = 0
        LyricsHooks.captionDraws = 0
        do { Frames.work(); frame() } while (LyricsHooks.captionDraws < 6 && tries++ < 40)
        repeat(4) { Frames.work(); frame() }
        // the clock moves inside the second line: 10 frames
        // (a test draws in software, where every row is drawn each time; on a phone only a row whose state it read
        // changed is drawn again, and the clock changes every frame: the rows that read it are the rows drawn again)
        LyricsHooks.captionDraws = 0
        LyricsHooks.captionClockReads = 0
        for (i in 1..10) { clock.longValue = 12_300L + i * 100L; frame() }
        val drawn = LyricsHooks.captionDraws / 10.0
        val perFrame = LyricsHooks.captionClockReads / 10.0
        assertTrue("the captions were drawn: $drawn per frame", drawn >= 6.0)
        // (one line sung: its translation row, and the pronunciation row the app puts its translation in)
        assertTrue("caption rows reading the clock per frame: $perFrame (6 captioned lines on screen)", perFrame <= 2.0)
        assertTrue("the sung caption still reads the clock: $perFrame", perFrame >= 1.0)
    }
}
