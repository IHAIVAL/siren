package com.oneuibook.siren.next.desktop

import android.os.Handler
import android.os.Looper
import com.oneuibook.siren.next.desktop.ffi.SiteListener
import com.oneuibook.siren.next.desktop.ffi.WebPlayer
import com.oneuibook.siren.next.spotify.OpenPage
import com.oneuibook.siren.next.spotify.SpotifyOpen
import com.oneuibook.siren.next.spotify.WebOpen
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * The hidden page of Spotify's own web player on the PC, in the engine Spotify's player runs in ([engine]), with a profile of
 * its own there: it knows nothing of the sign-in to Spotify. What is asked of it is [SpotifyOpen]'s.
 */
class PcSpotifyOpen(private val engine: () -> WebPlayer?) : WebOpen.Maker {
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

    private inner class Page(private val e: WebPlayer, val id: UInt, private val told: WebOpen.Told) : OpenPage, SiteListener {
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
        override fun failed(reason: String) { trouble = reason; told.gone() }
    }

    /** [SelfCheck]'s own word to the page that is up. The window's thread. */
    internal fun run(js: String, then: (String?) -> Unit): Boolean = page?.run(js, then) != null

    /** For the report: no song, address or token. */
    fun line(): String = listOfNotNull(
        if (!SpotifyOpen.enabled()) "off" else if (!ready()) "no engine" else if (page == null) "no page" else "page there",
        "${pages.get()} made",
        SpotifyOpen.canvasNote?.let { "canvas " + canvas(it) },
        SpotifyOpen.lastFailure?.let { "last failure " + failure(it) },
        refused.keys.sorted().joinToString("+").ifEmpty { null }?.let { "refused hosts $it" },
        trouble,
    ).joinToString()

    companion object {
        private val MAIN = Handler(Looper.getMainLooper())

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
