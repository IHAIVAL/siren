package com.oneuibook.siren.next.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import com.oneuibook.siren.next.layout.Box as LBox
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.browse.AlbumWash
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.layout.ClipPlace
import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.Layout
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.Palette
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Progress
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
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * docs/CIDER_MOTION_PLAN.md 4 and 4-1 (user's card 12-23 "Cider처럼, Siren 줄 그대로"): the queue's sheet is one opaque
 * calm colour the rows are readable on, the cover stays as it is above it, and what stands on the cover is readable.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SheetLookTest {
    @Before fun pace() { Frames.pace(); Frames.fresh() }

    private fun contrast(a: Double, b: Double) = (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
    private fun over(top: Int, k: Float, under: Int): Int {
        fun ch(s: Int) = ((top shr s and 255) * k + (under shr s and 255) * (1f - k)).toInt()
        return (255 shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    @Test fun theRowsAreReadableOnEveryCoversFace() {
        for (r in 0..255 step 51) for (g in 0..255 step 51) for (b in 0..255 step 51) {
            val c = (255 shl 24) or (r shl 16) or (g shl 8) or b
            val face = SheetLook.face(Palette(c, listOf(c)))
            assertEquals("opaque", 255, face ushr 24)
            assertTrue("60 % white on ${Integer.toHexString(face)}", contrast(AlbumWash.lum(over(-1, 0.6f, face)), AlbumWash.lum(face)) >= 4.5)
        }
    }

    @Test fun theShadeIsAsStrongAsTheCoverIsLight() {
        val face = SheetLook.face(Palette.DEFAULT)
        assertEquals("none on a dark cover", 0f, SheetLook.shade(0.02f, false, face), 0f)
        for (grey in 90..255 step 15) {
            val c = (255 shl 24) or (grey shl 16) or (grey shl 8) or grey
            val k = SheetLook.shade(AlbumWash.lum(c).toFloat(), false, face)
            assertTrue("white on grey $grey under $k", contrast(1.0, AlbumWash.lum(over(face, k, c))) >= 6.5)
        }
        assertEquals("not known: as over white", SheetLook.shade(1f, false, face), SheetLook.shade(null, false, face), 1e-4f)
        assertTrue("never none over a clip", SheetLook.shade(0.02f, true, face) >= 0.5f)
    }

    /** The shade is whole at the lyric line's foot, and well on its way behind the middle of its first row, one row or four, right under the status bar too. */
    @Test fun theShadeReachesUpBehindTheLyricLine() {
        for (head in listOf(186f, 240f, 307f)) {
            val foot = head - Layout.FLOAT - com.oneuibook.siren.next.layout.PlateauRows.MINI_H + com.oneuibook.siren.next.layout.PlateauRows.MINI_LYRIC
            for (tall in listOf(0f, 34f, 56f, 90f, 134f)) {
                val (from, whole, end) = SheetLook.shadeAt(head, 30f, tall)
                assertTrue("$head $tall whole by the line's foot", whole < foot)
                assertTrue("$head $tall comes in from $from to $whole", whole - from >= 30f)
                assertTrue("behind the sheet's corners", end >= head + SheetLook.R)
                // (a line taller than its room is drawn smaller, or without its translation: LineRise)
                if (tall < 34f || foot - tall < 34f) continue
                val t = ((foot - tall + 17f - from) / (whole - from)).coerceIn(0f, 1f)
                assertTrue("$head $tall behind the first row: $t", t * t * (3f - 2f * t) >= 0.35f)
            }
        }
    }

    /**
     * User 12-23 20:47 KST "앨범만 보여야지" and 2027-01-02 "위부터 보이니까 어색해서", for a clip: it goes up with the sheet until its
     * middle is in the room over the title, its size kept; one too low for that until its own top is the pane's.
     */
    @Test fun aClipsMiddleComesOverTheSheet() {
        val mini = LBox(8f, 155f, 383f, 299f)
        val seen = (mini.t + com.oneuibook.siren.next.layout.PlateauRows.MINI_FACE) / 2f
        val low = com.oneuibook.siren.next.layout.CanvasFit.Placed(LBox(0f, 60f, 391f, 560f), LBox(0f, 40f, 391f, 580f))
        for (k in listOf(0f, 0.25f, 1f)) low.raised(k, mini).let { r ->
            assertEquals(low.pic.cy + (seen - low.pic.cy) * k, r.pic.cy, 1e-3f); assertEquals(low.pic.h, r.pic.h, 1e-3f)
            assertEquals("the file round it", low.pic.t - low.file.t, r.pic.t - r.file.t, 1e-3f)
            assertEquals("its soft edges", listOf(low.soft, low.foot, low.top), listOf(r.soft, r.foot, r.top))
        }
        val full = com.oneuibook.siren.next.layout.CanvasFit.Placed(LBox(0f, 0f, 391f, 695f), LBox(0f, 0f, 391f, 695f))
        assertEquals("one that fills from the top too", seen, full.raised(1f, mini).pic.cy, 1e-3f)
        assertEquals("and there it stays", full.raised(1f, mini), full.raised(1f, mini).raised(1f, mini))
        val small = com.oneuibook.siren.next.layout.CanvasFit.Placed(LBox(0f, 60f, 391f, 280f), LBox(0f, 60f, 391f, 280f))
        assertEquals("nothing but the picture over it", 0f, small.raised(1f, mini).pic.t, 1e-3f)
    }

    /** The clip's resting place is worked out as if the sheet were down, however far it is up. */
    @Test fun aClipDoesNotMoveUnderTheSheet() {
        for (win in listOf(WindowSpec(391f, 960f, Insets(top = 30f, bottom = 16f)), WindowSpec(475f, 751f, Insets(top = 30f, bottom = 16f)), WindowSpec(750f, 872f, Insets(top = 30f, bottom = 16f)))) {
            fun rests(sheet: Float): List<ClipPlace.Rest> {
                val p = Progress(open = 1f, sheet = sheet)
                return ClipPlace.restsOf(p, Layout.compute(win, p), WindowKind.of(win).split) { Layout.compute(win, it) }
            }
            val still = rests(0f).single()
            for (k in listOf(0.1f, 0.5f, 1f)) for (r in rests(k)) {
                assertEquals("$win at $k", still.plateau, r.plateau)
                assertEquals("$win at $k", still.lines, r.lines)
                assertEquals("$win at $k", still.col, r.col)
            }
        }
    }

    /** The real player over a white cover, at rest and with the sheet up (was: theCoverStaysOverTheSheet, the picture in its place). */
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-mdpi") @Test fun theCoverAloneStandsOverTheSheet() {
        val app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true }
        val pic = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFF4F0E8.toInt()) }
        val png = ByteArrayOutputStream().also { pic.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        Images.fetch = { png }
        Looks.setCanvas(app.getSharedPreferences("siren", Context.MODE_PRIVATE), CanvasStore.Mode.OFF)
        app.art = TrackArtStore(File(app.cacheDir, "sl").apply { deleteRecursively(); mkdirs() }, Executors.newSingleThreadExecutor()) { png }
        app.store.update { it.copy(track = Track(TrackId("spotify:sl"), "곡", "가수", "앨범", 220_000, artUrl = "https://example.invalid/sl.png"), playback = Playback(playing = false, durationMs = 220_000)) }
        // (no lyrics: with a line over the block the shade reaches up behind it too, SheetLook.shadeAt)
        app.lyrics = com.oneuibook.siren.next.lyrics.LyricsStore(File(app.cacheDir, "sl-lyrics").apply { deleteRecursively(); mkdirs() }, Executors.newSingleThreadExecutor(), { _, _ -> null })
        app.art.follow(app.store.value)
        app.lyrics.follow(app.store.value)
        val until = System.currentTimeMillis() + 10_000
        while ((app.art.ready.value.isEmpty() || app.lyrics.lyrics.value.values.none { it == com.oneuibook.siren.next.lyrics.LyricsFor.None }) && System.currentTimeMillis() < until) Thread.sleep(20)
        app.art.ready.value.values.first().let { a -> app.store.update { it.copy(palette = a.palette) } }
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        lateinit var motion: PlayerMotion
        val win = WindowSpec(391f, 960f, Insets(top = 30f, bottom = 16f), density = 1f)
        act.setContent {
            val scope = rememberCoroutineScope()
            motion = remember { PlayerMotion(scope, open = true) }
            PlayerScreen(app, win, motion, object : PlayerHost { override fun output() {} }, NoActions) { m, _ -> Box(m) }
        }
        fun shot(): Bitmap {
            Frames.run(1500); Frames.work(12)
            return Bitmap.createBitmap(391, 960, Bitmap.Config.ARGB_8888).also { act.window.decorView.draw(Canvas(it)) }
        }
        shot()
        val rest = shot()
        motion.info = false; motion.toggleSheet()
        shot()
        val up = shot()
        val lay = Layout.compute(win, Progress(open = 1f, sheet = 1f))
        fun near(a: Int, b: Int, by: Int = 4) = listOf(16, 8, 0).all { abs((a shr it and 255) - (b shr it and 255)) <= by }
        // over the shade the cover is as it was, gone up with its mirror: the cover itself from the window's top on, no mirror
        // over it (user 12-23 20:47 KST "이거 올렸을때 미러도 같이 밀려서 앨범만 보여야지")
        val by = lay.coverLift.toInt()
        assertTrue("the mirror's band at rest: $by", by >= 40)
        for (y in listOf(1, 10, 25, 35)) for (x in listOf(2, 40, 200, 300)) {
            assertTrue("cover at $x,$y: %08x %08x".format(rest.getPixel(x, y + by + 1), up.getPixel(x, y)), near(rest.getPixel(x, y + by + 1), up.getPixel(x, y)))
            assertTrue("the cover's own colour at $x,$y: %08x".format(up.getPixel(x, y)), near(up.getPixel(x, y), 0xFFF4F0E8.toInt()))
        }
        assertTrue("at rest the mirror was there", !near(rest.getPixel(40, 3), 0xFFF4F0E8.toInt()))
        // the sheet is its own colour, opaque, from its head to its foot
        val face = SheetLook.face(app.store.value.palette)
        for (y in listOf(lay.strip.t.toInt() + 30, 700, 955)) assertTrue("the face at $y: %08x, not %08x".format(up.getPixel(3, y), face), near(up.getPixel(3, y), face))
        // behind the title and the bar white is readable
        for (y in listOf(lay.mini.t.toInt() + 40, lay.mini.t.toInt() + 118, lay.mini.b.toInt() - 2)) assertTrue("behind the block at $y: %08x".format(up.getPixel(3, y)), contrast(1.0, AlbumWash.lum(up.getPixel(3, y))) >= 6.0)
    }
}
