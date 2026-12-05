package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.spotify.SpotifyBrowse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor

/**
 * Which songs are liked, for the ✓ in every song list (user 12-03) and the plateau's heart: learned from the liked-songs
 * list itself and asked for the songs shown (batched, each song once per process), changed by [set].
 */
class LikedSongs(private val spotify: SpotifyBrowse, private val io: Executor) {
    private val _ids = MutableStateFlow<Set<String>>(emptySet())
    /** Spotify track ids known to be liked. */
    val ids: StateFlow<Set<String>> = _ids
    private val asked = ConcurrentHashMap.newKeySet<String>()

    fun isLiked(id: String) = id in _ids.value

    /** Signed out: nothing is known any more. */
    fun forget() { _ids.value = emptySet(); asked.clear() }

    /** Songs read from the liked list are liked. */
    fun learn(likedIds: Collection<String>) { if (likedIds.isNotEmpty()) _ids.value = _ids.value + likedIds }

    /** Asks about the songs not asked yet, 40 at a time (the 2026 /me/library/contains, else the older /me/tracks/contains). */
    fun check(trackIds: List<String>) {
        val todo = trackIds.filter { asked.add(it) }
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
                _ids.value = _ids.value - no + yes
            }
        }
    }

    /** Like or unlike: shown at once, sent after; put back if Spotify refuses. */
    fun set(trackId: String, like: Boolean, done: (Boolean) -> Unit = {}) {
        val was = isLiked(trackId)
        _ids.value = if (like) _ids.value + trackId else _ids.value - trackId
        io.execute {
            val uri = SpotifyBrowse.enc("spotify:track:$trackId")
            val ok = runCatching { spotify.change(if (like) "PUT" else "DELETE", "/me/library?uris=$uri") }
                .recoverCatching { spotify.change(if (like) "PUT" else "DELETE", "/me/tracks?ids=$trackId") }.isSuccess
            if (!ok) _ids.value = if (was) _ids.value + trackId else _ids.value - trackId
            done(ok)
        }
    }
}
