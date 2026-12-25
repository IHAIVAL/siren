package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.keep.ArtistAhead
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.spotify.SpotifyOpenMap
import com.oneuibook.siren.next.spotify.WebAnswers
import com.oneuibook.siren.next.spotify.WebCatalog
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 0.0.17 b67 "앨범 또 왜 안뜨냐" (Vaundy: the album rail had one live album, strobo and replica missing): the artist page
 * asked the web player one kind at a time, and each answer was the newest 10 releases of any kind. A1 the whole list read
 * page by page and split by kind; A2 an answer for one kind holds only that kind; A3 the developer API one kind at a
 * time when the web player cannot answer; A4 the kept lists asked again once.
 */
@RunWith(RobolectricTestRunner::class)
class ArtistReleasesTest {
    private val vaundy = "1EowJ1WwkMzkCkRomFhui7"

    /** A Vaundy-like discography, newest first: [n] releases, mostly singles, with albums deep in the list. */
    private val kinds: List<Triple<String, String, String>> = (0 until 60).map { i ->
        val type = when (i) {
            3 -> "ALBUM"          // the live album, the only one among the newest 10
            12, 40, 55 -> "ALBUM" // replica, strobo, a first album past the first page of 50
            20 -> "EP"
            30 -> "COMPILATION"
            else -> "SINGLE"
        }
        val name = when (i) { 3 -> "DOME TOUR (Live)"; 12 -> "replica"; 40 -> "strobo"; 55 -> "first"; else -> "release $i" }
        Triple(name, type, "%04d-%02d-%02d".format(2026 - i / 12, 12 - i % 12, 1))
    }

    /** The web player's own answer (queryArtistDiscographyAll) for [offset]..[offset]+[limit]. */
    private fun raw(offset: Int, limit: Int): JSONObject {
        val items = JSONArray()
        for (i in offset until minOf(kinds.size, offset + limit)) {
            val (name, type, date) = kinds[i]
            val id = "r" + i.toString().padStart(21, '0')
            items.put(JSONObject().put("releases", JSONObject().put("items", JSONArray().put(JSONObject()
                .put("id", id).put("uri", "spotify:album:$id").put("name", name).put("type", type)
                .put("date", JSONObject().put("isoString", date + "T00:00:00Z").put("precision", "DAY"))
                .put("coverArt", JSONObject().put("sources", JSONArray().put(JSONObject().put("url", "https://i.scdn.co/image/$id").put("width", 300).put("height", 300))))
                .put("tracks", JSONObject().put("totalCount", 1))))))
        }
        return JSONObject().put("data", JSONObject().put("artistUnion", JSONObject().put("discography",
            JSONObject().put("all", JSONObject().put("totalCount", kinds.size).put("items", items)))))
    }

    private fun names(page: JSONObject): List<String> {
        val a = page.getJSONArray("items")
        return (0 until a.length()).map { a.getJSONObject(it).getString("name") }
    }

    private fun groups(page: JSONObject): Set<String> {
        val a = page.getJSONArray("items")
        return (0 until a.length()).map { a.getJSONObject(it).getString("album_group") }.toSet()
    }

    // ---------------------------------------------------------------- A2: the web player's plan and answer

    @Test fun oneKindIsLookedForInTheNewest50AndTheWholeListPageByPage() {
        val one = SpotifyOpenMap.plan("/artists/$vaundy/albums?include_groups=album&limit=10")!!.queries.first()
        assertEquals("queryArtistDiscographyAll", one.op)
        assertEquals(0, one.vars.getInt("offset"))
        assertEquals(50, one.vars.getInt("limit"))
        val page2 = SpotifyOpenMap.plan(ArtistLoad.allPath(vaundy, 50))!!.queries.first()
        assertEquals(50, page2.vars.getInt("offset"))
        assertEquals(50, page2.vars.getInt("limit"))
        assertFalse("appears-on is not an own kind", SpotifyOpenMap.plan("/artists/$vaundy/albums?include_groups=appears_on")!!.queries.first().op == "queryArtistDiscographyAll")
    }

