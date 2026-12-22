package com.oneuibook.siren.next.playback

import com.oneuibook.siren.next.core.ffi.TempoFile
import com.oneuibook.siren.next.core.ffi.tempoTag
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.lyrics.LyricsHttp
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor

/**
 * A song's tempo (old TrackBpm.kt, user 2026-12-02 "가운데 비트레이트 정보에 bpm 추가"), for the quality line. Looked for and
 * kept by the core (core/siren-lyrics, find/tempo).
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
    http: LyricsHttp,
    private val io: Executor,
    file: File?,
    /** The file of an on-device song (content:// uri), null when unknown. */
    private val uriOf: (Track) -> String? = { null },
    /** The start (up to 512 KB) of an on-device file. */
    private val readHead: (String) -> ByteArray? = { null },
    /** A Spotify song's ISRC from an answer already kept, or null. */
    private val isrcOf: (String) -> String? = { null },
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val tempos by lazy { TempoFile.open(LyricsHttp.net(http), file?.path) }
    private val asking = ConcurrentHashMap.newKeySet<String>()

    /** The tempo of [t] when known, else 0 (not asked yet, or no tempo). Any thread. */
    fun cached(t: Track?): Float = t?.let { tempos.known(it.id.value.wire(), now()) } ?: 0f

    /**
     * Finds [t]'s tempo on the io thread (once; a miss is asked again after 7 days) and then hands it to [done] (on that
     * thread) when one was found. At once when it is known already.
     */
    fun request(t: Track?, done: (Float) -> Unit) {
        val id = t?.id?.value ?: return
        val song = id.wire()
        tempos.known(song, now())?.let { if (it > 0f) done(it); return }
        if (!asking.add(id)) return
        io.execute {
            try {
                val bpm = if (t.id.source == Source.LOCAL) tempos.ofFile(song, runCatching { uriOf(t)?.let(readHead) }.getOrNull() ?: ByteArray(0), now())
                else tempos.find(song, runCatching { if (t.id.source == Source.SPOTIFY) isrcOf(t.id.local) else null }.getOrNull()?.wire(),
                    t.artist.wire(), t.title.wire(), t.durationMs, now())
                if (bpm > 0f) done(bpm)
            } finally { asking.remove(id) }
        }
    }

    /**
     * The tempo of another recording of a song (the one a lyric version was timed to; P4's borrowed lyrics): Deezer's
     * song by [artist] and [title] closest to [durationMs] (within 3 s). 0 when none. Worker thread; kept like the
     * others (old TrackBpm.forVersion).
     */
    fun forVersion(artist: String?, title: String?, durationMs: Long): Float =
        tempos.ofVersion(artist.orEmpty().wire(), title.orEmpty().wire(), durationMs, now())

    companion object {
        const val FILE = "bpm_v2.json"
        const val HEAD = 512 * 1024

        /** "128 BPM" (rounded) for [bpm] > 0, else null. */
        fun label(bpm: Float): String? = if (bpm > 0f) Math.round(bpm).toString() + " BPM" else null

        /** The tempo written in a file's tags ([bytes]: its start), or 0. */
        fun parseTag(bytes: ByteArray): Float = tempoTag(bytes)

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
