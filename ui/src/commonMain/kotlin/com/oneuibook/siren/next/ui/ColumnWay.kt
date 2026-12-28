package com.oneuibook.siren.next.ui

import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.browse.PageHead
import com.oneuibook.siren.next.browse.SplitMove
import com.oneuibook.siren.next.layout.Layout
import com.oneuibook.siren.next.layout.LibraryColumn
import com.oneuibook.siren.next.layout.SplitShare
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.layout.WindowSpec

/**
 * Where the library's column and the pages beside it are ([LibraryColumn]). With the player down it has its names; beside
 * the player it has them where the pane leaves the pages the room, else it is a rail, and with the handle between two such
 * places it is as far from the one to the other as the handle is ([LibraryColumn.names]). So the page beside it is never
 * another one from one frame to the next: a column that waited for the handle to be let go had an album's page go into its
 * upright form under the finger, and back in the frame after it.
 *
 * It has nothing of its own to go by but the [area] the pages are laid out for, and is laid out with them: with a panel that
 * takes the pane along that is the end of the way from the first frame on, under a picture of the old look ([PagesStep]).
 * How wide it is ([width]) is read as things are laid out, placed and drawn: neither the player's way nor the handle's
 * composes anything for it (docs/STUTTER_ROUND5_PLAN.md W4).
 * [whole]: the window's width, dp; [lines]: the pages' areas with the handle on its lines, the widest first; [open]: how far
 * the player is open; [fold]: on a foldable, whose column the user folds and which is not there beside the player ([ColumnFold]).
 */
internal class ColumnWay(private val whole: Float, private val lines: List<Float>, val fold: ColumnFold? = null, private val open: () -> Float) {
    private var room by mutableStateOf<PagesRoom?>(null)
    /** Where the pages' widths are told. */
    fun beside(room: PagesRoom) { this.room = room }
    /** The pages' area beside the player, dp: as they are laid out on this very frame once it stands there, and before that what they will have. */
    private val area: Float get() = room?.let { r -> r.now().takeIf { it < whole - 1f } ?: r.beside() }?.takeIf { it > 0f } ?: lines.firstOrNull() ?: 0f

    /** It has its names beside the player, or most of the way to them. */
    val named by derivedStateOf(structuralEqualityPolicy()) { if (fold != null) !fold.folded else LibraryColumn.names(area, lines) > 0.5f }

    /** It stands beside the player as a rail, or nearer to one than to its names, or the user has it folded: the search field is at the page's foot. */
    val rail by derivedStateOf(structuralEqualityPolicy()) { (fold != null || open() >= 1f) && !named }

    /** How much of its names there is now, 0 (a rail) .. 1. */
    fun names(): Float = if (fold != null) 1f - fold.slim() else 1f - open().coerceIn(0f, 1f) * (1f - LibraryColumn.names(area, lines))
    /** How wide it is now, dp. */
    fun width(): Float = LibraryColumn.width(names())
    /** How much of that has gone out at the window's left, 0 .. 1. */
    fun gone(): Float = fold?.gone() ?: 0f

    /** How much there is of the row that plays, along the window's foot ([PlayBar.shows]). */
    fun row(): Float = PlayBar.shows(open())
    /** How far the column's foot is over the window's for that row, 0 .. 1: it goes down as long as the player opens, not in the few frames the row goes out in. */
    fun foot(): Float = 1f - Layout.smooth(open().coerceIn(0f, 1f))

    /** What of the window's foot the search field by a rail stands over, dp, as [Dock.footField] takes it: the row that plays, where a [song] does and the rail is there with the player down. */
    fun under(win: WindowSpec, song: Boolean): Float = if (fold != null && song) PlayBar.room(win) - Dock.RAISE else win.insets.bottom

    /** How wide the column is, and a page beside it, in an [area] beside the player. */
    private fun side(area: Float): Float = if (fold != null) 0f else LibraryColumn.width(LibraryColumn.names(area, lines))
    private fun page(area: Float): Float = LibraryColumn.page(area, side(area))

    private val down = Head()
    private val folded = Head(LibraryColumn.RAIL_W)
    private val stood = object : Head() {
        override val start: Dp get() = side(area).dp
        override val end: Dp get() = area.let { it - side(it) - page(it) }.dp
    }
    private open inner class Head(w: Float = LibraryColumn.NAMED_W) : PageHead(start = w.dp, cards = LibraryColumn.CARD_MIN, songs = true, startNow = { (width() * (1f - gone())).dp })
    /**
     * What is beside a page with the player standing there ([player]) or not: the same one for every width the handle gives it.
     * By a column the user folds, the page is laid out for where it is going to and goes there; under one that leaves for the
     * player it stays as wide as it is until the player stands there.
     */
    fun head(player: Boolean): PageHead = if (player) stood else if (fold?.folded == true) folded else down

    /** The area a page at an [area] rests in ([SplitMove.rest]). */
    fun rest(area: Float): Float = SplitMove.rest(area, lines, ::page)
    /** The pages' way to the player beside them, at rest with an [area] ([SplitMove]); [now]: what they have on this frame ([PagesRoom.beside]). */
    fun move(area: Float, now: () -> Float): SplitMove = SplitMove(open, page(area), lines.map(::page), { page(now()) }, area)
}

/** The window's column, or null where the tabs are at the foot ([LibraryColumn.on]). */
@Composable
internal fun rememberColumnWay(kind: WindowKind, win: WindowSpec, motion: PlayerMotion, prefs: SharedPreferences): ColumnWay? =
    if (!LibraryColumn.on(kind, win)) null else SplitShare.pageWidths(kind, win).let { lines -> remember(win.w, lines, motion, LibraryColumn.leaves(kind, win)) {
        val fold = if (!LibraryColumn.leaves(kind, win)) null else
            ColumnFold(motion, prefs.getBoolean(ColumnFold.PREF, false)) { prefs.edit().putBoolean(ColumnFold.PREF, it).apply() }
        ColumnWay(win.w, lines, fold) { motion.open.value }
    } }
