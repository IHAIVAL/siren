package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.WebCatalog
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Audit BROWSE1-2: Spotify gives a list 50 songs at a time, and the page's songs, a shuffle, "add all" and the queue ended at the first 50. */
@RunWith(RobolectricTestRunner::class)
class LongListTest {
    @Test fun aLongPlaylistIsReadToItsEndEachPageOnce() {
        val f = Fixtures("long1")
        // (the 60th song is the 3rd once more, as the user put it there twice)
        val songs = longSongs("s", 120).toMutableList().also { it[59] = it[2] }
        val got = DetailLoad.tracks(f.spotify, f.longPlaylist("p", songs))
        assertEquals(songs.map { it.getString("id") }, got.map { it.id })
        assertEquals("a request for each page and no more", listOf("GET /playlists/p", "GET /playlists/p/items?offset=50&limit=50", "GET /playlists/p/items?offset=100&limit=50"),
            f.sent.filter { it.startsWith("GET /playlists") })
        // (opened again while it is fresh: nothing is asked)
        f.sent.clear()
        assertEquals(120, DetailLoad.tracks(f.spotify, BrowseItem("playlist", "p", "spotify:playlist:p", "")).size)
        assertEquals(emptyList<String>(), f.sent.filter { it.startsWith("GET /playlists") })
    }

    @Test fun aLongAlbumsLaterSongsAreTheAlbumsToo() {
        val f = Fixtures("long2")
        val songs = longSongs("a", 70).onEach { it.remove("album") }
        f.ok("/albums/al", Fixtures.album("al", "세 장짜리", "가수").put("tracks", f.longList("/albums/al/tracks", songs) { it }).toString())
        val got = DetailLoad.album(f.spotify, BrowseItem("album", "al", "spotify:album:al", ""))
        assertEquals((1..70).map { "a-$it" }, got.map { it.id })
        assertEquals("세 장짜리", got[69].albumName)
        assertEquals("spotify:album:al", got[69].albumUri)
        assertEquals("the album's cover", got[0].image, got[69].image)
    }

    /** Spotify's web player says of an album only that it goes on. */
    @Test fun anAlbumFromTheWebPlayerGoesOnFromWhereItEnded() {
        val f = Fixtures("long3")
        val songs = longSongs("w", 70)
        f.ok("/albums/wb", Fixtures.album("wb", "웹", "가수").put("tracks", f.longList("/albums/wb/tracks", songs) { it }.put("next", "open:next")).toString())
        assertEquals((1..70).map { "w-$it" }, DetailLoad.album(f.spotify, BrowseItem("album", "wb", "spotify:album:wb", "")).map { it.id })
    }

    @Test fun aLongShowHasAllItsEpisodes() {
        val f = Fixtures("long4")
        f.longList("/shows/sh/episodes", (1..101).map { JSONObject().put("type", "episode").put("id", "e$it").put("uri", "spotify:episode:e$it").put("name", "$it 화") }) { it }
        assertEquals(101, DetailLoad.tracks(f.spotify, BrowseItem("show", "sh", "spotify:show:sh", "")).size)
    }

    /** Someone else's playlist is the web player's to read, its later pages too (API diet A11). */
    @Test fun someoneElsesPlaylistGoesOnFromTheWebPlayerOnly() {
        val f = Fixtures("long5")
        f.ok("/me", """{"id":"me","display_name":"M"}""")
        f.spotify.get("/me")
        val pages = Fixtures("long5_pages").also { it.longList("/playlists/q/items", longSongs("q", 120)) }.answers
        f.ok("/playlists/q", Fixtures.playlist("q", "남의 목록").put("owner", JSONObject().put("id", "else").put("display_name", "X")).put("items", JSONObject().put("total", 120)).toString())
        val asked = ArrayList<String>()
        f.spotify.web = object : WebCatalog {
            override fun handles(path: String) = path.startsWith("/playlists/q/items")
            override fun usable() = true
            override fun ask(path: String, quick: Boolean): JSONObject? { asked += path; return pages[path]?.let { JSONObject(it().body) } }
            override fun radio(seedUri: String): String? = null
        }
        val got = DetailLoad.tracks(f.spotify, BrowseItem("playlist", "q", "spotify:playlist:q", ""))
        assertEquals((1..120).map { "q-$it" }, got.map { it.id })
        assertEquals("each page once: $asked", 3, asked.size)
        assertTrue("the developer API is not asked for its songs: ${f.sent}", f.sent.none { it.contains("/playlists/q/items") })
    }

    /** All the songs, or none and why: 50 of 120 never pass for the whole playlist. */
    @Test fun aPageThatDoesNotComeIsNotTheListsEnd() {
        val f = Fixtures("long6")
        val p = f.longPlaylist("p", longSongs("s", 120))
        f.answers["/playlists/p/items?offset=50&limit=50"] = { HttpResponse(404, """{"error":{"status":404,"message":"gone"}}""") }
        try { val n = DetailLoad.tracks(f.spotify, p).size; fail("$n songs given as all of them") } catch (e: com.oneuibook.siren.next.spotify.ApiError) { assertEquals(404, e.code) }
    }

    @Test fun theQueueStandInFindsASongOfALaterPage() {
        val f = Fixtures("long7")
        f.longPlaylist("p", longSongs("s", 400))
        // (at the first page's end the next page's songs follow)
        assertEquals((49..83).map { "s-$it" }, ContextQueue.after(f.spotify, "spotify:playlist:p", "s-48")!!.map { it.id })
        assertEquals((71..105).map { "s-$it" }, ContextQueue.after(f.spotify, "spotify:playlist:p", "s-70")!!.map { it.id })
        // (not the whole of a long list for a song that is not among the first of it: three pages in all were asked)
        assertEquals(null, ContextQueue.after(f.spotify, "spotify:playlist:p", "s-390"))
        assertEquals(3, f.sent.count { it.startsWith("GET /playlists") })
    }
}
