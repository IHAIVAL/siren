package com.oneuibook.siren.next.ytm

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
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
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog
import java.util.concurrent.TimeUnit

/** The phone reads its YouTube Music sign-in again from the app's own browser (docs/YTM_NO_MUSIC_PLAN.md NM2). */
@RunWith(RobolectricTestRunner::class)
class YtmRenewTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val home = YtmCatalog.ORIGIN + "/"
    private val pages = ArrayList<WebView>()

    @Before fun pages() {
        YtmLogin.page = { c -> WebView(c).also { pages += it } }
        CookieManager.getInstance().removeAllCookies(null)
        YtmAuth.init(app.getSharedPreferences("ytmrenew", Context.MODE_PRIVATE))
    }

    @After fun out() {
        YtmLogin.page = ::WebView
        Ytm.http = com.oneuibook.siren.next.spotify.UrlHttp
        YtmLogin.signOut()
    }

    /** Asks on a worker as [YtmSession] does; [then] with the page once it is loading. */
    private fun ask(then: (WebView) -> Unit): Result<String?> {
        var got: Result<String?>? = null
        val n = pages.size
        val t = Thread { got = runCatching { YtmLogin.renewed(app) } }.apply { start() }
        val until = System.nanoTime() + 10_000_000_000
        var told = false
        while (t.isAlive && System.nanoTime() < until) {
            shadowOf(Looper.getMainLooper()).idle()
            if (!told && pages.size > n) { told = true; then(pages.last()) }
            Thread.sleep(2)
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse("still asking", t.isAlive)
        return got!!
    }

    private fun WebView.landed() {
        shadowOf(this).webViewClient.onPageFinished(this, home)
        shadowOf(Looper.getMainLooper()).idleFor(5, TimeUnit.SECONDS)
    }

    @Test fun theCookieIsReadOnceThePageHasRenewedIt() {
        val got = ask { web ->
            assertEquals(home, shadowOf(web).lastLoadedUrl)
            assertFalse(web.settings.allowFileAccess || web.settings.allowContentAccess)
            CookieManager.getInstance().setCookie(home, "SAPISID=renewed/ONE")
            web.landed()
        }
        assertEquals("renewed/ONE", YtmAuth.sapisid(got.getOrThrow()!!))
        assertTrue("the page is closed", shadowOf(pages.single()).wasDestroyCalled())
    }

    @Test fun nobodySignedInThereIsAnAnswerAndAPageThatDidNotLoadIsNone() {
        assertNull(ask { it.landed() }.getOrThrow())
        assertTrue(ask { shadowOf(it).webViewClient.onRenderProcessGone(it, null) }.exceptionOrNull() is YtmLogin.Unasked)
        assertTrue(pages.all { shadowOf(it).wasDestroyCalled() })
        assertTrue("never on the main thread", runCatching { YtmLogin.renewed(app) }.exceptionOrNull() is YtmLogin.Unasked)
    }

    @Test fun signingOutOrInEndsTheAsking() {
        assertTrue(ask { YtmLogin.signOut() }.exceptionOrNull() is YtmLogin.Unasked)
        val a = Robolectric.buildActivity(Activity::class.java).setup().get()
        assertTrue(ask { YtmLogin.open(a) }.exceptionOrNull() is YtmLogin.Unasked)
        // (the window is open: its own page is the one that counts)
        val n = pages.size
        assertTrue(ask {}.exceptionOrNull() is YtmLogin.Unasked)
        assertEquals(n, pages.size)
        ShadowDialog.getLatestDialog().dismiss()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("and once it is closed the page is asked again", ask { it.landed() }.isSuccess)
    }

    @Test fun onlyTheSignInsPagesOpenThere() {
        fun to(u: String) = object : WebResourceRequest {
            override fun getUrl(): Uri = Uri.parse(u)
            override fun isForMainFrame() = true
            override fun isRedirect() = false
            override fun hasGesture() = false
            override fun getMethod() = "GET"
            override fun getRequestHeaders() = emptyMap<String, String>()
        }
        ask { web ->
            val c = shadowOf(web).webViewClient
            for (u in listOf("https://example.org/", "http://music.youtube.com/", "file:///data/x", "intent://x")) assertTrue(u, c.shouldOverrideUrlLoading(web, to(u)))
            assertFalse(c.shouldOverrideUrlLoading(web, to("https://accounts.google.com/x")))
            web.landed()
        }
    }

    /** With the cookies of a sign-in YouTube no longer takes, the window closed at once and kept that one again. */
    @Test fun signingInAgainBeginsWithoutTheDeadCookies() {
        val dead = "SAPISID=dead/ONE"
        CookieManager.getInstance().setCookie(home, dead)
        assertTrue(YtmAuth.save(dead))
        val s = YtmSession({ _, _, _, _ -> com.oneuibook.siren.next.spotify.HttpResponse(401, "") }, renew = { null }, over = {})
        Ytm.http = s
        s.request("POST", YtmCatalog.API_BASE + "browse?x", YtmAuth.headers()!!, null)
        assertTrue(s.isOver)
        YtmLogin.open(Robolectric.buildActivity(Activity::class.java).setup().get())
        assertNull(YtmAuth.sapisid(CookieManager.getInstance().getCookie(home).orEmpty()))
        assertEquals("the kept one goes only when another one is there", dead, YtmAuth.playerCookie())
        ShadowDialog.getLatestDialog().dismiss()
    }
}
