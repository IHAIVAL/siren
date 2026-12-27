package com.oneuibook.siren.next.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
 * How wide it is on the player's way ([width]) is read as things are placed and drawn, and nothing is laid out anew for it.
 * [lines]: the pages' areas with the handle on its lines, the widest first; [open]: how far the player is open.
 */
internal class ColumnWay(private val lines: List<Float>, private val open: () -> Float) {
    /** The pages' area beside the player, dp, told where they are composed. */
    private var area by mutableFloatStateOf(lines.firstOrNull() ?: 0f)
    fun beside(area: Float) { this.area = area }

    /** It has its names beside the player, or most of the way to them. */
    val named by derivedStateOf { LibraryColumn.names(area, lines) > 0.5f }

    /** How much of its names there is now, 0 (a rail) .. 1. */
    fun names(): Float = 1f - open().coerceIn(0f, 1f) * (1f - LibraryColumn.names(area, lines))
    /** How wide it is now, dp. */
    fun width(): Float = LibraryColumn.width(names())

    /** How much there is of the row that plays, along the window's foot ([PlayBar.shows]). */
    fun row(): Float = PlayBar.shows(open())
    /** How far the column's foot is over the window's for that row, 0 .. 1: it goes down as long as the player opens, not in the few frames the row goes out in. */
    fun foot(): Float = 1f - Layout.smooth(open().coerceIn(0f, 1f))

    /** How wide a page is in an [area] beside the player. */
    private fun page(area: Float): Float = LibraryColumn.page(area, LibraryColumn.width(LibraryColumn.names(area, lines)))

    /** What is beside a page in an [area] with the player standing there ([player]) or not. */
    fun head(area: Float, player: Boolean): PageHead {
        val at = LibraryColumn.width(if (player) LibraryColumn.names(area, lines) else 1f)
        return PageHead(start = at.dp, end = (area - at - LibraryColumn.page(area, at)).dp, whole = LibraryColumn.NAMED_W.dp, cards = LibraryColumn.CARD_MIN, songs = true, startNow = { width().dp })
    }

    /** The pages' way to an [area] beside the player ([SplitMove]). */
    fun move(area: Float): SplitMove = SplitMove(open, page(area), lines.map(::page), area)
}

/** The window's column, or null where the tabs are at the foot ([LibraryColumn.on]). */
@Composable
internal fun rememberColumnWay(kind: WindowKind, win: WindowSpec, motion: PlayerMotion): ColumnWay? =
    if (!LibraryColumn.on(kind, win.w)) null else remember(win.w, motion) { ColumnWay(SplitShare.pageWidths(kind, win.w)) { motion.open.value } }
