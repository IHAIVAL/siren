package com.oneuibook.siren.next.ci

import android.content.Context
import android.os.SystemClock
import java.io.File

/**
 * Speed plan S0-3: how long the app takes to come up, in every build. From the process start (the system's own time
 * for it) to the first frame drawn, to the first home row drawn (from kept answers) and the first fresh one. Cold
 * starts only (the first activity of a process); the last [KEEP] are kept in a file for the self test.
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
    @Volatile private var dir: File? = null
    @Volatile private var written = false

    /** The application starts (SirenApp.onCreate). */
    @JvmStatic fun processStarted(c: Context) {
        processStart = runCatching { android.os.Process.getStartUptimeMillis() }.getOrDefault(SystemClock.uptimeMillis())
        dir = c.filesDir
    }

    /** The first activity of the process is created: this start is counted (a later one in the same process is not). */
    @JvmStatic fun activityCreated() {
        if (processStart == 0L || firstFrameMs >= 0) return
        cold = true
    }

    private fun since(): Long = SystemClock.uptimeMillis() - processStart

    @JvmStatic fun firstFrame() {
        if (!cold || firstFrameMs >= 0) return
        firstFrameMs = since()
    }

    /** A home row was drawn with covers in it; [fresh]: from Spotify now, not a kept answer. */
    @JvmStatic fun homeRow(fresh: Boolean) {
        if (!cold) return
        if (homeRowMs < 0) homeRowMs = since()
        if (fresh && freshRowMs < 0) { freshRowMs = since(); write() }
        // (a home that never gets a fresh row in its first minute is written with what it had)
        else if (!written && since() > 60_000) write()
    }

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
        val k = kept(c)
        if (k.isNotEmpty()) sb.append("last starts:\n").append(k.joinToString("\n") { "  $it" }).append('\n')
        return sb.toString()
    }
}
