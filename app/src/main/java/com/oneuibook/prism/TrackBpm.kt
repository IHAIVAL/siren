package com.oneuibook.prism

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * A song's tempo (user 2026-12-02, "가운데 비트레이트 정보에 bpm 추가", "BPM 비교해서 간격 조정하기").
 *
 * Songs on the device: the file's own tag (ID3v2 `TBPM`, Vorbis `BPM=`, MP4 `tmpo`). Others: Deezer's public catalogue
 * (no key, no account), by the song's ISRC when Spotify gave one, else by artist and title with the length within 3 s.
 * Deezer has no tempo for many songs (it answers 0): those have none here. Nothing about the listener is sent, only
 * the song's ISRC or name. Known tempos and misses are kept (misses 7 days) in `cache/bpm_v1.json`.
 *
 * The playing song's tempo is for the player's quality line ([cached], [request]); a lyric version's ([forVersion]) is
 * compared with it to space borrowed lyrics ([LyricsBorrow]).
 */
object TrackBpm {
    private const val API = "https://api.deezer.com"
    private const val MISS_TTL_MS = 7L * 24 * 3600 * 1000
    private const val FILE = "bpm_v2.json"   // (v2, 12-03: v1's misses came from a search that missed most songs)
    private const val HEAD = 512 * 1024

    /** Tests: no network. */
    @JvmField @Volatile var off: Boolean = "robolectric" == android.os.Build.FINGERPRINT
    @JvmField @Volatile var dirForTest: File? = null

    /** key → tempo (> 0) or a miss (≤ 0) with when it was asked. */
    private class Known(val bpm: Float, val at: Long)

    private val known = ConcurrentHashMap<String, Known>()
    private val asking = ConcurrentHashMap.newKeySet<String>()
    @Volatile private var loaded = false
    private val fileLock = Any()

    /** The tempo of [trackId] when known, else 0 (not asked yet, or no tempo). Any thread. */
    @JvmStatic
    fun cached(trackId: String?): Float {
        if (trackId == null) return 0f
        load(null)
        val k = known[trackId] ?: return 0f
        return if (k.bpm > 0f) k.bpm else 0f
    }

    /** "128 BPM" (rounded) for [bpm] > 0, else null. */
    @JvmStatic
    fun label(bpm: Float): String? = if (bpm > 0f) Math.round(bpm).toString() + " BPM" else null

    /**
     * Finds [t]'s tempo off the main thread (once; a miss is asked again after 7 days) and then runs [done] on the main
     * thread when one was found. At once (nothing run) when it is known already.
     */
    @JvmStatic
    fun request(c: Context?, t: Player.Track?, done: Runnable?) {
        val id = t?.id ?: return
        load(c)
        val k = known[id]
        if (k != null && (k.bpm > 0f || System.currentTimeMillis() - k.at < MISS_TTL_MS)) return
        if (!asking.add(id)) return
        val app = (c ?: Img.appContext)?.applicationContext
        val name = t.name; val artist = t.artist; val dur = t.duration; val isrc = t.isrc; val uri = t.uri
        Spotify.IO.execute {
            try {
                val bpm = try {
                    if (uri != null && uri.startsWith("content://")) (app?.let { fromFile(it, Uri.parse(uri)) } ?: 0f)
                    else if (off) 0f
                    else fromDeezer(isrc ?: spotifyIsrc(id), artist, name, dur)
                } catch (_: Throwable) { 0f }
                put(app, id, bpm)
                if (bpm > 0f && done != null) Spotify.MAIN.post(done)
            } finally { asking.remove(id) }
        }
    }

    /**
     * The tempo of another recording of a song (the one a lyric version was timed to): Deezer's song by [artist] and
     * [title] closest to [durationMs] (within 3 s). 0 when none. Worker thread; kept like the others.
     */
    @JvmStatic
    fun forVersion(artist: String?, title: String?, durationMs: Long): Float {
        if (off || artist.isNullOrBlank() || title.isNullOrBlank() || durationMs <= 0) return 0f
        val key = "v:" + Lyrics.norm(artist) + "|" + Lyrics.norm(title) + "|" + durationMs / 1000
        load(null)
        known[key]?.let { if (it.bpm > 0f || System.currentTimeMillis() - it.at < MISS_TTL_MS) return Math.max(0f, it.bpm) }
        val bpm = try { fromDeezer(null, artist, title, durationMs) } catch (_: Throwable) { 0f }
        put(null, key, bpm)
        return bpm
    }

    // ------------------------------------------------------------------------------------------- Deezer

