package com.oneuibook.siren.next.spotify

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
        /** Developer-API answers after which the web player is asked (see [fetch]). */
        private val WEB_AFTER = setOf(429, 403, 404)
        private const val HOUR = 60 * MIN
        private const val DAY = 24 * HOUR

        private fun fixed(p: String) = p.startsWith("/albums/") || p.startsWith("/tracks/")
        private fun slow(p: String) = p.startsWith("/artists/") || fixed(p) || p.startsWith("/search")

        /** How long an answer is used without asking again (old Spotify.cacheTtlMs). */
        fun freshMs(p: String): Long = when {
            p.startsWith("/me/player/recently-played") -> 30 * MIN
            p.startsWith("/me/top/") -> DAY   // (A9: was 6 h; Spotify's own top lists change slowly)
            p.startsWith("/me/") || p.startsWith("/playlists/") -> 30 * MIN
            fixed(p) -> 7 * DAY
            p.startsWith("/search") -> 6 * HOUR
            slow(p) -> DAY
            else -> 30 * MIN
        }

        /** How long an answer is kept to fall back on (old Spotify.staleMaxMs). */
        fun keepMs(p: String): Long = when {
            fixed(p) -> 60 * DAY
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
        if (now() - at > keepMs(path)) null else JSONObject(text.substringAfter('\n'))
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

    class NotSaved(path: String) : Exception("not saved: $path")

    /** GET [path] (blocking, off the main thread): fresh saved answer, else Spotify, else the saved one, else the error. */
    fun get(path: String): JSONObject {
        val c = canonical(path)
        if (c == path) return getExact(path)
        val n = cutTo(path)
        val o = getExact(c)
        return if (n != null) cut(o, n) else o
    }

    private fun getExact(path: String): JSONObject {
        // (a page's first draw: a dropped answer too, so a pull to refresh keeps the rows it had until the fresh ones
        // come, rather than grey cards; Fable 0.0.13 b62 analysis, fix 2)
        if (savedOnly.get() == true) return (if (cacheable(path)) lastKept(path) else null) ?: throw NotSaved(path)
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

    private fun keep(path: String, j: JSONObject) {
        val t = now()
        mem[path] = Saved(t, j)
        staleAt.remove(path)
        runCatching { dir.mkdirs(); val tmp = File(dir, file(path).name + ".tmp"); tmp.writeText("$t\n$j"); tmp.renameTo(file(path)) }
        val pd = pinDir
        if (pd != null && runCatching { pinned(path) }.getOrDefault(false)) runCatching {
            pd.mkdirs(); val tmp = File(pd, file(path).name + ".tmp"); tmp.writeText("$t\n$j"); tmp.renameTo(File(pd, file(path).name))
        }
    }

    /**
     * One answer from the network (old Spotify.callCached, 12-02 "api 호출은 중요한거에만"): the web player first when it
     * can answer at once, else the developer API; when that asks to wait (429), or refuses a path development-mode apps
     * lost in Feb 2026 (403/404: others' playlists' songs, an artist's top songs), the web player again, waiting for its
     * page; when that fails too, the developer API's error (and [get] falls back on what is kept).
     */
    private fun fetch(path: String): JSONObject {
        val w = web?.takeIf { it.handles(path) }
        if (w != null && w.usable()) runCatching { w.ask(path, true) }.getOrNull()?.let { webAnswers.incrementAndGet(); return it }
        try {
            return api.call("GET", path)
        } catch (e: ApiError) {
            if (w == null || e.code !in WEB_AFTER) throw e
            val o = runCatching { w.ask(path, false) }.getOrNull()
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
        val s = saved(path)
        if (savedOnly.get() == true) return s
        if (s != null && now() - savedAt(path) < freshMs(path)) return s
        if (!wait) return null
        val w = web?.takeIf { it.handles(path) && it.usable() } ?: return s
        val o = runCatching { w.ask(path, false) }.getOrNull()
        if (o == null) { webFailed.incrementAndGet(); return s }
        webAnswers.incrementAndGet()
        keep(path, o)
        return o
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

    /** A change (like, save, follow, playlist edit): sent at once, then what it changes is asked again next time. */
    fun change(method: String, path: String, body: String? = null): JSONObject {
        val drop = when {
            path.startsWith("/me/player") -> emptyList()
            path.startsWith("/playlists/") || path.startsWith("/me/playlists") -> listOf("/me/playlists", "/playlists/")
            path.contains("library") || path.contains("tracks") || path.contains("albums") -> listOf("/me/tracks", "/me/albums", "/me/library", "/me/following")
            path.contains("following") -> listOf("/me/following")
            else -> listOf("/me/")
        }
        val r = api.call(method, path, body)
        forget(*drop.toTypedArray())
        if (path.startsWith("/me/player/queue")) onQueueAdd?.invoke()
        return r
    }
}
