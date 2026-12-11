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
}
