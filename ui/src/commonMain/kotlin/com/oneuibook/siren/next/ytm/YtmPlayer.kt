package com.oneuibook.siren.next.ytm

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Surface
import com.oneuibook.siren.next.core.ffi.FilmWant
import com.oneuibook.siren.next.core.ffi.YtmFilm
import com.oneuibook.siren.next.core.ffi.YtmPicture
import com.oneuibook.siren.next.core.ffi.YtmStopped
import com.oneuibook.siren.next.playback.ClipPlayer
import com.oneuibook.siren.next.playback.RingLog
import com.oneuibook.siren.next.playback.VideoClip
import java.io.File
import java.util.concurrent.atomic.AtomicReference

/**
 * Shows a YouTube song's own picture (docs/VIDEO_PLAN.md 2.3): the core reads it in memory beside the sound, the device's
 * decoder draws it, [PicturePace] lets each picture go by the song's clock. The sound knows nothing of it: whatever fails here,
 * the cover stands there again ([Host.lost]). A thread of its own from [open] to [release].
 */
class YtmPlayer(private val clip: VideoClip, private val host: Host) : ClipPlayer {
    interface Host {
        /** Where the song [clip] is of is; null while another one plays. Any thread. */
        fun place(): SongPlace?
        /** The song's place is to be asked for anew: it was sought, or has just started. */
        fun askPlace()
        /** The largest step to fetch on this network (720 for "720p"). */
        fun most(): Int
        /** The picture did not come, or stopped for good. Main thread. */
        fun lost()
        fun film(): YtmFilm
        /** What decodes [film] here. */
        fun pictures(film: YtmFilm): FilmPictures
        /** VP9 too, not H.264 alone. */
        val vp9: Boolean
        /** The largest step in H.264. */
        val h264: Int
    }

    private val main = Handler(Looper.getMainLooper())
    @Volatile private var dead = false
    @Volatile private var on = false
    @Volatile private var surface: Surface? = null
    private val surfaceLock = Any()
    /** What is being read, for [release] to end its waiting. */
    private val film = AtomicReference<YtmFilm?>()
    private val coming = AtomicReference<Coming?>()
    private var pictures: FilmPictures? = null
    private var thread: Thread? = null
    private var firstFrame: () -> Unit = {}
    private val pace = PicturePace()

    override val durationMs = 0L
    override val positionMs: Long get() = pace.at.coerceAtLeast(0L)

