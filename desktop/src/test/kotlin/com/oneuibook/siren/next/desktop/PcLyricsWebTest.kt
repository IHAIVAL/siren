package com.oneuibook.siren.next.desktop

import androidx.compose.ui.graphics.Color
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.browse.LyricsBrowser
import com.oneuibook.siren.next.browse.LyricsPages
import com.oneuibook.siren.next.desktop.app.report
import com.oneuibook.siren.next.desktop.ffi.BrowserListener
import com.oneuibook.siren.next.desktop.ffi.BrowserLook
import com.oneuibook.siren.next.desktop.ffi.ResultsListener
import com.oneuibook.siren.next.desktop.ffi.WebBrowserInterface
import com.oneuibook.siren.next.desktop.ffi.WebPlayerInterface
import com.oneuibook.siren.next.lyrics.GoogleResults
import com.oneuibook.siren.next.lyrics.GoogleSearch
import com.oneuibook.siren.next.lyrics.LyricsLink
import java.io.File
import java.lang.reflect.Proxy
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Google's results and the browser for a song's lyrics (docs/PC_FEATURES_PLAN.md 10.7 L4), with made-up pages: what is asked of them, and what is done with what they say. */
class PcLyricsWebTest {
    @get:Rule val tmp = TemporaryFolder()

    private val said = CopyOnWriteArrayList<String>()
    private val outside = CopyOnWriteArrayList<String>()
    private var look = Look(dark = true)
    private val host = object : PcLyricsWeb.Host {
        override fun text(id: Int) = "<$id>"
        override fun say(text: String) { said += text }
        override val look get() = this@PcLyricsWebTest.look
        override val icon = "app/siren.ico"
        override fun outside(address: String): Boolean = outside.add(address)
    }

    private fun onWindow(f: () -> Unit) = java.awt.EventQueue.invokeAndWait(f)
    /** What the browser's thread told has been done. */
    private fun settle() = onWindow {}
    private fun waitFor(what: String, done: () -> Boolean) {
        repeat(500) { if (done()) return; Thread.sleep(10) }
        throw AssertionError(what)
    }

    // ---- Google's results

    /** What was asked of the browser engine, in order. */
    private val asked = CopyOnWriteArrayList<String>()
    private val up = AtomicInteger()
    private var most = 0
    /** What a page does once it is asked for. */
    private var page: (ResultsListener) -> Unit = {}
    /** What each look at it gives. */
    private var looks: (n: Int, ResultsListener) -> Unit = { _, _ -> }
    private val engine = object {
        lateinit var told: ResultsListener
        var n = 0
        val web = Proxy.newProxyInstance(PcLyricsWebTest::class.java.classLoader, arrayOf(WebPlayerInterface::class.java)) { _, m, a ->
            when (val name = m.name.substringBefore('-')) {
                "results" -> { asked += "$name ${a[1]}"; most = maxOf(most, up.incrementAndGet()); told = a[2] as ResultsListener; n = 0; thread { page(told) } }
                "resultsRead" -> { asked += "$name ${a[1] == GoogleResults.READ}"; val (i, t) = n++ to told; thread { looks(i, t) } }
                "resultsEnd" -> { asked += name; up.decrementAndGet() }
                else -> throw AssertionError("$name is not the results'")
            }
            null
        } as WebPlayerInterface
    }

    private fun google(waits: Long = 5_000, engine: () -> WebPlayerInterface? = { this.engine.web }) =
        PcLyricsWeb(host, engine, Executor { it.run() }, waits) { _, _, _ -> throw AssertionError("no window") }
    private fun answer(vararg links: String) = JSONObject.quote(JSONObject().put("l", org.json.JSONArray(links.toList())).put("t", "a title").toString())

    @Test fun `the links are read off a page of Google's, which is thrown away then`() {
        page = { it.loaded("https://www.google.com/search?q=x") }
        // (drawn a moment after it loads)
        looks = { n, t -> t.answered(if (n == 0) answer() else answer("https://a.tistory.com/1", "javascript:x", "https://namu.wiki/w/x")) }
        val web = google()
        assertEquals(listOf("https://a.tistory.com/1", "https://namu.wiki/w/x"), web.search("Vaundy イデア 가사"))
        assertEquals(listOf("results https://www.google.com/search?hl=ko&num=10&q=Vaundy+%E3%82%A4%E3%83%87%E3%82%A2+%EA%B0%80%EC%82%AC", "resultsRead true", "resultsRead true", "resultsEnd"), asked.toList())
        assertEquals("google 1 searches, the last: 2 links; browser opened 0 times, the last: not opened", web.line())
    }

    @Test fun `a robot check is not answered, and nothing is read off it`() {
        page = { it.hostRefused("consent.google.com"); it.loaded("https://www.google.com/sorry/index?continue=https://www.google.com/search") }
        val web = google()
        assertNull(web.search("x"))
        assertEquals(listOf("results", "resultsEnd"), asked.map { it.substringBefore(' ') })
        // (what was searched for is in no report)
        assertEquals("google 1 searches, the last: a robot check, refused hosts consent.google.com; browser opened 0 times, the last: not opened", web.line())
    }

