package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmFeed
import com.oneuibook.siren.next.ytm.YtmFeeds
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind
import com.oneuibook.siren.next.ytm.YtmShelf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What the unified home's rows of recommendations hold (UNIFIED_GAPS_PLAN §3.2), without drawing. */
@RunWith(RobolectricTestRunner::class)
class UnifiedPicksTest {
    private val rigs = ArrayList<UnifiedHomeRig>()
    private fun rig(name: String, ytm: Boolean = true, spotify: Boolean = true) = UnifiedHomeRig(name, ytm, spotify = spotify).also { rigs += it; it.m.local?.load() }
    @After fun close() { rigs.forEach { it.close() }; RecapStore.now = System::currentTimeMillis }

    private val now = java.util.Calendar.getInstance().apply { set(2026, 11, 23, 21, 0, 0) }.timeInMillis
    private val day = 24L * 3600_000

    private fun UnifiedHomeRig.play(id: String, title: String, artist: String, times: Int, daysAgo: Int, hours: Int = 0, art: String? = "https://i/$title") = repeat(times) {
        RecapStore.record(f.ctx, Track(TrackId(id), title, artist, "Album", 200_000, art), now - daysAgo * day + hours * 3600_000L)
    }
    private fun UnifiedHomeRig.mixes() = m.unifiedHome.picks.mixes(f.ctx)

    @Test fun theAppsMixesAreOfEverySource() {
        val r = rig("up_mixes")
        RecapStore.now = { now }
        for (i in 1..6) r.play("spotify:old$i", "Old $i", "Artist $i", 5, 100)
        for (i in 1..6) r.play("ytm:VAUNDY0000$i", "Vaundy $i", "Vaundy", 3, 2)
        r.play("spotify:few", "Heard twice", "Someone", 2, 100)
        for (i in 1..5) r.play("spotify:nt$i", "Night $i", "Other $i", 1, 3, hours = 3)
        r.play("local:1", "踊り子", "Vaundy", 9, 2, art = null)
        r.play("local:77", "Gone from the phone", "Vaundy", 9, 2, art = null)
        val l = r.mixes()
        assertEquals(listOf(MixKind.OFTEN, MixKind.MISSED, MixKind.ARTIST, MixKind.NIGHT), l.map { it.kind })
        fun of(k: MixKind) = l.first { it.kind == k }.songs.map { it.item.title }.toSet()
        assertEquals((1..6).map { "Vaundy $it" }.toSet() + (1..5).map { "Night $it" } + "踊り子", of(MixKind.OFTEN))
        assertEquals("loved once, not for two months", (1..6).map { "Old $it" }.toSet(), of(MixKind.MISSED))
        assertEquals("Vaundy", l[2].artist)
        assertEquals("from YouTube Music and the phone", setOf(Source.YTM, Source.LOCAL), l[2].songs.flatMap { it.sources }.toSet())
        assertEquals("begun at midnight", (1..5).map { "Night $it" }.toSet(), of(MixKind.NIGHT))
        assertEquals("nothing is asked for them", emptyList<String>(), r.f.sent + r.asked)
        // (the same all day, another order tomorrow)
        assertEquals(l.map { x -> x.songs.map { it.item.uri } }, r.mixes().map { x -> x.songs.map { it.item.uri } })
        RecapStore.now = { now + day }
        assertNotEquals(l[0].songs.map { it.item.uri }, r.mixes()[0].songs.map { it.item.uri })
    }

    @Test fun aShortHistoryMakesNoMixAndTwoAlikeAreOne() {
        val r = rig("up_short")
        RecapStore.now = { now }
        assertTrue(r.mixes().isEmpty())
        for (i in 1..4) r.play("spotify:va$i", "Song $i", "Vaundy", 3, 2)
        assertTrue("four songs", r.mixes().isEmpty())
        r.play("spotify:va5", "Song 5", "Vaundy", 3, 2)
        assertEquals("all of them one artist's: not that artist's mix too", listOf(MixKind.OFTEN), r.mixes().map { it.kind })
    }

