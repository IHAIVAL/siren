package com.oneuibook.siren.next.spotify

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap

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

    companion object {
        private const val MIN = 60_000L
        private const val HOUR = 60 * MIN
        private const val DAY = 24 * HOUR

        private fun fixed(p: String) = p.startsWith("/albums/") || p.startsWith("/tracks/")
        private fun slow(p: String) = p.startsWith("/artists/") || fixed(p) || p.startsWith("/search")

        /** How long an answer is used without asking again (old Spotify.cacheTtlMs). */
        fun freshMs(p: String): Long = when {
            p.startsWith("/me/player/recently-played") -> 30 * MIN
            p.startsWith("/me/top/") -> 6 * HOUR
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

        fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
        private fun sha1(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    /** How long Spotify still asks browsing to wait (ms). */
    fun browseWaitMs(): Long = api.browseWaitMs()

    private fun file(path: String) = File(dir, sha1(path) + ".json")

    /** The last answer kept for [path], however old (within [keepMs]); null if none. Never touches the network. */
    fun saved(path: String): JSONObject? {
        mem[path]?.let { return it.json }
        val f = file(path)
        if (!f.isFile) return null
        return runCatching {
            val text = f.readText()
            val at = text.substringBefore('\n').toLong()
            if (now() - at > keepMs(path) || droppedSince(path, at)) { f.delete(); return null }
            val j = JSONObject(text.substringAfter('\n'))
            mem[path] = Saved(at, j)
            j
        }.getOrNull()
    }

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
        if (savedOnly.get() == true) return (if (cacheable(path)) saved(path) else null) ?: throw NotSaved(path)
        if (!cacheable(path)) return api.call("GET", path)
        val s = saved(path)
        if (s != null && now() - savedAt(path) < freshMs(path)) return s
        val mine = CompletableFuture<JSONObject>()
        val running = flying.putIfAbsent(path, mine)
        if (running != null) return runCatching { running.get() }.getOrElse { s ?: throw (it.cause ?: it) }
        try {
            val j = api.call("GET", path)
            val t = now()
            mem[path] = Saved(t, j)
            runCatching { dir.mkdirs(); val tmp = File(dir, file(path).name + ".tmp"); tmp.writeText("$t\n$j"); tmp.renameTo(file(path)) }
            mine.complete(j)
            return j
        } catch (e: Exception) {
            mine.completeExceptionally(e)
            return s ?: throw e
        } finally {
            flying.remove(path)
        }
    }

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

    /** Drops what is kept under these path prefixes (pull to refresh, a change): in memory and on disk. */
    fun forget(vararg prefixes: String) {
        val t = now()
        prefixes.forEach { dropped[it] = t }
        // a broader prefix covers the narrower ones
        dropped.keys.filter { k -> prefixes.any { p -> k != p && k.startsWith(p) } }.forEach { dropped.remove(it) }
        runCatching { dir.mkdirs(); File(dir, "dropped").writeText(JSONObject(dropped as Map<*, *>).toString()) }
        mem.keys.filter { k -> prefixes.any { k.startsWith(it) } }.forEach { mem.remove(it); file(it).delete() }
    }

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
        return r
    }
}
