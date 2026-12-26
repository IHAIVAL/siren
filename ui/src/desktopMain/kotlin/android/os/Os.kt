package android.os

import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.swing.SwingUtilities

/** Android's clocks: milliseconds that only go forward (from when the app started, here). */
object SystemClock {
    private val t0 = System.nanoTime()
    @JvmStatic fun elapsedRealtime(): Long = (System.nanoTime() - t0) / 1_000_000L
    @JvmStatic fun uptimeMillis(): Long = elapsedRealtime()
}

/** Android's Looper, as far as naming the window's own thread goes (on the PC, the one Compose draws the window on). */
class Looper private constructor() {
    companion object {
        private val main = Looper()
        @JvmStatic fun getMainLooper(): Looper = main
        /** The window's thread, or null on any other (none has a loop of its own). */
        @JvmStatic fun myLooper(): Looper? = if (SwingUtilities.isEventDispatchThread()) main else null
    }
}

/** Android's Handler for the window's thread: work handed to it, now or later. */
class Handler(@Suppress("UNUSED_PARAMETER") looper: Looper) {
    private class Job(val run: Runnable) { @Volatile var off = false }
    private val waiting = HashSet<Job>()

    fun post(r: Runnable): Boolean = postDelayed(r, 0)

    fun postDelayed(r: Runnable, delayMs: Long): Boolean {
        val j = Job(r)
        synchronized(waiting) { waiting += j }
        if (delayMs <= 0) SwingUtilities.invokeLater { run(j) }
        else timer.schedule({ SwingUtilities.invokeLater { run(j) } }, delayMs, TimeUnit.MILLISECONDS)
        return true
    }

    fun removeCallbacks(r: Runnable) = synchronized(waiting) { waiting.removeAll { j -> (j.run === r).also { if (it) j.off = true } }; Unit }

    private fun run(j: Job) {
        synchronized(waiting) { waiting -= j }
        if (!j.off) j.run.run()
    }

    private companion object {
        val timer = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "siren-later").apply { isDaemon = true } }
    }
}

/** Android's thread priorities: Java's own are not Windows' (they hardly tell there), so a thread stays as it is. */
object Process {
    const val THREAD_PRIORITY_DISPLAY = -4
    const val THREAD_PRIORITY_BACKGROUND = 10
    @Suppress("UNUSED_PARAMETER") @JvmStatic fun setThreadPriority(priority: Int) {}
}

/** [SDK_INT]: Skia and Compose here do all the newest Android does. */
object Build {
    object VERSION { @JvmField val SDK_INT: Int = 36 }
    object VERSION_CODES { const val UPSIDE_DOWN_CAKE = 34; const val BAKLAVA = 36 }
}

/** Whether the computer saves power: not asked yet, so it never does. */
class PowerManager private constructor() { val isPowerSaveMode: Boolean get() = false }
