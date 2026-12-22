package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.PlateauRows
import com.oneuibook.siren.next.layout.PlateauRows.Part
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Palette
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/**
 * N4: the plateau drawn in its forms on a phone-wide window (pictures in build/outputs/ui-screens for a look), and the
 * pixels where its parts should be.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class PlateauShotTest {
    private val state = PlayerState(
        track = Track(TrackId("spotify:abc"), "Shooting Star", "Some Artist", durationMs = 214_000, liked = true),
        palette = Palette(0xFF101010.toInt(), listOf(0xFFE04050.toInt()), corners = listOf(0xFFD03A4A.toInt(), 0xFF3050C0.toInt(), 0xFF8040A0.toInt(), 0xFFE0A030.toInt())),
        playback = Playback(playing = false, positionMs = 61_000, durationMs = 214_000),
        shuffle = true, repeat = RepeatMode.ONE, bpm = 128f,
        output = OutputDevice.THIS_PHONE,
    )
    private val none = object : PlateauActions {
        override fun toggle() {}; override fun next() {}; override fun previous() {}; override fun seek(ms: Long) {}
        override fun shuffle() {}; override fun repeat() {}; override fun add() {}; override fun more() {}
        override fun output() {}
    }

    private fun shot(name: String, sheet: Float, dark: Boolean = true, state: PlayerState = this.state, after: Long = 0L, compact: Float = 0f, narrow: Float = 0f, w: Float = 395f): Pair<Bitmap, Float> {
        val h = PlateauRows.height(sheet, compact = compact, narrow = narrow)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            Box(Modifier.fillMaxSize().background(Color(0xFF202838))) {
                Plateau(state, LBox(8f, 8f, 8f + w, 8f + h), sheet, PlateauRows.Form(), OutputLabel("Galaxy Buds3 Pro", Glyph.EARBUDS), none,
                    { m, sp -> androidx.compose.foundation.text.BasicText("Lyric line here", m, style = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = androidx.compose.ui.unit.TextUnit(sp, androidx.compose.ui.unit.TextUnitType.Sp))) }, dark,
                    compact = compact, narrow = narrow)
            }
        }
        ShadowLooper.idleMainLooper()
        if (after > 0L) ShadowLooper.idleMainLooper(after, java.util.concurrent.TimeUnit.MILLISECONDS)
        val v: View = act.window.decorView
        val d = act.resources.displayMetrics.density
        val bmp = Bitmap.createBitmap(((w + 16) * d).toInt(), ((h + 16) * d).toInt(), Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        val dir = File("build/outputs/ui-screens").apply { mkdirs() }
        File(dir, "n4_plateau_$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp to d
    }

    private fun bright(b: Bitmap, d: Float, part: LBox, dx: Float = 8f, dy: Float = 8f): Int {
        var n = 0
        for (y in ((part.t + dy) * d).toInt() until ((part.b + dy) * d).toInt()) for (x in ((part.l + dx) * d).toInt() until ((part.r + dx) * d).toInt()) {
            if (x !in 0 until b.width || y !in 0 until b.height) continue
            val c = b.getPixel(x, y)
            if ((c shr 16 and 255) > 220 && (c shr 8 and 255) > 220 && (c and 255) > 220) n++
        }
        return n
    }

    // (the old bottom output list is gone: the output popover is the one menu, checked in BehaviourTest M2 and GlassMenuTest)

    /** Pixels in [part] whose colour is far from grey (the rainbow's hues). */
    private fun colourful(b: Bitmap, d: Float, part: LBox): Int {
        var n = 0
        for (y in ((part.t + 8f) * d).toInt() until ((part.b + 8f) * d).toInt()) for (x in ((part.l + 8f) * d).toInt() until ((part.r + 8f) * d).toInt()) {
            if (x !in 0 until b.width || y !in 0 until b.height) continue
            val c = b.getPixel(x, y)
            val r = c shr 16 and 255; val g = c shr 8 and 255; val bl = c and 255
            if (maxOf(r, g, bl) - minOf(r, g, bl) > 70 && maxOf(r, g, bl) > 150) n++
        }
        return n
    }

    /**
     * 2.9.2 (user 12-14 "태블릿 축소 플래토 정보 표시 잘못됨. 제목, 아티스트 보여줘야지 재생 기기는 중복중임"): the small plateau
     * draws the title and the artist, and no output name where b68's label row had it.
     */
    @Test fun theSmallPlateauDrawsTitleAndArtistNotTheOutput() {
        val (b, d) = shot("compact", 0f, compact = 1f)
        val r = PlateauRows.of(395f, 0f, compact = 1f)
        assertTrue("title drawn", bright(b, d, r[Part.TITLE].box) > 40)
        assertTrue("artist drawn", bright(b, d, r[Part.ARTIST].box) > 10 || run {
            // (the artist line is dimmer than white: count light pixels)
            var n = 0
            val a = r[Part.ARTIST].box
            for (y in ((a.t + 8f) * d).toInt() until ((a.b + 8f) * d).toInt()) for (x in ((a.l + 8f) * d).toInt() until ((a.r + 8f) * d).toInt()) {
                if (x !in 0 until b.width || y !in 0 until b.height) continue
                if ((b.getPixel(x, y) shr 8 and 255) > 150) n++
            }
            n > 20
        })
        // (b68's output name stood at the right half of the label row, between the bar and the buttons)
        val bar = r[Part.BAR].box
        val right = LBox(395f / 2f, r[Part.ARTIST].box.t, r[Part.PREV].box.l - 4f, bar.t)
        assertEquals("no output name under the title row's right", 0, bright(b, d, right))
    }

    /**
     * User 12-23 on the Tab S10+'s 1:1:1 "이거 이전곡 다음곡 빼고 플러스 라님? 제목 너무 큼": its card draws ＋ and ⏯, no ⏮ ⏭,
     * a long title ends before ⏯, and the quality that had no room behind the artist's name is there again. (Pictures:
     * n4_plateau_narrow_*, "was" the card as it stood.)
     */
    @Test fun theNarrowCardDrawsPlusAndPlayAlone() {
        val F = com.oneuibook.siren.next.layout.TitleFlow
        // (a third of the tablet's 1244dp less the card's 8dp sides)
        val w = 1244.4f / 3f - 16f
        val long = state.copy(track = state.track!!.copy(title = "아이브 엠파시 그리고 줄보다 훨씬 더 긴 노래 제목", artist = "IVE (아이브)"))
        try {
            F.testMs = 0L
            shot("narrow_was", 0f, state = long, compact = 1f, w = w)
            shot("narrow_short", 0f, compact = 1f, narrow = 1f, w = w)
            val (b, d) = shot("narrow_long", 0f, state = long, compact = 1f, narrow = 1f, w = w)
            val r = PlateauRows.of(w, 0f, compact = 1f, narrow = 1f)
            assertTrue("the title", bright(b, d, r[Part.TITLE].box) > 40)
            assertTrue("⏯", bright(b, d, r[Part.PLAY].box) > 40)
            assertTrue("＋ or its ✓", bright(b, d, r[Part.ACTIONS].box) > 10 || colourful(b, d, r[Part.ACTIONS].box) > 10)
            assertEquals("the title clear of ⏯", 0, bright(b, d, LBox(r[Part.TITLE].box.r + 1f, r[Part.TITLE].box.t, r[Part.PLAY].box.l - 1f, r[Part.TITLE].box.b)))
        } finally { F.testMs = -1L }
    }

    /** P1 (old PlayerBadge, PlayerComposeTest's badge picture): the rainbow setting's hues and a Hi-Res file's warm shine, clock held. */
    @Test fun qualityLineRainbowAndShine() {
        val prefs = org.robolectric.RuntimeEnvironment.getApplication().getSharedPreferences("looks_test", android.content.Context.MODE_PRIVATE)
        val S = com.oneuibook.siren.next.settings.Looks
        QualityLook.testMs = 1_234L
        try {
            val q = PlateauRows.of(395f, 0f)[Part.QUALITY].box
            // (3.6.0 item 9: the rainbow is on by default now; the plain line is asked for)
            S.set(prefs, S.RAINBOW, false)
            val plainShot = shot("quality_plain", 0f)
            S.set(prefs, S.RAINBOW, true)
            val rainbowShot = shot("quality_rainbow", 0f)
            S.set(prefs, S.RAINBOW, false)
            val plain = colourful(plainShot.first, plainShot.second, q)
            val rainbow = colourful(rainbowShot.first, rainbowShot.second, q)
            assertTrue("rainbow letters have hues ($rainbow vs plain $plain)", rainbow > plain + 30)
            // a 24-bit / 96 kHz file on the device: the band of warm light over its letters
            val hi = state.copy(track = Track(TrackId("local:7"), "Hi-Res Song", "Some Artist", durationMs = 214_000),
                fileQuality = com.oneuibook.siren.next.state.Quality("FLAC", 4600, 24, 96f))
            assertTrue(QualityLook.hiRes(hi.fileQuality))
            assertTrue("16 bit / 44.1 kHz does not shine", !QualityLook.hiRes(com.oneuibook.siren.next.state.Quality("FLAC", 900, 16, 44.1f)))
            QualityLook.testMs = 6_000L   // (the band of light over the middle of the line: 1.5 widths moved)
            val (b, d) = shot("quality_hires", 0f, state = hi)
            var warm = 0
            for (y in ((q.t + 8f) * d).toInt() until ((q.b + 8f) * d).toInt()) for (x in ((q.l + 8f) * d).toInt() until ((q.r + 8f) * d).toInt()) {
                if (x !in 0 until b.width || y !in 0 until b.height) continue
                val c = b.getPixel(x, y)
                if ((c shr 16 and 255) > 200 && (c and 255) < (c shr 16 and 255) - 12) warm++
            }
            assertTrue("the shine's warm light on the letters ($warm)", warm > 3)
        } finally { QualityLook.testMs = -1L; S.set(prefs, S.RAINBOW, false) }
    }

    /**
     * User 12-23 "리모컨인건 구분 가능해야해": beside an artist's name too long for its row the quality goes on this phone, but on a
     * remote the name ends early and the remote mark stands after it, whatever the device is called.
     */
    @Test fun aRemotesMarkIsNeverDropped() {
        val prefs = org.robolectric.RuntimeEnvironment.getApplication().getSharedPreferences("looks_test", android.content.Context.MODE_PRIVATE)
        com.oneuibook.siren.next.settings.Looks.set(prefs, com.oneuibook.siren.next.settings.Looks.RAINBOW, false)
        val far = state.copy(track = state.track!!.copy(id = TrackId("ytm:abcdefghijk"), artist = "A very long artist's name with somebody else and one more after that"),
            output = OutputDevice("b", "A long name of a tablet in the living room", OutputDevice.Kind.SIREN), fileQuality = com.oneuibook.siren.next.state.Quality("FLAC", 1411, 24, 44.1f))
        for ((sheet, compact) in listOf(1f to 0f, 0f to 1f)) {
            val (b, d) = shot("remote_mark_${sheet}_$compact", sheet, state = far, compact = compact)
            val row = PlateauRows.of(395f, sheet, compact = compact)[Part.ARTIST].box
            val from = row.r - minOf(PlateauRows.QUALITY_REMOTE, row.w * PlateauRows.QUALITY_REMOTE_SHARE)
            assertEquals("the name ends before the mark", 0, light(b, d, LBox(from - 5f, row.t, from - 1f, row.b)))
            assertTrue("the mark", light(b, d, LBox(from, row.t, from + 18f, row.b)) > 20)
        }
    }

    private fun light(b: Bitmap, d: Float, part: LBox): Int {
        val v = ArrayList<Int>()
        for (y in ((part.t + 8f) * d).toInt() until ((part.b + 8f) * d).toInt()) for (x in ((part.l + 8f) * d).toInt() until ((part.r + 8f) * d).toInt()) v += b.getPixel(x, y) shr 8 and 255
        // (against the ground there, a glow of its own colours)
        val ground = v.sorted()[v.size / 4]
        return v.count { it > ground + 60 }
    }

    /** Pixels of the title's row that differ between two pictures. */
    private fun moved(a: Bitmap, b: Bitmap, d: Float, part: LBox): Int {
        var n = 0
        for (y in ((part.t + 8f) * d).toInt() until ((part.b + 8f) * d).toInt()) for (x in ((part.l + 8f) * d).toInt() until ((part.r + 8f) * d).toInt()) {
            val p = a.getPixel(x, y); val q = b.getPixel(x, y)
            if (kotlin.math.abs((p shr 8 and 255) - (q shr 8 and 255)) > 40) n++
        }
        return n
    }

    /**
     * User 12-13 "제목 길때 스크롤이 없네" ('CRAZY NOISY BIZARRE …' on the 폴드 울트라's split player): a title wider than its
     * row rests at its start, then flows left with its next copy behind it, inside its row; one that fits stays as it was.
     */
    @Test fun aTitleTooLongForItsRowFlows() {
        val F = com.oneuibook.siren.next.layout.TitleFlow
        val title = PlateauRows.of(395f, 0f)[Part.TITLE].box
        val long = state.copy(track = state.track!!.copy(title = "CRAZY NOISY BIZARRE TOWN and the rest of a title far too long for one row"))
        val head = LBox(title.l, title.t, title.l + 16f, title.b)
        val foot = LBox(title.r - 3f, title.t, title.r, title.b)
        try {
            F.testMs = 0L
            val (rest, d) = shot("title_flow_rest", 0f, state = long)
            assertTrue("at rest the title starts at the row's start, whole", bright(rest, d, head) > 20)
            assertEquals("and fades out at the row's end, no letter cut there", 0, bright(rest, d, foot))
            F.testMs = F.HOLD_MS / 2
            val held = shot("title_flow_held", 0f, state = long).first
            assertEquals("it rests for HOLD_MS", 0, moved(rest, held, d, title))
            F.testMs = F.HOLD_MS + 1500L                                   // 48 dp on
            val (flow, _) = shot("title_flow_moving", 0f, state = long)
            assertTrue("then it moves (${moved(rest, flow, d, title)})", moved(rest, flow, d, title) > 400)
            assertEquals("its start fades where it leaves the row", 0, bright(flow, d, LBox(title.l, title.t, title.l + 3f, title.b)))
            assertEquals("nothing of it left of its row", 0, bright(flow, d, LBox(0f, title.t, title.l - 1f, title.b), dx = 8f))
            assertEquals("nothing of it right of its row but ＋ as it was",
                bright(rest, d, LBox(title.r + 1f, title.t, 395f, title.b)), bright(flow, d, LBox(title.r + 1f, title.t, 395f, title.b)))
            // on the phone's own clock: the screen settles (no frames asked for ever) with the title at rest again
            F.testMs = -1L
            val settled = shot("title_flow_settled", 0f, state = long, after = F.HOLD_MS + 500L).first
            assertEquals("after its pass the title rests at its start", 0, moved(rest, settled, d, title))
            // a title that fits: the same picture whatever the time
            F.testMs = 0L
            val a = shot("title_fits_0", 0f).first
            F.testMs = F.HOLD_MS + 1500L
            val b = shot("title_fits_later", 0f).first
            assertEquals("a title that fits never moves", 0, moved(a, b, d, title))
        } finally { F.testMs = -1L }
    }

    @Test fun aTitlesFlowRestsThenMovesToItsNextCopy() {
        val F = com.oneuibook.siren.next.layout.TitleFlow
        assertTrue(F.flows(300f, 200f)); assertTrue(!F.flows(200f, 200f)); assertTrue(!F.flows(200.4f, 200f))
        assertEquals("a title that fits", 0f, F.shift(9_000L, 180f, 200f), 0f)
        assertEquals(0f, F.shift(0L, 300f, 200f), 0f)
        assertEquals("resting", 0f, F.shift(F.HOLD_MS, 300f, 200f), 0f)
        assertEquals("a second on", F.SPEED, F.shift(F.HOLD_MS + 1000L, 300f, 200f), 0.01f)
        val pass = F.passMs(300f)
        assertEquals(F.HOLD_MS + ((300f + F.GAP) / F.SPEED * 1000f).toLong(), pass)
        assertEquals("at the pass's end the next copy stands at the start", 300f + F.GAP, F.shift(pass - 1L, 300f, 200f), 0.1f)
        assertEquals("which is the title at rest again", 0f, F.shift(pass, 300f, 200f), 0f)
        assertEquals("and the same one pass later", F.shift(F.HOLD_MS + 700L, 300f, 200f), F.shift(pass + F.HOLD_MS + 700L, 300f, 200f), 0.01f)
        var last = 0f
        for (ms in 0L until pass step 16L) { val x = F.shift(ms, 300f, 200f); assertTrue("no jump at $ms", x - last in 0f..0.6f); last = x }
    }

    @Test fun mixAndShiftAreTheOldOnes() {
        assertEquals(0xFF7F7F7F.toInt(), QualityLook.mix(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0.5f))
        assertEquals(0f, QualityLook.shift(0L, 100f, 120f, 0.35), 0.001f)
        assertEquals(35f, QualityLook.shift(1000L, 100f, 120f, 0.35), 0.001f)
        assertEquals("wraps at the period", 55f, QualityLook.shift(5000L, 100f, 120f, 0.35), 0.001f)
        assertEquals(9, QualityLook.rainbow(0xD9FFFFFF.toInt(), 0f).size)
    }

    @Test fun lightTheme() {
        val (b, d) = shot("full_light", 0f, dark = false)
        val rows = PlateauRows.of(395f, 0f)
        // ink on a light face: the play button's middle is dark, its surroundings light
        val p = rows[Part.PLAY].box
        val c = b.getPixel(((p.cx + 8f - 3f) * d).toInt(), ((p.cy + 8f) * d).toInt())
        assertTrue("ink", (c shr 16 and 255) < 80)
    }

    @Test fun formsDrawTheirParts() {
        // (b67: the lyrics page's compact form is gone; the full card and the raised block)
        for ((name, sheet) in listOf("full" to 0f, "raised" to 1f)) {
            val (b, d) = shot(name, sheet)
            val rows = PlateauRows.of(395f, sheet)
            // the play glyph is white where the play button is
            assertTrue("$name play", bright(b, d, rows[Part.PLAY].box) > 20)
            if (rows[Part.TITLE].alpha > 0.9f) assertTrue("$name title", bright(b, d, rows[Part.TITLE].box) > 20)
            // the face is not the backdrop: the glow tints it
            val mid = b.getPixel(b.width / 2, (b.height * 0.5f).toInt())
            assertTrue("$name face", mid != 0xFF202838.toInt())
        }
    }
}
