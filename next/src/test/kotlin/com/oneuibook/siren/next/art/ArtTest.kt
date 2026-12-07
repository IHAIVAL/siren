package com.oneuibook.siren.next.art

import android.graphics.Bitmap
import com.oneuibook.siren.next.state.Palette
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.AbstractExecutorService
import java.util.concurrent.TimeUnit
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
class ArtTest {
    @Test fun paletteFromCorners() {
        val red = Pixels.argb(200, 30, 30); val blue = Pixels.argb(30, 40, 200)
        val p = CoverPalette.pick(intArrayOf(red, red, blue, blue))
        val point = CoverPalette.hsv(p.glow[0]); val sub = CoverPalette.hsv(p.glow[1])
        assertTrue("point and sub far apart in hue", abs(point[0] - sub[0]) > 90)
        assertTrue("softened", point[1] <= 0.751f && point[2] in 0.34f..0.86f)
        val grey = CoverPalette.pick(IntArray(4) { Pixels.argb(120, 120, 120) })
        assertEquals(0f, CoverPalette.hsv(grey.glow[0])[1], 0.02f)
    }

    private fun t(id: String, art: String? = "https://i.scdn.co/image/$id") = Track(TrackId("spotify:$id"), "T$id", "A", artUrl = art)
    private fun art() = Art(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888), Palette.DEFAULT)

    @Test fun aNewSongAppearsOnlyWithItsArt() {
        val a = t("a"); val b = t("b"); val artA = art(); val artB = art()
        var shown = ShownTrack.pick(a, ShownTrack.Shown(null, null), mapOf(a.id to artA), 0, 0)
        assertEquals(a, shown.track)
        shown = ShownTrack.pick(b, shown, mapOf(a.id to artA), since = 1000, now = 1200)
        assertEquals("the old song stays, title and all, until B's art is there", a, shown.track)
        shown = ShownTrack.pick(b, shown, mapOf(a.id to artA, b.id to artB), 1000, 1300)
        assertEquals(b, shown.track); assertEquals(artB, shown.art)
        val c = t("c")
        assertEquals("art that never comes: after the wait, without it", c, ShownTrack.pick(c, shown, emptyMap(), 2000, 2000 + ShownTrack.WAIT_MS).track)
        assertNull(ShownTrack.pick(c, shown, emptyMap(), 2000, 2000 + ShownTrack.WAIT_MS).art)
        val noArt = t("d", art = null)
        assertEquals("no cover at all: at once", noArt, ShownTrack.pick(noArt, shown, emptyMap(), 3000, 3000).track)
    }

    /**
     * b42 (cold start: the player black until cover and mirror were both made): with nothing shown yet the cover's
     * picture shows as soon as it is read; over another song the new one still waits for all of its art (user 12-03,
     * "피스밀 로딩 없이"), and a song never goes back from its whole art to the cover alone.
     */
    @Test fun theCoverComesFirstOnlyWhenNothingIsShown() {
        val a = t("a"); val b = t("b")
        val bmp = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        val coverA = Art(bmp, Palette.DEFAULT, null, whole = false); val wholeA = Art(bmp, Palette.DEFAULT)
        val coverB = Art(bmp, Palette.DEFAULT, null, whole = false); val wholeB = Art(bmp, Palette.DEFAULT)
        var shown = ShownTrack.pick(a, ShownTrack.Shown(null, null), mapOf(a.id to coverA), 0, 0)
        assertEquals("nothing shown: the cover at once", coverA, shown.art)
        shown = ShownTrack.pick(a, shown, mapOf(a.id to wholeA), 0, 400)
        assertEquals("then its mirror", wholeA, shown.art)
        shown = ShownTrack.pick(a, shown, mapOf(a.id to coverA), 0, 500)
        assertEquals("never back to the cover alone", wholeA, shown.art)
        shown = ShownTrack.pick(b, shown, mapOf(a.id to wholeA, b.id to coverB), since = 1000, now = 1200)
        assertEquals("over another song the new one waits for all of it", a, shown.track)
        val late = ShownTrack.pick(b, shown, mapOf(a.id to wholeA, b.id to coverB), 1000, 1000 + ShownTrack.WAIT_MS)
        assertEquals("too long: with what there is", b, late.track); assertEquals(coverB, late.art)
        shown = ShownTrack.pick(b, shown, mapOf(a.id to wholeA, b.id to wholeB), 1000, 1300)
        assertEquals(b, shown.track); assertEquals(wholeB, shown.art)
    }

    /** Skip latency K2(c): this song and the next three (quick ⏭⏭⏭). */
    @Test fun artIsMadeForThisSongAndTheNextThree() {
        val asked = mutableListOf<String>()
        val direct = object : AbstractExecutorService() {
            override fun execute(command: Runnable) = command.run()
            override fun shutdown() {}
            override fun shutdownNow() = mutableListOf<Runnable>()
            override fun isShutdown() = false
            override fun isTerminated() = false
            override fun awaitTermination(timeout: Long, unit: TimeUnit) = true
        }
        val dir = java.nio.file.Files.createTempDirectory("art").toFile()
        val store = TrackArtStore(dir, direct) { asked += it; null }
        store.follow(PlayerState(track = t("1"), upNext = listOf(t("2"), t("3"), t("4"))))
        assertEquals(listOf("1", "2", "3", "4").map { "https://i.scdn.co/image/$it" }, asked)
        TrackArtStore(dir, direct) { asked += it; null }.follow(PlayerState(track = t("x", art = "http://insecure/x")))
        assertNotEquals("http only is never fetched", "http://insecure/x", asked.last())
    }
}
