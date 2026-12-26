package com.oneuibook.siren.next.desktop

import android.view.Surface
import com.oneuibook.siren.next.core.ffi.YtmFilm
import com.oneuibook.siren.next.core.ffi.YtmStopped
import com.oneuibook.siren.next.desktop.ffi.SongBytes
import com.oneuibook.siren.next.desktop.ffi.SongReadException
import com.oneuibook.siren.next.playback.ClipPictures
import com.oneuibook.siren.next.playback.ClipTarget
import com.oneuibook.siren.next.playback.image
import com.oneuibook.siren.next.ytm.FilmPictures
import com.oneuibook.siren.next.ytm.PicturePace
import com.oneuibook.siren.next.ytm.SongPlace
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock
import org.jetbrains.skia.Image

/** Where a film's bytes come from: the core's [YtmFilm], in memory only. */
internal interface FilmBytes {
    val size: Long
    /** At most [most] bytes from [at] on; none past the end. Waits for them. */
    fun read(at: Long, most: Int): ByteArray
    /** Whatever waits ends now, and no more are fetched. Any thread. */
    fun stop()
    fun close()
}

internal class CoreFilm(private val film: YtmFilm) : FilmBytes {
    override val size get() = film.size()
    override fun read(at: Long, most: Int): ByteArray = film.read(at, most.toUInt())
    override fun stop() { runCatching { film.stop() } }
    override fun close() { runCatching { film.destroy() } }
}

/**
 * A YouTube song's own pictures on the PC: Windows' decoder ([open], desktop/native/src/film.rs) reads [film] out of memory, and
 * they are drawn as large as they stand, by a thread of their own, [AHEAD] of them before they are due. On the way to a new place
 * the ones the [song] is past already are not drawn.
 */
internal class PcPictures(private val film: FilmBytes, private val song: () -> SongPlace?, private val open: (SongBytes) -> ClipPictures) : FilmPictures {
    private class Next(val image: Image, val at: Long)

    private val lock = ReentrantLock()
    private val moved = lock.newCondition()
    private val ahead = ArrayDeque<Next>()
    private var clip: ClipPictures? = null
    private var reader: Thread? = null
    /** Where to go on from, until the reader does; -1: from where it is. */
    private var to = -1L
    private var over = false
    private var fault: Throwable? = null
    @Volatile private var gone = false
    @Volatile private var target: ClipTarget? = null
    /** The last picture, while there is no surface to show it on. */
    private var kept: Image? = null

    override var width = 0
        private set
    override var height = 0
        private set
    override var ended = false
        private set

    override fun read() {
        val c = try { open(Bytes(film)) } catch (e: Exception) { throw IOException(e.message ?: e.javaClass.simpleName) }
        clip = c
        width = c.w; height = c.h
    }

    /** The first of them are drawn already, in their own size, before anybody knows where they are to stand. */
    override fun near(ms: Long) { seek(ms); begin() }

    override fun start(to: Surface) { target = to.target; begin() }

    private fun begin() {
        if (reader != null) return
        val c = checkNotNull(clip) { "not read" }
        reader = thread(isDaemon = true, name = "siren-film") {
            try { c.use(::round) } catch (e: Throwable) { lock.withLock { fault = e; moved.signalAll() } } finally { film.close() }
        }
    }

    override fun next(): Long? = lock.withLock {
        if (ahead.isEmpty() && !over && fault == null) moved.await(WAIT_MS, TimeUnit.MILLISECONDS)
        val p = ahead.firstOrNull()
        if (p == null) fault?.let { throw IOException(it.message ?: it.javaClass.simpleName) }
        ended = p == null && over
        p?.at
    }

    private fun take(): Image? = lock.withLock { ahead.removeFirstOrNull()?.image.also { moved.signalAll() } }

    override fun show() {
        val p = take() ?: return
        // (a view that goes away takes the last picture with it: see [attach])
        lock.withLock { target?.post(p) ?: keep(p) }
    }

    override fun skip() { take()?.close() }

    override fun seek(ms: Long) = lock.withLock {
        drop()
        to = ms.coerceAtLeast(0L)
        over = false; ended = false
        moved.signalAll()
    }

    /** On the window's thread, as all that [ClipTarget] is asked but its next picture. */
    override fun attach(to: Surface?) = lock.withLock {
        val t = to?.target
        if (t !== target) {
            target?.take()?.let(::keep)
            target = t
            if (t != null) { kept?.let(t::show); kept = null }
        }
    }

    override fun stop() = film.stop()

    override fun release() {
        gone = true
        stop()
        lock.withLock { drop(); kept?.close(); kept = null; target = null; moved.signalAll() }
        // (the reader lets go of the decoder itself, once that has come back from what it was doing)
        if (reader == null) { clip?.close(); film.close() }
    }

    private fun drop() { ahead.forEach { it.image.close() }; ahead.clear() }
    private fun keep(p: Image) { kept?.close(); kept = p }

    // ---- the reader

    private fun round(c: ClipPictures) {
        var catching = false
        var went = 0L
        while (!gone) {
            val from = lock.withLock {
                while (!gone && to < 0 && (over || ahead.size >= AHEAD)) moved.await()
                to.also { to = -1L }
            }
            if (gone) return
            if (from >= 0) { c.seek(from); catching = true; went = System.nanoTime() }
            val at = c.next()
            if (at < 0) { lock.withLock { if (to < 0) { over = true; moved.signalAll() } }; continue }
            // (it goes through them quicker than the song unless it is too slow for it, which [PicturePace] is to see)
            if (catching) {
                val now = maxOf(from, song()?.ms ?: 0L)
                if (at < now - PicturePace.LATE && System.nanoTime() - went < PicturePace.AGAIN * 1_000_000) continue
                catching = false
            }
            val t = target
            val image = if (t == null || t.w <= 0 || t.h <= 0) c.image(c.w, c.h) else c.image(minOf(t.w, c.w), minOf(t.h, c.h))
            lock.withLock { if (gone || to >= 0) image.close() else { ahead.addLast(Next(image, at)); moved.signalAll() } }
        }
    }

    /** For Windows' decoder, on threads of its own. */
    private class Bytes(private val film: FilmBytes) : SongBytes {
        private val length = film.size.toULong()
        override fun size() = length
        override fun read(at: ULong, len: UInt): ByteArray = try {
            film.read(at.toLong(), len.toInt())
        } catch (e: YtmStopped) {
            throw SongReadException.Failed((e as? YtmStopped.Failed)?.why ?: "stopped")
        } catch (e: IllegalStateException) {
            // (let go of on another thread)
            throw SongReadException.Failed("closed")
        }
    }

    private companion object {
        const val AHEAD = 4
        const val WAIT_MS = 5L
    }
}
