package com.oneuibook.siren.next.local

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import kotlin.math.pow

/**
 * ReplayGain for songs on the device (old ReplayGain.kt, F1 user 2026-12-01, ported as it is): the song's own tags,
 * read once, set its level.
 * - ID3v2 TXXX frames (MP3, also UTF-16), Vorbis comments (FLAC, Ogg), APEv2 items, MP4 `----` atoms (M4A), and
 *   Opus R128 gains (relative to -23 LUFS; ReplayGain's reference is 5 dB louder);
 * - track or album gain (the album's when the setting says so and the song has one), with the peak keeping it from
 *   clipping;
 * - the player's volume can only go down (MediaPlayer's 1.0 is the file's level), so a gain above 0 dB plays at 0 dB.
 *   Songs without tags play as they are.
 *
 * Only the start (512 KB) and the end (256 KB) of the file are read, where tags live.
 */
object ReplayGain {
    const val PREF = "bp_replaygain"
    const val PREF_MODE = "bp_replaygain_mode"
    const val MODE_TRACK = "track"
    const val MODE_ALBUM = "album"

    private const val HEAD = 512 * 1024
    private const val TAIL = 256 * 1024

    class Tags(val trackGain: Float?, val trackPeak: Float?, val albumGain: Float?, val albumPeak: Float?) {
        fun isEmpty() = trackGain == null && albumGain == null
    }

    val NONE = Tags(null, null, null, null)

    private val cache = ConcurrentHashMap<String, Tags>()

    fun on(p: SharedPreferences): Boolean = p.getBoolean(PREF, false)
    fun mode(p: SharedPreferences): String = p.getString(PREF_MODE, MODE_TRACK) ?: MODE_TRACK

    /** Tags read before for this file (null: not read yet). */
    fun cached(uri: String?): Tags? = if (uri == null) null else cache[uri]

    /** Tests: tags for [uri] as if read. */
    internal fun putForTest(uri: String, t: Tags) { cache[uri] = t }
    internal fun clearForTest() = cache.clear()

    /** Reads the tags of [uri] on [io], then runs [done] through [main] (at once when they were read before). */
    fun load(c: Context, uri: String?, io: Executor, main: (() -> Unit) -> Unit, done: (() -> Unit)?) {
        if (uri == null || !uri.startsWith("content://")) return
        if (cache.containsKey(uri)) { done?.invoke(); return }
        val app = c.applicationContext
        io.execute {
            cache[uri] = try { read(app, Uri.parse(uri)) } catch (_: Throwable) { NONE }
            if (done != null) main(done)
        }
    }

    /**
     * A music server song's tags (docs/NETWORK_SOURCES_PLAN.md 5.1), kept under [key] (its "net:" uri): [part] reads
     * (from, length) of its [size] bytes; the same head and tail as a file's.
     */
    fun loadNet(key: String, size: Long, part: (Long, Int) -> ByteArray?, io: Executor, main: (() -> Unit) -> Unit, done: (() -> Unit)?) {
        if (cache.containsKey(key)) { done?.invoke(); return }
        io.execute {
            cache[key] = try { readParts(size, part) } catch (_: Throwable) { NONE }
            if (done != null) main(done)
        }
    }

    /** The tags of a file of [size] bytes read by [part] (from, length): its head, else its tail. */
    fun readParts(size: Long, part: (Long, Int) -> ByteArray?): Tags {
        val head = part(0, minOf(HEAD.toLong(), size).toInt()) ?: return NONE
        val t = parse(head)
        if (!t.isEmpty() || size <= HEAD) return t
        return part(size - TAIL, TAIL)?.let(::parse) ?: t
    }

    private fun read(c: Context, u: Uri): Tags {
        val head = c.contentResolver.openInputStream(u)?.use { readUpTo(it, HEAD) } ?: return NONE
        val t = parse(head)
        if (!t.isEmpty()) return t
        // APEv2 and some ID3 writers put the tags at the end
        val size = try { c.contentResolver.openAssetFileDescriptor(u, "r")?.use { it.length } ?: -1L } catch (_: Exception) { -1L }
        if (size <= HEAD) return t
        val tail = c.contentResolver.openInputStream(u)?.use {
            var skip = size - TAIL
            while (skip > 0) { val n = it.skip(skip); if (n <= 0) break; skip -= n }
            readUpTo(it, TAIL)
        } ?: return t
        return parse(tail)
    }

    private fun readUpTo(i: java.io.InputStream, max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream(minOf(max, 64 * 1024))
        val buf = ByteArray(16 * 1024)
        while (out.size() < max) {
            val n = i.read(buf, 0, minOf(buf.size, max - out.size()))
            if (n <= 0) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    /** The ReplayGain values found in [bytes] (a part of an audio file). Pure, for tests. */
    fun parse(bytes: ByteArray): Tags {
        val raw = String(bytes, Charsets.ISO_8859_1).uppercase(Locale.ROOT)
        // UTF-16 text (ID3v2 TXXX with encoding 1 or 2) reads as ASCII once the zero bytes are gone
        val packed = raw.replace("\u0000", "")
        fun find(key: String): Float? = value(raw, key) ?: value(packed, key)
        var tg = find("REPLAYGAIN_TRACK_GAIN")
        var ag = find("REPLAYGAIN_ALBUM_GAIN")
        // Opus: R128 gains in 1/256 dB relative to -23 LUFS (ReplayGain's -18 LUFS is 5 dB louder)
        if (tg == null) find("R128_TRACK_GAIN")?.let { tg = it / 256f + 5f }
        if (ag == null) find("R128_ALBUM_GAIN")?.let { ag = it / 256f + 5f }
        val tp = find("REPLAYGAIN_TRACK_PEAK")
        val ap = find("REPLAYGAIN_ALBUM_PEAK")
        return Tags(tg?.takeIf { it in -60f..30f }, tp?.takeIf { it > 0f && it < 10f },
            ag?.takeIf { it in -60f..30f }, ap?.takeIf { it > 0f && it < 10f })
    }

    private val NUM = Regex("^[^0-9+\\-.]{0,12}?([+\\-]?\\d+(?:[.,]\\d+)?)")

    /** The number written after [key] (its value in any of the tag formats), or null. */
    private fun value(s: String, key: String): Float? {
        var from = 0
        while (true) {
            val i = s.indexOf(key, from)
            if (i < 0) return null
            from = i + key.length
            var w = s.substring(from, minOf(s.length, from + 48))
            // MP4: the value sits in the "data" atom after the name: past its type and locale words
            val d = w.indexOf("DATA")
            if (d in 0..16) w = w.substring(d + 4)
            val m = NUM.find(w) ?: continue
            return m.groupValues[1].replace(',', '.').toFloatOrNull() ?: continue
        }
    }

    /** The volume (0..1) a song with [t] plays at in [mode]: its gain, held under its peak; 1 without tags. */
    fun factor(t: Tags?, mode: String): Float {
        if (t == null || t.isEmpty()) return 1f
        val album = mode == MODE_ALBUM && t.albumGain != null
        val gain = (if (album) t.albumGain else t.trackGain ?: t.albumGain) ?: return 1f
        val peak = if (album) t.albumPeak ?: t.trackPeak else t.trackPeak ?: t.albumPeak
        var k = 10f.pow(gain / 20f)
        if (peak != null && peak > 0f) k = minOf(k, 1f / peak)
        return k.coerceIn(0f, 1f)
    }

    /** The volume for the on-device song [uri] now (1 when the setting is off or its tags aren't read yet). */
    fun factorFor(p: SharedPreferences, uri: String?): Float = if (!on(p)) 1f else factor(cached(uri), mode(p))
}
