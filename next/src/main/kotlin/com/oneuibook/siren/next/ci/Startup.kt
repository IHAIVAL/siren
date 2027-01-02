package com.oneuibook.siren.next.ci

import android.content.Context
import android.os.SystemClock
import java.io.File

/**
 * Speed plan S0-3: how long the app takes to come up, in every build. From the process start (the system's own time
 * for it) to the first frame drawn, to the first home row drawn (from kept answers) and the first fresh one: cold
 * starts, whose last [KEEP] are kept in a file for the self test. Where the process was there already (the app was closed by
 * Back or the system took its window, or a service had begun it), it is a warm one: from the activity's making to its first
 * frame and first home row, told for this process only. An activity made anew while the app is in front is neither.
 */
object Startup {
    private const val FILE = "startup.txt"
    private const val KEEP = 5

    @Volatile private var processStart = 0L
    @Volatile var firstFrameMs = -1L
        private set
    @Volatile var homeRowMs = -1L
        private set
    @Volatile var freshRowMs = -1L
        private set
    @Volatile private var cold = false
    /** The application's own beginning; an activity later than [OWN_MS] after it is not what the process was begun for. */
    @Volatile private var appAt = 0L
    private const val OWN_MS = 5_000L
    /** When the warm start that goes on now began (0: none), its frame told or not; the first frames and home rows of all of this process, ms. */
    @Volatile private var warmAt = 0L
    @Volatile private var warmDrawn = false
    /** There was a warm one: what a home shows from then on is not the cold start's any more. */
    @Volatile private var warmed = false
    private val warmFrames = ArrayList<Long>(); private val warmRows = ArrayList<Long>()
    @Volatile private var changing = false
    @Volatile private var dir: File? = null
    @Volatile private var written = false

    /** The application starts (SirenApp.onCreate). */
    @JvmStatic fun processStarted(c: Context) {
        processStart = runCatching { android.os.Process.getStartUptimeMillis() }.getOrNull()?.takeIf { it > 0L } ?: SystemClock.uptimeMillis()
        dir = c.filesDir
        appAt = SystemClock.uptimeMillis()
    }

    /** An activity is created: the first of its process at the process' own beginning is a cold start, one later on a warm one. */
    @JvmStatic fun activityCreated() {
        val anew = changing
        changing = false
        if (processStart == 0L || anew) return
        val now = SystemClock.uptimeMillis()
        if (cold || now - appAt > OWN_MS) { if (cold) write(); warmAt = now; warmDrawn = false; warmed = true } else cold = true
    }

    /** The activity is gone; [anew]: Android makes it again at once, which is no start. */
    @JvmStatic fun activityGone(anew: Boolean) { changing = anew; warmAt = 0L }

    private fun since(): Long = SystemClock.uptimeMillis() - processStart

    @JvmStatic fun firstFrame() {
        if (warmAt != 0L) { if (!warmDrawn) { warmDrawn = true; synchronized(warmFrames) { warmFrames += SystemClock.uptimeMillis() - warmAt } }; return }
        if (!cold || firstFrameMs >= 0) return
        firstFrameMs = since()
    }

    /** A home row was drawn with covers in it; [fresh]: from Spotify now, not a kept answer. */
    @JvmStatic fun homeRow(fresh: Boolean) {
        if (warmAt != 0L) { synchronized(warmFrames) { warmRows += SystemClock.uptimeMillis() - warmAt }; warmAt = 0L; return }
        if (!cold || warmed) return
        if (homeRowMs < 0) homeRowMs = since()
        if (fresh && freshRowMs < 0) { freshRowMs = since(); write() }
        // (a home that never gets a fresh row in its first minute is written with what it had)
        else if (!written && since() > 60_000) write()
    }

    /** "warm starts: 3, first frame median 0.21 s, worst 0.40 s; home row median 0.25 s, worst 0.52 s"; "" with none. */
    private fun warmLine(): String = synchronized(warmFrames) {
        fun of(l: List<Long>) = if (l.isEmpty()) "-" else "median ${ms(l.sorted()[(l.size - 1) / 2])}, worst ${ms(l.max())}"
        if (warmFrames.isEmpty()) "" else "warm starts: ${warmFrames.size}, first frame ${of(warmFrames)}; home row ${of(warmRows)}"
    }

    /** For the frame record: this process's start, and its warm ones. */
    @JvmStatic fun recordLine(): String = (if (cold) "cold start: " + line() else "cold start: not seen, the process was there before the window") + warmLine().let { if (it.isEmpty()) "" else "; $it" } + "\n"

    private fun line(): String = "first frame ${ms(firstFrameMs)}, home row ${ms(homeRowMs)}, fresh row ${ms(freshRowMs)}"

    private fun ms(v: Long) = if (v < 0) "-" else String.format(java.util.Locale.US, "%.2f s", v / 1000.0)

    private fun write() {
        if (written) return
        written = true
        val d = dir ?: return
        Thread {
            runCatching {
                val f = File(d, FILE)
                val old = if (f.isFile) f.readLines().filter { it.isNotBlank() } else emptyList()
                val stamp = java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.US).format(java.util.Date())
                f.writeText((old + "$stamp ${line()}").takeLast(KEEP).joinToString("\n") + "\n")
            }
        }.start()
    }

    /** One line for the self test's list: this process's start, or the last kept one. */
    @JvmStatic fun shortLine(c: Context): String =
        if (cold && firstFrameMs >= 0) "start: " + line() else kept(c).lastOrNull()?.let { "last start: " + it.substringAfter(' ').substringAfter(' ') } ?: "start: not measured"

    /** The starts kept (newest last). */
    @JvmStatic fun kept(c: Context): List<String> =
        runCatching { File(c.filesDir, FILE).takeIf { it.isFile }?.readLines()?.filter { it.isNotBlank() } }.getOrNull().orEmpty()

    @JvmStatic fun text(c: Context): String {
        val sb = StringBuilder()
        sb.append(if (cold) "this start: " + line() else "this process: the app was already running").append('\n')
        warmLine().let { if (it.isNotEmpty()) sb.append(it).append('\n') }
        val k = kept(c)
        if (k.isNotEmpty()) sb.append("last starts:\n").append(k.joinToString("\n") { "  $it" }).append('\n')
        return sb.toString()
    }

    internal fun clearForTest() {
        processStart = 0L; appAt = 0L; firstFrameMs = -1L; homeRowMs = -1L; freshRowMs = -1L; cold = false; written = false; dir = null; changing = false; warmAt = 0L; warmDrawn = false; warmed = false
        synchronized(warmFrames) { warmFrames.clear(); warmRows.clear() }
    }
}
