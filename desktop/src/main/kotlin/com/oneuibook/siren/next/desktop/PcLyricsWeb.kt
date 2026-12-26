package com.oneuibook.siren.next.desktop

import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.browse.LyricsBrowser
import com.oneuibook.siren.next.browse.LyricsPages
import com.oneuibook.siren.next.desktop.ffi.BrowserListener
import com.oneuibook.siren.next.desktop.ffi.BrowserLook
import com.oneuibook.siren.next.desktop.ffi.ResultsListener
import com.oneuibook.siren.next.desktop.ffi.WebBrowser
import com.oneuibook.siren.next.desktop.ffi.WebBrowserInterface
import com.oneuibook.siren.next.desktop.ffi.WebPlayerInterface
import com.oneuibook.siren.next.lyrics.GoogleResults
import com.oneuibook.siren.next.lyrics.GoogleSearch
import com.oneuibook.siren.next.lyrics.LyricsLink
import java.io.File
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit.MILLISECONDS
import java.util.concurrent.TimeUnit.NANOSECONDS
import java.util.concurrent.atomic.AtomicInteger
import org.json.JSONObject

/**
 * The web for a song's lyrics on the PC, by the phone's rules: Google's results, read off a hidden page ([search]), and a browser window
 * of Siren's own whose button links the page on screen ([open]).
 *
 * Neither knows anybody. The hidden page is in the engine the app's other pages are in, in a private profile of its own; the window has
 * an engine and a folder of its own ([folder]), in private too, so nothing of it is left when it is shut. No page has a way into the app:
 * what is wanted of one is read from here. What each may open is decided in the engine's own part (web.rs `is_google`, browser.rs).
 */
