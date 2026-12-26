package com.oneuibook.siren.next.ytm

import android.os.SystemClock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * When YouTube Music was asked last, in this run, for each of its lists, pages and feeds. One that is shown again within
 * [againMs], opened once more or uncovered as the player shuts, stands as it was kept and asks nothing (12-26; until then
 * every one of them asked each time the player was shut).
 *
 * Asked for again at once all the same: whatever there is once a page was pulled down or another account signed in
 * ([clear]), and all that is the account's own once the user changed something in it ([change]).
 */
object YtmAges {
    const val AGAIN_MS = 30L * 60_000
    /** A change may take YouTube Music a moment to say everywhere: what is asked for this soon after one is asked for once more. */
    private const val SETTLE_MS = 60_000L

    /** 0: everything is asked for each time it is shown. So on the PC, whose pages are not pulled down. */
    @Volatile var againMs = AGAIN_MS

    /** [after]: how many changes there had been; [UNSETTLED]: one had only just been made. */
    private class Asked(val at: Long, val after: Int)
    private const val UNSETTLED = -1
    private val asked = ConcurrentHashMap<String, Asked>()
    private val clears = AtomicInteger()
    private val changes = AtomicInteger()
    @Volatile private var settled = Long.MIN_VALUE
    /** Tests let time go by. */
    internal var clock: () -> Long = { SystemClock.elapsedRealtime() }

    /** What was read of [key] is no older than [forMs]; [minds]: and the user changed nothing in the account since. */
    fun fresh(key: String, forMs: Long = againMs, minds: Boolean = true): Boolean {
        val a = asked[key] ?: return false
        return clock() - a.at < forMs && (!minds || a.after == changes.get())
    }

    /** [read] asks for [key] and keeps what came. Its age counts from before it was asked for, and only if the answer [counts]. */
    fun <T> ask(key: String, counts: (T) -> Boolean = { true }, read: () -> T): T {
        val at = clock(); val clear = clears.get()
        val after = if (at < settled) UNSETTLED else changes.get()
        val got = read()
        // (pulled down, or signed in anew, while it was on its way: it is of before)
        if (counts(got) && clears.get() == clear) asked[key] = Asked(at, after) else asked.remove(key)
        return got
    }

    fun clear() { clears.incrementAndGet(); asked.clear() }

    /** [what] changes the account. What is asked for while it is on its way may still be as before. */
    fun <T> change(what: () -> T): T { changed(); try { return what() } finally { changed() } }

    fun changed() { settled = clock() + SETTLE_MS; changes.incrementAndGet() }
}
