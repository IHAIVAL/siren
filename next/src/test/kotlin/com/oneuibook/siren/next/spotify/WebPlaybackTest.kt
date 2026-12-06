package com.oneuibook.siren.next.spotify

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WebPlaybackTest {
    private fun u(s: String) = Uri.parse(s)

    @Test fun mainFrameNeverLeavesTheLocalPage() {
        assertTrue(WebPlaybackGuard.allowNavigation(true, u("https://siren.local/")))
        assertFalse(WebPlaybackGuard.allowNavigation(true, u("https://sdk.scdn.co/x")))
        assertFalse(WebPlaybackGuard.allowNavigation(true, u("https://evil.example/")))
    }

    @Test fun framesOnlyFromSpotifyOverHttps() {
        assertTrue(WebPlaybackGuard.allowNavigation(false, u("https://sdk.scdn.co/embedded/index.html")))
        assertTrue(WebPlaybackGuard.allowNavigation(false, u("https://open.spotify.com/")))
        assertFalse(WebPlaybackGuard.allowNavigation(false, u("http://sdk.scdn.co/")))
        assertFalse(WebPlaybackGuard.allowNavigation(false, u("https://scdn.co.evil.example/")))
        assertFalse(WebPlaybackGuard.allowNavigation(false, u("https://notspotify.com/")))
        assertFalse(WebPlaybackGuard.trustedOrigin(null))
    }

    @Test fun nonceIsFreshAndChecked() {
        val a = WebPlaybackGuard.newNonce()
        assertNotEquals(a, WebPlaybackGuard.newNonce())
        assertTrue(a.length >= 20)
        assertTrue(WebPlaybackGuard.nonceMatches(a, a))
        assertFalse(WebPlaybackGuard.nonceMatches(a, "x"))
        assertFalse(WebPlaybackGuard.nonceMatches(a, null))
    }

    @Test fun deviceNameIsSafeInsideTheScript() {
        assertEquals("Siren Next (Fold)", WebPlaybackGuard.deviceName("Fold\n", "Siren Next"))
        assertEquals("Siren Next", WebPlaybackGuard.deviceName("unknown", "Siren Next"))
        val evil = WebPlaybackGuard.jsSafe("a'</script><b>\\")
        assertFalse(evil.contains("<") || evil.contains(">") || Regex("(?<!\\\\)'").containsMatchIn(evil))
    }

    @Test fun sdkStateParses() {
        val s = SdkState.parse("""{"paused":false,"position":1200,"duration":200000,"shuffle":true,"repeat_mode":2,
            "context_uri":"spotify:album:A","id":"T","uri":"spotify:track:T","name":"Song","album_name":"Al","album_uri":"spotify:album:A",
            "images":[{"url":"s","width":64},{"url":"l","width":640},{"url":"m","width":300}],
            "artists":[{"name":"X","uri":"spotify:artist:X"},{"name":"Y","uri":""}]}""")!!
        assertFalse(s.paused)
        assertEquals(listOf("X", "Y"), s.artists)
        assertEquals(listOf("spotify:artist:X"), s.artistUris)
        assertEquals("l", s.image(600))
        assertEquals("m", s.image(200))
        assertEquals(2, s.repeatMode)
        assertEquals(null, SdkState.parse("not json"))
    }
    /**
     * 0.0.7 feedback 3 ("곡 넘길때마다 튓튓 튀는 소리"): a skip while this phone plays starts the fade-out and sends the
     * request only once the page says the level is down (or after SWITCH_WAIT_MS), never at the fade's first step.
     */
    @Test fun skipWaitsForTheFadeOut() {
        val d = SpotifyWebDevice
        val f = d.javaClass.getDeclaredField("web").apply { isAccessible = true }
        val idF = d.javaClass.getDeclaredField("deviceId").apply { isAccessible = true }
        val keepWeb = f.get(d)
        val keepId = d.deviceId
        try {
            f.set(d, android.webkit.WebView(org.robolectric.RuntimeEnvironment.getApplication()))
            idF.set(d, "dev")
            var sent = 0
            d.switchTrack(true, "a") { sent++ }
            assertEquals("not sent while the level goes down", 0, sent)
            d.onFaded("out", 112, 8)
            assertEquals(1, sent)
            assertTrue(d.fades.last().startsWith("out 112ms 8 steps"))
            // the page never answers: the request goes after the wait, once
            d.switchTrack(true, "b") { sent++ }
            assertEquals(1, sent)
            org.robolectric.shadows.ShadowLooper.idleMainLooper(SpotifyWebDevice.SWITCH_WAIT_MS + 10, java.util.concurrent.TimeUnit.MILLISECONDS)
            assertEquals(2, sent)
            d.onFaded("out", 110, 7)
            assertEquals(2, sent)
        } finally {
            f.set(d, keepWeb); idF.set(d, keepId)
        }
    }
}
