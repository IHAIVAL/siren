package com.oneuibook.siren.next.preview

import android.os.Looper
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.RecapStore
import com.oneuibook.siren.next.browse.SpotifyHome
import com.oneuibook.siren.next.browse.UnifiedHomeRig
import com.oneuibook.siren.next.browse.UnifiedPicks
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.preview.PreviewSong.Why
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.WebCatalog
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ytm.Ytm
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.File

/** Which songs the preview feed brings, and what it asks for them (docs/PREVIEW_FEED_PLAN.md 1.2 and 3). */
@RunWith(RobolectricTestRunner::class)
class PreviewPicksTest {
    private val rigs = ArrayList<UnifiedHomeRig>()
    private fun rig(name: String, ytm: Boolean = false, spotify: Boolean = true) = UnifiedHomeRig(name, ytm, spotify = spotify).also { rigs += it; it.m.local?.load(); shadowOf(Looper.getMainLooper()).idle() }
    @After fun close() { rigs.forEach { it.close() }; RecapStore.now = System::currentTimeMillis }

    private val now = java.util.Calendar.getInstance().apply { set(2026, 11, 23, 21, 0, 0) }.timeInMillis
    private fun UnifiedHomeRig.played(id: String, title: String, artist: String, times: Int = 1, daysAgo: Int = 2) = repeat(times) {
        RecapStore.record(f.ctx, Track(TrackId(id), title, artist, "Album", 200_000, "https://i/$title"), now - daysAgo * 86_400_000L)
    }

    /** Spotify's web player: Discover Weekly, Release Radar and four Daily Mixes, each with ten songs, and any song's radio. */
    private class Web : WebCatalog {
        val asked = java.util.Collections.synchronizedList(ArrayList<String>())
        private val made = listOf("37i9dQZF1E351" to "Daily Mix 1", "37i9dQZF1E352" to "Daily Mix 2", "37i9dQZEVXcA" to "새 위클리 추천곡", "37i9dQZF1E353" to "Daily Mix 3", "37i9dQZEVXbB" to "신곡 레이더", "37i9dQZF1E354" to "Daily Mix 4")
        override fun handles(path: String) = path == SpotifyHome.PATH || path == SpotifyHome.MADE || path.startsWith("/playlists/")
        override fun usable() = true
        override fun radio(seedUri: String): String { asked += "radio $seedUri"; return "radio" + seedUri.substringAfterLast(':') }
        override fun ask(path: String, quick: Boolean): JSONObject? {
            asked += path
            if (path == SpotifyHome.MADE) return JSONObject().put("made", JSONObject().put("items", JSONArray(made.map { (id, name) -> Fixtures.playlist(id, name, "Spotify") })))
                .put("again", JSONObject().put("items", JSONArray())).put("lists", JSONObject().put("items", JSONArray()))
            val id = path.removePrefix("/playlists/").substringBefore('/').takeIf { path.startsWith("/playlists/") } ?: return null
            // (a song all the lists have; the rest are each list's own)
            val songs = listOf(Fixtures.track("same", "In every list", "Everyone")) + (1..10).map { Fixtures.track("$id-$it", "$id song $it", "Singer $it") }
            return JSONObject().put("items", JSONArray(songs.map { JSONObject().put("track", it) })).put("total", songs.size)
        }
    }

    private fun picks(r: UnifiedHomeRig, name: String) = PreviewKeep(File(r.f.ctx.filesDir, name).apply { deleteRecursively() }).let { PreviewPicks(r.m, r.f.ctx, it) to it }

    @Test fun spotifysSongsComeFromTheWebPlayerAloneAndNotTheDeveloperApi() {
        val r = rig("pp_web"); val web = Web(); r.f.spotify.web = web
        RecapStore.now = { now }
        r.played("spotify:loved", "Loved song", "Vaundy", 9)
        r.m.checks.value // (the liked songs' own list is another matter)
        r.f.sent.clear()
        val (p, _) = picks(r, "pp_web")
        val l = p.read(UnifiedPicks.day())
        assertEquals("nothing asked of the developer API", emptyList<String>(), r.f.sent.toList())
        assertTrue("a few questions to the web player: ${web.asked}", web.asked.size <= 8)
        assertEquals(PreviewPicks.SONGS, l.size)
        assertEquals("each once", l.size, l.map { it.key }.toSet().size)
        assertEquals("the song all have comes once", 1, l.count { it.item.title == "In every list" })
        val from = l.map { it.why to it.name }.toSet()
        assertTrue("$from", from.containsAll(listOf(Why.LIST to "새 위클리 추천곡", Why.LIST to "신곡 레이더", Why.RADIO to "Loved song")))
        assertEquals("three lists and one radio", 4, from.size)
        assertEquals("one of each in turn, after the one they share", 4, l.drop(1).take(4).map { it.name }.toSet().size)
    }

