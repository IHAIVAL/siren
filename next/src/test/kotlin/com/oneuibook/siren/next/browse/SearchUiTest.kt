package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.state.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the search page shows for what is typed and answered ([SearchUi.of], redesign S2), without drawing it. */
class SearchUiTest {
    private fun song(src: String, i: Int, artist: String = "Vaundy") = BrowseItem("track", "$src$i", "$src:track:$i", "Song $i", artist)
    private fun local(n: Int, q: String = "Vaundy") = Found.ofLocal(q, (1..n).map { song("local", it) })
    private fun spotify(n: Int, q: String = "Vaundy", top: String? = null, artist: Boolean = true) = Found(q, songs = Found.songs(Source.SPOTIFY, (1..n).map { song("spotify", it) }),
        albums = listOf(Hit(Source.SPOTIFY, BrowseItem("album", "a", "spotify:album:a", "strobo", "Vaundy"), SearchKind.ALBUMS)),
        artists = if (artist) listOf(Hit(Source.SPOTIFY, BrowseItem("artist", "v", "spotify:artist:v", "Vaundy"), SearchKind.ARTISTS)) else emptyList(), top = top)
    private val both = listOf(Source.LOCAL, Source.SPOTIFY)
    private fun ask(sent: Boolean, q: String = "Vaundy", scope: SearchScope = SearchScope.ALL, kind: SearchKind? = null, picking: Boolean = false, cols: Int = 1, from: List<Source> = both) =
        SearchAsk(q, sent, scope, from, kind, picking, cols)
    private fun ui(a: SearchAsk, l: Answer?, s: Answer?) = SearchUi.of(a, emptyList()) { if (it == Source.LOCAL) l else s }
    private fun srcs(u: SearchUi) = u.songs.map { it.src }

    /** The search set 01-02: YouTube Music's first row may be a stranger's upload of a song the answer also has from its artist. */
    @Test fun theArtistsOwnRecordingIsTheCardAndNotAnUpload() {
        fun yt(id: String, title: String, artist: String, type: String) = com.oneuibook.siren.next.ytm.YtmItem(com.oneuibook.siren.next.ytm.YtmKind.SONG, id, title, artist, artist, videoType = "MUSIC_VIDEO_TYPE_$type")
        fun card(q: String, vararg l: com.oneuibook.siren.next.ytm.YtmItem) = SearchUi.of(SearchAsk(q, true, SearchScope.YTM, listOf(Source.YTM)), emptyList()) {
            Answer(Found.ofYtm(q, com.oneuibook.siren.next.ytm.YtmSearch(top = l[0], songs = l.toList())), sent = true)
        }.top?.item?.uri
        val up = yt("up", "[MP3] BTS (방탄소년단) – 봄날 (Spring Day)", "someone", "UGC")
        val video = yt("mv", "봄날", "BTS(방탄소년단)", "OMV"); val own = yt("own", "봄날", "BTS", "ATV")
        assertEquals("ytm:mv", card("방탄소년단 봄날", up, video))
        assertEquals("the song's own audio before its video", "ytm:own", card("방탄소년단 봄날", up, video, own))
        assertEquals("another artist's song of that name is not it", "ytm:up", card("봄날", up, yt("x", "봄날", "아이(i)", "ATV")))
        assertEquals("nor another song of the artist's", "ytm:up", card("봄날", up, yt("x", "Dynamite", "BTS", "ATV")))
        assertEquals("nor a live take the upload is not", "ytm:up", card("봄날", up, yt("x", "봄날 (Live)", "BTS", "ATV")))
        assertEquals("a version asked for stays", "ytm:up", card("봄날 lyrics", up, own))
        assertEquals("an official first row stays", "ytm:mv", card("봄날", video, own))
    }

    @Test fun nothingTypedAndNoSource() {
        assertEquals(SearchUi.View.EMPTY, ui(ask(false, ""), null, null).view)
        assertEquals(SearchUi.View.NO_SOURCE, ui(ask(true, from = emptyList()), null, null).view)
    }

