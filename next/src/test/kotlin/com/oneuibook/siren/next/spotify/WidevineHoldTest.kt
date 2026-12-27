package com.oneuibook.siren.next.spotify

import android.os.Looper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The tablet's player stood still for 1.2 s as it first opened: the hidden page's Widevine question waited on the main thread
 * for a DRM service that was shutting down. The services are held while the page lives, off the main thread, and the page
 * waits for nothing. What that saves only a device can say.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WidevineHoldTest {
    private val real = WidevineHold.open
    private val said = CopyOnWriteArrayList<String>()

    @Before fun page() {
        SpotifyWebDevice.starter = null
        SpotifyWebDevice.windowless = { RuntimeEnvironment.getApplication() }
    }
    @After fun back() { SpotifyWebDevice.stop(); SpotifyWebDevice.windowless = { null }; settle(); WidevineHold.open = real }

    private fun stand() = AutoCloseable { said += "closed" }
    private fun settle() { val l = CountDownLatch(1); WidevineHold.after { l.countDown() }; assertTrue(l.await(10, TimeUnit.SECONDS)) }

    @Test fun heldForAsLongAsThePageLives() {
        WidevineHold.open = { said += if (Looper.myLooper() == Looper.getMainLooper()) "opened on the main thread" else "opened"; stand() }
        SpotifyWebDevice.wake(); settle()
        SpotifyWebDevice.wake(); settle()
        assertEquals("one page, held once", listOf("opened"), said)
        assertTrue(WidevineHold.line(), WidevineHold.line().startsWith("Widevine: held, opened in"))
        SpotifyWebDevice.restart(); settle()
        assertEquals("a new page holds anew", listOf("opened", "closed", "opened"), said)
        SpotifyWebDevice.stop(); settle()
        assertEquals("closed", said.last())
        assertEquals("Widevine: let go", WidevineHold.line())
    }

    @Test fun thePageWaitsForNothing() {
        val gate = CountDownLatch(1)
        WidevineHold.open = { gate.await(20, TimeUnit.SECONDS); said += "opened"; stand() }
        SpotifyWebDevice.wake()
        SpotifyWebDevice.ready("id")
        assertTrue("the page is ready", SpotifyWebDevice.ready)
        assertTrue("while the services still open", said.isEmpty())
        // (a page that goes meanwhile leaves nothing held)
        SpotifyWebDevice.stop()
        gate.countDown(); settle()
        assertEquals(listOf("opened", "closed"), said)
    }

    @Test fun aDeviceWithoutWidevineHasItsPage() {
        WidevineHold.open = { throw android.media.UnsupportedSchemeException("none") }
        SpotifyWebDevice.wake(); settle()
        assertTrue(SpotifyWebDevice.running)
        assertEquals("Widevine: not held (UnsupportedSchemeException)", WidevineHold.line())
        assertFalse(said.contains("closed"))
    }
}
