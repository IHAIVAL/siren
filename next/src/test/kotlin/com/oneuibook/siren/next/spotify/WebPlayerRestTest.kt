package com.oneuibook.siren.next.spotify

import android.app.Activity
import android.os.Looper
import android.webkit.WebView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.time.Duration

/**
 * 12-25 (battery): the hidden Spotify player rests 30 s after its last song stopped, once the Debug switch is on: this page's
 * own onPause and nothing else. It is awake before anything is asked of it, and while anyone may want to play on it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [WebPlayerRestTest.Page::class])
class WebPlayerRestTest {
    /** The page as the app treats it: paused or not, what it was sent and how it stood then. */
    @Implements(WebView::class)
    class Page : org.robolectric.shadows.ShadowWebView() {
        @Implementation override fun onPause() { asleep = true; calls += "onPause" }
        @Implementation override fun onResume() { asleep = false; calls += "onResume" }
        @Implementation fun pauseTimers() { calls += "pauseTimers" }
        @Implementation fun setRendererPriorityPolicy(p: Int, waived: Boolean) { calls += "priority" }
        @Implementation override fun evaluateJavascript(s: String, cb: android.webkit.ValueCallback<String>?) { calls += (if (asleep) "ASLEEP " else "") + InAppTrace.short(s) }
        companion object { var asleep = false; val calls = ArrayList<String>() }
    }

    private val d = SpotifyWebDevice
    private val keepPlaying = d.playingHere
    private var playing = false
    private lateinit var act: Activity

    @Before fun up() {
        Page.asleep = false; Page.calls.clear()
        d.stop()
        d.playingHere = { playing }
        // (the clock starts anew with each test)
        org.robolectric.util.ReflectionHelpers.setField(d, "preserveUntil", Long.MIN_VALUE / 2)
        act = Robolectric.buildActivity(Activity::class.java).setup().get()
        java.io.File(act.cacheDir, "spotify_sdk.js").writeText("//".repeat(2000))
        d.onScreenOff(false)
    }
    @After fun down() { d.onScreenOff(false); d.setRest(false); d.stop(); d.playingHere = keepPlaying }

    private fun pass(seconds: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))
    private fun page(plays: Boolean?) { playing = plays == true; d.heard(plays) }
    private fun started(rest: Boolean = true) { d.setRest(rest); d.start(act); page(true) }

    @Test fun offAsItComes() {
        started(rest = false); page(false); pass(3600)
        assertFalse(d.rests); assertFalse("onPause" in Page.calls)
        assertFalse("not kept as on", act.getSharedPreferences("siren", 0).getBoolean(SpotifyWebDevice.PREF_REST, false))
    }

    @Test fun thirtySecondsAfterThePauseItRestsAndPlayWakesItFirst() {
        started(); pass(300)
        assertFalse("a song plays", d.rests)
        page(false); pass(29)
        assertFalse(d.rests)
        pass(2)
        assertTrue(d.rests); assertTrue(Page.asleep)
        // (the page saying its paused state again wakes nothing)
        page(false); assertTrue(d.rests)
        pass(118); Page.calls.clear()
        d.togglePlay(wasPlaying = false, fadeMs = 0)
        // (01-02: the page is let sound at its first ▶ here, no longer as it registers: SoundUnlockTest)
        assertEquals("awake, let sound, then told", listOf("onResume", "activateElement()", "resume()"), Page.calls)
        pass(0); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400)); page(true)
        val start = InAppTrace.starts.lines().last()
        assertTrue(start, "400 ms (page rested 11" in start)
        pass(3600); assertFalse("it plays on", d.rests)
        assertFalse("nothing of the whole process is touched: ${Page.calls}", Page.calls.any { it == "pauseTimers" || it == "priority" })
    }

    @Test fun everyWayToPlayFindsItAwake() {
        fun rested() { page(true); page(false); pass(31); assertTrue(d.rests); Page.calls.clear() }
        started()
        // (▶ by the way of Spotify's servers: the app wakes the page before it asks them)
        rested(); d.wake(); assertFalse(Page.asleep); assertFalse(d.rests)
        for (send in listOf<() -> Unit>({ d.next() }, { d.previous() }, { d.seek(0) }, { d.setLevel(1f) }, { d.askState() })) {
            rested(); send(); assertFalse("${Page.calls}", Page.asleep); assertFalse(Page.calls.any { it.startsWith("ASLEEP") })
        }
        // (another device moves the song here while it rests: its page starts by itself, and is awake from its first word on)
        rested(); page(true); assertFalse(Page.asleep)
        // (asked something and still nothing plays: it rests again)
        rested(); d.askState(); pass(29); assertFalse(d.rests); pass(2); assertTrue(d.rests)
        // (Siren opened)
        d.start(act); assertFalse(Page.asleep)
    }

    /** 2.0.0 item 30 ("커넥트 화면 꺼진 기기로는 안보내짐") stays: the screen off with Siren on top, another device can move the song here. */
    @Test fun screenOffWithSirenOnTopItStaysAwake() {
        started(); page(false); pass(31); assertTrue(d.rests)
        d.onScreenOff(true); assertFalse(Page.asleep)
        pass(3600); assertFalse(d.rests); assertFalse(Page.asleep)
        d.onScreenOff(false); pass(31); assertTrue(d.rests)
    }

    @Test fun thePageKeepsItsPlaceOnConnect() {
        started(); d.ready("dev1"); page(false); pass(600)
        assertTrue(d.rests)
        assertEquals("the same page and the same device", "dev1", d.deviceId); assertTrue(d.running)
        assertFalse("not told to leave: ${Page.calls}", Page.calls.any { "disconnect" in it || "connect()" in it })
        // (playback gone to another device: nothing plays here either)
        page(true); page(null); pass(31); assertTrue(d.rests)
        // (dropped by Spotify while it rests: it signs on again, awake, and the self test says so)
        d.signedIn = { true }
        d.notReady("dev1"); assertNull(d.deviceId); pass(4)
        assertTrue("${Page.calls}", Page.calls.last() == "connect()"); assertFalse(Page.asleep)
        assertTrue(InAppTrace.text(), "Spotify dropped the device while it rested" in InAppTrace.text())
    }

    @Test fun switchedOffItIsAwakeAtOnce() {
        started(); page(false); pass(31); assertTrue(d.rests)
        d.setRest(false); assertFalse(Page.asleep); pass(3600); assertFalse(d.rests)
        d.setRest(true); pass(31); assertTrue(d.rests)
        d.stop(); assertFalse(d.rests); pass(60)
    }
}
