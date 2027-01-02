package com.oneuibook.siren.next.local

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.media.MediaDataSource
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.oneuibook.siren.next.browse.SearchTrace
import com.oneuibook.siren.next.core.CoreNet
import com.oneuibook.siren.next.core.ffi.FadeCurve
import com.oneuibook.siren.next.core.ffi.SoundEvents
import com.oneuibook.siren.next.core.ffi.SoundReadException
import com.oneuibook.siren.next.core.ffi.SoundSource
import com.oneuibook.siren.next.core.ffi.SoundVoice
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.net.NetMusic
import com.oneuibook.siren.next.output.WiredLossless
import com.oneuibook.siren.next.ytm.YtmStream
import java.io.File
import java.util.concurrent.Executor

/**
 * A song played by the core (siren-audio): a file, a YouTube Music stream or a music server's song, heard through [SongOut].
 * One the core does not read (AC-3, WMA, HE-AAC …) goes on in the phone's own player ([LocalVoice]).
 */
class SongVoice private constructor(
    /** Opens the song in the core, to stand at some ms. */
    private val from: (Long, SoundEvents) -> SoundVoice,
    /** The same song in the phone's own player; null when it can't be opened there. */
    private val other: () -> LocalVoice?,
    private val wifi: LocalVoice.Wifi? = null,
    /** The song was let go (its file or stream is closed). */
    private val close: () -> Unit = {},
    private val readied: () -> Unit = {},
    /** One of the user's own songs, a file or a music server's: the ones the wired lossless mode is for. */
    private val own: Boolean = true,
) : Voice {
    private var voice: SoundVoice? = null
    /** The phone's own player has the song. */
    private var old: LocalVoice? = null
    private var ready = false
    private var gone = false
    private var left = 1f
    private var right = 1f
    private var next: SongVoice? = null
    /** A fade to nothing is over then ([SystemClock.elapsedRealtime]). */
    private var silentAt = Long.MAX_VALUE
    private var broke: () -> Unit = {}

    override fun prepare(seekTo: Long, play: Boolean, prepared: () -> Unit, completed: () -> Unit, failed: () -> Unit) {
        fun told(what: () -> Unit) { MAIN.post { if (!gone && old == null) what() } }
        broke = failed
        SongOut.broken += broke
        voice = from(seekTo, object : SoundEvents {
            override fun ready() = told { ready = true; runCatching(readied); prepared() }
            override fun ended() = told { wifi?.keep(false); next?.wifi?.keep(true); completed() }
            override fun failed(why: String) = told { failed() }
            override fun unsupported(why: String) = told {
                SongOut.wentToPhone(why)
                letGo()
                val o = runCatching(other).getOrNull()
                old = o
                if (o == null) { failed(); return@told }
                o.setVolume(left, right)
                o.prepare(seekTo, play, prepared, completed, failed)
            }
        }).also { it.gain(left, right) }
    }

    override fun start() {
        old?.let { SongOut.elsewhere(); return it.start() }
        val v = voice ?: return
        if (!ready || gone) return
        SongOut.play(v, own)
        wifi?.keep(true)
    }

    override fun pause() {
        old?.let { return it.pause() }
        val v = voice ?: return
        if (!ready || gone) return
        // (after a fade out the rest of the fade is heard first; else the output stops where it is)
        SongOut.pause(v, now = SystemClock.elapsedRealtime() < silentAt && !others(v))
        wifi?.keep(false)
    }

    /** Another song sounds beside this one (a crossfade). */
    private fun others(v: SoundVoice) = PipeVoice.now?.sounds == true || synchronized(live) { live.any { it.voice !== v && it.old == null && it.playing } }

    override fun seekTo(ms: Long) {
        old?.let { return it.seekTo(ms) }
        val v = voice ?: return
        if (!ready || gone) return
        v.seek(ms.coerceAtLeast(0).toULong())
        SongOut.moved(v)
    }

    override fun setVolume(left: Float, right: Float) {
        this.left = left
        this.right = right
        old?.let { return it.setVolume(left, right) }
        voice?.gain(left, right)
    }

    override fun fade(curve: FadeCurve, from: Float?, to: Float, ms: Int) {
        old?.let { return it.fade(curve, from, to, ms) }
        silentAt = if (to == 0f) SystemClock.elapsedRealtime() + ms - FADE_SLACK_MS else Long.MAX_VALUE
        voice?.fade(curve, from, to, ms.toUInt())
    }

    override fun follow(next: Voice?): Boolean {
        val n = next as? SongVoice
        old?.let { return it.follow(n?.old) && (next == null || n?.old != null) }
        val v = voice ?: return false
        if (gone || !ready || (next != null && (n?.voice == null || n.old != null))) return false
        // (with a USB device the output is opened otherwise for one's own songs than for YouTube Music's: between two songs)
        if (n != null && n.own != own && WiredLossless.near) return false
        v.follow(n?.voice)
        this.next = n
        return true
    }

    override val position: Long get() = old?.position ?: voice?.takeIf { ready && !gone }?.positionMs(SongOut.heard())?.toLong() ?: 0L
    override val duration: Long get() = old?.duration ?: voice?.takeIf { ready && !gone }?.durationMs()?.toLong() ?: 0L
    override val playing: Boolean get() = old?.playing ?: (ready && !gone && voice?.playing(SongOut.heard()) == true)

    override fun release() {
        gone = true
        synchronized(live) { live.remove(this) }
        old?.release()
        letGo()
    }

    private fun letGo() {
        SongOut.broken -= broke
        wifi?.keep(false)
        voice?.let { it.release(); SongOut.moved(it); it.destroy() }
        voice = null
        runCatching(close)
    }

    companion object {
        private val MAIN = Handler(Looper.getMainLooper())
        private const val FADE_SLACK_MS = 20
        private val live = HashSet<SongVoice>()

        private fun live(v: SongVoice): SongVoice = v.also { synchronized(live) { live.add(it) } }

        /** One of them sounds through [SongOut] now. Any thread. */
        internal fun anySounds(): Boolean = synchronized(live) { live.any { v -> runCatching { v.old == null && v.playing }.getOrDefault(false) } }

        /** Opens [t]'s file; null when it cannot be opened (deleted, unreadable). */
        fun open(c: Context, t: LocalSong): Voice? {
            SongOut.attach(c)
            val app = c.applicationContext
            val uri = Uri.parse(t.uri)
            val path = uri.path?.takeIf { uri.scheme == "file" }
            if (path != null) {
                if (!File(path).canRead()) return null
                return live(SongVoice({ at, told -> SongOut.engine.openPath(path, at.toULong(), told) }, other = { LocalVoice.open(app, t) }))
            }
            var file: AssetFileDescriptor? = runCatching { app.contentResolver.openAssetFileDescriptor(uri, "r") }.getOrNull() ?: return null
            return live(SongVoice(
                from = { at, told ->
                    val f = checkNotNull(file)
                    file = null
                    val len = f.declaredLength.takeIf { it >= 0 }?.toULong()
                    // (the core's from here on: it closes it)
                    SongOut.engine.openDescriptor(f.parcelFileDescriptor.detachFd(), f.startOffset.toULong(), len, at.toULong(), told)
                },
                other = { LocalVoice.open(app, t) },
                close = { file?.close(); file = null },
            ))
        }

        /**
         * A YouTube Music song (user 12-12 "직접받기"): fed from YouTube's stream in small ranges held in memory
         * ([YtmStream.open]); the address is asked for first (remembered while good). Nothing is written to a file.
         */
        fun openYtm(c: Context, videoId: String, io: Executor): Voice {
            val app = c.applicationContext
            var onReady: () -> Unit = {}
            val source = {
                // (2.8.5: how long each part of a start takes goes to the self test, [YtmStream.starts])
                val t0 = SystemClock.elapsedRealtime()
                val first = runCatching { YtmStream.open(videoId) }.getOrNull()
                val t1 = SystemClock.elapsedRealtime()
                if (first == null) YtmStream.noteStart(videoId, "player got no address after ${t1 - t0} ms")
                onReady = {
                    SearchTrace.sounded(videoId)
                    YtmStream.noteStart(videoId, "player had the address after ${t1 - t0} ms, ready to play ${SystemClock.elapsedRealtime() - t1} ms later")
                }
                first
            }
            return stream(app, io, { onReady() }, source)
        }

        /**
         * A music server's song (docs/NETWORK_SOURCES_PLAN.md 6), "<server>.<key>": the core reads it in ranges over the
         * network itself; what it does not play goes to the phone's player from the same place.
         */
        fun openNet(c: Context, io: Executor, music: NetMusic, song: String): Voice {
            val app = c.applicationContext
            SongOut.attach(app)
            val s = music.stream(song)
            return live(SongVoice({ at, told -> SongOut.engine.openServer(s, at.toULong(), told) },
                other = { LocalVoice.openStream(app, io, {}) { music.dataSource(song) } }, wifi = LocalVoice.Wifi(app), close = s::shut))
        }

        /** Spotify's public 30 seconds of a song at [url], for the preview feed: held in memory, never in a file (CLAUDE.md). */
        fun openPreview(c: Context, url: String): Voice {
            SongOut.attach(c)
            return live(SongVoice({ _, told -> SongOut.engine.openPreview(CoreNet.sources, url.wire(), told) }, other = { null }, own = false))
        }

        private fun stream(app: Context, io: Executor, readied: () -> Unit, source: () -> MediaDataSource?): Voice {
            SongOut.attach(app)
            val bytes = Bytes(source)
            return live(SongVoice({ at, told -> SongOut.engine.openSource(bytes, at.toULong(), told) },
                other = { LocalVoice.openStream(app, io, readied, source) }, wifi = LocalVoice.Wifi(app), close = bytes::close, readied = readied, own = false))
        }
    }

    /** A stream's bytes for the core, on its own threads: [source] is asked for them first and may take its time. */
    private class Bytes(private val source: () -> MediaDataSource?) : SoundSource {
        @Volatile private var data: MediaDataSource? = null
        @Volatile private var closed = false

        override fun open(): ULong {
            val d = runCatching(source).getOrNull() ?: throw SoundReadException.Failed("no source")
            data = d
            if (closed) close()
            return d.size.takeIf { it > 0 }?.toULong() ?: throw SoundReadException.Failed("no length")
        }

        override fun read(at: ULong, len: UInt): ByteArray {
            val b = ByteArray(len.toInt())
            val n = try { data?.readAt(at.toLong(), b, 0, b.size) ?: -1 } catch (e: Exception) { throw SoundReadException.Failed(e.toString()) }
            return if (n == b.size) b else b.copyOf(n.coerceAtLeast(0))
        }

        /** What waits for bytes gets none any more. */
        fun close() { closed = true; runCatching { data?.close() } }
    }
}
