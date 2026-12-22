package com.oneuibook.siren.next.spotify

import android.content.Context
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** 0.0.8 b49 feedback 4–5, API diet A1 (pace), A6 (short waits waited out), A10 (day budget, counts), A11 (refused paths). */
@RunWith(RobolectricTestRunner::class)
class ApiDietTest {
    private val prefs = (RuntimeEnvironment.getApplication() as Context).getSharedPreferences("diet_test", Context.MODE_PRIVATE)
    private var clock = 1_000_000L
    private var day = "20261206"
    private val sent = mutableListOf<Pair<Long, String>>()
    private val answers = ArrayDeque<HttpResponse>()
    private val http = Http { method, url, _, _ ->
        sent += clock to "$method $url"
        answers.removeFirstOrNull() ?: HttpResponse(200, "{}")
    }
    private lateinit var api: SpotifyApi

    @Before fun setUp() {
        prefs.edit().clear().apply()
        val auth = SpotifyAuth(prefs, http) { clock }
        auth.switchClient("client123")
        val url = Uri.parse(auth.authorizeUrl())
        answers += HttpResponse(200, """{"access_token":"AT1","refresh_token":"RT1","expires_in":3600,"scope":"streaming"}""")
        auth.handleRedirect(Uri.parse("sirenmusic://callback?code=C&state=" + url.getQueryParameter("state")))
        sent.clear()
        api = SpotifyApi(auth, prefs, http, { clock }, { clock += it }, { day })
    }

    private fun gaps() = sent.zipWithNext { a, b -> b.first - a.first }

    @Test fun browsingIsPacedAndSlowerAfterA429ButPlayIsNot() {
        repeat(3) { api.call("GET", "/albums/a$it") }
        assertEquals(listOf(260L, 260L), gaps())
        api.call("PUT", "/me/player/pause")
        assertEquals("a play command is not paced", sent[2].first, sent[3].first)
        sent.clear()
        answers += HttpResponse(429, "{}", mapOf("Retry-After" to "1"))
        api.call("GET", "/albums/b")
        api.call("GET", "/albums/c")
        assertTrue("700 ms apart for two minutes after a 429: ${gaps()}", gaps().all { it >= 700 })
    }

    @Test fun aShortWaitIsWaitedOutALongOneSaysHowLong() {
        answers += HttpResponse(429, "{}", mapOf("Retry-After" to "20"))
        api.call("GET", "/albums/x")
        assertEquals("asked again after the wait", 2, sent.size)
        assertTrue(sent[1].first - sent[0].first >= 20_000)
        answers += HttpResponse(429, "{}", mapOf("Retry-After" to "240"))
        try { api.call("GET", "/albums/y"); fail() } catch (e: ApiError) { assertEquals(429, e.code); assertEquals(240_000L, e.waitMs) }
        try { api.call("GET", "/albums/z"); fail() } catch (e: ApiError) { assertTrue(e.waitMs in 200_000L..240_000L) }
        api.call("POST", "/me/player/next")
    }

    @Test fun theDaysBrowsingBudgetStopsBrowsingOnly() {
        prefs.edit().putString("api_day", day).putInt("api_day_all", 1600).putInt("api_day_browse", SpotifyApi.BROWSE_BUDGET).apply()
        try { api.call("GET", "/me/albums?limit=50"); fail() } catch (e: ApiError) { assertEquals("budget", e.reason) }
        assertEquals(0, sent.size)
        api.call("GET", "/me/player/queue")
        api.call("PUT", "/me/player/play")
        assertEquals(2, sent.size)
        day = "20261207"
        api.call("GET", "/me/albums?limit=50")
        assertEquals("a new day", 1, api.browseToday())
        assertTrue(api.report(), api.report().contains("GET /me/albums"))
    }

