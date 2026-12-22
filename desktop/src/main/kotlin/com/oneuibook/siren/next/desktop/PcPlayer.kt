package com.oneuibook.siren.next.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.core.ffi.SoundEvents
import com.oneuibook.siren.next.core.ffi.SoundVoice
import com.oneuibook.siren.next.desktop.ffi.MusicSong
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Plays a list of song files on this PC, one after the other without a gap. A stand-in: stage RC4 brings the phone's own
 * queue and player rules into the core, and this goes. Its state is read on the screen's thread; all it does happens on a
 * thread of its own.
 */
class PcPlayer(private val out: SongOut) : AutoCloseable {
    data class Now(val queue: List<MusicSong> = emptyList(), val index: Int = 0, val playing: Boolean = false, val error: String? = null) {
        val song: MusicSong? get() = queue.getOrNull(index)
    }

    var now by mutableStateOf(Now())
        private set
    /** Told when a song starts here: whatever else plays must stop. */
    var started: () -> Unit = {}

    private class Song(val index: Int) { var voice: SoundVoice? = null; var ready = false; var seek = 0L }

    private val own = Executors.newSingleThreadExecutor { Thread(it, "siren-player").apply { isDaemon = true } }
    // ---- all of these on [own]'s thread, but read from others
    @Volatile private var current: Song? = null
    /** Opened, and to follow [current]. */
    private var next: Song? = null
    private var failures = 0

    init { out.broken += { run { change { it.copy(playing = false, error = NO_OUTPUT) } } } }

    fun play(list: List<MusicSong>, index: Int) = run {
        if (index !in list.indices) return@run
        failures = 0
        start(Now(list, index, true))
    }

    fun toggle() = run { if (now.playing) pauseNow() else resume() }

    fun pause() = run { if (now.playing) pauseNow() }

    fun next() = run { if (now.index + 1 < now.queue.size) start(now.copy(index = now.index + 1, playing = true)) }

    /** To the song's start; near its start, to the one before. */
    fun previous() = run {
        if (positionMs() > RESTART_MS || now.index == 0) seekNow(0) else start(now.copy(index = now.index - 1, playing = true))
    }

    fun seek(ms: Long) = run { seekNow(ms) }

    fun positionMs(): Long {
        val c = current ?: return 0
        // (its voice may be let go just now)
        return if (c.ready) runCatching { c.voice?.positionMs(out.heard())?.toLong() }.getOrNull() ?: 0 else c.seek
    }

    fun durationMs(): Long = runCatching { current?.takeIf { it.ready }?.voice?.durationMs()?.toLong() }.getOrNull()?.takeIf { it > 0 } ?: now.song?.durationMs ?: 0

    override fun close() {
        run { letGo(next); letGo(current); next = null; current = null }
        own.shutdown()
        own.awaitTermination(1, TimeUnit.SECONDS)
        out.close()
    }

    // ---- on [own]'s thread

    private fun run(what: () -> Unit) { runCatching { own.execute(what) } }

    private fun change(f: (Now) -> Now) { now = f(now) }

    private fun start(to: Now) {
        letGo(next)
        next = null
        letGo(current)
        change { to.copy(error = null) }
        started()
        current = open(to.index)
    }

    private fun open(index: Int): Song {
        val s = Song(index)
        s.voice = out.engine.openPath(now.queue[index].file, 0u, object : SoundEvents {
            fun told(what: () -> Unit) = run { if (s === current || s === next) what() }
            override fun ready() = told { ready(s) }
            override fun ended() = told { ended(s) }
            override fun failed(why: String) = told { failed(s, why) }
            override fun unsupported(why: String) = told { failed(s, why) }
        })
        return s
    }

    private fun ready(s: Song) {
        s.ready = true
        val c = current ?: return
        if (s === c) {
            failures = 0
            if (s.seek > 0) s.voice?.seek(s.seek.toULong())
            if (now.playing) s.voice?.let(out::play)
            if (s.index + 1 < now.queue.size) next = open(s.index + 1)
        } else c.voice?.follow(s.voice)
    }

    private fun ended(s: Song) {
        if (s !== current) return
        val n = next
        when {
            n != null -> {
                next = null
                letGo(s)
                current = n
                change { it.copy(index = n.index) }
                // (when it was ready it already sounds, and this only opens the one after)
                if (n.ready) ready(n)
            }
            s.index + 1 < now.queue.size -> start(now.copy(index = s.index + 1))
            else -> { change { it.copy(playing = false) }; s.voice?.seek(0u) }
        }
    }

    private fun failed(s: Song, why: String) {
        if (s === next) { letGo(s); next = null; return }
        // (a list of files that all fail is not run through)
        if (++failures < GIVE_UP && s.index + 1 < now.queue.size) start(now.copy(index = s.index + 1))
        else change { it.copy(playing = false, error = why) }
    }

    private fun resume() {
        val c = current
        if (now.song == null) return
        if (c?.voice == null || now.error != null) return start(now.copy(playing = true))
        change { it.copy(playing = true) }
        started()
        if (c.ready) c.voice?.let(out::play)
    }

    private fun pauseNow() {
        change { it.copy(playing = false) }
        current?.takeIf { it.ready }?.voice?.let { out.pause(it, now = true) }
    }

    private fun seekNow(ms: Long) {
        val c = current ?: return
        val to = ms.coerceAtLeast(0)
        c.seek = to
        if (c.ready) c.voice?.let { it.seek(to.toULong()); out.moved(it) }
    }

    private fun letGo(s: Song?) {
        val v = s?.voice ?: return
        s.voice = null
        v.release()
        out.moved(v)
        v.close()
    }

    companion object {
        const val NO_OUTPUT = "no output"
        private const val RESTART_MS = 3000
        private const val GIVE_UP = 5
    }
}
