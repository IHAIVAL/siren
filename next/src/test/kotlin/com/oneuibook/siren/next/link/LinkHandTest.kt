package com.oneuibook.siren.next.link

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.10.3 (user 12-14, S20 → Tab → Fold; card "Spotify 넘기기로"): how a hand-over goes, and when the others look again. */
class LinkHandTest {
    @Test fun spotifySongsGoByTransferWhenThatSirenHasAPlayer() {
        assertTrue(LinkHand.bySpotify(LinkSession.SPOTIFY, "foldweb", "s20web"))
        // (no player there yet: the song list goes; this device's own player is never the target)
        assertFalse(LinkHand.bySpotify(LinkSession.SPOTIFY, "", "s20web"))
        assertFalse(LinkHand.bySpotify(LinkSession.SPOTIFY, "s20web", "s20web"))
        // (YouTube Music, song files and shared playlists keep the song list)
        assertFalse(LinkHand.bySpotify(LinkSession.DEVICE, "foldweb", "s20web"))
        assertFalse(LinkHand.bySpotify(LinkSession.MIXED, "foldweb", "s20web"))
    }

    @Test fun anotherSirensPlaybackChangeIsSeen() {
        val tab = Peer("tab", "Tab", "TABLET", spotifyDevice = "t", title = "Survival", playing = true)
        val fold = Peer("fold", "Fold", "FOLDABLE", spotifyDevice = "f")
        assertFalse(LinkHand.playbackMoved(listOf(tab, fold), listOf(tab, fold)))
        // (the song moved from the tablet to the Fold)
        assertTrue(LinkHand.playbackMoved(listOf(tab, fold), listOf(tab.copy(playing = false), fold.copy(title = "Survival", playing = true))))
        // (the next song there)
        assertTrue(LinkHand.playbackMoved(listOf(tab), listOf(tab.copy(title = "Replay"))))
        // (a device coming into reach alone is not a move)
        assertFalse(LinkHand.playbackMoved(listOf(tab), listOf(tab, fold)))
        assertFalse(LinkHand.playbackMoved(listOf(tab, fold), listOf(tab)))
    }
}
