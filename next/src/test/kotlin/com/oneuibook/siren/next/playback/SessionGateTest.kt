package com.oneuibook.siren.next.playback

import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.5.0 round C1: the media session stays while a Connect device plays, so its card follows the songs there. */
class SessionGateTest {
    private val song = Track(TrackId("spotify:track:x"), "Song", "Artist", "Album", 200_000)

    @Test fun aConnectDeviceKeepsTheSession() {
        val tv = PlayerState(track = song, output = OutputDevice("tv", "TV", OutputDevice.Kind.CONNECT))
        assertTrue(SessionGate.wanted(tv, off = false))
        assertTrue(SessionGate.wanted(tv.copy(output = OutputDevice.THIS_PHONE), off = false))
    }

    @Test fun noSongOrSessionsOffNone() {
        assertFalse(SessionGate.wanted(PlayerState(output = OutputDevice("tv", "TV", OutputDevice.Kind.CONNECT)), off = false))
        assertFalse(SessionGate.wanted(PlayerState(track = song), off = true))
    }
}
