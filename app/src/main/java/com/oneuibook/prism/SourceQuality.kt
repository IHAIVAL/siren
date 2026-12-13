package com.oneuibook.prism

import android.content.Context
import android.media.AudioFormat
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * User 2026-12-02 ("음질 말인데 파일 음질 보여줘. 코덱이랑"): the quality of what is played, not of the output link
 * (Android does not tell an ordinary app the Bluetooth codec). An on-device file is read for its codec, bits, rate and
 * bitrate; the in-app players play what their services document for the web (Spotify's web player AAC 256 kbps with
 * Premium, 128 kbps without; Apple Music on the web AAC 256 kbps); a song on another Spotify device plays at that
 * device's own setting, which no API gives: unknown, the badge then falls back to the output.
 */
object SourceQuality {
    class Q(
        @JvmField val codec: String,
        @JvmField val kbps: Int,
        @JvmField val bits: Int,
        @JvmField val khz: Float,
        /** What it is based on: "file", "web" (documented web quality), or "" (unknown). */
        @JvmField val basis: String,
    )

    private val cache = ConcurrentHashMap<String, Q>()
    private val pending = ConcurrentHashMap.newKeySet<String>()
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "source-quality").apply { isDaemon = true } }

    /** Test hook: a fixed answer for every song. */
    @JvmStatic var testQ: Q? = null

    /** The song's quality, or null while it is being read or when it cannot be known. */
    @JvmStatic
    fun of(c: Context?, t: Player.Track?): Q? {
        testQ?.let { return it }
        if (c == null || t == null) return null
        if (LocalMusic.isLocal(t)) {
            val key = t.uri ?: return null
            cache[key]?.let { return if (it.codec.isEmpty()) null else it }
            if (pending.add(key)) {
                val app = c.applicationContext
                io.execute {
                    val q = try { readFile(app, Uri.parse(key)) } catch (_: Throwable) { null }
                    cache[key] = q ?: Q("", 0, 0, 0f, "")
                    pending.remove(key)
                }
            }
            return null
        }
        // (user 2026-12-02, "공간 여유 있으니 해상도도": both web players stream AAC at 44.1 kHz, as documented)
        if (AppleMusic.isApple(t)) return Q("AAC", 256, 0, 44.1f, "web")
        if (SpotifyWeb.active()) return Q("AAC", if (Spotify.isPremium()) 256 else 128, 0, 44.1f, "web")
        return null
    }

    private fun readFile(c: Context, u: Uri): Q? {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(c, u, null)
            var f: MediaFormat? = null
            for (i in 0 until ex.trackCount) {
                val m = ex.getTrackFormat(i)
                if (m.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { f = m; break }
            }
            f ?: return null
            val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
            val khz = if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) f.getInteger(MediaFormat.KEY_SAMPLE_RATE) / 1000f else 0f
            var bits = 0
            if (f.containsKey("bits-per-sample")) bits = f.getInteger("bits-per-sample")
            else if (f.containsKey(MediaFormat.KEY_PCM_ENCODING)) bits = when (f.getInteger(MediaFormat.KEY_PCM_ENCODING)) {
                AudioFormat.ENCODING_PCM_8BIT -> 8
                AudioFormat.ENCODING_PCM_16BIT -> 16
                AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
                AudioFormat.ENCODING_PCM_32BIT, AudioFormat.ENCODING_PCM_FLOAT -> 32
                else -> 0
            }
            var kbps = if (f.containsKey(MediaFormat.KEY_BIT_RATE)) f.getInteger(MediaFormat.KEY_BIT_RATE) / 1000 else 0
            if (kbps <= 0) {
                val us = if (f.containsKey(MediaFormat.KEY_DURATION)) f.getLong(MediaFormat.KEY_DURATION) else 0L
                val size = sizeOf(c, u)
                if (us > 0 && size > 0) kbps = (size * 8L * 1000L / us).toInt()
            }
            return Q(codecName(mime), kbps, bits, khz, "file")
        } finally {
            ex.release()
        }
    }

    private fun sizeOf(c: Context, u: Uri): Long = try {
        c.contentResolver.query(u, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) else 0L } ?: 0L
    } catch (_: Throwable) { 0L }

    @JvmStatic
    fun codecName(mime: String): String = when (mime.lowercase()) {
        "audio/flac" -> "FLAC"
        "audio/mpeg" -> "MP3"
        "audio/mp4a-latm", "audio/aac" -> "AAC"
        "audio/alac" -> "ALAC"
        "audio/opus" -> "Opus"
        "audio/vorbis" -> "Vorbis"
        "audio/raw", "audio/wav", "audio/x-wav" -> "PCM"
        "audio/ac3" -> "AC-3"
        "audio/eac3" -> "E-AC-3"
        "audio/x-ape", "audio/ape" -> "APE"
        else -> mime.substringAfter('/').uppercase()
    }

    /** Lossless codecs show bits / rate; lossy ones their bitrate. */
    @JvmStatic
    fun lossless(codec: String): Boolean = codec in setOf("FLAC", "ALAC", "PCM", "APE")

    /** The badge's text, longest first (as NowPlaying.badgeSteps): codec and both figures, codec and one, codec. */
    @JvmStatic
    fun steps(q: Q): Array<String> {
        val rate = when {
            q.bits > 0 && q.khz > 0f -> "${q.bits}bit/${khzText(q.khz)}"
            q.khz > 0f -> khzText(q.khz)
            else -> ""
        }
        val kb = if (q.kbps > 0) "${q.kbps}kbps" else ""
        val first = if (lossless(q.codec)) rate.ifEmpty { kb } else kb.ifEmpty { rate }
        val second = if (lossless(q.codec)) kb else rate
        val full = listOf(q.codec, first, second).filter { it.isNotEmpty() }.joinToString(" ")
        val mid = listOf(q.codec, first).filter { it.isNotEmpty() }.joinToString(" ")
        return arrayOf(full, mid, q.codec)
    }

    @JvmStatic
    fun khzText(khz: Float): String = if (khz == Math.floor(khz.toDouble()).toFloat()) "${khz.toInt()}kHz" else "${khz}kHz"
}
