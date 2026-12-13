package com.oneuibook.siren.next.playback

import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.5.0 round C1 / b83 item 11: the session stays while a Connect device plays that this phone sent the playback to. */
class SessionGateTest {
    private val song = Track(TrackId("spotify:track:x"), "Song", "Artist", "Album", 200_000)

    @Test fun aConnectDeviceThisPhoneSentToKeepsTheSession() {
        val tv = PlayerState(track = song, output = OutputDevice("tv", "TV", OutputDevice.Kind.CONNECT))
        assertTrue(SessionGate.wanted(tv, off = false, sentFromHere = true))
        assertTrue(SessionGate.wanted(tv.copy(output = OutputDevice.THIS_PHONE), off = false))
    }

    /** b83 item 11: an app that only found another device playing holds no session (its card would pull the Buds over). */
    @Test fun anotherDeviceFoundPlayingGetsNoSession() {
        val phone = PlayerState(track = song, output = OutputDevice("p", "Siren Next (Fold6)", OutputDevice.Kind.CONNECT))
        assertFalse(SessionGate.wanted(phone, off = false))
        assertFalse(SessionGate.wanted(phone, off = false, sentFromHere = false))
        // (this phone's own sound: always)
        assertTrue(SessionGate.wanted(phone.copy(output = OutputDevice.THIS_PHONE), off = false, sentFromHere = false))
    }

    @Test fun noSongOrSessionsOffNone() {
        assertFalse(SessionGate.wanted(PlayerState(output = OutputDevice("tv", "TV", OutputDevice.Kind.CONNECT)), off = false))
        assertFalse(SessionGate.wanted(PlayerState(track = song), off = true))
    }
}
