package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The search page's YouTube Music chip (integration 12-11): a tapped YouTube Music song plays the same song from the
 * phone or Spotify, or the row says why not. YouTube itself is never asked for audio.
 */
class YtmHandoffTest {
    private val same: (String?, String?, String?, String?) -> Boolean = UnifiedPlaylists::sameSong
    private val lilac = YtmItem(YtmKind.SONG, "v7bnOxV4jAc", "라일락", artist = "아이유", durationMs = 214_000)
    private val phone = listOf(
        YtmHandoff.Candidate("local:7", "Flu", "아이유", 188_000),
        YtmHandoff.Candidate("local:9", "라일락", "아이유", 214_400),
    )
    private val spotifyHit = listOf(YtmHandoff.Candidate("spotify:track:5xrtz", "라일락", "아이유", 214_253))

    private fun neverAsked(q: String): List<YtmHandoff.Candidate> = throw AssertionError("Spotify asked: $q")

    @Test fun thePhoneIsAskedFirstAndSpotifyNotAtAll() {
        assertEquals(YtmHandoff.Result.Local("local:9"), YtmHandoff.find(lilac, phone, true, ::neverAsked, same))
    }

    @Test fun notOnThePhoneItIsLookedForOnSpotifyByTitleAndFirstArtist() {
        val asked = ArrayList<String>()
        val r = YtmHandoff.find(lilac, phone.take(1), true, { asked += it; spotifyHit }, same)
        assertEquals(YtmHandoff.Result.Spotify("spotify:track:5xrtz"), r)
        assertEquals(listOf("track:\"라일락\" artist:\"아이유\""), asked)
    }

    @Test fun noPhoneMusicAllowedStillLooksOnSpotify() {
        assertEquals(YtmHandoff.Result.Spotify("spotify:track:5xrtz"), YtmHandoff.find(lilac, null, true, { spotifyHit }, same))
    }

    @Test fun signedOutOfSpotifyAndNotOnThePhoneSaysSo() {
        assertEquals(YtmHandoff.Result.Missing(YtmHandoff.Miss.SIGNED_OUT), YtmHandoff.find(lilac, phone.take(1), false, ::neverAsked, same))
        assertEquals(YtmHandoff.Result.Missing(YtmHandoff.Miss.SIGNED_OUT), YtmHandoff.find(lilac, null, false, ::neverAsked, same))
    }

    @Test fun aFailedSpotifySearchIsNotCalledNotFound() {
        val r = YtmHandoff.find(lilac, emptyList(), true, { throw java.io.IOException("offline") }, same)
        assertEquals(YtmHandoff.Result.Missing(YtmHandoff.Miss.SPOTIFY_FAILED), r)
    }

    @Test fun anotherRecordingOrAnotherSongIsNotPlayed() {
        val live = listOf(YtmHandoff.Candidate("spotify:track:live", "라일락", "아이유", 290_000),
            YtmHandoff.Candidate("spotify:track:flu", "Flu", "아이유", 188_000))
        assertEquals(YtmHandoff.Result.Missing(YtmHandoff.Miss.NOT_FOUND), YtmHandoff.find(lilac, emptyList(), true, { live }, same))
    }

    @Test fun albumsArtistsAndPlaylistsAreNotHandedOver() {
        for (k in listOf(YtmKind.ALBUM, YtmKind.ARTIST, YtmKind.PLAYLIST)) {
            val r = YtmHandoff.find(YtmItem(k, "MPREb_1", "LILAC", artist = "아이유"), phone, true, ::neverAsked, same)
            assertEquals(YtmHandoff.Result.Missing(YtmHandoff.Miss.NOT_A_SONG), r)
        }
    }

    @Test fun aVideoIsLookedForByTheSongInItsTitle() {
        val mv = YtmItem(YtmKind.VIDEO, "Y8JFxS1HlDo", "IVE 아이브 'LOVE DIVE' MV", artist = "STARSHIP")
        val asked = ArrayList<String>()
        val r = YtmHandoff.find(mv, emptyList(), true, { asked += it; listOf(YtmHandoff.Candidate("spotify:track:ld", "LOVE DIVE", "IVE", 177_000)) }, same)
        assertEquals(YtmHandoff.Result.Spotify("spotify:track:ld"), r)
        assertTrue(asked.single().startsWith("track:\"LOVE DIVE\""))
    }

