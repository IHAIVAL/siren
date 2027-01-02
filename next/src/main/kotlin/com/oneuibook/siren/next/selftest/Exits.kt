package com.oneuibook.siren.next.selftest

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * How the app last ended: crashes and freezes (ANR) for the self-test and feedback reports (Fable 0.0.13 b62 analysis,
 * fix 1, "무거워지고 가끔 튕김": Next kept no record of either, so a 13 s freeze could not be traced). Two sources: the
 * system's own list of the process's last exits ([ActivityManager.getHistoricalProcessExitReasons], with the main
 * thread's stack from an ANR's trace) and the stack of an uncaught exception, written down before the app goes
 * ([install]). The reports scrub what they send ([SelfTest.scrub]); addresses lose their queries here too.
 */
object Exits {
    private const val FILE = "crash.txt"
    private const val KEEP = 3
    private const val MAX_STACK = 40
    private const val SEP = "\n=====\n"

    /** Writes the stack of an uncaught exception down (the last [KEEP]), then lets the system's handler end the app. */
    @Volatile private var installed = false

    @JvmStatic fun install(c: Context) {
        if (installed) return
        installed = true
        val dir = File(c.filesDir, "selftest")
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { keep(dir, System.currentTimeMillis(), t.name, e) }
            before?.uncaughtException(t, e)
        }
    }

    internal fun keep(dir: File, at: Long, thread: String, e: Throwable) {
        val sw = StringWriter()
        e.printStackTrace(PrintWriter(sw))
        val entry = stamp(at) + " · thread " + thread + "\n" + sw.toString().lineSequence().take(MAX_STACK).joinToString("\n")
        dir.mkdirs()
        val f = File(dir, FILE)
        val old = if (f.isFile) f.readText().split(SEP).filter { it.isNotBlank() } else emptyList()
        f.writeText((old + entry).takeLast(KEEP).joinToString(SEP))
    }

    /** The stacks [install] wrote down, newest first. */
    internal fun kept(dir: File): List<String> {
        val f = File(dir, FILE)
        return if (f.isFile) f.readText().split(SEP).filter { it.isNotBlank() }.reversed() else emptyList()
    }

    /** One exit as the system gave it. */
    class Exit(val at: Long, val reason: Int, val description: String?, val importance: Int, val pssKb: Long, val trace: String?)

    /** The system's last [n] exits of this app's process (none on an old system or if it refuses). */
    fun system(c: Context, n: Int = 5): List<Exit> = runCatching {
        val am = c.getSystemService(ActivityManager::class.java) ?: return emptyList()
        // (not the graphics check's own process: what becomes of it is in the frame record)
        am.getHistoricalProcessExitReasons(c.packageName, 0, 3 * n).filter { !it.processName.orEmpty().endsWith(com.oneuibook.siren.next.ci.GraphicsCheck.PROCESS) }.take(n).map { x ->
            val trace = if (x.reason == ApplicationExitInfo.REASON_ANR)
                runCatching { x.traceInputStream?.bufferedReader()?.use { r -> r.readText().take(200_000) } }.getOrNull() else null
            // (the test app's sleep mode ends its process: the exit says so)
            val asleep = x.processStateSummary?.let { String(it) } == com.oneuibook.siren.next.rest.Dormant.SUMMARY
            Exit(x.timestamp, x.reason, if (asleep) "went to sleep (test app, not used)" else x.description, x.importance, x.pss, trace)
        }
    }.getOrDefault(emptyList())

    fun reasonName(r: Int): String = when (r) {
        ApplicationExitInfo.REASON_ANR -> "ANR (not responding)"
        ApplicationExitInfo.REASON_CRASH -> "crash"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "native crash"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "low memory"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "too much resource use"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "start failed"
        ApplicationExitInfo.REASON_SIGNALED -> "killed by signal"
        ApplicationExitInfo.REASON_EXIT_SELF -> "exited itself"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "closed by the user"
        ApplicationExitInfo.REASON_USER_STOPPED -> "stopped by the user"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "permission changed"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "dependency died"
        ApplicationExitInfo.REASON_OTHER -> "other (system)"
        ApplicationExitInfo.REASON_FREEZER -> "frozen by the system"
        else -> "unknown ($r)"
    }

    /** A crash, a native crash or a freeze: what the report flags. */
    fun bad(r: Int) = r == ApplicationExitInfo.REASON_ANR || r == ApplicationExitInfo.REASON_CRASH || r == ApplicationExitInfo.REASON_CRASH_NATIVE

    /**
     * The main thread's stack in an ANR trace (the "main" thread's block, at most [max] lines): where the app stood
     * when it stopped answering.
     */
    fun mainStack(trace: String, max: Int = MAX_STACK): String? {
        val lines = trace.lines()
        val start = lines.indexOfFirst { it.startsWith("\"main\"") }
        if (start < 0) return null
        val out = ArrayList<String>()
        for (i in start until lines.size) {
            val l = lines[i]
            if (i > start && l.isBlank()) break
            out += l
            if (out.size >= max) break
        }
        return out.joinToString("\n")
    }

    /** Addresses keep their host and path, not their query (it can carry ids and tokens). */
    fun noQueries(s: String): String = Regex("(https?://[^\\s?#\"']+)[?#][^\\s\"']*").replace(s) { it.groupValues[1] + "?‹…›" }

    /** The report's text: the system's exits, newest first, then the stacks written down. Scrubbed by the caller. */
    fun text(exits: List<Exit>, stacks: List<String>): String {
        val sb = StringBuilder()
        if (exits.isEmpty()) sb.append("system: no exits recorded\n")
        for (x in exits) {
            sb.append(stamp(x.at)).append(" · ").append(reasonName(x.reason))
            if (x.importance > 0) sb.append(" · importance ").append(x.importance)
            if (x.pssKb > 0) sb.append(" · ").append(x.pssKb / 1024).append(" MB")
            x.description?.takeIf { it.isNotBlank() }?.let { sb.append(" · ").append(it.take(300)) }
            sb.append('\n')
            x.trace?.let { mainStack(it) }?.let { sb.append(it.prependIndent("    ")).append('\n') }
        }
        if (stacks.isNotEmpty()) {
            sb.append("\nuncaught exceptions (newest first):\n")
            for (s in stacks) sb.append(s.prependIndent("    ")).append("\n\n")
        }
        return noQueries(sb.toString().trimEnd())
    }

    /** One line: how many crashes and freezes in the last day. */
    fun summary(exits: List<Exit>, now: Long): String {
        val day = exits.filter { now - it.at < 24 * 3600_000L }
        val crashes = day.count { it.reason == ApplicationExitInfo.REASON_CRASH || it.reason == ApplicationExitInfo.REASON_CRASH_NATIVE }
        val anrs = day.count { it.reason == ApplicationExitInfo.REASON_ANR }
        return "last 24 h: $crashes crash(es), $anrs freeze(s) (ANR)" + (exits.firstOrNull()?.let { " · last exit " + stamp(it.at) + " " + reasonName(it.reason) } ?: "")
    }

    private fun stamp(t: Long) = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date(t))
}