    @Test fun `without an answer, an engine or a page the other sources are asked`() {
        val slow = google(waits = 150)
        assertNull(slow.search("x"))
        assertTrue(slow.line(), "no answer in time" in slow.line())
        assertEquals("resultsEnd", asked.last())
        page = { it.failed("its process ended (1)") }
        assertNull(google().search("x"))
        assertNull(google { null }.search("x"))
        // (nor does the window's thread wait for one)
        val before = asked.size
        var on: List<String>? = listOf("asked")
        onWindow { on = google().search("x") }
        assertNull(on)
        assertEquals(before, asked.size)
    }

    @Test fun `one search at a time`() {
        page = { Thread.sleep(30); it.loaded("https://www.google.com/search") }
        looks = { _, t -> t.answered(answer("https://a.com/1")) }
        val web = google()
        List(4) { thread { web.search("$it") } }.forEach { it.join() }
        assertEquals(1, most)
        assertEquals(0, up.get())
        assertEquals(4, asked.count { it == "resultsEnd" })
    }

    // ---- the browser

    private inner class FakeWindow(val address: String, val look: BrowserLook, val told: BrowserListener) : WebBrowserInterface {
        val shown = CopyOnWriteArrayList<JSONObject>()
        val read = CopyOnWriteArrayList<String>()
        var backs = 0
        var ended = false
        val bar get() = shown.last()
        override fun show(script: String) { shown += JSONObject(script.removeSurrounding("siren(", ")")) }
        override fun read(script: String) { read += script; html?.let { told.answered(address, it) } }
        override fun back() { backs++ }
        override fun end() { if (!ended) { ended = true; told.closed(null) } }
    }

    /** What the page gives of itself, as the engine hands a script's answer on; null: it does not answer. */
    private var html: String? = JSONObject.quote("<html>한 줄\n\"둘\"</html>")
    private val windows = CopyOnWriteArrayList<FakeWindow>()
    private val linked = CopyOnWriteArrayList<Pair<String, String?>>()
    private var outcome = LyricsLink.Outcome.OK
    private var done = 0
    private var reading = 0
    private val later = CopyOnWriteArrayList<Runnable>()
    private val search = "https://www.google.com/search?q=x"

    private fun browser(io: Executor = Executor { it.run() }) = PcLyricsWeb(host, { null }, io) { address, look, told -> FakeWindow(address, look, told).also { windows += it } }
    private fun PcLyricsWeb.show(): FakeWindow {
        onWindow { assertTrue(open(search, 0xFF3366CC.toInt(), { u, h -> linked += u to h; outcome }, { done++ }, { reading++ })) }
        return windows.last().also { it.told.said("ready"); settle() }
    }
    private fun FakeWindow.press() { told.said("link"); settle(); settle() }

    @Test fun `the button links the page as it is on screen, and the window is shut`() {
        val web = browser()
        val w = web.show()
        assertEquals(search, w.address)
        w.told.at("https://namu.wiki/w/%EC%9D%B4%EB%8D%B0%EC%95%84?a=1#s-2", true)
        settle()
        assertEquals("namu.wiki", w.bar.getString("host"))
        assertEquals("/w/%EC%9D%B4%EB%8D%B0%EC%95%84?a=1#s-2", w.bar.getString("rest"))
        assertTrue(w.bar.getBoolean("back"))
        w.told.said("back"); settle()
        assertEquals(1, w.backs)
        w.press()
        assertEquals(listOf(LyricsPages.HTML), w.read.toList())
        assertEquals(listOf(search to "<html>한 줄\n\"둘\"</html>"), linked.toList())
        assertEquals(1 to 0, done to reading)
        assertTrue(w.ended)
        // (of the page nothing is told)
        assertEquals("google 0 searches, the last: not asked; browser opened 1 times, the last: asked to link: ok", web.line())
    }

    @Test fun `a video that is being read closes it too`() {
        outcome = LyricsLink.Outcome.READING
        val w = browser().show()
        w.press()
        assertEquals(0 to 1, done to reading)
        assertTrue(w.ended)
    }

    @Test fun `what does not work is said in the bar, until the page changes`() {
        val w = browser().show()
        for ((o, text) in listOf(LyricsLink.Outcome.UNSUPPORTED to R.string.lyrics_hook_unsupported, LyricsLink.Outcome.NOTHING to R.string.lyrics_hook_failed,
            LyricsLink.Outcome.HAS_TRANS to R.string.lyrics_video_has_trans, LyricsLink.Outcome.NO_FIT to R.string.lyrics_hook_no_fit)) {
            outcome = o
            w.press()
            assertEquals("<$text>", w.bar.getString("said"))
            assertFalse(w.bar.getBoolean("busy"))
        }
        assertFalse(w.ended)
        w.told.at("https://example.org/", true); settle()
        assertEquals("", w.bar.getString("said"))
        w.told.refused("http"); settle()
        assertEquals("<${R.string.pc_lyrics_web_http}>", w.bar.getString("said"))
        // (an advertisement that wants another program is nobody's business)
        w.told.at("https://example.org/2", true); w.told.refused("intent"); settle()
        assertEquals("", w.bar.getString("said"))
        assertEquals(0, done)
    }

