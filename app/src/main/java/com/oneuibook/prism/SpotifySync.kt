package com.oneuibook.prism

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The app's own likes and playlist adds, sent to Spotify in batches (user 2026-12-02, "로컬 좋아요 나중에 한번에
 * spotify에 연동", "플리에 추가도 로컬 음악파일 빼고 스포티파이에 올리게 하고 일정 쌓이면 그때마다 보내버려").
 *
 * A like, a take-back or a song put in a playlist is only written down here; nothing is asked of Spotify then. Once
 * [THRESHOLD] changes wait (or the oldest has waited [MAX_AGE_MS], checked when the app opens or closes) they go out
 * together: likes 40 a request (`PUT /me/library`, Spotify's 2026 limit), playlist songs 100 a request
 * (`POST /playlists/{id}/items`). Songs from files on the phone are never sent.
 *
 * An app playlist gets a Spotify playlist of the same name the first time it is sent, with every Spotify song already
 * in it; after that only what is added. A Spotify playlist picked in the add list ("sp:<id>") gets just the songs.
 */
object SpotifySync {
    const val PREF = "spotify_sync"
    const val THRESHOLD = 20
    const val MAX_AGE_MS = 60 * 60 * 1000L
    const val LIKE_BATCH = 40
    const val PLAYLIST_BATCH = 100
    private const val FILE = "spotify_sync_v1.json"
    private const val SP = "sp:"

    /** What Spotify is asked: method, path, JSON body (or null). [Spotify.call] in the app, a fake in tests. */
    fun interface Api { @Throws(Exception::class) fun call(method: String, path: String, body: String?): JSONObject }

    /** The songs waiting, as saved. */
    class State {
        val likeAdd = ArrayList<String>()
        val likeDel = ArrayList<String>()
        /** Target ("upl_…" app playlist or "sp:<id>" Spotify playlist) → songs to add, in order. */
        val adds = LinkedHashMap<String, ArrayList<String>>()
        /** App playlist id → its Spotify playlist id. */
        val links = HashMap<String, String>()
        var since = 0L
        var backfilled = false
        var sent = 0
        var lastSent = 0L
        var lastError = ""

        fun pending(): Int = likeAdd.size + likeDel.size + adds.values.sumOf { maxOf(it.size, 1) }

        fun toJson(): JSONObject {
            val a = JSONObject()
            for ((k, v) in adds) a.put(k, JSONArray(v))
            val l = JSONObject()
            for ((k, v) in links) l.put(k, v)
            return JSONObject().put("likeAdd", JSONArray(likeAdd)).put("likeDel", JSONArray(likeDel)).put("adds", a)
                .put("links", l).put("since", since).put("backfilled", backfilled).put("sent", sent)
                .put("lastSent", lastSent).put("lastError", lastError)
        }

        companion object {
            fun from(o: JSONObject?): State {
                val s = State()
                if (o == null) return s
                fun strings(a: JSONArray?, to: MutableList<String>) {
                    if (a != null) for (i in 0 until a.length()) a.optString(i, "").takeIf { it.isNotEmpty() }?.let(to::add)
                }
                strings(o.optJSONArray("likeAdd"), s.likeAdd)
                strings(o.optJSONArray("likeDel"), s.likeDel)
                o.optJSONObject("adds")?.let { a ->
                    for (k in a.keys()) { val l = ArrayList<String>(); strings(a.optJSONArray(k), l); s.adds[k] = l }
                }
                o.optJSONObject("links")?.let { l -> for (k in l.keys()) l.optString(k, "").takeIf { it.isNotEmpty() }?.let { s.links[k] = it } }
                s.since = o.optLong("since", 0L)
                s.backfilled = o.optBoolean("backfilled", false)
                s.sent = o.optInt("sent", 0)
                s.lastSent = o.optLong("lastSent", 0L)
                s.lastError = o.optString("lastError", "")
                return s
            }
        }
    }

    /** A Spotify song or episode: what can go in Liked Songs and in a Spotify playlist (a file on the phone cannot). */
    @JvmStatic fun sendable(uri: String?): Boolean =
        uri != null && (uri.startsWith("spotify:track:") || uri.startsWith("spotify:episode:"))

    @JvmStatic fun enabled(c: Context?): Boolean =
        c != null && MainActivity.prefs(c).getBoolean(PREF, true)

    // ------------------------------------------------------------------ the saved list

    private val lock = Any()
    private var cache: State? = null
    private val flushing = AtomicBoolean(false)

    private fun file(c: Context) = File(c.applicationContext.filesDir, FILE)

    private fun loadLocked(c: Context): State {
        cache?.let { return it }
        val s = try {
            val f = file(c)
            if (f.isFile) State.from(JSONObject(f.readText(StandardCharsets.UTF_8))) else State()
        } catch (_: Throwable) { State() }
        cache = s
        return s
    }

    private fun saveLocked(c: Context, s: State) {
        try {
            val f = file(c)
            val tmp = File(f.parentFile, "$FILE.tmp")
            tmp.writeText(s.toJson().toString(), StandardCharsets.UTF_8)
            if (!tmp.renameTo(f)) { f.writeText(s.toJson().toString(), StandardCharsets.UTF_8); tmp.delete() }
        } catch (_: Throwable) {}
    }

    /** A copy of the saved list (settings, tests). */
    @JvmStatic fun snapshot(c: Context): State = synchronized(lock) { State.from(loadLocked(c).toJson()) }

    @JvmStatic fun pending(c: Context): Int = synchronized(lock) { loadLocked(c).pending() }

    @JvmStatic fun resetForTest() { synchronized(lock) { cache = null } }

    private inline fun edit(c: Context, f: (State) -> Unit) {
        synchronized(lock) {
            val s = loadLocked(c)
            val before = s.pending()
            f(s)
            if (before == 0 && s.pending() > 0) s.since = System.currentTimeMillis()
            if (s.pending() == 0) s.since = 0L
            saveLocked(c, s)
        }
    }

    // ------------------------------------------------------------------ what the app writes down

    /** The app's like of [uri] was given ([on]) or taken back. */
    @JvmStatic fun liked(c: Context?, uri: String?, on: Boolean) {
        if (c == null || !sendable(uri) || !enabled(c)) return
        edit(c) { s ->
            if (on) {
                s.likeDel.remove(uri!!)
                if (!s.likeAdd.contains(uri)) s.likeAdd.add(uri)
            } else {
                // (a like not sent yet is simply dropped: Spotify never hears of it)
                if (!s.likeAdd.remove(uri!!) && !s.likeDel.contains(uri)) s.likeDel.add(uri)
            }
        }
        maybeFlush(c)
    }

    /** Songs went into the app playlist [playlistId]; the ones from files on the phone stay in the app. */
    @JvmStatic fun addedToAppPlaylist(c: Context?, playlistId: String?, uris: List<String?>?) {
        if (c == null || playlistId.isNullOrEmpty() || uris == null || !enabled(c)) return
        if (playlistId == UnifiedPlaylist.LIKED_ID) { for (u in uris) liked(c, u, true); return }
        val send = uris.filter { sendable(it) }.map { it!! }
        if (send.isEmpty()) return
        edit(c) { s ->
            // (not linked yet, the list only counts towards a send: the whole playlist goes when it is made on Spotify)
            s.adds.getOrPut(playlistId) { ArrayList() }.addAll(send)
        }
        maybeFlush(c)
    }

    /** Songs for a Spotify playlist the user picked; returns how many will go (files on the phone do not). */
    @JvmStatic fun addToSpotifyPlaylist(c: Context?, spotifyId: String?, uris: List<String?>?): Int {
        if (c == null || spotifyId.isNullOrEmpty() || uris == null) return 0
        val send = uris.filter { sendable(it) }.map { it!! }
        if (send.isEmpty()) return 0
        edit(c) { s -> s.adds.getOrPut(SP + spotifyId) { ArrayList() }.addAll(send) }
        maybeFlush(c)
        return send.size
    }

    /** An app playlist was deleted: its Spotify copy stays, nothing more goes to it. */
    @JvmStatic fun appPlaylistDeleted(c: Context?, playlistId: String?) {
        if (c == null || playlistId.isNullOrEmpty()) return
        edit(c) { s -> s.adds.remove(playlistId); s.links.remove(playlistId) }
    }

    /** The Spotify playlists made for app playlists (left out of the add list: they show as the app playlist). */
    @JvmStatic fun linkedSpotifyIds(c: Context): Set<String> = synchronized(lock) { HashSet(loadLocked(c).links.values) }

    /**
     * Once (and again when the setting is switched back on): every Spotify song already liked in the app, and every app
     * playlist with a Spotify song that has no Spotify copy yet.
     */
    @JvmStatic fun backfill(c: Context?, force: Boolean) {
        if (c == null || !enabled(c)) return
        val liked = UnifiedPlaylist.liked(c, false)
        val likeUris = liked?.tracks?.map { it.uri }?.filter { sendable(it) }?.reversed() ?: emptyList()
        val playlists = UnifiedPlaylist.list(c).filter { p -> p.id != UnifiedPlaylist.LIKED_ID && p.tracks.any { sendable(it.uri) } }.map { it.id }
        edit(c) { s ->
            if (s.backfilled && !force) return@edit
            s.backfilled = true
            // (oldest first, so the newest like ends up on top in Spotify too)
            for (u in likeUris) if (!s.likeAdd.contains(u)) { s.likeDel.remove(u); s.likeAdd.add(u) }
            for (id in playlists) if (!s.links.containsKey(id)) s.adds.getOrPut(id) { ArrayList() }
        }
        maybeFlush(c)
    }

    // ------------------------------------------------------------------ sending

    private fun canSend(): Boolean = try {
        Spotify.prefs != null && Spotify.fixtures == null && Spotify.loggedIn() && !Spotify.isRateLimited()
    } catch (_: Throwable) { false }

    /** Sends when [THRESHOLD] changes wait. */
    @JvmStatic fun maybeFlush(c: Context) {
        val due = synchronized(lock) { loadLocked(c).pending() >= THRESHOLD }
        if (due) flushAsync(c, null)
    }

    /** At app start and when it closes: also sends what has waited [MAX_AGE_MS]; the one-time backfill runs first. */
    @JvmStatic fun onAppEvent(c: Context?) {
        if (c == null || !enabled(c)) return
        val app = c.applicationContext
        Spotify.IO.execute {
            backfill(app, false)
            val due = synchronized(lock) {
                val s = loadLocked(app)
                s.pending() >= THRESHOLD || (s.pending() > 0 && System.currentTimeMillis() - s.since >= MAX_AGE_MS)
            }
            if (due) flushAsync(app, null)
        }
    }

    /** Sends everything now (settings). [done] gets the result on the main thread. */
    @JvmStatic fun flushAsync(c: Context, done: java.util.function.Consumer<Result>?) {
        val app = c.applicationContext
        if (!canSend()) { done?.let { d -> Spotify.MAIN.post { d.accept(Result(0, pending(app), if (Spotify.isRateLimited()) "429" else "login")) } }; return }
        if (!flushing.compareAndSet(false, true)) { done?.let { d -> Spotify.MAIN.post { d.accept(Result(0, pending(app), "busy")) } }; return }
        Spotify.IO.execute {
            val r = try { flush(app, Api { m, p, b -> Spotify.call(m, p, b) }) } finally { flushing.set(false) }
            if (r.sent > 0) try { Spotify.invalidateUserCache() } catch (_: Throwable) {}
            done?.let { d -> Spotify.MAIN.post { d.accept(r) } }
        }
    }

    /** What one send did: songs sent, songs still waiting, and why it stopped early ("" when it did not). */
    class Result(@JvmField val sent: Int, @JvmField val left: Int, @JvmField val error: String)

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun code(e: Exception) = (e as? Spotify.ApiError)?.code ?: 0

    /** Stops the whole send: Spotify asked to wait, or the sign-in cannot change the library. */
    private class Stop(val why: String) : Exception(why)

    private fun stopFor(e: Exception): Stop? = when (code(e)) {
        429 -> Stop("429")
        401, 403 -> Stop("scope")
        else -> null
    }

    /** Likes or takes back [uris] (≤ 40): the 2026 library endpoint, the old saved-tracks one if that is refused. */
    private fun library(api: Api, method: String, uris: List<String>) {
        try {
            api.call(method, "/me/library?uris=" + enc(uris.joinToString(",")), null)
        } catch (e: Exception) {
            stopFor(e)?.let { throw it }
            val ids = uris.filter { it.startsWith("spotify:track:") }.map { it.removePrefix("spotify:track:") }
            if (ids.isEmpty()) throw e
            api.call(method, "/me/tracks?ids=" + enc(ids.joinToString(",")), null)
        }
    }

    /** Adds [uris] (≤ 100) at the end of Spotify playlist [id]: `/items` (2026), `/tracks` if that is refused. */
    private fun playlistAdd(api: Api, id: String, uris: List<String>) {
        val body = JSONObject().put("uris", JSONArray(uris)).toString()
        try {
            api.call("POST", "/playlists/" + enc(id) + "/items", body)
        } catch (e: Exception) {
            stopFor(e)?.let { throw it }
            if (code(e) == 404) throw e
            api.call("POST", "/playlists/" + enc(id) + "/tracks", body)
        }
    }

    /**
     * Sends what waits, in order (likes, take-backs, playlists), saving after every request so nothing goes twice. Stops at
     * Spotify's wait (429) or a sign-in without library rights; anything else keeps the rest for next time.
     */
    @JvmStatic fun flush(c: Context, api: Api): Result {
        var sent = 0
        var error = ""
        try {
            // likes, then take-backs
            for (add in booleanArrayOf(true, false)) {
                while (true) {
                    val part = synchronized(lock) { (if (add) loadLocked(c).likeAdd else loadLocked(c).likeDel).take(LIKE_BATCH) }
                    if (part.isEmpty()) break
                    library(api, if (add) "PUT" else "DELETE", part)
                    synchronized(lock) {
                        val s = loadLocked(c)
                        (if (add) s.likeAdd else s.likeDel).removeAll(part.toSet())
                        s.sent += part.size; s.lastSent = System.currentTimeMillis()
                        saveLocked(c, s)
                    }
                    sent += part.size
                }
            }
            // playlists
            val targets = synchronized(lock) { ArrayList(loadLocked(c).adds.keys) }
            for (key in targets) {
                try {
                    sent += sendPlaylist(c, api, key)
                } catch (e: Exception) {
                    if (e is Stop) throw e
                    stopFor(e)?.let { throw it }
                    if (code(e) == 404) synchronized(lock) {
                        // (deleted on Spotify: a picked Spotify playlist is dropped; an app playlist is made again next time)
                        val s = loadLocked(c)
                        if (key.startsWith(SP)) s.adds.remove(key)
                        else { s.links.remove(key); s.adds[key] = ArrayList() }
                        saveLocked(c, s)
                    }
                    if (error.isEmpty()) error = "" + (code(e).takeIf { it > 0 } ?: e.javaClass.simpleName)
                }
            }
        } catch (e: Stop) {
            error = e.why
        } catch (e: Exception) {
            error = stopFor(e)?.why ?: ("" + (code(e).takeIf { it > 0 } ?: e.javaClass.simpleName))
        }
        val left = synchronized(lock) {
            val s = loadLocked(c)
            s.lastError = error
            if (s.pending() == 0) s.since = 0L
            saveLocked(c, s)
            s.pending()
        }
        return Result(sent, left, error)
    }

    /** One target's songs; an app playlist without a Spotify copy gets one first, with all its Spotify songs. */
    private fun sendPlaylist(c: Context, api: Api, key: String): Int {
        val spotifyId: String
        val uris: List<String>
        if (key.startsWith(SP)) {
            spotifyId = key.removePrefix(SP)
            uris = synchronized(lock) { ArrayList(loadLocked(c).adds[key] ?: emptyList()) }
        } else {
            val linked = synchronized(lock) { loadLocked(c).links[key] }
            if (linked != null) {
                spotifyId = linked
                uris = synchronized(lock) { ArrayList(loadLocked(c).adds[key] ?: emptyList()) }
            } else {
                // (read outside this lock: the app playlist's own lock is taken first everywhere else)
                val p = UnifiedPlaylist.get(c, key)
                if (p == null) { synchronized(lock) { val s = loadLocked(c); s.adds.remove(key); saveLocked(c, s) }; return 0 }
                uris = p.tracks.map { it.uri }.filter { sendable(it) }
                if (uris.isEmpty()) { synchronized(lock) { val s = loadLocked(c); s.adds.remove(key); saveLocked(c, s) }; return 0 }
                val body = JSONObject().put("name", p.name).put("description", p.desc ?: "").put("public", false).toString()
                val made = try { api.call("POST", "/me/playlists", body) } catch (e: Exception) {
                    stopFor(e)?.let { throw it }
                    val uid = Spotify.userId()
                    if (uid.isNullOrEmpty()) throw e
                    api.call("POST", "/users/" + enc(uid) + "/playlists", body)
                }
                spotifyId = made.optString("id", "")
                if (spotifyId.isEmpty()) throw IllegalStateException("no playlist id")
                synchronized(lock) {
                    val s = loadLocked(c)
                    s.links[key] = spotifyId
                    // (the whole playlist now waits for its new copy, so a send cut short goes on from where it stopped;
                    // what was listed before is in it already)
                    s.adds[key] = ArrayList(uris)
                    saveLocked(c, s)
                }
            }
        }
        var n = 0
        var i = 0
        while (i < uris.size) {
            val part = uris.subList(i, minOf(uris.size, i + PLAYLIST_BATCH)).toList()
            playlistAdd(api, spotifyId, part)
            i += part.size
            n += part.size
            synchronized(lock) {
                val s = loadLocked(c)
                s.adds[key]?.let { l -> repeat(part.size) { if (l.isNotEmpty()) l.removeAt(0) } }
                s.sent += part.size; s.lastSent = System.currentTimeMillis()
                saveLocked(c, s)
            }
        }
        synchronized(lock) {
            val s = loadLocked(c)
            if (s.adds[key]?.isEmpty() == true) s.adds.remove(key)
            saveLocked(c, s)
        }
        return n
    }
}