    // An artist Spotify names otherwise (아이유 / IU; YTM restore thread's review, 12-11): the strict search misses,
    // "title artist" and then the title alone are tried, and the same title within 3 seconds is the same song.
    private val iuLilac = YtmHandoff.Candidate("spotify:track:iu", "LILAC", "IU", 214_253)
    private val iuLilacKo = YtmHandoff.Candidate("spotify:track:iu", "라일락", "IU", 214_253)

    @Test fun anArtistNamedOtherwiseIsFoundByTheLooserSearch() {
        val asked = ArrayList<String>()
        val r = YtmHandoff.find(lilac, emptyList(), true, { q -> asked += q; if (q.startsWith("track:")) emptyList() else listOf(iuLilacKo) }, same)
        assertEquals(YtmHandoff.Result.Spotify("spotify:track:iu"), r)
        assertEquals(listOf("track:\"라일락\" artist:\"아이유\"", "라일락 아이유"), asked)
    }

    @Test fun theTitleAloneIsTheLastSearch() {
        val asked = ArrayList<String>()
        val r = YtmHandoff.find(lilac, emptyList(), true, { q -> asked += q; if (q == "라일락") listOf(iuLilac, iuLilacKo) else emptyList() }, same)
        assertEquals(YtmHandoff.Result.Spotify("spotify:track:iu"), r)
        assertEquals(listOf("track:\"라일락\" artist:\"아이유\"", "라일락 아이유", "라일락"), asked)
    }

    @Test fun anArtistNamedOtherwiseNeedsTheSameTitleAndALengthWithinThreeSeconds() {
        val farther = YtmHandoff.Candidate("spotify:track:far", "라일락", "IU", 217_500)
        val unknown = YtmHandoff.Candidate("spotify:track:unk", "라일락", "IU", 0)
        val other = YtmHandoff.Candidate("spotify:track:other", "Lilac Wine", "IU", 214_000)
        assertEquals(YtmHandoff.Result.Missing(YtmHandoff.Miss.NOT_FOUND),
            YtmHandoff.find(lilac, emptyList(), true, { listOf(farther, unknown, other) }, same))
        assertEquals(YtmHandoff.Result.Missing(YtmHandoff.Miss.NOT_FOUND),
            YtmHandoff.find(lilac.copy(durationMs = 0), emptyList(), true, { listOf(iuLilacKo) }, same))
    }

    @Test fun thePhoneSongWithTheArtistNamedOtherwiseIsTaken() {
        val p = listOf(YtmHandoff.Candidate("local:3", "라일락", "IU", 213_900))
        assertEquals(YtmHandoff.Result.Local("local:3"), YtmHandoff.find(lilac, p, true, ::neverAsked, same))
    }

    @Test fun aLaterSearchFailingIsStillAFailedSearch() {
        val r = YtmHandoff.find(lilac, emptyList(), true, { q -> if (q.startsWith("track:")) emptyList() else throw java.io.IOException("offline") }, same)
        assertEquals(YtmHandoff.Result.Missing(YtmHandoff.Miss.SPOTIFY_FAILED), r)
    }

    @Test fun aCancelledSearchIsNotCalledAFailedOne() {
        var thrown: Throwable? = null
        try {
            YtmHandoff.find(lilac, emptyList(), true, { throw kotlinx.coroutines.CancellationException("left") }, same)
        } catch (e: kotlinx.coroutines.CancellationException) { thrown = e }
        assertTrue("the cancellation goes on to the caller", thrown != null)
    }

    @Test fun noArtistMeansTwoSearchesNotThree() {
        assertEquals(listOf("track:\"라일락\" artist:\"\"", "라일락"),
            YtmMatch.spotifyQueries(YtmMatch.Wanted("라일락", "", 214_000, "v")))
    }
}
