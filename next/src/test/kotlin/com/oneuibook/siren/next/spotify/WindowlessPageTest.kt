package com.oneuibook.siren.next.spotify

import android.app.Activity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * docs/ANDROID_AUTO_PLAN.md 4.1: the in-app Spotify player started from the car, with no window of Siren's open. Whether
 * such a page sounds only a phone can say; here: it is made only where it may be, and a window opened later takes the same one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WindowlessPageTest {
    private val notes = ArrayList<String>()
    @After fun back() { SpotifyWebDevice.stop(); SpotifyWebDevice.windowless = { null }; SpotifyWebDevice.onAlone = {} }

    @Test fun aPageIsMadeWithoutAWindowOnlyWhereItMay() {
        SpotifyWebDevice.starter = null
        SpotifyWebDevice.onAlone = { notes += it }
        SpotifyWebDevice.windowless = { null }
        SpotifyWebDevice.wake(); assertFalse(SpotifyWebDevice.running)
        SpotifyWebDevice.restart(); assertFalse(SpotifyWebDevice.running)

        SpotifyWebDevice.windowless = { RuntimeEnvironment.getApplication() }
        SpotifyWebDevice.wake(); assertTrue(SpotifyWebDevice.running); assertEquals(1, notes.size)
        SpotifyWebDevice.wake(); assertEquals("one page", 1, notes.size)
        SpotifyWebDevice.ready("id"); assertTrue(SpotifyWebDevice.ready); assertTrue(notes.last(), notes.last().startsWith("ready after"))
        // Siren opens: the page that plays goes into its window, and is not made again
        val a = Robolectric.buildActivity(Activity::class.java).setup().get()
        SpotifyWebDevice.start(a); assertTrue("the same page", SpotifyWebDevice.ready)
        val box = a.findViewById<android.view.ViewGroup>(android.R.id.content)
        assertTrue((0 until box.childCount).any { box.getChildAt(it) is android.webkit.WebView })
        SpotifyWebDevice.detach(a); assertTrue(SpotifyWebDevice.running)
    }
}
