package com.oneuibook.siren.next.browse

import android.content.SharedPreferences
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor

/**
 * Which songs are liked, for the ✓ in every song list (user 12-03) and the plateau's heart: learned from the liked-songs
 * list itself and asked for the songs shown (batched), changed by [set].
 *
 * (API diet A3) What is known is kept on the phone ([prefs]): the liked list teaches it, a like or unlike in the app
 * changes it at once, and a song not known is asked once and its answer used for a day. A like changed on another
 * device shows here within a day (0.20.0 asked every list's songs every time).
 */
class LikedSongs(
    private val spotify: SpotifyBrowse,
    private val io: Executor,
    private val prefs: SharedPreferences? = null,
    private val now: () -> Long = System::currentTimeMillis,
) {
    companion object {
        const val KEEP_MS = 24 * 3_600_000L
        private const val PREF = "liked_known"
        private const val MAX = 5000
    }

    /** id → when it was learned or answered (liked or not). */
    private val known = ConcurrentHashMap<String, Long>()
    private val _ids = MutableStateFlow<Set<String>>(emptySet())
    /** Spotify track ids known to be liked. */
    val ids: StateFlow<Set<String>> = _ids
    private val asked = ConcurrentHashMap.newKeySet<String>()

    init {
        runCatching {
            val o = JSONObject(prefs?.getString(PREF, null) ?: return@runCatching)
            val a = o.optJSONArray("liked") ?: JSONArray()
            _ids.value = (0 until a.length()).map { a.getString(it) }.toSet()
            val at = o.optJSONObject("at") ?: JSONObject()
            at.keys().forEach { k -> known[k] = at.getLong(k) }
        }
    }

    private fun save() {
        val p = prefs ?: return
        val t = now()
        known.entries.removeIf { t - it.value > KEEP_MS && it.key !in _ids.value }
        if (known.size > MAX) known.entries.sortedBy { it.value }.take(known.size - MAX).forEach { known.remove(it.key) }
        val at = JSONObject()
        known.forEach { (k, v) -> at.put(k, v) }
        p.edit().putString(PREF, JSONObject().put("liked", JSONArray(_ids.value.toList())).put("at", at).toString()).apply()
    }

    private fun fresh(id: String): Boolean = known[id]?.let { now() - it < KEEP_MS } ?: false

    fun isLiked(id: String) = id in _ids.value

    /** Signed out: nothing is known any more. */
    fun forget() { _ids.value = emptySet(); asked.clear(); known.clear(); prefs?.edit()?.remove(PREF)?.apply() }

    /** Songs read from the liked list are liked (and need no asking). */
    fun learn(likedIds: Collection<String>) {
        if (likedIds.isEmpty()) return
        val t = now()
        likedIds.forEach { known[it] = t }
        _ids.value = _ids.value + likedIds
        io.execute { save() }
    }

    /** Asks about the songs not known (or known over a day ago), 40 at a time (the 2026 /me/library/contains, else /me/tracks/contains). */
    fun check(trackIds: List<String>) {
        val todo = trackIds.filter { !fresh(it) && asked.add(it) }
        if (todo.isEmpty()) return
        io.execute {
            for (part in todo.chunked(40)) {
                val ans = runCatching {
                    spotify.get("/me/library/contains?uris=" + SpotifyBrowse.enc(part.joinToString(",") { "spotify:track:$it" }))
                }.recoverCatching { spotify.get("/me/tracks/contains?ids=" + part.joinToString(",")) }.getOrNull()
                val a = ans?.optJSONArray("items")
                if (a == null) { asked.removeAll(part.toSet()); continue }
                val yes = part.filterIndexed { i, _ -> a.optBoolean(i) }
                val no = part.toSet() - yes.toSet()
                val t = now()
                part.forEach { known[it] = t }
                asked.removeAll(part.toSet())
                _ids.value = withWaiting(_ids.value - no + yes, part)
            }
            save()
        }
    }

    /**
     * The ♡'s likes kept while Spotify asks the app to wait (old Player.queueLike, PORT_PLAN 3.1); the app sets it.
     * Without one a refusal by the wait puts the like back, as any other refusal does.
     */
    var waiting: com.oneuibook.siren.next.spotify.LikeQueue? = null

    /** One like or unlike to Spotify: the 2026 library endpoint, the older saved-tracks one if that is refused (not a wait). */
    fun send(trackId: String, like: Boolean) {
        val m = if (like) "PUT" else "DELETE"
        try { spotify.change(m, "/me/library?uris=" + SpotifyBrowse.enc("spotify:track:$trackId")) }
        catch (e: com.oneuibook.siren.next.spotify.ApiError) {
            if (e.code == 429) throw e
            spotify.change(m, "/me/tracks?ids=$trackId")
        }
    }

    /**
     * Like or unlike: shown at once, sent after; put back if Spotify refuses. While Spotify asks the app to wait (or a
     * like of this song still waits) it is kept in [waiting] and stays shown (old toggleLike: "it stays, is kept, and goes
     * to Spotify once the limit lifts").
     */
    fun set(trackId: String, like: Boolean, done: (Boolean) -> Unit = {}) {
        val was = isLiked(trackId)
        _ids.value = if (like) _ids.value + trackId else _ids.value - trackId
        val q = waiting
        if (q != null && (q.limited() || q.pending(trackId) != null)) {
            known[trackId] = now()
            io.execute { save() }
            q.add(trackId, like, say = q.limited())
            done(true)
            return
        }
        io.execute {
            val r = runCatching { send(trackId, like) }
            val limited = (r.exceptionOrNull() as? com.oneuibook.siren.next.spotify.ApiError)?.code == 429
            if (r.isSuccess || (limited && q != null)) known[trackId] = now()
            else _ids.value = if (was) _ids.value + trackId else _ids.value - trackId
            save()
            if (limited && q != null) q.add(trackId, like, say = true)
            done(r.isSuccess || (limited && q != null))
        }
    }

    /** A like still waiting counts as done (old checkLiked: pendingLike first). */
    private fun withWaiting(s: Set<String>, ids: Collection<String>): Set<String> {
        val q = waiting ?: return s
        var out = s
        for (id in ids) q.pending(id)?.let { out = if (it) out + id else out - id }
        return out
    }
}
