package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What the unified home's rows hold (UNIFIED_MODE_PLAN U5), without drawing. */
@RunWith(RobolectricTestRunner::class)
class UnifiedHomeTest {
    private val rigs = ArrayList<UnifiedHomeRig>()
    private fun rig(name: String, ytm: Boolean = true, device: Boolean = true, spotify: Boolean = true) =
        UnifiedHomeRig(name, ytm, device, spotify).also { rigs += it; it.m.local?.load() }
    @After fun close() = rigs.forEach { it.close() }

    private fun playing(id: String, title: String, artist: String, uri: String? = null, name: String = "", at: Long = 0) = PlayerState(
        track = Track(TrackId(id), title, artist, "Album", 201_000, "https://i.scdn.co/image/$title"),
        context = PlayContext(if (uri == null) ContextKind.NONE else ContextKind.PLAYLIST, name, null, uri),
        playback = Playback(playing = true, positionMs = 0, reportedAtMs = at, durationMs = 201_000))

    private val short = listOf(UnifiedRow.RECENT, UnifiedRow.HEARD, UnifiedRow.PLAYLISTS, UnifiedRow.QUICK, UnifiedRow.TODAY, UnifiedRow.ADDED)

    @Test fun sixRowsAreOnAndTheOthersWaitInTheSettings() {
        val r = rig("uh_rows")
        val h = r.m.unifiedHome
        assertEquals(short, h.rows { true })
        assertEquals("a signed-out source's rows go", short - UnifiedRow.TODAY - UnifiedRow.QUICK, h.rows { it == Source.LOCAL })
        h.set(UnifiedRow.CHARTS, true)
        h.set(UnifiedRow.RECENT, false)
        h.setOrder(listOf(UnifiedRow.CHARTS, UnifiedRow.TODAY))
        assertEquals("the kept order first, the rows it doesn't name after it", listOf(UnifiedRow.CHARTS, UnifiedRow.TODAY, UnifiedRow.HEARD,
            UnifiedRow.PLAYLISTS, UnifiedRow.QUICK, UnifiedRow.ADDED), h.rows { true })
        assertTrue("Spotify's own home is as it was", HomePrefs.ROWS.all(r.m.homePrefs::on) && r.m.homePrefs.order() == HomePrefs.USER_ROWS)
        h.resetOrder()
        assertEquals(UnifiedRow.entries.toList(), h.order())
    }

    @Test fun theSongsHeardAreEverySourcesAndTheSameOneIsOnce() {
        val r = rig("uh_heard")
        val m = r.m
        // heard half a minute: a file, then its Spotify twin's neighbour on YouTube Music; the last one only just began
        m.onState(playing("local:2", "밤양갱", "비비"), now = 0)
        m.onState(playing("ytm:AAAAAAAAAAA", "Drama", "aespa", at = 40_000), now = 40_000)
        m.onState(playing("spotify:t9", "Skipped", "Nobody", at = 80_000), now = 80_000)
        m.onState(playing("spotify:t4", "Shooting Star", "XG", at = 85_000), now = 85_000)
        assertEquals(listOf("AAAAAAAAAAA", "local:2"), m.heardByAppAll().map { it.id })
        assertTrue("Spotify's own row takes Spotify's songs only", m.heardByApp().isEmpty())
        val rows = m.unifiedHome.heard(r.f.ctx, true)
        assertEquals("Drama", rows[0].item.title)
        assertEquals("the file and Spotify's are one row, Spotify first in the play order", listOf(Source.SPOTIFY, Source.LOCAL), rows[1].sources)
        assertEquals("spotify:track:t2", rows[1].item.uri)
        assertEquals(1, rows.count { it.item.title == "밤양갱" })
        assertEquals("then what Spotify says was played", listOf("Supernova Love", "アイドル"), rows.drop(2).take(2).map { it.item.title })
        assertEquals("one request", listOf("GET " + HomeRows.RECENT), r.f.sent)
    }

    @Test fun aFileNoLongerOnThePhoneAndASignedOutSpotifyGiveNoRow() {
        val r = rig("uh_gone", ytm = false, device = false, spotify = false)
        val m = r.m
        m.onState(playing("local:7", "Gone", "Other"), now = 0)
        m.onState(playing("spotify:t4", "Shooting Star", "XG"), now = 40_000)
        m.onState(playing("ytm:AAAAAAAAAAA", "Drama", "aespa"), now = 80_000)
        m.onState(playing("ytm:BBBBBBBBBBB", "Next", "aespa"), now = 120_000)
        assertEquals(listOf("Drama"), m.unifiedHome.heard(r.f.ctx, true).map { it.item.title })
        assertTrue(r.f.sent.isEmpty())
    }

