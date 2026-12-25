package com.oneuibook.siren.next.playback

import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A session for whatever plays and is live: this phone, a device it sent the playback to (2.5.0 round C1), one it found (user 12-25). */
class SessionGateTest {
    private val song = Track(TrackId("spotify:track:x"), "Song", "Artist", "Album", 200_000)

    @Test fun aConnectDeviceThisPhoneSentToKeepsTheSession() {
        val tv = PlayerState(track = song, output = OutputDevice("tv", "TV", OutputDevice.Kind.CONNECT))
        assertTrue(SessionGate.wanted(tv, off = false, sentFromHere = true))
        assertTrue(SessionGate.wanted(tv.copy(output = OutputDevice.THIS_PHONE), off = false))
    }

    /**
     * User 12-25 "위에게 나오고", "아래건 없아도 되는데": a device only found playing gets the session while it is live
     * ([RemoteCard]). It had none before (b83 item 11), and a notification of its own in its place.
     */
    @Test fun anotherDeviceFoundPlayingGetsTheSessionWhileItIsLive() {
        for (kind in listOf(OutputDevice.Kind.CONNECT, OutputDevice.Kind.SIREN)) {
            val found = PlayerState(track = song, output = OutputDevice("p", "Siren Next (Fold6)", kind))
            assertTrue(SessionGate.wanted(found, off = false, foundLive = true))
            assertFalse(SessionGate.wanted(found, off = false))
            assertFalse(SessionGate.wanted(found, off = true, foundLive = true))
            // (this phone's own sound: always)
            assertTrue(SessionGate.wanted(found.copy(output = OutputDevice.THIS_PHONE), off = false))
        }
    }

    /** Playback sent to a Connect device earlier says nothing of another Siren found later: that one is there while it is live. */
    @Test fun anotherSirenIsNeverOneSentTo() {
        val siren = PlayerState(track = song, output = OutputDevice("s", "RogAlly", OutputDevice.Kind.SIREN))
        assertFalse(SessionGate.wanted(siren, off = false, sentFromHere = true))
        assertTrue(SessionGate.wanted(siren, off = false, sentFromHere = true, foundLive = true))
    }

    @Test fun noSongOrSessionsOffNone() {
        assertFalse(SessionGate.wanted(PlayerState(output = OutputDevice("tv", "TV", OutputDevice.Kind.CONNECT)), off = false))
        assertFalse(SessionGate.wanted(PlayerState(track = song), off = true))
    }
}
