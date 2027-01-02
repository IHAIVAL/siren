package com.oneuibook.siren.next.spotify.soloist

import android.app.Activity
import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.spotify.SpotifyWebDevice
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
import org.robolectric.annotation.Config

/** The phone's web player as one of two: off Spotify's list of devices while the other is used, and back with a page of its own. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PhoneWebTest {
    private val d = SpotifyWebDevice
    private val signed = d.signedIn
    private val told = mutableListOf<String>()
    private lateinit var act: Activity
    private lateinit var web: PhoneWeb

    @Before fun up() {
        d.stop()
        d.signedIn = { true }
        d.starter = null
        act = Robolectric.buildActivity(Activity::class.java).setup().get()
        java.io.File(act.cacheDir, "spotify_sdk.js").writeText("//".repeat(2000))
        web = PhoneWeb(act.applicationContext)
        web.listener = object : InAppListener {
            override fun onReady(deviceId: String) { told += "ready $deviceId" }
            override fun onState(state: SdkState) { told += state.trackId }
            override fun onNoState() { told += "nothing" }
            override fun onError(kind: String, message: String) { told += "$kind $message" }
        }
    }
    @After fun down() { if (d.off) d.comeBack(act); d.starter = null; d.stop(); d.signedIn = signed }

    @Test fun `off, no page is made whoever asks, and back it is there at once`() {
        d.start(act)
        assertTrue(d.running)
        d.ready("dev1")
        assertEquals(listOf("dev1", true, false, false), listOf(web.deviceId, web.ready, web.resting, web.connecting))
        web.rest()
        assertTrue(web.resting)
        assertFalse("its page is gone, and with it the device", d.running || web.ready)
        assertNull(web.deviceId)
        d.start(act); d.wake(); d.restart()
        assertFalse(d.running)
        web.connect()
        assertTrue("a page without a window, as there is none", d.running && web.connecting && !web.resting)
        d.start(act)
        assertTrue("Siren opened: the same page in its window", d.running && web.connecting)
        web.close()
        assertFalse(d.running)
    }

    @Test fun `with a window open its page comes there, by the way it always came`() {
        var opened = 0
        d.starter = { opened++; d.start(act) }
        web.rest(); web.connect()
        assertEquals(1, opened)
        web.connect()
        assertEquals("one page", 1, opened)
        // (the account is signed out: nothing of Siren's plays, but the web player is this phone's again)
        web.rest(); d.signedIn = { false }; web.signOut()
        assertFalse(web.resting || d.running)
    }

    @Test fun `it tells what the page tells`() {
        val l = d.listener!!
        l.onReady("x"); l.onNoState(); l.onError("a", "b")
        l.onState(SdkState(false, 0, 1, false, 0, "", "song", "spotify:track:song", "S", "", "", listOf("A"), emptyList(), emptyList()))
        assertEquals(listOf("ready x", "nothing", "a b", "song"), told)
        assertEquals("the name is the same with a page and without one", d.nameOf(act), d.nameOf(act.applicationContext))
    }
}
