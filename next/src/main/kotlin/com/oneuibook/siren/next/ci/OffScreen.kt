package com.oneuibook.siren.next.ci

import android.os.Looper
import com.oneuibook.siren.next.playback.ClipStats
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * docs/STUTTER_ROUND5_PLAN.md W0-5: the work that held the screen's thread in the records of 3.21.0 and has a thread of its own
 * since (W1 the widgets' drawing, W2 the clips' platform players): how often it was done during a frame record, how long it
 * took there, and how much of it was on the screen's thread all the same (it is to be none).
 */
internal object OffScreen {
    val times = AtomicInteger(); val own = AtomicLong(); val screen = AtomicLong()
    /** How often the launcher asked for them itself. */
    val asked = AtomicInteger()

    /** The widgets are drawn and sent by [draw]. */
    inline fun <T> widgets(draw: () -> T): T {
        val t0 = System.nanoTime()
        try { return draw() } finally {
            times.incrementAndGet()
            (if (Looper.myLooper() === Looper.getMainLooper()) screen else own).addAndGet(System.nanoTime() - t0)
        }
    }

    /** The clips' counts as this record began: the self test has them since the app's start. */
    private var opens = 0; private var drops = 0; private var clipNs = 0L; private var clipScreenNs = 0L

    /** "off the screen's thread: widgets drawn 12 times, 340 ms (0 on the screen's); clip players opened 3, let go 3, 96 ms (0 on the screen's)". */
    @Synchronized fun line(): String = String.format(Locale.US,
        "off the screen's thread: widgets drawn %d times, %d ms (%d on the screen's); clip players opened %d, let go %d, %d ms (%d on the screen's); the launcher asked for widgets %d times\n",
        times.get(), own.get() / 1_000_000L, screen.get() / 1_000_000L, ClipStats.opens - opens, ClipStats.drops - drops,
        (ClipStats.ownNs.get() - clipNs) / 1_000_000L, (ClipStats.screenNs.get() - clipScreenNs) / 1_000_000L, asked.get())

    /** A new record begins. */
    @Synchronized fun reset() {
        times.set(0); asked.set(0); own.set(0L); screen.set(0L)
        opens = ClipStats.opens; drops = ClipStats.drops; clipNs = ClipStats.ownNs.get(); clipScreenNs = ClipStats.screenNs.get()
    }
}
