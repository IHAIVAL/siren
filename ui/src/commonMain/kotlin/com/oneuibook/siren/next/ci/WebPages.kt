package com.oneuibook.siren.next.ci

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * 2.0.1 b69 items 2 L4 (a) and 3 P1: the hidden web pages alive in the app beside the in-app player (Google's lyrics
 * search, the lyric video's YouTube page, open.spotify.com's web player), so a late frame or a player state
 * can be told apart by what else had a page then. The in-app player's own page is not counted. Any thread.
 *
 * 3.15.0 (docs/CIDER_MOTION_PLAN.md §7 step 4): and which of them were at work ([working]). The first two are up only
 * while they work; the hidden Spotify page stays up all the time and is at work while it loads or has a question
 * ([began], [done]), so its being there says nothing about a slow frame.
 */
object WebPages {
    const val GOOGLE = "google search"
    const val YOUTUBE = "youtube"
    const val OPEN_SPOTIFY = "open.spotify"

    private val alive = ConcurrentHashMap<String, Int>()

    fun opened(name: String) { alive.merge(name, 1, Int::plus) }

    fun closed(name: String) { alive.computeIfPresent(name) { _, n -> if (n <= 1) null else n - 1 } }

    /** True when any hidden page is alive now. */
    fun any(): Boolean = alive.isNotEmpty()

    /** The pages alive now, "google search, youtube"; empty with none. */
    fun names(): String = alive.keys.sorted().joinToString(", ")

    // ---- at work ----
    /** A page counts as at work this long after its last answer: what it does with it goes on a little. */
    private const val STILL_NS = 500_000_000L
    /** What the hidden Spotify page has in hand now, and System.nanoTime of its last answer and of its first piece of work in a row. */
    private val inHand = AtomicInteger()
    @Volatile private var lastDone = 0L
    private val asked = AtomicInteger()
    private val workNs = AtomicLong()
    @Volatile private var since = 0L

    /** The hidden Spotify page is given something to do: its start, a question, a page to go to. Each has its [done]. */
    fun began() { asked.incrementAndGet(); if (inHand.getAndIncrement() == 0) since = System.nanoTime() }

    fun done() {
        val now = System.nanoTime()
        if (inHand.decrementAndGet() == 0) workNs.addAndGet(now - since)
        lastDone = now
    }

    /** The pages at work about now, by name; empty with none. */
    fun working(now: Long = System.nanoTime()): String {
        val spotify = inHand.get() > 0 || lastDone != 0L && now - lastDone < STILL_NS
        if (alive.isEmpty() && !spotify) return ""
        return (alive.keys.filter { it != OPEN_SPOTIFY } + listOfNotNull(OPEN_SPOTIFY.takeIf { spotify })).sorted().joinToString(", ")
    }

    /** "hidden web pages: open.spotify (at work 7 times, 3.2 s)": those there now, and what the Spotify page did since the last [reset]. */
    fun line(reset: Boolean = false): String {
        val s = "hidden web pages: " + names().ifEmpty { "none" } +
            String.format(java.util.Locale.US, " (open.spotify at work %d times, %.1f s)", asked.get(), workNs.get() / 1e9)
        if (reset) { asked.set(0); workNs.set(0) }
        return s
    }

    internal fun clearForTest() { alive.clear(); inHand.set(0); lastDone = 0L; asked.set(0); workNs.set(0) }
}
