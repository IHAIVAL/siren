package com.oneuibook.siren.next.ytm

import android.content.Context
import org.robolectric.RuntimeEnvironment
import com.oneuibook.siren.next.settings.SettingsBackup
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** YTM mode's account (docs/YTM_MODE.md K1): the kept cookie, the signed headers, and the library lists. */
@RunWith(RobolectricTestRunner::class)
class YtmAccountTest {
    private val cookie = "PREF=f6=40000000; SID=abc; HSID=h; SAPISID=sapi/XYZ; __Secure-3PAPISID=sapi/XYZ"

    private class Call(val url: String, val headers: Map<String, String>, val body: JSONObject)
    private class FakeHttp(val answer: (Call) -> HttpResponse) : Http {
        val calls = ArrayList<Call>()
        override fun request(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
            val c = Call(url, headers, JSONObject(body ?: "{}")); calls += c; return answer(c)
        }
    }

    @After fun out() = YtmAuth.signOut()

    @Test fun theHashIsSha1OfTimeSapisidAndOrigin() {
        // (sha1("1700000000 sapi/XYZ https://music.youtube.com"))
        val want = java.security.MessageDigest.getInstance("SHA-1").digest("1700000000 sapi/XYZ https://music.youtube.com".toByteArray())
            .joinToString("") { "%02x".format(it) }
        val h = YtmAuth.headersFor(cookie, 1700000000L)!!
        assertEquals("SAPISIDHASH 1700000000_$want", h["Authorization"])
        assertEquals(cookie, h["Cookie"])
        assertEquals("0", h["X-Goog-AuthUser"])
        assertEquals("https://music.youtube.com", h["X-Origin"])
        assertNull("no SAPISID: not a signed-in cookie", YtmAuth.headersFor("PREF=1; VISITOR_INFO1_LIVE=x", 1L))
        assertEquals("only3p", YtmAuth.sapisid("__Secure-3PAPISID=only3p"))
    }

    @Test fun aCookieIsKeptEncryptedAndSigningOutDropsIt() {
        val p = RuntimeEnvironment.getApplication().getSharedPreferences("ytmtest", Context.MODE_PRIVATE)
        YtmAuth.init(p)
        assertFalse(YtmAuth.signedIn)
        assertFalse("a signed-out cookie is not kept", YtmAuth.save("PREF=1"))
        assertTrue(YtmAuth.save(cookie))
        assertTrue(YtmAuth.signedIn)
        assertFalse("never in plain text", p.getString(YtmAuth.KEY_COOKIE, "")!!.contains("SAPISID"))
        YtmAuth.init(p)
        assertTrue("kept across restarts", YtmAuth.signedIn)
        assertTrue(YtmAuth.headers()!!.getValue("Authorization").startsWith("SAPISIDHASH "))
        YtmAuth.signOut()
        assertFalse(YtmAuth.signedIn)
        assertNull(YtmAuth.headers())
        assertFalse(p.contains(YtmAuth.KEY_COOKIE))
    }

    /** 3.15.0: an account whose songs came only with a token is asked for so from the first, until it signs out. */
    @Test fun whatTheAccountNeedsIsKeptForItAlone() {
        val p = RuntimeEnvironment.getApplication().getSharedPreferences("ytmtoken", Context.MODE_PRIVATE)
        YtmAuth.init(p)
        YtmAuth.noteNeedsToken(true)
        assertFalse("nobody signed in", YtmAuth.needsToken)
        assertTrue(YtmAuth.save(cookie))
        assertFalse("every account is first asked for as Premium", YtmAuth.needsToken)
        assertEquals("asked without a token, as Premium's are", YtmItx.accountLine())
        YtmAuth.noteNeedsToken(true)
        YtmAuth.init(p)
        assertTrue("kept across restarts", YtmAuth.needsToken)
        assertTrue(YtmItx.accountLine().startsWith("asked with a token"))
        assertTrue("not for another phone", p.all.keys.none { it.startsWith("ytm_needs") && SettingsBackup.allowed(it, true) })
        assertTrue(YtmAuth.save(cookie.replace("sapi/XYZ", "sapi/other")))
        assertFalse("another account signed in over it", YtmAuth.needsToken)
        YtmAuth.noteNeedsToken(true)
        YtmAuth.noteNeedsToken(false)
        assertFalse("it has Premium now", YtmAuth.needsToken)
        YtmAuth.noteNeedsToken(true)
        YtmAuth.signOut()
        assertFalse(YtmAuth.needsToken)
        assertTrue(YtmAuth.save(cookie))
        assertFalse("forgotten at sign-out", YtmAuth.needsToken)
    }

