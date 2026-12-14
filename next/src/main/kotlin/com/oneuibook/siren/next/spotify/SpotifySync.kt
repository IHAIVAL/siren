package com.oneuibook.siren.next.spotify

import android.content.SharedPreferences
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The app's own likes and playlist adds, sent to Spotify in batches (old SpotifySync, PORT_PLAN 3.3; user 2026-12-02,
 * "로컬 좋아요 나중에 한번에 spotify에 연동", "플리에 추가도 로컬 음악파일 빼고 스포티파이에 올리게 하고 일정 쌓이면 그때마다
 * 보내버려").
 *
 * A like, a take-back or a song put in a playlist is only written down here; nothing is asked of Spotify then. Once
 * [THRESHOLD] changes wait (or the oldest has waited [MAX_AGE_MS], checked when the app opens or closes) they go out
 * together: likes 40 a request (`PUT /me/library`), playlist songs 100 a request (`POST /playlists/{id}/items`). Songs
 * from files on the phone are never sent.
 *
 * An app playlist gets a Spotify playlist of the same name the first time it is sent, with every Spotify song already
 * in it; after that only what is added. A Spotify playlist picked in the add list ("sp:<id>") gets just the songs.
 */
class SpotifySync(
    private val dir: File,
    private val prefs: SharedPreferences,
    private val playlists: UnifiedPlaylists,
    /** What Spotify is asked ([SpotifyBrowse.change] in the app, a fake in tests). */
    private val api: Api,
    /** Signed in and not told to wait (old canSend). */
    private val canSend: () -> Boolean = { true },
    /** Spotify asks the app to wait (old Spotify.isRateLimited). */
    private val limited: () -> Boolean = { false },
    /** The signed-in user's id (the older /users/{id}/playlists when /me/playlists is refused). */
    private val userId: () -> String? = { null },
    private val io: (() -> Unit) -> Unit = { it() },
    private val main: (() -> Unit) -> Unit = { it() },
    private val now: () -> Long = System::currentTimeMillis,
) : UnifiedPlaylists.Sync {
    companion object {
        const val PREF = "spotify_sync"
        const val THRESHOLD = 20
        const val MAX_AGE_MS = 60 * 60 * 1000L
        const val LIKE_BATCH = 40
        const val PLAYLIST_BATCH = 100
        const val FILE = "spotify_sync_v1.json"
        private const val SP = "sp:"
        /** The per-kind like endpoints from before `/me/library` (2026), by uri prefix. */
        private val OLD_LIBRARY = listOf("spotify:track:" to "/me/tracks", "spotify:episode:" to "/me/episodes")

        /** A Spotify song or episode: what can go in Liked Songs and in a Spotify playlist (a file on the phone cannot). */
        fun sendable(uri: String?): Boolean = uri != null && (uri.startsWith("spotify:track:") || uri.startsWith("spotify:episode:"))
    }

    /** What Spotify is asked: method, path, JSON body (or null). */
    fun interface Api { fun call(method: String, path: String, body: String?): JSONObject }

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

    fun enabled(): Boolean = prefs.getBoolean(PREF, true)

    // ------------------------------------------------------------------ the saved list

    private val lock = Any()
    private var cache: State? = null
    private val flushing = AtomicBoolean(false)

    private fun file() = File(dir, FILE)

    private fun loadLocked(): State {
        cache?.let { return it }
        val s = try {
            val f = file()
            if (f.isFile) State.from(JSONObject(f.readText(StandardCharsets.UTF_8))) else State()
        } catch (_: Throwable) { State() }
        cache = s
        return s
    }

    private fun saveLocked(s: State) {
        try {
            val f = file()
            f.parentFile?.mkdirs()
            val tmp = File(f.parentFile, "$FILE.tmp")
            tmp.writeText(s.toJson().toString(), StandardCharsets.UTF_8)
            if (!tmp.renameTo(f)) { f.writeText(s.toJson().toString(), StandardCharsets.UTF_8); tmp.delete() }
        } catch (_: Throwable) {}
    }

    /** A copy of the saved list (settings, tests). */
    fun snapshot(): State = synchronized(lock) { State.from(loadLocked().toJson()) }

    fun pending(): Int = synchronized(lock) { loadLocked().pending() }

    /** Where the app's like (＋) of a song stands with Spotify (roadmap P2: kept in the app vs. sent). */
    enum class LikeSync {
        /** Kept in the app only: a file on the phone, or sending is switched off. */
        APP_ONLY,
        /** Kept in the app, waiting for the next send (a like or a take-back). */
        WAITING,
        /** Kept in the app and nothing about it waits: Spotify has it as the app does. */
        SENT,
    }

    /** [LikeSync] for [uri]; the app's own like is kept either way (the store is the app's, not Spotify's). */
    fun likeState(uri: String?): LikeSync {
        if (!sendable(uri) || !enabled()) return LikeSync.APP_ONLY
        return synchronized(lock) {
            val s = loadLocked()
            if (uri in s.likeAdd || uri in s.likeDel || !s.backfilled) LikeSync.WAITING else LikeSync.SENT
        }
    }

    /** The app's like of [uri] still waiting to go: true a like, false a take-back, null nothing waits (R2). */
    fun pendingLike(uri: String): Boolean? = synchronized(lock) {
        val s = loadLocked()
        when (uri) { in s.likeAdd -> true; in s.likeDel -> false; else -> null }
    }

    /**
     * The last send stopped on its own (no network, a server error: not Spotify's wait, a sign-in, or nothing wrong):
     * true when what waits should go again once the phone is back online.
     */
    fun failedSoft(): Boolean = synchronized(lock) {
        val s = loadLocked()
        s.pending() > 0 && s.lastError.isNotEmpty() && s.lastError != "429" && s.lastError != "scope"
    }

    /** The phone is online again: a send that stopped for the network (or a server error) goes again now. */
    fun onNetworkBack() {
        if (enabled() && failedSoft()) flushAsync(null)
    }

    fun resetForTest() { synchronized(lock) { cache = null } }

    private inline fun edit(f: (State) -> Unit) {
        synchronized(lock) {
            val s = loadLocked()
            val before = s.pending()
            f(s)
            if (before == 0 && s.pending() > 0) s.since = now()
            if (s.pending() == 0) s.since = 0L
            saveLocked(s)
        }
    }

    // ------------------------------------------------------------------ what the app writes down

    /** The app's like of [uri] was given ([on]) or taken back. */
    override fun liked(uri: String, on: Boolean) {
        if (!sendable(uri) || !enabled()) return
        edit { s ->
            if (on) {
                s.likeDel.remove(uri)
                if (!s.likeAdd.contains(uri)) s.likeAdd.add(uri)
            } else {
                // (a like not sent yet is simply dropped: Spotify never hears of it)
                if (!s.likeAdd.remove(uri) && !s.likeDel.contains(uri)) s.likeDel.add(uri)
            }
        }
        maybeFlush()
    }

    /** Songs went into the app playlist [playlistId]; the ones from files on the phone stay in the app. */
    override fun added(playlistId: String, uris: List<String>) {
        if (playlistId.isEmpty() || !enabled()) return
        if (playlistId == UnifiedPlaylists.LIKED_ID) { for (u in uris) liked(u, true); return }
        val send = uris.filter { sendable(it) }
        if (send.isEmpty()) return
        // (not linked yet, the list only counts towards a send: the whole playlist goes when it is made on Spotify)
        edit { s -> s.adds.getOrPut(playlistId) { ArrayList() }.addAll(send) }
        maybeFlush()
    }

    /** Songs for a Spotify playlist the user picked; returns how many will go (files on the phone do not). */
    fun addToSpotifyPlaylist(spotifyId: String?, uris: List<String?>?): Int {
        if (spotifyId.isNullOrEmpty() || uris == null) return 0
        val send = uris.filter { sendable(it) }.map { it!! }
        if (send.isEmpty()) return 0
        edit { s -> s.adds.getOrPut(SP + spotifyId) { ArrayList() }.addAll(send) }
        maybeFlush()
        return send.size
    }

    /** An app playlist was deleted: its Spotify copy stays, nothing more goes to it. */
    override fun deleted(playlistId: String) {
        if (playlistId.isEmpty()) return
        edit { s -> s.adds.remove(playlistId); s.links.remove(playlistId) }
    }

    /** Siren 링크 L3: the Spotify copy of the app playlist [appId] ("" none), sent with the playlist to the user's other Sirens. */
    fun spotifyCopyOf(appId: String): String = synchronized(lock) { loadLocked().links[appId].orEmpty() }

    /**
     * Siren 링크 L3: another of the user's Sirens made the Spotify copy [spotifyId] of the app playlist [appId]: this
     * one uses it too (no second copy); songs added here and not sent yet go to it.
     */
    fun adoptCopy(appId: String, spotifyId: String) {
        if (appId.isEmpty() || spotifyId.isEmpty() || appId == UnifiedPlaylists.LIKED_ID) return
        synchronized(lock) { if (loadLocked().links[appId] == spotifyId) return }
        edit { s ->
            if (s.links[appId] == null) {
                s.links[appId] = spotifyId
                if (s.adds[appId]?.isEmpty() == true) s.adds.remove(appId)
            }
        }
    }

    /** The Spotify playlists made for app playlists (left out of the add list: they show as the app playlist). */
    fun linkedSpotifyIds(): Set<String> = synchronized(lock) { HashSet(loadLocked().links.values) }

    /** The app playlist whose Spotify copy is the Spotify playlist [spotifyId]; null when it is no copy of one. */
    fun appPlaylistOf(spotifyId: String): String? =
        if (spotifyId.isEmpty()) null else synchronized(lock) { loadLocked().links.entries.firstOrNull { it.value == spotifyId }?.key }

    /**
     * Once (and again when the setting is switched back on): every Spotify song already liked in the app, and every app
     * playlist with a Spotify song that has no Spotify copy yet.
     */
    fun backfill(force: Boolean) {
        if (!enabled()) return
        val likeUris = playlists.liked(false)?.tracks?.map { it.uri }?.filter { sendable(it) }?.reversed() ?: emptyList()
        val lists = playlists.list().filter { p -> p.id != UnifiedPlaylists.LIKED_ID && p.tracks.any { sendable(it.uri) } }.map { it.id }
        edit { s ->
            if (s.backfilled && !force) return@edit
            s.backfilled = true
            // (oldest first, so the newest like ends up on top in Spotify too)
            for (u in likeUris) if (!s.likeAdd.contains(u)) { s.likeDel.remove(u); s.likeAdd.add(u) }
            for (id in lists) if (!s.links.containsKey(id)) s.adds.getOrPut(id) { ArrayList() }
        }
        maybeFlush()
    }

    /** The setting switched back on: everything already there is written down again (old Settings: backfill(m, true)). */
    fun backfillAsync() = io { backfill(true) }

    // ------------------------------------------------------------------ sending

    /** Sends when [THRESHOLD] changes wait. */
    fun maybeFlush() {
        val due = synchronized(lock) { loadLocked().pending() >= THRESHOLD }
        if (due) flushAsync(null)
    }

    /** At app start and when it closes: also sends what has waited [MAX_AGE_MS]; the one-time backfill runs first. */
    fun onAppEvent() {
        if (!enabled()) return
        io {
            backfill(false)
            val due = synchronized(lock) {
                val s = loadLocked()
                s.pending() >= THRESHOLD || (s.pending() > 0 && now() - s.since >= MAX_AGE_MS)
            }
            if (due) flushAsync(null)
        }
    }

    /** What one send did: songs sent, songs still waiting, and why it stopped early ("" when it did not). */
    class Result(val sent: Int, val left: Int, val error: String)

    /** Sends everything now (settings). [done] gets the result on the main thread. */
    fun flushAsync(done: ((Result) -> Unit)?) {
        if (!canSend()) { done?.let { d -> main { d(Result(0, pending(), if (limited()) "429" else "login")) } }; return }
        if (!flushing.compareAndSet(false, true)) { done?.let { d -> main { d(Result(0, pending(), "busy")) } }; return }
        io {
            val r = try { flush() } finally { flushing.set(false) }
            done?.let { d -> main { d(r) } }
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun code(e: Exception) = (e as? ApiError)?.code ?: 0

    /** Stops the whole send: Spotify asked to wait, or the sign-in cannot change the library. */
    private class Stop(val why: String) : Exception(why)

    private fun stopFor(e: Exception): Stop? = when (code(e)) {
        429 -> Stop("429")
        401, 403 -> Stop("scope")
        else -> null
    }

    /** What one like request did: the songs Spotify took, and why the others were not taken ("" when all were). */
    private class Sent(val uris: List<String>, val error: String)

    /**
     * Likes or takes back [uris] (≤ 40): the 2026 library endpoint; if that is refused, the older per-kind ones, songs
     * (`/me/tracks`) and podcast episodes (`/me/episodes`). What those older ones do not take stays waiting (before, an
     * episode in a refused batch was dropped without being sent).
     */
    private fun library(method: String, uris: List<String>): Sent {
        try {
            api.call(method, "/me/library?uris=" + enc(uris.joinToString(",")), null)
            return Sent(uris, "")
        } catch (e: Exception) {
            stopFor(e)?.let { throw it }
            val sent = ArrayList<String>()
            var failed: Exception = e
            for ((prefix, path) in OLD_LIBRARY) {
                val part = uris.filter { it.startsWith(prefix) }
                if (part.isEmpty()) continue
                try {
                    api.call(method, "$path?ids=" + enc(part.joinToString(",") { it.removePrefix(prefix) }), null)
                    sent += part
                } catch (e2: Exception) {
                    stopFor(e2)?.let { throw it }
                    failed = e2
                }
            }
            if (sent.isEmpty()) throw failed
            val why = if (sent.size == uris.size) "" else "" + (code(failed).takeIf { it > 0 } ?: failed.javaClass.simpleName)
            return Sent(sent, why)
        }
    }

    /** Adds [uris] (≤ 100) at the end of Spotify playlist [id]: `/items` (2026), `/tracks` if that is refused. */
    private fun playlistAdd(id: String, uris: List<String>) {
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
    fun flush(): Result {
        var sent = 0
        var error = ""
        try {
            // likes, then take-backs
            for (add in booleanArrayOf(true, false)) {
                // (songs the older endpoints did not take: kept for next time, not asked again in this send)
                val held = HashSet<String>()
                while (true) {
                    val part = synchronized(lock) {
                        (if (add) loadLocked().likeAdd else loadLocked().likeDel).filter { it !in held }.take(LIKE_BATCH)
                    }
                    if (part.isEmpty()) break
                    val r = library(if (add) "PUT" else "DELETE", part)
                    synchronized(lock) {
                        val s = loadLocked()
                        (if (add) s.likeAdd else s.likeDel).removeAll(r.uris.toSet())
                        s.sent += r.uris.size; s.lastSent = now()
                        saveLocked(s)
                    }
                    sent += r.uris.size
                    held += part - r.uris.toSet()
                    if (r.error.isNotEmpty() && error.isEmpty()) error = r.error
                }
            }
            // playlists
            val targets = synchronized(lock) { ArrayList(loadLocked().adds.keys) }
            for (key in targets) {
                try {
                    sent += sendPlaylist(key)
                } catch (e: Exception) {
                    if (e is Stop) throw e
                    stopFor(e)?.let { throw it }
                    if (code(e) == 404) synchronized(lock) {
                        // (deleted on Spotify: a picked Spotify playlist is dropped; an app playlist is made again next time)
                        val s = loadLocked()
                        if (key.startsWith(SP)) s.adds.remove(key)
                        else { s.links.remove(key); s.adds[key] = ArrayList() }
                        saveLocked(s)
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
            val s = loadLocked()
            s.lastError = error
            if (s.pending() == 0) s.since = 0L
            saveLocked(s)
            s.pending()
        }
        return Result(sent, left, error)
    }

    /** One target's songs; an app playlist without a Spotify copy gets one first, with all its Spotify songs. */
    private fun sendPlaylist(key: String): Int {
        val spotifyId: String
        val uris: List<String>
        if (key.startsWith(SP)) {
            spotifyId = key.removePrefix(SP)
            uris = synchronized(lock) { ArrayList(loadLocked().adds[key] ?: emptyList()) }
        } else {
            val linked = synchronized(lock) { loadLocked().links[key] }
            if (linked != null) {
                spotifyId = linked
                uris = synchronized(lock) { ArrayList(loadLocked().adds[key] ?: emptyList()) }
            } else {
                // (read outside this lock: the playlists' own lock is taken first everywhere else)
                val p = playlists.get(key)
                if (p == null) { synchronized(lock) { val s = loadLocked(); s.adds.remove(key); saveLocked(s) }; return 0 }
                uris = p.tracks.map { it.uri }.filter { sendable(it) }
                if (uris.isEmpty()) { synchronized(lock) { val s = loadLocked(); s.adds.remove(key); saveLocked(s) }; return 0 }
                val body = JSONObject().put("name", p.name).put("description", p.desc).put("public", false).toString()
                val made = try { api.call("POST", "/me/playlists", body) } catch (e: Exception) {
                    stopFor(e)?.let { throw it }
                    val uid = userId()
                    if (uid.isNullOrEmpty()) throw e
                    api.call("POST", "/users/" + enc(uid) + "/playlists", body)
                }
                spotifyId = made.optString("id", "")
                if (spotifyId.isEmpty()) throw IllegalStateException("no playlist id")
                synchronized(lock) {
                    val s = loadLocked()
                    s.links[key] = spotifyId
                    // (the whole playlist now waits for its new copy, so a send cut short goes on from where it stopped;
                    // what was listed before is in it already)
                    s.adds[key] = ArrayList(uris)
                    saveLocked(s)
                }
            }
        }
        var n = 0
        var i = 0
        while (i < uris.size) {
            val part = uris.subList(i, minOf(uris.size, i + PLAYLIST_BATCH)).toList()
            playlistAdd(spotifyId, part)
            i += part.size
            n += part.size
            synchronized(lock) {
                val s = loadLocked()
                s.adds[key]?.let { l -> repeat(part.size) { if (l.isNotEmpty()) l.removeAt(0) } }
                s.sent += part.size; s.lastSent = now()
                saveLocked(s)
            }
        }
        synchronized(lock) {
            val s = loadLocked()
            if (s.adds[key]?.isEmpty() == true) s.adds.remove(key)
            saveLocked(s)
        }
        return n
    }
}