    @Test fun signedOutOfSpotifyItsSongsAreInNoMix() {
        val r = rig("up_out", spotify = false)
        RecapStore.now = { now }
        for (i in 1..9) r.play("spotify:va$i", "Song $i", "Vaundy", 3, 2)
        for (i in 1..5) r.play("ytm:VAUNDY0000$i", "Vaundy $i", "Vaundy", 3, 2)
        assertEquals(setOf(Source.YTM), r.mixes().flatMap { it.songs }.flatMap { it.sources }.toSet())
    }

    /** Spotify's own home (HOME_MIXES_PLAN HM3): its songs alone, however much more was played of the others. */
    @Test fun theMixesOfOneSourceAreItsSongsAlone() {
        val r = rig("up_one")
        RecapStore.now = { now }
        for (i in 10..90) r.play("ytm:VAUNDY000$i", "Vaundy $i", "Vaundy", 3, 2)
        for (i in 1..6) r.play("spotify:va$i", "Song $i", "Vaundy", 1, 2)
        for (i in 1..6) r.play("spotify:old$i", "Old $i", "Artist $i", 5, 100)
        assertTrue("of every source, the ones played most", r.mixes().first().songs.none { it.item.uri.startsWith("spotify:") })
        val l = r.m.unifiedHome.picks.mixes(r.f.ctx, Source.SPOTIFY)
        assertEquals(listOf(MixKind.OFTEN, MixKind.MISSED), l.map { it.kind })
        assertEquals((1..6).map { "Song $it" }.toSet(), l[0].songs.map { it.item.title }.toSet())
        assertEquals(setOf(Source.SPOTIFY), l.flatMap { it.songs }.flatMap { it.sources }.toSet())
    }

    @Test fun aMixPicksThirtyWithCoversFirst() {
        val r = rig("up_many")
        RecapStore.now = { now }
        for (i in 1..50) r.play("spotify:s$i", "Song $i", "Artist $i", 1, 2, art = if (i <= 20) "https://i/$i" else null)
        val l = r.mixes().single().songs
        assertEquals(UnifiedPicks.MIX_SONGS, l.size)
        assertEquals("songs without a cover only fill it up", 20, l.count { it.item.image != null })
    }

    @Test fun youTubeMusicsHomeIsReadByWhatItsCardsAre() {
        fun pl(id: String) = YtmItem(YtmKind.PLAYLIST, id, id)
        val p = FeedPicks.of(YtmFeed(listOf(
            YtmShelf("다시 듣기", listOf(YtmItem(YtmKind.SONG, "s", "S"), pl("VLPLmine"), YtmItem(YtmKind.ARTIST, "UCheard", "Heard"), pl("VLRDTMAK5uy_super"))),
            YtmShelf("Mixes", listOf(pl("VLRDTMAK5uy_super"), pl("VLRDTMAK5uy_1"), pl("VLRDMM"))),
            YtmShelf("Similar", listOf(YtmItem(YtmKind.ARTIST, "UCa", "A"), pl("VLRDCLAK5uy_jpop"), YtmItem(YtmKind.ALBUM, "MPREb_x", "X"))),
            YtmShelf("Community", listOf(pl("VLPLtheirs"), pl("VLRDCLAK5uy_jpop"))),
        )))
        assertEquals(listOf("VLRDTMAK5uy_super", "VLRDTMAK5uy_1", "VLRDMM"), p.mixes.map { it.id })
        assertEquals("what was played is nothing to recommend", listOf("VLRDCLAK5uy_jpop", "VLPLtheirs"), p.lists.map { it.id })
        assertEquals(listOf("UCa"), p.artists.map { it.id })
    }

