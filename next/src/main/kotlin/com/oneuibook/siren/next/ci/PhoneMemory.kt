package com.oneuibook.siren.next.ci

import android.app.ActivityManager
import android.content.Context
import android.os.Debug
import android.os.Handler
import java.util.Locale

/**
 * docs/STUTTER_ROUND5_PLAN.md W0-3 and W0-8: how much memory the phone had left, and what the app's own graphics took, as a frame
 * record began and as it ended, and round the movements. Whether the layers of the lyrics' way are given memory anew each time was
 * one of three guesses nothing in the record could tell apart.
 *
 * The graphics' figure walks the whole process ([Debug.getMemoryInfo], tens of ms), so it is asked off the screen's thread and
 * at a rest only, [REST_MS] after a movement and not more often than every [APART_MS]: never while something moves.
 */
internal object PhoneMemory {
    private const val REST_MS = 400L
    private const val APART_MS = 10_000L
    private var app: Context? = null
    private var own: Handler? = null
    private var askedAt = 0L
    /** What was read as the record began, last, and the most graphics seen; MB. */
    @Volatile private var first: Now? = null
    @Volatile private var last: Now? = null
    @Volatile private var most = 0

    class Now(/** The app's graphics, MB (-1: not told). */ val graphics: Int, /** What the phone has left for apps, MB. */ val free: Int, val low: Boolean) {
        override fun toString() = (if (graphics < 0) "graphics not told" else "graphics $graphics MB") + String.format(Locale.US, ", free %.1f GB", free / 1024f) + (if (low) " (LOW)" else "")
    }

    /** From the first window on; read on [h]'s thread, the record's own. */
    fun start(c: Context, h: Handler) {
        if (app != null) return
        app = c.applicationContext; own = h
        h.postDelayed({ read() }, 3_000L)
    }

    /** Read here and now (not on the screen's thread). */
    fun read(): Now? {
        val c = app ?: return null
        return runCatching {
            val m = Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }
            val all = ActivityManager.MemoryInfo().also { c.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
            Now(m.getMemoryStat("summary.graphics")?.toIntOrNull()?.let { it / 1024 } ?: -1, (all.availMem shr 20).toInt(), all.lowMemory)
        }.getOrNull()?.also(::told)
    }

    /** Read on the record's own thread; [to] is told there, null when it cannot be read. */
    fun ask(to: (Now?) -> Unit) { val h = own; if (h == null) to(null) else h.post { to(read()) } }

    internal fun told(n: Now) { if (first == null) first = n; last = n; if (n.graphics > most) most = n.graphics }

    /** A movement has ended ([moving] says whether another is on by then): read once it rests. */
    fun rested(moving: () -> Boolean) {
        val h = own ?: return
        val now = System.nanoTime() / 1_000_000L
        if (now - askedAt < APART_MS) return
        askedAt = now
        h.postDelayed({ if (moving()) askedAt = 0L else read() }, REST_MS)
    }

    /** "memory: graphics 212 MB, free 5.1 GB → graphics 240 MB, free 4.9 GB; most graphics 251 MB". */
    fun line(): String {
        val a = first ?: return "memory: not read\n"
        val b = last ?: a
        return "memory: $a" + (if (b === a) "" else " → $b") + (if (most > 0) "; most graphics $most MB" else "") + "\n"
    }

    /** A new record begins with what was read last, and reads anew. */
    fun reset() { first = last; most = last?.graphics ?: 0; own?.post { read() } }

    internal fun clearForTest() { app = null; own = null; first = null; last = null; most = 0; askedAt = 0L }
}
