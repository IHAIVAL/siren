package com.oneuibook.siren.next.desktop

import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import com.oneuibook.siren.next.desktop.ffi.GrantListener
import com.oneuibook.siren.next.desktop.ffi.PassListener
import com.oneuibook.siren.next.desktop.ffi.SessionListener
import com.oneuibook.siren.next.desktop.ffi.SiteListener
import com.oneuibook.siren.next.desktop.ffi.WebPlayerInterface
import com.oneuibook.siren.next.link.HandoverHost
import com.oneuibook.siren.next.settings.SignIns
import com.oneuibook.siren.next.spotify.OpenPage
import com.oneuibook.siren.next.spotify.SpotifyOpen
import com.oneuibook.siren.next.spotify.WebOpen
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The hidden page of Spotify's own web player on the PC, in the engine Spotify's player runs in ([engine]), with a profile of
 * its own there: it knows nothing of the sign-in to Spotify. What is asked of it is [SpotifyOpen]'s.
 *
 * The user can sign in to it on Spotify's own page ([signIn]), as on the phone, for the Canvases (user's card 2026-12-25). The
 * session stays in the engine's profile: the app is told only that there is one ([signedIn], kept for the next start). It leaves the
 * engine, or comes into it, in one way: from or to another of the user's Sirens, when they ask for it ([passing]).
 */
class PcSpotifyOpen(private val prefs: SharedPreferences, private val engine: () -> WebPlayerInterface?) : WebOpen.Maker {
    private val session = MutableStateFlow(prefs.getBoolean(SIGNED_IN, false))
    val signedIn: StateFlow<Boolean> = session
    /** Somebody is signed in to the page from now on. The window's thread. */
    var found: () -> Unit = {}
    /** The steps of the last sign-in, hosts only (the phone's EventLogs.signIn). */
    private val steps = ArrayDeque<String>()
    private val pages = AtomicInteger()
    /** The one page there is. */
    @Volatile private var page: Page? = null
    /** Hosts the page wanted to go to, and how often. */
    val refused: MutableMap<String, Int> = ConcurrentHashMap()
    @Volatile private var trouble: String? = null

    override fun ready(): Boolean = engine() != null

    override fun open(first: String, told: WebOpen.Told): OpenPage? {
        val e = engine() ?: return null
        return Page(e, pages.incrementAndGet().toUInt(), told).also { page = it; e.site(it.id, first, it) }
    }

    internal fun signed(there: Boolean) {
        if (session.value == there) return
        session.value = there
        prefs.edit().putBoolean(SIGNED_IN, there).apply()
        if (there) MAIN.post { found() }
    }

    private fun step(what: String) = synchronized(steps) { if (steps.lastOrNull() != what) steps += what; while (steps.size > STEPS) steps.removeFirst() }

    /**
     * Opens Spotify's own sign-in for its web player. On the browser's thread: [elsewhere], once, when the user takes Google's, Facebook's
     * or Apple's, which it may not go to; [failed] with what went wrong.
     */
    fun signIn(title: String, elsewhere: () -> Unit, failed: (String) -> Unit) {
        val e = engine() ?: return failed("no browser engine")
        e.signInSite(title, object : SessionListener {
            private var hinted = false
            override fun at(host: String) = step(host)
            override fun signedIn() {
                step("signed in")
                // (the page of before has nobody in it)
                SpotifyOpen.anew { signed(true) }
            }
            override fun closed() = step("closed")
            override fun hostRefused(host: String) {
                step("refused $host")
                if (!hinted && SpotifyOpen.socialProvider(host)) { hinted = true; elsewhere() }
            }
            override fun failed(reason: String) { step(reason); failed(reason) }
        })
    }

    /** Nothing of the session stays in Siren's browser. */
    fun signOut() {
        signed(false)
        SpotifyOpen.anew { engine()?.forgetSite() }
    }

    /**
     * Opens Spotify's sign-in ([address]: SpotifyAuth.grantUrl) for another of the user's devices, in a window beside the player, which
     * goes on as it is: as who is signed in to the page here, if anybody is, so that nobody types the password again. On the browser's
     * thread, once: [back] with the address it came back with, or null: closed. False: no engine.
     */
    fun signInOther(address: String, title: String, back: (String?) -> Unit): Boolean {
        val e = engine() ?: return false
        e.signInOther(address, title, signedIn.value, object : GrantListener {
            override fun returned(address: String) = back(address)
            override fun closed() = back(null)
            override fun hostRefused(host: String) { refused.merge(host, 1, Int::plus) }
            override fun failed(reason: String) { trouble = reason; back(null) }
        })
        return true
    }