class PcLyricsWeb(private val host: Host, private val engine: () -> WebPlayerInterface?, private val io: Executor, private val waits: Long = GoogleResults.TIMEOUT_MS,
                  private val make: Maker) : LyricsBrowser.Opener, AutoCloseable {
    /** What it asks of the app. */
    interface Host {
        fun text(id: Int): String
        fun say(text: String)
        /** The window's colours now. */
        val look: Look
        /** The file with Siren's icon; null: not there. */
        val icon: String?
        /** Opens an address in the user's own browser. */
        fun outside(address: String): Boolean
    }

    /** Opens the window; [WebBrowser.open], and a test's own. */
    fun interface Maker { fun open(address: String, look: BrowserLook, listener: BrowserListener): WebBrowserInterface }

    private val main = Handler(Looper.getMainLooper())

    /** The app's searches and its lyrics page use it from now on. */
    fun install() {
        GoogleSearch.engine = ::search
        LyricsBrowser.window = this
    }

    override fun close() { window?.end() }

    // ---- Google's results

    private val lock = Any()
    private val searches = AtomicInteger()
    @Volatile private var lastSearch = "not asked"
    /** Hosts the results page wanted to go to, and how often. */
    internal val refused: MutableMap<String, Int> = ConcurrentHashMap()

    /** The result links for [q], in Google's order; null when Google could not be read: a robot check, no engine, or no answer in time. Worker thread; one search at a time. */
    fun search(q: String): List<String>? {
        if (Looper.myLooper() == Looper.getMainLooper()) return null
        synchronized(lock) {
            val e = engine() ?: return null.also { lastSearch = "no engine" }
            val page = Results(e, searches.incrementAndGet().toUInt())
            // (a lookup that is called off, or an app that is closing meanwhile: no answer either)
            val links = runCatching { e.results(page.id, GoogleResults.address(q), page); page.links() }.getOrNull()
            runCatching { e.resultsEnd(page.id) }
            lastSearch = page.how
            return links
        }
    }

    /** One hidden page, thrown away after its search. */
    private inner class Results(private val e: WebPlayerInterface, val id: UInt) : ResultsListener {
        /** What the browser's thread told, for the one that waits. */
        private val told = LinkedBlockingQueue<() -> Boolean>()
        private var looks = 0
        private var found: List<String>? = null
        var how = "no answer in time"
            private set

        fun links(): List<String>? {
            val end = System.nanoTime() + MILLISECONDS.toNanos(waits)
            // (each says whether the search is over)
            while (true) if ((told.poll(end - System.nanoTime(), NANOSECONDS) ?: return null)()) return found
        }

        private fun over(what: String, links: List<String>? = null): Boolean { how = what; found = links; return true }

        override fun loaded(address: String) { told += { if (GoogleResults.robotCheck(address)) over("a robot check") else { looks = 0; look() } } }

        private fun look(): Boolean { e.resultsRead(id, GoogleResults.READ); return false }

        override fun answered(value: String) {
            told += {
                val links = GoogleResults.parse(value)
                if (GoogleResults.enough(links, looks++)) over("${links.size} links", links)
                else { main.postDelayed({ told += ::look }, GoogleResults.AGAIN_MS); false }
            }
        }

        override fun hostRefused(host: String) { refused.merge(host, 1, Int::plus) }
        override fun failed(reason: String) { told += { over(reason) } }
    }

    // ---- the browser

    /** The window that is open. The window's thread. */
    private var window: Window? = null
    private val opened = AtomicInteger()
    /** What came of the last window; no address, only what kind of thing went wrong. */
    @Volatile private var lastWindow = "not opened"

    override fun open(address: String, accent: Int, link: (String, String?) -> LyricsLink.Outcome, done: () -> Unit, reading: () -> Unit): Boolean {
        window?.end()
        val w = Window(address, link, done, reading)
        window = w
        opened.incrementAndGet()
        lastWindow = "open"
        return runCatching { w.view = make.open(address, w.look(host.look, accent), w) }.fold({ true }) { w.instead(it.javaClass.simpleName + ": " + it.message) }
    }

    /** One window, from its opening until it is shut. */
    private inner class Window(private val first: String, private val link: (String, String?) -> LyricsLink.Outcome, private val done: () -> Unit, private val reading: () -> Unit) : BrowserListener {
        @Volatile var view: WebBrowserInterface? = null
        private val nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(16).also(SecureRandom()::nextBytes))
        /** Below: the window's thread only. */
        var at = first
            private set
        private var back = false
        private var said = ""
        private var busy = false
        private var over = false
        /** The page as it is, once it has been asked for: its address and the script's answer. */
        @Volatile private var page: CompletableFuture<Pair<String, String?>>? = null

        fun look(l: Look, accent: Int): BrowserLook {
            val words = mapOf("NONCE" to nonce, "GROUND" to css(l.card), "TEXT" to css(l.text), "TEXT2" to css(l.text2), "CHIP" to css(l.chip), "ACCENT" to css(Color(accent)),
                "BACK" to html(host.text(R.string.a11y_back)), "LINK" to html(host.text(R.string.lyrics_hook_browser_button)))
            val bar = PcLyricsWeb::class.java.getResource("/lyrics_bar.html")!!.readText()
            return BrowserLook(host.text(R.string.pc_lyrics_web_title), host.icon, words.entries.fold(bar) { t, (name, value) -> t.replace("__${name}__", value) }, nonce, l.dark, (l.card.toArgb() and 0xFFFFFF).toUInt())
        }

        fun end() { over = true; view?.end() }

        fun ask(js: String, then: (String) -> Unit) { page = CompletableFuture<Pair<String, String?>>().also { p -> p.thenAccept { then(it.second.orEmpty()) } }; view?.read(js) }

        private fun draw() {
            if (over) return
            val whole = at
            val name = runCatching { Uri.parse(whole).host }.getOrNull().orEmpty()
            view?.show("siren(" + JSONObject().put("host", name).put("rest", whole.substringAfter(name, "")).put("whole", whole).put("back", back).put("said", said).put("busy", busy) + ")")
        }

        /** The user pressed the button: the page's address and its HTML as they are now go to the same place as on the phone. */
        private fun press() {
            if (busy || over) return
            val v = view ?: return
            busy = true
            said = host.text(R.string.lyrics_hook_loading)
            draw()
            val asked = CompletableFuture<Pair<String, String?>>()
            page = asked
            v.read(LyricsPages.HTML)
            val here = at
            io.execute {
                val (url, answer) = runCatching { asked.get(LyricsPages.HTML_MS, MILLISECONDS) }.getOrDefault(here to null)
                val out = runCatching { link(url, LyricsPages.decodeJsString(answer)) }.getOrDefault(LyricsLink.Outcome.NOTHING)
                main.post { linked(out) }
            }
        }

        private fun linked(out: LyricsLink.Outcome) {
            busy = false
            lastWindow = "asked to link: ${out.name.lowercase()}"
            // (as on the phone: shut meanwhile, it says nothing)
            if (over) return
            val why = LyricsPages.said(out)
            said = why?.let(host::text).orEmpty()
            draw()
            if (why != null) return
            if (out == LyricsLink.Outcome.READING) reading() else done()
            end()
        }

        /** There is no window: the search opens in the user's own browser, and they are told what to do with it. */
        fun instead(why: String): Boolean {
            over = true
            if (window === this) window = null
            lastWindow = "no window ($why)"
            return host.outside(first).also { if (it) host.say(host.text(R.string.pc_lyrics_web_outside)) }
        }

        // ---- told by the browser's thread
        override fun said(message: String) {
            main.post {
                when (message) {
                    "ready" -> draw()
                    "link" -> press()
                    "back" -> view?.back()
                }
            }
        }

        override fun at(address: String, back: Boolean) {
            main.post {
                at = address
                this.back = back
                if (!busy) said = ""
                draw()
            }
        }

        override fun answered(address: String, value: String) { page?.complete(address to value) }

        override fun refused(scheme: String) {
            refusedSchemes.merge(scheme, 1, Int::plus)
            if (scheme == "http") main.post { if (!busy) { said = host.text(R.string.pc_lyrics_web_http); draw() } }
        }

        override fun closed(why: String?) {
            main.post {
                if (!over) lastWindow += ", shut" + why?.let { " ($it)" }.orEmpty()
                over = true
                if (window === this) window = null
            }
        }
        override fun failed(reason: String) { main.post { if (!over) instead(reason) } }
    }

    /** [LyricsWebCheck]'s own look at the window that is open: where it is, and what a script in its page comes to. The window's thread. */
    internal fun at(): String? = window?.at
    internal fun ask(js: String, then: (String) -> Unit) { window?.ask(js, then) }

    /** What pages wanted to open that does not open here, and how often. */
    internal val refusedSchemes: MutableMap<String, Int> = ConcurrentHashMap()

    /** For the report: no song, search or address. */
    fun line(): String = "google ${searches.get()} searches, the last: $lastSearch" + hosts("refused hosts", refused) +
        "; browser opened ${opened.get()} times, the last: $lastWindow" + hosts("not opened", refusedSchemes)

    private fun hosts(what: String, l: Map<String, Int>) = if (l.isEmpty()) "" else ", $what " + l.keys.sorted().joinToString("+")

    companion object {
        /** Where the window's engine keeps its files, in the app's folder [dir]: never the folder of the other pages, where the sign-ins are. */
        internal fun folder(dir: File) = File(dir, "web-pages")

        private fun css(c: Color) = "#%06x".format(c.toArgb() and 0xFFFFFF)
        private fun html(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace("\"", "&quot;")

        fun of(app: PcApp, io: Executor) = PcLyricsWeb(object : Host {
            override fun text(id: Int) = app.getString(id)
            override fun say(text: String) = app.say(text).let {}
            override val look get() = app.painted ?: Look(dark = true)
            override val icon get() = app.home.here?.let { File(it, "app/siren.ico") }?.takeIf { it.isFile }?.path
            override fun outside(address: String) = LyricsBrowser.outside(app, address)
        }, { app.spotify.web }, io) { address, look, listener -> WebBrowser.open(folder(app.dir).path, address, look, listener) }
    }
}
