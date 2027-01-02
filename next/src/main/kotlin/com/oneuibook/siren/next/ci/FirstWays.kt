package com.oneuibook.siren.next.ci

import android.content.Context
import android.os.Handler
import com.oneuibook.siren.next.GraphicsRoom
import com.oneuibook.siren.next.look.Moving
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * docs/FULL_SPEC_PLAN.md F2: what [GraphicsRoom]'s empty frame is for is the first time something large is drawn, which a process has
 * once: the player's first opening, and the window's first change to another size (a fold or an unfold). Of each start the slowest
 * frame of both, the graphics' memory after them and how it stood with the empty frame are kept in a file, the last [KEEP] starts,
 * and go with the frame record: numbers only. With [GraphicsRoom.turns] on every other start leaves the frame out, so one record
 * has both kinds beside each other.
 *
 * Test builds only, as the record itself. The diagnoses' own openings are none of it, and a start whose first was one has none.
 */
internal object FirstWays {
    private const val FILE = "first-ways.txt"
    private const val KEEP = 10
    /** A window of another size is told in the frame that lays it out: from a little before, and for as long as the pages come anew. */
    private const val BEFORE_NS = 100_000_000L
    private const val WINDOW_NS = 1_500_000_000L
    /** An opening's first frame was due before it was asked for. */
    private const val FRAME_NS = 17_000_000L
    /** A frame is told a few frames after it is shown. */
    private const val TOLD_MS = 500L
    /** So much larger or smaller is another display; less is a bar or a turn of the phone. */
    private const val OTHER = 1.25

    private var file: File? = null
    private var own: Handler? = null
    private var stamp = ""
    private var before = emptyList<String>()
    private val parts = ArrayList<String>()
    private var openedOnce = false
    private var changedOnce = false
    private var size: GraphicsRoom.Size? = null

    /** From the first window on; [h]: the record's own thread. */
    fun start(c: Context, h: Handler) {
        val f = File(c.filesDir, FILE)
        synchronized(this) {
            if (own != null) return
            own = h
            stamp = SimpleDateFormat("MM-dd HH:mm", Locale.US).format(Date())
        }
        h.post { synchronized(this) { file = f; before = runCatching { f.readLines().filter { it.isNotBlank() } }.getOrDefault(emptyList()).takeLast(KEEP - 1) } }
    }

    /** The player came up from [from] to [to] (System.nanoTime); not [seen]: a diagnosis did it, so there is no first one to tell. */
    fun opened(from: Long, to: Long, seen: Boolean) {
        synchronized(this) { if (openedOnce || own == null) return; openedOnce = true }
        if (seen) look("player open", from - FRAME_NS, to, 0L)
    }

    /** The app's window is laid out this large. */
    fun window(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val now = GraphicsRoom.Size(w, h)
        val was: GraphicsRoom.Size
        synchronized(this) {
            val s = size
            if (s == null) { size = now; return }
            if (changedOnce || own == null || maxOf(now.area, s.area) < OTHER * minOf(now.area, s.area)) return
            changedOnce = true; was = s
        }
        val at = System.nanoTime()
        look("window $was → $now", at - BEFORE_NS, at + WINDOW_NS, WINDOW_NS / 1_000_000L)
    }

    private fun look(what: String, from: Long, to: Long, overMs: Long) {
        val h = synchronized(this) { own } ?: return
        val room = GraphicsRoom.state
        h.postDelayed({
            val frames = FrameStats.between(from, to)
            // (the memory is read at a rest only, as all of it: it walks the whole process)
            Moving.atRest { PhoneMemory.ask { m -> keep(told(what, frames, m?.graphics ?: -1, room)) } }
        }, overMs + TOLD_MS)
    }

    /** "player open: slowest 48.0 ms of 42 frames, graphics 120 MB, room drawn". */
    internal fun told(what: String, frames: List<LongArray>, graphics: Int, room: String): String =
        "$what: " + (if (frames.isEmpty()) "no frames" else String.format(Locale.US, "slowest %.1f ms of %d frames", frames.maxOf { it[9] } / 1e6, frames.size)) +
            (if (graphics < 0) "" else ", graphics $graphics MB") + ", room $room"

    /** (on the record's own thread) */
    internal fun keep(part: String) = synchronized(this) {
        parts += part
        runCatching { file?.writeText((before + now()).joinToString("\n", postfix = "\n")) }
        Unit
    }

    private fun now() = stamp + " " + parts.joinToString(" | ")

    /** The starts kept, the newest last; "" with none. */
    fun lines(): String = synchronized(this) {
        val all = before + if (parts.isEmpty()) emptyList() else listOf(now())
        if (all.isEmpty()) "" else all.joinToString("\n", prefix = "first ways of the last starts${if (GraphicsRoom.turns) " (the room by turns)" else ""}:\n", postfix = "\n") { "  $it" }
    }

    internal fun clearForTest() = synchronized(this) { file = null; own = null; stamp = ""; before = emptyList(); parts.clear(); openedOnce = false; changedOnce = false; size = null }
}
