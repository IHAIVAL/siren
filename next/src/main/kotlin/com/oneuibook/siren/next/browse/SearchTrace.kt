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
        val webWaitMs: Long, val entered: Boolean, val soundMs: Long,
    ) {
        /** The self test's line. */
        fun line(): String {
            fun <T> each(m: Map<Source, T>, unit: String) = m.entries.joinToString(", ") { it.key.prefix + " " + it.value + unit }.ifEmpty { "-" }
            return "$letters letters · suggestions " + (if (suggestMs < 0) "-" else "$suggestMs ms") + " · preview " + each(preview, " ms") +
                " · Enter " + (if (entered) each(rows, " ms") else "not sent") + " · requests " + each(sent, "") + " · web player waited $webWaitMs ms" +
                " · tap to sound " + (if (soundMs < 0) "-" else "$soundMs ms")
        }
    }

    /** The keyboard's rise: [frames] drawn, [dropped] the display had to repeat, [worstMs] between two frames at most. */
    data class Keyboard(val frames: Int, val dropped: Int, val worstMs: Long) {
        fun line(): String = "$dropped of ${frames + dropped} frames dropped, longest $worstMs ms"
    }

    private class Run {
        var letters = 0
        var keyAt = -1L
        var enterAt = -1L
        var suggestMs = -1L
        val preview = EnumMap<Source, Long>(Source::class.java)
        val rows = EnumMap<Source, Long>(Source::class.java)
        val sent = EnumMap<Source, Int>(Source::class.java)
        var webWaitMs = 0L
        var tapped: String? = null
        var tapAt = -1L
        var soundMs = -1L
        fun view() = Search(letters, suggestMs, EnumMap(preview), EnumMap(rows), EnumMap(sent), webWaitMs, enterAt >= 0, soundMs)
    }

    const val KEEP = 5
    private val runs = ArrayDeque<Run>()
    private val rises = ArrayDeque<Keyboard>()
    /** The field was emptied: the next letter starts another search. */
    private var ended = true
    /** Tests set the time. */
    @Volatile internal var clock: () -> Long = { SystemClock.elapsedRealtime() }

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

    /** A search waited [ms] for Spotify's web player to be up. */
    @Synchronized fun waitedForWeb(ms: Long) { runs.lastOrNull()?.takeUnless { ended }?.let { it.webWaitMs += ms } }

    /** A YouTube Music song of the search was tapped, and its sound started ([id] is only compared, never written). */
    @Synchronized fun tapped(id: String) { runs.lastOrNull()?.let { it.tapped = id; it.tapAt = clock(); it.soundMs = -1 } }
    @Synchronized fun sounded(id: String) { runs.lastOrNull()?.let { if (it.tapped == id && it.soundMs < 0) it.soundMs = clock() - it.tapAt } }

    @Synchronized fun rose(k: Keyboard) { rises.addLast(k); while (rises.size > KEEP) rises.removeFirst() }

    /** The last searches and keyboard rises, the newest first. */
    @Synchronized fun searches(): List<Search> = runs.reversed().map { it.view() }
    @Synchronized fun keyboards(): List<Keyboard> = rises.reversed()

    @Synchronized fun lines(): List<String> = keyboards().map { "keyboard: " + it.line() } + searches().map { it.line() }

    @Synchronized fun clear() { runs.clear(); rises.clear(); ended = true }

    /** How long after the keyboard is asked for its frames are watched. */
    const val RISE_MS = 1_000L

    /** Frames by their times: a gap of more than one and a half [intervalNs] means the display repeated a frame. */
    class Frames(private val intervalNs: Long) {
        private var first = -1L
        private var last = -1L
        private var frames = 0
        private var dropped = 0
        private var worst = 0L
        /** The time watched so far, ms. */
        val ms: Long get() = if (first < 0) 0 else (last - first) / 1_000_000

        fun frame(at: Long) {
            if (last < 0) { first = at; last = at; return }
            val gap = at - last
            last = at
            frames++
            dropped += ((gap + intervalNs / 2) / intervalNs - 1).toInt().coerceAtLeast(0)
            worst = maxOf(worst, gap)
        }

        fun result() = Keyboard(frames, dropped, worst / 1_000_000)
    }
}
