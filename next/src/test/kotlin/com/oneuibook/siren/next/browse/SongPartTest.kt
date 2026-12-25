package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.SpotifyApi
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** A long list read page by page ([SongPart], [SongList]): what is asked, and what happens where a page does not come. */
@RunWith(RobolectricTestRunner::class)
class SongPartTest {
    private fun until(done: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000
        while (!done()) { check(System.nanoTime() < end) { "still waiting" }; Thread.sleep(5); ShadowLooper.idleMainLooper(5, TimeUnit.MILLISECONDS) }
    }

    @Test fun theFirstPageIsNotTheWhole() {
        val f = Fixtures("part1")
        val p = DetailLoad.first(f.spotify, f.longPlaylist("p", longSongs("s", 120)))
        assertEquals(50, p.songs.size); assertEquals(120, p.total); assertFalse(p.whole)
        val q = p.more()
        assertEquals(100, q.songs.size); assertFalse(q.whole); assertTrue(q.goesOn(p)); assertFalse(p.goesOn(q))
        assertTrue(q.more().whole)
        assertEquals("a short list asks nothing more", true, DetailLoad.first(f.spotify, f.longPlaylist("k", longSongs("k", 50))).whole)
    }

    /** A page that names itself, or a list that never ends, is given up, not asked for good. */
    @Test fun aListThatGoesRoundIsGivenUp() {
        val f = Fixtures("part2")
        fun page(next: String) = JSONObject().put("items", JSONArray().put(JSONObject().put("item", Fixtures.track("x", "x", "y")))).put("total", 100_000).put("next", SpotifyApi.API + next)
        f.ok("/playlists/r", Fixtures.playlist("r", "R").put("items", page("/playlists/r/items?offset=1&limit=50")).toString())
        f.ok("/playlists/r/items?offset=1&limit=50", page("/playlists/r/items?offset=1&limit=50").toString())
        val r = BrowseItem("playlist", "r", "spotify:playlist:r", "")
        assertTrue(runCatching { DetailLoad.tracks(f.spotify, r) }.isFailure)
        assertEquals(2, f.sent.count { it.startsWith("GET /playlists/r") })
        var n = 0
        fun round(): SongPart = SongPart(listOf(r), "/a/${n % 2}", -1, 1) { n++; SongPart(listOf(r), "/a/${n % 2}") }
        assertTrue(runCatching { round().all() }.isFailure)
        assertTrue("asked $n times", n < SongPart.MAX_PAGES)
    }

    @Test fun aShuffleIsOfTheWholeListAndNoLongerThanSpotifyTakes() {
        val l = (1..1200).map { BrowseItem("track", "$it", "spotify:track:$it", "") }
        val s = SongPart.shuffled(l)
        assertEquals(SongPart.SHUFFLED, s.size); assertEquals("none twice", s.size, s.toSet().size)
        assertTrue("from the end of the list too", s.any { it.substringAfterLast(':').toInt() > 1000 })
        assertEquals(60, SongPart.shuffled(l.take(60)).size)
    }

    @Test fun allTheSongsAreGivenOnceTheyAreRead() {
        val f = Fixtures("part3")
        val first = DetailLoad.first(f.spotify, f.longPlaylist("p", longSongs("s", 120)))
        val l = SongList(f.model).also { it.first = first }
        var got: List<BrowseItem>? = null; var also = 0
        l.all { got = it }; l.all { also = it.size }
        assertEquals("it says that it is reading", R.string.loading, f.model.menu.notice)
        until { got != null && also > 0 }
        assertEquals((1..120).map { "s-$it" }, got!!.map { it.id }); assertEquals(120, also)
        assertEquals("two that wait read it once", 3, f.sent.count { it.startsWith("GET /playlists/p") })
        assertTrue(l.from(first).whole)
    }

    @Test fun whereThePageDoesNotComeNothingIsDoneWithAPart() {
        val f = Fixtures("part4")
        val p = f.longPlaylist("p", longSongs("s", 120))
        val there = f.answers["/playlists/p/items?offset=100&limit=50"]!!
        f.answers["/playlists/p/items?offset=100&limit=50"] = { HttpResponse(404, """{"error":{"status":404,"message":"gone"}}""") }
        val first = DetailLoad.first(f.spotify, p)
        val l = SongList(f.model).also { it.first = first }
        var got: List<BrowseItem>? = null
        l.all { got = it }
        until { l.failed != null }
        assertNull("nothing played or added from 100 of 120", got)
        assertEquals(R.string.load_failed, f.model.menu.notice)
        assertEquals("what came stays", 100, l.from(first).songs.size)
        assertFalse(l.from(first).whole)
        // (asked again)
        f.answers["/playlists/p/items?offset=100&limit=50"] = there
        l.all { got = it }
        until { got != null }
        assertEquals(120, got!!.size); assertNull(l.failed)
    }

    @Test fun aListThatChangedIsReadFromItsNewStart() {
        val f = Fixtures("part5")
        val first = DetailLoad.first(f.spotify, f.longPlaylist("p", longSongs("s", 120)))
        val l = SongList(f.model).also { it.first = first }
        l.more(); until { l.from(first).songs.size == 100 }
        val other = Fixtures("part5b").let { g -> DetailLoad.first(g.spotify, g.longPlaylist("p", longSongs("n", 1) + longSongs("s", 120))) }
        l.first = other
        assertEquals(50, l.from(other).songs.size)
        assertNotNull(l.from(other).next)
    }

    /** The pickers say it when the rest of the playlists did not come (audit BROWSE1-5). */
    @Test fun aPickerKnowsThatPlaylistsAreMissing() {
        val f = Fixtures("part6")
        f.longList("/me/playlists", (1..70).map { Fixtures.playlist("p$it", "목록 $it") }) { it }
        assertTrue(f.model.menu.ownPlaylists().whole)
        val g = Fixtures("part7")
        g.longList("/me/playlists", (1..70).map { Fixtures.playlist("p$it", "목록 $it") }) { it }
        g.answers.remove("/me/playlists?offset=50&limit=50")
        val some = g.model.menu.ownPlaylists()
        assertEquals(50, some.size); assertFalse(some.whole)
    }

    /** Audit SRCA-1: 25 of an album's 60 songs are not told as the album. */
    @Test fun aYouTubeMusicAlbumWithoutItsRestSaysSo() {
        fun load(rest: Boolean) = YtmPages.load(com.oneuibook.siren.next.ytm.Ytm.item(com.oneuibook.siren.next.ytm.YtmItem(com.oneuibook.siren.next.ytm.YtmKind.ALBUM, "MPREb_LILAC", "LILAC")),
            com.oneuibook.siren.next.ytm.YtmCatalog(LongYtmAlbum(60, rest), "ko", "KR"))
        try {
            load(false).let { assertEquals(25, it.songs.size); assertFalse(it.whole) }
            YtmPages.clear()
            load(true).let { assertEquals(60, it.songs.size); assertTrue(it.whole) }
        } finally { YtmPages.clear() }
    }
}
