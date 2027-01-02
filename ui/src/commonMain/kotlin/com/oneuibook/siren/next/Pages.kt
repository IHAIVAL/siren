package com.oneuibook.siren.next

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxSize
import com.oneuibook.siren.next.look.glassSource
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.rememberHazeState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseHost
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.ui.Dock
import com.oneuibook.siren.next.ui.rememberBarFold
import com.oneuibook.siren.next.browse.LocalPageHead
import com.oneuibook.siren.next.browse.PagesGroundFollows
import com.oneuibook.siren.next.browse.collectWhileSeen
import com.oneuibook.siren.next.browse.pageStart
import com.oneuibook.siren.next.settings.Ground
import com.oneuibook.siren.next.browse.PillPlace
import com.oneuibook.siren.next.ui.BottomBar
import com.oneuibook.siren.next.ui.ColumnWay
import com.oneuibook.siren.next.ui.LibrarySide
import com.oneuibook.siren.next.ui.PlayBar
import com.oneuibook.siren.next.ui.SidePane
import com.oneuibook.siren.next.ui.pictureWhile

/**
 * What the pages do while the player comes over them (user 12-23 "하단바 올리기", docs/CIDER_MOTION_PLAN.md 8-3, as Cider's in
 * the user's recording), by how far it is open. They are drawn smaller about their middle, never laid out again.
 */
internal object UnderPlayer {
    /** How much smaller they are once it is open. */
    const val SHRINK = 0.08f
    /** Their corners there, dp. */
    const val CORNER = 20f
    /** The share of the opening by which the tabs have gone down out of the window. */
    const val SINK_BY = 0.35f

    fun scale(open: Float) = 1f - SHRINK * open.coerceIn(0f, 1f)
    fun corner(open: Float) = CORNER * open.coerceIn(0f, 1f)
    /** The tabs' way down, 0..1. */
    fun sink(open: Float) = (open / SINK_BY).coerceIn(0f, 1f)
    /** Whether the status bar ([bar] dp) of a window [h] dp tall has more of the black behind the pages than of them. */
    fun blackAtBar(open: Float, h: Float, bar: Float) = bar > 0f && h * (1f - scale(open)) / 2f > bar / 2f
}