    @Test fun whileTypingOneListThenTheCardTheSongsAndTheShelves() {
        val l = Answer(local(5), sent = true); val s = Answer(spotify(8), sent = true)
        val typing = ui(ask(false), l, s)
        assertEquals(SearchUi.View.LIST, typing.view)
        assertEquals("the artist named so leads", "spotify:artist:v", typing.top?.item?.uri)
        assertEquals(listOf(Source.LOCAL, Source.SPOTIFY, Source.SPOTIFY), srcs(typing))
        assertEquals("then the album", listOf("strobo"), typing.rows.map { it.item.title })
        assertTrue(typing.shelves.isEmpty())
        val done = ui(ask(true), l, s)
        assertEquals(SearchUi.View.RESULTS, done.view)
        assertEquals("spotify:artist:v", done.top?.item?.uri)
        assertEquals("four rows, two of each", listOf(Source.LOCAL, Source.LOCAL, Source.SPOTIFY, Source.SPOTIFY), srcs(done))
        assertTrue(done.allSongs)
        assertEquals(listOf(SearchKind.ALBUMS, SearchKind.ARTISTS), done.shelves.map { it.kind })
        assertEquals("two columns of songs on a wide page", 8, ui(ask(true, cols = 3), l, s).songs.size)
    }

    @Test fun theSourcesOwnTopResultLeads() {
        assertEquals("spotify:track:3", ui(ask(true), null, Answer(spotify(8, top = "spotify:track:3"), sent = true)).top?.item?.uri)
        val u = ui(ask(true), null, Answer(spotify(8, top = "spotify:track:1"), sent = true))
        assertFalse("and is not a row again", u.songs.any { it === u.top })
    }

    /** The device answers first: its rows take the places they keep, and the rest is held until Spotify's come. */
    @Test fun theDevicesRowsStayWhereTheyAreWhenSpotifyAnswers() {
        val l = Answer(local(6), sent = true)
        val before = ui(ask(true), l, Answer(null, asking = true))
        assertTrue("the card's place is kept", before.topBone && before.top == null)
        assertEquals(2, before.songs.size)
        assertEquals(2, before.songBones)
        assertTrue(before.shelfBone)
        val after = ui(ask(true), l, Answer(spotify(8), sent = true))
        assertEquals(before.songs.map { it.key }, after.songs.take(2).map { it.key })
        assertEquals(0, after.songBones)
    }

    /** R1: an earlier term's rows stay, faint, until the new one's come, and the card then comes in one step. */
    @Test fun anEarlierTermsRowsStayFaintUntilTheNewOnes() {
        val old = Answer(spotify(8, "Vaund"), sent = true).waiting("Vaundy", asking = true, forSent = true)
        val u = ui(ask(true), Answer(local(1), sent = true), old)
        assertEquals("still the list", SearchUi.View.LIST, u.view)
        assertEquals(setOf(Source.SPOTIFY), u.faint)
        assertTrue(u.songs.isNotEmpty() && !u.nothing)
        val typedOver = Answer(spotify(8, "Vaun")).waiting("Vaund", asking = true, forSent = false)
        assertFalse("letters typed over a preview are not faint", typedOver.old)
    }

    @Test fun oneSourceFailedLeavesTheOthers() {
        val f = Answer(null, failed = SearchFailure(SearchProblem.FAILED, 500))
        val u = ui(ask(true), Answer(local(3), sent = true), f)
        assertEquals(listOf(Source.SPOTIFY), u.failed.map { it.first })
        assertEquals("the device's first song leads", "local:track:1", u.top?.item?.uri)
        assertEquals(2, u.songs.size)
        assertFalse(u.nothing)
        assertFalse("a failure is not 'no results'", ui(ask(true), Answer(local(0), sent = true), f).nothing)
        assertTrue("nothing said while typing", ui(ask(false), Answer(local(3)), f).failed.isEmpty())
        assertTrue(ui(ask(true), Answer(local(0), sent = true), Answer(Found("Vaundy"), sent = true)).nothing)
    }

    @Test fun aKindShowsThatKindOfEverySourceAndAPickOnlyWhatCanBeChecked() {
        val l = Answer(local(3), sent = true); val s = Answer(spotify(8), sent = true)
        val songs = ui(ask(true, kind = SearchKind.SONGS), l, s)
        // (S3: the device's three are Spotify's first three, so 8 rows and not 11)
        assertEquals(8, songs.rows.size)
        assertEquals("the same song once, with both marks", listOf(Source.LOCAL, Source.SPOTIFY), songs.rows[0].marks)
        assertNull(songs.top)
        assertEquals(listOf("strobo"), ui(ask(true, kind = SearchKind.ALBUMS), l, s).rows.map { it.item.title })
        val pick = ui(ask(true, picking = true), l, s)
        assertEquals(listOf(SearchKind.SONGS), pick.kinds)
        assertNull("no card", pick.top)
        assertEquals("every song a row", 11, pick.songs.size)
        assertNull("a kind this scope has no chip for", ui(ask(true, kind = SearchKind.VIDEOS), l, s).kind)
        assertTrue("the device alone has songs only", ui(ask(true, scope = SearchScope.LOCAL, from = listOf(Source.LOCAL)), l, null).kinds.isEmpty())
    }