    fun endOther() { engine()?.signInOtherEnd() }

    /** The session on its way to or from another Siren ([com.oneuibook.siren.next.link.Handover]). */
    val passing: HandoverHost.WebSession = object : HandoverHost.WebSession {
        override val there get() = signedIn.value && ready()

        override fun read(then: (SignIns.Web?) -> Unit) {
            val e = engine() ?: return then(null)
            e.siteSession(told { dc, key -> then(dc?.let { SignIns.Web(it, key) }) })
        }

        override fun put(s: SignIns.Web, then: (Boolean) -> Unit) {
            val e = engine() ?: return then(false)
            // (the page of before is somebody else's)
            SpotifyOpen.anew {
                e.siteSessionPut(s.dc, s.key, told { dc, key ->
                    signed(dc != null)
                    then(dc == s.dc && key == s.key)
                })
            }
        }

        /** [f] hears once; of an engine that does not answer, after a while, that there is none. */
        private fun told(f: (String?, String?) -> Unit): PassListener {
            val open = AtomicBoolean(true)
            fun tell(dc: String?, key: String?) { if (open.getAndSet(false)) f(dc, key) }
            MAIN.postDelayed({ tell(null, null) }, PASS_MS)
            return object : PassListener {
                override fun there(dc: String?, key: String?) = tell(dc, key)
                override fun failed(reason: String) { trouble = reason; tell(null, null) }
            }
        }
    }

    private inner class Page(private val e: WebPlayerInterface, val id: UInt, private val told: WebOpen.Told) : OpenPage, SiteListener {
        private val asks = AtomicInteger()
        private val waiting = ConcurrentHashMap<UInt, (String?) -> Unit>()

        override fun run(js: String, then: ((String?) -> Unit)?) {
            val ask = then?.let { asks.incrementAndGet().toUInt().also { n -> waiting[n] = then } }
            e.siteRun(id, js, ask)
        }

        override fun load(url: String) = e.siteLoad(id, url)

        override fun close() {
            waiting.clear()
            if (page === this) page = null
            e.siteEnd(id)
        }

        // ---- told by the browser's thread
        override fun said(message: String) = told.said(message)
        override fun answered(ask: UInt, value: String) { MAIN.post { waiting.remove(ask)?.invoke(value) } }
        override fun hostRefused(host: String) { refused.merge(host, 1, Int::plus) }
        // (a session ends on Spotify's side too)
        override fun session(there: Boolean) { if (page === this) signed(there) }
        override fun failed(reason: String) { trouble = reason; told.gone() }
    }

    /** [SelfCheck]'s own word to the page that is up. The window's thread. */
    internal fun run(js: String, then: (String?) -> Unit): Boolean = page?.run(js, then) != null

    /** For the report: no song, address or token. */
    fun line(): String = listOfNotNull(
        if (!SpotifyOpen.enabled()) "off" else if (!ready()) "no engine" else if (page == null) "no page" else "page there",
        "${pages.get()} made",
        if (session.value) "signed in" else "nobody signed in",
        synchronized(steps) { steps.joinToString(" > ") }.ifEmpty { null }?.let { "sign-in: $it" },
        SpotifyOpen.canvasNote?.let { "canvas " + canvas(it) },
        SpotifyOpen.lastFailure?.let { "last failure " + failure(it) },
        refused.keys.sorted().joinToString("+").ifEmpty { null }?.let { "refused hosts $it" },
        trouble,
    ).joinToString()

    companion object {
        private val MAIN = Handler(Looper.getMainLooper())
        /** Whether somebody was signed in when it was last known: of this PC, so in no backup. */
        internal const val SIGNED_IN = "pc_spotify_web"
        private const val STEPS = 12
        private const val PASS_MS = 15_000L

        /** [SpotifyOpen.canvasNote]: of an answer that was no Canvas only its status. */
        internal fun canvas(note: String): String = if (note.first().isDigit()) note.takeWhile { it.isDigit() } else note

        /** [SpotifyOpen.lastFailure] without what follows of the answer: its shape, and what the reader said of its values. */
        internal fun failure(note: String): String = note.substringBefore('\n').let { l ->
            val (what, why) = l.substringBefore(": ") to l.substringAfter(": ", "")
            val word = why.substringBefore(' ')
            "$what: " + if (word.endsWith("Exception")) word else why
        }
    }
}