    @Test fun anAnswerForOneKindHoldsOnlyThatKind() {
        val albums = WebAnswers.releases(listOf(raw(0, 50)), vaundy, 10, 0, setOf("album"))
        assertEquals(listOf("DOME TOUR (Live)", "replica", "strobo"), names(albums))
        assertEquals(setOf("album"), groups(albums))
        val singles = WebAnswers.releases(listOf(raw(0, 50)), vaundy, 10, 0, setOf("single"))
        assertEquals(10, names(singles).size)
        assertEquals(setOf("single"), groups(singles))
        assertTrue("more singles past the page", !singles.isNull("next"))
        assertEquals(listOf("release 30"), names(WebAnswers.releases(listOf(raw(0, 50)), vaundy, 10, 0, setOf("compilation"))))
        // the web player's real answer (Radiohead, saved on CI 2026-12-02): singles and EPs only, all fourteen of them
        val real = JSONObject(javaClass.classLoader!!.getResource("spotify-open/queryArtistDiscographyAll.json").readText())
        val rs = WebAnswers.releases(listOf(real), "4Z8W4fKeB5YxbusRsdQVPb", 50, 0, setOf("single"))
        assertEquals(setOf("single"), groups(rs))
        assertEquals(14, rs.getJSONArray("items").length())
    }

    @Test fun everyKindAskedIsThePageAsGiven() {
        val p = WebAnswers.releases(listOf(raw(0, 50)), vaundy, 50, 0, setOf("album", "single", "compilation"))
        assertEquals(50, p.getJSONArray("items").length())
        assertEquals(60, p.getInt("total"))
        assertFalse(p.isNull("next"))
        // the old default (albums and singles, as home and explore ask) leaves the compilation out
        val two = WebAnswers.releases(listOf(raw(0, 50)), vaundy, 50, 0, setOf("album", "single"))
        assertFalse("release 30" in names(two))
        assertEquals(49, two.getJSONArray("items").length())
    }

    // ---------------------------------------------------------------- A1 / A3: what the artist page gets

    /** A made-up web player answering the whole list's pages; counts what it was asked. */
    private inner class Web : WebCatalog {
        var on = true
        val asked = ArrayList<String>()
        override fun handles(path: String) = on && SpotifyOpenMap.handles(path)
        override fun usable() = on
        override fun ask(path: String, quick: Boolean): JSONObject? {
            asked += path
            for (off in listOf(0, 50)) if (path == ArtistLoad.allPath(vaundy, off))
                return WebAnswers.releases(listOf(raw(off, 50)), vaundy, 50, off)
            return null
        }
        override fun radio(seedUri: String): String? = null
    }

    private fun vaundyItem() = Items.of(JSONArray().put(Fixtures.artist(vaundy, "Vaundy"))).first()

    @Test fun theAlbumsPastTheNewestTenAreOnTheArtistPage() {
        val f = Fixtures("artist_releases_web")
        val web = Web()
        f.spotify.web = web
        val l = ArtistLoad.releases(f.spotify, vaundyItem())
        val albums = l.filter { ArtistLoad.bucket(it) == 0 }.map { it.title }
        assertEquals("every album, the newest first", listOf("DOME TOUR (Live)", "replica", "strobo", "first"), albums)
        assertEquals(1, l.count { ArtistLoad.bucket(it) == 3 })
        assertEquals("singles and the EP", 60 - 4 - 1, l.count { ArtistLoad.bucket(it) == 1 })
        assertEquals("two pages of the whole list", listOf(ArtistLoad.allPath(vaundy, 0), ArtistLoad.allPath(vaundy, 50)), web.asked)
        assertTrue("nothing asked of the developer API: ${f.sent}", f.sent.none { it.contains("/albums") })
        assertTrue(ArtistLoad.last, ArtistLoad.last.startsWith("all 60 (albums 4, singles/EPs 55, compilations 1), from web"))
        // kept: the page opened again asks nothing
        web.asked.clear()
        assertEquals(l, ArtistLoad.releases(f.spotify, vaundyItem()))
        assertTrue(web.asked.isEmpty())
    }