    @Test fun `a page too long to read, or one that does not answer, is linked by its address alone`() {
        outcome = LyricsLink.Outcome.NOTHING
        val w = browser().show()
        html = "\"" + "x".repeat(LyricsPages.PAGE_MAX) + "\""
        w.press()
        html = null
        w.told.at("https://example.org/3", false); settle()
        w.press()
        assertEquals(listOf(search to null, "https://example.org/3" to null), linked.toList())
    }

    @Test fun `pressed twice it links once, and shut meanwhile it says nothing`() {
        val w = browser { later += it }.show()
        w.press(); w.press()
        assertEquals(1, later.size)
        assertTrue(w.bar.getBoolean("busy"))
        assertEquals("<${R.string.lyrics_hook_loading}>", w.bar.getString("said"))
        w.told.closed(null); settle()
        later.single().run(); settle()
        assertEquals(1, linked.size)
        assertEquals(0, done)
    }

    @Test fun `the report says that a window was shut, and why when it was the page's`() {
        val web = browser()
        web.show().told.closed(null); settle()
        assertTrue(web.line(), web.line().endsWith("browser opened 1 times, the last: open, shut"))
        web.show().told.closed("its process ended (1)"); settle()
        assertTrue(web.line(), web.line().endsWith("browser opened 2 times, the last: open, shut (its process ended (1))"))
        web.show().press()
        assertTrue(web.line(), web.line().endsWith("browser opened 3 times, the last: asked to link: ok"))
    }

    @Test fun `the bar's words are for this window alone, and what a name holds is no HTML`() {
        val web = browser()
        val (a, b) = web.show() to web.show()
        assertTrue("the one before is shut", a.ended && !b.ended)
        assertNotEquals(a.look.nonce, b.look.nonce)
        assertTrue(a.look.nonce.length >= 20)
        assertTrue("script-src 'nonce-${a.look.nonce}'" in a.look.bar)
        assertFalse("nothing left to fill in", Regex("__[A-Z0-9]+__").containsMatchIn(a.look.bar))
        assertTrue("&lt;${R.string.lyrics_hook_browser_button}>" in a.look.bar)
        assertTrue("#3366cc" in a.look.bar)
        assertEquals(0x17171Au to true, a.look.ground to a.look.dark)
        look = Look(dark = false, page = Color.Transparent)
        assertEquals(0xFFFFFFu to false, web.show().look.let { it.ground to it.dark })
    }

    @Test fun `without a window the search is in the user's own browser, with a word on what to do`() {
        // (at once, or once Windows said no)
        val none = PcLyricsWeb(host, { null }, Executor { it.run() }) { _, _, _ -> throw IllegalStateException("no WebView2") }
        onWindow { assertTrue(none.open(search, 0, { _, _ -> outcome }, {}, {})) }
        assertEquals(listOf(search), outside.toList())
        assertEquals(listOf("<${R.string.pc_lyrics_web_outside}>"), said.toList())
        val w = browser().show()
        w.told.failed("no"); settle()
        assertEquals(listOf(search, search), outside.toList())
        // (one that is replaced already opens nothing)
        val web = browser()
        val old = web.show(); web.show()
        old.told.failed("no"); settle()
        assertEquals(2, outside.size)
    }

    // ---- in the app

    @Test fun `the app's searches and its lyrics page use it, in a folder no sign-in is in`() {
        Libraries.find()
        lateinit var app: PcApp
        onWindow { app = PcApp(tmp.root) }
        try {
            assertSame(app.lyricsWeb, LyricsBrowser.window)
            assertTrue(GoogleSearch.engine != null)
            // (no engine in a test)
            assertNull(GoogleSearch.search("x"))
            assertTrue(app.report(), "lyrics on the web: google 0 searches, the last: no engine; browser opened 0 times" in app.report())
            val (own, signIns) = PcLyricsWeb.folder(tmp.root) to File(tmp.root, "web")
            assertFalse(own.path == signIns.path || own.startsWith(signIns) || signIns.startsWith(own))
            // (what the user is told to press has that name, in each language)
            for (l in listOf(Locale.KOREA, Locale.ENGLISH, Locale.JAPAN)) {
                val was = Locale.getDefault()
                Locale.setDefault(l)
                try { assertTrue("$l", app.getString(R.string.lyrics_hook_link_paste) in app.getString(R.string.pc_lyrics_web_outside)) } finally { Locale.setDefault(was) }
            }
        } finally { onWindow { app.close() }; LyricsBrowser.window = null; GoogleSearch.engine = null }
    }
}
