package com.oneuibook.siren.next.browse

import android.os.SystemClock
import com.oneuibook.siren.next.state.Source
import java.util.EnumMap

/**
 * How long the last searches took on this phone (search speed plan S0, user 12-22 "검색 ui 일신 및 반응성 개선"), for
 * Settings > 디버그 > 검색 속도 and the self test: from the last letter to the suggested terms and to each source's first
 * preview row, from Enter to each source's first row, from a tapped YouTube Music song to its sound, the requests one
 * search sent, the time it waited for the web player, and the frames dropped while the keyboard rose.
 *
 * Numbers only: what was typed never comes here (its letters are counted by the caller), nor a title, an address, a
 * cookie or a token.
 */
object SearchTrace {
    /** One search, from its first letter (or a term picked) to the next search's. -1 / absent: not seen. */
    class Search internal constructor(
        val letters: Int, val suggestMs: Long, val preview: Map<Source, Long>, val rows: Map<Source, Long>, val sent: Map<Source, Int>,
        val webWaitMs: Long, val entered: Boolean, val starts: List<Start>,
        /** Searches sent that a source could not answer, and questions given up because something else was looked for by then. */
        val failed: Map<Source, Int> = emptyMap(), val dropped: Map<Source, Int> = emptyMap(),
    ) {
        /** The self test's line. */
        fun line(): String {
            fun <T> each(m: Map<Source, T>, unit: String) = m.entries.joinToString(", ") { it.key.prefix + " " + it.value + unit }.ifEmpty { "-" }
            return "$letters letters · suggestions " + (if (suggestMs < 0) "-" else "$suggestMs ms") + " · preview " + each(preview, " ms") +
                " · Enter " + (if (entered) each(rows, " ms") else "not sent") + " · requests " + each(sent, "") + " · web player waited $webWaitMs ms" +
                " · tap to start " + starts.joinToString(", ") { "${it.ms} ms " + (if (it.known) "address known" else "address asked") }.ifEmpty { "-" } +
                (if (failed.isEmpty()) "" else " · failed " + each(failed, "")) + (if (dropped.isEmpty()) "" else " · given up " + each(dropped, ""))
        }
    }

    /**
     * A tapped YouTube Music song's start: [ms] from the tap until the player is ready and told to play. [known]: its
     * address was there before the tap (it played, or was made ready to follow the song playing), so nothing was asked.
     */
    data class Start(val ms: Long, val known: Boolean)

    /**
     * The keyboard's rise: [frames] drawn, [dropped] the display had to repeat, [worstMs] between two frames at most,
     * ending [worstAtMs] into the watch; [hz] the rate most frames came at (a display that slowed down by itself is not
     * a dropped frame). [cost]: what the frames' time went into, null where it is not recorded (release builds).
     */
    data class Keyboard(val frames: Int, val dropped: Int, val worstMs: Long, val worstAtMs: Long = 0, val hz: Int = 0,
                        val cost: Cost? = null, val where: Where? = null) {
        fun line(): String = "$dropped of ${frames + dropped} frames dropped, longest $worstMs ms at $worstAtMs ms, mostly $hz Hz" +
            (if (cost != null) " · over a frame: " + cost.line() else "") + (if (where != null) " · " + where.line() else "")
    }

    /** What was on as search opened: the [first] time since the app started, the last search's [results] on the page, a song [playing]. */
    data class Where(val first: Boolean, val results: Boolean, val playing: Boolean) {
        fun line(): String = listOf(if (first) "first opening" else "opened before", if (results) "results on the page" else "empty page",
            if (playing) "playing" else "not playing").joinToString(", ")
    }

    /** One part of the frames' work: how many frames it alone took longer than one [over], and its longest, ms. */
    data class Part(val over: Int, val worstMs: Long)

    /**
     * Where the rise's frames took their time (Android's FrameMetrics): [wait] the main thread busy with something else
     * before it began, [ui] the page made, measured and drawn on it, [render] handed over by the render thread, [gpu].
     */
    data class Cost(val wait: Part, val ui: Part, val render: Part, val gpu: Part) {
        fun line(): String = listOf("wait" to wait, "ui" to ui, "render" to render, "gpu" to gpu).joinToString(", ") { (n, p) -> "$n ${p.over} max ${p.worstMs} ms" }

        companion object {
            /** From [frames], each [com.oneuibook.siren.next.ci.FrameStats.between]'s parts in ns; null: none recorded. */
            fun of(frames: List<LongArray>, intervalNs: Long): Cost? {
                if (frames.isEmpty()) return null
                fun part(of: (LongArray) -> Long) = Part(frames.count { of(it) > intervalNs }, frames.maxOf(of) / 1_000_000)
                return Cost(part { it[0] }, part { it[1] + it[2] + it[3] + it[4] }, part { it[5] + it[6] + it[7] }, part { it[8] })
            }
        }
    }

    private class Run {
        var letters = 0
        var keyAt = -1L
        var enterAt = -1L
        var suggestMs = -1L
        val preview = EnumMap<Source, Long>(Source::class.java)
        val rows = EnumMap<Source, Long>(Source::class.java)
        val sent = EnumMap<Source, Int>(Source::class.java)
        val failed = EnumMap<Source, Int>(Source::class.java)
        val dropped = EnumMap<Source, Int>(Source::class.java)
        var webWaitMs = 0L
        var tapped: String? = null
        var tapAt = -1L
        var tapKnown = false
        val starts = ArrayDeque<Start>()
        fun view() = Search(letters, suggestMs, EnumMap(preview), EnumMap(rows), EnumMap(sent), webWaitMs, enterAt >= 0, starts.toList(), EnumMap(failed), EnumMap(dropped))
    }

