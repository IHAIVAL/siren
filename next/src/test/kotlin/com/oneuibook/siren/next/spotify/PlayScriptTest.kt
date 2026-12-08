package com.oneuibook.siren.next.spotify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 2.0.1 b69 item 3 P1-3 ("버벅이면 3초쯤에서 돌아": play and pause took turns): the in-app player's page is told to
 * pause or to play, never to toggle, with a fade or without.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlayScriptTest {
    @Test fun explicitPauseOrPlay() {
        assertEquals("window.sirenPlayer && window.sirenPlayer.pause()", SpotifyWebDevice.playScript(wasPlaying = true, fadeMs = 0))
        assertEquals("window.sirenPlayer && window.sirenPlayer.resume()", SpotifyWebDevice.playScript(wasPlaying = false, fadeMs = 0))
        assertEquals("window.sirenSoft && window.sirenSoft(true, 300)", SpotifyWebDevice.playScript(wasPlaying = true, fadeMs = 300))
        assertEquals("window.sirenSoft && window.sirenSoft(false, 300)", SpotifyWebDevice.playScript(wasPlaying = false, fadeMs = 300))
        for (w in listOf(true, false)) for (f in listOf(0, 300)) assertFalse(SpotifyWebDevice.playScript(w, f).contains("togglePlay"))
    }
}
