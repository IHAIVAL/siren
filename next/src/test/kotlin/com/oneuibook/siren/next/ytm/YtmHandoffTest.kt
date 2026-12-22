package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.state.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The search page's YouTube Music chip (integration 12-11): a tapped YouTube Music song plays the same song from the
 * phone or Spotify, or the row says why not. YouTube itself is never asked for audio.
 */
class YtmHandoffTest {
    private val lilac = YtmItem(YtmKind.SONG, "v7bnOxV4jAc", "라일락", artist = "아이유", durationMs = 214_000)
    private val phone = listOf(
        YtmHandoff.Candidate("local:7", "Flu", "아이유", 188_000),
        YtmHandoff.Candidate("local:9", "라일락", "아이유", 214_400),
    )
    private val spotifyHit = listOf(YtmHandoff.Candidate("spotify:track:5xrtz", "라일락", "아이유", 214_253))

    /** The phone first: what the user's order can say ([com.oneuibook.siren.next.playback.PlayOrder]). */
    private fun find(item: YtmItem, local: List<YtmHandoff.Candidate>?, signedIn: Boolean, spotify: (String) -> List<YtmHandoff.Candidate>) =
        YtmHandoff.find(item, local, signedIn, listOf(Source.LOCAL, Source.SPOTIFY), spotify = spotify)

    @Test fun theUsersOrderSaysWhereItIsLookedForFirst() {
        val r = YtmHandoff.find(lilac, phone, true, listOf(Source.SPOTIFY, Source.LOCAL), spotify = { spotifyHit })
        assertEquals(YtmHandoff.Result.Spotify("spotify:track:5xrtz"), r)
        // (not there, or its search failed: the phone's)
        assertEquals(YtmHandoff.Result.Local("local:9"), YtmHandoff.find(lilac, phone, true, listOf(Source.SPOTIFY, Source.LOCAL), spotify = { emptyList() }))
        assertEquals(YtmHandoff.Result.Local("local:9"), YtmHandoff.find(lilac, phone, true, listOf(Source.SPOTIFY, Source.LOCAL), spotify = { throw java.io.IOException("offline") }))
    }

    @Test fun whatWasFoundBeforeIsNotLookedForAgainAndWhatWasRejectedIsNotTaken() {
        val order = listOf(Source.SPOTIFY, Source.LOCAL)
        assertEquals(YtmHandoff.Result.Spotify("spotify:track:before"),
            YtmHandoff.find(lilac, phone, true, order, known = { if (it == Source.SPOTIFY) "spotify:track:before" else null }, spotify = ::neverAsked))
        assertEquals(YtmHandoff.Result.Local("local:9"), YtmHandoff.find(lilac, phone, true, order, rejected = { it == "spotify:5xrtz" }, spotify = { spotifyHit }))
        // (a file found before that is gone is looked for again)
        assertEquals(YtmHandoff.Result.Missing(YtmHandoff.Miss.NOT_FOUND),
            YtmHandoff.find(lilac, phone.take(1), true, listOf(Source.LOCAL), known = { "local:9" }, spotify = ::neverAsked))
    }

    private fun neverAsked(q: String): List<YtmHandoff.Candidate> = throw AssertionError("Spotify asked: $q")

    @Test fun thePhoneIsAskedFirstAndSpotifyNotAtAll() {
        assertEquals(YtmHandoff.Result.Local("local:9"), find(lilac, phone, true, ::neverAsked))
    }

    @Test fun notOnThePhoneItIsLookedForOnSpotifyByTitleAndFirstArtist() {
        val asked = ArrayList<String>()
        val r = find(lilac, phone.take(1), true, { asked += it; spotifyHit })
        assertEquals(YtmHandoff.Result.Spotify("spotify:track:5xrtz"), r)
        assertEquals(listOf("track:\"라일락\" artist:\"아이유\""), asked)
    }

    @Test fun noPhoneMusicAllowedStillLooksOnSpotify() {
        assertEquals(YtmHandoff.Result.Spotify("spotify:track:5xrtz"), find(lilac, null, true, { spotifyHit }))
    }

    @Test fun signedOutOfSpotifyAndNotOnThePhoneSaysSo() {
        assertEquals(YtmHandoff.Result.Missing(YtmHandoff.Miss.SIGNED_OUT), find(lilac, phone.take(1), false, ::neverAsked))
        assertEquals(YtmHandoff.Result.Missing(YtmHandoff.Miss.SIGNED_OUT), find(lilac, null, false, ::neverAsked))
    }

    @Test fun aFailedSpotifySearchIsNotCalledNotFound() {
        val r = find(lilac, emptyList(), true, { throw java.io.IOException("offline") })
        assertEquals(YtmHandoff.Result.Missing(YtmHandoff.Miss.SPOTIFY_FAILED), r)
    }

