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
        // library, playlists, playback and songs by id stay with the developer API
        assertFalse(SpotifyOpenMap.handles("/me/albums?limit=50"))
        assertFalse(SpotifyOpenMap.handles("/playlists/37i9dQZF1EYkqdzj48dyYq/items?limit=50"))
        assertFalse(SpotifyOpenMap.handles("/me/player"))
        assertFalse(SpotifyOpenMap.handles("/tracks/70LcF31zb1H0PyJoS1Sx1r"))
        assertFalse(SpotifyOpenMap.handles("/artists/short/albums"))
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
        assertEquals(5L * 60 * 1000L, Spotify.cacheTtlMs("/me/albums?limit=50"))
        assertEquals(30 * day, Spotify.staleMaxMs("/artists/abc/albums?include_groups=album,single"))
        assertEquals(30 * day, Spotify.staleMaxMs("/search?type=album&q=x"))
        assertEquals(60 * day, Spotify.staleMaxMs("/albums/abc"))
    }
}
