package com.oneuibook.siren.next.ci

import android.os.Looper
import android.view.Choreographer
import java.util.concurrent.locks.LockSupport

/**
 * docs/STUTTER_ROUND4_PLAN.md V0-4: what the main thread was at where a frame did not come, read by the app itself. Android's own
 * stack sample ([LyricsProbe.sample]) was refused twice by the phone's limit, and the record's sections name only what was
 * thought of before.
 *
 * Test builds only, and only about a movement: from the moment something is asked for until [WATCH_NS] after the last of it
 * ([watch]). Meanwhile the main thread leaves a mark at every refresh ([beat]); a thread of its own sleeps until one is overdue
 * and then reads the main thread's stack every [STEP_NS] until it comes. A frame in time costs the mark and nothing else.
 * What is kept is names of code: nothing of the song or the user. The RenderThread has no such stack.
 */
internal object MainStacks {
    /** A gap between two marks from this on is told of: about four refreshes at 120 Hz. */
    private const val KEEP_NS = 33_000_000L
    private const val STEP_NS = 3_000_000L
    private const val WATCH_NS = 1_000_000_000L
    /** The longest gaps kept of one kind of movement, how many stacks of one gap, and how many kinds of stack are told of it. */
    private const val EACH = 3
    private const val STACKS = 64
    private const val KINDS = 4

    /** One gap: how long, where it was ([FrameStats.placeOf]), what the stacks came to, and how Widevine was held if it was in that ([widevine]). */
    internal class Gap(val ns: Long, val where: String, val stacks: Int, val kinds: List<Pair<String, Int>>, val widevine: String? = null)

    private var main: Thread? = null
    private var thread: Thread? = null
    @Volatile private var every = 8_333_333L
    @Volatile private var on = false
    /** The last mark, System.nanoTime. */
    @Volatile private var last = 0L
    private var until = 0L
    /** The stacks since [last]. */
    private val got = ArrayList<Array<StackTraceElement>>()
    /** [widevine] at the first of them that has it; guarded by [got]. */
    private var drm: String? = null
    private val kept = LinkedHashMap<String, MutableList<Gap>>()

    /** From the first window on (main thread); [hz]: its refreshes a second. */
    fun start(hz: Float) {
        if (hz > 1f) every = (1e9 / hz).toLong()
        if (thread != null) return
        main = Looper.getMainLooper().thread
        thread = Thread({ look() }, "siren-stacks").apply { isDaemon = true; start() }
    }

    /** Something is asked for, moves, or has just ended (main thread). */
    fun watch() {
        val t = thread ?: return
        if (Thread.currentThread() !== main) return
        val now = System.nanoTime()
        until = now + WATCH_NS
        if (on) return
        last = now; on = true
        Choreographer.getInstance().postFrameCallback(beat)
        LockSupport.unpark(t)
    }

    private val beat = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            val now = System.nanoTime()
            val was = last
            last = now
            var held: String? = null
            val stacks = synchronized(got) { held = drm; drm = null; if (got.isEmpty()) null else got.toList().also { got.clear() } }
            if (stacks != null && now - was >= KEEP_NS) came(was, now, stacks, held)
            if (now < until) Choreographer.getInstance().postFrameCallback(this) else on = false
        }
    }

    private fun look() {
        while (true) {
            if (!on) { LockSupport.park(this); continue }
            val from = last
            val late = from + every * 3 / 2 - System.nanoTime()
            if (late > 0) { LockSupport.parkNanos(this, late); continue }
            val stack = main?.stackTrace ?: return
            // (the mark may have come while it was read: it is of the next stretch then)
            synchronized(got) { if (last == from && got.size < STACKS) { got += stack; if (drm == null) drm = widevine(stack) } }
            LockSupport.parkNanos(this, STEP_NS)
        }
    }

    /**
     * How the app holds Widevine now ([com.oneuibook.siren.next.spotify.WidevineHold.now], a note that is only read), where
     * [stack] is in Android's DRM; else null. Asked as the stack is read: by the end of the gap the hold may have come.
     */
    internal fun widevine(stack: Array<StackTraceElement>): String? =
        if (stack.any { "MediaDrm" in it.className }) "Widevine " + com.oneuibook.siren.next.spotify.WidevineHold.now else null

    internal fun came(from: Long, to: Long, stacks: List<Array<StackTraceElement>>, widevine: String? = null) {
        val (name, where) = FrameStats.placeOf(from, to)
        val gap = Gap(to - from, where, stacks.size, kinds(stacks), widevine)
        synchronized(kept) {
            val l = kept.getOrPut(name) { ArrayList() }
            l += gap; l.sortByDescending { it.ns }
            while (l.size > EACH) l.removeAt(l.size - 1)
        }
    }

    /** What [stacks] were at, the most often first: "compose: QueueRowsKt.Queue < PlayerScreenKt.PanelsPart (in LayoutNode.detach)" and how many. */
    internal fun kinds(stacks: List<Array<StackTraceElement>>): List<Pair<String, Int>> =
        stacks.groupBy(::told).map { (k, l) -> k + " (in " + l.groupingBy { it.firstOrNull()?.let(::short) ?: "?" }.eachCount().maxBy { it.value }.key + ")" to l.size }
            .sortedByDescending { it.second }.take(KINDS)

    private fun told(stack: Array<StackTraceElement>): String {
        val ours = stack.filter { it.className.startsWith("com.oneuibook.") || it.className.startsWith("com.mocharealm.") }
        val names = ours.ifEmpty { stack.filterNot { it.className.startsWith("java.") || it.className.startsWith("dalvik.") || it.className.startsWith("libcore.") }.toList() }
            .map(::short).distinct().take(3)
        return phase(stack) + ": " + names.joinToString(" < ").ifEmpty { "-" }
    }

    /** What part of a frame, or of the time between two, [stack] (the innermost first) is in: the innermost one named. */
    private fun phase(stack: Array<StackTraceElement>): String {
        for (e in stack) when (e.methodName) {
            "nativePollOnce" -> return "waits for work"
            "nSyncAndDrawFrame", "syncAndDrawFrame" -> return "waits for the RenderThread"
            "applyChanges", "applyChangesInLocked" -> return "apply"
            "performRecompose", "composeInitial", "recompose" -> return "compose"
            "measureAndLayout", "performMeasure", "performLayout" -> return "layout"
            "updateRootDisplayList", "updateDisplayListIfDirty", "dispatchDraw" -> return "draw"
            "performTrampolineDispatch" -> return "coroutine"
            "dispatchTouchEvent", "dispatchInputEvent" -> return "input"
            "sendApplyNotifications" -> return "notices"
        }
        return "other"
    }

    private fun short(e: StackTraceElement) = e.className.substringAfterLast('.') + "." + e.methodName

    fun lines(reset: Boolean = false): String = synchronized(kept) {
        val sb = StringBuilder("main thread where frames did not come (the app's own stacks, every ${STEP_NS / 1_000_000} ms, gaps from ${KEEP_NS / 1_000_000} ms on): ")
        if (kept.isEmpty()) sb.append(if (thread == null) "not watched\n" else "none\n") else sb.append('\n')
        for (l in kept.values) for (g in l) {
            sb.append("  ").append(g.ns / 1_000_000).append(" ms ").append(g.where).append(", ").append(g.stacks).append(" stacks").append(g.widevine?.let { ", $it" } ?: "").append('\n')
            for ((k, n) in g.kinds) sb.append("    ").append(n).append("x ").append(k).append('\n')
        }
        if (reset) kept.clear()
        sb.toString()
    }
}
