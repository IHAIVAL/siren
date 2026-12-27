package com.oneuibook.siren.next.desktop

import android.media.MediaDataSource
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.oneuibook.siren.next.core.CoreNet
import com.oneuibook.siren.next.core.ffi.FadeCurve
import com.oneuibook.siren.next.core.ffi.ServerStream
import com.oneuibook.siren.next.core.ffi.SoundEvents
import com.oneuibook.siren.next.core.ffi.SoundReadException
import com.oneuibook.siren.next.core.ffi.SoundSource
import com.oneuibook.siren.next.core.ffi.SoundVoice
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.local.Voice

/** Opens the songs of the phone's LocalPlayback in the core, to sound on this PC's output ([out]). On the window's thread. */
class PcVoices(private val out: SongOut) : AutoCloseable {
    /** How loud all of them are, 0–1, over their own levels. */
    var level = 1f
        set(v) { field = v; live.forEach { it.level() } }
    private val live = HashSet<PcVoice>()

    /** The output could not be opened ([SongOut.broken]): the songs stand where they are. */
    var onNoOutput: () -> Unit = {}
    /** The output was pulled out, and it was the picked one or not ([SongOut.pulled]). */
    var onPulled: (Boolean) -> Unit = {}
    /** It could not be had alone, and is shared ([SongOut.shared]). */
    var onShared: (SoundWay.Why) -> Unit = {}
    /** The songs' levels and what follows them are to be asked for again ([SongOut.rules]). */
    var onRules: () -> Unit = {}

    /** The output could not be opened since [onNoOutput] was last told of it (for the report). */
    @Volatile var silent = false
        private set

    init {
        out.broken += { silent = true; MAIN.post { onNoOutput() } }
        out.pulled = { picked -> MAIN.post { onPulled(picked) } }
        out.shared = { why -> MAIN.post { onShared(why) } }
        out.rules = { done -> MAIN.post { try { onRules() } finally { done() } } }
    }

    /** How far the song that sounds has come, 0 without one. */
    fun positionMs(): Long = live.maxOfOrNull { if (it.playing) it.position else 0L } ?: 0L

    /** The file at [path]; [bad]: it could not be opened, told before the player is. */
    fun file(path: String, bad: () -> Unit = {}): Voice = keep(PcVoice({ at, told -> out.engine.openPath(path, at.toULong(), told) }, bad = bad))

    /** A music server's song, which the core reads by itself. */
    fun server(song: ServerStream): Voice = keep(PcVoice({ at, told -> out.engine.openServer(song, at.toULong(), told) }, close = song::shut))

    /** Spotify's public 30 seconds of a song at [url], for the preview feed: held in memory, never in a file (CLAUDE.md). */
    fun preview(url: String): Voice = keep(PcVoice({ _, told -> out.engine.openPreview(CoreNet.sources, url.wire(), told) }))

    /** What [source] gives, on the core's threads, which may wait for it; null: nothing. It is held in memory only. [way]: how it comes. */
    fun stream(way: (Way) -> Unit = {}, source: () -> MediaDataSource?): Voice {
        val b = Bytes(source)
        return keep(PcVoice({ at, told -> out.engine.openSource(b, at.toULong(), told) }, close = b::close, way = way))
    }

    /** A stream's way to its first sound: asked for, there, given up before it was ready (another song was picked), or broken: why, in the core's words. */
    sealed interface Way {
        data object Asked : Way
        data object Came : Way
        data object Left : Way
        data class Lost(val why: String) : Way
    }

    private fun keep(v: PcVoice): Voice = v.also { live += it }

    override fun close() { live.toList().forEach(Voice::release); out.close() }