    @Test fun mixGivesTheDeviceHalfUnlessTheOtherHasTooFew() {
        fun hits(s: Source, n: Int) = Found.songs(s, (1..n).map { song(s.prefix, it) })
        fun mix(a: Int, b: Int, waiting: Boolean = false) = SearchUi.mix(4, listOf(hits(Source.LOCAL, a), hits(Source.SPOTIFY, b)), waiting).map { it.src.prefix[0] }.joinToString("")
        val l = Source.LOCAL.prefix[0]; val s = Source.SPOTIFY.prefix[0]
        assertEquals("$l$l$s$s", mix(9, 9))
        assertEquals("$l$s$s$s", mix(1, 9))
        assertEquals("$l$l$l$s", mix(9, 1))
        assertEquals("$l$l$l$l", mix(9, 0))
        assertEquals("$l$l", mix(9, 0, waiting = true))
    }

    @Test fun narrowedRowsPlayAmongThemselves() {
        val f = Found.ofLocal("V", listOf(song("local", 1, "Other"), song("local", 2), song("local", 3))).fitting("Vaundy")
        assertEquals(listOf(0, 1), f.songs.map { it.at })
        assertEquals(listOf("local2", "local3"), f.songs[0].queue!!.items.map { it.id })
    }

    /** Typed on, the second artist's name keeps the song and the album they made with another. */
    @Test fun aSecondArtistsNameKeepsTheirRows() {
        fun two(type: String) = BrowseItem(type, type, "spotify:$type:1", "ポップス", "Jeremy Quartus, n-buna", artistUri = "spotify:artist:j", artistName = "Jeremy Quartus")
        val f = Found("n", songs = Found.songs(Source.SPOTIFY, listOf(two("track"), song("spotify", 2))), albums = listOf(Hit(Source.SPOTIFY, two("album"), SearchKind.ALBUMS))).fitting("n-bu")
        assertEquals(listOf("track"), f.songs.map { it.item.id })
        assertEquals(listOf("album"), f.albums.map { it.item.id })
    }

    /** No network is said once for every source, over what each says itself, and is not "no results". */
    @Test fun noNetworkIsSaidOnceAndTheDevicesSongsStay() {
        val off = Answer(null, sent = true, failed = SearchFailure(SearchProblem.OFFLINE), off = true)
        val u = ui(ask(true), Answer(local(3), sent = true), off)
        assertTrue(u.offline)
        assertTrue("no line of the source's own", u.failed.isEmpty())
        assertEquals(listOf("local:track:2", "local:track:3"), u.songs.map { it.item.uri })
        assertFalse("not 'no results'", ui(ask(true), Answer(local(0), sent = true), off).nothing)
        assertFalse("nor under a kind", ui(ask(true, kind = SearchKind.ALBUMS), Answer(local(0), sent = true), off).nothing)
        assertTrue(ui(ask(true, kind = SearchKind.SONGS), Answer(local(1), sent = true), off).offline)
        assertFalse("not while typing", ui(ask(false), Answer(local(3)), off).offline)
    }

    @Test fun anAnswerFromBeforeSaysThatItIs() {
        val kept = Answer(spotify(8), sent = true, kept = true)
        val u = ui(ask(true), Answer(local(1), sent = true), kept)
        assertEquals(listOf(Source.SPOTIFY to SearchProblem.KEPT), u.failed.map { it.first to it.second.why })
        assertEquals("its results are there", "spotify:artist:v", u.top?.item?.uri)
        assertTrue("an answer of now says nothing", ui(ask(true), null, Answer(spotify(8), sent = true)).failed.isEmpty())
        val both = ui(ask(true), null, kept.copy(off = true))
        assertTrue("without a network: both", both.offline && both.failed.single().second.why == SearchProblem.KEPT)
    }
}
