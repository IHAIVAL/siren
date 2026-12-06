package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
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
import java.io.File

/** N5: the lyrics page and the preview as the lyrics library draws them (pictures in build/outputs/ui-screens). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class LyricsShotTest {
    @Before fun pace() = Frames.pace()

    private val song = Lyrics(listOf(
        Line(0, 0, "作词 : Someone"),
        Line(8000, 11000, "夜に駆ける 君の声が", trans = "밤을 달리는 너의 목소리가", pron = "요루니 카케루"),
        Line(12000, 15000, "Second line of the song that is long enough to wrap onto two lines", trans = "두 줄로 넘어가는 긴 두 번째 줄"),
        Line(16000, 19000, "Third line"),
        Line(20000, 23000, "Fourth line", trans = "넷째 줄"),
        Line(24000, 27000, "Fifth line"),
    ), synced = true)

    private fun shot(name: String, w: Int, h: Int, content: @androidx.compose.runtime.Composable () -> Unit): Pair<Bitmap, Float> {
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { Box(Modifier.fillMaxSize().background(Color(0xFF26303F))) { content() } }
        Frames.run()
        val d = act.resources.displayMetrics.density
        val bmp = Bitmap.createBitmap((w * d).toInt(), (h * d).toInt(), Bitmap.Config.ARGB_8888)
        // (the library lays its lines out and rasters them off the main thread: the shot is taken once something is drawn)
        var tries = 0
        do {
            Frames.work()
            // (measured and laid out as the device's next frame would: in a test after another the frames alone do
            // not lay the page out again once its lines are ready, and it stays empty)
            root(act.window.decorView)?.measureAndLayoutForTest()
            Frames.run(64)
            bmp.eraseColor(0)
            act.window.decorView.draw(Canvas(bmp))
        } while (bright(bmp, 0, 0, bmp.width, bmp.height, min = 120) == 0 && tries++ < 40)
        // (and once the lines have come to rest: the page scrolls the sung line to its place)
        repeat(4) { Frames.work(); root(act.window.decorView)?.measureAndLayoutForTest() }
        Frames.run(64)
        bmp.eraseColor(0)
        act.window.decorView.draw(Canvas(bmp))
        File(File("build/outputs/ui-screens").apply { mkdirs() }, "n5_$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp to d
    }

    private fun root(v: android.view.View): androidx.compose.ui.node.RootForTest? {
        if (v is androidx.compose.ui.node.RootForTest) return v
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun bright(b: Bitmap, x0: Int, y0: Int, x1: Int, y1: Int, min: Int = 235): Int {
        var n = 0
        for (y in y0.coerceAtLeast(0) until y1.coerceAtMost(b.height)) for (x in x0.coerceAtLeast(0) until x1.coerceAtMost(b.width)) {
            val c = b.getPixel(x, y)
            if ((c shr 16 and 255) > min && (c shr 8 and 255) > min && (c and 255) > min) n++
        }
        return n
    }

    /** The page, then the preview. */
    @Test
    fun pageAndPreview() {
        val lines = LyricsTimeline.shown(song, sing = true, preview = false)
        val (b, d) = shot("lyrics_page", 411, 700) {
            LyricsPage(lines, { 12_600L }, {}, Modifier.padding(horizontal = 24.dp).size(363.dp, 700.dp), anchor = 200.dp)
        }
        // the sung line (the second, half sung) is bright around the anchor; the lines are dimmed elsewhere
        assertTrue(bright(b, (24 * d).toInt(), (200 * d).toInt(), (387 * d).toInt(), (260 * d).toInt()) > 200)
        assertTrue(bright(b, 0, (600 * d).toInt(), b.width, b.height) < 50)

        // (b42 item 19) before the first line is sung, the credit line over it is as dim as the lines not sung yet:
        // nothing in its band is drawn at the strength of a line that was sung
        val (c, f) = shot("lyrics_credits", 411, 700) {
            LyricsPage(lines, { 3_000L }, {}, Modifier.padding(horizontal = 24.dp).size(363.dp, 700.dp), anchor = 200.dp)
        }
        assertTrue("credit line lit", bright(c, 0, (140 * f).toInt(), c.width, (195 * f).toInt(), min = 100) == 0)
        assertTrue("credit line drawn", bright(c, 0, (140 * f).toInt(), c.width, (195 * f).toInt(), min = 50) > 50)

        val pre = LyricsTimeline.shown(song, sing = true, preview = true)
        // room for little more than two lines: the long wrapped line with its translation keeps its size and reaches over
        // the room's top (0.0.7 feedback 2, "작아지는 문제": until 0.0.7 it was drawn smaller, down to 70 %)
        val (p, e) = shot("lyrics_preview", 411, 160) {
            LyricsPreview(pre, { 13_000L }, Modifier.offset(24.dp, 20.dp).size(363.dp, 110.dp))
        }
        // nothing is drawn below the preview's bottom (130dp) and the line reaches it
        assertTrue(bright(p, 0, (131 * e).toInt(), p.width, p.height, min = 150) == 0)
        assertTrue(bright(p, (24 * e).toInt(), (100 * e).toInt(), (387 * e).toInt(), (130 * e).toInt(), min = 200) > 50)
        // the text starts at the preview's left edge (pending bug: preview left alignment)
        assertTrue(bright(p, (24 * e).toInt(), (20 * e).toInt(), (34 * e).toInt(), (130 * e).toInt()) > 0)
        assertTrue(bright(p, 0, 0, (23 * e).toInt(), p.height) == 0)
        assertTrue("not drawn smaller: over the room's top", bright(p, (24 * e).toInt(), 0, (387 * e).toInt(), (19 * e).toInt(), min = 150) > 0)
        // (0.0.7 feedback 1, "번역 가사는 추종 안되는"): a third of the line is sung, and so is a third of its translation:
        // its first letters bright, its last ones not yet (the library drew a caption whole at once)
        val capT = (106 * e).toInt(); val capB = (130 * e).toInt()
        assertTrue("translation's start lit", bright(p, (24 * e).toInt(), capT, (60 * e).toInt(), capB) > 20)
        assertTrue("translation's end not lit yet", bright(p, (170 * e).toInt(), capT, (300 * e).toInt(), capB, min = 200) == 0)
        assertTrue("translation's end drawn dim", bright(p, (170 * e).toInt(), capT, (300 * e).toInt(), capB, min = 90) > 20)
    }
}