    /**
     * User 2026-12-03 ("BPM 표시 안먹"): the song playing through the web player or Connect carries no ISRC, and Deezer's
     * search by name misses most Korean and Japanese titles, so nearly every song had none. Spotify's own track answer
     * (cached, the one the song info panel asks for too) has it.
     */
    private fun spotifyIsrc(id: String): String? {
        if (!Regex("[A-Za-z0-9]{22}").matches(id) || !Spotify.loggedIn() || Spotify.isRateLimited()) return null
        return try {
            Spotify.callCached("/tracks/$id")?.optJSONObject("external_ids")?.optString("isrc", "")?.trim()?.takeIf { it.isNotEmpty() }
        } catch (_: Throwable) { null }
    }

    private fun fromDeezer(isrc: String?, artist: String?, title: String?, durationMs: Long): Float {
        if (!isrc.isNullOrBlank() && Regex("[A-Za-z0-9]{12}").matches(isrc)) {
            LyricsNet.get("$API/track/isrc:" + isrc.uppercase(), 6000)?.let { body ->
                val o = try { JSONObject(body) } catch (_: Exception) { null }
                if (o != null && !o.has("error")) return Math.max(0f, o.optDouble("bpm", 0.0).toFloat())
            }
        }
        val a = Lyrics.primaryArtist(artist ?: "")
        val n = Lyrics.cleanTitle(title ?: "")
        if (a.isEmpty() || n.isEmpty()) return 0f
        val body = LyricsNet.get("$API/search?limit=15&q=" + Spotify.enc("artist:\"$a\" track:\"$n\""), 6000) ?: return 0f
        // (the field search wants Deezer's exact spelling; a plain search finds romanised or differently written titles)
        val id = pick(JSONObject(body), a, durationMs)
            ?: LyricsNet.get("$API/search?limit=25&q=" + Spotify.enc("$a $n"), 6000)?.let { pick(JSONObject(it), a, durationMs) }
            ?: return 0f
        val tb = LyricsNet.get("$API/track/$id", 6000) ?: return 0f
        return Math.max(0f, JSONObject(tb).optDouble("bpm", 0.0).toFloat())
    }

    /** Of a Deezer search answer, the song by [artist] whose length is closest to [durationMs] (within 3 s). */
    @JvmStatic
    fun pick(o: JSONObject, artist: String, durationMs: Long): Long? {
        val data = o.optJSONArray("data") ?: return null
        var best: Long? = null; var bestOff = Long.MAX_VALUE
        for (i in 0 until data.length()) {
            val d = data.optJSONObject(i) ?: continue
            val name = d.optJSONObject("artist")?.optString("name") ?: ""
            if (!Lyrics.sameArtist(artist, name)) continue
            val len = d.optLong("duration", 0) * 1000
            val off = Math.abs(len - durationMs)
            if (len <= 0 || durationMs <= 0 || off > 3000) continue
            if (off < bestOff) { bestOff = off; best = d.optLong("id", 0).takeIf { it > 0 } }
        }
        return best
    }

    // ------------------------------------------------------------------------------------------- files on the device

    private fun fromFile(c: Context, u: Uri): Float {
        val head = c.contentResolver.openInputStream(u)?.use { s ->
            val out = java.io.ByteArrayOutputStream(64 * 1024)
            val buf = ByteArray(16 * 1024)
            while (out.size() < HEAD) { val n = s.read(buf, 0, minOf(buf.size, HEAD - out.size())); if (n <= 0) break; out.write(buf, 0, n) }
            out.toByteArray()
        } ?: return 0f
        return parseTag(head)
    }

    /** The tempo written in a file's tags ([bytes]: its start), or 0. Pure, for tests. */
    @JvmStatic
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

    // ------------------------------------------------------------------------------------------- kept on disk

    private fun file(c: Context?): File? {
        dirForTest?.let { return File(it, FILE) }
        val ctx = c ?: Img.appContext ?: return null
        return File(ctx.cacheDir, FILE)
    }

    private fun load(c: Context?) {
        if (loaded) return
        synchronized(fileLock) {
            if (loaded) return
            val f = file(c) ?: return
            loaded = true
            if (!f.isFile) return
            try {
                val o = JSONObject(f.readText())
                for (k in o.keys()) { val a = o.getJSONArray(k); known[k] = Known(a.getDouble(0).toFloat(), a.getLong(1)) }
            } catch (_: Exception) {}
        }
    }

    private fun put(c: Context?, key: String, bpm: Float) {
        known[key] = Known(bpm, System.currentTimeMillis())
        synchronized(fileLock) {
            val f = file(c) ?: return
            val o = JSONObject()
            for ((k, v) in known) o.put(k, org.json.JSONArray().put(v.bpm.toDouble()).put(v.at))
            try { f.parentFile?.mkdirs(); f.writeText(o.toString()) } catch (_: Exception) {}
        }
    }

    /** Tests: forgets everything. */
    @JvmStatic
    fun clearForTest() { known.clear(); asking.clear(); loaded = false }
}