    @Test fun anotherRecordingOrAnotherSongIsNotPlayed() {
        val live = listOf(YtmHandoff.Candidate("spotify:track:live", "라일락", "아이유", 290_000),
            YtmHandoff.Candidate("spotify:track:flu", "Flu", "아이유", 188_000))
        assertEquals(YtmHandoff.Result.Missing(YtmHandoff.Miss.NOT_FOUND), find(lilac, emptyList(), true, { live }))
    }

    @Test fun albumsArtistsAndPlaylistsAreNotHandedOver() {
        for (k in listOf(YtmKind.ALBUM, YtmKind.ARTIST, YtmKind.PLAYLIST)) {
            val r = find(YtmItem(k, "MPREb_1", "LILAC", artist = "아이유"), phone, true, ::neverAsked)
            assertEquals(YtmHandoff.Result.Missing(YtmHandoff.Miss.NOT_A_SONG), r)
        }
    }

    @Test fun aVideoIsLookedForByTheSongInItsTitle() {
        val mv = YtmItem(YtmKind.VIDEO, "Y8JFxS1HlDo", "IVE 아이브 'LOVE DIVE' MV", artist = "STARSHIP")
        val asked = ArrayList<String>()
        val r = find(mv, emptyList(), true, { asked += it; listOf(YtmHandoff.Candidate("spotify:track:ld", "LOVE DIVE", "IVE", 177_000)) })
        assertEquals(YtmHandoff.Result.Spotify("spotify:track:ld"), r)
        assertTrue(asked.single().startsWith("track:\"LOVE DIVE\""))
    }

    // An artist Spotify names otherwise (아이유 / IU; YTM restore thread's review, 12-11): the strict search misses,
    // "title artist" and then the title alone are tried, and the same title within 3 seconds is the same song.
    private val iuLilac = YtmHandoff.Candidate("spotify:track:iu", "LILAC", "IU", 214_253)
    private val iuLilacKo = YtmHandoff.Candidate("spotify:track:iu", "라일락", "IU", 214_253)

    @Test fun anArtistNamedOtherwiseIsFoundByTheLooserSearch() {
        val asked = ArrayList<String>()
        val r = find(lilac, emptyList(), true, { q -> asked += q; if (q.startsWith("track:")) emptyList() else listOf(iuLilacKo) })
        assertEquals(YtmHandoff.Result.Spotify("spotify:track:iu"), r)
        assertEquals(listOf("track:\"라일락\" artist:\"아이유\"", "라일락 아이유"), asked)
    }

    @Test fun theTitleAloneIsTheLastSearch() {
        val asked = ArrayList<String>()
        val r = find(lilac, emptyList(), true, { q -> asked += q; if (q == "라일락") listOf(iuLilac, iuLilacKo) else emptyList() })
        assertEquals(YtmHandoff.Result.Spotify("spotify:track:iu"), r)
        assertEquals(listOf("track:\"라일락\" artist:\"아이유\"", "라일락 아이유", "라일락"), asked)
    }

    @Test fun anArtistNamedOtherwiseNeedsTheSameTitleAndALengthWithinThreeSeconds() {
        val farther = YtmHandoff.Candidate("spotify:track:far", "라일락", "IU", 217_500)
        val unknown = YtmHandoff.Candidate("spotify:track:unk", "라일락", "IU", 0)
        val other = YtmHandoff.Candidate("spotify:track:other", "Lilac Wine", "IU", 214_000)
        assertEquals(YtmHandoff.Result.Missing(YtmHandoff.Miss.NOT_FOUND),
            find(lilac, emptyList(), true, { listOf(farther, unknown, other) }))
        assertEquals(YtmHandoff.Result.Missing(YtmHandoff.Miss.NOT_FOUND),
            find(lilac.copy(durationMs = 0), emptyList(), true, { listOf(iuLilacKo) }))
    }

    @Test fun thePhoneSongWithTheArtistNamedOtherwiseIsTaken() {
        val p = listOf(YtmHandoff.Candidate("local:3", "라일락", "IU", 213_900))
        assertEquals(YtmHandoff.Result.Local("local:3"), find(lilac, p, true, ::neverAsked))
    }

    @Test fun aLaterSearchFailingIsStillAFailedSearch() {
        val r = find(lilac, emptyList(), true, { q -> if (q.startsWith("track:")) emptyList() else throw java.io.IOException("offline") })
        assertEquals(YtmHandoff.Result.Missing(YtmHandoff.Miss.SPOTIFY_FAILED), r)
    }

    @Test fun aCancelledSearchIsNotCalledAFailedOne() {
        var thrown: Throwable? = null
        try {
            find(lilac, emptyList(), true, { throw kotlinx.coroutines.CancellationException("left") })
        } catch (e: kotlinx.coroutines.CancellationException) { thrown = e }
        assertTrue("the cancellation goes on to the caller", thrown != null)
    }

    @Test fun noArtistMeansTwoSearchesNotThree() {
        assertEquals(listOf("track:\"라일락\" artist:\"\"", "라일락"),
            YtmMatch.spotifyQueries(YtmMatch.Wanted("라일락", "", 214_000, "v")))
    }
}
