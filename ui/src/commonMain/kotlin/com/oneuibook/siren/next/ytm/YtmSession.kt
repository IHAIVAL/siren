package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.core.CoreNet
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException

/**
 * Whether YouTube still takes the account's sign-in. YouTube answers a cookie it no longer takes as it answers a stranger,
 * with HTTP 200 and next to no music (the user's PC, 12-24: an empty home, a search without songs, and no song that
 * starts), and says so in every answer ("logged_in"). A browser gets its Google cookies renewed as it goes; a copy taken
 * once does not. So an answer to a stranger has the cookie read again from Siren's own YouTube page ([renew]: a cookie, or
 * null when nobody is signed in there; it throws when the page could not be asked, which says nothing of the sign-in), and
 * the request is sent once more with it. Only a cookie of the same account that YouTube takes replaces the one kept.
 *
 * The phone's and the PC's ([Ytm.session]). [ask]: the network. [over]: the sign-in is gone and the user has to sign in
 * again (told once for each cookie). [answered]: YouTube answered.
 */
class YtmSession(
    private val ask: Http = Http { method, url, headers, body ->
        CoreNet.send(method, url, headers, body?.toByteArray(), hosts = listOf("music.youtube.com")).let { a -> HttpResponse(a.code, a.body.toString(Charsets.UTF_8), a.headers.reversed().associate { it.name to it.value }) }
    },
    private val renew: () -> String?,
    private val over: () -> Unit,
    private val now: () -> Long = { System.nanoTime() / 1_000_000 },
    private val answered: () -> Unit = {},
) : Http {
    private val lines = ArrayDeque<String>()
    private val renewing = Any()
    private var triedAt: Long? = null
    private var renewed = 0
    /** The cookie that a fresh one did not help: not renewed again and again. */
    @Volatile private var lost: String? = null
    /** When YouTube last answered as to the account, and with which cookie. */
    @Volatile private var taken: Pair<String, Long>? = null
    /** The cookie that YouTube's last word was no to. */
    @Volatile private var refused: String? = null
    private val _ended = MutableStateFlow(false)
    /** Changes as [isOver] does: a screen that follows this and [YtmAuth.account] and asks [isOver] is up to date. */
    val ended: StateFlow<Boolean> = _ended

    override fun request(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
        require(YtmCatalog.isAllowedUrl(url)) { "not a YouTube Music catalogue request" }
        val cookie = headers["Cookie"]
        val what = named(url, body)
        val first = send(what, cookie, method, url, headers, body)
        if (cookie == null || !strange(first)) return first
        fun again(c: String) = YtmAuth.headersFor(c, System.currentTimeMillis() / 1000)?.let { send("$what again", c, method, url, headers + it, body) }
        // (the page behind it is asked for no more than once a minute)
        synchronized(renewing) {
            if (YtmAuth.playerCookie() == cookie) {
                val c = fresh(cookie) ?: return first
                val a = again(c) ?: return first
                // (one that YouTube does not take either is not kept in place of the old one)
                if (known(a.body) == true) {
                    if (!YtmAuth.renew(cookie, c)) return first
                    renewed++
                    _ended.value = isOver
                } else if (strange(a)) gone(cookie)
                return a
            }
        }
        // (renewed by another request meanwhile, or signed out, or somebody else signed in: that one is not asked for this)
        val own = YtmAuth.playerCookie()?.takeIf { YtmAuth.sameAccount(it, cookie) } ?: return first
        return (again(own) ?: return first).also { if (strange(it)) gone(own) }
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
        answered()
        val known = known(a.body)
        if (cookie != null && known == true) { taken = cookie to now(); if (lost == cookie) lost = null; if (refused == cookie) refused = null }
        if (cookie != null && known == false) { refused = cookie; if (taken?.first == cookie) taken = null }
        _ended.value = isOver
        note("$what: HTTP ${a.code}, ${if (cookie == null) "signed out" else when (known) { true -> "account taken"; false -> "account NOT taken"; null -> "account not told" }}, " +
            "${shape(a.body)}, ${now() - began} ms")
        return a
    }

    /** The cookie as Siren's own YouTube page has it now, when it may help in place of [old]; null: there is none. */
    private fun fresh(old: String): String? {
        if (old == lost || triedAt?.let { now() - it < AGAIN_MS } == true) return null
        triedAt = now()
        val asked = runCatching(renew)
        if (YtmAuth.playerCookie() != old) return null
        val c = asked.getOrElse { note("sign-in not renewed: Siren's YouTube page could not be asked (${it.message ?: it.javaClass.simpleName})"); return null }
        val same = c != null && YtmAuth.sameAccount(c, old)
        note("sign-in read again: " + if (c == null) "no account in Siren's YouTube page" else if (!same) "another account's, left alone" else if (c == old) "the same" else "a newer one")
        if (c != null && same && c != old) return c
        gone(old)
        return null
    }

    private fun gone(cookie: String) {
        if (cookie == lost) return
        lost = cookie
        _ended.value = isOver
        over()
    }

    /** The sign-in is one that YouTube no longer takes. */
    val isOver: Boolean get() = lost != null && lost == YtmAuth.playerCookie()

    /** YouTube's last word on the sign-in kept now was that it takes it. */
    val takes: Boolean get() = taken?.first.let { it != null && it == YtmAuth.playerCookie() }

    private fun note(line: String) = synchronized(lines) { lines += line; while (lines.size > KEPT) lines.removeFirst(); Unit }

    /** For the report: page names, counts and kinds of shelves. No title, word searched for, account, cookie or token. */
    fun report(): List<String> = listOf("youtube sign-in: " + (if (!YtmAuth.signedIn) "none" else if (isOver) "no longer taken by YouTube" else if (takes) "taken by YouTube" else if (refused == YtmAuth.playerCookie()) "not taken by YouTube, not renewed yet" else "not asked yet") + ", renewed $renewed") +
        synchronized(lines) { lines.map { "  $it" } }

    companion object {
        private const val AGAIN_MS = 60_000L
        private const val SURE_MS = 5 * 60_000L
        private const val KEPT = 12
        /** What changes nothing of the account's. */
        private val READS = listOf("browse?", "search?", "next?", "music/get_queue?")
        private val LOGGED_IN = Regex("\"key\"\\s*:\\s*\"logged_in\"\\s*,\\s*\"value\"\\s*:\\s*\"([01])\"")
        /** What every part of an answer is named with, and how many different ones a line names. */
        private const val PART = "Renderer\""
        private const val PARTS = 14
        private const val GREY = "DISPLAY_POLICY_GREY_OUT"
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

        /**
         * How large an answer is, which parts it is made of and how many of its rows are greyed out. Every part is counted, one
         * Siren does not know too: that is the one to look for when a page stays empty. Their names only, not what they hold.
         */
        internal fun shape(body: String): String {
            val parts = LinkedHashMap<String, Int>()
            var at = body.indexOf(PART)
            while (at >= 0) {
                val end = at + PART.length
                var from = at
                while (from > 0 && body[from - 1].let { it in 'a'..'z' || it in 'A'..'Z' }) from--
                var next = end
                while (next < body.length && body[next].isWhitespace()) next++
                if (from in 1 until at && body[from - 1] == '"' && next < body.length && body[next] == ':') parts.merge(body.substring(from, at), 1, Int::plus)
                at = body.indexOf(PART, end)
            }
            val said = parts.entries.take(PARTS).joinToString(" ") { "${it.key} ${it.value}" }.ifEmpty { "no parts" }
            return "${(body.length + 1023) / 1024} KB, $said" + (if (parts.size > PARTS) " (+${parts.size - PARTS} kinds)" else "") +
                ", greyed ${body.times(GREY)}"
        }

        private fun String.times(word: String): Int { var n = 0; var at = indexOf(word); while (at >= 0) { n++; at = indexOf(word, at + word.length) }; return n }
    }
}