    @Test fun refusedPathsAreNotAskedAgainForAWeek() {
        val ARTIST = "0OdUWJ0sBjDrqHygGUXeCF"
        answers += HttpResponse(404, """{"error":{"message":"gone"}}""")
        runCatching { api.call("GET", "/artists/$ARTIST/top-tracks?market=from_token") }
        runCatching { api.call("GET", "/artists/$ARTIST/top-tracks?market=from_token") }
        assertEquals(1, sent.size)
        val OTHER = "1vCWHaC5f2uS3yhpwWbIA6"
        answers += HttpResponse(403, "{}")
        runCatching { api.call("GET", "/artists/$OTHER/top-tracks?market=from_token") }
        val THIRD = "6eUKZXaKkcviH0Ku9w2n3V"
        runCatching { api.call("GET", "/artists/$THIRD/top-tracks?market=from_token") }
        assertEquals("two refused ids: the kind is not asked", 2, sent.size)
        api.call("GET", "/artists/$THIRD")
        assertEquals("the artist itself still is", 3, sent.size)
        // someone else's playlist: only that one
        val P1 = "37i9dQZF1DXcBWIGoYBM5M"; val P2 = "3cEYpjA9oz9GiPac4AsH4n"
        answers += HttpResponse(403, "{}"); answers += HttpResponse(403, "{}")
        runCatching { api.call("GET", "/playlists/$P1/items?limit=50") }
        runCatching { api.call("GET", "/playlists/0vvXsWCC9xrXsKd4FyS8kM/items?limit=50") }
        api.call("GET", "/playlists/$P2/items?limit=50")
        assertEquals(6, sent.size)
        // the account's own reads are never remembered (a user not yet registered in the dashboard gets 403 a while)
        answers += HttpResponse(403, "{}")
        runCatching { api.call("GET", "/me") }
        api.call("GET", "/me")
        assertEquals(8, sent.size)
        clock += SpotifyApi.REFUSED_MS + 1
        answers += HttpResponse(200, """{"access_token":"AT2","expires_in":3600}""")
        api.call("GET", "/artists/$ARTIST/top-tracks?market=from_token")
        assertEquals("a week later it is asked again (after the token refresh)", 10, sent.size)
    }

    /** A8: the player's song carries its album and first artist, so song info, the cover's back and the artist tap ask no /tracks. */
    @Test fun songsCarryAlbumAndArtistIds() {
        val o = org.json.JSONObject("""{"id":"t1","name":"S","duration_ms":1,"artists":[{"id":"ar1","name":"A"}],"album":{"id":"al1","name":"B","images":[]}}""")
        val t = SpotifyMapping.track(o)!!
        assertEquals("al1", t.albumId); assertEquals("ar1", t.artistId)
        val album = org.json.JSONObject("""{"id":"al1","name":"B","release_date":"2024","total_tracks":2,"tracks":{"items":[{"id":"t0"},{"id":"t1","track_number":2,"explicit":true}]}}""")
        val tr = com.oneuibook.siren.next.ui.SongInfoLoad.fromAlbum(album, "t1")!!
        assertEquals(2, tr.optInt("track_number")); assertEquals("2024", tr.getJSONObject("album").getString("release_date"))
        assertNull(com.oneuibook.siren.next.ui.SongInfoLoad.fromAlbum(album, "t9"))
    }

    /** API_MIN_PLAN C14: the day's requests by kind and the kinds out of quota are kept across restarts, new each day. */
    @Test fun theDaysCountsByKindOutliveARestart() {
        api.call("GET", "/albums/4aawyAB9vmqN3uQ7FjRGTy")
        api.call("GET", "/albums/5BLrEOEDKoDDg5T8PzdIHN")
        api.call("PUT", "/me/player/pause")
        answers += HttpResponse(429, """{"error":{"status":429,"reason":"QUOTA_EXCEEDED"}}""", mapOf("Retry-After" to "3600"))
        runCatching { api.call("GET", "/search?q=x&type=track") }
        val again = SpotifyApi(SpotifyAuth(prefs, http) { clock }, prefs, http, { clock }, { clock += it }, { day })
        assertTrue("one kind out of quota: nothing nobody is waiting for is asked", again.backedOff())
        assertEquals(listOf("GET /albums/*" to 2), again.kindsToday().filter { it.first == "GET /albums/*" })
        assertEquals(listOf("GET /search"), again.quotaKindsToday())
        assertTrue(again.report(), again.report().contains("QUOTA_EXCEEDED today for: GET /search"))
        day = "20261207"
        assertTrue(again.kindsToday().isEmpty())
        assertTrue(again.quotaKindsToday().isEmpty())
        clock += 3_600_000
        assertFalse(again.backedOff())
    }

    @Test fun kinds() {
        assertEquals("/artists/*/top-tracks", SpotifyApi.kind("/artists/0OdUWJ0sBjDrqHygGUXeCF/top-tracks?market=x"))
        assertEquals("/me/library/contains", SpotifyApi.refusalKey("/me/library/contains?uris=a"))
        assertNull(SpotifyApi.refusalKey("/me/top/tracks?limit=50"))
    }
}
