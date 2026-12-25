package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.desktop.meter.Meter
import com.oneuibook.siren.next.core.CoreNet
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmCatalog
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException

/**
 * Whether YouTube still takes the account's sign-in. YouTube answers a cookie it no longer takes as it answers a stranger,
 * with HTTP 200 and next to no music (the user's PC, 12-24: an empty home, a search without songs, and no song that
 * starts), and says so in every answer ("logged_in"). A browser gets its Google cookies renewed as it goes; a copy taken
 * once does not. So an answer to a stranger has the cookie read again from Siren's own YouTube page ([renew]: a cookie, or
 * null when nobody is signed in there; it throws when the page could not be asked, which says nothing of the sign-in), and
 * the request is sent once more.
 *
 * [ask]: the network. [over]: the sign-in is gone and the user has to sign in again (told once for each cookie).
 */
class PcYtmSession(
    private val ask: Http = Http { method, url, headers, body ->
        CoreNet.send(method, url, headers, body?.toByteArray(), hosts = listOf("music.youtube.com")).let { a -> HttpResponse(a.code, a.body.toString(Charsets.UTF_8), a.headers.reversed().associate { it.name to it.value }) }
    },
    private val renew: () -> String?,
    private val over: () -> Unit,
    private val now: () -> Long = { System.nanoTime() / 1_000_000 },
) : Http {
    private val lines = ArrayDeque<String>()
    private val renewing = Any()
    private var triedAt: Long? = null
    private var renewed = 0
    /** The cookie that a fresh one did not help: not renewed again and again. */
    @Volatile private var lost: String? = null
    /** When YouTube last answered as to the account, and with which cookie. */
    @Volatile private var taken: Pair<String, Long>? = null

    override fun request(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
        require(YtmCatalog.isAllowedUrl(url)) { "not a YouTube Music catalogue request" }
        val cookie = headers["Cookie"]
        val what = named(url, body)
        val first = send(what, cookie, method, url, headers, body)
        if (cookie == null || !strange(first)) return first
        // (the page behind it is asked for no more than once a minute; one that another request has renewed meanwhile is taken at once)
        if (YtmAuth.playerCookie() == cookie && !fresh(cookie)) return first
        val own = YtmAuth.headers() ?: return first
        return send("$what again", own["Cookie"], method, url, headers + own, body).also { if (strange(it)) gone(own["Cookie"]) }
    }

    /** Asks YouTube who it takes this for, unless it said so of this cookie a moment ago: a song's own player has no such answer. */
    fun sure(ask: () -> Unit) {
        val cookie = YtmAuth.playerCookie() ?: return
        if (cookie == lost || taken?.let { it.first == cookie && now() - it.second < SURE_MS } == true) return
        runCatching(ask)
    }

    private fun send(what: String, cookie: String?, method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
        var began = now()
        fun failed(e: Exception) = note("$what: no answer (${e.message ?: e.javaClass.simpleName}), ${now() - began} ms")
        val a = try {
            ask.request(method, url, headers, body)
        } catch (e: Exception) {
            failed(e)
            // (a connection that broke is not YouTube's word: what only reads is asked for once more. One that kept silent has had its time.)
            if (e !is IOException || e is SocketTimeoutException || READS.none { url.startsWith(YtmCatalog.API_BASE + it) }) throw e
            began = now()
            try { ask.request(method, url, headers, body) } catch (again: Exception) { failed(again); throw again }
        }
        Meter.start.mark("YouTube answered")
        val known = known(a.body)
        if (cookie != null && known == true) { taken = cookie to now(); lost = null }
        note("$what: HTTP ${a.code}, ${if (cookie == null) "signed out" else when (known) { true -> "account taken"; false -> "account NOT taken"; null -> "account not told" }}, " +
            "${kinds(a.body)}, ${now() - began} ms")
        return a
    }

    /** A fresh cookie in place of [old]; false: there is none. */
    private fun fresh(old: String): Boolean = synchronized(renewing) {
        if (YtmAuth.playerCookie() != old) return@synchronized YtmAuth.signedIn
        if (old == lost || triedAt?.let { now() - it < AGAIN_MS } == true) return@synchronized false
        triedAt = now()
        val asked = runCatching(renew)
        if (YtmAuth.playerCookie() != old) return@synchronized YtmAuth.signedIn
        val c = asked.getOrElse { note("sign-in not renewed: Siren's YouTube page could not be asked (${it.message ?: it.javaClass.simpleName})"); return@synchronized false }
        note("sign-in renewed: " + if (c == null) "no account in Siren's YouTube page" else if (c == old) "the same" else "yes")
        val token = YtmAuth.needsToken
        if (c == null || c == old || !YtmAuth.save(c)) { gone(old); return@synchronized false }
        YtmAuth.noteNeedsToken(token)
        renewed++
        true
    }

    private fun gone(cookie: String?) {
        if (cookie == null || cookie == lost) return
        lost = cookie
        over()
    }

    /** The sign-in is one that YouTube no longer takes. */
    val isOver: Boolean get() = lost != null && lost == YtmAuth.playerCookie()

    private fun note(line: String) = synchronized(lines) { lines += line; while (lines.size > KEPT) lines.removeFirst(); Unit }

    /** For the report: page names, counts and kinds of shelves. No title, word searched for, account, cookie or token. */
    fun report(): List<String> = listOf("youtube sign-in: " + (if (!YtmAuth.signedIn) "none" else if (isOver) "no longer taken by YouTube" else if (taken != null) "taken by YouTube" else "not asked yet") + ", renewed $renewed") +
        synchronized(lines) { lines.map { "  $it" } }

    companion object {
        private const val AGAIN_MS = 60_000L
        private const val SURE_MS = 5 * 60_000L
        private const val KEPT = 12
        /** What changes nothing of the account's. */
        private val READS = listOf("browse?", "search?", "next?", "music/get_queue?")
        private val LOGGED_IN = Regex("\"key\"\\s*:\\s*\"logged_in\"\\s*,\\s*\"value\"\\s*:\\s*\"([01])\"")
        /** The parts of a page and what stands in their place where there is nothing; not their contents. */
        private val SHELF = Regex("\"((?:music\\w*Shelf|grid|message|itemSection|continuationItem|chipCloud|musicQueue|activeAccountHeader|compactLink|multiPageMenu)Renderer)\"\\s*:")
        private val PAGE = Regex("(?:FE|SP)[a-z_A-Z]{1,60}")

        /** Whether [body] is an answer to an account; null: it does not say. */
        internal fun known(body: String): Boolean? = LOGGED_IN.find(body)?.let { it.groupValues[1] == "1" }

        /** An answer to a stranger. */
        private fun strange(a: HttpResponse) = a.code == 401 || known(a.body) == false

        /** "browse FEmusic_home", "search": a page of YouTube Music's own by its name, any other (an album, a list) without. */
        internal fun named(url: String, body: String?): String {
            val at = url.removePrefix(YtmCatalog.API_BASE).substringBefore('?')
            val o = body?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return at
            val page = o.optString("browseId")
            return at + (if (o.has("continuation")) " next page" else if (PAGE.matches(page)) " $page" else if (page.isNotEmpty()) " a page" else "") +
                if (o.optString("params").isNotEmpty()) " (filtered)" else ""
        }

        private fun kinds(body: String): String =
            SHELF.findAll(body).map { it.groupValues[1].removeSuffix("Renderer") }.groupingBy { it }.eachCount().entries
                .joinToString(" ") { "${it.key} ${it.value}" }.ifEmpty { "no shelves" }
    }
}
