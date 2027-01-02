package com.oneuibook.siren.next.look

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.Layout
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.settings.LookKeys
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.settings.LyricsPrefs
import com.oneuibook.siren.next.settings.SettingsBackup
import com.oneuibook.siren.next.state.Progress
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** What the player's cover stands as (user's card 12-26 14:24 KST): the full cover, a record, a framed print. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CoverLookTest {
    @Before fun atOnce() { Stage.inline = true; MusicBackgroundEffect.inline = true; RecordDisc.inline = true }
    @After fun back() { Stage.inline = false; MusicBackgroundEffect.inline = false; RecordDisc.inline = false; Looks.load(prefs("look_none")) }

    private fun prefs(n: String) = RuntimeEnvironment.getApplication().getSharedPreferences(n, Context.MODE_PRIVATE).also { it.edit().clear().commit() }

    // ---- the settings ----

    @Test fun theFullCoverUnlessAnotherIsPicked() {
        val p = prefs("look_1")
        Looks.load(p)
        assertEquals(CoverLook.FULL to true, Looks.coverLook to Looks.coverSpin)
        p.edit().putString(Looks.COVER_LOOK, "cassette").commit()
        Looks.load(p)
        assertEquals("one not known", CoverLook.FULL, Looks.coverLook)
        for (l in CoverLook.entries) {
            Looks.setCoverLook(p, l)
            assertEquals(l, Looks.coverLook)
            assertEquals(l.key, p.getString("cover_look", null))
            Looks.load(prefs("look_none")); Looks.load(p)
            assertEquals("kept", l, Looks.coverLook)
        }
        Looks.set(p, Looks.COVER_SPIN, false)
        assertFalse(Looks.coverSpin || p.getBoolean("cover_spin", true))
        assertEquals(LookKeys.Kind.WORDS to LookKeys.Kind.SWITCH, LookKeys.ALL[Looks.COVER_LOOK] to LookKeys.ALL[Looks.COVER_SPIN])
    }

    @Test fun aBackupHasBoth() {
        val a = prefs("look_2")
        Looks.setCoverLook(a, CoverLook.LP); Looks.set(a, Looks.COVER_SPIN, false)
        val out = ByteArrayOutputStream()
        SettingsBackup(a, null).writeTo(out, withLyrics = false)
        val b = prefs("look_3")
        SettingsBackup(b, null).readFrom(ByteArrayInputStream(out.toByteArray()))
        Looks.load(b)
        assertEquals(CoverLook.LP to false, Looks.coverLook to Looks.coverSpin)
    }

    // ---- how much of it there is ----

    @Test fun onlyWhereTheCoverStandsWithItsMirror() {
        for (l in listOf(CoverLook.LP, CoverLook.FRAME)) {
            assertEquals("at rest", 1f, CoverLook.much(l, 1f, 1f, 0f, 0f), 0f)
            assertEquals("the bottom bar's cover", 0f, CoverLook.much(l, 1f, 0f, 0f, 0f), 0f)
            assertEquals("the lyrics page's", 0f, CoverLook.much(l, 0f, 1f, 0f, 0f), 0f)
            assertEquals("a moving cover in its place", 0f, CoverLook.much(l, 1f, 1f, 1f, 0f), 0f)
        }
        assertEquals(0f, CoverLook.much(CoverLook.FULL, 1f, 1f, 0f, 0f), 0f)
        // (white letters over the cover: on a record's black, never on paper)
        assertEquals("the title up over it", listOf(1f, 0f), listOf(CoverLook.LP, CoverLook.FRAME).map { CoverLook.much(it, 1f, 1f, 0f, 1f) })
        val way = List(101) { CoverLook.much(CoverLook.LP, 1f, it / 100f, 0f, 0f) }
        assertTrue("it comes and does not go back: $way", way.zipWithNext().all { (a, b) -> b >= a && b - a < 0.06f })
        assertEquals("there by a third of the way up", 1f, way[35], 1e-4f)
    }

    // ---- the pictures ----

    /** Four fields and a bright middle. */
    private val cover = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888).apply {
        for (y in 0 until 240) for (x in 0 until 240) setPixel(x, y, if (hypot(x - 119.5f, y - 119.5f) < 60f) MIDDLE else FIELDS[(if (x < 120) 0 else 1) + (if (y < 120) 0 else 2)])
    }
    private val sheet = MirrorCanvas.build(cover)
    private val pane = RectF(0f, 0f, 400f, 800f)
    private val place = RectF(0f, 0f, 400f, 440f)

    private fun shot(look: CoverLook, k: Float = 1f, dark: Boolean = true, turn: Float = 0f, coverK: Float = 1f, mirrorK: Float = 1f, set: Boolean = true): Bitmap {
        val out = Bitmap.createBitmap(400, 800, Bitmap.Config.ARGB_8888)
        val stage = Stage { }
        if (set) stage.look(look, k, turn)
        stage.draw(Canvas(out), cover, sheet, pane, place, 1f, INSET, phone = true, mirrorK = mirrorK, dark = dark, coverK = coverK)
        return out
    }
    private fun Bitmap.all() = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
    private fun apart(a: Int, b: Int) = maxOf(abs(Color.red(a) - Color.red(b)), abs(Color.green(a) - Color.green(b)), abs(Color.blue(a) - Color.blue(b)))
    private fun like(what: String, want: Int, got: Int, by: Int = 10) = assertTrue("$what: want ${Integer.toHexString(want)}, got ${Integer.toHexString(got)}", apart(want, got) <= by)

    @Test fun theFullCoverIsDrawnAsItWas() {
        for (dark in listOf(true, false)) {
            val was = shot(CoverLook.FULL, dark = dark, set = false).all()
            assertArrayEquals(was, shot(CoverLook.FULL, dark = dark).all())
            for (l in CoverLook.entries) assertArrayEquals("nothing of $l", was, shot(l, k = 0f, dark = dark).all())
        }
    }

    /** A record's middle and radius in [place]. */
    private val cx = 200f; private val cy = (INSET + 440f) / 2f; private val r = CoverForm.disc(400f, 440f - INSET) / 2f

    @Test fun aRecordOnTheAlbumsBackground() {
        for (dark in listOf(true, false)) {
            val bare = shot(CoverLook.FULL, dark = dark, coverK = 0f, mirrorK = 0f)
            val b = shot(CoverLook.LP, dark = dark)
            // (no cover in the corners of its place, no mirror under it)
            for ((x, y) in listOf(2 to 2, 397 to 2, 200 to 640, 30 to 700, 380 to 560)) like("$x, $y, dark $dark", bare.getPixel(x, y), b.getPixel(x, y), 3)
            for (i in 0 until 24) {
                val a = Math.toRadians(i * 15.0)
                fun at(k: Float) = b.getPixel((cx + r * k * cos(a)).toInt(), (cy + r * k * sin(a)).toInt())
                assertTrue("black at ${i * 15}°: ${Integer.toHexString(at(0.62f))}", Color.red(at(0.62f)) < 90 && apart(Color.rgb(Color.red(at(0.62f)), Color.red(at(0.62f)), Color.red(at(0.62f))), at(0.62f)) < 8)
                like("the cover's middle at ${i * 15}°", MIDDLE, at(CoverForm.LABEL * 0.3f))
            }
            val hole = b.getPixel(cx.toInt(), cy.toInt())
            assertTrue("the hole: ${Integer.toHexString(hole)}", Color.red(hole) < 60)
        }
    }

    @Test fun theLabelTurnsAndTheRecordDoesNot() {
        val still = shot(CoverLook.LP); val turned = shot(CoverLook.LP, turn = 90f); val bare = shot(CoverLook.LP, turn = Float.NaN)
        val d = (r * CoverForm.LABEL * 0.6f).toInt()
        // (clockwise: what was at the upper left is at the upper right)
        like("a quarter on", still.getPixel(cx.toInt() - d, cy.toInt() - d), turned.getPixel(cx.toInt() + d, cy.toInt() - d))
        assertTrue(apart(still.getPixel(cx.toInt() + d, cy.toInt() - d), turned.getPixel(cx.toInt() + d, cy.toInt() - d)) > 40)
        for (y in 0 until 800 step 3) for (x in 0 until 400 step 3) if (hypot(x - cx, y - cy) > r * CoverForm.LABEL + 2f)
            assertTrue("$x, $y", still.getPixel(x, y) == turned.getPixel(x, y) && still.getPixel(x, y) == bare.getPixel(x, y))
        assertTrue("without its label it is black there", Color.red(bare.getPixel(cx.toInt() - d, cy.toInt() - d)) < 40)
    }

    @Test fun aFramedPrintShowsTheWholeCover() {
        val w = CoverForm.paper(400f, 440f - INSET); val h = w * CoverForm.PAPER_TALL
        val l = cx - w / 2f; val t = cy - h / 2f; val i = w * CoverForm.PRINT_IN; val side = w * CoverForm.PRINT
        for (dark in listOf(true, false)) {
            val bare = shot(CoverLook.FULL, dark = dark, coverK = 0f, mirrorK = 0f)
            val b = shot(CoverLook.FRAME, dark = dark)
            for ((x, y) in listOf(l + i / 2f to cy, l + w - i / 2f to cy, cx to t + i / 2f, cx to t + h - i, l + i to t + h - i)) like("paper at $x, $y", PAPER, b.getPixel(x.toInt(), y.toInt()), 1)
            val near = 4f
            for ((n, x, y) in listOf(Triple(0, l + i + near, t + i + near), Triple(1, l + i + side - near, t + i + near), Triple(2, l + i + near, t + i + side - near), Triple(3, l + i + side - near, t + i + side - near)))
                like("corner $n of the cover", FIELDS[n], b.getPixel(x.toInt(), y.toInt()), 6)
            like("its middle", MIDDLE, b.getPixel(cx.toInt(), (t + i + side / 2f).toInt()), 4)
            for ((x, y) in listOf(2 to 2, 397 to 2, 200 to 640, 30 to 700)) like("$x, $y, dark $dark", bare.getPixel(x, y), b.getPixel(x, y), 3)
        }
    }

    /** The lyrics' line lies over the cover's foot in the wider windows: white letters on white paper (seen 12-26 on the tablet). */
    @Test fun itStandsOverTheLyricsLine() {
        val bars = Insets(top = 24f, bottom = 24f)
        val over = listOf(WindowSpec(1280f, 800f, bars), WindowSpec(823f, 707f, bars), WindowSpec(475f, 751f, bars), WindowSpec(704f, 933f, bars), WindowSpec(933f, 704f, bars))
        val clear = listOf(WindowSpec(411f, 891f, bars), WindowSpec(891f, 411f, bars), WindowSpec(369f, 905f, bars), WindowSpec(876f, 1400f, bars))
        for (w in over + clear) {
            val l = Layout.compute(w, Progress(open = 1f))
            val foot = CoverForm.foot(l.cover.t, l.cover.b, l.coverFoot)
            // (the tablet's player beside the pages, 12-27: in that form too, its large letters go three rows up from the place's foot, below)
            if (w in over) assertTrue("${w.w}x${w.h}: ${l.preview}, $foot", foot <= l.preview.t + 0.05f && (w == over[0] || foot > l.preview.t - 40f)) else assertEquals("${w.w}x${w.h}", l.cover.b, foot, 0.05f)
            // (the list coming up moves the cover as it stands, and draws nothing again)
            for (s in 0..10) assertEquals(l.coverFoot, Layout.compute(w, Progress(open = 1f, sheet = s / 10f)).coverFoot, 0f)
        }
        // (the form of a tablet's half and two thirds, and of a nearly square window (12-27, the tablet at 1:1): its place for the line is
        // only two small rows high and the line goes up past it. So by the letters: two rows and a translation, from the foot to
        // the top of the first row's capitals)
        val row = 1.17f * LyricsPrefs.MAIN_PREVIEW_SP
        val letters = 2f * row + 8f + row * 17f / 26f - 0.21f * LyricsPrefs.MAIN_PREVIEW_SP
        val tablet = WindowSpec(1400f, 876f, bars)
        val form = listOf(0.5f, 0.6f, 2f / 3f).map { "a tablet's $it" to Layout.compute(tablet, Progress(open = 1f), it, wide = 1f) } +
            listOf(WindowSpec(800f, 800f, bars), WindowSpec(720f, 840f, bars), WindowSpec(900f, 1000f, bars)).map { "${it.w}x${it.h}" to Layout.compute(it, Progress(open = 1f, expand = 1f)) }
        for ((name, l) in form) {
            assertEquals("$name is in that form", 22f * 1.3f * 2f, l.preview.h, 0.05f)
            val top = CoverForm.top(l.cover.t, bars.top); val foot = CoverForm.foot(l.cover.t, l.cover.b, l.coverFoot)
            for ((look, tall) in listOf(CoverLook.LP to CoverForm.disc(l.cover.w, foot - top), CoverLook.FRAME to CoverForm.paper(l.cover.w, foot - top) * CoverForm.PAPER_TALL)) {
                val end = (top + foot + tall) / 2f
                assertTrue("$name, $look down to $end, the letters from ${l.preview.b - letters}", end <= l.preview.b - letters && end > l.preview.b - letters - 60f)
            }
        }
        // (beside a tablet's pages: a line of three rows of its large letters)
        Layout.compute(over[0], Progress(open = 1f)).let { l -> assertEquals(l.preview.b - 4.1f * 32f, CoverForm.foot(l.cover.t, l.cover.b, l.coverFoot), 0.05f) }
        // (the tablet's handle: no step on its way)
        val drag = List(61) { Layout.compute(over[0], Progress(open = 1f), 0.33f + it * 0.002f) }.map { it.cover.b - it.coverFoot * it.cover.h }
        for ((a, b) in drag.zipWithNext()) assertTrue("$drag", abs(a - b) < 6f)
        // (beside the lyrics the cover has no line over it)
        assertEquals(0f, Layout.compute(WindowSpec(823f, 707f, bars), Progress(open = 1f, expand = 1f, lyrics = 1f)).coverFoot, 0f)
        for (l in listOf(CoverLook.LP, CoverLook.FRAME)) {
            val out = Bitmap.createBitmap(400, 800, Bitmap.Config.ARGB_8888); val bare = shot(CoverLook.FULL, coverK = 0f, mirrorK = 0f)
            Stage { }.apply { look(l, 1f, foot = 0.25f) }.draw(Canvas(out), cover, sheet, pane, place, 1f, INSET, phone = true)
            // (its soft shadow alone goes further down)
            for (x in listOf(100, 200, 300)) assertTrue("$l at $x", Color.red(out.getPixel(x, 332)) <= Color.red(bare.getPixel(x, 332)) + 3)
            like("$l has its middle over it", MIDDLE, out.getPixel(200, 150), 8)
        }
    }

    @Test fun aPlaceWithRoomAtItsSidesIsFilledToItsHeight() {
        fun wide(l: CoverLook, wide: Float): Int {
            val out = Bitmap.createBitmap(400, 800, Bitmap.Config.ARGB_8888)
            Stage { }.apply { look(l, 1f, wide = wide) }.drawAlone(Canvas(out), cover, RectF(50f, 50f, 350f, 350f), 1f, 0f, 1f)
            return (0 until 400).count { Color.alpha(out.getPixel(it, 200)) > 250 }
        }
        assertEquals(CoverForm.disc(300f, 300f), wide(CoverLook.LP, 1f).toFloat(), 4f)
        assertEquals(300f * 0.94f, wide(CoverLook.LP, 1.2f).toFloat(), 4f)
        assertEquals(300f * 0.92f / 1.17f, wide(CoverLook.FRAME, 1.2f).toFloat(), 4f)
    }

    @Test fun oneBecomesTheOtherWithoutAStep() {
        for (l in listOf(CoverLook.LP, CoverLook.FRAME)) {
            val way = List(26) { shot(l, k = it / 25f) }
            val seen = listOf(6 to 6, 200 to 60, 60 to 240, 200 to 240, 330 to 330, 200 to 600, 20 to 500)
            for ((a, b) in way.zipWithNext()) for ((x, y) in seen) assertTrue("$l at $x, $y", apart(a.getPixel(x, y), b.getPixel(x, y)) < 30)
        }
    }

    @Test fun aRecordIsMadeOnceForItsSize() {
        val was = RecordDisc.count
        val stage = Stage { }
        val out = Bitmap.createBitmap(400, 800, Bitmap.Config.ARGB_8888)
        repeat(5) { stage.look(CoverLook.LP, 1f, it * 20f); stage.draw(Canvas(out), cover, sheet, pane, RectF(0f, 0f, 404f, 460f), 1f, INSET, phone = true) }
        // (on its way it is the one there is, larger or smaller)
        for (i in 0..20) { stage.look(CoverLook.LP, i / 20f); stage.draw(Canvas(out), cover, sheet, pane, RectF(0f, 0f, 200f + i * 10f, 220f + i * 10f), 1f, INSET, phone = true, pourMoves = true) }
        assertEquals(1, RecordDisc.count - was)
    }

    private companion object {
        const val INSET = 24f
        val MIDDLE = Color.rgb(250, 210, 60)
        val FIELDS = listOf(Color.rgb(200, 40, 40), Color.rgb(40, 160, 60), Color.rgb(40, 60, 200), Color.rgb(200, 60, 190))
        val PAPER = Color.rgb(0xF8, 0xF6, 0xF1)
    }
}
