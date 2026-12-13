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
 * artist without a logo, hosts outside the list refused, size limits; and the head's two shapes (G12 12-1).
 *
 * The pages in resources/apple-artist carry the envelope and the header keys of the real pages as they were read on
 * 12-07 ({data, userTokenHash}, `itemKind` artistDetailHeader, Vaundy's real id 1487570516, `wideArtwork` with
 * `cropStyle` vf, `circleArtwork` beside `artwork`). Two values differ from those two artists on purpose, to keep a
 * case each in the colour and moving-photo checks: the wide page keeps a `keyColor` (the real Vaundy page has no such
 * key — the round page's missing one is checked below instead) and a `videoArtwork` (both real pages had none). Apple
 * hosts cannot be reached from the cloud; the device check R1 confirms the real answer.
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

    @After fun back() { ArtistArt.net = original; ArtistArt.webMotion = null }

    private fun vaundy() {
        pages["https://itunes.apple.com/search?term=Vaundy&entity=musicArtist&limit=5&country=kr"] = { ArtistArt.Got(200, res("search_vaundy.json")) }
        pages["https://itunes.apple.com/lookup?id=1487570516"] = { ArtistArt.Got(200, res("lookup_1487570516.json")) }
        pages["https://itunes.apple.com/lookup?id=999000111"] = { ArtistArt.Got(200, res("lookup_999000111.json")) }
        pages["https://music.apple.com/jp/artist/vaundy/1487570516"] = { ArtistArt.Got(200, res("page_vaundy.html")) }
        use()
    }

    @Test fun photoLogoAndColoursAreReadFromThePage() {
        vaundy()
        val o = ArtistArt.find("Vaundy", "KR", listOf("怪獣の花唄 (Live)", "Other song"))
        val f = o.found
        assertNotNull(o.line(), f)
        assertEquals("1487570516", f!!.appleId)
        assertEquals("https://music.apple.com/jp/artist/vaundy/1487570516", f.page)
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/AMCArtistImages/v4/cc/dd/hero.jpg/1280x1280bb.jpg", f.hero!!.url)
        // (the page's own logo is 3059 × 589, as on Apple's real Vaundy page: 840 wide keeps that shape)
        assertEquals("https://is3-ssl.mzstatic.com/image/thumb/Features/v4/aa/bb/logo.png/840x162bb.png", f.logo!!.url)
        assertEquals(840, f.logo!!.w); assertEquals(162, f.logo!!.h)
        assertEquals(0xFFB31E23.toInt(), f.bg)
        assertEquals(0xFFFDF6F0.toInt(), f.text1)
        assertEquals(0xFFFFD83A.toInt(), f.key)
        assertEquals("https://mvod.itunes.apple.com/itunes-assets/HLSMusic/vaundy/P1.m3u8", f.motion)
        // only Apple's hosts; the page without its tracking query
        assertTrue(asked.all { it.startsWith("https://itunes.apple.com/") || it.startsWith("https://music.apple.com/") })
        assertFalse(asked.any { it.contains("uo=4") })
    }

    /** b97 (user "항상"): the catalog's moving photo (web player token) over the page's; the page's stays when the catalog has none. */
    @Test fun theCatalogsMovingPhotoComesFirst() {
        vaundy()
        val ids = ArrayList<String>()
        ArtistArt.webMotion = { id, cc -> ids += "$id/$cc"; Triple("https://mvod.itunes.apple.com/web/wide.m3u8", 16f / 9f, listOf("editorialVideo.motionArtistWide16x9")) }
        val f = ArtistArt.find("Vaundy", "KR", listOf("怪獣の花唄 (Live)")).found!!
        assertEquals(listOf("1487570516/kr"), ids)
        assertEquals("https://mvod.itunes.apple.com/web/wide.m3u8", f.motion)
        assertEquals(16f / 9f, f.motionAspect, 0.001f)
        assertTrue(f.videoKeys.contains("web editorialVideo.motionArtistWide16x9"))
        ArtistArt.webMotion = { _, _ -> Triple("", 1f, listOf("web editorialVideo=none")) }
        assertEquals("https://mvod.itunes.apple.com/itunes-assets/HLSMusic/vaundy/P1.m3u8", ArtistArt.find("Vaundy", "KR", listOf("怪獣の花唄 (Live)")).found!!.motion)
    }

    /** b92 (user 12-12, Imagine Dragons stood still): any video key of the head, the square first, else a wide one with its shape. */
    @Test fun theMovingPhotoIsReadFromAnyVideoKeyOfTheHead() {
        val wideOnly = org.json.JSONObject("""{"artistLogo":null,"videoArtwork":null,"wideVideoArtwork":{"dictionary":{
            "motionArtistWide16x9":{"video":"https://mvod.itunes.apple.com/itunes-assets/HLSMusic/id/W.m3u8"},
            "motionArtistFullscreen16x9":{"video":"https://mvod.itunes.apple.com/itunes-assets/HLSMusic/id/F.m3u8"}}}}""")
        val (url, ar, keys) = ArtistArt.pickMotion(wideOnly)
        assertEquals("https://mvod.itunes.apple.com/itunes-assets/HLSMusic/id/W.m3u8", url)
        assertEquals(16f / 9f, ar, 0.001f)
        assertTrue(keys.contains("videoArtwork=null")); assertTrue(keys.contains("wideVideoArtwork.motionArtistWide16x9"))
        val both = org.json.JSONObject("""{"videoArtwork":{"motionArtistSquare1x1":{"video":"https://mvod.itunes.apple.com/a/S.m3u8"}},
            "wideVideoArtwork":{"motionArtistWide16x9":{"video":"https://mvod.itunes.apple.com/a/W.m3u8"}}}""")
        assertEquals("https://mvod.itunes.apple.com/a/S.m3u8" to 1f, ArtistArt.pickMotion(both).let { it.first to it.second })
        // (only Apple's hosts)
        val evil = org.json.JSONObject("""{"videoArtwork":{"motionArtistSquare1x1":{"video":"https://evil.example.com/S.m3u8"}}}""")
        assertEquals("", ArtistArt.pickMotion(evil).first)
    }

    @Test fun aSameNamedArtistWithoutTheseSongsIsTurnedAway() {
        vaundy()
        // Spotify's songs are the other VAUNDY's: Vaundy (1487570516) is not taken, its page never read
        ArtistArt.find("Vaundy", "kr", listOf("Night Drive"))
        assertTrue(asked.toString(), asked.any { it.contains("/artist/vaundy/999000111") })
        assertFalse(asked.toString(), asked.any { it.contains("/artist/vaundy/1487570516") })
        // songs of neither: nothing taken, and since Apple answered it is a "none" (asked again in 14 days)
        val none = ArtistArt.find("Vaundy", "kr", listOf("Completely unrelated"))
        assertNull(none.found)
        assertTrue(none.line(), none.none)
        // without Spotify's titles nothing is taken, and it is not a "none"
        val unsure = ArtistArt.find("Vaundy", "kr", emptyList())
        assertNull(unsure.found)
        assertFalse(unsure.none)
    }

    /**
     * (2.0.0 b68 item 17 R3) the only artist of that name: its page is read while its songs are looked up (the look-up
     * here answers only once the page has been asked, so one after the other it would fail).
     */
    @Test fun theOnlyArtistOfThatNameHasItsPageReadWhileItsSongsAreLookedUp() {
        val one = "{\"resultCount\":1,\"results\":[{\"wrapperType\":\"artist\",\"artistName\":\"Vaundy\",\"artistId\":1487570516," +
            "\"artistLinkUrl\":\"https://music.apple.com/jp/artist/vaundy/1487570516?uo=4\"}]}"
        val pageAsked = java.util.concurrent.CountDownLatch(1)
        pages["https://itunes.apple.com/search?term=Vaundy&entity=musicArtist&limit=5&country=jp"] = { ArtistArt.Got(200, one.toByteArray()) }
        pages["https://itunes.apple.com/lookup?id=1487570516"] = {
            if (pageAsked.await(5, java.util.concurrent.TimeUnit.SECONDS)) ArtistArt.Got(200, res("lookup_1487570516.json")) else ArtistArt.Got(503, null)
        }
        pages["https://music.apple.com/jp/artist/vaundy/1487570516"] = { pageAsked.countDown(); ArtistArt.Got(200, res("page_vaundy.html")) }
        use()
        val o = ArtistArt.find("Vaundy", "jp", listOf("怪獣の花唄"))
        assertEquals(o.line(), "1487570516", o.found?.appleId)
        // its songs not this artist's: the page read early is not taken
        val other = ArtistArt.find("Vaundy", "jp", listOf("Completely unrelated"))
        assertNull(other.found)
        assertTrue(other.line(), other.none)
    }

    @Test fun anArtistWithoutALogoHasThePhotoAndColoursOnly() {
        val f = ArtistArt.parsePage(String(res("page_nologo.html")), "1", "https://music.apple.com/us/artist/x/1")
        assertNotNull(f)
        assertNull(f!!.logo)
        // (12-1) no wideArtwork: the round shape, and its picture is circleArtwork cut square with cc
        assertFalse(f.wide)
        assertEquals("https://is4-ssl.mzstatic.com/image/thumb/circle/840x840cc.jpg", f.hero!!.url)
        assertEquals(ArtistArt.ROUND_W, f.hero!!.w); assertEquals(ArtistArt.ROUND_W, f.hero!!.h)
        assertEquals(0xFFF0EEE8.toInt(), f.bg)
        assertEquals(0xFF1A1A1A.toInt(), f.text1)
        assertEquals("", f.motion)
    }

    /** (G12 12-1) wideArtwork (or wideVideoArtwork) tells the two head shapes apart, and nothing else does. */
    @Test fun theHeadsShapeComesFromWideArtwork() {
        val wide = ArtistArt.parsePage(String(res("page_vaundy.html")), "1487570516", "p")!!
        assertTrue(wide.wide)
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/AMCArtistImages/v4/cc/dd/hero.jpg/1280x1280bb.jpg", wide.hero!!.url)
        // the self-test's `artist art:` line names the shape
        val said = ArtistArt.Outcome(wide, "page", 200, "music.apple.com").line()
        assertTrue(said, said.contains("wide"))
        val saidRound = ArtistArt.Outcome(ArtistArt.parsePage(String(res("page_nologo.html")), "1", "p"), "page", 200).line()
        assertTrue(saidRound, saidRound.contains("circle"))
        val round = String(res("page_nologo.html"))
        assertFalse(ArtistArt.parsePage(round, "1", "p")!!.wide)
        // wideVideoArtwork alone is enough for the wide shape (then the photo is artwork again, bb)
        val onlyVideo = round.replace("\"wideVideoArtwork\":null", "\"wideVideoArtwork\":{\"dictionary\":{\"url\":\"https://is4-ssl.mzstatic.com/image/thumb/w/{w}x{h}{c}.{f}\",\"width\":3000,\"height\":3000}}")
        val v = ArtistArt.parsePage(onlyVideo, "1", "p")!!
        assertTrue(v.wide)
        assertEquals("https://is4-ssl.mzstatic.com/image/thumb/a/1000x1000bb.jpg", v.hero!!.url)
        // the round shape falls back to artwork where the page has no circleArtwork
        val noCircle = round.replace("image/thumb/circle/", "image/thumb/gone/").replace("\"circleArtwork\"", "\"otherArtwork\"")
        assertEquals("https://is4-ssl.mzstatic.com/image/thumb/a/840x840cc.jpg", ArtistArt.parsePage(noCircle, "1", "p")!!.hero!!.url)
        // no keyColor key at all (the real Vaundy page has none): the accent still comes out, from textColor1
        val noKey = round.replace("\"keyColor\":\"f3f1ea\",", "")
        val nk = ArtistArt.parsePage(noKey, "1", "p")!!
        assertEquals(0, nk.key)
        assertEquals(nk.text1, ArtistLook.accent(nk.bg, nk.key, nk.text1))
    }

    /** (2.0.0 b68 item 17 R4) the round photo and the logo asked as wide as the screen draws them, never wider than before. */
    @Test fun picturesAreAskedAsWideAsTheScreenDrawsThem() {
        val px = ArtistArt.Px.of(2.625f)
        // the round head is at most 280dp (735 px here), the logo 420dp (1103 px, over the old 840: stays 840)
        assertEquals(735, px.round); assertEquals(ArtistArt.LOGO_W, px.logo)
        // the wide photo is cut to the head's height and drawn wider than the page: never asked smaller
        assertEquals(ArtistArt.HERO_W, px.hero)
        val round = ArtistArt.parsePage(String(res("page_nologo.html")), "1", "p", px)!!
        assertEquals("https://is4-ssl.mzstatic.com/image/thumb/circle/735x735cc.jpg", round.hero!!.url)
        val small = ArtistArt.Px.of(1.5f)
        assertEquals(420, small.round); assertEquals(630, small.logo)
        val wide = ArtistArt.parsePage(String(res("page_vaundy.html")), "1487570516", "p", small)!!
        assertEquals("https://is3-ssl.mzstatic.com/image/thumb/Features/v4/aa/bb/logo.png/630x121bb.png", wide.logo!!.url)
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/AMCArtistImages/v4/cc/dd/hero.jpg/1280x1280bb.jpg", wide.hero!!.url)
        // a big screen never asks more than before
        assertEquals(ArtistArt.Px(), ArtistArt.Px.of(4f))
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
        pages["https://music.apple.com/us/artist/b/2"] = { ArtistArt.Got(301, null, "/jp/artist/vaundy/1487570516") }
        pages["https://music.apple.com/jp/artist/vaundy/1487570516"] = { ArtistArt.Got(200, res("page_vaundy.html")) }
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