    @Test fun withoutTheWebPlayerTheDeveloperApiIsAskedOneKindAtATime() {
        val f = Fixtures("artist_releases_api")
        f.spotify.web = Web().apply { on = false }
        for (g in listOf("album", "single", "compilation"))
            f.ok(ArtistLoad.kindPath(vaundy, g), Fixtures.page(Fixtures.album("x$g", "Vaundy $g", "Vaundy", g)))
        val l = ArtistLoad.releases(f.spotify, vaundyItem())
        assertEquals(listOf(0, 1, 3), l.map { ArtistLoad.bucket(it) }.sorted())
        assertEquals(3, f.sent.count { it.contains("/albums?include_groups=") })
        assertTrue(f.sent.none { it.contains("include_groups=album,single,compilation") })
        assertTrue(ArtistLoad.last, ArtistLoad.last.endsWith("from api"))
    }

    /** The audit's BROWSE1-4: nothing answered is an error the page can tell; an answer with nothing in it is not. */
    @Test fun nothingAnsweredIsNotAnArtistWithNothing() {
        val f = Fixtures("artist_unanswered")
        f.spotify.web = Web().apply { on = false }
        assertTrue(runCatching { ArtistLoad.top(f.spotify, vaundyItem()) }.isFailure)
        assertTrue(runCatching { ArtistLoad.releases(f.spotify, vaundyItem()) }.isFailure)
        // (one kind of three came: what there is)
        val g = Fixtures("artist_answered").also { it.spotify.web = Web().apply { on = false } }
        for (k in listOf("album", "compilation")) g.answers[ArtistLoad.kindPath(vaundy, k)] = { com.oneuibook.siren.next.spotify.HttpResponse(500, "{}") }
        g.ok(ArtistLoad.kindPath(vaundy, "single"), Fixtures.page(Fixtures.album("s1", "Vaundy single", "Vaundy", "single")))
        assertEquals(listOf("Vaundy single"), ArtistLoad.releases(g.spotify, vaundyItem()).map { it.title })
        // (an app Spotify gives no top songs to: the search's, none here)
        g.ok(SpotifyBrowse.searchPath("track", "artist:\"Vaundy\""), "{\"tracks\":" + Fixtures.page() + "}")
        assertEquals(emptyList<BrowseItem>(), ArtistLoad.top(g.spotify, vaundyItem()))
    }

    // ---------------------------------------------------------------- A4

    @Test fun theListsKeptBeforeTheFixAreAskedAgainOnce() {
        val f = Fixtures("artist_releases_reset")
        val path = ArtistLoad.kindPath("a1", "album")
        f.ok(path, Fixtures.page(Fixtures.album("x", "IVE album", "IVE")))
        f.spotify.get(path)
        f.spotify.get(path)
        assertEquals(1, f.sent.count { it.endsWith(path) })
        assertTrue(ArtistAhead.forgetOldReleases(f.prefs, f.spotify))
        assertNotNull(f.spotify.get(path))
        assertEquals("asked again after the update", 2, f.sent.count { it.endsWith(path) })
        assertFalse("once", ArtistAhead.forgetOldReleases(f.prefs, f.spotify))
        f.spotify.get(path)
        assertEquals(2, f.sent.count { it.endsWith(path) })
    }

    @Test fun myArtistsPinTheWholeListToo() {
        val p = ArtistLoad.paths(vaundy)
        assertTrue(ArtistLoad.allPath(vaundy, 0) in p)
        assertTrue(ArtistLoad.allPath(vaundy, 150) in p)
        assertTrue(p.all { ArtistLoad.artistOf(it) == vaundy })
    }
}
