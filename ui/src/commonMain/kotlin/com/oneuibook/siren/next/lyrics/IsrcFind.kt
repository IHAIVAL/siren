package com.oneuibook.siren.next.lyrics

import org.json.JSONObject
import java.io.File
import java.net.URLEncoder

/**
 * A song's ISRC for Apple Music's lyrics (2.0.0 b68 item 8, plan L1; user 12-07 23:58 KST "ㅇㅇ", with the new host
 * api.deezer.com): what the app already has at hand comes first ([AppleTtml]'s `isrcOf`); else Deezer's public search
 * (no key, no sign-in; only the title and the artist are sent). A hit is this recording when its artist matches and its
 * length is within [LENGTH_MS] of the track's: its title may be written otherwise (the lyrics server and Deezer keep
 * some Japanese songs under romanized titles, "hanauranai" for 花占い). The Spotify developer API is never asked.
 *
 * What was found is kept per song in [file] (files/, so the song keeps it); "Deezer answered, nothing fits" for
 * [NONE_TTL_MS]. A request that failed (no answer, an error answer) is not kept.
 */
class IsrcFind(private val http: LyricsHttp, private val file: File?, private val clock: () -> Long = System::currentTimeMillis) {

    /** Where an ISRC came from, for the self-test line (L6). */
    enum class From(val word: String) { KEPT("kept"), SAVED("saved"), DEEZER("deezer"), NONE("none") }

    /** [isrc] null: none; [why]: when none, what Deezer's answer came to ("no answer", "no artist + length match"). */
    data class Got(val isrc: String?, val from: From, val why: String = "")

    private class Saved(val isrc: String, val at: Long)

    private var map: LinkedHashMap<String, Saved>? = null

    private fun loaded(): LinkedHashMap<String, Saved> = map ?: LinkedHashMap<String, Saved>().also { m ->
        runCatching {
            if (file != null && file.isFile) JSONObject(file.readText()).let { o ->
                o.keys().forEach { k -> o.optJSONArray(k)?.let { a -> m[k] = Saved(a.optString(0), a.optLong(1)) } }
            }
        }
        map = m
    }

    @Synchronized private fun save(key: String, isrc: String) {
        val m = loaded()
        m.remove(key)
        m[key] = Saved(isrc, clock())
        while (m.size > MAX_SONGS) m.remove(m.keys.first())
        runCatching {
            val o = JSONObject()
            for ((k, v) in m) o.put(k, org.json.JSONArray().put(v.isrc).put(v.at))
            file?.parentFile?.mkdirs()
            val f = file ?: return@runCatching
            val tmp = File(f.path + ".tmp"); tmp.writeText(o.toString()); tmp.renameTo(f)
        }
    }

    /**
     * What is kept for the song [key]: its ISRC, [NONE] for Deezer's recent "nothing fits", null for nothing kept. Never
     * asks. (b84: the "" a search by title alone kept before is not taken: such a song is searched again.)
     */
    @Synchronized fun saved(key: String): String? {
        val s = loaded()[key] ?: return null
        if (s.isrc.isEmpty()) return null
        if (s.isrc == NONE && clock() - s.at > NONE_TTL_MS) return null
        return s.isrc
    }

    /** The song's ISRC: kept, else Deezer's search (this asks the network: a worker thread). */
    fun find(q: LyricsQuery): Got {
        val key = q.key
        if (key.isNotEmpty()) saved(key)?.let { return if (it == NONE) Got(null, From.NONE, "deezer: nothing fits (kept)") else Got(it, From.SAVED) }
        val a = q.primary
        val t = q.clean
        if (a.isEmpty() || t.isEmpty()) return Got(null, From.NONE, "no title or artist")
        fun ask(query: String): JSONObject? = runCatching { get("$API/search?limit=$LIMIT&q=" + enc(query)) }.getOrNull()
            ?.let { runCatching { JSONObject(it) }.getOrNull() }?.takeIf { !it.has("error") }
        val o = ask("$a $t") ?: return Got(null, From.NONE, "deezer: no answer")
        // (b84, user 12-12 "곡코드로 찾는다메", 세계의 비밀 / 융해싱크 / 주름맞추기: Spotify gives some Japanese songs Korean or
        // romanized titles, so the search by title finds nothing; then the artist's recordings of this length, whatever
        // the title: Deezer's own artist and length filter)
        val h = pick(o, q) ?: (if (q.durationMs > 0) ask(byLength(a, q.durationMs))?.let { byLengthPick(it, q) } else null) ?: run {
            if (key.isNotEmpty()) save(key, NONE)
            return Got(null, From.NONE, "deezer: no artist + length match")
        }
        val isrc = AppleTtml.isrc(h.isrc) ?: runCatching { get("$API/track/${h.id}") }.getOrNull()
            ?.let { runCatching { JSONObject(it) }.getOrNull() }?.takeIf { !it.has("error") }?.optString("isrc")?.let { AppleTtml.isrc(it) }
            ?: return Got(null, From.NONE, "deezer: hit without isrc")
        if (key.isNotEmpty()) save(key, isrc)
        return Got(isrc, From.DEEZER)
    }

