package com.oneuibook.siren.next.keep

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.oneuibook.siren.next.browse.ArtistArt
import com.oneuibook.siren.next.browse.ArtistLook
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * 2.0.0 b68 item 17 (artist page design slow): one artist's record made in stages (R2). Apple's pages answer from the
 * saved ones in resources/apple-artist, as in ArtistArtTest.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ArtistFetchTest {
    private val ctx = RuntimeEnvironment.getApplication()
    private val clock = 1_000_000_000_000L
    private val original = ArtistArt.net
    private val pages = HashMap<String, () -> ArtistArt.Got>()
    private val asked = java.util.concurrent.CopyOnWriteArrayList<String>()
    private fun res(n: String) = javaClass.classLoader!!.getResourceAsStream("apple-artist/$n")!!.readBytes()
    private fun keep(n: String) = ArtistKeep(File(ctx.filesDir, "af_$n").apply { deleteRecursively() }, File(ctx.cacheDir, "af_$n").apply { deleteRecursively() }, { clock })

    private fun png(c: Int, w: Int = 64, h: Int = 64): ByteArray {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(b).drawColor(c)
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private val hero = "https://is1-ssl.mzstatic.com/image/thumb/AMCArtistImages/v4/cc/dd/hero.jpg/1280x1280bb.jpg"
    private val logo = "https://is3-ssl.mzstatic.com/image/thumb/Features/v4/aa/bb/logo.png/840x162bb.png"

    private fun vaundy(heroOk: Boolean = true) {
        pages["https://itunes.apple.com/search?term=Vaundy&entity=musicArtist&limit=5&country=jp"] = { ArtistArt.Got(200, res("search_vaundy.json")) }
        pages["https://itunes.apple.com/lookup?id=1487570516"] = { ArtistArt.Got(200, res("lookup_1487570516.json")) }
        pages["https://itunes.apple.com/lookup?id=999000111"] = { ArtistArt.Got(200, res("lookup_999000111.json")) }
        pages["https://music.apple.com/jp/artist/vaundy/1487570516"] = { ArtistArt.Got(200, res("page_vaundy.html")) }
        pages[hero] = { if (heroOk) ArtistArt.Got(200, png(Color.RED, 128, 72)) else ArtistArt.Got(503, null) }
        pages[logo] = { ArtistArt.Got(200, png(Color.WHITE, 84, 16)) }
        ArtistArt.net = ArtistArt.Net { url, _ -> asked += url; pages.entries.firstOrNull { url.startsWith(it.key) }?.value?.invoke() ?: ArtistArt.Got(404, null) }
    }

    @After fun back() { ArtistArt.net = original }

    /** (R2) Apple's colours and shape are kept and drawn the moment its page is read; the photo and the logo then each as they come. */
    @Test fun eachStageIsKeptAndDrawnAsItComes() {
        vaundy()
        val k = keep("stages")
        val steps = ArrayList<Pair<ArtistKeep.Rec, ArtistLook.Shown?>>()
        val r = ArtistFetch.refresh(k, "a1", "Vaundy", listOf("怪獣の花唄"), null, "jp", apple = true, now = clock) { rec ->
            steps += rec to ArtistLook.shown(k, rec, apple = true)
        }
        assertEquals(3, steps.size)
        // 1: the page's colours and shape, no photo yet, not marked asked (a stop here is asked again)
        val (first, firstShown) = steps[0]
        assertEquals(0xFFB31E23.toInt(), first.bg)
        assertEquals(ArtistKeep.SHAPE_WIDE, first.shape)
        assertEquals(0L, first.appleAt)
        assertTrue(k.due(first, clock))
        assertNotNull(firstShown)
        assertTrue(firstShown!!.apple)
        assertNull("no Apple photo yet", firstShown.hero)
        // 2: the photo, now marked asked
        val (second, secondShown) = steps[1]
        assertEquals(clock, second.appleAt)
        assertEquals(File(File(ctx.cacheDir, "af_stages"), "artist/a1/" + ArtistKeep.HERO), secondShown!!.hero)
        assertTrue(second.thumb.isNotEmpty())
        // 3: the logo
        assertNotNull(steps[2].second!!.logo)
        assertEquals(840, r!!.logoW)
        // the photo and the logo were asked after the page
        assertTrue(asked.indexOf(hero) > asked.indexOf("https://music.apple.com/jp/artist/vaundy/1487570516"))
    }

    /** (R2) Until Apple's photo is in, Spotify's photo is drawn under Apple's colours. */
    @Test fun spotifysPhotoStandsInUntilApplesComes() {
        val k = keep("standin")
        val rec = ArtistKeep.Rec("a2", "X", seen = clock, found = true, bg = 0xFF203040.toInt(), shape = ArtistKeep.SHAPE_ROUND,
            spotUrl = "https://i.scdn.co/image/x", spotBg = 0xFF101010.toInt(), spotThumb = "SPOT")
        k.put(rec, spot = png(Color.BLUE))
        val s = ArtistLook.shown(k, k.get("a2"), apple = true)!!
        assertEquals(0xFF203040.toInt(), s.bg)
        assertEquals(k.file("a2", ArtistKeep.SPOT), s.hero)
        assertEquals("SPOT", s.thumb)
        // Apple's photo in: it, and its own preview
        k.put(rec.copy(thumb = "APPLE"), hero = png(Color.RED))
        val a = ArtistLook.shown(k, k.get("a2"), apple = true)!!
        assertEquals(k.file("a2", ArtistKeep.HERO), a.hero)
        assertEquals("APPLE", a.thumb)
    }

    /** (R2) A photo that does not come leaves Apple's colours drawn and the record asked again next time. */
    @Test fun aPhotoThatDoesNotComeIsAskedAgain() {
        vaundy(heroOk = false)
        val k = keep("nophoto")
        val r = ArtistFetch.refresh(k, "a3", "Vaundy", listOf("怪獣の花唄"), null, "jp", apple = true, now = clock)!!
        assertEquals(0xFFB31E23.toInt(), r.bg)
        assertEquals(0L, r.appleAt)
        assertTrue(k.due(r, clock))
        assertTrue(ArtistFetch.last, ArtistFetch.last.endsWith("(photo not downloaded)"))
    }

    /**
     * (R1) Asked early (some of the titles, a name maybe not the artist's own), Apple's "not this artist" is not kept:
     * the record stays due for the page's second ask with everything; asked with everything, it is kept.
     */
    @Test fun anEarlyNoneIsNotKept() {
        vaundy()
        val k = keep("early")
        val early = ArtistFetch.refresh(k, "a4", "Vaundy", listOf("Unrelated"), null, "jp", apple = true, now = clock, final = false)!!
        assertEquals(0L, early.appleAt)
        assertTrue(k.due(early, clock))
        assertTrue(ArtistFetch.last, ArtistFetch.last.endsWith("(early, not kept)"))
        val late = ArtistFetch.refresh(k, "a4", "Vaundy", listOf("Unrelated"), null, "jp", apple = true, now = clock, final = true)!!
        assertEquals(clock, late.appleAt)
        assertTrue(!late.found && !k.due(late, clock))
        // found early: kept as found (a match on fewer titles is still this artist)
        val found = ArtistFetch.refresh(k, "a5", "Vaundy", listOf("怪獣の花唄"), null, "jp", apple = true, now = clock, final = false)!!
        assertTrue(found.found)
        assertEquals(clock, found.appleAt)
    }

    /** (R1) Titles handed in ahead (the playing song's, R5) are there for the page; a few per artist, the newest first. */
    @Test fun hintsAreKeptPerArtist() {
        ArtistFetch.hint("h1", listOf("Song A", "Album A"))
        ArtistFetch.hint("h1", listOf("Song B", "Album A", ""))
        assertEquals(listOf("Song B", "Album A", "Song A"), ArtistFetch.hints("h1"))
        assertTrue(ArtistFetch.hints("other").isEmpty())
        ArtistFetch.hint("", listOf("x"))
        assertTrue(ArtistFetch.hints("").isEmpty())
    }

    /** (R6) The last look-up's steps and their times, for the self-test. */
    @Test fun theStepsTimesAreThereForTheSelfTest() {
        vaundy()
        ArtistFetch.refresh(keep("times"), "a6", "Vaundy", listOf("怪獣の花唄"), null, "jp", apple = true, now = clock, who = "page", waited = 420)
        val t = ArtistFetch.lastTimes
        assertTrue(t, t.startsWith("page, Vaundy, asked 420 ms after the page opened: "))
        for (step in listOf("search jp ", "songs ", "page ", "colours drawn at ", "photo drawn at ", "logo drawn at ")) assertTrue("$step in $t", t.contains(step))
    }
}