    /**
     * One song (the phone's SongVoice over this PC's [SongOut]). What the core does not read is not played: there is no other
     * player beside it here.
     */
    private inner class PcVoice(private val from: (Long, SoundEvents) -> SoundVoice, private val bad: () -> Unit = {}, private val close: () -> Unit = {},
        private val way: (Way) -> Unit = {}) : Voice {
        private var voice: SoundVoice? = null
        private var ready = false
        private var gone = false
        private var lost = false
        private var left = 1f
        private var right = 1f
        /** A fade to nothing is over then ([SystemClock.elapsedRealtime]). */
        private var silentAt = Long.MAX_VALUE
        private var over = false

        override fun prepare(seekTo: Long, play: Boolean, prepared: () -> Unit, completed: () -> Unit, failed: () -> Unit) {
            fun told(what: () -> Unit) { MAIN.post { if (!gone) what() } }
            fun lost(why: String) = told { if (!ready) bad(); lost = true; way(Way.Lost(why)); failed() }
            way(Way.Asked)
            voice = from(seekTo, object : SoundEvents {
                override fun ready() = told { ready = true; way(Way.Came); prepared() }
                override fun ended() = told { over = true; completed() }
                override fun failed(why: String) = lost(why)
                override fun unsupported(why: String) = lost(why)
            }).also(::level)
        }

        private fun level(v: SoundVoice) = v.gain(left * level, right * level)
        fun level() { voice?.let(::level) }

        override fun start() {
            val v = voice ?: return
            if (!ready || gone) return
            // (a song that came to its end starts again, as the phone's own player did)
            if (over) { over = false; v.seek(0uL) }
            out.play(v)
        }

        override fun pause() {
            val v = voice ?: return
            if (!ready || gone) return
            // (after a fade out the rest of the fade is heard first; else the output stops where it is)
            out.pause(v, now = SystemClock.elapsedRealtime() < silentAt && live.none { it !== this && it.playing })
        }

        override fun seekTo(ms: Long) {
            val v = voice ?: return
            if (!ready || gone) return
            over = false
            v.seek(ms.coerceAtLeast(0).toULong())
            out.moved(v)
        }

        override fun setVolume(left: Float, right: Float) {
            this.left = left
            this.right = right
            level()
        }

        override fun fade(curve: FadeCurve, from: Float?, to: Float, ms: Int) {
            silentAt = if (to == 0f) SystemClock.elapsedRealtime() + ms - FADE_SLACK_MS else Long.MAX_VALUE
            voice?.fade(curve, from, to, ms.toUInt())
        }

        override fun follow(next: Voice?): Boolean {
            val n = (next as? PcVoice)?.voice
            val v = voice ?: return false
            if (gone || !ready || (next != null && n == null)) return false
            v.follow(n)
            return true
        }

        override val position: Long get() = voice?.takeIf { ready && !gone }?.positionMs(out.heard())?.toLong() ?: 0L
        override val duration: Long get() = voice?.takeIf { ready && !gone }?.durationMs()?.toLong() ?: 0L
        override val playing: Boolean get() = ready && !gone && voice?.playing(out.heard()) == true

        override fun release() {
            if (gone) return
            gone = true
            if (!ready && !lost) way(Way.Left)
            live -= this
            voice?.let { it.release(); out.moved(it); it.destroy() }
            voice = null
            runCatching(close)
        }
    }

    private companion object {
        val MAIN = Handler(Looper.getMainLooper())
        const val FADE_SLACK_MS = 20
    }
}

/** A stream's bytes for the core, on its own threads: [source] is asked for them first and may take its time. */
internal class Bytes(private val source: () -> MediaDataSource?) : SoundSource, AutoCloseable {
    @Volatile private var data: MediaDataSource? = null
    @Volatile private var closed = false

    override fun open(): ULong {
        val d = runCatching(source).getOrNull() ?: throw SoundReadException.Failed("no source")
        data = d
        if (closed) close()
        return d.getSize().takeIf { it > 0 }?.toULong() ?: throw SoundReadException.Failed("no length")
    }

    override fun read(at: ULong, len: UInt): ByteArray {
        val b = ByteArray(len.toInt())
        val n = try { data?.readAt(at.toLong(), b, 0, b.size) ?: -1 } catch (e: Exception) { throw SoundReadException.Failed(e.toString()) }
        return if (n == b.size) b else b.copyOf(n.coerceAtLeast(0))
    }

    /** What waits for bytes gets none any more. */
    override fun close() { closed = true; runCatching { data?.close() } }
}