/** The browse pages with the bottom bar over their foot; scrolling down folds the bar (Settings > bottom bar). */
@Composable
internal fun Pages(
    app: SirenApp, mod: Modifier, win: WindowSpec, kind: WindowKind, actions: BrowseActions, playerOpen: Boolean,
    barFolded: androidx.compose.runtime.MutableState<Boolean>, barCovered: () -> Boolean,
    lift: (Float) -> Unit, letGo: (Float) -> Unit, move: com.oneuibook.siren.next.browse.SplitMove?,
    /** The library's column at the pages' left ([LibrarySide]), in place of the tabs at the foot; null: they are there. */
    column: ColumnWay? = null,
    /** With it, what plays along the window's foot ([PlayBar]), under the pages' card, and over their right end what one of its buttons opened ([SidePane]). */
    row: @Composable () -> Unit = { },
    /** How they make room for that; null: it has no place in this window. */
    aside: SidePane.Way? = null,
    /** The window has just come to have the column, or to have it no more: both it and the tabs are there until it has come or gone ([com.oneuibook.siren.next.ui.ShellWay]). */
    comes: com.oneuibook.siren.next.ui.ShellComes? = null,
    /** A finger went down on the music bar. */
    miniDown: () -> Unit = {},
    /** That finger is gone again. */
    miniUp: () -> Unit = {},
    /** How far the player that comes over the pages is open ([UnderPlayer]; read as they are drawn); 0 where it stands beside them. */
    under: () -> Float = { 0f },
    /** Nothing behind the pages moves by itself (the glow of home's ground does not breathe). */
    still: Boolean = false,
    /** It is made ready to come over them, or to leave them ([com.oneuibook.siren.next.ui.PlayerMotion.ahead]): they are as they will be on its way. */
    ready: () -> Boolean = { false },
    /** They are the picture they are on that way, though it does not start now ([com.oneuibook.siren.next.ui.PlayerMotion.pictured], [com.oneuibook.siren.next.ui.PlayerMotion.pagesKept]). */
    pictured: () -> Boolean = ready,
    /** How wide they are laid out on this frame, dp, where the shell knows it ([com.oneuibook.siren.next.ui.PagesRoom.now]); null: only once they are measured. */
    pageW: (() -> Float)? = null,
    openPlayer: () -> Unit,
) {
    val m = app.browse
    // (docs/ALBUM_STUTTER_PLAN.md S6: under the player standing open over all of them the pages stay made; what plays there
    // composes nothing here until it rests)
    val seen = remember(under, ready) { { under() < 1f || ready() } }
    val s by app.store.state.collectWhileSeen(seen)
    val collapses by m.nav.collapses.collectAsState()
    var folded by barFolded
    // (docs/PREVIEW_FEED_PLAN.md 2.2: a swipe there goes to another song and says nothing of the bar, which is one line as
    // long as the page is shown)
    val previewing by remember(m) { androidx.compose.runtime.derivedStateOf { m.previewing } }
    val wasPreviewing = remember { booleanArrayOf(false) }
    androidx.compose.runtime.SideEffect {
        if (previewing) folded = true else if (wasPreviewing[0]) folded = false
        wasPreviewing[0] = previewing
    }
    val fold = remember(collapses) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                com.oneuibook.siren.next.look.Moving.scroll()
                if (previewing) return Offset.Zero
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
    val searching = m.searching
    if (Ground.now == Ground.PICTURE) PagesGroundFollows(m.ground, app.store.state, app.art.ready, remember(under) { { under() >= 1f } })
    BoxWithConstraints(mod) {
        // (beside the library's column, or beside the bar standing at the right: the pages' backgrounds go on under it, what
        // is on them ends at its side; at the left it starts clear of a camera's hole there)
        val stand = win.insets.takeIf { Dock.stands(win) }
        val arrives = comes?.arrives == true
        val head = if (comes != null) comes.head else if (column != null) column.head(playerOpen, aside?.narrow == true)
            else if (stand == null) LocalPageHead.current else remember(stand.left, stand.right) {
                val x = stand.left.dp
                com.oneuibook.siren.next.browse.PageHead(start = x, end = (stand.right + Dock.STAND_ROOM).dp) { x }
            }
        val w = (maxWidth - head.start - head.end).value
        // (the bar has the window without that: narrower pages than this mean the player beside them)
        val room = win.w - head.whole.value
        @Suppress("NAME_SHADOWING") val folded = (folded || previewing) && !searching
        val h = maxHeight.value
        // on a split the player is beside the pages: no music bar there
        val music = (s.track != null || m.opening != null) && (!kind.split || !playerOpen)
        // the old Dock: the tablet row in a tablet-sized window (wide, ≥ 840dp: Classic.tabletDock)
        val tablet = com.oneuibook.siren.next.layout.Classic.tabletDock(win.w, win.h)
        val places by m.nav.places.collectAsState()
        val folds = folded && collapses && music && Dock.folds(win.w, win.h)
        // (the music bar on its way out is there as it was: none where the player stood beside the pages)
        val pill = music && !(arrives && aside?.narrow == true)
        val barGeo = Dock.geometry(if (stand != null) win.w else w, h, foot, tablet, places.size + 1, if (pill) 1f else 0f, if (folds) 1f else 0f, if (stand != null) win.w else room, stand = stand)
        // (beside the standing bar only the navigation inset is left to keep clear of at the foot; so it is beside the column
        // while there is no song, and with one the row's room stays as the player opens and shuts, that no page moves by it)
        val song = s.track != null || m.opening != null
        val barH = if (stand != null || column != null && !song) foot else if (column != null) PlayBar.room(win) else Dock.chrome(barGeo, h)
        // (the search page's foot while another page is shown: the bar is never folded there, and one folded over a page of the
        // results would have the results made ready with less room at their end, and come back to another place)
        val searchH = if (folds && stand == null && column == null) Dock.chrome(Dock.geometry(w, h, foot, tablet, places.size + 1, if (music) 1f else 0f, 0f, room), h) else barH
        // (what the bar covers unfolded and with its music, whatever it shows now: a head that stands beside its songs keeps clear of it)
        val barRoom = remember(stand != null, column != null, win, h, foot, tablet, room) {
            if (stand != null) 0f else if (column != null) PlayBar.room(win) else Dock.chrome(Dock.geometry(room, h, foot, tablet, 1, 1f, 0f, room), h)
        }
        // (the bar and the pages' foot under it go by the one fold)
        val barFold = rememberBarFold(folds)
        val pillPlace = remember(h, foot, tablet, room, raise, dens, column, win, arrives) {
            if (column == null || arrives) Dock.pillPlace(h, foot, tablet, room, { barFold.value }) { raise() / dens.density }
            // (the pages' card ends over the row's place, nothing of them is behind it: nothing to back)
            else PlayBar.room(win).let { r -> PillPlace({ r }, { r }) { 0f } }
        }
        val fieldPlace = remember(barGeo.stand, column, pillPlace, barH, win, h, foot, raise, dens, song, playerOpen) {
            val up = { raise() / dens.density }
            // (by the column's rail it is at the page's foot, by its names it is not: asked as the page is laid out, that the column
            // folding under the handle composes no page. Its height over the foot alone is asked, whatever the page's width)
            // (folded with the player down it is over the row that plays; the list's end stays there until the player stands beside it)
            if (column != null) Dock.footField(0f, win.w, h, foot).let { b -> Dock.fieldPlace(b, h) { maxOf(up(), column.lift(win, song)) }.let { f ->
                PillPlace({ if (column.rail) f.top() else pillPlace.top() }, { if (column.rail) f.foot() else pillPlace.foot() },
                    { if (column.rail) h - b.t + maxOf(up(), if (playerOpen) 0f else column.lift(win, song, most = true)) else barH + up() }) { if (column.rail) f.shows() else pillPlace.shows() }
            } }
            else barGeo.stand?.let { Dock.fieldPlace(it, h, up) }
        }
        // (how the page's card stands on the ground; the row's place comes with the first song as the row does)
        val rowIn = androidx.compose.animation.core.animateFloatAsState(if (song) 1f else 0f, androidx.compose.animation.core.tween(PlayBar.COMES_MS), label = "rowIn")
        val shown = column ?: comes?.column
        val card = remember(shown, win, aside, comes) {
            if (shown == null) null else com.oneuibook.siren.next.layout.Cards.let { c ->
                val side = c.side(win); val row = PlayBar.room(win)
                com.oneuibook.siren.next.browse.PageCard(win.w, win.h, com.oneuibook.siren.next.layout.Layout.splitR(win), c.top(win), side, { aside?.takes() ?: 0f }, comes?.k ?: { 1f }) { maxOf(side, row * rowIn.value * shown.strip()) }
            }
        }
        val cover = remember(s.palette) { s.palette.corners.take(3) }
        // (the pages are what the bars' frost blurs, old Glass.Backdrop)
        val backdrop = rememberHazeState()
        // (the width of [w] by the shell's own word, the pixels it is laid out in)
        val widthNow = remember(pageW, head, dens) { pageW?.let { of -> { with(dens) { of().dp.roundToPx().toDp() - head.start - head.end }.value } } }
        // (the pages size their cards for the app's window, as the shell measured it)
        androidx.compose.runtime.CompositionLocalProvider(com.oneuibook.siren.next.browse.LocalWin provides com.oneuibook.siren.next.browse.Win(win.w, win.h, win.sideForms, kind == WindowKind.TABLET_WIDE && !com.oneuibook.siren.next.layout.LibraryColumn.leaves(win)),
            com.oneuibook.siren.next.browse.LocalBarRoom provides barRoom,
            com.oneuibook.siren.next.browse.LocalSplitMove provides move,
            LocalPageHead provides head,
            com.oneuibook.siren.next.browse.LocalPillPlace provides pillPlace.takeIf { stand == null && (column == null || arrives) },
            // (3.7.0 S4: Settings > 플레이어 화면's preview: this window, and whether the player is beside the pages now)
            com.oneuibook.siren.next.settings.LocalPreviewHost provides com.oneuibook.siren.next.settings.PreviewHost(win, kind.split && playerOpen),
            // (b105 item 7: the rails size their cards for the pages' own width)
            com.oneuibook.siren.next.browse.LocalPageW provides w,
            com.oneuibook.siren.next.browse.LocalPageWNow provides widthNow,
            // (12-12 item 2: the song rows' playing mark)
            com.oneuibook.siren.next.browse.LocalNowPlaying provides com.oneuibook.siren.next.browse.nowPlaying(m.opening, s.track?.id?.value, s.playback.playing,
                s.track?.let { com.oneuibook.siren.next.ytm.YtmFallback.standsFor(it.id.value) }, s.track?.artUrl)) {
            val pagePad = remember(barH, raise, dens) { com.oneuibook.siren.next.browse.FootPadding { barH.dp + with(dens) { raise().toDp() } } }
            val searchPad = if (searchH == barH) pagePad else remember(searchH, raise, dens) { com.oneuibook.siren.next.browse.FootPadding { searchH.dp + with(dens) { raise().toDp() } } }
            // (the same ones each time: another width alone does not compose the pages, docs/STUTTER_ROUND5_PLAN.md W4)
            val onWay = remember(under, pictured, column) {
                (if (column != null) Modifier else Modifier.underPlayer(under)).pictureWhile(com.oneuibook.siren.next.look.Without.PAGE_PICTURE) { pictured() || under().let { it > 0f && it < 1f } }
            }
            BrowseHost(m, actions, Modifier.fillMaxSize().glassSource(backdrop).then(onWay).nestedScroll(fold),
                padding = pagePad, search = searchPad, field = fieldPlace, cover = cover, sheets = false, card = card,
                // (2.5.1 A-1: home's glow rests while the full player covers the pages; beside them, in the split, it goes on.
                // ALBUM_STUTTER_PLAN S2: from the first step of the player's way on)
                paused = { still || under() > 0f || !kind.split && barCovered() },
                beneath = remember(under, ready) { { under().let { if (it >= 1f && !ready()) true else if (it <= 0f) false else null } } })
        }
        // (a column that leaves and one that stays are made each for itself: a window that turns from the one to the other has the other's from the start)
        if (shown != null) androidx.compose.runtime.key(shown.fold.leaves) {
            val page = rememberUpdatedState(w)
            // (on its way out it goes as it stood)
            if (column != null) shown.fold.Runs()
            LibrarySide(app, actions, shown, win, h, remember { { page.value } }, song, backdrop, raise, comes?.k ?: { 1f })
            row()
        }
        val bars = comes?.let { c -> (h - minOf(barGeo.pill.t, barGeo.mini?.t ?: h) + SINKS_PAST).let { by -> { by * c.k() } } }
        if (column == null || arrives) BottomBar(app, m, if (stand != null) win.w else w, h, barFold, foot, tablet, openPlayer,
            if (stand != null) Modifier else if (bars != null) Modifier.testTag(TAG_BAR_WAY).offset { androidx.compose.ui.unit.IntOffset(0, bars().dp.roundToPx() - raise()) }
            else Modifier.pageStart(head).offset { androidx.compose.ui.unit.IntOffset(0, -raise()) }, showMusic = pill, windowW = if (stand != null) win.w else room,
            onOpenDrag = lift, onOpenRelease = letGo, backdrop = backdrop, miniCovered = barCovered, onMiniDown = miniDown, onMiniUp = miniUp, sink = { UnderPlayer.sink(under()) }, seen = seen,
            stand = stand, raise = raise, besideW = move?.toW?.takeIf { kind.split })
    }
}

