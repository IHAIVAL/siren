package com.oneuibook.siren.next.browse

import android.content.SharedPreferences
import com.oneuibook.siren.next.spotify.LikedList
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
    /** Where the liked list is kept between reads ([list]; the app's is the one Pregen kept before); null: in memory. */
    listFile: java.io.File? = null,
    /** Where the list is read: its pages go up to 30 s apart, so not on the browse threads (the app gives its own). */
    private val slow: Executor = io,
    private val sleep: (Long) -> Unit = { Thread.sleep(it) },
    private val now: () -> Long = System::currentTimeMillis,
) {
    companion object {
        /** The whole liked list is read again after this long. */
        const val LIST_MS = 24 * 3_600_000L
        /** A list that could not be read whole is tried again after this long. */
        const val RETRY_MS = 10 * 60_000L
        private const val PREF = "liked_known"
        /** At most this many liked songs are read (newest first). */
        const val MAX = LikedList.MAX
        /** The liked list's first page, the one home's "좋아요" shelf and the library read too (one kept answer). */
        const val FIRST = LikedList.FIRST
        /**
         * Just connected (2.0.0 item 9, F4): the first page's ✓ at once, the rest of the list only after this long, so
         * the first screens' own requests (and the web player's sign-in) go first.
         */
        const val FIRST_REST_MS = 60_000L
    }

    /** The liked list's one reader (2.0.0 item 9, F3): the ✓ here and the songs made ahead read the same list, kept once. */
    val list: LikedList = LikedList(listFile,
        { o -> com.oneuibook.siren.next.look.Moving.awaitRest(); runCatching { spotify.webOnly(LikedList.path(o)) }.getOrNull() },
        { o -> runCatching { spotify.get(LikedList.path(o)) }.getOrNull() },
        spotify::browseWaitMs, sleep, now)

    private val _ids = MutableStateFlow<Set<String>>(emptySet())
    /** Spotify track ids known to be liked. */
    val ids: StateFlow<Set<String>> = _ids
    private val _whole = MutableStateFlow(false)
    /** The whole list was read once: [ids] is how many there are (before, only the ones met so far). */
    val whole: StateFlow<Boolean> = _whole
    /** When the whole list was last read, and its count and newest song then. */
    @Volatile private var listAt = 0L
    @Volatile private var listTotal = -1
    @Volatile private var listHead = ""
    @Volatile private var triedAt = Long.MIN_VALUE / 2
    private val reading = java.util.concurrent.atomic.AtomicBoolean(false)
    /** Signing out moves it on: a read going for the old account adds nothing. */
    @Volatile private var generation = 0

    init {
        runCatching {
            val o = JSONObject(prefs?.getString(PREF, null) ?: return@runCatching)
            val a = o.optJSONArray("liked") ?: JSONArray()
            _ids.value = (0 until a.length()).map { a.getString(it) }.toSet()
            listAt = o.optLong("list_at", 0L)
            _whole.value = listAt > 0L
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
    fun forget() {
        generation++
        dropped.clear(); meanwhile.clear()
        _ids.value = emptySet(); _whole.value = false; listAt = 0L; listTotal = -1; listHead = ""; prefs?.edit()?.remove(PREF)?.apply()
        slow.execute { list.forget() }
    }

    /** The liked list read whole (or the kept whole list taken): its tracks, newest first; on the reading thread. */
    @Volatile var onWhole: ((List<JSONObject>) -> Unit)? = null

    /**
     * The app took a like back (＋'s sheet, R2): the ✓ goes at once, not at the next read of the list; the take-back
     * itself goes to Spotify with the app's other likes ([held] keeps it off until then).
     */
    fun drop(id: String) {
        dropped += id
        meanwhile[id] = false
        if (id !in _ids.value) return
        _ids.value = _ids.value - id
        io.execute { save() }
    }

    /**
     * What [drop] took off since the app started: a list on a page that was read before still has them, also once Spotify
     * knows of the take-back. Only the whole list read anew likes one again.
     */
    private val dropped = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /**
     * Likes and take-backs made while the list is being read: its pages were asked for before them (the first time a whole
     * minute before), so they stand against what it says.
     */
    private val meanwhile = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    /**
     * The app's own likes still waiting to go to Spotify, by track id (true like, false take-back), or null: a read of
     * the list does not undo them before they are sent (R2). The app sets it.
     */
    @Volatile var held: ((String) -> Boolean?)? = null

    /** Songs read from the liked list are liked, but for those whose take-back Spotify or the page does not know of yet. */
    fun learn(likedIds: Collection<String>) {
        val known = _ids.value
        val new = likedIds.filter { it !in known }
        if (new.isEmpty()) return
        val q = waiting?.all().orEmpty()
        val h = held
        val liked = new.filter { it !in dropped && meanwhile[it] != false && (q[it] ?: h?.invoke(it)) != false }
        if (liked.isEmpty()) return
        _ids.value = _ids.value + liked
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
        slow.execute { try { readList() } finally { reading.set(false) } }
    }

    /**
     * The liked list (off the main thread), through [list]: its first page, and when the count or the newest song changed
     * since the last whole read, every page, paced (F3). The ✓ fill in page by page. The first time (just connected, F4)
     * only the first page at once, the rest after [FIRST_REST_MS]. A list that stops short (Spotify asks to wait) only
     * adds what it read.
     */
    private fun readList() {
        val g = generation
        meanwhile.clear()
        val firstTime = listAt == 0L
        val r = list.read({ generation != g }, { page -> if (generation == g) learn(page.map { it.optString("id") }.filter { it.isNotEmpty() }) },
            if (firstTime) FIRST_REST_MS else 0L) ?: return
        if (generation != g) return
        when {
            r.unchanged || r.whole -> {
                if (!r.unchanged || firstTime) {
                    _ids.value = withWaiting(r.ids().toSet(), _ids.value)
                    dropped.removeAll(_ids.value)
                }
                listAt = now(); listTotal = r.total; listHead = r.head
                _whole.value = true
                save()
                onWhole?.let { f -> runCatching { f(r.tracks) } }
            }
            // stopped short: what was read is liked (learned page by page); nothing is taken as unliked from a part
            else -> learn(r.ids())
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
        if (like) dropped -= trackId
        meanwhile[trackId] = like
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
            if (!(r.isSuccess || (limited && q != null))) {
                meanwhile -= trackId
                _ids.value = if (was) _ids.value + trackId else _ids.value - trackId
            }
            save()
            if (limited && q != null) q.add(trackId, like, say = true)
            done(r.isSuccess || (limited && q != null))
        }
    }

    /** The list read, with the likes still waiting to go to Spotify counted as done (old checkLiked: pendingLike first). */
    private fun withWaiting(read: Set<String>, shown: Set<String>): Set<String> {
        val q = waiting
        val h = held
        var out: Set<String> = read
        for ((id, on) in meanwhile) out = if (on) out + id else out - id
        if (q == null && h == null) return out
        for (id in shown + read) (q?.pending(id) ?: h?.invoke(id))?.let { out = if (it) out + id else out - id }
        return out
    }
}
