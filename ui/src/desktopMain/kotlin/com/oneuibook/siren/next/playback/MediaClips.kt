package com.oneuibook.siren.next.playback

import android.view.Surface
import com.oneuibook.siren.next.art.AppleMotion
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.art.MotionStore
import com.oneuibook.siren.next.settings.Looks
import org.jetbrains.skia.Image
import java.awt.EventQueue
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock

/** The PC's own clip players: silent, looping, the picture only. Without an [engine] a still cover stays a still cover. */
object MediaClips : ClipPlayers {
    /** The app's, from its start on; null: none (not Windows). */
    @Volatile var engine: ClipEngine? = null

    /**
     * Brings a clip from its address into a file for as long as it plays (an artist's moving photo is never kept); false: it is not
     * to be had, and the still photo stays; a fault is thrown, and tried again. Only one file from Apple's own video hosts, and only
     * while Canvas is on, as on the phone: the page finds the file in Apple's playlist, and a playlist without one is not taken.
     */
    @Volatile var fetch: (url: String, to: File) -> Boolean = { url, to ->
        Looks.canvas != CanvasStore.Mode.OFF && AppleMotion.videoAllowed(url) && !url.substringBefore('?').endsWith(".m3u8") && when (CanvasStore.download(url, to, MotionStore.MAX_BYTES)) {
            CanvasStore.Fetched.OK -> true
            CanvasStore.Fetched.TOO_BIG -> false
            CanvasStore.Fetched.FAILED -> error("not fetched")
        }
    }

    override val needsSurface = true
    override fun make(): ClipPlayer = LoopingClip()

    /** Those that play, or would if they were not at [rest]. */
    internal val open = CopyOnWriteArraySet<Playing>()
    /** A song's own video plays ([com.oneuibook.siren.next.ytm.YtmPlayer], which is none of [open]). The window's thread. */
    var film = false
        set(v) { if (field != v) { field = v; asked() } }
    /** Whether one would move now: only then is it worth asking whether anybody sees it. */
    val wanted: Boolean get() = film || open.any { it.on }
    /** Told when [wanted] may have changed. */
    @Volatile var asked: () -> Unit = {}

    /** Why nobody can see them, for the report: they all stand still, whatever they were told. The first picture still comes. Null: somebody may. */
    @Volatile var unseen: String? = null
        set(w) { val was = rest; field = w; if (was != rest) open.forEach { it.stir() } }
    var rest: Boolean
        get() = unseen != null
        set(r) { unseen = if (r) "told to" else null }

    /**
     * Every picture is read anew from the nearest one that needs no other, as on the phone: reading the whole clip for some twenty
     * tiny pictures would take seconds.
     */
    override fun frames(file: File, everyMs: Long, w: Int, h: Int): List<IntArray>? = runCatching {
        val e = engine ?: return null
        val n = (e.facts(file).ms / everyMs).toInt().coerceIn(1, MAX_FRAMES)
        e.open(file).use { p ->
            List(n) { i ->
                p.seek(i * everyMs)
                check(p.next() >= 0)
                p.pixels(w, h)
            }
        }
    }.getOrNull()

    private fun ClipPictures.pixels(w: Int, h: Int): IntArray = org.jetbrains.skia.Data.makeUninitialized(w * h * 4).use {
        draw(it.writableData(), w * 4, w, h)
        IntArray(w * h).also { px -> ByteBuffer.wrap(it.bytes).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(px) }
    }

    // ---- for the report

    private val shown = AtomicLong()
    private val late = AtomicLong()
    private val worked = AtomicLong()
    private val made = AtomicLong()
    @Volatile private var most = 0L
    @Volatile private var last = ""

    internal fun took(nanos: Long, picture: String) { worked.addAndGet(nanos); made.incrementAndGet(); if (nanos > most) most = nanos; last = picture }
    internal fun wasShown(late: Boolean) { shown.incrementAndGet(); if (late) this.late.incrementAndGet() }

    /** How many pictures were shown since the start: none are while nothing moves. */
    val pictures: Long get() = shown.get()

    fun report(): String = ClipStats.line() + (if (engine == null) ", no decoder here" else "") + ", open ${open.size}, told to play ${open.count { it.on }}" + (unseen?.let { ", at rest: $it" } ?: "") +
        (if (made.get() == 0L) "" else ", $last, %.1f ms a picture (at most %.0f), ${made.get()} read, ${shown.get()} shown, ${late.get()} late".format(java.util.Locale.ROOT, worked.get() / made.get() / 1e6, most / 1e6))

    private const val MAX_FRAMES = 32
}

/** A clip's file; [own]: fetched for this one play, and gone after it. */
internal class Brought(val file: File, val own: Boolean)

/** One clip's player. All of it by the window's thread. */
private class LoopingClip : ClipPlayer {
    private var now: Playing? = null
    private var on = false
    private var target: ClipTarget? = null
    /** The last picture, while there is no surface to show it on. */
    private var kept: Image? = null

    override fun open(file: File, surface: Surface?, firstFrame: () -> Unit) = open(surface, firstFrame) { Brought(file, own = false) }

    override fun openUrl(url: String, surface: Surface?, firstFrame: () -> Unit) = open(surface, firstFrame) { engine ->
        val came = File.createTempFile("siren-clip", ".part")
        val bare = File.createTempFile("siren-clip", ".mp4")
        // (in one piece, so that it can begin again, and without its sound)
        var got = false
        try {
            if (MediaClips.fetch(url, came)) { engine.bare(came, bare); got = true }
        } finally { came.delete(); if (!got) bare.delete() }
        if (got) Brought(bare, own = true) else null
    }

