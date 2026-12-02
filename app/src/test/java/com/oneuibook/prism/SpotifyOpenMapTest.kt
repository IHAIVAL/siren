package com.oneuibook.prism

import android.content.Context
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The web player's catalog answers in the developer API's shape (user 2026-12-02: "비공식 웹 API ... 예비", "캐시 강화",
 * per-friend Client ID). The answers are open.spotify.com's own, saved on CI on 2026-12-02 (colour and share fields cut).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SpotifyOpenMapTest {
    private fun res(name: String): JSONObject =
        JSONObject(javaClass.classLoader!!.getResource("spotify-open/$name.json").readText())

    private val radiohead = "4Z8W4fKeB5YxbusRsdQVPb"

    @Test fun catalogPathsBecomeQueries() {
        assertEquals("queryArtistOverview", SpotifyOpenMap.plan("/artists/$radiohead")!!.queries.single().op)
        assertEquals("queryArtistOverview", SpotifyOpenMap.plan("/artists/$radiohead/top-tracks?market=KR")!!.queries.single().op)
        val disc = SpotifyOpenMap.plan("/artists/$radiohead/albums?include_groups=album,single&limit=10&offset=20&market=KR")!!
        val q = disc.queries.first()
        assertEquals("queryArtistDiscographyAll", q.op)
        assertEquals(20, q.vars.getInt("offset"))
        assertEquals(10, q.vars.getInt("limit"))
        assertEquals("spotify:artist:$radiohead", q.vars.getString("uri"))
        assertEquals("/artist/$radiohead/discography/all", q.learnPath)
        assertEquals("getAlbum", SpotifyOpenMap.plan("/albums/5BLrEOEDKoDDg5T8PzdIHN")!!.queries.single().op)
        assertEquals("queryAlbumTracks", SpotifyOpenMap.plan("/albums/5BLrEOEDKoDDg5T8PzdIHN/tracks?limit=50")!!.queries.single().op)
        assertEquals("searchDesktop", SpotifyOpenMap.plan("/search?type=track,artist,album,playlist&limit=8&q=vaundy")!!.queries.single().op)
        assertEquals("searchAlbums", SpotifyOpenMap.plan("/search?type=album&limit=10&offset=0&q=vaundy")!!.queries.single().op)
        assertEquals("searchTracks", SpotifyOpenMap.plan("/search?type=track&limit=1&q=" + Spotify.enc("track:replica artist:Vaundy"))!!.queries.single().op)
        // playback, songs by id, questions by id lists and cursor pages stay with the developer API
        assertFalse(SpotifyOpenMap.handles("/me/player"))
        assertFalse(SpotifyOpenMap.handles("/me/player/recently-played?limit=50"))
        assertFalse(SpotifyOpenMap.handles("/me/tracks/contains?ids=abc"))
        assertFalse(SpotifyOpenMap.handles("/me/tracks?ids=abc"))
        assertFalse(SpotifyOpenMap.handles("/me/following?type=artist&after=abc"))
        assertFalse(SpotifyOpenMap.handles("/me/top/tracks?limit=50&time_range=long_term"))
        assertFalse(SpotifyOpenMap.handles("/tracks/70LcF31zb1H0PyJoS1Sx1r"))
        assertFalse(SpotifyOpenMap.handles("/artists/short/albums"))
        // (user 2026-12-02 "웹 플레이어로 넓히기") playlists by id, public ones without signing in
        val pl = SpotifyOpenMap.plan("/playlists/37i9dQZF1EYkqdzj48dyYq/items?limit=50&offset=100")!!
        assertFalse(pl.signIn)
        assertEquals("fetchPlaylist", pl.queries.single().op)
        assertEquals(100, pl.queries.single().vars.getInt("offset"))
        assertEquals("/playlist/37i9dQZF1EYkqdzj48dyYq", pl.queries.single().learnPath)
        assertFalse(SpotifyOpenMap.plan("/playlists/37i9dQZF1EYkqdzj48dyYq?fields=id,name")!!.signIn)
        // the library only signed in to the web player
        val liked = SpotifyOpenMap.plan("/me/tracks?limit=50&offset=50")!!
        assertTrue(liked.signIn)
        assertEquals("fetchLibraryTracks", liked.queries.single().op)
        assertEquals(50, liked.queries.single().vars.getInt("offset"))
        for ((path, filter) in listOf("/me/playlists?limit=50" to "Playlists", "/me/albums?limit=50" to "Albums",
                "/me/following?type=artist&limit=50" to "Artists")) {
            val lp = SpotifyOpenMap.plan(path)!!
            assertTrue(path, lp.signIn)
            assertEquals("libraryV3", lp.queries.single().op)
            assertEquals(filter, lp.queries.single().vars.getJSONArray("filters").getString(0))
            assertTrue("no folder", lp.queries.single().vars.isNull("folderUri"))
        }
        // a "next" link is a whole address
        assertEquals("fetchLibraryTracks", SpotifyOpenMap.plan("https://api.spotify.com/v1/me/tracks?offset=50&limit=50")!!.queries.single().op)
    }

    @Test fun searchWordsWithoutFieldFilters() {
        assertEquals("replica Vaundy", SpotifyOpenMap.searchTerm("track:replica artist:Vaundy"))
        assertEquals("Vaundy", SpotifyOpenMap.searchTerm("artist:\"Vaundy\""))
    }

    @Test fun artistProfileTopSongsAndRelated() {
        val ov = res("queryArtistOverview")
        val a = SpotifyOpenMap.artist(ov)
        assertEquals("Radiohead", a.getString("name"))
        assertEquals(radiohead, a.getString("id"))
        assertEquals(17680312L, a.getJSONObject("followers").getLong("total"))
        val imgs = a.getJSONArray("images")
        assertTrue("widest image first", imgs.getJSONObject(0).getInt("width") >= imgs.getJSONObject(imgs.length() - 1).getInt("width"))
        val tt = SpotifyOpenMap.topTracks(ov).getJSONArray("tracks")
        assertEquals(10, tt.length())
        val creep = tt.getJSONObject(0)
        assertEquals("Creep", creep.getString("name"))
        assertEquals("70LcF31zb1H0PyJoS1Sx1r", creep.getString("id"))
        assertEquals("spotify:track:70LcF31zb1H0PyJoS1Sx1r", creep.getString("uri"))
        assertEquals(238640L, creep.getLong("duration_ms"))
        assertTrue(creep.getBoolean("explicit"))
        assertEquals(radiohead, creep.getJSONArray("artists").getJSONObject(0).getString("id"))
        assertTrue("cover", creep.getJSONObject("album").getJSONArray("images").length() > 0)
        assertEquals(20, SpotifyOpenMap.related(ov).getJSONArray("artists").length())
        val ap = SpotifyOpenMap.appearsOn(ov, 10, 0)
        assertEquals(10, ap.getJSONArray("items").length())
        assertEquals(14, ap.getInt("total"))
        assertEquals("appears_on", ap.getJSONArray("items").getJSONObject(0).getString("album_group"))
    }

    @Test fun releasesPageNamesTheArtist() {
        val page = SpotifyOpenMap.releases(listOf(res("queryArtistDiscographyAll"), res("queryArtistOverview")), radiohead, 20, 0)
        val items = page.getJSONArray("items")
        // (20 release groups on the page, two of them with two releases each)
        assertEquals(22, items.length())
        assertEquals(45, page.getInt("total"))
        assertFalse("more pages", page.isNull("next"))
        val first = items.getJSONObject(0)
        assertEquals("5BLrEOEDKoDDg5T8PzdIHN", first.getString("id"))
        assertEquals("album", first.getString("album_type"))
        assertEquals("2025-08-13", first.getString("release_date"))
        assertEquals(12, first.getInt("total_tracks"))
        // the artist as main artist, so Spotify.albumsInCache finds these too
        val ar = first.getJSONArray("artists").getJSONObject(0)
        assertEquals(radiohead, ar.getString("id"))
        assertEquals("Radiohead", ar.getString("name"))
        var singles = 0
        for (i in 0 until items.length()) if (items.getJSONObject(i).getString("album_type") == "single") singles++
        assertTrue("singles keep their own type", singles > 0)
    }

    @Test fun albumWithSongs() {
        val al = SpotifyOpenMap.album(res("getAlbum"), "5BLrEOEDKoDDg5T8PzdIHN")
        assertEquals("Hail to the Thief (Live Recordings 2003-2009)", al.getString("name"))
        assertEquals("XL Recordings", al.getString("label"))
        assertEquals("2025-08-13", al.getString("release_date"))
        assertEquals(2, al.getJSONArray("copyrights").length())
        assertEquals("Radiohead", al.getJSONArray("artists").getJSONObject(0).getString("name"))
        val tr = al.getJSONObject("tracks").getJSONArray("items")
        assertEquals(12, tr.length())
        val t = tr.getJSONObject(0)
        assertEquals("1HnY1Lu9tH5YK8DiIxho9i", t.getString("id"))
        assertEquals(1, t.getInt("track_number"))
        assertEquals(1, t.getInt("disc_number"))
        assertEquals("5BLrEOEDKoDDg5T8PzdIHN", t.getJSONObject("album").getString("id"))
        val page = SpotifyOpenMap.albumTracks(res("queryAlbumTracks"), 50, 0)
        assertTrue(page.getJSONArray("items").length() > 0)
        assertNotNull(page.getJSONArray("items").getJSONObject(0).optString("uri"))
    }

    @Test fun searchSections() {
        val all = SpotifyOpenMap.search(res("searchDesktop"), setOf("track", "artist", "album", "playlist"), 10, 0)
        val t = all.getJSONObject("tracks").getJSONArray("items").getJSONObject(0)
        assertEquals("踊り子", t.getString("name"))
        assertEquals("1YXot2MLAG9sttepCtBRM7", t.getString("id"))
        assertEquals("Vaundy", t.getJSONArray("artists").getJSONObject(0).getString("name"))
        assertEquals("4LWbfv8uvEF3oz7YBFxmzn", t.getJSONObject("album").getString("id"))
        assertEquals("Vaundy", all.getJSONObject("artists").getJSONArray("items").getJSONObject(0).getString("name"))
        assertTrue(all.getJSONObject("albums").getJSONArray("items").length() > 0)
        val pl = all.getJSONObject("playlists").getJSONArray("items").getJSONObject(0)
        assertEquals("playlist", pl.getString("type"))
        assertTrue(pl.getJSONObject("owner").getString("id").isNotEmpty())
        val onlyTracks = SpotifyOpenMap.search(res("searchDesktop"), setOf("track"), 10, 0)
        assertNull(onlyTracks.optJSONObject("albums"))
        val albums = SpotifyOpenMap.search(res("searchAlbums"), setOf("album"), 10, 0).getJSONObject("albums").getJSONArray("items")
        assertEquals("strobo", albums.getJSONObject(0).getString("name"))
        assertTrue(SpotifyOpenMap.search(res("searchTracks"), setOf("track"), 20, 0).getJSONObject("tracks").getJSONArray("items").length() > 0)
    }

    @Test fun playlistWithSongs() {
        // (open.spotify.com's own answer for Today's Top Hits, signed out, saved on CI 2026-12-02 run 32c08a0, cut to 3 songs)
        val id = "37i9dQZF1DXcBWIGoYBM5M"
        val pl = SpotifyOpenMap.playlist(res("fetchPlaylist"), id, 50, 0)
        assertEquals("Today’s Top Hits", pl.getString("name"))
        assertEquals(id, pl.getString("id"))
        assertEquals("playlist", pl.getString("type"))
        assertEquals("spotify", pl.getJSONObject("owner").getString("id"))
        assertEquals("Spotify", pl.getJSONObject("owner").getString("display_name"))
        assertTrue(pl.getJSONArray("images").length() > 0)
        val items = pl.getJSONObject("items")
        assertEquals(50, items.getInt("total"))
        assertEquals(3, items.getJSONArray("items").length())
        assertEquals("https://api.spotify.com/v1/playlists/$id/items?offset=3&limit=50", items.getString("next"))
        val row = items.getJSONArray("items").getJSONObject(0)
        assertEquals("2026-11-06T05:02:41.791Z", row.getString("added_at"))
        val t = row.getJSONObject("track")
        assertEquals("Babydoll", t.getString("name"))
        assertEquals("1o9mAOmNm3wT2NdyGV1Ard", t.getString("id"))
        assertEquals(178822L, t.getLong("duration_ms"))
        assertEquals("Jamie Miller", t.getJSONArray("artists").getJSONObject(0).getString("name"))
        assertEquals("2FRSDXehsQLDy2rYnZ9Drq", t.getJSONObject("album").getString("id"))
        assertEquals("the screens read either key", t.toString(), row.getJSONObject("item").toString())
        // the playlist page reads it as the developer API's
        assertEquals(3, Pages.items(items.getJSONArray("items")).size)
        val page = SpotifyOpenMap.playlistItems(res("fetchPlaylist"), 50, 0, "/playlists/$id/items")
        assertEquals(3, page.getJSONArray("items").length())
    }

    /**
     * The library answers. Signed-in answers could not be saved on CI (no account there): these are written after the
     * web player's answer shapes as known (the same wrappers as the saved playlist and search answers); the self test
     * reports an answer's keys when one cannot be read, so the reader can be fixed from a tester's report.
     */
    @Test fun libraryPages() {
        val song = JSONObject(res("fetchPlaylist").getJSONObject("data").getJSONObject("playlistV2").getJSONObject("content")
            .getJSONArray("items").getJSONObject(0).getJSONObject("itemV2").getJSONObject("data").toString())
        song.put("duration", song.remove("trackDuration"))
        val uri = song.remove("uri") as String
        val liked = JSONObject().put("data", JSONObject().put("me", JSONObject().put("library", JSONObject().put("tracks",
            JSONObject().put("totalCount", 120).put("items", org.json.JSONArray().put(JSONObject()
                .put("addedAt", JSONObject().put("isoString", "2026-12-01T10:00:00Z"))
                .put("track", JSONObject().put("_uri", uri).put("data", song))))))))
        val lt = SpotifyOpenMap.libraryTracks(liked, 50, 0)
        assertEquals(120, lt.getInt("total"))
        val t = lt.getJSONArray("items").getJSONObject(0)
        assertEquals("2026-12-01T10:00:00Z", t.getString("added_at"))
        assertEquals("1o9mAOmNm3wT2NdyGV1Ard", t.getJSONObject("track").getString("id"))
        assertEquals(178822L, t.getJSONObject("track").getLong("duration_ms"))
        assertEquals("https://api.spotify.com/v1/me/tracks?offset=1&limit=50", lt.getString("next"))

        fun row(type: String, d: JSONObject, u: String) = JSONObject().put("addedAt", JSONObject().put("isoString", "2026-11-30T00:00:00Z"))
            .put("item", JSONObject().put("__typename", type + "ResponseWrapper").put("_uri", u).put("data", d.put("__typename", type)))
        val plData = JSONObject(res("fetchPlaylist").getJSONObject("data").getJSONObject("playlistV2").toString())
        plData.remove("content")
        val album = JSONObject().put("name", "strobo").put("type", "ALBUM")
            .put("artists", JSONObject().put("items", org.json.JSONArray().put(JSONObject().put("profile", JSONObject().put("name", "Vaundy")).put("uri", "spotify:artist:1EowJ1WwkMzkCkRomFhui7"))))
            .put("coverArt", JSONObject().put("sources", org.json.JSONArray().put(JSONObject().put("url", "https://i.scdn.co/image/x").put("width", 640).put("height", 640))))
            .put("date", JSONObject().put("isoString", "2020-05-27T00:00:00Z").put("precision", "DAY"))
        val artist = JSONObject().put("profile", JSONObject().put("name", "Vaundy"))
        val lib = JSONObject().put("data", JSONObject().put("me", JSONObject().put("libraryV3", JSONObject().put("totalCount", 4)
            .put("items", org.json.JSONArray()
                .put(row("PseudoPlaylist", JSONObject().put("name", "Liked Songs"), "spotify:collection:tracks"))
                .put(row("Playlist", plData, "spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"))
                .put(row("Album", album, "spotify:album:4LWbfv8uvEF3oz7YBFxmzn"))
                .put(row("Artist", artist, "spotify:artist:1EowJ1WwkMzkCkRomFhui7"))))))
        val pls = SpotifyOpenMap.libraryPage(lib, "playlist", 50, 0, "/me/playlists").getJSONArray("items")
        assertEquals(1, pls.length())
        assertEquals("37i9dQZF1DXcBWIGoYBM5M", pls.getJSONObject(0).getString("id"))
        assertEquals("spotify", pls.getJSONObject(0).getJSONObject("owner").getString("id"))
        val als = SpotifyOpenMap.libraryPage(lib, "album", 50, 0, "/me/albums").getJSONArray("items")
        assertEquals("4LWbfv8uvEF3oz7YBFxmzn", als.getJSONObject(0).getJSONObject("album").getString("id"))
        assertEquals("Vaundy", als.getJSONObject(0).getJSONObject("album").getJSONArray("artists").getJSONObject(0).getString("name"))
        assertEquals(1, Pages.items(als).size)
        val ars = SpotifyOpenMap.libraryPage(lib, "artist", 50, 0, "/me/following?type=artist").getJSONArray("items")
        assertEquals("1EowJ1WwkMzkCkRomFhui7", ars.getJSONObject(0).getString("id"))
        assertEquals("Vaundy", ars.getJSONObject(0).getString("name"))
    }

    /** (user 2026-12-02 "앨범커버 로딩이 안된다") a list whose rows have no names is not taken from the web player or the cache. */
    @Test fun namelessRowsAreNotTaken() {
        assertTrue(SpotifyOpenMap.sane(SpotifyOpenMap.playlist(res("fetchPlaylist"), "37i9dQZF1DXcBWIGoYBM5M", 50, 0)))
        assertTrue(SpotifyOpenMap.sane(SpotifyOpenMap.releases(listOf(res("queryArtistDiscographyAll"), res("queryArtistOverview")), radiohead, 20, 0)))
        assertTrue(SpotifyOpenMap.sane(SpotifyOpenMap.topTracks(res("queryArtistOverview"))))
        assertTrue("an empty list is fine", SpotifyOpenMap.sane(JSONObject().put("items", org.json.JSONArray())))
        val blank = JSONObject().put("items", org.json.JSONArray().put(JSONObject().put("added_at", "x")
            .put("album", JSONObject().put("id", "abc").put("name", ""))))
        assertFalse(SpotifyOpenMap.sane(blank))
        assertFalse(SpotifyOpenMap.sane(JSONObject().put("artists", JSONObject().put("items", org.json.JSONArray().put(JSONObject().put("id", "a"))))))
    }

    @Test fun answerKeysWithoutValues() {
        val sk = SpotifyOpenMap.skeleton(res("fetchPlaylist"), 4)
        assertTrue(sk, sk.contains("playlistV2:{__typename=Playlist"))
        assertFalse("no values", sk.contains("Today"))
    }

    /** Another Client ID: the old sign-in and Spotify's wait belong to the old developer app and go; the setting stays. */
    @Test fun switchingClientIdDropsSignInAndWait() {
        val p = RuntimeEnvironment.getApplication().getSharedPreferences("spotify_open_switch_test", Context.MODE_PRIVATE)
        p.edit().clear().commit()
        val saved = Spotify.prefs
        try {
            Spotify.prefs = p
            p.edit().putString("client_id", "aaaa").commit()
            SecureVault.put(p, "refresh_token", "rt")
            SecureVault.put(p, "access_token", "at")
            Spotify.cooldownUntil = System.currentTimeMillis() + 3_600_000L
            Spotify.lastRateQuota = true
            assertFalse("same ID: nothing changes", Spotify.switchClient("aaaa"))
            assertTrue(Spotify.loggedIn())
            assertTrue("was signed in", Spotify.switchClient("bbbb"))
            assertEquals("bbbb", Spotify.clientId())
            assertFalse(Spotify.loggedIn())
            assertFalse(Spotify.isRateLimited())
            assertFalse(Spotify.lastRateQuota)
        } finally {
            Spotify.cooldownUntil = 0
            Spotify.prefs = saved
        }
    }

    @Test fun cacheKeepsCatalogLonger() {
        val day = 24L * 60 * 60 * 1000L
        assertEquals(7 * day, Spotify.cacheTtlMs("/albums/abc/tracks?limit=50"))
        assertEquals(day, Spotify.cacheTtlMs("/artists/abc"))
        // (user 2026-12-02 "api 호출은 중요한거에만": the library half an hour, most played six hours)
        assertEquals(30L * 60 * 1000L, Spotify.cacheTtlMs("/me/albums?limit=50"))
        assertEquals(30L * 60 * 1000L, Spotify.cacheTtlMs("/me/player/recently-played?limit=50"))
        assertEquals(6L * 60 * 60 * 1000L, Spotify.cacheTtlMs("/me/top/tracks?limit=50&time_range=long_term"))
        assertEquals(30 * day, Spotify.staleMaxMs("/artists/abc/albums?include_groups=album,single"))
        assertEquals(30 * day, Spotify.staleMaxMs("/search?type=album&q=x"))
        assertEquals(60 * day, Spotify.staleMaxMs("/albums/abc"))
    }
}
