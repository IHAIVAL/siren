package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.oneuibook.siren.next.ci.FrameStats
import com.oneuibook.siren.next.ci.LyricsProbe
import com.oneuibook.siren.next.spotify.SpotifyOpen
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 3.15.0 (number 3 of the ideas of 12-23): what a frame record is taken without, and that the record says so. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class WithoutTest {
    @Before @After fun clean() { LyricsProbe.withAll(); LyricsProbe.reset(); FrameStats.page(null); FrameStats.report(true) }

    /** One record holds the same movement with and without, each on its own line, and what is out now. */
    @Test fun theRecordKeepsThemApart() {
        FrameStats.moveEnded(FrameStats.moveBegan("lyrics open"))
        LyricsProbe.without(Without.MIRROR, true)
        FrameStats.moveEnded(FrameStats.moveBegan("lyrics open"))
        LyricsProbe.without(Without.BLUR, true)
        FrameStats.moveTouched("player by finger"); FrameStats.moveTouched("player by finger")
        FrameStats.page("lyrics page")
        assertEquals("lyrics page, without mirror, blur", FrameStats.pageName())
        val r = FrameStats.report(true)
        for (w in listOf("  lyrics open x1: ", "  lyrics open, without mirror x1: ", "  player by finger, without mirror, blur x1: ", "\nleft out now: mirror, blur\n"))
            assertTrue("$w in $r", r.contains(w))
        // (the record is shared: everything is back, and the next one starts so)
        LyricsProbe.withAll()
        assertEquals("", Without.names())
        assertEquals("lyrics page", FrameStats.pageName())
        assertTrue(FrameStats.report(true).contains("left out now: nothing"))
    }

    /** Without the mirror the stage is as it is with none; with it again, as before. */
    @Test fun theMirrorGoesAndComesBack() {
        val cover = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(240, 200, 40)) }
        val sheet = MirrorCanvas.build(cover)
        Stage.inline = true; MusicBackgroundEffect.inline = true
        try {
            fun shot(mirrorK: Float): IntArray {
                val out = Bitmap.createBitmap(120, 240, Bitmap.Config.ARGB_8888)
                Stage { }.draw(Canvas(out), cover, sheet, RectF(0f, 0f, 120f, 240f), RectF(0f, 20f, 120f, 140f), 1f, 0f, phone = true, mirrorK = mirrorK)
                return IntArray(120 * 240).also { out.getPixels(it, 0, 120, 0, 0, 120, 240) }
            }
            val with = shot(1f); val none = shot(0f)
            assertFalse("the mirror shows", with.contentEquals(none))
            LyricsProbe.without(Without.MIRROR, true)
            assertArrayEquals(none, shot(1f))
            LyricsProbe.without(Without.MIRROR, false)
            assertArrayEquals(with, shot(1f))
        } finally { Stage.inline = false; MusicBackgroundEffect.inline = false }
    }

    /** The lyrics' own blur by its own switch, and no question goes to the hidden page, nor is it started, while it is out. */
    @Test fun theLyricsAndTheHiddenPage() {
        LyricsProbe.without(Without.LYRIC_BLUR, true)
        assertFalse(LyricsHooks.blurs)
        val p = org.robolectric.RuntimeEnvironment.getApplication().getSharedPreferences("without", 0)
        SpotifyOpen.init(org.robolectric.RuntimeEnvironment.getApplication(), p, false)
        assertTrue(SpotifyOpen.enabled())
        LyricsProbe.without(Without.WEB_PAGE, true)
        assertFalse(SpotifyOpen.enabled() || SpotifyOpen.usable())
        LyricsProbe.withAll()
        assertTrue(SpotifyOpen.enabled() && LyricsHooks.blurs)
        assertTrue("the setting is not touched", p.all.isEmpty())
    }
}
