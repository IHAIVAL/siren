package com.oneuibook.siren.next.ui

import android.database.MatrixCursor
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.local.PhoneLibrary
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.ui.SongInfoRig.Companion.FILE
import com.oneuibook.siren.next.ui.SongInfoRig.Companion.SONG
import com.oneuibook.siren.next.ui.SongInfoRig.Companion.SPOTIFY
import com.oneuibook.siren.next.ui.SongInfoRig.Companion.YTM
import com.oneuibook.siren.next.ytm.Ytm
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What the song info has for a song of each source, and what it asks for it (docs/UNIFIED_GAPS_PLAN.md 2; YouTube Music's answers are real ones of 12-23). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h2400dp-night-mdpi")
class SongInfoLoadTest {
    private lateinit var rig: SongInfoRig
    private val app get() = rig.app

    @Before fun up() { rig = SongInfoRig("info") }

    @After fun down() = rig.close()

    private fun load(t: Track): Pair<SongInfoLoad, SongCards> {
        rig.ytmAsked.clear(); rig.spotifyAsked.clear()
        val l = SongInfoLoad(app, app, t)
        runBlocking { l.run() }
        assertTrue(l.parts.value.done)
        return l to l.cards(l.parts.value)
    }

    private fun str(id: Int, vararg a: Any) = app.getString(id, *a)

    @Test fun aYouTubeMusicSongHasEveryCardAndAsksSpotifyNothing() {
        val (l, c) = load(YTM)
        // (the artist page kept with the tests is another artist's)
        assertEquals("Iyowa", c.artist!!.item.title)
        assertTrue(c.artist!!.line, "구독자" in c.artist!!.line)
        assertTrue(c.artist!!.about.length > 40)
        assertEquals("UC8_Ag6BVp43Vmrx6eillK9g", c.artist!!.item.id)
        assertEquals("the subscribe button's", false, c.artist!!.page!!.subscribed)
        assertEquals(3, c.credits.size)
        assertEquals(R.string.np_from_ytm, c.creditsFrom)
        assertEquals("the album its own page tells of", "怪獣の花唄", c.album!!.item.title)
        assertTrue(c.more.isNotEmpty() && c.more.none { it.id == c.album!!.item.id })
        assertTrue(c.details.toString(), c.details.any { it.first == str(R.string.np_detail_plays) && it.second == "3.8억회 재생" })
        assertTrue(c.details.any { it.first == str(R.string.np_file_length) && it.second == "3:45" })
        assertTrue(c.similar.size >= 3 && c.alike.isNotEmpty() && c.picks.isNotEmpty())
        assertTrue("no file behind it", c.file.isEmpty())
        assertEquals("one for the song, four for its pages", 5, rig.ytmAsked.size)
        assertEquals(emptyList<String>(), rig.spotifyAsked)
        assertEquals("nothing is looked for on the others by itself", listOf(Source.LOCAL), rig.looked.distinct())
        assertEquals(listOf(There.HERE, There.UNKNOWN, There.ABSENT), l.parts.value.places.map { it.there })
        // (opened again, a week long: what was told is kept)
        val again = load(YTM).second
        assertEquals(emptyList<String>(), rig.ytmAsked.toList())
        assertEquals(emptyList<String>(), rig.spotifyAsked)
        assertEquals(c.credits, again.credits)
        assertEquals(c.similar, again.similar)
        assertEquals(c.details, again.details)
    }

    @Test fun aFileIsFilledFromItsTagsAndFromTheSameSong() {
        rig.same["local:4" to Source.YTM] = "ytm:$SONG"
        app.library.gain = { if (it.trackId.value == "local:4") -6.02f else null }
        val (l, c) = load(FILE)
        assertEquals("the device's own artist page", "lartist:Vaundy", c.artist!!.item.uri)
        assertTrue("whose words they are", str(R.string.np_from_ytm) in c.artist!!.line)
        assertTrue("its picture is the artist's, not a cover", c.artist!!.item.image.orEmpty().startsWith("https://"))
        assertEquals("the tag's and YouTube Music's in one line", str(R.string.np_credit_composer) to "作曲者, Vaundy", c.credits.first())
        assertEquals("each role once", 3, c.credits.size)
        assertEquals(c.credits.size, c.credits.map { it.first }.distinct().size)
        assertEquals(R.string.np_from_tags_ytm, c.creditsFrom)
        assertEquals("lalbum:10", c.album!!.item.uri)
        val f = c.file.toMap()
        assertEquals("FLAC", f[str(R.string.np_file_format)])
        assertEquals("1,812 kbps", f[str(R.string.np_file_bitrate)])
        assertEquals("what ReplayGain does to it", "-6.0 dB", f[str(R.string.np_file_gain)])
        assertEquals("52.6 MB", f[str(R.string.np_file_size)])
        assertEquals("Music/Vaundy/strobo", f[str(R.string.np_file_place)])
        val d = c.details.toMap()
        assertEquals("2020", d[str(R.string.np_detail_release)])
        assertEquals("two of the album's songs are here", "9", d[str(R.string.np_detail_track)])
        assertEquals("J-Pop", d[str(R.string.np_detail_genre)])
        assertTrue("a file that is the same song goes before the stream", c.similar.none { it.uri == "content://media/external/audio/media/4" })
        assertEquals(listOf(Source.LOCAL to There.HERE, Source.SPOTIFY to There.UNKNOWN, Source.YTM to There.FOUND), l.parts.value.places.map { it.source to it.there })
        assertEquals(emptyList<String>(), rig.spotifyAsked)
    }

    /** No pair, or the switch off: the tags and the file, and nothing asked of anyone. */
    @Test fun aFileThatIsNowhereElseAsksNothing() {
        val c = load(FILE).second
        assertEquals(listOf(str(R.string.np_credit_composer) to "作曲者"), c.credits)
        assertEquals(R.string.np_from_tags, c.creditsFrom)
        assertTrue(c.similar.isEmpty() && c.alike.isEmpty() && c.picks.isEmpty())
        assertEquals(str(R.string.n_tracks, 2), c.artist!!.line)
        assertEquals(emptyList<String>(), rig.ytmAsked.toList() + rig.spotifyAsked)
        rig.same["local:4" to Source.YTM] = "ytm:$SONG"
        Looks.set(rig.m.prefs, Looks.INFO_YTM, false)
        val (l, off) = load(FILE)
        assertEquals(1, off.credits.size)
        assertEquals("a pair that is known is still shown", There.FOUND, l.parts.value.places.first { it.source == Source.YTM }.there)
        assertEquals(emptyList<String>(), rig.ytmAsked.toList())
    }

    /** Spotify's developer API is asked for what it always was, and nothing more. */
    @Test fun aSpotifySongAsksSpotifyWhatItAlwaysDid() {
        rig.same["spotify:t1" to Source.YTM] = "ytm:$SONG"
        for (r in listOf("short_term", "long_term")) rig.f.ok("/me/top/artists?limit=50&time_range=$r", Fixtures.page(Fixtures.artist("a1", "IVE")))
        val (_, c) = load(SPOTIFY)
        val before = listOf("/albums/al_t1", "/artists/a1", "/artists/a1/albums?include_groups=album,single&limit=10") +
            listOf("tracks", "artists").flatMap { k -> listOf("short_term", "medium_term", "long_term").map { "/me/top/$k?limit=50&time_range=$it" } }
        // (the lists go out as one address for every size of them)
        assertEquals(before.map { "GET " + com.oneuibook.siren.next.spotify.SpotifyBrowse.canonical(it) }.sorted(), rig.spotifyAsked.sorted())
        assertEquals("IVE", c.artist!!.item.title)
        assertEquals("a1", c.artist!!.spotifyId)
        assertEquals("k-pop", c.artist!!.line)
        assertEquals("Album Supernova Love", c.album!!.item.title)
        assertEquals("another record's words are not this one's", "", c.album!!.about)
        assertEquals(3, c.credits.size)
        assertTrue(c.similar.isNotEmpty() && c.alike.isNotEmpty())
        assertEquals(str(R.string.np_rank_spotify_song, 1, str(R.string.np_range_short)), c.ranks.first())
        assertEquals("and nothing the second time", emptyList<String>(), load(SPOTIFY).let { rig.spotifyAsked + rig.ytmAsked })
    }

    @Test fun yourPlaylistsWithTheSongAreFoundInWhatIsKept() {
        rig.f.spotify.get("/me/playlists?limit=50")
        rig.f.ok("/playlists/p2/items?limit=50", Fixtures.saved(Fixtures.track("t1", "Supernova Love", "IVE")))
        rig.f.ok("/playlists/p3/items?limit=50", Fixtures.saved(Fixtures.track("t2", "밤양갱", "비비")))
        for (p in listOf("p2", "p3")) rig.f.spotify.get("/playlists/$p/items?limit=50")
        val l = load(SPOTIFY).first
        assertEquals(listOf("Workout", "드라이브 믹스"), l.parts.value.lists.map { it.title })
        assertEquals("공용 · 1곡", l.parts.value.lists.last().subtitle)
        assertTrue("no list is read for it", rig.spotifyAsked.none { "/playlists" in it })
        // (the same song on YouTube Music is in the app's own list too)
        rig.same["ytm:$SONG" to Source.SPOTIFY] = "spotify:t1"
        assertEquals(listOf("Workout", "드라이브 믹스"), load(YTM).first.parts.value.lists.map { it.title })
    }

    @Test fun aSourceIsLookedInWhenAsked() {
        val l = load(YTM).first
        rig.same["ytm:$SONG" to Source.SPOTIFY] = "spotify:t9"
        runBlocking { l.look(Source.SPOTIFY) }
        assertEquals(Place(Source.SPOTIFY, There.FOUND, "spotify:t9"), l.parts.value.places.first { it.source == Source.SPOTIFY })
        // (alone on its source: no card of places)
        rig.usable = emptyList()
        assertEquals(1, load(YTM).first.parts.value.places.size)
    }

    @Test fun nothingAnsweredLeavesNoCard() {
        Ytm.http = Http { _, _, _, _ -> HttpResponse(503, "") }
        val c = load(YTM).second
        assertNull(c.artist); assertNull(c.album)
        assertEquals("only the player's own length", listOf(str(R.string.np_file_length) to "3:45"), c.details)
        assertTrue(c.credits.isEmpty() && c.similar.isEmpty())
    }

    /** Thousands of files on the device: they are gone through once, as the info is loaded, not on the main thread at each card that comes in (audit PLAYER2-2). */
    @Test fun theCardsAreMadeWithoutGoingThroughTheDevicesSongs() {
        fun library(n: Int) = PhoneLibrary(app, { it.run() }, rig.f.prefs, permitted = { true }, rows = { MatrixCursor(PhoneLibrary.COLUMNS).apply {
            for (i in 100 until 100 + n) addRow(arrayOf<Any?>(i.toLong(), "Song $i", "Artist ${i % 300}", "Album ${i % 900}", i % 900L, 200_000L, i.toLong(), 1, null))
            if (n > 0) addRow(arrayOf<Any?>(7L, "紡ぐ", "Tota", "紡ぐ", 7L, 0L, 1L, 1, "Tota"))
        } }).also { it.load() }
        app.library = library(5_000)
        val l = SongInfoLoad(app, app, YTM)
        runBlocking { l.run() }
        val p = l.parts.value
        val ms = (1..5).map { val t = System.nanoTime(); l.cards(p); (System.nanoTime() - t) / 1e6 }
        println("MEASURE PLAYER2-2 the cards made on the main thread with 5000 files: first %.1f ms, then %.1f ms".format(ms[0], ms.drop(1).average()))
        val c = l.cards(p)
        assertTrue("the file goes before the stream: ${c.similar.map { it.uri }}", c.similar.any { it.uri.endsWith("/7") })
        assertEquals("each once", c.similar.size, c.similar.distinctBy { it.uri }.size)
        app.library = library(0)
        assertEquals("they are what was found as the info was loaded", c.similar, l.cards(p).similar)
    }
}
