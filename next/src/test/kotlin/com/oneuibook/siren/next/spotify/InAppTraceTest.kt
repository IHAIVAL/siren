package com.oneuibook.siren.next.spotify

import com.oneuibook.siren.next.ci.WebPages
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 2.0.1 b69 item 3 P1 ("3초쯤에서 돌아"): the self test's in-app player line holds the page's heartbeat and stalls, its
 * states, the commands sent to it with their sender, and Spotify's answers with what was done with them, each with the
 * hidden web pages alive then.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class InAppTraceTest {
    @After fun clear() = WebPages.clearForTest()

    private fun sendToggle() = InAppTrace.command(SpotifyWebDevice.playScript(wasPlaying = true, fadeMs = 0))

    @Test fun whatThePageAndTheAppSaid() {
        InAppTrace.beat(260)
        InAppTrace.beat(1800)
        assertTrue(InAppTrace.worstBeatMs >= 1800)
        assertTrue(InAppTrace.stalls >= 1)
        WebPages.opened(WebPages.GOOGLE)
        InAppTrace.state(paused = true, positionMs = 11_200, trackId = "4uLU6hMCjMI75M1A2tKUQC")
        sendToggle()
        InAppTrace.answer("this phone", false, 11_000, "merged")
        val t = InAppTrace.text()
        assertTrue(t, t.contains("paused 11.2s 4uLU [web: google search]"))
        // (the sender is the caller of the device: here this test)
        assertTrue(t, t.contains("pause() by InAppTraceTest.sendToggle:"))
        assertTrue(t, t.contains("this phone playing=false 11.0s -> merged"))
        assertTrue(t, t.contains("max gap 1800ms"))
        assertTrue(t, t.contains("stalls over 1000ms:"))
    }

    @Test fun shortCommand() {
        assertEquals("seek(11000)", InAppTrace.short("window.sirenPlayer && window.sirenPlayer.seek(11000)"))
        assertEquals("sirenFade(0, 110, 'out')", InAppTrace.short("window.sirenFade && window.sirenFade(0, 110, 'out')"))
    }
}
