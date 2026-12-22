package com.oneuibook.siren.next.spotify

import com.oneuibook.siren.next.browse.SearchTrace
import com.oneuibook.siren.next.state.Source
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * The browse side's reads (home, explore, search, library, detail pages): every GET goes through [SpotifyApi] (host
 * allow-list, 429 waits) and is kept in memory and on disk, as the old app learned to (12-02 "캐시 강화", "api 호출은
 * 중요한거에만"): a fresh answer is used without asking; an older one is still shown at once ([saved]) and used whenever
 * Spotify fails or asks the app to wait; the same path asked twice at once is sent once.
 */
class SpotifyBrowse(
    private val api: SpotifyApi,
    private val dir: File,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private class Saved(val at: Long, val json: JSONObject)

    private val mem = ConcurrentHashMap<String, Saved>()
    private val flying = ConcurrentHashMap<String, CompletableFuture<JSONObject>>()
    /** When the answer on disk for a dropped path was saved: [saved] need not read the file again to find it dropped. */
    private val staleAt = ConcurrentHashMap<String, Long>()

    companion object {
        private const val MIN = 60_000L
        const val MY_PLAYLISTS = "/me/playlists?limit=50"
        /** B2: how long a question the web player can answer waits for its page before the developer API is asked. */
        const val WEB_WAIT_MS = 8_000L
        /** Search speed plan R12 (user card 12-22 "1.5초 뒤 개발자 API로"): as long as this for a search sent with Enter. */
        const val SENT_WAIT_MS = 1_500L

        /** A term typed on the search page ([com.oneuibook.siren.next.browse.SearchState.PATH]). */
        internal const val TERM_SEARCH = "/search?type=track,artist,album"

        private val FILTER = Regex("\\b(tag|year|genre):")

        /**
         * B2: asked of the web player before the developer API. Not a search with field filters (`tag:new`, `year:`,
         * `genre:`): the web player's search drops them (SpotifyOpenMap.searchTerm), and home's "new albums" and the
         * explore shelves came out different (API_MIN_PLAN §4); those ask the web player only when the API cannot answer.
         */
        fun webFirst(p: String): Boolean = !mine(p) && !(p.startsWith("/search") &&
            FILTER.containsMatchIn(runCatching { java.net.URLDecoder.decode(p, "UTF-8") }.getOrDefault(p)))

        /**
         * My own library and playlists (0.0.14 b63 "spotify 계정에 있는 좋아요랑 플리 가져오기는 해야할거아니야": the web
         * player's library answers, never seen signed in, came back empty and were kept 6 h): the developer API first,
         * the web player only when it asks to wait or refuses, and an empty web list is no answer.
         */
        fun mine(p: String) = p.startsWith("/me/tracks") || p.startsWith("/me/playlists") || p.startsWith("/me/albums") ||
            p.startsWith("/me/following") || p.startsWith("/playlists/")

        /** A list answer with nothing in it (its items, or its artists' / tracks' items, empty). */
        fun hollow(j: JSONObject): Boolean {
            val items = j.optJSONArray("items") ?: j.optJSONObject("artists")?.optJSONArray("items")
                ?: j.optJSONObject("tracks")?.optJSONArray("items") ?: j.optJSONObject("items")?.optJSONArray("items") ?: return false
            return items.length() == 0
        }

        /** A web player answer for [p] that is no answer: an empty list of my own (see [mine]). */
        fun webHollow(p: String, j: JSONObject) = mine(p) && hollow(j)

        /** Developer-API answers after which the web player is asked (see [fetch]). */
        private val WEB_AFTER = setOf(429, 403, 404)
        private const val HOUR = 60 * MIN
        private const val DAY = 24 * HOUR

        private fun fixed(p: String) = p.startsWith("/albums/") || p.startsWith("/tracks/")
        private fun slow(p: String) = p.startsWith("/artists/") || fixed(p) || p.startsWith("/search")

        /** How long an answer is used without asking again (old Spotify.cacheTtlMs). */
        fun freshMs(p: String): Long = when {
            // (API_MIN_PLAN C4: the user's own lists 30 min → 6 h; a pull to refresh asks at once, the app's own likes,
            // saves and follows patch them (C3), and home's recent row leads with the places the app played itself)
            p.startsWith("/me/player/recently-played") -> 6 * HOUR
            // (API_MIN_PLAN C5: Spotify's own top lists change slowly: 6 months and all time 7 days, the last 4 weeks a
            // day; the profile 7 days)
            p.startsWith("/me/top/") -> if (p.contains("time_range=short_term")) DAY else 7 * DAY
            p == "/me" -> 7 * DAY
            p.startsWith("/me/") -> 6 * HOUR
            p.startsWith("/playlists/") -> 30 * MIN
            fixed(p) -> 7 * DAY
            // (API_MIN_PLAN C6: explore's genre and era shelves are searches with filters, the same for days: 7 days;
            // "new" ones a day)
            p.startsWith("/search") && !webFirst(p) -> if (p.contains("tag%3Anew") || p.contains("tag:new")) DAY else 7 * DAY
            p.startsWith("/search") -> 6 * HOUR
            slow(p) -> DAY
            else -> 30 * MIN
        }

        /** How long an answer is kept to fall back on (old Spotify.staleMaxMs). */
        fun keepMs(p: String): Long = when {
            fixed(p) -> 60 * DAY
            p.startsWith("/me/top/") || p == "/me" -> 30 * DAY
            slow(p) -> 30 * DAY
            else -> DAY
        }

        /** Live answers that are never kept. */
        fun cacheable(p: String) = !(p.startsWith("/me/player") && !p.startsWith("/me/player/recently-played")) &&
            !p.contains("/contains")

        private val LIMIT = Regex("([?&])limit=(\\d+)")
        private val ONE_PLAYLIST = Regex("^/playlists/[^/?]+\\?fields=.*$")
        private val ARTIST_RECORDS = Regex("^/artists/[^/?]+/albums\\?include_groups=album,single(&limit=\\d+)?$")
        private val FULL_LISTS = listOf("/me/top/artists?", "/me/top/tracks?", "/me/tracks?", "/me/albums?", "/me/playlists?", "/me/following?type=artist")

        /**
         * (API diet A2) One address per list: the same list asked with different sizes was asked and kept once per size.
         * Every size of these lists is asked as its largest page (50; an artist's albums and singles as 10, the most a
         * development app gets) and cut to the size asked; a playlist asked for some fields only is asked whole (the
         * same address its page uses).
         */
        fun canonical(p: String): String = when {
            ONE_PLAYLIST.matches(p) -> p.substringBefore('?')
            ARTIST_RECORDS.matches(p) -> p.substringBefore('&') + "&limit=10"
            FULL_LISTS.any { p.startsWith(it) } && LIMIT.containsMatchIn(p) && !p.contains("offset=") -> p.replace(LIMIT, "$1limit=50")
            else -> p
        }

        /** The size [p] asked for, when its answer is a cut of a larger one (else null). */
        fun cutTo(p: String): Int? {
            val c = canonical(p)
            if (c == p) return null
            val asked = LIMIT.find(p)?.groupValues?.get(2)?.toIntOrNull() ?: return null
            val got = LIMIT.find(c)?.groupValues?.get(2)?.toIntOrNull() ?: return null
            return asked.takeIf { it < got }
        }

        /** [o] with its list ("items", or one object down as in followed artists) cut to [n]. */
        fun cut(o: JSONObject, n: Int): JSONObject {
            fun cutIn(x: JSONObject): JSONObject {
                val a = x.optJSONArray("items") ?: return x
                if (a.length() <= n) return x
                val c = JSONObject(x.toString())
                val b = JSONArray()
                for (i in 0 until n) b.put(a.get(i))
                return c.put("items", b)
            }
            if (o.has("items")) return cutIn(o)
            val k = o.keys().asSequence().firstOrNull { o.optJSONObject(it)?.has("items") == true } ?: return o
            return JSONObject(o.toString()).put(k, cutIn(o.getJSONObject(k)))
        }

        fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
        private fun sha1(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    /** How long Spotify still asks browsing to wait (ms). */
    fun browseWaitMs(): Long = api.browseWaitMs()

    /**
     * Spotify's web player (0.20.0's SpotifyOpen, PORT_PLAN P6): asked first for what it can answer at once, and again,
     * waiting for its page, when the developer API refuses (see [fetch]). Null: not used (tests, before the app sets it).
     */
    @Volatile var web: WebCatalog? = null

    /** Page lists loading right now ([com.oneuibook.siren.next.browse.rememberLoaded]): a pull to refresh waits for them. */
    val pageLoads = AtomicInteger()

    /** Answers the web player gave / could not give since the app started (self-test). */
    val webAnswers = AtomicInteger()
    val webFailed = AtomicInteger()
    /** Web player answers of my own lists that came back empty and were not used ([webHollow]), and the last one's path. */
    val webEmpty = AtomicInteger()
    @Volatile var lastWebEmpty: String? = null

    private fun file(path: String) = File(dir, sha1(path) + ".json")

    /**
     * (ARTIST_PAGE_PLAN K5) A second copy of some answers in the app's data folder, never dropped by age: "my" artists'
     * pages, so they open after the cache is cleared, after [keepMs], and offline. [pinned] says which paths; when to ask
     * Spotify again ([freshMs]) and what is sent do not change.
     */
    @Volatile var pinDir: File? = null
    @Volatile var pinned: (String) -> Boolean = { false }

    private fun pinFile(path: String) = pinDir?.let { File(it, sha1(path) + ".json") }

    /** The pinned copy of [path] (null: none). */
    private fun pinnedSaved(path: String): Pair<Long, JSONObject>? = runCatching {
        val f = pinFile(path)?.takeIf { it.isFile } ?: return null
        val text = f.readText()
        text.substringBefore('\n').toLong() to JSONObject(text.substringAfter('\n'))
    }.getOrNull()

    /** Copies what is kept for [path] to the pinned copies (an artist just became "mine"); false when nothing is kept. */
    fun pin(path: String): Boolean {
        val src = file(path).takeIf { it.isFile } ?: return pinnedSaved(path) != null
        val d = pinDir ?: return false
        return runCatching { d.mkdirs(); val t = File(d, src.name + ".tmp"); src.copyTo(t, true); t.renameTo(File(d, src.name)) }.getOrDefault(false)
    }

    /** The pinned copy of [path] goes (the artist is no longer "mine"). */
    fun unpin(path: String) { pinFile(path)?.delete() }

    /** The last answer kept for [path], however old (within [keepMs]); null if none. Never touches the network. */
    fun saved(path: String): JSONObject? {
        mem[path]?.let { return it.json }
        staleAt[path]?.let { if (droppedSince(path, it)) return null }
        val f = file(path)
        if (!f.isFile) return pinnedSaved(path)?.takeIf { !droppedSince(path, it.first) }?.let { (at, j) -> mem[path] = Saved(at, j); j }
        return runCatching {
            val text = f.readText()
            val at = text.substringBefore('\n').toLong()
            if (now() - at > keepMs(path)) { f.delete(); return pinnedSaved(path)?.takeIf { !droppedSince(path, it.first) }?.let { (pa, j) -> mem[path] = Saved(pa, j); j } }
            // (0.0.12 feedback B/D: an answer dropped by a pull to refresh or a change is not drawn or used again, but it
            // stays on disk until a fresh one replaces it, the last thing to fall back on while Spotify asks to wait)
            if (droppedSince(path, at)) { staleAt[path] = at; return null }
            val j = JSONObject(text.substringAfter('\n'))
            mem[path] = Saved(at, j)
            j
        }.getOrNull()
    }

    /**
     * The last answer kept for [path] however it was dropped ([forget]), within [keepMs]: what [get] falls back on when
     * Spotify cannot answer (0.0.12 feedback B/D/D+, "좋아요·내 플레이리스트 빈 카드", "불러오지 못했어요").
     */
    fun lastKept(path: String): JSONObject? = saved(path) ?: runCatching {
        val f = file(path)
        if (!f.isFile) return null
        val text = f.readText()
        val at = text.substringBefore('\n').toLong()
        // (0.0.14 b63: an empty list of my own is nothing to fall back on; b63 kept some from the web player)
        if (now() - at > keepMs(path)) null else JSONObject(text.substringAfter('\n')).takeUnless { mine(path) && hollow(it) }
    }.getOrNull()

    private fun savedAt(path: String): Long = mem[path]?.at ?: run { saved(path); mem[path]?.at ?: 0L }

    private val savedOnly = ThreadLocal<Boolean>()

    /**
     * Runs [block] answering every [get] from what is kept only (never the network): a page draws its last rows at once
     * with the same code that loads them, then loads them fresh.
     */
    fun <T> fromSaved(block: () -> T): T {
        savedOnly.set(true)
        try { return block() } finally { savedOnly.remove() }
    }

    private val memOnlyTl = ThreadLocal<Boolean>()

    /**
     * Speed plan S3: [fromSaved] from what is in memory only (no file read, no JSON parse while a frame is drawn); what
     * is only on disk is [NotSaved] here and read off the main thread ([rememberLoaded]'s first value).
     */
    fun <T> fromMemory(block: () -> T): T {
        memOnlyTl.set(true)
        try { return fromSaved(block) } finally { memOnlyTl.remove() }
    }

    private fun memOnly(): Boolean = memOnlyTl.get() == true

    class NotSaved(path: String) : Exception("not saved: $path")

    /** GET [path] (blocking, off the main thread): fresh saved answer, else Spotify, else the saved one, else the error. */
    fun get(path: String): JSONObject {
        val c = canonical(path)
        if (c == path) return getExact(path)
        val n = cutTo(path)
        val o = getExact(c)
        return if (n != null) cut(o, n) else o
    }

    /**
     * [get] for a search the user sent (Enter or a picked term): the web player's page is waited for [SENT_WAIT_MS] from
     * now instead of [WEB_WAIT_MS], also where the preview of the same term waits for it already, then the developer API
     * is asked (one request more, only while the page is not up; not when that API could not answer now).
     */
    fun getSent(path: String): JSONObject {
        val c = canonical(path)
        sentUntil[c] = now() + SENT_WAIT_MS
        try { return get(path) } finally { sentUntil.remove(c) }
    }

    /** [path] asked now is the web player's to answer, not the developer API's (search speed plan R3). */
    fun webNow(path: String): Boolean = web?.let { it.handles(path) && it.usable() && webFirst(path) && it.ready(path) } == true

    /** Searches sent with Enter → until when each waits for the web player's page. */
    private val sentUntil = ConcurrentHashMap<String, Long>()
    /** How a wait passes (tests: their clock). */
    @Volatile internal var pause: (Long) -> Unit = { Thread.sleep(it) }

    /** The web player's answer for [path], its page waited for: [WEB_WAIT_MS], a term's search until [sentUntil]. */
    private fun webSoon(w: WebCatalog, path: String): JSONObject? {
        if (!path.startsWith(TERM_SEARCH)) return w.askSoon(path, WEB_WAIT_MS)
        val from = now()
        while (w.waits(path)) {
            val t = now()
            val sent = sentUntil[path]
            if (t - from >= WEB_WAIT_MS || (sent != null && t >= sent && api.freeFor(path))) { SearchTrace.waitedForWeb(t - from); return null }
            pause(100)
        }
        SearchTrace.waitedForWeb(now() - from)
        return w.askSoon(path, 0).also { if (it != null) SearchTrace.sent(Source.SPOTIFY) }
    }

    private fun getExact(path: String): JSONObject {
        // (a page's first draw: a dropped answer too, so a pull to refresh keeps the rows it had until the fresh ones
        // come, rather than grey cards; Fable 0.0.13 b62 analysis, fix 2)
        if (savedOnly.get() == true) return (if (!cacheable(path)) null else if (memOnly()) mem[path]?.json else lastKept(path)) ?: throw NotSaved(path)
        if (!cacheable(path)) return api.call("GET", path)
        val s = saved(path)
        if (s != null && now() - savedAt(path) < freshMs(path)) return s
        if (s != null && unchanged(path)) return s
        val mine = CompletableFuture<JSONObject>()
        val running = flying.putIfAbsent(path, mine)
        if (running != null) return runCatching { running.get() }.getOrElse { s ?: lastKept(path) ?: throw (it.cause ?: it) }
        try {
            val j = fetch(path)
            noteSnapshot(path, j)
            keep(path, j)
            mine.complete(j)
            return j
        } catch (e: Exception) {
            mine.completeExceptionally(e)
            return s ?: lastKept(path) ?: throw e
        } finally {
            flying.remove(path)
        }
    }

    // ---- (API diet A12) a playlist is asked again only when its snapshot_id in the list of my playlists has changed

    private val PLAYLIST = Regex("^/playlists/([^/?]+)(/items|/tracks)?(\\?.*)?$")

    /** path → the playlist's snapshot_id when that answer was saved (kept on disk with the answers). */
    private val snaps: MutableMap<String, String> by lazy {
        val m = ConcurrentHashMap<String, String>()
        runCatching { val o = JSONObject(File(dir, "snapshots").readText()); o.keys().forEach { k -> m[k] = o.getString(k) } }
        m
    }

    /** The snapshot_id the saved list of my playlists gives [id] (null: not listed, or no list saved). */
    private fun listedSnapshot(id: String): String? {
        val a = (mem[MY_PLAYLISTS]?.json ?: saved(MY_PLAYLISTS))?.optJSONArray("items") ?: return null
        for (i in 0 until a.length()) { val o = a.optJSONObject(i) ?: continue; if (o.optString("id") == id) return o.optString("snapshot_id").ifEmpty { null } }
        return null
    }

    private fun noteSnapshot(path: String, j: JSONObject) {
        val id = PLAYLIST.find(path)?.groupValues?.get(1) ?: return
        val snap = j.optString("snapshot_id").ifEmpty { null } ?: listedSnapshot(id) ?: return
        snaps[path] = snap
        runCatching { dir.mkdirs(); File(dir, "snapshots").writeText(JSONObject(snaps as Map<*, *>).toString()) }
    }

    private fun unchanged(path: String): Boolean {
        val id = PLAYLIST.find(path)?.groupValues?.get(1) ?: return false
        val had = snaps[path] ?: return false
        return listedSnapshot(id) == had
    }

    private fun keep(path: String, j: JSONObject) = keepAt(path, j, now())

    /**
     * One answer from the network (old Spotify.callCached, 12-02 "api 호출은 중요한거에만"): the web player first, its
     * page waited for up to [WEB_WAIT_MS] (B2: the screen shows what is kept meanwhile), else the developer API; when that asks to wait (429), or refuses a path development-mode apps
     * lost in Feb 2026 (403/404: others' playlists' songs, an artist's top songs), the web player again, waiting for its
     * page; when that fails too, the developer API's error (and [get] falls back on what is kept).
     */
    private fun fetch(path: String): JSONObject {
        val w = web?.takeIf { it.handles(path) }
        if (w != null && w.usable() && webFirst(path))
            runCatching { webSoon(w, path) }.getOrNull()?.let { o ->
                if (webHollow(path, o)) { webEmpty.incrementAndGet(); lastWebEmpty = path } else { webAnswers.incrementAndGet(); return o }
            }
        try {
            if (path.startsWith(TERM_SEARCH)) SearchTrace.sent(Source.SPOTIFY)
            return api.call("GET", path)
        } catch (e: ApiError) {
            if (w == null || e.code !in WEB_AFTER) throw e
            val o = runCatching { w.ask(path, false) }.getOrNull()
            if (o != null && webHollow(path, o)) { webEmpty.incrementAndGet(); lastWebEmpty = path; throw e }
            if (o == null) { webFailed.incrementAndGet(); throw e }
            webAnswers.incrementAndGet()
            return o
        }
    }

    /**
     * An answer only the web player has (Siren's own `/artists/{id}/overview`: real top songs, fans also like, About), kept
     * like the others (old Spotify.callWeb). [wait] false: a fresh kept one or null, nothing sent; true: the web player is
     * asked when none is fresh (its page may take a while to start), else the last kept one however old. Off the main thread.
     */
    fun web(path: String, wait: Boolean): JSONObject? {
        if (savedOnly.get() == true && memOnly()) return mem[path]?.json
        val s = saved(path)
        if (savedOnly.get() == true) return s
        if (s != null && now() - savedAt(path) < freshMs(path)) return s
        if (!wait) return null
        val w = web?.takeIf { it.handles(path) && it.usable() } ?: return s
        val o = runCatching { w.ask(path, false) }.getOrNull()
        if (o != null && webHollow(path, o)) { webEmpty.incrementAndGet(); lastWebEmpty = path; return s }
        if (o == null) { webFailed.incrementAndGet(); return s }
        webAnswers.incrementAndGet()
        keep(path, o)
        return o
    }

    /**
     * (API_MIN_PLAN C12) [path] from what is kept while fresh, else from the web player only (its page waited for up to
     * [WEB_WAIT_MS]); never the developer API: null when the web player cannot answer. For background work that can wait a
     * day (the liked songs made ahead). Off the main thread.
     */
    fun webOnly(path: String): JSONObject? {
        val c = canonical(path)
        val s = saved(c)
        val o = if (s != null && now() - savedAt(c) < freshMs(c)) s else {
            val w = web?.takeIf { it.handles(c) && it.usable() } ?: return null
            val a = runCatching { w.askSoon(c, WEB_WAIT_MS) }.getOrNull()
            if (a != null && webHollow(c, a)) { webEmpty.incrementAndGet(); lastWebEmpty = c; return null }
            if (a == null) { webFailed.incrementAndGet(); return null }
            webAnswers.incrementAndGet()
            keep(c, a)
            a
        }
        return cutTo(path)?.let { cut(o, it) } ?: o
    }

    /** Spotify's own radio playlist for a song or artist uri (the web player's "Go to song radio"), or null. Off the main thread. */
    fun radio(seedUri: String): String? = web?.takeIf { it.usable() }?.let { runCatching { it.radio(seedUri) }.getOrNull() }

    /** The "items" of a GET (inside [key] when the list is wrapped, as in search and followed artists). */
    fun page(path: String, key: String? = null): JSONArray {
        var o = get(path)
        if (key != null) o.optJSONObject(key)?.let { o = it }
        return o.optJSONArray("items") ?: JSONArray()
    }

    /** One search page (10, the most Spotify allows a development app since 2026); refresh [salt] walks the offsets. */
    fun search(type: String, q: String, salt: Int = 0): JSONArray {
        val base = "/search?type=$type&limit=10&q=${enc(q)}"
        val off = (salt % 3) * 10
        val a = runCatching { page(if (off == 0) base else "$base&offset=$off", type + "s") }.getOrDefault(JSONArray())
        return if (a.length() > 0 || off == 0) a else page(base, type + "s")
    }

    /**
     * When each path prefix was last dropped ([forget]); kept on disk too, since the disk names are hashes and an answer
     * saved before a drop must not come back after a restart.
     */
    private val dropped: MutableMap<String, Long> by lazy {
        val m = ConcurrentHashMap<String, Long>()
        runCatching { val o = JSONObject(File(dir, "dropped").readText()); o.keys().forEach { k -> m[k] = o.getLong(k) } }
        m
    }

    private fun droppedSince(path: String, at: Long) = dropped.any { (k, t) -> path.startsWith(k) && at <= t }

    /**
     * Drops what is kept under these path prefixes (pull to refresh, a change): asked again before it is used, the old
     * answers left on disk only to fall back on ([lastKept]) until fresh ones replace them. [erase]: gone from disk too
     * (signing out).
     */
    fun forget(vararg prefixes: String) = drop(prefixes, erase = false)

    /** Signing out: everything kept under these prefixes goes, nothing to fall back on. */
    fun erase(vararg prefixes: String) = drop(prefixes, erase = true)

    private fun drop(prefixes: Array<out String>, erase: Boolean) {
        val t = now()
        prefixes.forEach { dropped[it] = t }
        // a broader prefix covers the narrower ones
        dropped.keys.filter { k -> prefixes.any { p -> k != p && k.startsWith(p) } }.forEach { dropped.remove(it) }
        runCatching { dir.mkdirs(); File(dir, "dropped").writeText(JSONObject(dropped as Map<*, *>).toString()) }
        mem.keys.filter { k -> prefixes.any { k.startsWith(it) } }.forEach { mem.remove(it); if (erase) file(it).delete() }
        if (erase && prefixes.any { it == "/" }) runCatching {
            dir.listFiles()?.forEach { f -> if (f.name != "dropped") f.delete() }
            pinDir?.listFiles()?.forEach { it.delete() }
        }
    }

    /** A song was put in Spotify's queue (the up-next list asks again, API diet A4). */
    @Volatile var onQueueAdd: (() -> Unit)? = null

    /**
     * A change (like, save, follow, playlist edit): sent at once. (API_MIN_PLAN C3) A like, save or follow puts itself
     * into the kept list it changes ([patch]); before, one tap made the liked songs, saved albums and followed artists
     * all be read again. Anything else drops what it changes, asked again next time.
     */
    fun change(method: String, path: String, body: String? = null): JSONObject {
        val r = api.call(method, path, body)
        val saved = savedChange(method, path)
        if (saved != null) patch(saved.first, saved.second, method == "PUT")
        else {
            val drop = when {
                path.startsWith("/me/player") -> emptyList()
                path.startsWith("/playlists/") || path.startsWith("/me/playlists") -> listOf("/me/playlists", "/playlists/")
                else -> listOf("/me/")
            }
            if (drop.isNotEmpty()) forget(*drop.toTypedArray())
        }
        if (path.startsWith("/me/player/queue")) onQueueAdd?.invoke()
        return r
    }

    /** (kind: track / album / artist, ids) of a like, save or follow [path], or null for any other change. */
    private fun savedChange(method: String, path: String): Pair<String, List<String>>? {
        if (method != "PUT" && method != "DELETE") return null
        val u = android.net.Uri.parse("https://x$path")
        val p = path.substringBefore('?')
        fun ids(k: String) = u.getQueryParameter(k)?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        return when (p) {
            "/me/library" -> {
                val uris = ids("uris").map { it.split(':') }.filter { it.size == 3 && it[0] == "spotify" }
                val kind = uris.map { it[1] }.distinct().singleOrNull() ?: return null
                if (kind !in LISTS) null else kind to uris.map { it[2] }
            }
            "/me/tracks" -> "track" to ids("ids")
            "/me/albums" -> "album" to ids("ids")
            "/me/following" -> if (u.getQueryParameter("type") == "artist") "artist" to ids("ids") else null
            else -> null
        }?.takeIf { it.second.isNotEmpty() }
    }

    /** The kept list each kind of like / save / follow is in. */
    private val LISTS = mapOf("track" to "/me/tracks", "album" to "/me/albums", "artist" to "/me/following?type=artist")

    /**
     * C3: [ids] of [kind] put into ([add]) or taken out of the pages of its kept list read this run: taken out of every
     * page; put at the top of the first page with the thing's own answer when one is kept (an album page, a song in any
     * list), else that first page is asked again. Pages not read this run are asked again (their disk names cannot be
     * listed). The patched pages count as just read.
     */
    private fun patch(kind: String, ids: List<String>, add: Boolean) {
        val prefix = LISTS[kind] ?: return
        val pages = mem.entries.filter { it.key.startsWith(prefix) }.map { it.key to it.value.json }
        forget(prefix)
        val t = now() + 1
        val found = if (add) ids.mapNotNull { findKept(kind, it) } else emptyList()
        for ((p, j) in pages) {
            val first = !p.contains("offset=") && !p.contains("after=")
            if (add && first && found.size < ids.size) continue
            var o = removeFrom(j, ids.toSet(), kind)
            if (add && first) o = insertInto(o, found, kind)
            keepAt(p, o, t)
        }
    }

    /** The list part of a kept page (followed artists are one object down). */
    private fun listPart(o: JSONObject): JSONObject = o.optJSONObject("artists") ?: o

    private fun itemId(x: JSONObject, kind: String): String = (x.optJSONObject(kind) ?: x).optString("id")

    private fun removeFrom(page: JSONObject, ids: Set<String>, kind: String): JSONObject {
        val c = JSONObject(page.toString())
        val l = listPart(c)
        val a = l.optJSONArray("items") ?: return c
        val b = JSONArray()
        var gone = 0
        for (i in 0 until a.length()) { val x = a.optJSONObject(i); if (x != null && itemId(x, kind) in ids) gone++ else b.put(a.get(i)) }
        l.put("items", b)
        if (gone > 0 && l.has("total")) l.put("total", (l.optInt("total") - gone).coerceAtLeast(0))
        return c
    }

    private fun insertInto(page: JSONObject, things: List<JSONObject>, kind: String): JSONObject {
        val l = listPart(page)
        val a = l.optJSONArray("items") ?: return page
        val b = JSONArray()
        val stamp = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US)
            .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date(now()))
        for (x in things) b.put(if (kind == "artist") x else JSONObject().put("added_at", stamp).put(kind, x))
        for (i in 0 until a.length()) b.put(a.get(i))
        l.put("items", b)
        if (l.has("total")) l.put("total", l.optInt("total") + things.size)
        return page
    }

    /** The answer kept this run for a [kind] with this [id] (an album page, a song in any kept list), or null. */
    private fun findKept(kind: String, id: String): JSONObject? {
        fun look(x: Any?, depth: Int): JSONObject? {
            if (depth > 6) return null
            when (x) {
                is JSONObject -> {
                    if (x.optString("id") == id && x.optString("type") == kind && x.has("name")) return x
                    for (k in x.keys()) look(x.opt(k), depth + 1)?.let { return it }
                }
                is JSONArray -> for (i in 0 until x.length()) look(x.opt(i), depth + 1)?.let { return it }
            }
            return null
        }
        if (kind == "album") (mem["/albums/$id"]?.json)?.let { return JSONObject(it.toString()).apply { remove("tracks") } }
        if (kind == "artist") mem["/artists/$id"]?.json?.let { return it }
        for (v in mem.values) look(v.json, 0)?.let { return it }
        return null
    }

    private fun keepAt(path: String, j: JSONObject, t: Long) {
        mem[path] = Saved(t, j)
        staleAt.remove(path)
        runCatching { dir.mkdirs(); val tmp = File(dir, file(path).name + ".tmp"); tmp.writeText("$t\n$j"); tmp.renameTo(file(path)) }
        val pd = pinDir
        if (pd != null && runCatching { pinned(path) }.getOrDefault(false)) runCatching {
            pd.mkdirs(); val tmp = File(pd, file(path).name + ".tmp"); tmp.writeText("$t\n$j"); tmp.renameTo(File(pd, file(path).name))
        }
    }
}
