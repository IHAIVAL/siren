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

    /** What is kept for the song [key]: its ISRC, "" for Deezer's recent "nothing fits", null for nothing kept. Never asks. */
    @Synchronized fun saved(key: String): String? {
        val s = loaded()[key] ?: return null
        if (s.isrc.isEmpty() && clock() - s.at > NONE_TTL_MS) return null
        return s.isrc
    }

    /** The song's ISRC: kept, else Deezer's search (this asks the network: a worker thread). */
    fun find(q: LyricsQuery): Got {
        val key = q.key
        if (key.isNotEmpty()) saved(key)?.let { return if (it.isEmpty()) Got(null, From.NONE, "deezer: nothing fits (kept)") else Got(it, From.SAVED) }
        val a = q.primary
        val t = q.clean
        if (a.isEmpty() || t.isEmpty()) return Got(null, From.NONE, "no title or artist")
        val body = runCatching { get("$API/search?limit=$LIMIT&q=" + enc("$a $t")) }.getOrNull()
        val o = body?.let { runCatching { JSONObject(it) }.getOrNull() }
        if (o == null || o.has("error")) return Got(null, From.NONE, "deezer: no answer")
        val h = pick(o, q) ?: run {
            if (key.isNotEmpty()) save(key, "")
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
