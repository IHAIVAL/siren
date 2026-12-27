package com.oneuibook.siren.next.ui

import android.content.SharedPreferences
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.browse.PageHead
import com.oneuibook.siren.next.browse.SplitMove
import com.oneuibook.siren.next.layout.Layout
import com.oneuibook.siren.next.layout.LibraryColumn
import com.oneuibook.siren.next.layout.SplitShare
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.layout.lerp
import kotlinx.coroutines.flow.collectLatest

/**
 * Where the library's column and the pages beside it are ([LibraryColumn]). With the player down it has its names; beside
 * the player it has them where the pane, standing or on its way to a line, leaves the pages the room ([PlayerMotion.paneRests]),
 * else it is a rail. A finger that has the handle changes nothing of it.
 *
 * What is composed goes by [named] alone, which turns once as the pane sets out: the page is then laid out for the end of the
 * way. How wide the column is on it ([width]) is read as things are placed and drawn, and nothing is laid out anew for it.
 * [open]: how far the player is open.
 */
internal class ColumnWay(area: Float, private val open: () -> Float) {
    /** It has its names beside the player. */
    var named by mutableStateOf(LibraryColumn.named(area))
        private set
    private val names = Animatable(if (named) 1f else 0f)

    /** How much of its names there is now, 0 (a rail) .. 1. */
    fun names(): Float = 1f - open().coerceIn(0f, 1f) * (1f - names.value)
    /** How wide it is now, dp. */
    fun width(): Float = lerp(LibraryColumn.RAIL_W, LibraryColumn.NAMED_W, names())

    /** How much there is of the row that plays, along the window's foot ([PlayBar.shows]). */
    fun row(): Float = PlayBar.shows(open())
    /** How far the column's foot is over the window's for that row, 0 .. 1: it goes down as long as the player opens, not in the few frames the row goes out in. */
    fun foot(): Float = 1f - Layout.smooth(open().coerceIn(0f, 1f))

    /** How wide it is where the pages come to rest: beside the player ([beside]), or without it. */
    fun rest(beside: Boolean): Float = LibraryColumn.width(!beside || named)

    /** The pane goes to where the pages have an [area] beside it: with it where it is seen, else at once. */
    suspend fun goes(area: Float) {
        named = LibraryColumn.named(area)
        val to = if (named) 1f else 0f
        if (names.targetValue == to && names.value == to) return
        if (open() <= 0f) names.snapTo(to) else names.animateTo(to, tween(SHARE_GLIDE_MS, easing = PlayerMotion.EASE))
    }

    /** What is beside a page in an [area] with the player standing there ([beside]) or not. */
    fun head(area: Float, beside: Boolean): PageHead {
        val at = rest(beside)
        return PageHead(start = at.dp, end = (area - at - LibraryColumn.page(area, at)).dp, whole = LibraryColumn.NAMED_W.dp, cards = LibraryColumn.CARD_MIN, songs = true, startNow = { width().dp })
    }

    /** The pages' way to an [area] beside the player ([SplitMove]), whose handle leaves them [lines] at its places. */
    fun move(area: Float, lines: List<Float>): SplitMove =
        rest(true).let { at -> SplitMove(open, LibraryColumn.page(area, at), lines.map { LibraryColumn.page(it, at) }, area) }
}

/** The window's column, or null where the tabs are at the foot ([LibraryColumn.on]). */
@Composable
internal fun rememberColumnWay(kind: WindowKind, win: WindowSpec, motion: PlayerMotion, prefs: SharedPreferences): ColumnWay? {
    if (!LibraryColumn.on(kind, win.w)) return null
    val way = remember(win.w, motion) {
        val share = Snapshot.withoutReadObservation { SplitShare.resolve(kind, win.w, keptShare(prefs, kind, win.w, motion.panelThere)) }
        ColumnWay(SplitShare.pages(win.w, share)) { motion.open.value }
    }
    LaunchedEffect(way) {
        // (told by another window's pane, it says nothing of this one)
        snapshotFlow { motion.paneRests?.takeIf { it.w == win.w }?.let { SplitShare.pages(win.w, it.share) } }.collectLatest { if (it != null) way.goes(it) }
    }
    return way
}
