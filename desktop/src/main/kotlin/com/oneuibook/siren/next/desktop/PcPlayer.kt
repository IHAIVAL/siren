package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.core.ffi.SoundEvents
import com.oneuibook.siren.next.core.ffi.SoundVoice
import com.oneuibook.siren.next.desktop.ffi.MusicSong
import com.oneuibook.siren.next.state.RepeatMode
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Plays a list of song files on this PC, one after the other without a gap. A stand-in: stage RC4 brings the phone's own
 * queue and player rules into the core, and this goes. All it does happens on a thread of its own.
 */
class PcPlayer(private val out: SongOut) : AutoCloseable {
    /** [queue]: in the order it plays; [plain]: as it was given. */
    data class Now(val queue: List<MusicSong> = emptyList(), val index: Int = 0, val playing: Boolean = false, val error: String? = null,
                   val plain: List<MusicSong> = queue, val shuffle: Boolean = false, val repeat: RepeatMode = RepeatMode.OFF) {
        val song: MusicSong? get() = queue.getOrNull(index)

        /** The place after this one; [asked]: by the user, who leaves a song that repeats. */
        fun after(asked: Boolean): Int? = when {
            queue.isEmpty() -> null
            repeat == RepeatMode.ONE && !asked -> index
            index + 1 < queue.size -> index + 1
            repeat == RepeatMode.OFF -> null
            else -> 0
        }
    }

    @Volatile var now = Now()
        private set
    /** As asked last; [now] has them a moment later, when this player's thread came to it. */
    @Volatile var shuffleAsked = false
        private set
    @Volatile var repeatAsked = RepeatMode.OFF
        private set
    /** Told on this player's thread whenever [now] or the place in the song is another. */
    var changed: () -> Unit = {}
    /** Told when a song starts here: whatever else plays must stop. */
    var started: () -> Unit = {}

    /** Nothing follows the song playing now (the sleep timer's "이 곡이 끝나면"); asked again after [heldChanged]. */
    var held: () -> Boolean = { false }
    /** Told when a song ended and [held] let nothing follow. */
    var stopped: () -> Unit = {}

    private class Song(var index: Int) { var voice: SoundVoice? = null; var ready = false; var seek = 0L }

    private val own = Executors.newSingleThreadExecutor { Thread(it, "siren-player").apply { isDaemon = true } }
    // ---- all of these on [own]'s thread, but read from others
    @Volatile private var current: Song? = null
    /** Opened, and to follow [current]. */
    private var next: Song? = null
    private var failures = 0

    init { out.broken += { run { change { it.copy(playing = false, error = NO_OUTPUT) } } } }

    fun play(list: List<MusicSong>, index: Int, shuffle: Boolean = shuffleAsked) {
        if (index !in list.indices) return
        shuffleAsked = shuffle
        run {
            failures = 0
            val n = Now(list, index, true, repeat = now.repeat)
            start(if (shuffle) shuffled(n) else n)
        }
    }

    /** To the [index]-th of the queue as it plays. */
    fun jump(index: Int) = run { if (index in now.queue.indices) start(now.copy(index = index, playing = true)) }

    fun shuffle(on: Boolean) {
        shuffleAsked = on
        run {
            val n = now
            if (on == n.shuffle) return@run
            change { if (on) shuffled(n) else n.copy(queue = n.plain, index = n.plain.indexOf(n.song).coerceAtLeast(0), shuffle = false) }
            follow()
        }
    }

    /** How loud, 0–1: the sleep timer's way out. */
    fun level(k: Float) = run { level = k; current?.voice?.gain(k, k); next?.voice?.gain(k, k) }
    private var level = 1f

    fun heldChanged() = run { follow() }

    fun repeat(to: RepeatMode) {
        repeatAsked = to
        run { if (to != now.repeat) { change { it.copy(repeat = to) }; follow() } }
    }

    fun toggle() = run { if (now.playing) pauseNow() else resume() }

    fun pause() = run { if (now.playing) pauseNow() }

    fun next() = run { now.after(asked = true)?.let { start(now.copy(index = it, playing = true)) } }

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

    private fun change(f: (Now) -> Now) { now = f(now); changed() }

    /** The song playing first, the others after it in any order. */
    private fun shuffled(n: Now): Now {
        val song = n.song ?: return n.copy(shuffle = true)
        val rest = n.queue.filterIndexed { i, _ -> i != n.index }.shuffled()
        return n.copy(queue = listOf(song) + rest, index = 0, shuffle = true)
    }

    private fun following(): Int? = if (held()) null else now.after(asked = false)

    /** Another song follows the one playing now than was made ready. */
    private fun follow() {
        val c = current ?: return
        // (one that is not opened yet makes the next ready when it is)
        if (!c.ready) { c.index = now.index; return }
        c.index = now.index
        c.voice?.follow(null)
        letGo(next)
        next = following()?.let(::open)
    }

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
        if (level != 1f) s.voice?.gain(level, level)
        val c = current ?: return
        if (s === c) {
            failures = 0
            if (s.seek > 0) s.voice?.seek(s.seek.toULong())
            if (now.playing) s.voice?.let(out::play)
            next = following()?.let(::open)
            changed()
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
            else -> following()?.let { start(now.copy(index = it)) } ?: run {
                s.voice?.seek(0u)
                change { it.copy(playing = false) }
                if (held()) stopped()
            }
        }
    }

    private fun failed(s: Song, why: String) {
        if (s === next) { letGo(s); next = null; return }
        // (a list of files that all fail is not run through)
        val after = now.after(asked = true)
        if (++failures < GIVE_UP && after != null && after != s.index) start(now.copy(index = after))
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
        current?.takeIf { it.ready }?.voice?.let { out.pause(it, now = true) }
        change { it.copy(playing = false) }
    }

    private fun seekNow(ms: Long) {
        val c = current ?: return
        val to = ms.coerceAtLeast(0)
        c.seek = to
        if (c.ready) c.voice?.let { it.seek(to.toULong()); out.moved(it) }
        changed()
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
