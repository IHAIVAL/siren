package com.oneuibook.siren.next.browse

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * ARTIST_PAGE_PLAN A1: Apple's public artist page read (photo, logo, colours), a same-named other artist turned away, an
 * artist without a logo, hosts outside the list refused, size limits. The pages in resources/apple-artist are written
 * in the shape the plan reads (Apple hosts cannot be reached from the cloud; the device check R1 confirms the real one).
 */
@RunWith(RobolectricTestRunner::class)
class ArtistArtTest {
    private val asked = ArrayList<String>()
    private fun res(n: String) = javaClass.classLoader!!.getResourceAsStream("apple-artist/$n")!!.readBytes()
    private val pages = HashMap<String, () -> ArtistArt.Got>()
    private val original = ArtistArt.net

    private fun use() {
        ArtistArt.net = ArtistArt.Net { url, max ->
            asked += url
            val g = pages.entries.firstOrNull { url.startsWith(it.key) }?.value?.invoke() ?: ArtistArt.Got(404, null)
            if (g.body != null && g.body.size > max) ArtistArt.Got(g.code, null, tooBig = true) else g
        }
    }

    @After fun back() { ArtistArt.net = original }

    private fun vaundy() {
        pages["https://itunes.apple.com/search?term=Vaundy&entity=musicArtist&limit=5&country=kr"] = { ArtistArt.Got(200, res("search_vaundy.json")) }
        pages["https://itunes.apple.com/lookup?id=1477894384"] = { ArtistArt.Got(200, res("lookup_1477894384.json")) }
        pages["https://itunes.apple.com/lookup?id=999000111"] = { ArtistArt.Got(200, res("lookup_999000111.json")) }
        pages["https://music.apple.com/jp/artist/vaundy/1477894384"] = { ArtistArt.Got(200, res("page_vaundy.html")) }
        use()
    }

    @Test fun photoLogoAndColoursAreReadFromThePage() {
        vaundy()
        val o = ArtistArt.find("Vaundy", "KR", listOf("怪獣の花唄 (Live)", "Other song"))
        val f = o.found
        assertNotNull(o.line(), f)
        assertEquals("1477894384", f!!.appleId)
        assertEquals("https://music.apple.com/jp/artist/vaundy/1477894384", f.page)
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/AMCArtistImages/v4/cc/dd/hero.jpg/1280x1280bb.jpg", f.hero!!.url)
        assertEquals("https://is3-ssl.mzstatic.com/image/thumb/Features/v4/aa/bb/logo.png/840x336bb.png", f.logo!!.url)
        assertEquals(840, f.logo!!.w); assertEquals(336, f.logo!!.h)
        assertEquals(0xFFB31E23.toInt(), f.bg)
        assertEquals(0xFFFDF6F0.toInt(), f.text1)
        assertEquals(0xFFFFD83A.toInt(), f.key)
        assertEquals("https://mvod.itunes.apple.com/itunes-assets/HLSMusic/vaundy/P1.m3u8", f.motion)
        // only Apple's hosts; the page without its tracking query
        assertTrue(asked.all { it.startsWith("https://itunes.apple.com/") || it.startsWith("https://music.apple.com/") })
        assertFalse(asked.any { it.contains("uo=4") })
    }

    @Test fun aSameNamedArtistWithoutTheseSongsIsTurnedAway() {
        vaundy()
        // Spotify's songs are the other VAUNDY's: Vaundy (1477894384) is not taken, its page never read
        ArtistArt.find("Vaundy", "kr", listOf("Night Drive"))
        assertTrue(asked.toString(), asked.any { it.contains("/artist/vaundy/999000111") })
        assertFalse(asked.toString(), asked.any { it.contains("/artist/vaundy/1477894384") })
        // songs of neither: nothing taken, and since Apple answered it is a "none" (asked again in 14 days)
        val none = ArtistArt.find("Vaundy", "kr", listOf("Completely unrelated"))
        assertNull(none.found)
        assertTrue(none.line(), none.none)
        // without Spotify's titles nothing is taken, and it is not a "none"
        val unsure = ArtistArt.find("Vaundy", "kr", emptyList())
        assertNull(unsure.found)
        assertFalse(unsure.none)
    }

    @Test fun anArtistWithoutALogoHasThePhotoAndColoursOnly() {
        val f = ArtistArt.parsePage(String(res("page_nologo.html")), "1", "https://music.apple.com/us/artist/x/1")
        assertNotNull(f)
        assertNull(f!!.logo)
        assertEquals("https://is4-ssl.mzstatic.com/image/thumb/a/1000x1000bb.jpg", f.hero!!.url)
        assertEquals(0xFFF0EEE8.toInt(), f.bg)
        assertEquals(0xFF1A1A1A.toInt(), f.text1)
        assertEquals("", f.motion)
    }