    @Test fun newMusicIsYouTubeMusicsAndTheUsersArtistsAsSpotifyToldBefore() {
        val r = rig("up_new")
        RecapStore.now = { java.time.LocalDate.of(2023, 6, 1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() }
        val explore = YtmFeeds.fresh(Ytm.catalog)
        assertEquals("one page", listOf("FEmusic_explore"), r.asked)
        val p = r.m.unifiedHome.picks
        val alone = p.newMusic(explore)
        assertEquals("the new albums' shelf", 4, alone.size)
        assertTrue(alone.all { it.type == Ytm.TYPE_ALBUM })
        assertEquals("nothing asked of Spotify", emptyList<String>(), r.f.sent)
        // (the artists page and an artist's page were open before; one record is new, one is old)
        r.f.ok(ArtistLoad.allPath("a1", 0), Fixtures.page(Fixtures.album("n1", "New one", "IVE"), Fixtures.album("n0", "Old one", "IVE").put("release_date", "2020-01-01")))
        r.f.spotify.page(HomeRows.MY_ARTISTS[0].first)
        r.f.spotify.page(ArtistLoad.allPath("a1", 0))
        val sent = r.f.sent.size
        val both = p.newMusic(explore)
        assertEquals("Spotify first, as in the play order, then in turn", listOf("New one") + alone.map { it.title }, both.map { it.title })
        assertEquals(sent, r.f.sent.size)
    }

    @Test fun todaysPicksAreAlbumsOfTheThreeInTurn() {
        val r = rig("up_today")
        val files: List<LocalSong> = r.m.local!!.songs
        val p = r.m.unifiedHome.picks
        val l = p.today(true, files, setOf("lalbum:10"))
        assertEquals(listOf(Source.SPOTIFY, Source.YTM, Source.LOCAL, Source.SPOTIFY, Source.LOCAL), l.take(5).map(UnifiedLibrary::sourceOf))
        assertTrue("one another row shows is not here", l.none { it.uri == "lalbum:10" })
        assertEquals("as before: the saved albums and the long favourites", 2, r.f.sent.size)
        assertEquals(l, p.today(true, files, setOf("lalbum:10")))
        assertEquals("the account's saved albums once a day", listOf("FEmusic_liked_albums"), r.asked.filter { it.isNotEmpty() })
        assertEquals(2, r.f.sent.size)
    }

    /** 3.16.0, the CI: the row was read again (the phone's songs came in) before YouTube Music had answered, and asked twice. */
    @Test fun aRowReadAgainBeforeTheAnswerIsThereAsksOnce() {
        val r = rig("up_twice", spotify = false)
        val fast = Ytm.http
        Ytm.http = com.oneuibook.siren.next.spotify.Http { method, url, headers, body -> fast.request(method, url, headers, body).also { Thread.sleep(200) } }
        val files: List<LocalSong> = r.m.local!!.songs
        val got = java.util.Collections.synchronizedList(ArrayList<List<BrowseItem>>())
        List(3) { kotlin.concurrent.thread { got += r.m.unifiedHome.picks.today(true, files, emptySet()) } }.forEach { it.join(20_000) }
        assertEquals("each reader has the row", 3, got.size)
        assertEquals("and the same", 1, got.toSet().size)
        assertTrue("with YouTube Music's albums", got[0].any { UnifiedLibrary.sourceOf(it) == Source.YTM })
        assertEquals("asked once", listOf("FEmusic_liked_albums"), r.asked.filter { it.isNotEmpty() })
    }

    @Test fun artistsLikeTheUsersWhenYouTubeMusicPutsNoneForward() {
        val r = rig("up_artists", ytm = false)
        val p = r.m.unifiedHome.picks
        assertTrue("nothing known", p.artists(r.f.ctx, FeedPicks.NONE, true).isEmpty())
        assertEquals("the developer API is not asked", emptyList<String>(), r.f.sent)
        val feed = YtmFeed(listOf(YtmShelf("Similar", listOf(YtmItem(YtmKind.ARTIST, "UCa", "A"), YtmItem(YtmKind.ARTIST, "UCb", "B")))))
        assertEquals(listOf("A", "B"), p.artists(r.f.ctx, FeedPicks.of(feed), true).map { it.title })
    }
}
