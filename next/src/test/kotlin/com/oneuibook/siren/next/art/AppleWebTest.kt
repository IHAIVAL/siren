package com.oneuibook.siren.next.art

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Base64

/**
 * b97 (user 12-12 "bitchord 구현법을 참고해 걍 안되는건 전부" / "항상"): Apple's catalog with the web player's anonymous
 * token. The token is read from the web player's own script (issuer AMPWebPlay only), sent to the catalog's host only,
 * read again once on a 401, and a failed read waits; the album's square moving cover, its notes, the album search and
 * the artist's moving photo are read from the catalog's answers. Answers come from saved text, no network.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppleWebTest {
    private class Ask(val url: String, val headers: Map<String, String>)
    private val asked = ArrayList<Ask>()
    private var now = 1_800_000_000_000L
    private var answers: (String) -> AppleMotion.Got = { AppleMotion.Got(404, null) }

    @Before fun set() {
        AppleWeb.reset()
        AppleWeb.clock = { now }
        AppleWeb.net = AppleWeb.Net { url, _, h -> asked.add(Ask(url, h)); answers(url) }
    }

    @After fun back() {
        AppleWeb.net = AppleWeb.Net { _, _, _ -> null }
        AppleWeb.clock = System::currentTimeMillis
        AppleWeb.reset()
    }

    private fun b64(s: String) = Base64.getUrlEncoder().withoutPadding().encodeToString(s.toByteArray())
    private fun jwt(iss: String, exp: Long, sig: String = "c2lnbmF0dXJlc2lnbmF0dXJlc2ln") =
        b64("""{"alg":"ES256","typ":"JWT","kid":"WEBPLAYKID"}""") + "." + b64("""{"iss":"$iss","iat":1,"exp":$exp}""") + "." + sig

    private val good = jwt("AMPWebPlay", 1_900_000_000L)
    private val other = jwt("SomeoneElse", 1_900_000_000L, "b3RoZXJzaWduYXR1cmVvdGhlcnNp")
    private val browse = """<html><head><script type="module" crossorigin src="/assets/vendor~1a2b.js"></script>
        <script type="module" crossorigin src="/assets/index~9f8e7d.js"></script></head></html>"""
    private var script = """var a="$other";const t="$good";"""

    private fun ok(s: String) = AppleMotion.Got(200, s.toByteArray())

    private fun web(api: (String) -> AppleMotion.Got) {
        answers = { url ->
            when {
                url == "https://music.apple.com/us/browse" || url == "https://music.apple.com/kr/browse" -> ok(browse)
                url == "https://music.apple.com/assets/index~9f8e7d.js" -> ok(script)
                url.startsWith("https://amp-api.music.apple.com/") -> api(url)
                else -> AppleMotion.Got(404, null)
            }
        }
    }

    private val albumAnswer = """{"data":[{"id":"1649434004","type":"albums","attributes":{"name":"Midnights","artistName":"Taylor Swift",
        "editorialVideo":{
          "motionDetailTall":{"previewFrame":{"url":"x"},"video":"https://mvod.itunes.apple.com/itunes-assets/tall/P1.m3u8"},
          "motionDetailSquare":{"previewFrame":{"url":"x"},"video":"https://mvod.itunes.apple.com/itunes-assets/sq/P2.m3u8"},
          "motionOther":{"video":"https://evil.example.com/a.m3u8"}},
        "editorialNotes":{"short":"Short <i>one</i>.","standard":"Whole<br />notes &amp; more."}}}]}"""

    @Test fun theTokenIsTheWebPlayersOwnAndGoesToTheCatalogOnly() {
        web { ok(albumAnswer) }
        val (url, why, _) = AppleWeb.albumSquare("1649434004", "US")
        assertEquals(why, "https://mvod.itunes.apple.com/itunes-assets/sq/P2.m3u8", url)
        // (the index script first; the other issuer's token never used)
        assertEquals(listOf("https://music.apple.com/us/browse", "https://music.apple.com/assets/index~9f8e7d.js"), asked.take(2).map { it.url })
        val api = asked.filter { it.url.startsWith("https://amp-api.music.apple.com/") }
        assertEquals(1, api.size)
        assertEquals("Bearer $good", api[0].headers["Authorization"])
        assertEquals("https://music.apple.com", api[0].headers["Origin"])
        assertTrue(api[0].url.contains("/v1/catalog/us/albums/1649434004?extend=editorialVideo"))
        assertTrue(asked.filter { !it.url.startsWith("https://amp-api.music.apple.com/") }.none { it.headers.containsKey("Authorization") })
        assertTrue(AppleWeb.state().startsWith("token read"))
        assertFalse(AppleWeb.state().contains(good))
    }

    /**
     * 2.8.2 (self test 12-13 on b105: "web player token: no token (browse page: HTTP 301)"): the web player's page had
     * moved; it is followed while it stays on music.apple.com, never to another host, and not for ever.
     */
    @Test fun theWebPlayersPageIsFollowedWhereItMovedOnItsOwnHostOnly() {
        answers = { url ->
            when {
                url == "https://music.apple.com/kr/browse" -> AppleMotion.Got(301, null, "/kr/new")
                url == "https://music.apple.com/kr/new" -> ok(browse)
                url == "https://music.apple.com/assets/index~9f8e7d.js" -> ok(script)
                url.startsWith("https://amp-api.music.apple.com/") -> ok(albumAnswer)
                else -> AppleMotion.Got(404, null)
            }
        }
        assertEquals("https://mvod.itunes.apple.com/itunes-assets/sq/P2.m3u8", AppleWeb.albumSquare("1649434004", "KR").first)
        assertEquals(listOf("https://music.apple.com/kr/browse", "https://music.apple.com/kr/new"), asked.take(2).map { it.url })
        // (to another host: not followed, no token)
        AppleWeb.reset(); asked.clear()
        answers = { url -> if (url.endsWith("/browse")) AppleMotion.Got(302, null, "https://evil.example.com/browse") else ok(script) }
        assertNull(AppleWeb.albumSquare("1", "us").first)
        assertEquals(listOf("https://music.apple.com/us/browse"), asked.map { it.url })
        assertTrue(AppleWeb.state(), AppleWeb.state().contains("to another host"))
        // (a page that keeps moving: two hops, then given up)
        AppleWeb.reset(); asked.clear()
        answers = { AppleMotion.Got(301, null, "/us/again") }
        assertNull(AppleWeb.albumSquare("1", "us").first)
        assertEquals(1 + AppleWeb.MAX_HOPS, asked.size)
    }

    @Test fun theTokenIsKeptAndAnExpiredOneIsNotTaken() {
        web { ok(albumAnswer) }
        AppleWeb.albumSquare("1", "us"); AppleWeb.albumSquare("2", "us")
        assertEquals(1, asked.count { it.url.endsWith("/browse") })
        assertTrue(asked.filter { it.url.startsWith("https://amp-api.music.apple.com/") }.all { it.headers["Authorization"] == "Bearer $good" })
        // (one past its end: not taken, nothing asked with it)
        AppleWeb.reset(); asked.clear()
        script = "x=\"" + jwt("AMPWebPlay", 1000L) + "\""
        assertNull(AppleWeb.albumSquare("1", "us").first)
        assertTrue(asked.none { it.headers.containsKey("Authorization") })
        assertTrue(AppleWeb.state(), AppleWeb.state().startsWith("no token"))
    }

    @Test fun a401ReadsTheTokenAgainOnce() {
        var n = 0
        web { n++; if (n == 1) AppleMotion.Got(401, null) else ok(albumAnswer) }
        assertEquals("https://mvod.itunes.apple.com/itunes-assets/sq/P2.m3u8", AppleWeb.albumSquare("5", "us").first)
        assertEquals(2, asked.count { it.url.endsWith("/browse") })
        // (refused twice: no loop)
        AppleWeb.reset(); asked.clear()
        web { AppleMotion.Got(401, null) }
        assertNull(AppleWeb.albumSquare("6", "us").first)
        assertEquals(2, asked.count { it.url.startsWith("https://amp-api.music.apple.com/") })
    }

    @Test fun aFailedTokenReadWaits() {
        answers = { AppleMotion.Got(503, null) }
        assertNull(AppleWeb.albumSquare("1", "us").first)
        assertNull(AppleWeb.albumSquare("2", "us").first)
        assertEquals(1, asked.count { it.url.endsWith("/browse") })
        now += AppleWeb.BACKOFF_MS + 1
        AppleWeb.albumSquare("3", "us")
        assertEquals(2, asked.count { it.url.endsWith("/browse") })
        assertTrue(AppleWeb.state().startsWith("no token"))
    }

    @Test fun theAlbumsNotesAndOnlyApplesVideos() {
        web { ok(albumAnswer) }
        val (al, _, _) = AppleWeb.album("1649434004", "kr", "ko")
        assertEquals(listOf("motionDetailTall", "motionDetailSquare"), al!!.motions.map { it.key })
        assertEquals("Short one.", al.notes!!.short)
        assertEquals("Whole\nnotes & more.", al.notes!!.full)
        assertTrue(asked.last().url.contains("&l=ko"))
        // (asked once for the cover and the notes together)
        AppleWeb.album("1649434004", "kr", "ko")
        assertEquals(1, asked.count { it.url.startsWith("https://amp-api.music.apple.com/") })
    }

    @Test fun theSearchTakesTheSameArtistAndName() {
        web { url ->
            if (url.contains("/search")) ok("""{"results":{"albums":{"data":[
                {"id":"11","attributes":{"name":"Mercury - Acts 1 & 2 (Deluxe)","artistName":"Imagine Dragons"}},
                {"id":"12","attributes":{"name":"Mercury - Acts 1 & 2","artistName":"Someone"}},
                {"id":"13","attributes":{"name":"Mercury - Acts 1 & 2","artistName":"Imagine Dragons"}}]}}}""")
            else AppleMotion.Got(404, null)
        }
        assertEquals("13", AppleWeb.searchAlbum("Imagine Dragons, JID", "Mercury - Acts 1 & 2", "us").first)
        assertTrue(asked.last().url.contains("types=albums"))
        assertEquals("", AppleWeb.searchAlbum("Imagine Dragons", "Night Visions", "us").first)
    }

    @Test fun theArtistsMovingPhoto() {
        web { ok("""{"data":[{"id":"358714030","attributes":{"name":"Imagine Dragons","editorialVideo":{
            "motionArtistWide16x9":{"video":"https://mvod.itunes.apple.com/a/wide.m3u8"},
            "motionArtistSquare1x1":{"video":"https://mvod.itunes.apple.com/a/sq.m3u8"}}}}]}""") }
        val (url, aspect, keys) = AppleWeb.artistMotion("358714030", "us")!!
        assertEquals("https://mvod.itunes.apple.com/a/sq.m3u8", url)
        assertEquals(1f, aspect, 0.001f)
        assertTrue(keys.any { it.contains("motionArtistWide16x9") })
        assertTrue(asked.last().url.contains("/v1/catalog/us/artists/358714030?extend=editorialVideo"))
    }

    @Test fun theCatalogHostIsNotAVideoHost() {
        assertFalse(AppleMotion.videoAllowed("https://amp-api.music.apple.com/v1/x.m3u8"))
        assertTrue(AppleMotion.videoAllowed("https://mvod.itunes.apple.com/x.m3u8"))
        assertTrue(AppleWeb.apiAllowed("https://amp-api.music.apple.com/v1/catalog/us/albums/1"))
        assertFalse(AppleWeb.apiAllowed("http://amp-api.music.apple.com/v1/catalog/us/albums/1"))
    }
}