    @Test fun hostsOutsideTheListAreRefused() {
        assertTrue(ArtistArt.pageAllowed("https://music.apple.com/jp/artist/x/1"))
        assertTrue(ArtistArt.pageAllowed("https://itunes.apple.com/search?term=a"))
        assertFalse(ArtistArt.pageAllowed("http://music.apple.com/jp/artist/x/1"))
        assertFalse(ArtistArt.pageAllowed("https://music.apple.com.evil.example/x"))
        assertFalse(ArtistArt.pageAllowed("https://user@music.apple.com/x"))
        assertFalse(ArtistArt.pageAllowed("https://music.apple.com:8443/x"))
        assertTrue(ArtistArt.picAllowed("https://is5-ssl.mzstatic.com/image/a.jpg"))
        assertFalse(ArtistArt.picAllowed("https://is6-ssl.mzstatic.com/image/a.jpg"))
        assertFalse(ArtistArt.picAllowed("https://i.scdn.co/image/a"))
        // a page whose picture points elsewhere: no photo taken
        val html = String(res("page_nologo.html")).replace("is4-ssl.mzstatic.com", "images.example.com")
        assertNull(ArtistArt.parsePage(html, "1", "p")!!.hero)
        // an artist link off Apple's page host is not read
        use()
        assertEquals("host not allowed", ArtistArt.page("1", "https://example.com/artist/1").note)
        assertTrue(asked.isEmpty())
        // a redirect is followed once, within music.apple.com only
        pages["https://music.apple.com/us/artist/a/1"] = { ArtistArt.Got(301, null, "https://evil.example/a") }
        assertNull(ArtistArt.page("1", "https://music.apple.com/us/artist/a/1").found)
        assertEquals(1, asked.size)
        pages["https://music.apple.com/us/artist/b/2"] = { ArtistArt.Got(301, null, "/jp/artist/vaundy/1477894384") }
        pages["https://music.apple.com/jp/artist/vaundy/1477894384"] = { ArtistArt.Got(200, res("page_vaundy.html")) }
        assertNotNull(ArtistArt.page("2", "https://music.apple.com/us/artist/b/2").found)
    }

    @Test fun overSizedAnswersAreDropped() {
        pages["https://music.apple.com/jp/artist/big/1"] = { ArtistArt.Got(200, ByteArray(ArtistArt.MAX_HTML + 1)) }
        pages["https://is1-ssl.mzstatic.com/big.jpg"] = { ArtistArt.Got(200, ByteArray(ArtistArt.MAX_PIC + 1)) }
        pages["https://is1-ssl.mzstatic.com/ok.jpg"] = { ArtistArt.Got(200, ByteArray(1000)) }
        use()
        val o = ArtistArt.page("1", "https://music.apple.com/jp/artist/big/1")
        assertNull(o.found)
        assertTrue(o.line(), o.note.startsWith("over"))
        assertNull(ArtistArt.picture("https://is1-ssl.mzstatic.com/big.jpg"))
        assertEquals(1000, ArtistArt.picture("https://is1-ssl.mzstatic.com/ok.jpg")!!.size)
        assertNull(ArtistArt.picture("https://i.scdn.co/ok.jpg"))
    }

    @Test fun theMovingPhotoPlaysOnlyWhereCanvasClipsMayCome() {
        assertFalse(ArtistMotion.wanted(com.oneuibook.siren.next.art.CanvasStore.Mode.OFF, online = true, metered = false))
        assertTrue(ArtistMotion.wanted(com.oneuibook.siren.next.art.CanvasStore.Mode.WIFI, online = true, metered = false))
        assertFalse(ArtistMotion.wanted(com.oneuibook.siren.next.art.CanvasStore.Mode.WIFI, online = true, metered = true))
        assertTrue(ArtistMotion.wanted(com.oneuibook.siren.next.art.CanvasStore.Mode.ALWAYS, online = true, metered = true))
        assertFalse("offline: never", ArtistMotion.wanted(com.oneuibook.siren.next.art.CanvasStore.Mode.ALWAYS, online = false, metered = false))
    }

    @Test fun titlesAreComparedWithoutEditionsAndFeatures() {
        assertEquals(ArtistArt.title("踊り子"), ArtistArt.title("踊り子 - Single"))
        assertEquals(ArtistArt.title("Lemon"), ArtistArt.title("Lemon (Remastered 2020)"))
        assertEquals(ArtistArt.title("Song"), ArtistArt.title("Song feat. Someone"))
        assertEquals(ArtistArt.norm("ＶＡＵＮＤＹ"), ArtistArt.norm("vaundy"))
    }
}
