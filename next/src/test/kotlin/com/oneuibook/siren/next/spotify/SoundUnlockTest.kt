package com.oneuibook.siren.next.spotify

import android.app.Activity
import android.webkit.WebView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

/**
 * User 01-02 "갤럭시 버즈 루프", "지금도 와리가리 지랄쇼는 똑같아": the Buds, connected to every device of theirs at once,
 * went over to a Siren that did not sound. One thing such a Siren did at every start: it let its hidden Spotify page sound
 * (`activateElement()`) as the page registered. Now the page is let sound only when this device is about to: at ▶ or a song
 * started here, at a song another device started here, and when the page says it was not allowed to start.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [SoundUnlockTest.Page::class])
class SoundUnlockTest {
    @Implements(WebView::class)
    class Page : org.robolectric.shadows.ShadowWebView() {
        @Implementation override fun evaluateJavascript(s: String, cb: android.webkit.ValueCallback<String>?) { calls += InAppTrace.short(s) }
        companion object { val calls = ArrayList<String>() }
    }

    private val d = SpotifyWebDevice
    private lateinit var act: Activity
    private val unlocks get() = Page.calls.count { it == UNLOCK }

    @Before fun up() {
        d.stop(); Page.calls.clear()
        act = Robolectric.buildActivity(Activity::class.java).setup().get()
        java.io.File(act.cacheDir, "spotify_sdk.js").writeText("//".repeat(2000))
        d.start(act)
    }
    @After fun down() { d.stop() }

    private fun state(paused: Boolean) = SdkState(paused, 0, 180_000, false, 0, "", "t1", "spotify:track:t1", "Song", "Album", "", listOf("Artist"), emptyList(), emptyList())

    @Test fun aPageThatOnlyRegistersIsNotLetSound() {
        d.ready("device")
        // (what a Siren does while another device plays: it asks the page how it stands, wakes it for a ▶ that goes elsewhere)
        d.askState(); d.wake(); d.said(state(paused = true))
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals("nothing asked of Android's sound: ${Page.calls}", 0, unlocks)
        assertFalse(d.unlocked)
    }

    @Test fun playHereLetsItSoundFirstAndOnce() {
        d.ready("device"); Page.calls.clear()
        d.togglePlay(wasPlaying = false, fadeMs = 0)
        assertEquals("before the page is told to play", listOf(UNLOCK, "resume()"), Page.calls)
        d.togglePlay(wasPlaying = true, fadeMs = 0); d.togglePlay(wasPlaying = false, fadeMs = 0)
        assertEquals("once a page", 1, unlocks)
    }

    @Test fun aSongStartedHereLetsItSoundBeforeTheRequest() {
        d.ready("device"); Page.calls.clear()
        var sent = false
        d.switchTrack(playingHere = false, currentId = "") { assertEquals("first", 1, unlocks); sent = true }
        assertTrue(sent)
    }

    @Test fun aPauseHereDoesNotLetItSound() {
        d.ready("device"); Page.calls.clear()
        d.togglePlay(wasPlaying = true, fadeMs = 0)
        assertEquals(0, unlocks)
    }

    @Test fun aSongAnotherDeviceStartedHereLetsItSound() {
        d.ready("device"); Page.calls.clear()
        d.said(state(paused = false))
        assertEquals(1, unlocks)
        d.said(state(paused = false)); d.said(state(paused = true)); d.said(state(paused = false))
        assertEquals("once a page", 1, unlocks)
    }

    @Test fun aStartThePageWasNotAllowedIsAllowedAndGoesOn() {
        d.ready("device"); Page.calls.clear()
        d.errored("autoplay_failed", "")
        assertEquals(listOf(UNLOCK, "resume()"), Page.calls)
        // (a page that may sound already is not played at by an error)
        Page.calls.clear(); d.errored("autoplay_failed", "")
        assertEquals(emptyList<String>(), Page.calls)
    }

    @Test fun aNewPageStartsLockedAgain() {
        d.ready("device"); d.togglePlay(wasPlaying = false, fadeMs = 0)
        assertTrue(d.unlocked)
        d.stop(); Page.calls.clear(); d.start(act); d.ready("device")
        assertFalse(d.unlocked); assertEquals(0, unlocks)
    }

    private companion object { const val UNLOCK = "activateElement()" }
}
