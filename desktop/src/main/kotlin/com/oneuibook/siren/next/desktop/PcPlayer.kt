package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.core.ffi.SoundEvents
import com.oneuibook.siren.next.core.ffi.SoundVoice
import com.oneuibook.siren.next.core.ffi.SoundSource
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.state.RepeatMode
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Plays a list of songs on this PC, one after the other without a gap: files, and streams of YouTube Music. [sound]: where a
 * song's sound is; null: gone. A stand-in: stage RC4 brings the phone's own queue and player rules into the core, and this
 * goes. All it does happens on a thread of its own.
 */
class PcPlayer(private val out: SongOut, private val sound: (LocalSong) -> Sound?) : AutoCloseable {
    sealed interface Sound {
        class Path(val file: String) : Sound
        /** [close]: nothing asks for its bytes any more. */
        class Bytes(val source: SoundSource, val close: () -> Unit) : Sound
    }

    /** [queue]: in the order it plays; [plain]: as it was given. */
    data class Now(val queue: List<LocalSong> = emptyList(), val index: Int = 0, val playing: Boolean = false, val error: String? = null,
                   val plain: List<LocalSong> = queue, val shuffle: Boolean = false, val repeat: RepeatMode = RepeatMode.OFF) {
        val song: LocalSong? get() = queue.getOrNull(index)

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

    private class Song(var index: Int, val from: Long) {
        var voice: SoundVoice? = null
        var close: () -> Unit = {}
        var ready = false
        var seek = from
        /** A stream that broke was opened once more where it was. */
        var again = false
    }

    private val own = Executors.newSingleThreadExecutor { Thread(it, "siren-player").apply { isDaemon = true } }
    // ---- all of these on [own]'s thread, but read from others
    @Volatile private var current: Song? = null
    /** Opened, and to follow [current]. */
    private var next: Song? = null
    private var failures = 0

    init { out.broken += { run { change { it.copy(playing = false, error = NO_OUTPUT) } } } }

    fun play(list: List<LocalSong>, index: Int, shuffle: Boolean = shuffleAsked) {
        if (index !in list.indices) return
        shuffleAsked = shuffle
        run {
            failures = 0
            val n = Now(list, index, true, repeat = now.repeat)
            start(if (shuffle) shuffled(n) else n)
        }
    }

    /** [songs] at the queue's end. */
    fun add(songs: List<LocalSong>) = run {
        change { it.copy(queue = it.queue + songs, plain = it.plain + songs) }
        if (next == null) follow()
    }

    /** [song] right after the one playing. */
    fun insert(song: LocalSong) = run {
        change { n ->
            val at = n.plain.indexOf(n.song) + 1
            n.copy(queue = n.queue.take(n.index + 1) + song + n.queue.drop(n.index + 1), plain = n.plain.take(at) + song + n.plain.drop(at))
        }
        follow()
    }

    /** The song playing plays on, and what came after it goes. */
    fun only() = run { change { n -> listOfNotNull(n.song).let { n.copy(queue = it, plain = it, index = 0) } }; follow() }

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
        next = following()?.let { open(it) }
    }

    private fun start(to: Now, at: Long = 0) {
        letGo(next)
        next = null
        letGo(current)
        change { to.copy(error = null) }
        started()
        current = open(to.index, at)
    }

    private fun open(index: Int, at: Long = 0): Song {
        val s = Song(index, at)
        val events = object : SoundEvents {
            fun told(what: () -> Unit) = run { if (s === current || s === next) what() }
            override fun ready() = told { ready(s) }
            override fun ended() = told { ended(s) }
            override fun failed(why: String) = told { failed(s, why) }
            override fun unsupported(why: String) = told { failed(s, why) }
        }
        when (val from = sound(now.queue[index])) {
            null -> run { if (s === current || s === next) failed(s, "gone") }
            is Sound.Path -> s.voice = out.engine.openPath(from.file, at.toULong(), events)
            is Sound.Bytes -> { s.close = from.close; s.voice = out.engine.openSource(from.source, at.toULong(), events) }
        }
        return s
    }

    private fun ready(s: Song) {
        s.ready = true
        if (level != 1f) s.voice?.gain(level, level)
        val c = current ?: return
        if (s === c) {
            failures = 0
            if (s.seek != s.from) s.voice?.seek(s.seek.toULong())
            if (now.playing) s.voice?.let(out::play)
            next = following()?.let { open(it) }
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
        if ((s.ready || s.again) && now.song?.streamed == true) return broke(s)
        // (a list of files that all fail is not run through)
        val after = now.after(asked = true)
        if (++failures < GIVE_UP && after != null && after != s.index) start(now.copy(index = after))
        else change { it.copy(playing = false, error = why) }
    }

    /** A stream stopped coming in the middle of its song: asked for once more from there, then held there. */
    private fun broke(s: Song) {
        val at = positionMs()
        letGo(next)
        next = null
        letGo(s)
        if (s.again || !now.playing) {
            s.ready = false
            s.seek = at
            change { it.copy(playing = false, error = HELD) }
        } else current = open(s.index, at).also { it.again = true }
    }

    private fun resume() {
        val c = current
        if (now.song == null) return
        if (c?.voice == null || now.error != null) {
            val held = now.error == HELD
            start(now.copy(playing = true), if (held) c?.seek ?: 0 else 0)
            current?.again = held
            return
        }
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
        s.close()
        v.release()
        out.moved(v)
        v.close()
    }

    companion object {
        const val NO_OUTPUT = "no output"
        /** The song's stream broke; it stands where it was and goes on from there when asked. */
        const val HELD = "stream held"
        private const val RESTART_MS = 3000
        private const val GIVE_UP = 5
    }
}
