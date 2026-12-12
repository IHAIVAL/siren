package com.oneuibook.siren.next.ytm

import android.content.SharedPreferences
import com.oneuibook.siren.next.playlist.UnifiedPlaylists

/**
 * 폴백 모드 (2.8.0, user 12-12 "스포티파이면 폴백모드 안내 후 유튜브 로그인", meaning confirmed: when Spotify can't play —
 * a free account, the request limit, no device — the same song plays from YouTube Music). The switch is in the Spotify
 * card of Settings > 계정 and on the first-run guide; on by default.
 *
 * Spotify plays are asked with uris only, so the songs' names come from the lists they were shown in ([saw], called by
 * every Spotify song row as it is made). Each wanted song is searched on YouTube Music by title and artist and the
 * closest song row is taken ([pick]); it then plays as any YouTube Music song does (YtmStream, signed out).
 */
object YtmFallback {
    const val PREF = "ytm_fallback"

    /** How many songs from the tapped one on are looked up before playing (searched together; the rest are dropped). */
    const val AHEAD = 8

    fun on(prefs: SharedPreferences): Boolean = prefs.getBoolean(PREF, true)
    fun set(prefs: SharedPreferences, on: Boolean) = prefs.edit().putBoolean(PREF, on).apply()

    /** A Spotify account that can't play through Siren: the Web API's player needs Premium. Unknown: not said. */
    fun cantPlay(product: String?): Boolean = !product.isNullOrEmpty() && product != "premium"

    /** A Spotify play problem that the fallback answers: not a moment's wait, not another device that is gone. */
    fun answers(code: Int, starting: Int, remote: IntArray): Boolean = code != starting && code !in remote

    data class Want(val uri: String, val title: String, val artist: String, val durationMs: Long)

    private const val KEEP = 4000
    private val names = object : LinkedHashMap<String, Want>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Want>?): Boolean = size > KEEP
    }

    /** A Spotify song row was made: its name is kept for a later fallback. */
    fun saw(uri: String, title: String, artist: String, durationMs: Long) {
        if (!uri.startsWith("spotify:track:") || title.isBlank()) return
        synchronized(names) { names[uri] = Want(uri, title, artist, durationMs) }
    }

    fun wanted(uri: String): Want? = synchronized(names) { names[uri] }

    /** The songs to look up: from [index] on, at most [AHEAD], those whose names were seen. */
    fun wants(uris: List<String>, index: Int): List<Want> =
        uris.drop(index.coerceIn(0, uris.size)).take(AHEAD).mapNotNull { wanted(it) }

    /** What to search YouTube Music for: the title and the first artist. */
    fun query(w: Want): String = (w.title + " " + w.artist.split(Regex("\\s*(,|&|·| feat\\.? )\\s*"))[0]).trim()

    /**
     * The song row of [found] that is [w]: the same title and first artist (lengths within 15 s when both known), else
     * the first song of about the same length, else the first song. Videos only when no song row is there.
     */
    fun pick(w: Want, found: List<YtmItem>): YtmItem? {
        val playable = found.filter { it.playable }
        val songs = playable.filter { it.kind == YtmKind.SONG }.ifEmpty { playable }
        fun near(y: YtmItem) = w.durationMs <= 0 || y.durationMs <= 0 || kotlin.math.abs(w.durationMs - y.durationMs) <= YtmMatch.LENGTH_SLACK_MS
        return songs.firstOrNull { near(it) && UnifiedPlaylists.sameSong(w.title, w.artist, it.title, it.artist.ifEmpty { it.subtitle }) }
            ?: songs.firstOrNull { near(it) && w.durationMs > 0 && it.durationMs > 0 }
            ?: songs.firstOrNull()
    }

    /** [wants] found on YouTube Music, in order (blocking: a worker thread). [search]: one search's rows. */
    fun resolve(wants: List<Want>, search: (String) -> List<YtmItem>): List<YtmItem> {
        if (wants.isEmpty()) return emptyList()
        val out = arrayOfNulls<YtmItem>(wants.size)
        val threads = wants.mapIndexed { i, w ->
            Thread { out[i] = runCatching { pick(w, search(query(w))) }.getOrNull() }.also { it.start() }
        }
        threads.forEach { it.join(20_000) }
        return out.filterNotNull().distinctBy { it.id }
    }
}
