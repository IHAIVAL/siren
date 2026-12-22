package com.oneuibook.siren.next.spotify

import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.Track
import org.json.JSONObject

/**
 * "이어서 재생" (old Player.queue + contextQueue; b30, user "플레이리스트에서 틀었는데 대기 하나도 안나옴": the list was never
 * filled). API_MIN_PLAN C10: worked out from the playlist or album it plays from when not shuffled; Spotify's queue asked
 * for songs added by hand, when it cannot be worked out, and when the queue is opened (kept 60 s). When Spotify cannot answer (daily quota used up, user 12-03 "이거 안뜨는거") or answers nothing, the songs
 * after this one in the playlist or album it plays from stand in. The place's name, for the strip, is looked up once.
 */
class UpNext(
    private val store: PlayerStore,
    /** GET /me/player/queue. */
    private val ask: () -> JSONObject,
    /** The songs after the track in the place (uri, track id, title), or null. */
    private val fallback: (String, String, String) -> List<Track>?,
    /** The place's name and how many songs it has, 0 unknown (playlist / album uri), or null. */
    private val nameOf: (String) -> Pair<String, Int>?,
    private val io: (() -> Unit) -> Unit,
    private val later: (Long, () -> Unit) -> Unit,
    private val clock: () -> Long,
) {
    companion object {
        const val SETTLE_MS = 700L
        /** The queue screen asks Spotify again when its last answer is older (old 12 s; API_MIN_PLAN C10 60 s). */
        const val KEEP_MS = 60_000L
        const val MAX = 35
        /** (API diet A4) A song change with this many songs still listed (same shuffle, repeat, place) asks nothing. */
        const val MIN_LEFT = 5
        fun key(s: PlayerState) = s.track?.let { "${it.id}|${s.shuffle}|${s.repeat}|${s.context.uri}" }
        /** A /me/player/queue answer's "queue". */
        fun parse(o: JSONObject): List<Track> {
            val a = o.optJSONArray("queue") ?: return emptyList()
            return (0 until a.length()).mapNotNull { SpotifyMapping.track(a.optJSONObject(it)) }
        }
    }

    private var lastKey: String? = null
    private var seq = 0
    private var loadedAt = Long.MIN_VALUE / 2
    /** The song the shown list follows (its songs come after it), so a later song can keep it. Main thread. */
    @Volatile private var listFor: com.oneuibook.siren.next.state.TrackId? = null
    /** The song Spotify last answered an empty queue for (old fetchedQueue). */
    @Volatile private var emptyFor: com.oneuibook.siren.next.state.TrackId? = null
    /** The in-app player's own next songs ([fromPlayer]) and the song they follow: always the list's head. */
    @Volatile private var sdkNext: Pair<com.oneuibook.siren.next.state.TrackId, List<Track>>? = null

    /** The in-app player's next songs for [t], or none. */
    private fun sdkFor(t: Track): List<Track> = sdkNext?.takeIf { it.first == t.id }?.second.orEmpty()

    /** [list] with the in-app player's next songs for [t] at its head (each once). */
    private fun withSdk(t: Track, list: List<Track>): List<Track> {
        val head = sdkFor(t)
        if (head.isEmpty()) return list
        return (head + list.filter { c -> head.none { it.id == c.id } }).take(MAX)
    }

    /**
     * No song that way (old Player.noNeighbor): only forward, with repeat off, once Spotify answered an empty queue for
     * the song playing now and nothing is listed; a cover pulled that way only gives a little.
     */
    fun noNeighbor(dir: Int, s: PlayerState): Boolean {
        val t = s.track ?: return true
        return dir > 0 && s.repeat == com.oneuibook.siren.next.state.RepeatMode.OFF && emptyFor == t.id && s.upNext.isEmpty()
    }

    /** Every state: a new song or order asks again, once it has settled. Main thread. */
    fun follow(s: PlayerState) {
        val k = key(s) ?: return
        if (k == lastKey) return
        val prev = lastKey
        lastKey = k
        // (old activeQueue: the list never empties when the song moves on; the songs up to the new one go at once,
        // b30 "대기 하나도 안나옴", diff item 32)
        val t = s.track
        if (t != null && listFor != t.id) {
            val at = s.upNext.indexOfFirst { it.id == t.id }
            if (at >= 0) {
                listFor = t.id
                store.update { st -> if (st.track?.id == t.id) st.copy(upNext = st.upNext.drop(st.upNext.indexOfFirst { it.id == t.id } + 1)) else st }
            }
        }
        // (API diet A4: 0.20.0 asked Spotify on every song; the list moving on is enough while enough of it is left and
        // the order and place are the same. Asked again when the queue opens, shuffle / repeat / place change, a song is
        // added, or fewer than five are left; a queue changed on another device shows when the queue is opened.)
        if (!dirty && t != null && listFor == t.id && prev?.substringAfter('|') == k.substringAfter('|') &&
            store.value.upNext.size >= MIN_LEFT) return
        // (API_MIN_PLAN C10: Spotify's queue is asked only for songs added by hand, or when the list cannot be worked out
        // here. Not shuffled, from a playlist or album: the songs after this one in it, from what is kept. Shuffled: the
        // in-app player's own next two ([fromPlayer]); the rest when the queue is opened ([shown]).)
        val my = ++seq
        val local = !dirty && !s.shuffle && s.context.uri != null
        if (!dirty && s.shuffle) {
            // (shuffled: the next song asks nothing; shuffle just turned on, or a new place, asks once for the new order)
            val was = prev?.split('|')
            if (was != null && was.getOrNull(1) == "true" && was.getOrNull(3) == s.context.uri.toString()) return
        }
        later(SETTLE_MS) { if (my == seq) load(askSpotify = !local) }
    }

    /** Something was put in Spotify's queue: the next change (or now, when [now]) asks again. */
    @Volatile private var dirty = false
    fun changed(now: Boolean = true) { dirty = true; if (now) { val my = ++seq; later(SETTLE_MS) { if (my == seq) load() } } }

    /**
     * The in-app player's own next songs ([SdkState.next]) while it plays [now] (0.0.12 feedback C, "무한 재생 켜져있을때
     * 다음곡 로딩이 바로 안되니까 한박자씩 느린듯"): when the list is empty or starts with another song, they go at its
     * head at once, without a request (Spotify's queue may be held by a wait, and lists nothing past the end of a place
     * where autoplay goes on), so the next song's cover, mirror and lyrics are made ahead. Main thread.
     */
    fun fromPlayer(now: com.oneuibook.siren.next.state.TrackId, next: List<Track>) {
        if (next.isEmpty()) return
        val st = store.value
        if (st.track?.id != now || next.any { it.id == now }) return
        com.oneuibook.siren.next.playback.SkipTrace.playerNext = next.map { it.id.value }
        // (0.0.14 b63 "렉 시발 미러 시발": they are remembered and kept at the head whatever list comes after them, so the
        // next song's cover, mirror and lyrics are made for the song that really comes)
        sdkNext = now to next
        if (st.upNext.take(next.size).map { it.id } == next.map { it.id }) return
        listFor = now
        emptyFor = null
        store.update { s ->
            if (s.track?.id != now) s
            else s.copy(upNext = next + s.upNext.filter { c -> next.none { it.id == c.id } })
        }
    }

    /** A row was played from (old playFromActiveQueue): the rows before it and itself go, the rest stays for it. */
    fun playedFrom(i: Int) {
        val t = store.value.upNext.getOrNull(i) ?: return
        listFor = t.id
        store.update { st -> st.copy(upNext = st.upNext.drop(i + 1)) }
    }

    /** The queue is shown: ask again if the last answer is old (old: 12 s). */
    fun shown() { if (clock() - loadedAt > KEEP_MS) { seq++; load() } }

    /**
     * [ask]: Spotify's queue (else the list is worked out from the place it plays from, and Spotify is asked only when that
     * gives nothing, C10).
     */
    fun load(askSpotify: Boolean = true) {
        val s = store.value
        val t = s.track ?: return
        val my = seq
        if (askSpotify) { loadedAt = clock(); dirty = false }
        val ctx = s.context.uri
        io {
            if (!askSpotify) {
                val here = ctx?.let { runCatching { fallback(it, t.id.local, t.title) }.getOrNull() }
                if (here.isNullOrEmpty()) { if (my == seq) load(askSpotify = true); return@io }
                // (0.0.14 b63: the place's order is not what plays when the in-app player names another next song, a
                // Spotify-side shuffle or a song added by hand; then Spotify's queue is asked once, its next songs first)
                val sdk = sdkFor(t)
                if (sdk.isNotEmpty() && sdk.first().id != here.first().id) { if (my == seq) load(askSpotify = true); return@io }
                val name = if (s.context.name.isEmpty()) runCatching { nameOf(ctx) }.getOrNull() else null
                store.update { st ->
                    if (st.track?.id != t.id || my != seq) st
                    else {
                        listFor = t.id
                        st.copy(upNext = withSdk(t, here), context = if (name != null && st.context.uri == ctx) st.context.copy(name = name.first, count = name.second) else st.context)
                    }
                }
                return@io
            }
            // (old loadQueue: Spotify's queue, at most 35, until it repeats; empty or failed, the list shown for this
            // song stays; with none, the songs after this one in its playlist / album)
            val asked = runCatching { parse(ask()) }.getOrNull()?.let { trim(it, t) }
            if (asked != null) emptyFor = if (asked.isEmpty()) t.id else null
            val keep = if (listFor == t.id) store.value.upNext.takeIf { it.isNotEmpty() } else null
            val list = asked?.takeIf { it.isNotEmpty() } ?: keep
                ?: ctx?.let { runCatching { fallback(it, t.id.local, t.title) }.getOrNull() } ?: emptyList()
            val name = if (s.context.name.isEmpty() && ctx != null) runCatching { nameOf(ctx) }.getOrNull() else null
            store.update { st ->
                if (st.track?.id != t.id || my != seq) st
                else {
                    listFor = t.id
                    st.copy(upNext = withSdk(t, list), context = if (name != null && st.context.uri == ctx) st.context.copy(name = name.first, count = name.second) else st.context)
                }
            }
        }
    }

    /** At most 35 songs, up to where Spotify's list starts over (old: it stops at the first song seen again). */
    private fun trim(q: List<Track>, now: Track): List<Track> {
        val seen = hashSetOf(now.id)
        val out = ArrayList<Track>()
        for (x in q.take(MAX)) { if (!seen.add(x.id)) break; out += x }
        return out
    }
}
