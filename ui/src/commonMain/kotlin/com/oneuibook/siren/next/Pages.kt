package com.oneuibook.siren.next

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxSize
import com.oneuibook.siren.next.look.glassSource
import dev.chrisbanes.haze.rememberHazeState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseHost
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.ui.Dock
import com.oneuibook.siren.next.ui.rememberBarFold
import com.oneuibook.siren.next.browse.LocalPageHead
import com.oneuibook.siren.next.browse.pageStart
import com.oneuibook.siren.next.ui.BottomBar

/** The browse pages with the bottom bar over their foot; scrolling down folds the bar (Settings > bottom bar). */
@Composable
internal fun Pages(
    app: SirenApp, mod: Modifier, win: WindowSpec, kind: WindowKind, actions: BrowseActions, playerOpen: Boolean,
    barFolded: androidx.compose.runtime.MutableState<Boolean>, barCovered: () -> Boolean,
    lift: (Float) -> Unit, letGo: (Float) -> Unit, move: com.oneuibook.siren.next.browse.SplitMove?,
    /** Over the pages, given what its glass blurs: the PC's row with the places. The bottom bar is then there only while the music is not beside the pages. */
    top: (@Composable BoxScope.(dev.chrisbanes.haze.HazeState) -> Unit)? = null,
    /** What the music's own row in [top] covers of the pages' foot, dp: there is no bottom bar then. */
    rowRoom: Float? = null,
    /** A finger went down on the music bar. */
    miniDown: () -> Unit = {},
    openPlayer: () -> Unit,
) {
    val m = app.browse
    val s by app.store.state.collectAsState()
    val collapses by m.nav.collapses.collectAsState()
    var folded by barFolded
    val fold = remember(collapses) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                com.oneuibook.siren.next.look.Moving.scroll()
                if (collapses && available.y < -6f) folded = true
                else if (available.y > 6f) folded = false
                return Offset.Zero
            }
        }
    }
    // (0.0.7 feedback 11, the search field in the bar: the bar stands over the keyboard while it is up, and it does not
    // fold in search, old setSearchMode → setCollapsed(false))
    // (search speed plan R8: how far it is up is read as things are placed, never as the pages are composed; every frame
    // of its way up made them all again)
    val dens = LocalDensity.current
    val ime = WindowInsets.ime
    val foot = win.insets.bottom
    val raise: () -> Int = remember(ime, dens, foot) { { (ime.getBottom(dens) - (foot * dens.density).toInt()).coerceAtLeast(0) } }
    // (search speed plan R5: a tapped YouTube Music song's mark until the player has it)
    androidx.compose.runtime.LaunchedEffect(s.track?.id, m.opening) { m.opened(s.track?.id?.value) }
    val searching = m.tab == com.oneuibook.siren.next.browse.Tab.SEARCH
    BoxWithConstraints(mod) {
        // (beside the window's library, where it has one)
        val head = LocalPageHead.current
        val w = (maxWidth - head.start - head.end).value
        @Suppress("NAME_SHADOWING") val folded = folded && !searching
        val h = maxHeight.value
        // on a split the player is beside the pages: no music bar there
        val music = rowRoom == null && (s.track != null || m.opening != null) && (!kind.split || !playerOpen)
        // the old Dock: the tablet row in a tablet-sized window (wide, ≥ 840dp: Classic.tabletDock)
        val tablet = com.oneuibook.siren.next.layout.Classic.tabletDock(win.w, win.h)
        val places by m.nav.places.collectAsState()
        val folds = folded && collapses && music && Dock.folds(win.w, win.h)
        val bar = top == null || music
        val barH = if (!bar) rowRoom ?: 0f else Dock.chrome(Dock.geometry(w, h, foot, tablet, places.size + 1, if (music) 1f else 0f, if (folds) 1f else 0f, win.w), h)
        // (the bar and the pages' foot under it go by the one fold)
        val barFold = rememberBarFold(folds)
        val pillPlace = remember(h, foot, tablet, win.w, raise, dens) { Dock.pillPlace(h, foot, tablet, win.w, { barFold.value }) { raise() / dens.density } }
        val cover = s.palette.corners.take(3)
        // (the pages are what the bars' frost blurs, old Glass.Backdrop)
        val backdrop = rememberHazeState()
        // (the pages size their cards for the app's window, as the shell measured it)
        androidx.compose.runtime.CompositionLocalProvider(com.oneuibook.siren.next.browse.LocalWin provides com.oneuibook.siren.next.browse.Win(win.w, win.h),
            com.oneuibook.siren.next.browse.LocalSplitMove provides move,
            com.oneuibook.siren.next.browse.LocalPillPlace provides pillPlace.takeIf { bar },
            // (3.7.0 S4: Settings > 플레이어 화면's preview: this window, and whether the player is beside the pages now)
            com.oneuibook.siren.next.settings.LocalPreviewHost provides com.oneuibook.siren.next.settings.PreviewHost(win, kind.split && playerOpen),
            // (b105 item 7: the rails size their cards for the pages' own width)
            com.oneuibook.siren.next.browse.LocalPageW provides w,
            // (12-12 item 2: the song rows' playing mark)
            com.oneuibook.siren.next.browse.LocalNowPlaying provides com.oneuibook.siren.next.browse.nowPlaying(m.opening, s.track?.id?.value, s.playback.playing,
                s.track?.let { com.oneuibook.siren.next.ytm.YtmFallback.standsFor(it.id.value) })) {
            val pagePad = remember(barH, raise, dens) { com.oneuibook.siren.next.browse.FootPadding { barH.dp + with(dens) { raise().toDp() } } }
            BrowseHost(m, actions, Modifier.fillMaxSize().glassSource(backdrop).nestedScroll(fold),
                padding = pagePad, cover = cover, sheets = false,
                // (2.5.1 A-1: home's glow rests while the full player covers the pages; beside them, in the split, it goes on)
                paused = { (!kind.split || rowRoom != null) && barCovered() })
        }
        top?.invoke(this, backdrop)
        if (bar) BottomBar(app, m, w, h, barFold, foot, tablet, openPlayer, Modifier.pageStart(head).offset { androidx.compose.ui.unit.IntOffset(0, -raise()) }, showMusic = music, windowW = win.w,
            onOpenDrag = lift, onOpenRelease = letGo, backdrop = backdrop, miniCovered = barCovered, onMiniDown = miniDown)
    }
}