/** The tabs and the music bar on their way out for the library's column, or back. */
internal const val TAG_BAR_WAY = "bar_way"
/** How far past the window's foot the bar goes as it leaves for the library's column, dp: its shadow is gone with it. */
private const val SINKS_PAST = 16f

/**
 * The pages [open] of the way under the player ([UnderPlayer]); as if nothing were here while it is shut. On the way they are
 * one picture that is made smaller, not drawn again at each size (docs/ALBUM_STUTTER_PLAN.md S2): a layer of its own within
 * this one, made before the way starts and not touched on it (docs/PLAYER_STUTTER_PLAN.md T1).
 *
 * The picture is drawn smaller; the pages themselves stay where they are. As a layer's own scale each step of the way was
 * another place in the window for everything on them: every glass tile of home looked again at what lies behind it and was
 * drawn anew, and all of the page was entered again in Compose's list of places (12 % and 6 % of the main thread's time on the
 * user's 3.17.0, docs/PLAYER_STUTTER_PLAN.md §10, T3).
 */
private fun Modifier.underPlayer(open: () -> Float): Modifier = graphicsLayer { }.drawWithContent {
    val k = open()
    if (k <= 0f) { drawContent(); return@drawWithContent }
    val pages = this
    val s = UnderPlayer.scale(k)
    val shape = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(UnderPlayer.corner(k).dp.toPx()))) }
    withTransform({
        scale(s, s)
        clipPath(shape)
    }) { pages.drawContent() }
}
