package com.oneuibook.siren.next.ci

import android.app.Activity
import android.app.Service
import android.content.ComponentName
import android.content.Intent
import android.os.Binder
import android.os.Bundle
import android.os.Debug
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.Process
import com.oneuibook.siren.next.MainActivity
import java.io.File
import kotlin.concurrent.thread

/** core/siren-gpu, by plain numbers: an open file's, and what [open] gave (0: it failed). */
internal object GpuNative {
    external fun open(fd: Int): Long
    external fun allocate(fd: Int, opened: Long)
    external fun close(fd: Int, opened: Long)
}

/**
 * The second half of [GraphicsCheck], in the process ":gpu" of the test builds: Vulkan opened, its memory asked for, closed and opened
 * once more (the first time brings the driver in, the second is what it costs beside one that is there). Every line is in the file
 * before the next step begins. Nothing is drawn.
 */
class GpuProbeService : Service() {
    override fun onBind(i: Intent?): IBinder {
        val f = File(cacheDir, GraphicsCheck.PROBE)
        // (started again by the system after a driver ended it: once is enough)
        if (runCatching { f.readText() }.getOrNull() == GraphicsCheck.STARTED + "\n") thread(name = "siren-gpu") { runCatching { run(f) }.onFailure { e -> f.appendText("failed: ${e.javaClass.simpleName}\n${GraphicsCheck.ENDED}\n") } }
        return Binder()
    }

    /** Nobody asks any more: the driver goes with the process. */
    override fun onDestroy() { super.onDestroy(); Process.killProcess(Process.myPid()) }

    internal fun run(f: File, load: () -> Unit = { System.loadLibrary("siren_gpu") }) {
        f.appendText("pid ${Process.myPid()}\n")
        f.appendText("begin our own library\n")
        load()
        f.appendText("our own library: there\n")
        ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_APPEND).use { to ->
            for (first in listOf(true, false)) {
                f.appendText(if (first) "the first time, ${memory()}\n" else "once more, ${memory()}\n")
                val opened = GpuNative.open(to.fd)
                if (opened == 0L) break
                if (Ci.on && File(cacheDir, GraphicsCheck.DIE).exists()) {
                    Process.sendSignal(Process.myPid(), SEGV)
                    // (the signal is the main thread's: this one would go on to its end while the system still writes the crash down)
                    Thread.sleep(Long.MAX_VALUE)
                }
                f.appendText("while open: ${memory()}\n")
                if (first) { GpuNative.allocate(to.fd, opened); f.appendText("after the memory: ${memory()}\n") }
                GpuNative.close(to.fd, opened)
            }
            f.appendText("at the end: ${memory()}\n${GraphicsCheck.ENDED}\n")
        }
    }

    private companion object { const val SEGV = 11 }

    /** "graphics 12.0 MB, all 41.3 MB": this process's own. */
    private fun memory(): String {
        val m = Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }
        fun mb(what: String) = m.getMemoryStat(what)?.toIntOrNull()?.let { String.format(java.util.Locale.US, "%.1f MB", it / 1024f) } ?: "not told"
        return "graphics ${mb("summary.graphics")}, all ${mb("summary.total-pss")}"
    }
}

/** Ends the app's own process (its number is "pid") and opens the app again: a process cannot do both for itself. */
class AgainActivity : Activity() {
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        val h = Handler(Looper.getMainLooper())
        if (s != null) { finish(); return }
        intent.getIntExtra("pid", 0).takeIf { it > 0 && it != Process.myPid() }?.let { Process.killProcess(it) }
        h.postDelayed({
            startActivity(Intent.makeRestartActivityTask(ComponentName(this, MainActivity::class.java)))
            finish()
            // (the probe is to find this process as begun)
            h.postDelayed({ Process.killProcess(Process.myPid()) }, GONE_MS)
        }, WAIT_MS)
    }

    private companion object { const val WAIT_MS = 400L; const val GONE_MS = 1_500L }
}
