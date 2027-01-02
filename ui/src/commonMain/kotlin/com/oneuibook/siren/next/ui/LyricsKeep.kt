package com.oneuibook.siren.next.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.lyrics.LyricsTimeline.Shown

/**
 * docs/CIDER_MOTION_PLAN.md §7 step 1 (frame record of 3.13.0, 폴드 울트라): the lyrics page was taken apart each time it
 * closed or the queue came up over it, and opening it made the pictures of nearly every line of the song again, one a
 * frame through the whole movement. Once opened it stays, hidden, until there is a reason to let it go: another song (or
 * Sing turned on or off), another window or letter size, or the system wanting memory. Hidden it is not placed (no
 * drawing, no touch, nothing read out), it is as it was when last shown whatever the player does meanwhile, and its
 * clock wakes only for the next line, so the lines round the sung one are ready when it is asked for.
 *
 * The first opening of a song finds one too (user 12-23, recording "가사 복귀 야니메이션 어색": the page came in empty for
 * 0.15 s): the screen asks for it [ahead] once the player stands open and at rest with the song's lyrics, once for each
 * [For]; what the system took back is not made again before it is opened.
 */
internal class LyricsKeep {
    /** What the page is made with; [anchor]: where its sung line stands, dp, read as it is laid out. */
    class Page(val lines: List<Shown>, val view: LBox, val anchor: () -> Float, val style: LyricsStyle, val foot: Boolean,
               val header: (@Composable () -> Unit)?, val footer: (@Composable () -> Unit)?) {
        /**
         * Its lines are in one layer of the library's own that is laid over what is behind it, the page's strength being that
         * one's: with a foot they fade out over (without, that layer is added to what is behind), and with times (without, there
         * is none).
         */
        val inOneLayer: Boolean by lazy(LazyThreadSafetyMode.NONE) { foot && lines.any { !it.credit && it.startMs >= 0 } }
    }

    /** What a page made ahead is for: these lines at this size, this song, this window. */
    data class For(val lines: List<Shown>, val style: LyricsStyle, val song: Any?, val window: Any?) {
        // (the lines are the ones the page is made with, not some like them)
        override fun equals(other: Any?) = other is For && other.lines === lines && other.style == style && other.song == song && other.window == window
        override fun hashCode() = System.identityHashCode(lines) * 31 + (song?.hashCode() ?: 0)
    }

    private var kept: Page? = null
    private var madeAhead: For? = null
    private var song: Any? = null
    private var window: Any? = null
    private var asked = 0
    private var hidden = true

    /** A new one: the page starts from nothing. */
    var made = 0
        private set

    /**
     * The page to have now, [now] or the one kept, null for none. [wanted]: it is shown or on its way in, else hidden.
     * [song] and [window] are compared only. [ahead]: none is kept and it may be made now, hidden.
     */
    fun page(now: Page, wanted: Boolean, song: Any?, window: Any?, ahead: Boolean = false): Page? {
        val k = kept
        if (k != null && hidden && (k.lines !== now.lines || k.style != now.style || this.window != window || asked != LyricsMemory.asked)) kept = null
        // (opening at another width: the lines are laid out anew anyway, so not from the old ones)
        if (k != null && hidden && wanted && kotlin.math.abs(k.view.w - now.view.w) > 0.5f) kept = null
        if (this.song != song) { kept = null; this.song = song }
        // (lyrics without times are a plain list: nothing to keep)
        val timed = now.lines.any { !it.credit && it.startMs >= 0 }
        if (!wanted) {
            hidden = true
            if (!timed) kept = null
            else if (kept == null && ahead) {
                val f = For(now.lines, now.style, song, window)
                if (madeAhead != f) { madeAhead = f; take(now, window) }
            }
            return kept
        }
        hidden = false
        // (opened itself, it is not made ahead after that either: the system took it back)
        madeAhead = For(now.lines, now.style, song, window)
        take(now, window)
        return now
    }

    private fun take(now: Page, window: Any?) {
        if (kept == null) made++
        this.window = window
        asked = LyricsMemory.asked
        kept = now
    }

    /** No lyrics to show. */
    fun drop() { kept = null; hidden = true }
}

/**
 * [now], or the lines before them when they are drawn the same (lyrics that took a pronunciation with Sing off): what is
 * made of them stays.
 */
@Composable
internal fun stillSame(now: List<Shown>): List<Shown> {
    val last = remember { arrayOf(now) }
    if (last[0] != now) last[0] = now
    return last[0]
}

/** What the lyrics hold, given back when the system asks for it (the phone's app tells it so). */
object LyricsMemory {
    internal var asked by mutableIntStateOf(0)
        private set

    /** Bytes of line pictures held now. */
    val held: Long get() = LyricsHooks.heldBytes.get()

    fun letGo() { LyricsHooks.letGo(); asked++ }
}

/** The lyrics' clock while their page is hidden ([LyricsKeep]): it wakes for the next line, and to see a seek. */
internal object LyricsRest {
    const val LOOK_MS = 1000L
    private const val LEAST_MS = 50L

    /** The moments the sung line changes. */
    fun marks(lyrics: SyncedLyrics): IntArray = lyrics.lines.flatMap { listOf(it.start, it.end) }.distinct().sorted().toIntArray()

    /** How long the clock may sleep at [now]. */
    fun wait(marks: IntArray, now: Int): Long {
        val i = marks.binarySearch(now)
        val next = marks.getOrNull(if (i >= 0) i + 1 else -i - 1) ?: return LOOK_MS
        return (next - now).toLong().coerceIn(LEAST_MS, LOOK_MS)
    }
}
