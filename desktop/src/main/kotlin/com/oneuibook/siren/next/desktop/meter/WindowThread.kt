package com.oneuibook.siren.next.desktop.meter

import java.awt.AWTEvent
import java.awt.EventQueue
import java.awt.event.InputEvent
import java.awt.event.MouseEvent
import java.awt.event.MouseWheelEvent
import java.util.concurrent.locks.LockSupport

/**
 * What the window's thread does with its time. Everything the user sees and presses goes through that one thread: while it is at
 * something long, nothing moves. Each event it handles is timed ([event]), each frame split into its parts for [frames], and when
 * it stays at one event for long, a second thread looks every [LOOK] ms at where it is: the places come into the report by their names
 * in the code, with nothing of what they worked on.
 */
class WindowThread(private val frames: FrameMeter, private val now: () -> Long = System::nanoTime) {
    // ---- the window's thread only
    private var depth = 0
    /** Work done since the thread was last free, not yet put to a frame. */
    private var busy = 0L
    private var slice = 0L
    private var lastEnd = 0L
    /** The event waited for others inside it (a dialog): its own length says nothing. */
    private var pumped = false
    private var held = 0L
    private var madeFrom = 0L
    private var made = 0L
    private var drawFrom = 0L

    // ---- both threads
    /** When the event it is at began; 0: it is free. */
    @Volatile private var since = 0L
    @Volatile private var thread: Thread? = null
    @Volatile private var asleep = false

    private val lock = Any()
    private class Stretches { var count = 0; var ns = 0L; var longest = 0L; val places = HashMap<String, Int>() }
    private val starting = Stretches()
    private val later = Stretches()
    /** The start is not over: what it takes is told apart from what comes after it. */
    @Volatile var started = false

    private val looker = Thread(::look, "siren-meter").apply { isDaemon = true }

    /** Handles [e] by [body], on the window's thread. */
    fun event(e: AWTEvent?, body: () -> Unit) {
        when {
            e is MouseWheelEvent -> frames.touched("scroll")
            e is MouseEvent && e.id == MouseEvent.MOUSE_DRAGGED -> frames.touched("drag")
            e is InputEvent -> frames.input()
        }
        begin()
        try { body() } finally { end() }
    }

    internal fun begin() {
        val t = now()
        // (a frame that had to be drawn would have been, had the thread been free in between)
        if (depth > 0 || t - lastEnd > FREE) busy = 0
        depth++
        pumped = false
        slice = t
        since = t
        if (thread == null) { thread = Thread.currentThread(); looker.start() } else if (asleep) LockSupport.unpark(looker)
    }

    internal fun end() {
        val t = now()
        val from = since
        depth--
        lastEnd = t
        if (pumped) busy = 0
        else {
            busy += t - slice
            if (t - from >= LONG) synchronized(lock) { (if (started) later else starting).run { count++; ns += t - from; longest = maxOf(longest, t - from) } }
        }
        since = 0
        pumped = depth > 0
    }

    /** A frame is about to be laid out and recorded. */
    fun making() { val t = now(); held = busy + if (depth > 0) t - slice else 0; madeFrom = t }

    fun made() { made = now() - madeFrom }

    /** It goes to the graphics card (on another thread; this one is free meanwhile). */
    fun drawing() { drawFrom = now() }

    fun drawn() {
        val t = now()
        frames.frame(t, held, made, t - drawFrom)
        held = 0; made = 0; busy = 0; slice = t
    }

    private fun look() {
        var rounds = 0
        while (true) {
            val from = since
            if (from == 0L) {
                if (++rounds > IDLE) { asleep = true; if (since == 0L) LockSupport.park(this); asleep = false; rounds = 0 }
            } else {
                rounds = 0
                if (now() - from >= LOOK * 1_000_000) thread?.stackTrace?.let(::place)?.let { p ->
                    if (since == from) synchronized(lock) { (if (started) later else starting).places.run { if (p in this || size < PLACES) merge(p, 1, Int::plus) } }
                }
            }
            Thread.sleep(LOOK)
        }
    }

    fun lines(): List<String> = synchronized(lock) {
        listOf("while it started" to starting, "since then" to later).flatMap { (whenever, s) ->
            listOf("the window's thread was held over ${LONG / 1_000_000} ms $whenever: ${s.count} times, ${s.ns / 1_000_000} ms, longest ${s.longest / 1_000_000} ms") +
                s.places.entries.sortedByDescending { it.value }.take(TOLD).map { "  ${it.value * LOOK} ms ${it.key}" }
        }
    }

    companion object {
        /** From this long on a press or a frame is felt to wait. */
        internal const val LONG = 50_000_000L
        private const val FREE = 1_000_000L
        /** ms; a multiple of ten, for which Windows' clock need not be made to tick faster. */
        private const val LOOK = 30L
        private const val IDLE = 60
        private const val PLACES = 300
        private const val TOLD = 10
        private const val OURS = "com.oneuibook.siren."

        /** Where in the code a thread is: our own function nearest to it, and what that is waiting for. */
        internal fun place(stack: Array<StackTraceElement>): String? {
            // (every event comes by the queue's own functions)
            val at = stack.filterNot { it.className.startsWith(METER) || it.methodName.startsWith("dispatchEvent") }
            val top = at.firstOrNull() ?: return null
            val ours = at.firstOrNull { it.className.startsWith(OURS) } ?: at.getOrNull(minOf(3, at.size - 1))!!
            return if (ours === top) name(top) else "${name(ours)} < ${name(top)}"
        }

        private fun name(e: StackTraceElement): String =
            e.className.substringAfterLast('.').substringBefore("$\$Lambda").substringBefore('$') + "." + e.methodName.substringBefore("\$lambda").substringBefore('-')

        private val METER = WindowThread::class.java.name.substringBeforeLast('.') + "."
    }
}

/** Java's queue of the window's events, with each of them timed. ([com.oneuibook.siren.next.desktop.Touch] takes its place later, and does the same.) */
internal class TimedQueue(private val thread: WindowThread) : EventQueue() {
    override fun dispatchEvent(e: AWTEvent) = thread.event(e) { super.dispatchEvent(e) }
}
