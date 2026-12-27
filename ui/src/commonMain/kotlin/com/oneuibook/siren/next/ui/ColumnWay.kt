package com.oneuibook.siren.next.ui

import android.content.SharedPreferences
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
 * With a panel that takes the pane along, the pages stand laid out for the end of the way from its first frame, under a picture
 * of their old look ([PagesStep]), and so does the column: a glide of its own showed it twice.
 * [kept]: the pages' area with the pane where the window had it last; [rests]: where it comes to stand; [open]: how far the player is open.
 */
internal class ColumnWay(kept: Float, private val rests: () -> PlayerMotion.PaneRest?, private val open: () -> Float) {
    /** It has its names beside the player. */
    val named by derivedStateOf { LibraryColumn.named(rests()?.let { SplitShare.pages(it.w, it.share) } ?: kept) }
    private val names = Animatable(Snapshot.withoutReadObservation { to() })
    private fun to() = if (named) 1f else 0f

    /** How much of its names there is now, 0 (a rail) .. 1. */
    fun names(): Float = 1f - open().coerceIn(0f, 1f) * (1f - if (rests()?.atOnce == true) to() else names.value)
    /** How wide it is now, dp. */
    fun width(): Float = lerp(LibraryColumn.RAIL_W, LibraryColumn.NAMED_W, names())

    /** How much there is of the row that plays, along the window's foot ([PlayBar.shows]). */
    fun row(): Float = PlayBar.shows(open())
    /** How far the column's foot is over the window's for that row, 0 .. 1: it goes down as long as the player opens, not in the few frames the row goes out in. */
    fun foot(): Float = 1f - Layout.smooth(open().coerceIn(0f, 1f))

    /** How wide it is where the pages come to rest: beside the player ([beside]), or without it. */
    fun rest(beside: Boolean): Float = LibraryColumn.width(!beside || named)

    /** Its names come and go with the pane where that is seen, else at once. */
    suspend fun goes() = snapshotFlow { rests() }.collectLatest {
        val to = to()
        if (names.targetValue == to && names.value == to) return@collectLatest
        if (it?.atOnce == true || open() <= 0f) names.snapTo(to) else names.animateTo(to, tween(SHARE_GLIDE_MS, easing = PlayerMotion.EASE))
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
        // (told by another window's pane, it says nothing of this one)
        ColumnWay(SplitShare.pages(win.w, share), { motion.paneRests?.takeIf { it.w == win.w } }) { motion.open.value }
    }
    LaunchedEffect(way) { way.goes() }
    return way
}
