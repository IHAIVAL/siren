package com.oneuibook.siren.next.playback

import com.oneuibook.siren.next.lyrics.LyricsHttp
import com.oneuibook.siren.next.lyrics.LyricsText
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor

/**
 * A song's tempo (old TrackBpm.kt, user 2026-12-02 "가운데 비트레이트 정보에 bpm 추가"), for the quality line.
 *
 * Songs on the device: the file's own tag (ID3v2 `TBPM`, Vorbis `BPM=`, MP4 `tmpo`). Others: Deezer's public catalogue
 * (no key, no account), by the song's ISRC when Spotify gave one, else by artist and title with the length within 3 s.
 * Deezer has no tempo for many songs (it answers 0): those have none here. Nothing about the listener is sent, only
 * the song's ISRC or name. Known tempos and misses are kept (misses 7 days) in `cache/bpm_v2.json`.
 *
 * The ISRC comes only from a Spotify `/tracks/{id}` answer already kept (the song info panel's): this asks Spotify
 * nothing (Next's API-call diet, 0.0.8 feedback A8), where 0.20.0 asked when none was kept.
 */
class TrackBpm(
    private val http: LyricsHttp,
    private val io: Executor,
    private val file: File?,
    /** The file of an on-device song (content:// uri), null when unknown. */
    private val uriOf: (Track) -> String? = { null },
    /** The start (up to 512 KB) of an on-device file. */
    private val readHead: (String) -> ByteArray? = { null },
    /** A Spotify song's ISRC from an answer already kept, or null. */
    private val isrcOf: (String) -> String? = { null },
    private val now: () -> Long = System::currentTimeMillis,
) {
    private class Known(val bpm: Float, val at: Long)

    private val known = ConcurrentHashMap<String, Known>()
    private val asking = ConcurrentHashMap.newKeySet<String>()
    @Volatile private var loaded = false
    private val fileLock = Any()

    /** The tempo of [t] when known, else 0 (not asked yet, or no tempo). Any thread. */
    fun cached(t: Track?): Float {
        if (t == null) return 0f
        load()
        val k = known[t.id.value] ?: return 0f
        return if (k.bpm > 0f) k.bpm else 0f
    }

    /**
     * Finds [t]'s tempo on the io thread (once; a miss is asked again after 7 days) and then hands it to [done] (on that
     * thread) when one was found. At once when it is known already.
     */
    fun request(t: Track?, done: (Float) -> Unit) {
        val id = t?.id?.value ?: return
        load()
        val k = known[id]
        if (k != null && k.bpm > 0f) { done(k.bpm); return }
        if (k != null && now() - k.at < MISS_TTL_MS) return
        if (!asking.add(id)) return
        io.execute {
            try {
                val bpm = try {
                    if (t.id.source == Source.LOCAL) uriOf(t)?.let { u -> readHead(u)?.let(::parseTag) } ?: 0f
                    else fromDeezer(if (t.id.source == Source.SPOTIFY) isrcOf(t.id.local) else null, t.artist, t.title, t.durationMs)
                } catch (_: Throwable) { 0f }
                put(id, bpm)
                if (bpm > 0f) done(bpm)
            } finally { asking.remove(id) }
        }
    }

    /**
     * The tempo of another recording of a song (the one a lyric version was timed to; P4's borrowed lyrics): Deezer's
     * song by [artist] and [title] closest to [durationMs] (within 3 s). 0 when none. Worker thread; kept like the
     * others (old TrackBpm.forVersion).
     */
    fun forVersion(artist: String?, title: String?, durationMs: Long): Float {
        if (artist.isNullOrBlank() || title.isNullOrBlank() || durationMs <= 0) return 0f
        val key = "v:" + LyricsText.norm(artist) + "|" + LyricsText.norm(title) + "|" + durationMs / 1000
        load()
        known[key]?.let { if (it.bpm > 0f || now() - it.at < MISS_TTL_MS) return maxOf(0f, it.bpm) }
        val bpm = try { fromDeezer(null, artist, title, durationMs) } catch (_: Throwable) { 0f }
        put(key, bpm)
        return bpm
    }

    // ---- Deezer

    private fun get(url: String): String? {
        require(isAllowedUrl(url)) { "host" }
        return runCatching { http.get(url, emptyMap(), 6000) }.getOrNull()
    }

    private fun fromDeezer(isrc: String?, artist: String?, title: String?, durationMs: Long): Float {
        if (!isrc.isNullOrBlank() && Regex("[A-Za-z0-9]{12}").matches(isrc)) {
            get("$API/track/isrc:" + isrc.uppercase())?.let { body ->
                val o = runCatching { JSONObject(body) }.getOrNull()
                if (o != null && !o.has("error")) return maxOf(0f, o.optDouble("bpm", 0.0).toFloat())
            }
        }
        val a = LyricsText.primaryArtist(artist ?: "")
        val n = LyricsText.cleanTitle(title ?: "")
        if (a.isEmpty() || n.isEmpty()) return 0f
        val body = get("$API/search?limit=15&q=" + enc("artist:\"$a\" track:\"$n\"")) ?: return 0f
        // (the field search wants Deezer's exact spelling; a plain search finds romanised or differently written titles)
        val id = pick(JSONObject(body), a, durationMs)
            ?: get("$API/search?limit=25&q=" + enc("$a $n"))?.let { pick(JSONObject(it), a, durationMs) }
            ?: return 0f
        val tb = get("$API/track/$id") ?: return 0f
        return maxOf(0f, JSONObject(tb).optDouble("bpm", 0.0).toFloat())
    }

    // ---- kept on disk

    private fun load() {
        if (loaded) return
        synchronized(fileLock) {
            if (loaded) return
            loaded = true
            val f = file ?: return
            if (!f.isFile) return
            runCatching {
                val o = JSONObject(f.readText())
                for (k in o.keys()) { val a = o.getJSONArray(k); known[k] = Known(a.getDouble(0).toFloat(), a.getLong(1)) }
            }
        }
    }

    private fun put(key: String, bpm: Float) {
        known[key] = Known(bpm, now())
        synchronized(fileLock) {
            val f = file ?: return
            val o = JSONObject()
            for ((k, v) in known) o.put(k, org.json.JSONArray().put(v.bpm.toDouble()).put(v.at))
            runCatching { f.parentFile?.mkdirs(); val tmp = File(f.path + ".tmp"); tmp.writeText(o.toString()); tmp.renameTo(f) }
        }
    }

    companion object {
        const val API = "https://api.deezer.com"
        const val MISS_TTL_MS = 7L * 24 * 3600 * 1000
        const val FILE = "bpm_v2.json"
        const val HEAD = 512 * 1024

        /** The one host this asks (https only). */
        fun isAllowedUrl(u: String): Boolean = u.startsWith("$API/")

        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

        /** "128 BPM" (rounded) for [bpm] > 0, else null. */
        fun label(bpm: Float): String? = if (bpm > 0f) Math.round(bpm).toString() + " BPM" else null

        /** Of a Deezer search answer, the song by [artist] whose length is closest to [durationMs] (within 3 s). */
        fun pick(o: JSONObject, artist: String, durationMs: Long): Long? {
            val data = o.optJSONArray("data") ?: return null
            var best: Long? = null
            var bestOff = Long.MAX_VALUE
            for (i in 0 until data.length()) {
                val d = data.optJSONObject(i) ?: continue
                val name = d.optJSONObject("artist")?.optString("name") ?: ""
                if (!LyricsText.sameArtist(artist, name)) continue
                val len = d.optLong("duration", 0) * 1000
                val off = Math.abs(len - durationMs)
                if (len <= 0 || durationMs <= 0 || off > 3000) continue
                if (off < bestOff) { bestOff = off; best = d.optLong("id", 0).takeIf { it > 0 } }
            }
            return best
        }

        /** The tempo written in a file's tags ([bytes]: its start), or 0. Pure, for tests. */
        fun parseTag(bytes: ByteArray): Float {
            val s = String(bytes, Charsets.ISO_8859_1)
            // ID3v2: "TBPM", size (4), flags (2), text encoding (1), the number (Latin-1 or UTF-16)
            var i = s.indexOf("TBPM")
            while (i >= 0 && i + 11 <= s.length) {
                val size = ((bytes[i + 4].toInt() and 0xff) shl 24) or ((bytes[i + 5].toInt() and 0xff) shl 16) or
                    ((bytes[i + 6].toInt() and 0xff) shl 8) or (bytes[i + 7].toInt() and 0xff)
                if (size in 2..64 && i + 10 + size <= s.length) {
                    number(s.substring(i + 11, i + 10 + size).replace("\u0000", ""))?.let { return it }
                }
                i = s.indexOf("TBPM", i + 4)
            }
            // Vorbis comment (FLAC, Ogg): BPM=128 or TEMPO=128
            Regex("(?i)(?<![A-Za-z_])(?:BPM|TEMPO)=([0-9]{2,3}(?:[.,][0-9]+)?)").find(s)?.let { m ->
                number(m.groupValues[1])?.let { return it }
            }
            // MP4: "tmpo" atom, its "data" atom: type (4), locale (4), a 16-bit number
            i = s.indexOf("tmpo")
            while (i >= 0 && i + 22 <= s.length) {
                if (s.regionMatches(i + 8, "data", 0, 4)) {
                    val v = ((bytes[i + 20].toInt() and 0xff) shl 8) or (bytes[i + 21].toInt() and 0xff)
                    if (v in 30..300) return v.toFloat()
                }
                i = s.indexOf("tmpo", i + 4)
            }
            return 0f
        }

        private fun number(x: String): Float? =
            x.filter { it in "0123456789.," }.replace(',', '.').toFloatOrNull()?.takeIf { it in 30f..300f }

        /** The start of a file (up to [HEAD]) through [open]. */
        fun head(open: () -> java.io.InputStream?): ByteArray? = runCatching {
            open()?.use { s ->
                val out = java.io.ByteArrayOutputStream(64 * 1024)
                val buf = ByteArray(16 * 1024)
                while (out.size() < HEAD) { val n = s.read(buf, 0, minOf(buf.size, HEAD - out.size())); if (n <= 0) break; out.write(buf, 0, n) }
                out.toByteArray()
            }
        }.getOrNull()
    }
}