    private val KNOWN: (String) -> Boolean = { com.oneuibook.siren.next.ytm.YtmStream.ready(it) }
    const val KEEP = 5
    /** The song starts kept of one search, the last ones. */
    const val STARTS = 3
    private val runs = ArrayDeque<Run>()
    private val rises = ArrayDeque<Keyboard>()
    /** The field was emptied: the next letter starts another search. */
    private var ended = true
    /** Tests set the time. */
    @Volatile internal var clock: () -> Long = { SystemClock.elapsedRealtime() }
    /** Whether a song's address is remembered and still good (tests set it). */
    @Volatile internal var known: (String) -> Boolean = KNOWN
    private var opened = false

    private fun fresh(): Run = Run().also { runs.addLast(it); while (runs.size > KEEP) runs.removeFirst(); ended = false }
    private fun now(): Run = runs.lastOrNull()?.takeUnless { ended } ?: fresh()

    /** The field holds [letters] letters now, none of them sent. */
    @Synchronized fun typed(letters: Int) {
        if (letters <= 0) { ended = true; return }
        val r = now().let { if (it.enterAt >= 0) fresh() else it }
        r.letters = letters; r.keyAt = clock(); r.suggestMs = -1; r.preview.clear()
    }

    /** A search was sent (Enter, a suggestion or a recent term), [letters] long. */
    @Synchronized fun entered(letters: Int) {
        val r = now().let { if (it.enterAt >= 0) fresh() else it }
        r.letters = letters; r.enterAt = clock()
    }

    /** Suggested terms are on the page. */
    @Synchronized fun suggested() { runs.lastOrNull()?.let { if (it.keyAt >= 0 && it.suggestMs < 0) it.suggestMs = clock() - it.keyAt } }

    /** [src]'s preview has rows for the last letter. */
    @Synchronized fun previewed(src: Source) { runs.lastOrNull()?.let { if (it.keyAt >= 0 && it.enterAt < 0 && src !in it.preview) it.preview[src] = clock() - it.keyAt } }

    /** [src]'s results are on the page. */
    @Synchronized fun shown(src: Source) { runs.lastOrNull()?.let { if (it.enterAt >= 0 && src !in it.rows) it.rows[src] = clock() - it.enterAt } }

    /** One search request went out to [src]. */
    @Synchronized fun sent(src: Source) { runs.lastOrNull()?.takeUnless { ended }?.let { it.sent[src] = (it.sent[src] ?: 0) + 1 } }

    /** A search sent got no answer from [src] (what it had kept may show). */
    @Synchronized fun failed(src: Source) { runs.lastOrNull()?.let { it.failed[src] = (it.failed[src] ?: 0) + 1 } }

    /** A question to [src] was given up: what it answers late is not shown. */
    @Synchronized fun dropped(src: Source) { runs.lastOrNull()?.let { it.dropped[src] = (it.dropped[src] ?: 0) + 1 } }

    /** A search waited [ms] for Spotify's web player to be up. */
    @Synchronized fun waitedForWeb(ms: Long) { runs.lastOrNull()?.takeUnless { ended }?.let { it.webWaitMs += ms } }

    /** A YouTube Music song of the search was tapped, and its player is ready ([id] is only compared, never written). */
    @Synchronized fun tapped(id: String) { runs.lastOrNull()?.let { it.tapped = id; it.tapAt = clock(); it.tapKnown = known(id) } }
    @Synchronized fun sounded(id: String) {
        runs.lastOrNull()?.let {
            if (it.tapped != id) return
            it.tapped = null
            it.starts.addLast(Start(clock() - it.tapAt, it.tapKnown))
            while (it.starts.size > STARTS) it.starts.removeFirst()
        }
    }

    /** Search opens: true the first time since the app started. */
    @Synchronized fun opens(): Boolean = !opened.also { opened = true }

    @Synchronized fun rose(k: Keyboard) { rises.addLast(k); while (rises.size > KEEP) rises.removeFirst() }

    /** The last searches and keyboard rises, the newest first. */
    @Synchronized fun searches(): List<Search> = runs.reversed().map { it.view() }
    @Synchronized fun keyboards(): List<Keyboard> = rises.reversed()

    @Synchronized fun lines(): List<String> = keyboards().map { "keyboard: " + it.line() } + searches().map { it.line() }

    @Synchronized fun clear() { runs.clear(); rises.clear(); ended = true; opened = false; known = KNOWN }

    /** How long after the keyboard is asked for its frames are watched. */
    const val RISE_MS = 1_000L

    /** Frames by their times: a gap of more than one and a half [intervalNs] means the display repeated a frame. */
    class Frames(private val intervalNs: Long) {
        private var first = -1L
        private var last = -1L
        private var frames = 0
        private var dropped = 0
        private var worst = 0L
        private var worstAt = 0L
        private val gaps = ArrayList<Long>()
        /** The watch's first and last frame (System.nanoTime). */
        val from: Long get() = first
        val to: Long get() = last
        /** The time watched so far, ms. */
        val ms: Long get() = if (first < 0) 0 else (last - first) / 1_000_000

        fun frame(at: Long) {
            if (last < 0) { first = at; last = at; return }
            val gap = at - last
            last = at
            frames++
            dropped += ((gap + intervalNs / 2) / intervalNs - 1).toInt().coerceAtLeast(0)
            gaps += gap
            if (gap > worst) { worst = gap; worstAt = at - first }
        }

        fun result(cost: Cost? = null, where: Where? = null): Keyboard {
            val mid = gaps.sorted().getOrNull(gaps.size / 2) ?: 0L
            return Keyboard(frames, dropped, worst / 1_000_000, worstAt / 1_000_000, if (mid > 0) Math.round(1e9 / mid).toInt() else 0, cost, where)
        }
    }
}
