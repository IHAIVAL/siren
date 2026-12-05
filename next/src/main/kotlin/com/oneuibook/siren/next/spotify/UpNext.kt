package com.oneuibook.siren.next.spotify

import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.Track
import org.json.JSONObject

/**
 * "이어서 재생" (old Player.queue + contextQueue; b30, user "플레이리스트에서 틀었는데 대기 하나도 안나옴": the list was never
 * filled). For each song (and shuffle, repeat, place) Spotify's queue is asked once, shortly after it changes; kept 12 s
 * (old). When Spotify cannot answer (daily quota used up, user 12-03 "이거 안뜨는거") or answers nothing, the songs
 * after this one in the playlist or album it plays from stand in. The place's name, for the strip, is looked up once.
 */
class UpNext(
    private val store: PlayerStore,
    /** GET /me/player/queue. */
    private val ask: () -> JSONObject,
    /** The songs after the track in the place (uri, track id, title), or null. */
    private val fallback: (String, String, String) -> List<Track>?,
    /** The place's name (playlist / album uri), or null. */
    private val nameOf: (String) -> String?,
    private val io: (() -> Unit) -> Unit,
    private val later: (Long, () -> Unit) -> Unit,
    private val clock: () -> Long,
) {
    companion object {
        const val SETTLE_MS = 700L
        const val KEEP_MS = 12_000L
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

    /** Every state: a new song or order asks again, once it has settled. Main thread. */
    fun follow(s: PlayerState) {
        val k = key(s) ?: return
        if (k == lastKey) return
        lastKey = k
        val my = ++seq
        later(SETTLE_MS) { if (my == seq) load() }
    }

    /** The queue is shown: ask again if the last answer is old (old: 12 s). */
    fun shown() { if (clock() - loadedAt > KEEP_MS) load() }

    fun load() {
        val s = store.value
        val t = s.track ?: return
        val my = seq
        loadedAt = clock()
        val ctx = s.context.uri
        io {
            val asked = runCatching { parse(ask()) }.getOrNull()
            val list = asked?.takeIf { it.isNotEmpty() }
                ?: ctx?.let { runCatching { fallback(it, t.id.local, t.title) }.getOrNull() } ?: asked ?: emptyList()
            val name = if (s.context.name.isEmpty() && ctx != null) runCatching { nameOf(ctx) }.getOrNull() else null
            store.update { st ->
                if (st.track?.id != t.id || my != seq) st
                else st.copy(upNext = list, context = if (name != null && st.context.uri == ctx) st.context.copy(name = name) else st.context)
            }
        }
    }
}
