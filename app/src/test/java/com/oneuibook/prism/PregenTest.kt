package com.oneuibook.prism

import android.graphics.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Liked songs made ready ahead (user 2026-12-02): the player's sizes, the per-song state, mirrors made into their own folder. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PregenTest {
    private val app get() = RuntimeEnvironment.getApplication()

    @Test fun aSizeCountsOnceTwoCoversUsedIt() {
        Img.appContext = app
        Pregen.clearShapes(app)
        Pregen.noteFill(128, 96, 1)
        Pregen.noteFill(128, 96, 1)
        assertTrue("one cover is not enough", Pregen.shapesOf(app, 'f', 3).isEmpty())
        Pregen.noteFill(128, 96, 2)
        val s = Pregen.shapesOf(app, 'f', 3)
        assertEquals(1, s.size)
        assertEquals(128, s[0][0]); assertEquals(96, s[0][1])
        // (mirror sizes are their own kind)
        assertTrue(Pregen.shapesOf(app, 'm', 4).isEmpty())
        Pregen.noteMirror(400.4f, 400f, 300f, false, 40f, 1)
        Pregen.noteMirror(400.2f, 400f, 300f, false, 40f, 2)
        assertEquals(listOf(400, 400, 300, 0, 40), Pregen.shapesOf(app, 'm', 4)[0].toList())
    }

    @Test fun stateComesBackAsWritten() {
        val st = LinkedHashMap<String, Pregen.Song>()
        st["a"] = Pregen.Song(123L, true, false, true, "1,2,3,0,40", listOf("x_1", "x_2"), true)
        st["b"] = Pregen.Song()
        Pregen.writeState(app, st)
        val back = Pregen.readState(app)
        assertEquals(listOf("a", "b"), back.keys.toList())
        val a = back["a"]!!
        assertEquals(123L, a.lyricsAt); assertTrue(a.found); assertTrue(a.fill); assertTrue(a.person)
        assertEquals("1,2,3,0,40", a.mirrorSig); assertEquals(listOf("x_1", "x_2"), a.mirrors)
        assertTrue(Pregen.isReady(a, "1,2,3,0,40", true, true))
        assertFalse("other sizes: made again", Pregen.isReady(a, "9,9,9,0,40", true, true))
        assertFalse("lyrics not looked up yet", Pregen.isReady(back["b"]!!, "", false, false))
        assertFalse("a lyric video still to read", Pregen.isReady(Pregen.Song(1L, true, true), "", false, false))
    }

    @Test fun mirrorsMadeAheadAreReadByThePlayer() {
        Img.appContext = app
        NowPlaying.MirrorDisk.likedDir()!!.listFiles()?.forEach { it.delete() }
        val cover = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF3060C0.toInt()) }
        val made = IntArray(1)
        val name = NowPlaying.pregenMirror(cover, 360f, 360f, 300f, false, 40f, made)
        assertNotNull(name)
        assertEquals(1, made[0])
        assertTrue(NowPlaying.MirrorDisk.has(name!!))
        assertNotNull("the player reads them from the liked folder", NowPlaying.MirrorDisk.load(name))
        // (there already: not made again)
        assertEquals(name, NowPlaying.pregenMirror(cover, 360f, 360f, 300f, false, 40f, made))
        assertEquals(1, made[0])
        assertTrue(Pregen.mirrorBytes() > 0)
        Pregen.clearMirrors(app)
        assertEquals(0L, Pregen.mirrorBytes())
    }

    // (user 2026-12-02, "싱크가사 못찾은놈, 정확한 번역 매치 못찾은 애들 모아서 알려줘")
    @Test fun whatASongsLyricsLack() {
        fun res(synced: Boolean, trans: String?, engine: String?): Lyrics.Result {
            val r = Lyrics.Result(); r.synced = synced; r.source = "LRCLIB"; r.transEngine = engine
            for (i in 0 until 4) r.lines.add(Lyrics.Line(i * 1000L, "夢の中で歌う声 $i").also { it.trans = trans })
            return r
        }
        assertEquals(Pregen.GAP_LYRICS or Pregen.GAP_SYNC, Pregen.gapOf(null, true))
        assertEquals(0, Pregen.gapOf(res(true, "꿈속에서", null), true))
        assertEquals(Pregen.GAP_SYNC, Pregen.gapOf(res(false, "꿈속에서", null), true))
        assertEquals(Pregen.GAP_TRANS, Pregen.gapOf(res(true, null, null), true))
        assertEquals(Pregen.GAP_ENGINE or Pregen.GAP_SYNC, Pregen.gapOf(res(false, "꿈속에서", "google"), true))
        assertEquals("no translation wanted", 0, Pregen.gapOf(res(true, null, null), false))
        val ko = Lyrics.Result(); ko.synced = true; ko.lines.add(Lyrics.Line(0, "한국어 가사 한 줄"))
        assertEquals("a Korean song needs none", 0, Pregen.gapOf(ko, true))
    }
}
