package com.oneuibook.siren.next.playback

import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The record of the user's Buds going back and forth between their devices (01-02 "갤럭시 버즈 루프"; was in BudsTrialTest). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BudsSignsTest {
    private val app get() = RuntimeEnvironment.getApplication() as SirenApp

    @Before fun fresh() { app.noSession = true }
    @After fun over() { app.store.update { PlayerState() } }

    private fun log() = EventLogs.buds.lines().map { it.substringAfter("s ") }
    private fun song(playing: Boolean, out: OutputDevice) = app.store.update {
        it.copy(track = Track(TrackId("spotify:x"), "Lemon", "米津玄師", "Lemon", 255_000), output = out, playback = com.oneuibook.siren.next.state.Playback(playing = playing, durationMs = 255_000))
    }

    @Test fun theSessionsSignsAreWrittenOnceEach() {
        val kept = Robolectric.buildService(PlaybackService::class.java).create()
        val tab = OutputDevice("tab", "Tab S10+", OutputDevice.Kind.CONNECT, "tablet")
        song(true, tab); app.sessionPlayer.changed(); app.sessionPlayer.changed()
        assertEquals(log().toString(), "session playing, remote", log().last())
        assertEquals("playing, remote", BudsSigns.sessionNow)
        song(false, tab); app.sessionPlayer.changed()
        assertEquals("session paused, remote", log().last())
        assertEquals(1, log().count { it == "session playing, remote" })
        kept.destroy()
        assertEquals("session closed", log().last()); assertNull(BudsSigns.sessionNow)
        assertFalse("no device's name", log().any { "Tab" in it })
    }
}
