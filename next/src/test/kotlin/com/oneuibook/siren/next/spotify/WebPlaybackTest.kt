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

    /** C2 (Prism SpotifyWeb.onNotReady / onError): the counters. */
    @Test fun connectC2ReconnectCounts() {
        var now = 100_000L
        val r = Reconnect { now }
        assertEquals(3500L, r.notReady(true))
        assertEquals("not twice within 3 s", -1L, r.notReady(true))
        now += 3001; assertEquals(3500L, r.notReady(true))
        now += 3001; assertEquals(3500L, r.notReady(true))
        now += 3001; assertEquals("3 in 30 s at most", -1L, r.notReady(true))
        now += 30_001; assertEquals("the count starts over after 30 s", 3500L, r.notReady(true))
        r.ready(); now += 3001
        assertEquals(-1L, r.notReady(false))
        assertEquals(2200L, r.authError(true)); assertEquals(2200L, r.authError(true))
        assertEquals("authentication: twice, then it fails", -1L, r.authError(true))
        r.network(); assertEquals(2200L, r.authError(true))
    }

    /**
     * C2: `not_ready` used to only clear the id (the device stayed gone until the app was restarted); now the page connects
     * again 3.5 s later, and an authentication error gets a new token and connects again instead of failing.
     */
    @Test fun connectC2PageConnectsAgain() {
        val d = SpotifyWebDevice
        val f = d.javaClass.getDeclaredField("web").apply { isAccessible = true }
        val keepWeb = f.get(d); val keepId = d.deviceId
        val w = android.webkit.WebView(org.robolectric.RuntimeEnvironment.getApplication())
        val sw = org.robolectric.Shadows.shadowOf(w)
        var expired = 0
        val keepSigned = d.signedIn
        d.expireToken = { expired++ }
        d.signedIn = { true }
        try {
            f.set(d, w)
            d.ready("dev")
            d.notReady("dev")
            assertEquals(null, d.deviceId)
            org.robolectric.shadows.ShadowLooper.idleMainLooper(3400, java.util.concurrent.TimeUnit.MILLISECONDS)
            assertFalse(sw.lastEvaluatedJavascript.orEmpty().contains("connect()"))
            org.robolectric.shadows.ShadowLooper.idleMainLooper(200, java.util.concurrent.TimeUnit.MILLISECONDS)
            assertTrue(sw.lastEvaluatedJavascript, sw.lastEvaluatedJavascript.contains("sirenPlayer.connect()"))
            // authentication error: a new token, connect again, not failed
            d.errored("authentication_error", "expired")
            assertEquals(1, expired)
            assertFalse(d.failed)
            org.robolectric.shadows.ShadowLooper.idleMainLooper(2300, java.util.concurrent.TimeUnit.MILLISECONDS)
            assertTrue(sw.lastEvaluatedJavascript.contains("connect()"))
            d.errored("authentication_error", "expired")
            d.errored("authentication_error", "expired")
            assertTrue("the third in a row fails", d.failed)
            d.ready("dev2")
            assertFalse("ready clears the failure", d.failed)
            assertEquals(null, d.lastError)
        } finally {
            f.set(d, keepWeb); org.robolectric.util.ReflectionHelpers.setField(d, "deviceId", keepId)
            d.expireToken = {}
            d.signedIn = keepSigned
            org.robolectric.util.ReflectionHelpers.setField(d, "failed", false)
        }
    }

    /**
     * C1 (Prism SpotifyWebView): the page is kept awake while a song plays here and for 15 s after a play was asked
     * (Next's plain WebView was paused with the window); a page that holds ignores onPause.
     */
    @Test fun connectC1PageKeptAwakeWhilePlaying() {
        val d = SpotifyWebDevice
        val keep = d.playingHere
        try {
            var playing = false
            d.playingHere = { playing }
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(20))
            assertFalse(d.holds())
            playing = true
            assertTrue(d.holds())
            playing = false
            d.wakeForBackground()
            assertTrue("15 s after a play was asked", d.holds())
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(15_001))
            assertFalse(d.holds())
            // the WebView the device makes is the keep-alive one
            val cls = Class.forName("com.oneuibook.siren.next.spotify.SpotifyWebDevice\$KeepAliveWebView")
            val ctor = cls.getDeclaredConstructor(android.content.Context::class.java).apply { isAccessible = true }
            val w = ctor.newInstance(org.robolectric.RuntimeEnvironment.getApplication()) as android.webkit.WebView
            playing = true
            w.onPause()
            assertFalse("not paused while playing", org.robolectric.Shadows.shadowOf(w).wasOnPauseCalled())
            playing = false
            w.onPause()
            assertTrue(org.robolectric.Shadows.shadowOf(w).wasOnPauseCalled())
        } finally { d.playingHere = keep }
    }

    /** 2.0.0 item 30 (user "커넥트 화면 꺼진 기기로는 안보내짐"): the screen off with Siren on top keeps the page awake. */
    @Test fun item30ScreenOffOnTopKeepsThePageAwake() {
        val d = SpotifyWebDevice
        val keep = d.playingHere
        try {
            d.playingHere = { false }
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(20))
            assertFalse(d.holds())
            d.onScreenOff(true)
            assertTrue(d.holds())
            d.onScreenOff(false)
            assertFalse("on screen again (or left for another app): as before", d.holds())
        } finally { d.playingHere = keep; d.onScreenOff(false) }
    }
}
