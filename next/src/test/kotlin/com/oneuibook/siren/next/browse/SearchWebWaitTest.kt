package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.spotify.WebCatalog
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** How long a search waits for the web player's page before the developer API is asked (search speed plan R12). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SearchWebWaitTest {
    private val path = SearchState.PATH + SpotifyBrowse.enc("Vaundy")
    private fun answer(from: String) = JSONObject().put("tracks", JSONObject().put("from", from))

    /** A page that is up [upAt] on the fixture's clock. */
    private inner class Web(val f: Fixtures, val upAt: Long) : WebCatalog {
        var asked = 0
        override fun handles(path: String) = true
        override fun usable() = true
        override fun waits(path: String) = f.clock < upAt
        override fun ask(path: String, quick: Boolean): JSONObject? = if (f.clock < upAt) null else { asked++; answer("web") }
        override fun radio(seedUri: String): String? = null
    }

    private fun fixtures(name: String, upAfterMs: Long): Pair<Fixtures, Web> {
        val f = Fixtures(name)
        f.ok(path, answer("developer").toString())
        f.spotify.pause = { f.clock += it }
        val w = Web(f, f.clock + upAfterMs)
        f.spotify.web = w
        f.sent.clear()
        return f to w
    }

    private fun from(o: JSONObject) = o.getJSONObject("tracks").getString("from")

    @Test fun aSentSearchGoesToTheDeveloperApiAfterASecondAndAHalf() {
        val (f, w) = fixtures("web_wait_sent", 60_000)
        val t0 = f.clock
        assertEquals("developer", from(f.spotify.getSent(path)))
        assertEquals("one developer request", listOf("GET $path"), f.sent)
        assertTrue("after ${f.clock - t0} ms", f.clock - t0 in 1_500..1_900)
        assertEquals(0, w.asked)
    }

    @Test fun aPageThatIsUpOrComesInTimeAnswersIt() {
        val (f, w) = fixtures("web_wait_up", 0)
        val t0 = f.clock
        assertEquals("web", from(f.spotify.getSent(path)))
        assertEquals("no wait", t0, f.clock)
        val (g, _) = fixtures("web_wait_soon", 1_000)
        assertEquals("web", from(g.spotify.getSent(path)))
        assertEquals("no developer request", emptyList<String>(), f.sent + g.sent)
        assertEquals(1, w.asked)
    }

    @Test fun aPreviewWaitsAsLongAsBefore() {
        val (f, _) = fixtures("web_wait_preview", 7_000)
        assertEquals("web", from(f.spotify.get(path)))
        assertEquals(emptyList<String>(), f.sent)
        val (g, _) = fixtures("web_wait_preview_long", 60_000)
        val t0 = g.clock
        assertEquals("developer", from(g.spotify.get(path)))
        assertTrue("after ${g.clock - t0} ms", g.clock - t0 in SpotifyBrowse.WEB_WAIT_MS..SpotifyBrowse.WEB_WAIT_MS + 500)
        // (an Enter search that is over leaves nothing behind for the next preview of its term)
        val (h, _) = fixtures("web_wait_after", 6_000)
        h.spotify.getSent(path); h.spotify.erase("/search"); h.sent.clear()
        assertEquals("web", from(h.spotify.get(path)))
        assertEquals(emptyList<String>(), h.sent)
    }

    /** The developer API asked to wait: it could not answer, so the page is waited for as before. */
    @Test fun notWhileTheDeveloperApiWaits() {
        val (f, w) = fixtures("web_wait_429", 6_000)
        f.answers["/other"] = { HttpResponse(429, "{}", mapOf("Retry-After" to "600")) }
        runCatching { f.api.call("GET", "/other") }
        assertTrue(f.spotify.browseWaitMs() > 0)
        f.sent.clear()
        assertEquals("web", from(f.spotify.getSent(path)))
        assertEquals("nothing sent to the developer API", emptyList<String>(), f.sent)
        assertEquals(1, w.asked)
    }

    /** Enter while the preview of the same term is waiting already: that wait is cut, and only one request goes out. */
    @Test fun enterCutsThePreviewsWaitShort() {
        val (f, _) = fixtures("web_wait_both", 60_000)
        val waiting = CountDownLatch(1)
        val entered = CountDownLatch(1)
        f.spotify.pause = { waiting.countDown(); entered.await(5, TimeUnit.SECONDS); Thread.sleep(2); f.clock += it }
        val t0 = f.clock
        val got = ArrayList<String>()
        val preview = Thread { val o = from(f.spotify.get(path)); synchronized(got) { got += o } }.apply { start() }
        assertTrue(waiting.await(5, TimeUnit.SECONDS))
        val enter = Thread { val o = from(f.spotify.getSent(path)); synchronized(got) { got += o } }.apply { start() }
        Thread.sleep(100); entered.countDown()
        preview.join(10_000); enter.join(10_000)
        assertEquals(listOf("developer", "developer"), got)
        assertEquals(listOf("GET $path"), f.sent)
        assertTrue("after ${f.clock - t0} ms", f.clock - t0 < 2_500)
    }
}
