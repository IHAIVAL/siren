package com.oneuibook.siren.next.local

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.oneuibook.siren.next.core.ffi.GainTags
import com.oneuibook.siren.next.core.ffi.readGainTags
import com.oneuibook.siren.next.core.ffi.replayGain
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor

/**
 * ReplayGain for songs on the device (old ReplayGain.kt, F1 user 2026-12-01, ported as it is): the song's own tags,
 * read once, set its level.
 * - ID3v2 TXXX frames (MP3, also UTF-16), Vorbis comments (FLAC, Ogg), APEv2 items, MP4 `----` atoms (M4A), and
 *   Opus R128 gains (relative to -23 LUFS; ReplayGain's reference is 5 dB louder);
 * - track or album gain (the album's when the setting says so and the song has one), with the peak keeping it from
 *   clipping;
 * - a gain above 0 dB makes a quiet song louder too, as far as its peak lets it (12 dB at most; the core's mixer keeps the
 *   sum from clipping). Songs without tags play as they are.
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

    /** The ReplayGain values found in [bytes] (a part of an audio file). */
    fun parse(bytes: ByteArray): Tags = readGainTags(bytes).let { Tags(it.trackGain, it.trackPeak, it.albumGain, it.albumPeak) }

    /** The level a song with [t] plays at in [mode] (1: its own): its gain, held under its peak; 1 without tags. */
    fun factor(t: Tags?, mode: String): Float =
        if (t == null) 1f else replayGain(GainTags(t.trackGain, t.trackPeak, t.albumGain, t.albumPeak), mode == MODE_ALBUM)

    /** The volume for the on-device song [uri] now (1 when the setting is off or its tags aren't read yet). */
    fun factorFor(p: SharedPreferences, uri: String?): Float = if (!on(p)) 1f else factor(cached(uri), mode(p))
}