    override fun open(file: File, surface: Surface?, firstFrame: () -> Unit) {
        this.surface = surface; this.firstFrame = firstFrame
        thread = Thread({ android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DISPLAY); run() }, "siren-video").apply { isDaemon = true; start() }
    }

    override fun play(on: Boolean) { this.on = on }

    override fun attach(surface: Surface?) = synchronized(surfaceLock) {
        this.surface = surface
        runCatching { pictures?.attach(surface) }
        Unit
    }

    override fun release() {
        if (dead) return
        dead = true
        attach(null)
        film.getAndSet(null)?.let { runCatching { it.stop() } }
        coming.getAndSet(null)?.stop()
    }

    // ---- the thread ----

    /** The step shown, and the largest one asked for (lowered when the phone or the line does not keep up). */
    private var picture: YtmPicture? = null
    private var most = MOST
    private var tries = 0
    /** What became of it, in order, for [notes]; [broke]: the last picture ended before its time. */
    private val log = ArrayList<String>()
    private var broke = false
    private fun say(what: String) { if (log.size < SAID) log += what else log[SAID - 1] = what }
    private val began = SystemClock.elapsedRealtime()

    private fun run() {
        try {
            while (!dead) {
                try {
                    show()
                } catch (e: Exception) {
                    if (dead) break
                    val why = when (e) { is YtmStopped.Failed -> e.why; is YtmStopped -> "stopped"; else -> e.javaClass.simpleName + (e.message?.takeIf { e is java.io.IOException }?.let { " ($it)" } ?: "") }
                    val at = runCatching { host.place() }.getOrNull()?.let { " at ${it.ms / 1000} s" }.orEmpty()
                    say("stopped$at: $why")
                    broke = true
                    drop()
                    if (++tries > TRIES) { main.post { if (!dead) host.lost() }; break }
                    nap(RETRY_MS * tries)
                }
            }
        } finally {
            drop()
            coming.getAndSet(null)?.stop()
            notes.add(log.joinToString("") { "$it, " } + "${pace.shown} pictures shown" + (if (pace.at >= 0) " (the last at ${pace.at / 1000} s)" else "") + ", ${pace.skipped} skipped, behind ${pace.behind} times")
        }
    }

    /** From nothing to the last picture; returns never but by an exception or [release]. */
    private fun show() {
        val f = host.film()
        film.set(f)
        if (dead) return
        val made = Coming(f, want(), host)
        made.read()
        begin(made)
        var mark = -1; var playing = false; var steady = SystemClock.elapsedRealtime()
        val ask = ArrayDeque<Long>()
        while (!dead) {
            val now = SystemClock.elapsedRealtime()
            val place = host.place()
            if (place != null && (place.mark != mark || place.playing && !playing)) {
                // (the store says where it is meant to be at once; the sound starts there a moment later)
                mark = place.mark
                ask.clear(); for (d in ASK_MS) ask.addLast(now + d)
            }
            playing = place?.playing == true
            if (ask.isNotEmpty() && now >= ask.first()) { ask.removeFirst(); host.askPlace() }
            val before = pace.shown
            val wait = pace.step(now, place, on, pictures ?: return)
            if (before == 0 && pace.shown == 1) {
                say("first picture after ${now - began} ms at ${pace.at} ms")
                main.postDelayed({ if (!dead) firstFrame() }, FIRST_MS)
            }
            if (tries > 0 && now - steady > STEADY_MS) { tries = 0; steady = now }
            size(now)
            if (wait > 0) nap(wait)
        }
    }

    private fun want(): FilmWant = FilmWant(clip.boxW, clip.boxH, minOf(most, host.most()), host.vp9, host.h264, host.place()?.ms ?: 0L)

    private fun begin(c: Coming) {
        val p = c.pictures ?: throw java.io.IOException("not read")
        val old = pictures
        synchronized(surfaceLock) { pictures = null }
        old?.release()
        val got = c.picture
        if (picture == null || broke) say(got?.line.orEmpty() + (got?.passed?.let { " (before it: $it)" } ?: "")) else if (got?.step != picture?.step) say("then ${got?.step}p")
        broke = false
        picture = got
        film.set(c.film)
        asked = c.want
        if (p.width > 0 && p.height > 0) { val s = p.width.toFloat() / p.height; main.post { if (!dead) clip.shape = s } }
        // (no surface yet, or it has just gone: nothing is drawn, so nothing is decoded)
        while (!dead) {
            val there = synchronized(surfaceLock) { surface?.let { pictures = p; p.start(it); true } } ?: false
            if (there) break
            nap(PicturePace.IDLE)
        }
        if (dead) p.release()
        pace.over()
        // (what the one before it missed until now is not this one's)
        fell = pace.behind
    }

    private fun drop() {
        val p = synchronized(surfaceLock) { pictures.also { pictures = null } }
        p?.release()
        film.getAndSet(null)?.let { runCatching { it.stop() }; if (p == null) runCatching { it.destroy() } }
    }

    // ---- another size ----

    private var asked: FilmWant? = null
    private var fell = 0

    /**
     * Another size of the picture where this one does not do: the phone or the line fell behind twice (one step less, for the
     * rest of the song), the network now asks for money, or the picture stands much larger than when it was chosen. It is read
     * beside the one that shows, which goes on until the other is there.
     */
    private fun size(now: Long) {
        coming.get()?.let { c ->
            if (!c.done) return
            coming.set(null)
            if (c.pictures != null && c.picture?.step != picture?.step) { begin(c); return }
            c.stop(); c.pictures?.release()
            // (nothing as small as the network now asks for: none is fetched)
            if ((picture?.step ?: 0) > host.most()) throw java.io.IOException("nothing small enough")
            return
        }
        val step = picture?.step ?: return
        val had = asked ?: return
        if (pace.behind - fell >= BEHIND && step > LEAST) {
            fell = pace.behind
            most = step - 1
            say("behind")
        }
        val w = want()
        val grown = w.width > had.width * GROWN || w.height > had.height * GROWN
        if (w.most == had.most && !grown) return
        // (small enough, and as fine as this network and this phone may have, or as the picture's place needs)
        if (step <= w.most && !(grown && step < w.most) && !(w.most > had.most && step >= had.most / 2)) { asked = w; return }
        asked = w
        val c = Coming(host.film(), w, host)
        coming.set(c)
        Thread({ runCatching { c.read() }.onFailure { c.stop() }; c.done = true }, "siren-video-size").apply { isDaemon = true; start() }
    }

    /** A picture being got ready. */
    private class Coming(val film: YtmFilm, val want: FilmWant, private val host: Host) {
        @Volatile var picture: YtmPicture? = null
        @Volatile var pictures: FilmPictures? = null
        @Volatile var done = false

        fun read() {
            val got = film.open(want)
            val p = host.pictures(film)
            try {
                p.read()
                p.near(want.atMs)
            } catch (e: Exception) { p.release(); throw e }
            picture = got
            pictures = p
        }

        fun stop() { runCatching { film.stop() } }
    }

    private fun nap(ms: Long) { try { Thread.sleep(ms) } catch (e: InterruptedException) { Thread.currentThread().interrupt() } }

    companion object {
        /** What the last pictures did and why they ended, for the self test: clients, sizes and counts, no song, no address. */
        val notes = RingLog(8) { SystemClock.elapsedRealtime() }

        const val MOST = 1080
        const val MOST_METERED = 480
        private const val LEAST = 144
        /** No more is said of one video than this. */
        private const val SAID = 16
        private const val TRIES = 2
        private const val RETRY_MS = 1_000L
        private const val STEADY_MS = 30_000L
        /** The first picture is on the screen this long after it was let go. */
        private const val FIRST_MS = 34L
        private val ASK_MS = longArrayOf(120, 350, 700, 1500)
        private const val BEHIND = 2
        /** The picture stands this much larger than it was chosen for: a finer one. */
        private const val GROWN = 1.2f
    }
}
