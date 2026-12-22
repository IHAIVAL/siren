package com.oneuibook.siren.next.link.old

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.10.3 (user 12-14, S20 → Tab → Fold): when the others look again where Spotify's playback went. */
class LinkHandTest {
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
