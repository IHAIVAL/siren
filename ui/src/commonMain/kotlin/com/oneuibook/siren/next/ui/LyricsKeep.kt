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
 */
internal class LyricsKeep {
    /** What the page is made with. */
    class Page(val lines: List<Shown>, val view: LBox, val anchor: Float, val style: LyricsStyle, val foot: Boolean,
               val header: (@Composable () -> Unit)?, val footer: (@Composable () -> Unit)?)

    private var kept: Page? = null
    private var song: Any? = null
    private var window: Any? = null
    private var asked = 0
    private var hidden = true

    /** A new one: the page starts from nothing. */
    var made = 0
        private set

    /**
     * The page to have now, [now] or the one kept, null for none. [wanted]: it is shown or on its way in, else hidden.
     * [song] and [window] are compared only.
     */
    fun page(now: Page, wanted: Boolean, song: Any?, window: Any?): Page? {
        val k = kept
        if (k != null && hidden && (k.lines !== now.lines || k.style != now.style || this.window != window || asked != LyricsMemory.asked)) kept = null
        // (opening at another width: the lines are laid out anew anyway, so not from the old ones)
        if (k != null && hidden && wanted && kotlin.math.abs(k.view.w - now.view.w) > 0.5f) kept = null
        if (this.song != song) { kept = null; this.song = song }
        // (lyrics without times are a plain list: nothing to keep)
        if (!wanted) { hidden = true; if (now.lines.none { !it.credit && it.startMs >= 0 }) kept = null; return kept }
        if (kept == null) made++
        hidden = false
        this.window = window
        asked = LyricsMemory.asked
        kept = now
        return now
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
