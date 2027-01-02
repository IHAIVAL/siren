package com.oneuibook.siren.next.spotify

import com.oneuibook.siren.next.browse.SearchTrace
import com.oneuibook.siren.next.core.ffi.Answered
import com.oneuibook.siren.next.core.ffi.BrowseMode
import com.oneuibook.siren.next.core.ffi.SpotifyHost
import com.oneuibook.siren.next.core.ffi.SpotifyPages
import com.oneuibook.siren.next.core.ffi.spotifyCanonical
import com.oneuibook.siren.next.core.ffi.spotifyFreshMs
import com.oneuibook.siren.next.core.ffi.spotifyIsWebFirst
import com.oneuibook.siren.next.core.ffi.spotifyKeepMs
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.state.Source
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * The browse side's reads (home, explore, search, library, detail pages): every GET goes through [SpotifyApi] (host
 * allow-list, 429 waits) and is kept in memory and on disk, as the old app learned to (12-02 "캐시 강화", "api 호출은
 * 중요한거에만"): a fresh answer is used without asking; an older one is still shown at once ([saved]) and used whenever
 * Spotify fails or asks the app to wait; the same path asked twice at once is sent once.
 *
 * What is asked of whom and what is kept is the core's (core/siren-sources, spotify/browse); here an answer is read into a
 * [JSONObject] once for each version of it the core has.
 */
class SpotifyBrowse(private val api: SpotifyApi, dir: File, private val now: () -> Long = System::currentTimeMillis) {
    companion object {
        const val MY_PLAYLISTS = "/me/playlists?limit=50"
        /** B2: how long a question the web player can answer waits for its page before the developer API is asked. */
        const val WEB_WAIT_MS = 8_000L

        /** B2: asked of the web player before the developer API (not my own lists, nor a search with field filters). */
        fun webFirst(p: String): Boolean = spotifyIsWebFirst(p.wire())

        /** How long an answer is used without asking again (old Spotify.cacheTtlMs). */
        fun freshMs(p: String): Long = spotifyFreshMs(p.wire())

        /** How long an answer is kept to fall back on (old Spotify.staleMaxMs). */
        fun keepMs(p: String): Long = spotifyKeepMs(p.wire())

        /** (API diet A2) One address per list, whatever size of it is asked. */
        fun canonical(p: String): String = spotifyCanonical(p.wire())

        private val ALBUM = Regex("/albums/([0-9A-Za-z]+)")

        fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

        /** The first page of [search]. */
        fun searchPath(type: String, q: String): String = "/search?type=$type&limit=10&q=${enc(q)}"
    }

    /** How long Spotify still asks browsing to wait (ms). */
    fun browseWaitMs(): Long = api.browseWaitMs()

    /**
     * Spotify's web player (0.20.0's SpotifyOpen, PORT_PLAN P6): asked first for what it can answer at once, and again,
     * waiting for its page, when the developer API refuses. Null: not used (tests, before the app sets it).
     */
    @Volatile var web: WebCatalog? = null

    /** How a wait passes (tests: their clock). */
    @Volatile internal var pause: (Long) -> Unit = { Thread.sleep(it) }

    /**
     * (ARTIST_PAGE_PLAN K5) A second copy of some answers in the app's data folder, never dropped by age: "my" artists'
     * pages, so they open after the cache is cleared, after [keepMs], and offline. [pinned] says which paths.
     */
    var pinDir: File? = null
        set(v) { field = v; core.setPinDir(v?.path?.wire()) }
    @Volatile var pinned: (String) -> Boolean = { false }

    private val core = SpotifyPages(api.core, object : SpotifyHost {
        private fun <T> of(none: T, ask: WebCatalog.() -> T): T = web?.let { w -> runCatching { w.ask() }.getOrNull() } ?: none
        override fun handles(path: String): Boolean = of(false) { handles(path) }
        override fun usable(): Boolean = of(false) { usable() }
        override fun ask(path: String): String? = of(null) { ask(path, false)?.toString()?.wire() }
        override fun askSoon(path: String, ms: Long): String? = of(null) { askSoon(path, ms)?.toString()?.wire() }
        override fun waits(path: String): Boolean = of(false) { waits(path) }
        override fun ready(path: String): Boolean = of(false) { ready(path) }
        override fun radio(seedUri: String): String? = of(null) { radio(seedUri)?.wire() }
        override fun isPinned(path: String): Boolean = runCatching { pinned(path) }.getOrDefault(false)
        override fun now(): Long = this@SpotifyBrowse.now()
        override fun pause(ms: Long) = this@SpotifyBrowse.pause(ms)
        override fun searchSent() = SearchTrace.sent(Source.SPOTIFY)
        override fun searchWaited(ms: Long) = SearchTrace.waitedForWeb(ms)
    }, dir.path.wire())

    /** Page lists loading right now ([com.oneuibook.siren.next.browse.rememberLoaded]): a pull to refresh waits for them. */
    val pageLoads = AtomicInteger()

    /** Answers the web player gave / could not give since the app started (self-test). */
    val webAnswers: Int get() = core.webCounts().answers
    val webFailed: Int get() = core.webCounts().failed
    /** Web player answers of my own lists that came back empty and were not used, and the last one's path. */
    val webEmpty: Int get() = core.webCounts().empty
    val lastWebEmpty: String? get() = core.webCounts().lastEmpty

    /** An album (its id, its answer) was read ([SongNames]); on the thread that asked. */
    @Volatile var onAlbum: (String, JSONObject) -> Unit = { _, _ -> }

    // ---- the core's answers, read

    private class Read(val version: ULong, val json: JSONObject)

    private val read = ConcurrentHashMap<String, Read>()

    /** [ask] with the version of [path]'s answer that is here already, 0 for none. */
    private fun answer(path: String, ask: (ULong) -> Answered?): JSONObject? {
        val had = read[path]
        val a = ask(had?.version ?: 0uL) ?: return null
        val json = JSONObject(a.json ?: return had!!.json)
        if (a.version != 0uL) read[path] = Read(a.version, json)
        ALBUM.matchEntire(path)?.let { onAlbum(it.groupValues[1], json) }
        return json
    }

    private val savedOnly = ThreadLocal<Boolean>()
    private val memOnly = ThreadLocal<Boolean>()

    private fun mode(): BrowseMode =
        if (savedOnly.get() != true) BrowseMode.LIVE else if (memOnly.get() == true) BrowseMode.MEMORY else BrowseMode.SAVED

    /**
     * Runs [block] answering every [get] from what is kept only (never the network): a page draws its last rows at once
     * with the same code that loads them, then loads them fresh. One within another ends with the outer one (12-24: home's
     * recent row, read from memory as it is composed, looked a name up in the kept lists so, and asked Spotify for the next
     * place there and then, on the main thread).
     */
    fun <T> fromSaved(block: () -> T): T = only(savedOnly, block)

    /**
     * Speed plan S3: [fromSaved] from what is in memory only (no file read, no JSON parse while a frame is drawn); what
     * is only on disk is [NotSaved] here and read off the main thread ([rememberLoaded]'s first value).
     */
    fun <T> fromMemory(block: () -> T): T = only(memOnly) { fromSaved(block) }

    private fun <T> only(what: ThreadLocal<Boolean>, block: () -> T): T {
        val outer = what.get()
        what.set(true)
        try { return block() } finally { if (outer == null) what.remove() else what.set(outer) }
    }

    class NotSaved(path: String) : Exception("not saved: $path")

    // ---- asking

    /** The last answer kept for [path], however old (within [keepMs]); null if none. Never touches the network. */
    fun saved(path: String): JSONObject? = answer(path) { core.saved(path.wire(), it) }

    /** Those of [paths] whose kept answer has [words] in it, as they are written there. Never touches the network. */
    fun keepWords(paths: List<String>, words: String): List<String> = core.keepWords(paths.wire(), words.wire())

    /**
     * The last answer kept for [path] however it was dropped ([forget]), within [keepMs]: what [get] falls back on when
     * Spotify cannot answer (0.0.12 feedback B/D/D+, "좋아요·내 플레이리스트 빈 카드", "불러오지 못했어요").
     */
    fun lastKept(path: String): JSONObject? =
        answer(path) { v -> runCatching { core.get(path.wire(), false, BrowseMode.SAVED, v) }.getOrNull() }

    /** GET [path] (blocking, off the main thread): fresh saved answer, else Spotify, else the saved one, else the error. */
    fun get(path: String): JSONObject = answer(path) { asked { core.get(path.wire(), false, mode(), it) } }!!

    /**
     * [get] for a search the user sent (Enter or a picked term): the web player's page is waited for 1.5 s from now
     * instead of [WEB_WAIT_MS], also where the preview of the same term waits for it already, then the developer API is
     * asked (search speed plan R12, user card 12-22 "1.5초 뒤 개발자 API로").
     */
    fun getSent(path: String): JSONObject = getSent(path) {}

    /** [old] is called when Spotify could not answer and this is what was kept, past its time. */
    fun getSent(path: String, old: () -> Unit): JSONObject = answer(path) { v -> asked { core.get(path.wire(), true, mode(), v) }.also { if (it.old) old() } }!!

    /** [path] asked now is the web player's to answer, not the developer API's (search speed plan R3). */
    fun webNow(path: String): Boolean = core.isWebNow(path.wire())

    /**
     * An answer only the web player has (Siren's own `/artists/{id}/overview`: real top songs, fans also like, About), kept
     * like the others (old Spotify.callWeb). [wait] false: a fresh kept one or null, nothing sent; true: the web player is
     * asked when none is fresh (its page may take a while to start), else the last kept one however old. Off the main thread.
     */
    fun web(path: String, wait: Boolean): JSONObject? = answer(path) { core.web(path.wire(), wait, mode(), it) }

    /**
     * (API_MIN_PLAN C12) [path] from what is kept while fresh, else from the web player only (its page waited for up to
     * [WEB_WAIT_MS]); never the developer API: null when the web player cannot answer. For background work that can wait a
     * day (the liked songs made ahead). Off the main thread.
     */
    fun webOnly(path: String): JSONObject? = answer(path) { core.webOnly(path.wire(), it) }

    /** [path] as the developer API has it at this moment, or its error; what is kept is neither used nor changed. Off the main thread. */
    fun live(path: String): JSONObject = api.call("GET", path)

    /** Spotify's own radio playlist for a song or artist uri (the web player's "Go to song radio"), or null. Off the main thread. */
    fun radio(seedUri: String): String? = core.radio(seedUri.wire())

    /** The "items" of a GET (inside [key] when the list is wrapped, as in search and followed artists). */
    fun page(path: String, key: String? = null): JSONArray {
        var o = get(path)
        if (key != null) o.optJSONObject(key)?.let { o = it }
        return o.optJSONArray("items") ?: JSONArray()
    }

    /** One search page (10, the most Spotify allows a development app since 2026); refresh [salt] walks the offsets. */
    fun search(type: String, q: String, salt: Int = 0): JSONArray {
        val base = searchPath(type, q)
        val off = (salt % 3) * 10
        val a = runCatching { page(if (off == 0) base else "$base&offset=$off", type + "s") }.getOrDefault(JSONArray())
        return if (a.length() > 0 || off == 0) a else page(base, type + "s")
    }

    // ---- what is kept

    /** Copies what is kept for [path] to the pinned copies (an artist just became "mine"); false when nothing is kept. */
    fun pin(path: String): Boolean = core.pin(path.wire())

    /** The pinned copy of [path] goes (the artist is no longer "mine"). */
    fun unpin(path: String) = core.unpin(path.wire())

    /**
     * Drops what is kept under these path prefixes (pull to refresh, a change): asked again before it is used, the old
     * answers left on disk only to fall back on until fresh ones replace them.
     */
    fun forget(vararg prefixes: String) = drop(prefixes, erase = false)

    /** Signing out: everything kept under these prefixes goes, nothing to fall back on. */
    fun erase(vararg prefixes: String) = drop(prefixes, erase = true)

    private fun drop(prefixes: Array<out String>, erase: Boolean) {
        core.forget(prefixes.asList().wire(), erase)
        read.keys.removeIf { k -> prefixes.any { k.startsWith(it) } }
    }

    // ---- changing

    /** A song was put in Spotify's queue (the up-next list asks again, API diet A4). */
    @Volatile var onQueueAdd: (() -> Unit)? = null

    /**
     * A change (like, save, follow, playlist edit): sent at once. (API_MIN_PLAN C3) A like, save or follow puts itself
     * into the kept list it changes; anything else drops what it changes, asked again next time.
     */
    fun change(method: String, path: String, body: String? = null): JSONObject {
        val r = asked { core.change(method.wire(), path.wire(), body?.wire()) }
        // (read here, not while the page that shows them is drawn)
        r.patched.forEach { p -> runCatching { saved(p) } }
        if (path.startsWith("/me/player/queue")) onQueueAdd?.invoke()
        return JSONObject(r.json)
    }
}