    /** [bring]: gives the file, on the clip's own thread; null: there is nothing to play. */
    private fun open(surface: Surface?, firstFrame: () -> Unit, bring: (ClipEngine) -> Brought?) {
        release()
        val engine = MediaClips.engine ?: return
        ClipStats.opens++
        target = surface?.target
        now = Playing(engine, bring, on, target, firstFrame).also { MediaClips.open += it; it.start() }
        MediaClips.asked()
    }

    override fun play(on: Boolean) {
        this.on = on
        now?.let { it.on = on; MediaClips.asked() }
    }

    override val durationMs: Long get() = now?.length ?: 0L
    override val positionMs: Long get() = now?.at ?: 0L

    override fun attach(surface: Surface?) {
        val to = surface?.target
        if (to === target) return
        target?.take()?.let { kept?.close(); kept = it }
        target = to
        if (to != null) { kept?.let(to::show); kept = null; ClipStats.reattached++ }
        now?.target = to
    }

    override fun release() {
        now?.let { it.stop(); MediaClips.open -= it; MediaClips.asked() }
        now = null
        kept?.close(); kept = null
        target = null
    }
}

/**
 * A clip that plays: one thread reads its pictures, [AHEAD] of them before their time (going back to the beginning takes longer
 * than a picture lasts), the other shows each when it is due. Both stand still, and cost nothing, while it is paused.
 */
internal class Playing(private val engine: ClipEngine, private val bring: (ClipEngine) -> Brought?, on: Boolean, target: ClipTarget?, private val first: () -> Unit) {
    /** [after]: how long after the one before it is due. */
    private class Next(val image: Image, val at: Long, val after: Long)

    private val lock = ReentrantLock()
    private val moved = lock.newCondition()
    private val ahead = ArrayBlockingQueue<Next>(AHEAD)
    @Volatile private var gone = false
    @Volatile var length = 0L
        private set
    @Volatile var at = 0L
        private set

    @Volatile var on = on
        set(v) { field = v; stir() }
    @Volatile var target = target
        set(v) { field = v; stir() }

    private val reader = thread(start = false, isDaemon = true, name = "siren-clip", priority = Thread.NORM_PRIORITY - 1) { untilGone(::read) }
    private val shower = thread(start = false, isDaemon = true, name = "siren-clip-show") { untilGone(::show) }

    fun start() { reader.start(); shower.start() }
    fun stir() = lock.withLock { moved.signalAll() }

    fun stop() {
        gone = true
        reader.interrupt()
        shower.interrupt()
    }

    private fun untilGone(work: () -> Unit) {
        try { work() } catch (_: InterruptedException) { } finally {
            // (whichever of the two ends last lets go of what is left)
            if (gone) while (true) (ahead.poll() ?: break).image.close()
        }
    }

    private fun read() {
        for (again in 0..TRIES) {
            if (again > 0) { ClipStats.retries++; Thread.sleep(RETRY_MS) }
            try {
                val b = bring(engine) ?: return
                val file = b.file
                try {
                    if (gone) return
                    length = engine.facts(file).ms
                    engine.open(file).use(::round)
                } finally { if (b.own) file.delete() }
                return
            } catch (e: InterruptedException) {
                throw e
            } catch (e: Throwable) {
                if (gone) return
                ClipStats.errors++
                ClipStats.lastError = "${e.message ?: e.javaClass.simpleName}"
            }
        }
    }

    private fun round(p: ClipPictures) {
        var before = -1L
        var step = 33L
        var n = 0
        while (!gone) {
            val t0 = System.nanoTime()
            val at = p.next()
            if (at < 0) {
                check(n > 0) { "no pictures" }
                // (one picture: it stands)
                if (n == 1) return
                n = 0; before = -1L
                continue
            }
            if (before >= 0) step = (at - before).coerceIn(1L, LONGEST_MS)
            before = at
            n++
            val (w, h) = size(p)
            val image = p.image(w, h)
            MediaClips.took(System.nanoTime() - t0, "${p.w}x${p.h} as ${w}x$h")
            try { ahead.put(Next(image, at, step)) } catch (e: InterruptedException) { image.close(); throw e }
        }
    }

    /** As it stands on the screen, never larger than it is. */
    private fun size(p: ClipPictures): Pair<Int, Int> {
        val t = target
        return if (t == null || t.w <= 0 || t.h <= 0) p.w to p.h else minOf(t.w, p.w) to minOf(t.h, p.h)
    }

    private fun show() {
        var due = 0L
        var begun = false
        while (true) {
            val p = ahead.take()
            try {
                var stood = !begun
                lock.withLock { while (target == null || begun && (!on || MediaClips.rest)) { stood = true; moved.await() } }
                val now = System.nanoTime()
                due = if (stood) now else due + p.after * 1_000_000
                val behind = now - due
                // (far behind: from here on, not all of them in a hurry)
                if (behind > LATE_NANOS) due = now
                until(due)
                MediaClips.wasShown(!stood && behind > p.after * 1_000_000)
            } catch (e: InterruptedException) { p.image.close(); throw e }
            at = p.at
            target?.post(p.image) ?: p.image.close()
            if (!begun) { begun = true; EventQueue.invokeLater { if (!gone) first() } }
        }
    }

    /** (Windows counts a sleep in steps of 16 ms unless Java asks for better, which it does for all but whole tens of ms.) */
    private fun until(due: Long) {
        while (true) {
            val ms = (due - System.nanoTime()) / 1_000_000
            if (ms <= 0) return
            Thread.sleep(if (ms % 10 == 0L) ms - 1 else ms)
        }
    }

    private companion object {
        const val AHEAD = 3
        const val TRIES = 2
        const val RETRY_MS = 400L
        const val LONGEST_MS = 1000L
        const val LATE_NANOS = 100_000_000L
    }
}
