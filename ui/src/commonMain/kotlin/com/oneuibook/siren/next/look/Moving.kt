package com.oneuibook.siren.next.look

import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * 3.15.0 (user 12-23, number 1 of the ideas): whether something of the player's is on its way, so that work nobody waits
 * for at that moment stands back and goes on shortly after. Two kinds of work, two ways to wait:
 *  - [atRest], [awaitRest], [rest]: made ahead (the next songs' covers, mirrors and blurred grounds, the lyric lines
 *    beyond the page's foot). It goes on once nothing has moved for [REST_MS], a list's scrolling included, so that it
 *    does not start between two movements.
 *  - [awaitStill]: somebody waits for it (a question to the hidden Spotify page). It goes on as the player's movement
 *    ends; scrolling does not hold it, since what a list scrolls into is asked there. [awaitCovered]: the pages' own
 *    pictures wait only while the player comes over the pages; as it goes they are seen, so nothing waits then.
 * Each wait has an end of its own ([REST_MOST_MS], [STILL_MOST_MS]), however long the movement goes on. What is on screen
 * is never put off, nor playback, nor the page that plays.
 */
object Moving {
    /** Nothing has moved for this long: a rest. */
    const val REST_MS = 500L
    /** The longest a piece of work made ahead is put off (a list scrolled on and on). */
    const val REST_MOST_MS = 3_000L
    /** The longest a piece of work somebody waits for is. */
    const val STILL_MOST_MS = 1_000L
    /** A finger's step holds this long: the next one comes sooner. */
    private const val STEP_MS = 100L

    /** The tests' own clock, ms; what was noted by the one before it says nothing of this one's time. */
    @Volatile internal var clock: () -> Long = { System.nanoTime() / 1_000_000L }
        set(v) { field = v; stepped = Long.MIN_VALUE / 2; scrolled = stepped; ended = stepped }
    private val going = AtomicInteger()
    private val covering = AtomicInteger()
    /** Until when the last finger's step on the player, and on a list, counts; when the last movement ended. */
    @Volatile private var stepped = Long.MIN_VALUE / 2
    @Volatile private var scrolled = Long.MIN_VALUE / 2
    @Volatile private var ended = Long.MIN_VALUE / 2
    private val later by lazy {
        ScheduledThreadPoolExecutor(1) { r -> Thread(r, "siren-rest").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 } }
    }
    /** Pieces of work put off since the last [line] with reset, and the longest of them. */
    private val waited = AtomicInteger()
    private val longest = AtomicLong()

    init { LyricsHooks.rest = { rest() } }

    /** A movement of the player's begins; it has its [end] with the same [covers]: the player comes over the pages by it. */
    fun begin(covers: Boolean = false) { going.incrementAndGet(); if (covers) covering.incrementAndGet() }
    fun end(covers: Boolean = false) { ended = clock(); going.decrementAndGet(); if (covers) covering.decrementAndGet() }
    /** A finger moves the player on. */
    fun step() { stepped = clock() + STEP_MS }
    /** A list is scrolled. */
    fun scroll() { scrolled = clock() + STEP_MS }
    /** The window has become another (folded, turned, made another size): what is made ahead rests from it as from a list's step. */
    fun changed() = scroll()

    /** The panes in which a page is on its way now, or made ready for it. */
    private val paged = ConcurrentHashMap.newKeySet<Any>()
    /**
     * A page of [pane] is on its way to another, or made ready for it ([on]), or has come to rest (docs/ALBUM_STUTTER_PLAN.md
     * S4). What is made ahead rests for it as for the player; what somebody waits for ([awaitStill]) is asked all the same,
     * since that is what the page opening is to show: only its answer is held back a moment ([com.oneuibook.siren.next.browse.whenLanded]).
     */
    fun page(pane: Any, on: Boolean) { if (on) paged += pane else if (paged.remove(pane)) ended = clock() }
    /** A page is on its way now, or about to be. */
    val paging: Boolean get() = paged.isNotEmpty()

    /** The player is on its way now. */
    val now: Boolean get() = going.get() > 0 || clock() < stepped

    /** ms until there is a rest as far as is known now; 0: there is. */
    private fun toRest(now: Long): Long =
        if (Without.REST.now) 0L else if (going.get() > 0 || paging) REST_MS else (maxOf(ended, stepped, scrolled) + REST_MS - now).coerceAtLeast(0L)

    /** Nothing has moved for a while. */
    val resting: Boolean get() = toRest(clock()) <= 0L

    /** Does [work], made ahead, at the next rest: now and here if there is one, else on a thread of its own (it hands it on to where it is done). */
    fun atRest(work: () -> Unit) {
        val asked = clock()
        fun look() {
            val now = clock()
            val left = minOf(toRest(now), asked + REST_MOST_MS - now)
            if (left <= 0L) { noted(now - asked); work() } else later.schedule({ runCatching { look() } }, minOf(left, LOOK_MS), TimeUnit.MILLISECONDS)
        }
        look()
    }

    /** The calling thread, about to make something ahead, waits for a rest (the main thread never waits). */
    fun awaitRest() = await(REST_MOST_MS) { toRest(it) }

    private val givesWay = ThreadLocal<Boolean>()

    /**
     * Does [work], made ahead and long (a mirror sheet is about a second of one core), so that it stands back in its middle
     * too: begun at a rest, it went on into the movement after it (docs/PLAYER_STUTTER_PLAN.md §10.4). It rests wherever it
     * calls [breath].
     */
    fun <T> givingWay(work: () -> T): T {
        givesWay.set(true)
        try { return work() } finally { givesWay.remove() }
    }

    /** Within a long piece of work, every few rows of a picture: made ahead ([givingWay]) it waits here for a rest; anything else goes on. */
    fun breath() { if (givesWay.get() == true) awaitRest() }

    /** As [awaitRest], where a page is on its way now: what an opened page has looked up elsewhere, which comes long after it anyway. */
    fun awaitPage() { if (paging) awaitRest() }

    /** The calling thread, about to do what somebody waits for, waits until the player stands (the main thread never waits). */
    fun awaitStill() = await(STILL_MOST_MS) { if (Without.REST.now) 0L else if (going.get() > 0) LOOK_MS else (stepped - it).coerceAtLeast(0L) }

    /** The calling thread, about to make a picture of the pages', waits while the player is coming over them. */
    fun awaitCovered() = await(STILL_MOST_MS) { if (covering.get() > 0 && !Without.REST.now) LOOK_MS else 0L }

    /** As [awaitRest], for a coroutine; [most]: no longer than that. */
    suspend fun rest(most: Long = REST_MOST_MS) {
        val asked = clock()
        while (true) {
            val now = clock()
            val left = minOf(toRest(now), asked + most - now)
            if (left <= 0L) { noted(now - asked); return }
            kotlinx.coroutines.delay(minOf(left, LOOK_MS))
        }
    }

    private inline fun await(most: Long, left: (Long) -> Long) {
        if (android.os.Looper.myLooper() != null && android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) return
        val asked = clock()
        while (true) {
            val now = clock()
            val ms = minOf(left(now), asked + most - now)
            if (ms <= 0L) { noted(now - asked); return }
            Thread.sleep(minOf(ms, LOOK_MS))
        }
    }

    /** Looked at again this often: a movement may end sooner, or another begin. */
    private const val LOOK_MS = 50L

    private fun noted(ms: Long) {
        if (ms <= 0L) return
        waited.incrementAndGet()
        longest.accumulateAndGet(ms, ::maxOf)
    }

    /** "work put off while something moved: 7 times, 912 ms at most", for the frame record. */
    fun line(reset: Boolean = false): String =
        "work put off while something moved: ${waited.get()} times, ${longest.get()} ms at most; ends of lists blurred ${SoftEdges.blurred} times".also { if (reset) { waited.set(0); longest.set(0); SoftEdges.blurred = 0 } }

    internal fun clearForTest() {
        clock = { System.nanoTime() / 1_000_000L }
        going.set(0); covering.set(0); paged.clear(); stepped = Long.MIN_VALUE / 2; scrolled = stepped; ended = stepped; line(true)
    }
}
