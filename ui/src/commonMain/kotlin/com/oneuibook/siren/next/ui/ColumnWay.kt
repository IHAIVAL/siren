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
 * the player is open; [over]: it comes over the whole window, column and pages and all, and nothing here goes by it; [takes], [pane]: the room at the window's right that
 * what is open there with the player down takes ([SidePane.now]), under the finger too; [fold]: the user's own way with it
 * ([ColumnFold]): folded it is a rail everywhere, and a foldable's is one beside that pane.
 */
internal class ColumnWay(private val whole: Float, private val lines: List<Float>, private val takes: () -> Float, val over: Boolean, val fold: ColumnFold,
                         /** What that takes standing still ([SidePane.room]). */ private val stands: () -> Float = takes, private val open: () -> Float) {
    private var room by mutableStateOf<PagesRoom?>(null)
    val pane: Float get() = takes()
    /** Where the pages' widths are told. */
    fun beside(room: PagesRoom) { this.room = room }
    /** The pages' area beside the player, dp: as they are laid out on this very frame once it stands there, and before that what they will have. */
    private val area: Float get() = room?.let { r -> r.now().takeIf { it < whole - 1f } ?: r.beside() }?.takeIf { it > 0f } ?: lines.firstOrNull() ?: 0f

    /** It has its names beside the player, or most of the way to them. */
    val named by derivedStateOf(structuralEqualityPolicy()) { !fold.folded && has(area) > 0.5f }

    /** It stands beside the player as a rail, or nearer to one than to its names, or the user has it folded, or it has left: the search field is at the page's foot. */
    val rail by derivedStateOf(structuralEqualityPolicy()) { fold.folded || fold.away || !over && open() >= 1f && !named }
    /** The button that folds it does something: where the player leaves no room for its names there is nothing to unfold. */
    val turns by derivedStateOf(structuralEqualityPolicy()) { !rail || fold.over || fold.away || fold.folded && (over || open() < 1f || has(area) > 0.5f) }

    /** How much of its names there is room for beside the player, with an [area] there. */
    private fun has(area: Float): Float = if (over) 1f else LibraryColumn.names(area, lines)

    /** How much of its names there is now, 0 (a rail) .. 1. */
    fun names(): Float = (if (over) 1f else 1f - open().coerceIn(0f, 1f) * (1f - has(area))) * (1f - fold.slim())
    /** How wide it is now, dp. */
    fun width(): Float = LibraryColumn.width(names())
    /** Where a page stands by it now, dp. */
    fun stood(): Float = fold.cleared().let { width() * (1f - it) + LibraryColumn.RAIL_W * it }

    /** How much there is of the row that plays, along the window's foot ([PlayBar.shows]). */
    fun row(): Float = PlayBar.shows(open())
    /** And of the place it has under the page's card: as the player settles the card goes down over it. */
    fun strip(): Float = if (over) 1f else PlayBar.stands(open())

    /**
     * How far over its place at the page's foot ([Dock.footField]) the search field by the rail stands now, dp: with the column
     * folded and the player down it is over the row that plays, where there is a [song]; it goes down with the column's own
     * foot. [most]: all of it, whatever the player does.
     */
    fun lift(win: WindowSpec, song: Boolean, most: Boolean = false): Float =
        if (song && (fold.folded || fold.away)) (PlayBar.room(win) - Dock.RAISE - win.insets.bottom).coerceAtLeast(0f) * (if (most || over) 1f else strip()) else 0f

    /** How wide the column is, and a page beside it, in an [area] beside the player. */
    private fun side(area: Float): Float = LibraryColumn.width(if (fold.folded) 0f else LibraryColumn.names(area, lines))
    private fun page(area: Float): Float = LibraryColumn.page(area, side(area))

    private val down = Head()
    private val folded = Head(LibraryColumn.RAIL_W)
    // (the same ones for every width the panel's handle gives them, as [besidePlayer])
    private val narrowed = Beside(LibraryColumn.NAMED_W)
    private val both = Beside(LibraryColumn.RAIL_W)
    // (what of the window is not the page's has the panel in it as it stands, not under the finger: a page laid out for the
    // window's width minus the column alone went on under the panel, 26.1229.4; it is laid out once more as the finger lets go)
    private inner class Beside(w: Float) : Head(w) { override val end: Dp get() = pane.dp; override val whole: Dp get() = (start.value + stands()).dp; override val rests: Boolean get() = true }
    private val besidePlayer = object : Head() {
        override val start: Dp get() = side(area).dp
        override val end: Dp get() = area.let { it - side(it) - page(it) }.dp
    }
    private open inner class Head(w: Float = LibraryColumn.NAMED_W) : PageHead(start = w.dp, cards = LibraryColumn.CARD_MIN, songs = true,
        startNow = { stood().dp })
    /**
     * What is beside a page with the player standing there ([player]) or not, or with [aside] in its place: the same one for every width the handle gives it.
     * By a column the user folds, the page is laid out for where it is going to and goes there.
     */
    fun head(player: Boolean, aside: Boolean = false): PageHead = if (player) besidePlayer else if (aside) (if (fold.wide || fold.leaves) both else narrowed) else if (fold.wide) folded else down
    /** Beside the panel it is the rail. */
    private val slim: Boolean get() = fold.folded || fold.leaves

    /** The pages' way to what opens beside them with the player down ([SidePane]), [k] of it, which takes [room]: what is on them goes with it to where they have it there, as with the player. */
    fun aside(room: Float, k: () -> Float): SplitMove = SplitMove(k, whole - (if (slim) LibraryColumn.RAIL_W else LibraryColumn.NAMED_W) - room, area = whole)
    /**
     * The pages' way as the user folds the column or takes it out again ([ColumnFold.turning]), null else: they are laid out as beside the rail all the way, and
     * what is on them goes to and from where the column with its names leaves it, as beside the panel ([aside]).
     */
    fun turning(): SplitMove? = if (!fold.turning) null else whole.let { w -> SplitMove({ 1f - fold.slim() }, w - LibraryColumn.NAMED_W - stands(), area = w, cards = false) }
    /** The area a page at an [area] rests in ([SplitMove.rest]). */
    fun rest(area: Float): Float = SplitMove.rest(area, lines, ::page)
    /** The pages' way to the player beside them, at rest with an [area] ([SplitMove]); [now]: what they have on this frame ([PagesRoom.beside]). */
    fun move(area: Float, now: () -> Float): SplitMove = SplitMove(open, page(area), lines.map(::page), { page(now()) }, area)
}

/** The window's column, or null where the tabs are at the foot ([LibraryColumn.on]). */
@Composable
internal fun rememberColumnWay(kind: WindowKind, win: WindowSpec, motion: PlayerMotion, prefs: SharedPreferences, /** The fold in the window as it was ([ShellWay.last]). */ before: ColumnFold? = null): ColumnWay? =
    if (!LibraryColumn.on(kind)) null else SplitShare.pageWidths(kind, win).let { lines -> LibraryColumn.leaves(win).let { leaves -> remember(win, lines, motion, leaves) {
        val fold = ColumnFold(motion, leaves, prefs.getBoolean(ColumnFold.PREF, false), before) { prefs.edit().putBoolean(ColumnFold.PREF, it).apply() }
        ColumnWay(win.w, lines, { SidePane.now(win) }, !kind.split, fold, { SidePane.room(win) }) { motion.open.value }
    } } }
