package com.oneuibook.siren.next.playback

import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 3.3.0 E5 (user card 12-20 01:54 KST "재생 표시 전부 + 앨범 목록"): the notification and the lock screen show the user's
 * cover for a song when there is one, and the song's own again when it is taken off.
 */
@RunWith(RobolectricTestRunner::class)
class StorePlayerCoverTest {
    private val state = PlayerState(
        track = Track(TrackId("spotify:T"), "Song", "Artist", "Album", 200_000, artUrl = "https://i.scdn.co/image/ab67616d0000b273aaaaaaaaaaaaaaaaaaaaaaaa"),
        playback = Playback(playing = false, positionMs = 1000, durationMs = 200_000),
    )
    private val controls = object : PlayerControls {
        override fun toggle() {}
        override fun next() {}
        override fun previous() {}
        override fun seek(ms: Long) {}
        override fun toggleShuffle() {}
        override fun cycleRepeat() {}
    }

    @Test fun theUsersCoverOnTheLockScreen() {
        val p = StorePlayer({ state }, controls)
        var mine: String? = "file:///data/user/0/x/files/covers/my_0123_sq.jpg?v=0123"
        p.artOf = { mine }
        p.changed()
        assertEquals("/data/user/0/x/files/covers/my_0123_sq.jpg", p.mediaMetadata.artworkUri?.path)
        mine = null
        p.changed()
        assertEquals(state.track!!.artUrl, p.mediaMetadata.artworkUri.toString())
    }
}
