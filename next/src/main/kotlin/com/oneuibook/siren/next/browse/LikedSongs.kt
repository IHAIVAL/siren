package com.oneuibook.siren.next.browse

import android.content.SharedPreferences
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.Executor

/**
 * Which songs are liked, for the ✓ in every song list (user 12-03) and the plateau's heart: learned from the liked-songs
 * list itself, changed by [set].
 *
 * (API_MIN_PLAN C1) No song is asked about any more (each list and each new song asked `/me/library/contains`, 30–40 a
 * day): the whole liked list is read at most once a day ([LIST_MS]; only its first page when its count and newest song
 * are the same as last time) and a song not in it is not liked. Kept on the phone ([prefs]); a like or unlike in the app
 * changes it at once. A like changed on another device shows here within a day (as since 0.0.10).
 */
class LikedSongs(
    private val spotify: SpotifyBrowse,
    private val io: Executor,
    private val prefs: SharedPreferences? = null,
    private val now: () -> Long = System::currentTimeMillis,
) {
    companion object {
        /** The whole liked list is read again after this long. */
        const val LIST_MS = 24 * 3_600_000L
        /** A list that could not be read whole is tried again after this long. */
        const val RETRY_MS = 10 * 60_000L
        private const val PREF = "liked_known"
        private const val PAGE = 50
        /** At most this many liked songs are read (newest first). */
        const val MAX = 5000
        /** The liked list's first page, the one home's "좋아요" shelf and the library read too (one kept answer). */
        const val FIRST = "/me/tracks?limit=50"
    }

    private val _ids = MutableStateFlow<Set<String>>(emptySet())
    /** Spotify track ids known to be liked. */
    val ids: StateFlow<Set<String>> = _ids
    /** When the whole list was last read, and its count and newest song then. */
    @Volatile private var listAt = 0L
    @Volatile private var listTotal = -1
    @Volatile private var listHead = ""
    @Volatile private var triedAt = Long.MIN_VALUE / 2
    private val reading = java.util.concurrent.atomic.AtomicBoolean(false)

    init {
        runCatching {
            val o = JSONObject(prefs?.getString(PREF, null) ?: return@runCatching)
            val a = o.optJSONArray("liked") ?: JSONArray()
            _ids.value = (0 until a.length()).map { a.getString(it) }.toSet()
            listAt = o.optLong("list_at", 0L)
            listTotal = o.optInt("list_total", -1)
            listHead = o.optString("list_head", "")
        }
    }

    private fun save() {
        val p = prefs ?: return
        p.edit().putString(PREF, JSONObject().put("liked", JSONArray(_ids.value.toList())).put("list_at", listAt)
            .put("list_total", listTotal).put("list_head", listHead).toString()).apply()
    }

    fun isLiked(id: String) = id in _ids.value

    /** Signed out: nothing is known any more. */
    fun forget() { _ids.value = emptySet(); listAt = 0L; listTotal = -1; listHead = ""; prefs?.edit()?.remove(PREF)?.apply() }

    /** Songs read from the liked list are liked. */
    fun learn(likedIds: Collection<String>) {
        if (likedIds.isEmpty() || likedIds.all { it in _ids.value }) return
        _ids.value = _ids.value + likedIds
        io.execute { save() }
    }

    /**
     * Songs about to be shown: their ✓ comes from the liked list, read when it is over a day old (C1: nothing is asked
     * about the songs themselves).
     */
    fun check(@Suppress("UNUSED_PARAMETER") trackIds: List<String>) {
        val t = now()
        if (t - listAt < LIST_MS || t - triedAt < RETRY_MS) return
        if (!reading.compareAndSet(false, true)) return
        triedAt = t
        io.execute { try { readList() } finally { reading.set(false) } }
    }

    /**
     * The whole liked list (off the main thread): its first page, and when the count or the newest song changed since the
     * last whole read, every page. A list that stops short (Spotify asks to wait) only adds what it read.
     */
    private fun readList() {
        val first = runCatching { spotify.get(FIRST) }.getOrNull() ?: return
        val total = first.optInt("total", -1)
        val head = idAt(first, 0)
        if (listAt > 0 && total == listTotal && head == listHead) { listAt = now(); save(); return }
        val read = LinkedHashSet<String>()
        var page: JSONObject = first
        var offset = 0
        while (true) {
            val items = page.optJSONArray("items") ?: break
            for (i in 0 until items.length()) idAt(page, i).takeIf { it.isNotEmpty() }?.let { read += it }
            offset += PAGE
            if (items.length() < PAGE || page.isNull("next") || offset >= MAX || (total in 0..offset)) {
                _ids.value = withWaiting(read, _ids.value)
                listAt = now(); listTotal = total; listHead = head
                save()
                return
            }
            page = runCatching { spotify.get("/me/tracks?limit=$PAGE&offset=$offset") }.getOrNull() ?: break
        }
        // stopped short: what was read is liked; nothing is taken as unliked from a part of the list
        learn(read)
    }

    private fun idAt(page: JSONObject, i: Int): String =
        page.optJSONArray("items")?.optJSONObject(i)?.let { it.optJSONObject("track") ?: it }?.optString("id").orEmpty()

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
            io.execute { save() }
            q.add(trackId, like, say = q.limited())
            done(true)
            return
        }
        io.execute {
            val r = runCatching { send(trackId, like) }
            val limited = (r.exceptionOrNull() as? com.oneuibook.siren.next.spotify.ApiError)?.code == 429
            if (!(r.isSuccess || (limited && q != null))) _ids.value = if (was) _ids.value + trackId else _ids.value - trackId
            save()
            if (limited && q != null) q.add(trackId, like, say = true)
            done(r.isSuccess || (limited && q != null))
        }
    }

    /** The list read, with the likes still waiting to go to Spotify counted as done (old checkLiked: pendingLike first). */
    private fun withWaiting(read: Set<String>, shown: Set<String>): Set<String> {
        val q = waiting ?: return read
        var out: Set<String> = read
        for (id in shown + read) q.pending(id)?.let { out = if (it) out + id else out - id }
        return out
    }
}