    @Test fun whatWasHeardLikedShownOrHiddenDoesNotCome() {
        val r = rig("pp_not"); r.f.spotify.web = Web()
        RecapStore.now = { now }
        val (p, keep) = picks(r, "pp_not")
        val day = UnifiedPicks.day()
        val all = p.read(day)
        val (a, b, c) = all; val (d, e) = all.drop(3)
        r.played("spotify:" + a.item.id, a.item.title, a.item.artistName)
        r.played("ytm:VAUNDY00001", b.item.title, b.item.artistName) // (heard on the other service)
        r.m.playlists!!.toggleLiked(Entry.fromItem(c.item)); shadowOf(Looper.getMainLooper()).idle()
        keep.saw(d, day - 3); keep.hide(e)
        val then = p.read(day)
        for (x in listOf(a, b, c, d, e)) assertFalse("${x.item.title}", then.any { it.key == x.key })
        assertTrue("the others are as before", then.map { it.key }.containsAll(all.drop(5).map { it.key }.take(15)))
        // (two weeks later one that was only shown may come again; the hidden one not)
        assertTrue(keep.wasSeen(d.key, day + 10)); assertFalse(keep.wasSeen(d.key, day + PreviewKeep.SEEN_DAYS - 3))
        assertTrue(keep.isHidden(e.item))
        // (the same day's next songs are none of those there)
        val more = p.read(day, then, round = 1)
        assertTrue(more.isNotEmpty() && more.none { m -> then.any { it.key == m.key } })
    }

    @Test fun youTubeMusicsSongsComeFromItsMixesAndRadios() {
        val r = rig("pp_ytm", ytm = true, spotify = false)
        RecapStore.now = { now }
        r.played("ytm:ABCDEFGHIJK", "怪獣の花唄", "Vaundy", 5)
        val home = Ytm.http
        val asked = ArrayList<String>()
        Ytm.http = Http { m, url, h, body ->
            val o = JSONObject(body ?: "{}")
            if (url.contains("/next")) { asked += "radio " + o.optString("videoId"); HttpResponse(200, res("next_radio.json")) }
            else if (o.optString("browseId").startsWith("VL")) { asked += o.optString("browseId"); HttpResponse(200, res("playlist_songs.json")) }
            else home.request(m, url, h, body)
        }
        val (p, _) = picks(r, "pp_ytm")
        val l = p.read(UnifiedPicks.day())
        assertTrue("$asked", asked.count { it.startsWith("VL") } in 1..PreviewPicks.LISTS)
        assertEquals(listOf("radio ABCDEFGHIJK"), asked.filter { it.startsWith("radio") })
        assertTrue(l.isNotEmpty() && l.all { it.source == Source.YTM })
        assertEquals(setOf(Why.LIST, Why.RADIO), l.map { it.why }.toSet())
        assertEquals("怪獣の花唄", l.first { it.why == Why.RADIO }.name)
        assertEquals("Spotify is asked nothing", emptyList<String>(), r.f.sent.toList())
    }

    @Test fun ownFilesComeOnlyWhenNoServiceHasAnything() {
        val r = rig("pp_mine", spotify = false)
        RecapStore.now = { now }
        r.played("local:1", "踊り子", "Vaundy", 3, daysAgo = 2)
        r.played("local:2", "밤양갱", "비비", 3, daysAgo = 90)
        val (p, _) = picks(r, "pp_mine")
        val l = p.read(UnifiedPicks.day())
        assertEquals("not heard for two months, or never", setOf("밤양갱", "Solo"), l.map { it.item.title }.toSet())
        assertTrue(l.all { it.why == Why.MINE && it.source == Source.LOCAL })
        r.m.pickMode(BrowseMode.SPOTIFY)
        assertEquals("not in Spotify's own mode", emptyList<PreviewSong>(), p.read(UnifiedPicks.day()))
    }

    @Test fun theDaysSongsAreKeptForWhoeverTheyAre() {
        val dir = File(rig("pp_keep").f.ctx.filesDir, "pp_keep").apply { deleteRecursively() }
        val s = PreviewSong(BrowseItem("track", "t9", "spotify:track:t9", "밤양갱 \"live\"", "비비", null, durationMs = 201_000, artistName = "비비"), Why.RADIO, "잠이 오질 않네요")
        PreviewKeep(dir).keep("a", 20_000, listOf(s))
        val k = PreviewKeep(dir)
        assertEquals(listOf(s), k.songs("a", 20_000))
        assertEquals("another day", emptyList<PreviewSong>(), k.songs("a", 20_001))
        assertEquals("another account or mode", emptyList<PreviewSong>(), k.songs("b", 20_000))
        File(dir, "songs.json").writeText("{ not json")
        assertEquals("a broken file is none", emptyList<PreviewSong>(), k.songs("a", 20_000))
        assertNull(PreviewSong.of(JSONObject("{}")))
    }

    private fun res(name: String) = javaClass.classLoader!!.getResourceAsStream("ytm/$name")!!.use { it.readBytes().toString(Charsets.UTF_8) }
}
