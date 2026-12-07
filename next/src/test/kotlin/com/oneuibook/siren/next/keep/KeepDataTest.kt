package com.oneuibook.siren.next.keep

import com.oneuibook.siren.next.browse.ArtistArt
import com.oneuibook.siren.next.browse.ArtistLoad
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** ARTIST_PAGE_PLAN A6 (K3 colours kept) and A7 (K5 pinned page answers, K6 my artists made ready ahead). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class KeepDataTest {
    private val net = ArtistArt.net
    private val fetch = Images.fetch
    @After fun back() { ArtistArt.net = net; Images.fetch = fetch }

    @Test fun coloursAreKeptForTheLast2000PicturesAndComeBack() {
        val f = Fixtures("colours")
        val file = File(f.ctx.filesDir, "kd_colours.json").apply { delete() }
        val k = ColourKeep(file)
        for (i in 0..ColourKeep.MAX) k.put("https://i.scdn.co/image/$i", intArrayOf(i, i + 1, i + 2))
        assertNull(k.get("https://i.scdn.co/image/0"))
        assertArrayEquals(intArrayOf(1, 2, 3), k.get("https://i.scdn.co/image/1"))
        assertEquals(ColourKeep.MAX, k.size())
        // used again: the newest, so not the next to go
        k.get("https://i.scdn.co/image/1"); k.put("https://x/new", intArrayOf(7))
        assertNotNull(k.get("https://i.scdn.co/image/1")); assertNull(k.get("https://i.scdn.co/image/2"))
        k.flush()
        val again = ColourKeep(file)
        assertArrayEquals(intArrayOf(7), again.get("https://x/new"))
        assertEquals(ColourKeep.MAX, again.size())
    }

    private fun pinned(name: String, on: Boolean): Pair<Fixtures, File> {
        val f = Fixtures(name)
        f.library()
        val pins = File(f.ctx.filesDir, "$name-pins").apply { deleteRecursively() }
        if (on) { f.spotify.pinDir = pins; f.spotify.pinned = { p -> ArtistLoad.artistOf(p) == "a1" } }
        return f to pins
    }

    @Test fun mineArtistPagesOpenFromThePinnedCopyWhenTheCacheIsGoneWithTheSameRequests() {
        val paths = ArtistLoad.paths("a1").filter { !it.endsWith("/overview") }
        val (on, pins) = pinned("pin_on", true)
        val (off, _) = pinned("pin_off", false)
        for (fx in listOf(on, off)) for (p in paths) runCatching { fx.spotify.get(p) }
        assertEquals("pinning sends nothing more", off.sent, on.sent)
        assertTrue(pins.listFiles()!!.size >= 3)
        // the cache cleared (and a new start): the page's answers still there, without asking
        on.dir.deleteRecursively()
        val fresh = SpotifyBrowse(on.api, on.dir) { on.clock }.apply { pinDir = pins; pinned = { p -> ArtistLoad.artistOf(p) == "a1" } }
        val sent = on.sent.size
        assertEquals("IVE", fresh.fromSaved { fresh.get("/artists/a1") }.optString("name"))
        assertEquals("IVE", fresh.get("/artists/a1").optString("name"))
        assertEquals("nothing asked", sent, on.sent.size)
        // past the cache's 30 days the pinned copy still opens the page (offline), and freshness rules still ask
        on.clock += 40L * 24 * 3600 * 1000
        val later = SpotifyBrowse(on.api, on.dir) { on.clock }.apply { pinDir = pins; pinned = { p -> ArtistLoad.artistOf(p) == "a1" } }
        assertNotNull(later.fromSaved { later.get("/artists/a1/top-tracks?market=from_token") })
        // no longer mine: gone
        for (p in paths) later.unpin(p)
        val gone = SpotifyBrowse(on.api, File(on.dir.path + "-empty")) { on.clock }.apply { pinDir = pins }
        assertNull(runCatching { gone.fromSaved { gone.get("/artists/a1") } }.getOrNull())
    }

    @Test fun myArtistsAreFollowedThenLikedSongsArtistsEachOnceWithTheirTitles() {
        fun tr(name: String, artist: String, id: String) = JSONObject().put("name", name).put("album", JSONObject().put("name", "$name LP"))
            .put("artists", JSONArray().put(JSONObject().put("id", id).put("name", artist)))
        val liked = listOf(tr("Supernova Love", "IVE", "a1"), tr("怪獣の花唄", "Vaundy", "v1"), tr("Baddie", "IVE", "a1"))
        val followed = JSONObject().put("artists", JSONObject().put("items", JSONArray().put(Fixtures.artist("a3", "NewJeans")).put(Fixtures.artist("a1", "IVE"))))
        val l = ArtistAhead.mine(liked, followed)
        assertEquals(listOf("a3", "a1", "v1"), l.map { it.id })
        assertEquals(listOf("Supernova Love", "Supernova Love LP", "Baddie", "Baddie LP"), l[1].titles)
        assertEquals("https://i.scdn.co/image/a3", l[0].photo)
        assertNull(l[2].photo)
    }

    @Test fun aRunKeepsMyArtistsWithoutAskingSpotify() {
        val f = Fixtures("ahead")
        f.library()
        Images.fetch = Fixtures::fakeImage
        Images.dir = null
        val pins = File(f.ctx.filesDir, "ahead-pins").apply { deleteRecursively() }
        val keep = ArtistKeep(File(f.ctx.filesDir, "ahead-keep").apply { deleteRecursively() }, File(f.ctx.cacheDir, "ahead-keep").apply { deleteRecursively() }, { f.clock })
        f.spotify.pinDir = pins; f.spotify.pinned = { p -> ArtistLoad.artistOf(p)?.let { keep.isMine(it) } == true }
        // what the app had read before: the followed list and IVE's page
        f.spotify.get(ArtistAhead.FOLLOWED)
        for (p in ArtistLoad.paths("a1").filter { !it.endsWith("/overview") }) runCatching { f.spotify.get(p) }
        val liked = File(f.ctx.filesDir, "ahead-liked.json")
        liked.writeText(JSONObject().put("tracks", JSONArray().put(Fixtures.track("t9", "Supernova Love", "IVE").put("artists",
            JSONArray().put(JSONObject().put("id", "a1").put("name", "IVE"))))).toString())
        val asked = ArrayList<String>()
        ArtistArt.net = ArtistArt.Net { url, _ -> asked += url; ArtistArt.Got(404, null) }
        val sent = f.sent.size
        val slept = ArrayList<Long>()
        ArtistAhead.run(keep, f.spotify, liked, apple = true, cancelled = { false }, sleep = { slept += it }, now = { f.clock })
        assertEquals("nothing asked of Spotify", sent, f.sent.size)
        assertEquals(listOf("a1", "a2", "a3"), keep.mineIds())
        assertEquals(3, ArtistAhead.total)
        assertEquals("one artist a second", List(3) { ArtistAhead.GAP_MS }, slept)
        val r = keep.get("a1")!!
        assertEquals("https://i.scdn.co/image/a1", r.spotUrl)
        assertTrue(r.spotBg != 0 && r.spotThumb.isNotEmpty())
        assertNotNull(keep.file("a1", ArtistKeep.SPOT))
        assertTrue("IVE's page answers pinned", pins.listFiles()!!.size >= 3)
        // Apple could not answer (404 here): asked with IVE's titles, not a "none", asked again next run
        assertTrue(asked.any { it.contains("term=IVE") })
        assertEquals(0L, r.appleAt)
        // a second run with nothing due asks no one
        asked.clear(); slept.clear()
        ArtistArt.net = ArtistArt.Net { url, _ -> asked += url; ArtistArt.Got(200, """{"results":[]}""".toByteArray()) }
        ArtistAhead.run(keep, f.spotify, liked, apple = true, cancelled = { false }, sleep = { slept += it }, now = { f.clock })
        // (Apple answered with no such artist: a "none", 14 days)
        assertTrue(keep.get("a1")!!.appleAt > 0 && !keep.get("a1")!!.found)
        asked.clear()
        ArtistAhead.run(keep, f.spotify, liked, apple = true, cancelled = { false }, sleep = { slept += it }, now = { f.clock })
        assertTrue("nothing due: $asked", asked.isEmpty())
    }
}