    @Test fun signedOutRequestsCarryNoAccountAndAccountCallsAreRefused() {
        val http = FakeHttp { HttpResponse(200, "{}") }
        var h: Map<String, String>? = null
        val cat = YtmCatalog(http, "ko", "KR", auth = { h })
        cat.call("browse", JSONObject().put("browseId", "FEmusic_home"))
        assertFalse("Cookie" in http.calls[0].headers)
        try { cat.call("like/like", JSONObject()); fail() } catch (e: YtmError) { assertEquals(401, e.code) }
        assertEquals(1, http.calls.size)
        assertTrue(YtmLibrary(cat).likedSongs().isEmpty())
        assertEquals(1, http.calls.size)
        h = YtmAuth.headersFor(cookie, 5L)
        cat.call("browse", JSONObject().put("browseId", "FEmusic_home"))
        assertEquals(cookie, http.calls[1].headers["Cookie"])
        assertTrue(http.calls[1].headers.getValue("Authorization").startsWith("SAPISIDHASH 5_"))
        try { cat.call("player", JSONObject()); fail("player is never asked by the catalogue") } catch (_: IllegalStateException) {}
    }

    private fun song(id: String, title: String) = JSONObject().put("musicResponsiveListItemRenderer", JSONObject()
        .put("playlistItemData", JSONObject().put("videoId", id))
        .put("flexColumns", JSONArray()
            .put(JSONObject().put("musicResponsiveListItemFlexColumnRenderer", JSONObject().put("text", JSONObject().put("runs", JSONArray()
                .put(JSONObject().put("text", title).put("navigationEndpoint", JSONObject().put("watchEndpoint", JSONObject().put("videoId", id))))))))
            .put(JSONObject().put("musicResponsiveListItemFlexColumnRenderer", JSONObject().put("text", JSONObject().put("runs", JSONArray()
                .put(JSONObject().put("text", "IVE"))))))))

    @Test fun likedSongsAreReadPageAfterPage() {
        val first = JSONObject().put("contents", JSONObject().put("musicShelfRenderer", JSONObject()
            .put("contents", JSONArray().put(song("aaaaaaaaaaa", "LOVE DIVE")).put(song("bbbbbbbbbbb", "I AM"))
                .put(JSONObject().put("continuationItemRenderer", JSONObject().put("continuationEndpoint",
                    JSONObject().put("continuationCommand", JSONObject().put("token", "TOK2"))))))))
        val second = JSONObject().put("onResponseReceivedActions", JSONArray().put(JSONObject().put("appendContinuationItemsAction",
            JSONObject().put("continuationItems", JSONArray().put(song("ccccccccccc", "Kitsch")).put(song("aaaaaaaaaaa", "LOVE DIVE"))))))
        val http = FakeHttp { c -> HttpResponse(200, (if (c.body.optString("continuation") == "TOK2") second else first).toString()) }
        val lib = YtmLibrary(YtmCatalog(http, "ko", "KR", auth = { YtmAuth.headersFor(cookie, 1L) }))
        val liked = lib.likedSongs()
        assertEquals(listOf("aaaaaaaaaaa", "bbbbbbbbbbb", "ccccccccccc"), liked.map { it.id })
        assertEquals("LOVE DIVE", liked[0].title)
        assertEquals("FEmusic_liked_videos", http.calls[0].body.getString("browseId"))
        assertTrue(http.calls[1].url.contains("continuation=TOK2"))
        assertEquals(2, http.calls.size)
    }