    @Test fun thePlaylistsAreTheAppsThenEachServicesInItsOwnOrder() {
        val r = rig("uh_pls")
        val l = r.m.unifiedHome.playlists("공용", true)
        assertEquals(setOf("드라이브 믹스", "Empty one"), l.take(2).map { it.title }.toSet())
        assertEquals(listOf("공용", "공용"), l.take(2).map { it.subtitle })
        assertEquals("as Spotify lists them", listOf("드라이브", "Workout", "Chill"), l.drop(2).take(3).map { it.title })
        assertTrue("then YouTube Music's", l.size > 5 && l.drop(5).all { UnifiedLibrary.markOf(it) == Source.YTM })
        assertEquals("the app's own wear no mark", listOf(null, null, Source.SPOTIFY), l.take(3).map(UnifiedLibrary::markOf))
        r.m.unifiedHome.playlists("공용", true)
        assertEquals("YouTube Music's list is not asked for each time", 1, r.asked.count { it == "FEmusic_liked_playlists" })
        assertEquals("nor Spotify's", 1, r.f.sent.size)
    }

    @Test fun aYouTubeMusicPlaceIsARecentTileOfTheUnifiedHomeOnly() {
        val r = rig("uh_recent")
        val m = r.m
        m.openItem(Ytm.item(YtmItem(YtmKind.PLAYLIST, "VLPL1", "Morning", thumb = "https://i/morning.jpg")), null)
        m.onState(playing("ytm:AAAAAAAAAAA", "Drama", "aespa", "ytm:VLPL1", "Morning"), now = 0)
        m.onState(playing("ytm:BBBBBBBBBBB", "Whip", "aespa", "ytm:MPREb_WHIP", "Whiplash"), now = 1000)
        m.onState(playing("ytm:CCCCCCCCCCC", "Lush", "Other", "ytm:MPREb_WHIP", "Whiplash"), now = 2000)
        m.onState(playing("local:1", "踊り子", "Vaundy", "lalbum:10", "strobo"), now = 3000)
        fun tiles(all: Boolean) = HomeRows.recentPlaces(r.f.spotify, r.f.spotify.page(HomeRows.RECENT), m.seen(), 8, "Liked", m::localPlace, m::sharedPlace,
            if (all) m::ytmPlace else ({ null }))
        val l = tiles(true)
        assertEquals(listOf("lalbum:10", "ytm:MPREb_WHIP", "ytm:VLPL1", "spotify:playlist:p1"), l.take(4).map { it.uri })
        assertEquals(listOf(LocalLibrary.TYPE_ALBUM, Ytm.TYPE_ALBUM, Ytm.TYPE_PLAYLIST), l.take(3).map { it.type })
        assertEquals("the page's own picture, not the song's", "https://i/morning.jpg", l[2].image)
        assertEquals("an album played without its page has its first song's", "https://i.scdn.co/image/Whip", l[1].image)
        assertEquals(listOf(Source.LOCAL, Source.YTM, Source.YTM, Source.SPOTIFY), l.take(4).map(UnifiedLibrary::markOf))
        assertTrue("Spotify's home as before", tiles(false).none { Ytm.isYtm(it) })
        m.openItem(l[1], null)
        assertEquals(Route.Detail(l[1]), m.stack().last())
    }

    @Test fun youTubeMusicsPlacesDoNotPushTheOthersOut() {
        val r = rig("uh_keep")
        val m = r.m
        for (i in 1..30) m.notePlaying("spotify:album:s$i", "S$i", "x")
        for (i in 1..40) m.notePlaying("ytm:MPREb_$i", "Y$i", "x")
        assertEquals(30, m.seen().count { it.uri.startsWith("spotify:") })
        assertEquals(30, m.seen().count { BrowseModel.isYtmPlace(it.uri) })
        assertEquals("ytm:MPREb_40", m.seen().first().uri)
        m.notePlaying("spotify:album:new", "New", "x")
        assertEquals(30, m.seen().count { it.uri.startsWith("spotify:") })
        assertFalse(m.seen().any { it.uri == "spotify:album:s1" })
    }

    @Test fun exploreStartsAtTheFirstSourceOfThePlayOrderAndKeepsTheOnePicked() {
        val r = rig("uh_explore")
        assertEquals(listOf(Source.SPOTIFY, Source.YTM, Source.LOCAL), UnifiedExplore.sources(r.m))
        assertEquals(Source.SPOTIFY, UnifiedExplore.source(r.m))
        UnifiedExplore.pick(r.m, Source.LOCAL)
        assertEquals(Source.LOCAL, UnifiedExplore.source(r.m))
        r.m.local = null
        assertEquals("a picked source that is not there", Source.SPOTIFY, UnifiedExplore.source(r.m))
        assertEquals("signed out of Spotify", Source.YTM, UnifiedExplore.source(rig("uh_explore2", spotify = false).m))
    }
}