    private fun get(url: String): String? {
        require(allowed(url)) { "host" }
        return http.get(url, emptyMap(), TIMEOUT_MS)
    }

    /** One search item. */
    data class Hit(val id: Long, val title: String, val artist: String, val durationMs: Long, val isrc: String?)

    companion object {
        const val HOST = "api.deezer.com"
        const val API = "https://$HOST"
        const val FILE = "lyrics_isrc.json"
        const val TIMEOUT_MS = 4000
        /** The length a hit may differ from the track's (L1: 2 s). */
        const val LENGTH_MS = 2000L
        const val NONE_TTL_MS = 3L * 24 * 3600 * 1000
        const val MAX_SONGS = 5000
        private const val LIMIT = 15

        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

        /** What is kept for "Deezer answered, nothing fits". */
        const val NONE = "-"

        /** Deezer's search for [artist]'s recordings within [LENGTH_MS] of [durationMs] (its `artist:` and `dur_min`/`dur_max` filters, seconds). */
        fun byLength(artist: String, durationMs: Long): String {
            val lo = maxOf(0L, (durationMs - LENGTH_MS) / 1000); val hi = (durationMs + LENGTH_MS + 999) / 1000
            return "artist:\"" + artist.replace("\"", "") + "\" dur_min:" + lo + " dur_max:" + hi
        }

        /** https, [HOST] exactly, no user part, the default port. */
        fun allowed(url: String?): Boolean {
            val u = runCatching { java.net.URI(url ?: return false) }.getOrNull() ?: return false
            return u.scheme.equals("https", true) && u.rawUserInfo == null && (u.port == -1 || u.port == 443) && u.host?.lowercase() == HOST
        }

        fun hits(o: JSONObject): List<Hit> {
            val a = o.optJSONArray("data") ?: return emptyList()
            return (0 until a.length()).mapNotNull { i ->
                val x = a.optJSONObject(i) ?: return@mapNotNull null
                val artists = listOfNotNull(x.optJSONObject("artist")?.optString("name")) +
                    (x.optJSONArray("contributors")?.let { c -> (0 until c.length()).mapNotNull { c.optJSONObject(it)?.optString("name") } } ?: emptyList())
                Hit(x.optLong("id"), x.optString("title"), artists.distinct().joinToString(", "), x.optLong("duration") * 1000, x.optString("isrc").ifEmpty { null })
            }
        }

        /**
         * From the artist-and-length search (b84): the one recording whose length is nearest the track's; none when two
         * are about as near (within a second of each other: which is this song can't be told without the title).
         */
        fun byLengthPick(o: JSONObject, q: LyricsQuery): Hit? {
            val c = hits(o).filter { h ->
                h.artist.split(", ").any { LyricsText.sameArtist(q.primary, it) } && !LyricsText.versionMismatch(q.title, h.title) &&
                    h.durationMs > 0 && kotlin.math.abs(h.durationMs - q.durationMs) <= LENGTH_MS
            }.sortedBy { kotlin.math.abs(it.durationMs - q.durationMs) }
            if (c.isEmpty()) return null
            if (c.size > 1 && c.drop(1).any { it.isrc != c[0].isrc || it.id != c[0].id } &&
                kotlin.math.abs(c[1].durationMs - q.durationMs) - kotlin.math.abs(c[0].durationMs - q.durationMs) < 1000) return null
            return c[0]
        }

        /**
         * The hit that is this recording: the artist matches and the length is within [LENGTH_MS] (a track of unknown
         * length: the title must match too); not a live / karaoke / cover version; a matching title first, then Deezer's
         * own order.
         */
        fun pick(o: JSONObject, q: LyricsQuery): Hit? {
            val titles = listOfNotNull(q.clean, q.alt)
            return hits(o).withIndex().filter { (_, h) ->
                val artistOk = h.artist.split(", ").any { LyricsText.sameArtist(q.primary, it) }
                val titleOk = titles.any { LyricsText.sameTitle(it, h.title) }
                val lengthOk = q.durationMs > 0 && h.durationMs > 0 && kotlin.math.abs(h.durationMs - q.durationMs) <= LENGTH_MS
                artistOk && !LyricsText.versionMismatch(q.title, h.title) && (lengthOk || (q.durationMs <= 0 && titleOk))
            }.minByOrNull { (i, h) -> (if (titles.any { LyricsText.sameTitle(it, h.title) }) 0 else 1000) + i }?.value
        }
    }
}
