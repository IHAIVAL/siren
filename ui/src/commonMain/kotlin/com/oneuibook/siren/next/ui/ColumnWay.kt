package com.oneuibook.siren.next.ui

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
 * the player is open; [over]: it comes over the whole window, column and pages and all, and nothing here goes by it; [pane]: the room at the window's right that what is open there with the player down takes ([SidePane.room]).
 */
internal class ColumnWay(private val whole: Float, private val lines: List<Float>, private val pane: Float, private val over: Boolean, private val open: () -> Float) {
    private var room by mutableStateOf<PagesRoom?>(null)
    /** Where the pages' widths are told. */
    fun beside(room: PagesRoom) { this.room = room }
    /** The pages' area beside the player, dp: as they are laid out on this very frame once it stands there, and before that what they will have. */
    private val area: Float get() = room?.let { r -> r.now().takeIf { it < whole - 1f } ?: r.beside() }?.takeIf { it > 0f } ?: lines.firstOrNull() ?: 0f

    /** It has its names beside the player, or most of the way to them. */
    val named by derivedStateOf(structuralEqualityPolicy()) { LibraryColumn.names(area, lines) > 0.5f }

    /** It stands beside the player as a rail, or nearer to one than to its names: the search field is at the page's foot. */
    val rail by derivedStateOf(structuralEqualityPolicy()) { !over && open() >= 1f && !named }

    /** How much of its names there is now, 0 (a rail) .. 1. */
    fun names(): Float = if (over) 1f else 1f - open().coerceIn(0f, 1f) * (1f - LibraryColumn.names(area, lines))
    /** How wide it is now, dp. */
    fun width(): Float = LibraryColumn.width(names())

    /** How much there is of the row that plays, along the window's foot ([PlayBar.shows]). */
    fun row(): Float = PlayBar.shows(open())
    /** And of the place it has under the page's card: as the player settles the card goes down over it. */
    fun strip(): Float = if (over) 1f else PlayBar.stands(open())

    /** How wide the column is, and a page beside it, in an [area] beside the player. */
    private fun side(area: Float): Float = LibraryColumn.width(LibraryColumn.names(area, lines))
    private fun page(area: Float): Float = LibraryColumn.page(area, side(area))

    private val down = Head()
    private val narrowed = Head(pane.dp)
    private val stood = object : Head() {
        override val start: Dp get() = side(area).dp
        override val end: Dp get() = area.let { it - side(it) - page(it) }.dp
    }
    private open inner class Head(room: Dp = 0.dp) : PageHead(start = LibraryColumn.NAMED_W.dp, end = room, cards = LibraryColumn.CARD_MIN, songs = true, startNow = { width().dp })
    /** What is beside a page with the player standing there ([player]) or not, or with [aside] in its place: the same one for every width the handle gives it. */
    fun head(player: Boolean, aside: Boolean = false): PageHead = if (player) stood else if (aside) narrowed else down

    /** The area a page at an [area] rests in ([SplitMove.rest]). */
    fun rest(area: Float): Float = SplitMove.rest(area, lines, ::page)
    /** The pages' way to the player beside them, at rest with an [area] ([SplitMove]); [now]: what they have on this frame ([PagesRoom.beside]). */
    fun move(area: Float, now: () -> Float): SplitMove = SplitMove(open, page(area), lines.map(::page), { page(now()) }, area)
}

/** The window's column, or null where the tabs are at the foot ([LibraryColumn.on]). */
@Composable
internal fun rememberColumnWay(kind: WindowKind, win: WindowSpec, motion: PlayerMotion): ColumnWay? =
    if (!LibraryColumn.on(kind, win.w)) null else SplitShare.pageWidths(kind, win).let { lines -> remember(win.w, lines, motion) { ColumnWay(win.w, lines, SidePane.room(win), !kind.split) { motion.open.value } } }
