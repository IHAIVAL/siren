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
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.lyrics.Backing
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsTimeline
import org.junit.Assert.assertEquals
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
    /** Where the synced page's letters start in a page 24dp in: the library's 16dp inside it. */
    private val SYNCED_START = 24f + 16f

    // (each test its own frames: after another one a page stayed empty)
    @Before fun pace() { Frames.pace(); Frames.fresh() }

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
        // (b68 item 15: the synced lines' letters start 16dp inside the page, the library's own inset)
        val xs = leftmost(b, 0, b.height, min = 100) / d
        assertTrue("synced letters at ${xs}dp", kotlin.math.abs(xs - SYNCED_START) < 3f)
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
        blackClipPreview(pre)
        lineChangeKeepsTheTop(pre)
    }

    private fun leftmost(b: Bitmap, y0: Int, y1: Int, min: Int = 150): Int {
        for (x in 0 until b.width) for (y in y0.coerceAtLeast(0) until y1.coerceAtMost(b.height)) {
            val c = b.getPixel(x, y)
            if ((c shr 16 and 255) > min && (c shr 8 and 255) > min && (c and 255) > min) return x
        }
        return -1
    }

    /**
     * b68 item 15 (user "가사 중침 조건: 싱크 없음", 폴드 울트라 main screen: unsynced letters 8dp from the window's middle):
     * in the same box the plain list's letters start where the synced page's do, the library's 16dp in.
     */
    @Test
    fun unsyncedLinesStartWhereSyncedOnesDo() {
        val plain = Lyrics(listOf(Line(-1, -1, "Lonely line without timing"), Line(-1, -1, "Second plain line")), synced = false)
        val (u, d) = shot("lyrics_page_unsynced", 411, 400, drawn = { bright(it, 0, 0, it.width, it.height, min = 150) > 0 }) {
            LyricsPage(LyricsTimeline.shown(plain, sing = false, preview = false), { 0L }, {},
                Modifier.padding(horizontal = 24.dp).size(363.dp, 400.dp))
        }
        val xu = leftmost(u, 0, u.height) / d
        // (the synced page's letters: SYNCED_START, measured in pageAndPreview)
        assertTrue("plain list's first letter at ${xu}dp, the synced page's at ${SYNCED_START}dp (24 + 16 in)", kotlin.math.abs(xu - SYNCED_START) < 3f)
    }

    /** b65 G3: over a black clip frame the same white lines read as they are (the glyphs bright at their edges). */
    private fun blackClipPreview(pre: List<com.oneuibook.siren.next.lyrics.LyricsTimeline.Shown>) {
        val (p, e) = shot("lyrics_preview_black", 411, 160, Color.Black) {
            LyricsPreview(pre, { 13_000L }, Modifier.offset(24.dp, 20.dp).size(363.dp, 110.dp))
        }
        // the sung words of the line in focus (its first row, at the top of the box): white glyphs on the black frame
        assertTrue("the line bright on black", bright(p, (24 * e).toInt(), 0, (230 * e).toInt(), (40 * e).toInt()) > 200)
    }

    /**
     * b65 G9 (recording e3a2dd54, "가사 줄 바뀔 때 반 줄만 보임"): half way through a line change the leaving line, which
     * reaches over the preview's top, is still drawn there, half strong: the fade has no layer of its own to cut it.
     */
    private fun lineChangeKeepsTheTop(pre: List<com.oneuibook.siren.next.lyrics.LyricsTimeline.Shown>) {
        val clock = androidx.compose.runtime.mutableLongStateOf(13_000L)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { Box(Modifier.fillMaxSize().background(Color(0xFF26303F))) {
            LyricsPreview(pre, { clock.longValue }, Modifier.offset(24.dp, 20.dp).size(363.dp, 110.dp))
        } }
        val d = act.resources.displayMetrics.density
        val bmp = Bitmap.createBitmap((411 * d).toInt(), (160 * d).toInt(), Bitmap.Config.ARGB_8888)
        fun draw() { bmp.eraseColor(0); act.window.decorView.draw(Canvas(bmp)) }
        val top = { bright(bmp, (24 * d).toInt(), 0, (387 * d).toInt(), (19 * d).toInt(), min = 100) }
        var tries = 0
        do { Frames.work(); root(act.window.decorView)?.measureAndLayoutForTest(); Frames.run(64); draw() } while (top() == 0 && tries++ < 40)
        assertTrue("the long line reaches over the top before the change", top() > 0)
        // (the next line: the fade starts; 160 ms of its 320)
        clock.longValue = 16_500L
        Frames.run(32)
        root(act.window.decorView)?.measureAndLayoutForTest()
        Frames.run(128)
        draw()
        File(File("build/outputs/ui-screens").apply { mkdirs() }, "n5_lyrics_preview_midfade.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue("mid-fade: the leaving line still over the top, not cut", top() > 0)
    }

    /**
     * User 12-28 "가사 미리보기 시작점을 제목이랑 같은 열로": as they are drawn, the first letter of the preview's line, of its
     * translation and of the title stand on one column, whatever the language, on a phone and on the open 폴드 울트라 (its larger letters).
     */
    private fun lettersOnTheTitlesColumn(name: String, win: com.oneuibook.siren.next.layout.WindowSpec, sp: Float) {
        val o = com.oneuibook.siren.next.layout.Layout.compute(win, com.oneuibook.siren.next.state.Progress(open = 1f, expand = 1f), face = false)
        val none = object : PlateauActions {
            override fun toggle() {}; override fun next() {}; override fun previous() {}; override fun seek(ms: Long) {}
            override fun shuffle() {}; override fun repeat() {}; override fun add() {}; override fun more() {}
            override fun output() {}
        }
        for ((title, line, under) in listOf(Triple("夜に駆ける", "夜に駆ける 君の声が", "밤을 달리는 너의 목소리가"), Triple("밤을 달리는 노래", "밤을 달리는 너의", "Running through"), Triple("Running", "Running line", "달리는 줄"))) {
            val st = com.oneuibook.siren.next.state.PlayerState(track = com.oneuibook.siren.next.state.Track(com.oneuibook.siren.next.state.TrackId("spotify:edge"), title, "Someone", durationMs = 60_000),
                playback = com.oneuibook.siren.next.state.Playback(playing = false, positionMs = 10_900, durationMs = 60_000))
            val words = LyricsTimeline.shown(Lyrics(listOf(Line(8_000, 11_000, line, trans = under)), synced = true), sing = false, preview = true)
            val (b, d) = shot("preview_edge_${name}_${title.first().code}", win.w.toInt(), win.h.toInt(), drawn = { bright(it, 0, 0, it.width, (o.preview.b * it.width / win.w).toInt(), min = 150) > 0 }) {
                Plateau(st, o.plateau, 0f, o.form, OutputLabel("", Glyph.DEVICE_PHONE), none, dark = true, face = false)
                LyricsPreview(words, { 10_900L }, Modifier.offset(o.preview.l.dp, o.preview.t.dp).size(o.preview.w.dp, o.preview.h.dp), LyricsStyle.ofSp(sp))
            }
            // (the translation: the last rows over the preview's foot)
            val cut = o.preview.b - LyricsStyle.ofSp(sp).captionSp * 1.1f
            val t = com.oneuibook.siren.next.layout.PlateauRows.of(o.plateau.w, 0f, o.form)[com.oneuibook.siren.next.layout.PlateauRows.Part.TITLE].box
            val xs = listOf(o.preview.t - 20f to cut - 6f, cut to o.preview.b, o.plateau.t + t.t to o.plateau.t + t.b).map { (from, to) -> leftmost(b, (from * d).toInt(), (to * d).toInt()) / d }
            println("EDGE $name $title: line ${xs[0]}, translation ${xs[1]}, title ${xs[2]} dp")
            assertTrue("$name $title: $xs", xs.all { it > 0f } && xs.max() - xs.min() < 2f)
        }
    }

    @Test fun thePreviewsLettersStandOnTheTitlesColumn() =
        lettersOnTheTitlesColumn("phone", com.oneuibook.siren.next.layout.WindowSpec(411f, 891f, com.oneuibook.siren.next.layout.Insets(24f, 24f)), 26f)

    @Config(sdk = [35], qualifiers = "w707dp-h823dp-xhdpi")
    @Test fun thePreviewsLettersStandOnTheTitlesColumnOnTheOpenFold() =
        lettersOnTheTitlesColumn("open", com.oneuibook.siren.next.layout.WindowSpec(707f, 823f, com.oneuibook.siren.next.layout.Insets(24f, 24f)), 32f)

    /** ... and nothing of it is cut there, the letters that lift as they are sung included: the same picture as 8dp further in. (Its shadow is a render effect, which no shot here has.) */
    @Test fun thePreviewIsWholeByThePanesEdge() {
        val pre = LyricsTimeline.shown(song, sing = true, preview = true)
        for (at in listOf(9_000L, 13_000L)) {
            val (a, b) = listOf(24, 16).map { x -> shot("preview_whole_$x", 411, 160) {
                LyricsPreview(pre, { at }, Modifier.offset(x.dp, 40.dp).size(363.dp, 110.dp))
            } }
            val by = (8 * a.second).toInt()
            var off = 0
            for (y in 0 until a.first.height) for (x in by until a.first.width) if (maxOf(a.first.getPixel(x, y) and 255, b.first.getPixel(x - by, y) and 255) - minOf(a.first.getPixel(x, y) and 255, b.first.getPixel(x - by, y) and 255) > 8) off++
            assertTrue("at $at: $off pixels differ", off < 20)
        }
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
     * One preview look everywhere (user 12-07 "그럼 가사 색변경 대신 그걸로", 0.0.15 b65 G3; replaces 0.0.9 feedback 1's
     * dark ink on light covers): white lines drawn as they are, with a strong soft shadow, so they are read on a white
     * cover (a dark halo round every glyph, and the cover untouched away from the lines) as well as on a dark one.
     */
    private fun whiteCoverPreview(pre: List<com.oneuibook.siren.next.lyrics.LyricsTimeline.Shown>) {
        val (p, e) = shot("lyrics_preview_white", 411, 160, Color.White, { dark(it, 0, 0, it.width, it.height, max = 215) > 0 }) {
            LyricsPreview(pre, { 13_000L }, Modifier.offset(24.dp, 20.dp).size(363.dp, 110.dp))
        }
        val capT = (106 * e).toInt()
        // the glyphs themselves stay white on white; what makes them readable is the shadow around them, the line
        // layer's own drop shadow (previewShadow: the lyrics library draws the sung line without a text shadow). A render
        // effect: this software shot does not draw it, so here it is only built; its look is checked on the device.
        assertTrue("the drop shadow is made", runCatching { previewShadow(e) }.getOrNull() != null)
        assertTrue("the line is still white, not dark ink", bright(p, (24 * e).toInt(), (60 * e).toInt(), (387 * e).toInt(), capT) > 200)
        // no band: the cover away from the lines is untouched
        assertTrue("no dark band under the lines", dark(p, 0, (140 * e).toInt(), p.width, p.height, max = 245) == 0)
        assertTrue("no dark band left of the lines", dark(p, 0, 0, (20 * e).toInt(), p.height, max = 245) == 0)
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
        // (26.1229.5: nothing is sung yet at 3 s, so the last line's caption is dim too, 70 to 90)
        val lastLit = (0 until b.height).last { y -> (0 until b.width).any { x -> val c = b.getPixel(x, y); (c shr 16 and 255) > 50 && (c shr 8 and 255) > 50 && (c and 255) > 50 } }
        assertTrue("footer under the last line ($lastLit, ${greenRows.first()})", greenRows.first() > lastLit)
    }

    /**
     * (user 12-23 on the picture of the queue sheet, "이라믄 가사 작아질필요 없지 않나") The sheet up leaves the line and its
     * translation as large as they are over the cover; a translation with no room goes, and only a line taller than the
     * room by itself is drawn smaller, all of it.
     */
    @Test fun theSheetLeavesTheLineItsSize() {
        val lines = LyricsTimeline.shown(song, sing = false, preview = true)
        // how tall the drawn line is, dp, in a box of 100dp with [room] dp over its foot
        fun tall(name: String, room: Float?, up: Float = 1f): Float {
            var top = Float.NaN
            // (the line reaches further right than its translation: drawn, not only the translation, which is ready first)
            val d = shot("rise_$name", 411, 160, drawn = { bright(it, it.width / 2, 0, it.width, it.height, min = 60) > 0 }) {
                LyricsPreview(lines, { 13_000L }, Modifier.padding(top = 50.dp).size(360.dp, 100.dp), LyricsStyle.ofSp(24f), onTop = { top = it },
                    rise = room?.let { LineRise(it) { up } })
            }.second
            return 100f - top / d
        }
        val rest = tall("rest", null)
        assertTrue("a line on two rows with its translation: $rest", rest > 70f)
        assertEquals("room for all", rest, tall("room", rest + 1f), 0.5f)
        assertEquals("the sheet down", rest, tall("down", 20f, up = 0f), 0.5f)
        val alone = tall("alone", rest - 4f)
        assertTrue("without its translation: $alone of $rest", alone < rest - 12f && alone > rest - 40f)
        assertEquals("the line itself the same size in less room", alone, tall("alone2", alone + 1f), 0.5f)
        assertEquals("a line with no room: all of it, in the room", alone * 0.8f, tall("small", alone * 0.8f), 1f)
        val half = tall("half", rest - 4f, up = 0.5f)
        assertTrue("on its way: $half between $alone and $rest", half > alone + 2f && half < rest - 2f)
    }

    private val duet = Lyrics(listOf(
        Line(1000, 4000, "Leave the light on", trans = "불을 켜 둬", voice = 1, backing = Backing(3000, 6000, "ooh the light", trans = "오 불빛")),
        Line(5000, 7000, "I will be home", trans = "집에 갈게", voice = 2, backing = Backing(6500, 9000, "be home")),
        Line(8000, 9500, "Two windows", voice = -1),
        Line(18_000, 20_000, "One more mile", voice = 2),
    ), synced = true)

    private fun rightmost(b: Bitmap, y0: Int, y1: Int, min: Int): Int =
        (b.width - 1 downTo 0).firstOrNull { x -> bright(b, x, y0, x + 1, y1, min) > 0 } ?: -1

    /**
     * (12-23, "듀엣 좌우 가사와 배경 보컬") The lyrics page of a duet: the other singer's line ends at the lines' right edge,
     * its translation too, and the background vocals are under their line's translation, on its side and smaller. The next
     * line goes to its place at its start, the last one's background vocals sounding on.
     */
    @Test fun aDuetsPage() {
        val lines = LyricsTimeline.shown(duet, sing = false, preview = false)
        fun page(at: Long) = shot("duet_page_$at", 411, 700) {
            LyricsPage(lines, { at }, {}, Modifier.padding(horizontal = 24.dp).size(363.dp, 700.dp), anchor = 200.dp)
        }
        // the letters between two heights (dp): where they begin and end, and how tall all of them are
        fun Pair<Bitmap, Float>.box(from: Int, to: Int): FloatArray {
            val (b, d) = this
            val y0 = (from * d).toInt(); val y1 = (to * d).toInt()
            val rows = (y0 until y1).filter { bright(b, 0, it, b.width, it + 1, 80) > 0 }
            assertTrue("letters between $from and $to dp", rows.isNotEmpty())
            return floatArrayOf(leftmost(b, y0, y1, 80) / d, rightmost(b, y0, y1, 80) / d, (rows.last() - rows.first()) / d)
        }
        val left = SYNCED_START; val right = 411f - SYNCED_START
        val first = page(3_600)
        val line = first.box(196, 236); val behind = first.box(264, 290)
        assertEquals("the first singer's line on the left", left, line[0], 3f)
        assertEquals("what sounds behind it under its translation, on its side", left, behind[0], 3f)
        assertTrue("and smaller: ${behind[2]} of ${line[2]}", behind[2] < line[2] * 0.85f)
        val second = page(5_400)
        val other = second.box(196, 236); val caption = second.box(236, 262)
        assertEquals("the other singer's line at the right edge, in its place while the first one's background sounds", right, other[1], 3f)
        assertTrue("and not from the left: ${other[0]}", other[0] > 120f)
        assertEquals("its translation too", right, caption[1], 3f)
        assertTrue(caption[0] > 200f)
    }

    /** (user 12-23 on the pictures of a duet, "미리보기에선 하지 말자 이거") The preview of a duet, point for point as one singer's. */
    @Test fun aDuetsPreviewLooksAsOneSingers() {
        val alone = duet.copy(lines = duet.lines.map { it.copy(voice = 0, backing = null) })
        // (a line and its background; the other singer's; its background alone; a break)
        for (at in listOf(3_600L, 5_400L, 7_600L, 14_000L)) {
            val (a, b) = listOf(duet, alone).mapIndexed { i, l ->
                val pre = LyricsTimeline.shown(l, sing = true, preview = true)
                shot("duet_preview_${at}_$i", 411, 160, drawn = { at == 7_600L || bright(it, 0, 0, it.width, it.height, 120) > 0 }) {
                    LyricsPreview(pre, { at }, Modifier.offset(24.dp, 20.dp).size(363.dp, 110.dp))
                }.first
            }
            assertTrue("at $at", a.sameAs(b))
        }
    }

    /**
     * One line of the preview fades into the next: never less light than the fainter of the two gives, never more than the
     * brighter one. (The line went out for the frame the fade began in, and flashed back in the one after it.)
     */
    @Test fun theLineChangeDoesNotFlash() {
        val pre = LyricsTimeline.shown(duet.copy(lines = listOf(Line(1000, 4000, "Leave the light on"), Line(4000, 7000, "I will be home then"))), sing = false, preview = true)
        val clock = androidx.compose.runtime.mutableLongStateOf(3_990L)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { Box(Modifier.fillMaxSize().background(Color.Black)) {
            LyricsPreview(pre, { clock.longValue }, Modifier.offset(24.dp, 20.dp).size(363.dp, 110.dp))
        } }
        val d = act.resources.displayMetrics.density
        val bmp = Bitmap.createBitmap((411 * d).toInt(), (160 * d).toInt(), Bitmap.Config.ARGB_8888)
        val px = IntArray(bmp.width * bmp.height)
        fun light(): Long {
            bmp.eraseColor(0); act.window.decorView.draw(Canvas(bmp))
            bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            return px.sumOf { (it and 255).toLong() }
        }
        fun rest(): Long { repeat(12) { Frames.work(); root(act.window.decorView)?.measureAndLayoutForTest(); Frames.run(64) }; return light() }
        val before = rest()
        assertTrue("the first line drawn", before > 0)
        clock.longValue = 4_010L
        val frames = (1..30).map { Frames.run(16); if (it % 4 == 0) Frames.work(2); light() }
        val after = rest()
        val low = minOf(before, after) * 0.8; val high = maxOf(before, after) * 1.2
        assertTrue("$before → $after: $frames", frames.all { it > low && it < high })
    }

    /** The rows of the texts Compose itself draws in [content] (the library's own lines are not among them). */
    private fun texts(content: @androidx.compose.runtime.Composable () -> Unit): List<List<String>> {
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { Box(Modifier.fillMaxSize()) { content() } }
        repeat(6) { Frames.work(); root(act.window.decorView)?.measureAndLayoutForTest(); Frames.run(64) }
        fun all(n: androidx.compose.ui.semantics.SemanticsNode): List<androidx.compose.ui.semantics.SemanticsNode> = listOf(n) + n.children.flatMap(::all)
        return all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode).mapNotNull { n ->
            val got = ArrayList<androidx.compose.ui.text.TextLayoutResult>()
            n.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult)?.action?.invoke(got)
            got.firstOrNull()?.let { l -> (0 until l.lineCount).map { l.layoutInput.text.text.substring(l.getLineStart(it), l.getLineEnd(it)).trim() } }
        }
    }

    /** 3.16.0 (user "그리고 줄바꿈 좀 손봐주면 안돼?"): lyrics without timing, and the translation in the preview over the plateau. */
    @Test fun whatComposeDrawsIsBrokenWhereItPausesToo() {
        val trans = "우연의 끝, 필연의 끝, 말은 빛마저도 넘어서 닿지 못할 곳까지"
        val plain = Lyrics(listOf(Line(-1, -1, "輝いて消えないものに手を伸ばして", trans = trans)), synced = false)
        val page = texts { LyricsPage(LyricsTimeline.shown(plain, sing = false, preview = false), { 0L }, {}, Modifier.size(411.dp, 400.dp)) }
        assertEquals(listOf(listOf("輝いて消えないものに", "手を伸ばして"), listOf("우연의 끝, 필연의 끝,", "말은 빛마저도 넘어서 닿지 못할 곳까지")), page)
        val timed = Lyrics(listOf(Line(1000, 4000, "輝いて消えない", trans = trans)), synced = true)
        val preview = texts { LyricsPreview(LyricsTimeline.shown(timed, sing = false, preview = true), { 2_000L }, Modifier.size(380.dp, 110.dp)) }
        assertEquals(listOf(listOf("우연의 끝, 필연의 끝,", "말은 빛마저도 넘어서 닿지 못할 곳까지")), preview)
    }
}
