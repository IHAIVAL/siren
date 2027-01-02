package com.oneuibook.siren.next.spotify

import android.net.Uri
import android.os.Looper
import android.webkit.ValueCallback
import android.webkit.WebResourceRequest
import android.webkit.WebView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.util.ReflectionHelpers
import java.time.Duration

/** The audit's SERVICES-1: the hidden page that did not come up (the app opened with no network) is let go of, and opened again. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [SpotifyOpenAgainTest.Page::class])
class SpotifyOpenAgainTest {
    /** A page with no session ever in it. */
    @Implements(WebView::class)
    class Page : org.robolectric.shadows.ShadowWebView() {
        @Implementation override fun evaluateJavascript(s: String, cb: ValueCallback<String>?) { scripts += s; cb?.onReceiveValue("\"n\"") }
        @Implementation override fun loadUrl(u: String) { super.loadUrl(u); loads += u }
        companion object { val loads = ArrayList<String>(); val scripts = ArrayList<String>() }
    }

    private val open = SpotifyOpen
    private val album = "/albums/4aawyAB9vmqN3uQ7FjRGTy"
    private fun set(name: String, v: Any) { runCatching { ReflectionHelpers.setField(open, name, v) } }
    private fun page(): WebView? = ReflectionHelpers.getField(open, "page")
    private fun pass(seconds: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))
    private fun fresh() { set("failedUntil", 0L); set("gaveUp", false); set("warmedAt", 0L) }

    private val real = WidevineHold.open
    private val drm = java.util.concurrent.CopyOnWriteArrayList<String>()
    private fun settle() { val l = java.util.concurrent.CountDownLatch(1); WidevineHold.after { l.countDown() }; assertTrue(l.await(10, java.util.concurrent.TimeUnit.SECONDS)) }

    @Before fun up() {
        WidevineHold.open = { drm += "opened"; AutoCloseable { drm += "closed" } }
        val c = RuntimeEnvironment.getApplication()
        open.init(c, c.getSharedPreferences("open_again", 0), false)
        set("off", false); fresh()
        Page.loads.clear()
        open.foreground(true); pass(3)
        assertEquals(1, Page.loads.size); assertNotNull(page())
    }

    @After fun down() {
        open.foreground(false)
        open.leaveOut(true); pass(1); open.leaveOut(false)
        fresh(); set("off", true)
        settle(); WidevineHold.open = real
    }

    /** Settings > Debug's trial: off as it comes; on, the page starts anew and is told there is no Widevine, before anything else. */
    @Test fun onlyWithTheSwitchOnThePageIsRefusedWidevine() {
        val refusal = "requestMediaKeySystemAccess"
        assertEquals("hook", open.atStart("hook", false))
        val on = open.atStart("hook", true)
        assertTrue(on, refusal in on && "Promise.reject(" in on && "'NotSupportedError'" in on && on.endsWith("\nhook"))

        fun started(): String { Page.scripts.clear(); shadowOf(page()!!).webViewClient.onPageStarted(page()!!, "https://open.spotify.com/", null); return Page.scripts.single() }
        assertFalse("off as it comes", open.refusesDrm())
        assertFalse(refusal in started()); assertFalse("refused" in WidevineHold.line())
        try {
            val before = page()
            open.refuseDrm(true); pass(3)
            assertTrue("a new page", page() != null && page() !== before)
            assertTrue(refusal in started())
            assertTrue(WidevineHold.line(), WidevineHold.line().endsWith("; refused in the catalog page (Debug switch)"))
        } finally { open.refuseDrm(false); pass(3) }
        assertFalse(refusal in started())
    }

    /** A tablet's frame record: 802 ms in MediaDrm on the main thread as this page started, with nothing held. */
    @Test fun thePageHoldsWidevineForAsLongAsItLives() {
        settle()
        assertEquals(listOf("opened"), drm); assertEquals("held by catalog", WidevineHold.now)
        open.reword(); pass(3); settle()
        assertEquals("another page", 2, Page.loads.size)
        assertEquals("the one before let go once, the new one holds", listOf("opened", "closed", "opened"), drm)
        assertEquals("held by catalog", WidevineHold.now)
        open.leaveOut(true); pass(1); settle()
        assertNull(page())
        assertEquals(listOf("opened", "closed", "opened", "closed"), drm)
        open.leaveOut(false)
    }

    @Test fun aPageThatDidNotComeUpGoesAndTheNextQuestionOpensAnother() {
        pass(20); assertNotNull("still waited for", page())
        pass(12)
        assertNull("not kept with nothing in it", page())
        assertFalse("nobody waits for it meanwhile", open.waits(album))
        assertEquals(1, Page.loads.size)
        set("failedUntil", 0L) // (a while later)
        assertTrue(open.waits(album)); pass(1)
        assertEquals(2, Page.loads.size); assertNotNull(page())
    }

    @Test fun theNetworkComeBackOpensItAtOnce() {
        pass(32); assertNull(page())
        open.networkBack(); pass(1)
        assertEquals(2, Page.loads.size); assertNotNull(page())
        // (a page on its way is left alone)
        open.networkBack(); pass(1)
        assertEquals(2, Page.loads.size)
    }

    @Test fun noNetworkIsKnownFromThePageItself() {
        val w = page()!!
        fun error(main: Boolean) { shadowOf(w).webViewClient.onReceivedError(w, Request(main), null); pass(1) }
        error(main = false); assertNotNull("a picture of it did not come", page())
        error(main = true); assertNull(page())
    }

    @Test fun itsEngineGoneItIsOpenedAgainToo() {
        val w = page()!!
        assertTrue("the app stays", shadowOf(w).webViewClient.onRenderProcessGone(w, null)); pass(1)
        assertNull(page())
        set("failedUntil", 0L)
        assertTrue(open.waits(album)); pass(1)
        assertEquals(2, Page.loads.size)
    }

    private class Request(private val main: Boolean) : WebResourceRequest {
        override fun getUrl(): Uri = Uri.parse("https://open.spotify.com/")
        override fun isForMainFrame() = main
        override fun isRedirect() = false
        override fun hasGesture() = false
        override fun getMethod() = "GET"
        override fun getRequestHeaders() = emptyMap<String, String>()
    }
}