    /** (U4 "공용으로 가져오기") Every song of a playlist, and none of those YouTube Music suggests under it. */
    @Test fun aPlaylistIsReadToItsEndWithoutTheSongsSuggestedUnderIt() {
        fun next(token: String) = JSONObject().put("continuationItemRenderer", JSONObject().put("continuationEndpoint",
            JSONObject().put("continuationCommand", JSONObject().put("token", token))))
        val first = JSONObject().put("contents", JSONObject().put("sectionListRenderer", JSONObject()
            .put("contents", JSONArray()
                .put(JSONObject().put("musicPlaylistShelfRenderer", JSONObject().put("contents", JSONArray().put(song("aaaaaaaaaaa", "LOVE DIVE")).put(next("TOK2")))))
                .put(JSONObject().put("musicShelfRenderer", JSONObject().put("contents", JSONArray().put(song("sssssssssss", "Suggested"))))))
            .put("continuations", JSONArray().put(JSONObject().put("nextContinuationData", JSONObject().put("continuation", "SUGGEST"))))))
        val second = JSONObject().put("onResponseReceivedActions", JSONArray().put(JSONObject().put("appendContinuationItemsAction",
            JSONObject().put("continuationItems", JSONArray().put(song("ccccccccccc", "Kitsch"))))))
        var broken = false
        val http = FakeHttp { c -> if (c.body.has("continuation") && broken) HttpResponse(500, "") else
            HttpResponse(200, (if (c.body.optString("continuation") == "TOK2") second else first).toString()) }
        val lib = YtmLibrary(YtmCatalog(http, "ko", "KR", auth = { null }))
        val r = lib.playlist("VLPLx")
        assertEquals(listOf("LOVE DIVE", "Kitsch"), r.rows.map { it.title })
        assertTrue(r.whole)
        assertEquals("the suggestions are not asked for", 2, http.calls.size)
        broken = true
        assertFalse("a page that did not come: not the whole playlist", lib.playlist("VLPLx").whole)
    }

    @Test fun ytmRowsRoundTripThroughBrowseItems() {
        val y = YtmItem(YtmKind.SONG, "aaaaaaaaaaa", "LOVE DIVE", "IVE · LOVE DIVE", "IVE", "LOVE DIVE", "MPREb_x", "UCx", "https://i/x.jpg", 177000)
        val b = Ytm.item(y)
        assertTrue(Ytm.isYtm(b) && Ytm.isYtmSong(b))
        assertEquals("ytm:aaaaaaaaaaa", b.uri)
        assertEquals(y, Ytm.ytmItem(b))
        val album = Ytm.item(YtmItem(YtmKind.ALBUM, "MPREb_x", "LOVE DIVE"))
        assertFalse(Ytm.isYtmSong(album))
        assertEquals(YtmKind.ALBUM, Ytm.ytmItem(album).kind)
    }

    @Test fun signInStaysOnGoogleAndYouTube() {
        assertTrue(YtmLogin.isAllowed("https://accounts.google.com/ServiceLogin"))
        assertTrue(YtmLogin.isAllowed("https://accounts.google.co.kr/x"))
        assertTrue(YtmLogin.isAllowed("https://music.youtube.com/"))
        assertTrue(YtmLogin.isAllowed("https://www.youtube.com/signin"))
        assertFalse(YtmLogin.isAllowed("http://accounts.google.com/"))
        assertFalse(YtmLogin.isAllowed("https://evil.example/?u=youtube.com"))
        assertFalse(YtmLogin.isAllowed("https://youtube.com.evil.example/"))
        // (b92: the chooser landed on m.youtube.com, not music.youtube.com: the cookie is read on any youtube.com page)
        assertTrue(YtmLogin.onYouTube("https://m.youtube.com/"))
        assertTrue(YtmLogin.onYouTube("https://www.youtube.com/?app=m"))
        assertTrue(YtmLogin.onYouTube("https://music.youtube.com/"))
        assertFalse(YtmLogin.onYouTube("https://accounts.google.com/ServiceLogin"))
        assertFalse(YtmLogin.onYouTube("http://m.youtube.com/"))
        assertFalse(YtmLogin.onYouTube("https://youtube.com.evil.example/"))
    }
}
