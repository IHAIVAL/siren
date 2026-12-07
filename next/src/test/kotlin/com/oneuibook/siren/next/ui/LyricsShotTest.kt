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

    private fun shot(name: String, w: Int, h: Int, bg: Color = Color(0xFF26303F), drawn: (Bitmap) -> Boolean = { bright(it, 0, 0, it.width, it.height, min = 120) > 0 },
                     content: @androidx.compose.runtime.Composable () -> Unit): Pair<Bitmap, Float> {
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { Box(Modifier.fillMaxSize().background(bg)) { content() } }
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
        } while (!drawn(bmp) && tries++ < 40)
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
        // (0.0.12 feedback A, "전체 가사 번역 단어 추종 여전히 안 됨": 0.0.10 lit the library's translation row, which the
        // app hides; its caption is in the phonetic row) a fifth of the second line is sung, and so is the start of its
        // translation under it: its first letters bright, its last ones drawn dim, not yet lit
        val pT = (300 * d).toInt(); val pB = (322 * d).toInt()
        assertTrue("page translation's start lit", bright(b, (40 * d).toInt(), pT, (90 * d).toInt(), pB) > 20)
        assertTrue("page translation's end not lit yet", bright(b, (150 * d).toInt(), pT, (250 * d).toInt(), pB, min = 200) == 0)
        assertTrue("page translation's end drawn dim", bright(b, (150 * d).toInt(), pT, (250 * d).toInt(), pB, min = 70) > 20)

        // (b42 item 19) before the first line is sung, the credit line over it is as dim as the lines not sung yet:
        // nothing in its band is drawn at the strength of a line that was sung
        val (c, f) = shot("lyrics_credits", 411, 700) {
            LyricsPage(lines, { 3_000L }, {}, Modifier.padding(horizontal = 24.dp).size(363.dp, 700.dp), anchor = 200.dp)
        }
        assertTrue("credit line lit", bright(c, 0, (140 * f).toInt(), c.width, (195 * f).toInt(), min = 100) == 0)
        assertTrue("credit line drawn", bright(c, 0, (140 * f).toInt(), c.width, (195 * f).toInt(), min = 50) > 50)

        sourceLineOverTheFirstLineAndUnderTheLast()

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

        whiteCoverPreview(pre)
    }

    private fun dark(b: Bitmap, x0: Int, y0: Int, x1: Int, y1: Int, max: Int = 90): Int {
        var n = 0
        for (y in y0.coerceAtLeast(0) until y1.coerceAtMost(b.height)) for (x in x0.coerceAtLeast(0) until x1.coerceAtMost(b.width)) {
            val c = b.getPixel(x, y)
            if ((c shr 16 and 255) < max && (c shr 8 and 255) < max && (c and 255) < max) n++
        }
        return n
    }

    /**
     * 0.0.9 feedback 1 ("흰 커버에서 미리보기 가사 안 보임, 번역 그림자 어색"; the user's pick 12-07: dark text on a light
     * cover, no dark band): on white the preview's line and its translation are drawn dark, without a shadow (its
     * grey smudge round the translation went with it); white lines added on white (the old look) leave nothing to see. A white cover's foot is light, a
     * dark one's is not.
     */
    private fun whiteCoverPreview(pre: List<com.oneuibook.siren.next.lyrics.LyricsTimeline.Shown>) {
        val white = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.WHITE) }
        val navy = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF26303F.toInt()) }
        assertTrue("white cover: dark ink", com.oneuibook.siren.next.art.PreviewInk.light(white))
        assertTrue("dark cover: white ink", !com.oneuibook.siren.next.art.PreviewInk.light(navy))
        val (p, e) = shot("lyrics_preview_white", 411, 160, Color.White, { dark(it, 0, 0, it.width, it.height) > 0 }) {
            LyricsPreview(pre, { 13_000L }, Modifier.offset(24.dp, 20.dp).size(363.dp, 110.dp), dark = true)
        }
        val capT = (106 * e).toInt(); val capB = (130 * e).toInt()
        assertTrue("the line drawn dark on white", dark(p, (24 * e).toInt(), 0, (387 * e).toInt(), capT) > 200)
        assertTrue("its translation's start drawn dark", dark(p, (24 * e).toInt(), capT, (60 * e).toInt(), capB) > 20)
        // the part not sung yet is drawn too, lighter than the sung part (its end, not lit yet)
        assertTrue("its translation's end drawn, lighter", dark(p, (170 * e).toInt(), capT, (300 * e).toInt(), capB, max = 235) > 20 &&
            dark(p, (170 * e).toInt(), capT, (300 * e).toInt(), capB) == 0)
    }

    private fun count(b: Bitmap, y0: Int, y1: Int, want: (Int) -> Boolean): Int {
        var n = 0
        for (y in y0.coerceAtLeast(0) until y1.coerceAtMost(b.height)) for (x in 0 until b.width) if (want(b.getPixel(x, y))) n++
        return n
    }

    /**
     * (0.0.9 feedback, "가사 맨위 맨 아래에 출처 표기 하는거 없음") the lyrics' source line over the first line and under the
     * last (old drawSourceLine / drawEndSource), and the lines stay where they were without it.
     */
    // (a page shot in a second @Test of this class stays empty under Robolectric, see shot(): checked from pageAndPreview)
    private fun sourceLineOverTheFirstLineAndUnderTheLast() {
        val lines = LyricsTimeline.shown(song, sing = true, preview = false)
        val red = { c: Int -> (c shr 16 and 255) > 150 && (c shr 8 and 255) < 100 && (c and 255) < 100 }
        val green = { c: Int -> (c shr 8 and 255) > 150 && (c shr 16 and 255) < 100 && (c and 255) < 100 }
        val (b, d) = shot("lyrics_source", 411, 700) {
            LyricsPage(lines, { 3_000L }, {}, Modifier.padding(horizontal = 24.dp).size(363.dp, 700.dp), anchor = 200.dp,
                header = { Box(Modifier.size(120.dp, 12.dp).background(Color.Red)) },
                footer = { Box(Modifier.size(120.dp, 12.dp).background(Color.Green)) })
        }
        // the credit line (the first) is in its band, 140..195dp, as without the slots (pageAndPreview)
        assertTrue("credit line drawn", bright(b, 0, (140 * d).toInt(), b.width, (195 * d).toInt(), min = 50) > 50)
        // the header sits above it, nothing of it in or under the first line
        assertTrue("header drawn above the first line", count(b, 0, (140 * d).toInt(), red) > 100)
        assertTrue("header not over the lines", count(b, (140 * d).toInt(), b.height, red) == 0)
        // and starts where the lines' text does (16dp into the page)
        val firstRed = (0 until b.width).first { x -> (0 until (140 * d).toInt()).any { red(b.getPixel(x, it)) } }
        assertTrue("header at the lines' start ($firstRed)", kotlin.math.abs(firstRed - (40 * d).toInt()) <= 2)
        // the footer under the last line, after every line's light
        val greenRows = (0 until b.height).filter { y -> (0 until b.width).any { green(b.getPixel(it, y)) } }
        assertTrue("footer drawn", greenRows.isNotEmpty())
        val lastLit = (0 until b.height).last { y -> (0 until b.width).any { x -> val c = b.getPixel(x, y); (c shr 16 and 255) > 90 && (c shr 8 and 255) > 90 && (c and 255) > 90 } }
        assertTrue("footer under the last line ($lastLit, ${greenRows.first()})", greenRows.first() > lastLit)
    }
}
