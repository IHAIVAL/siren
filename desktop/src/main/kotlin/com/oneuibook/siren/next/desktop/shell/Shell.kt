package com.oneuibook.siren.next.desktop.shell

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.CoverEditor
import com.oneuibook.siren.next.browse.ItemSheets
import com.oneuibook.siren.next.browse.Notice
import com.oneuibook.siren.next.browse.LocalBrowseActions
import com.oneuibook.siren.next.browse.LocalDesk
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.LocalPagesCovered
import com.oneuibook.siren.next.browse.LocalWin
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.browse.LyricsEditSheet
import com.oneuibook.siren.next.browse.LyricsInfoSheet
import com.oneuibook.siren.next.browse.LyricsLinkSheet
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.MyMotionSheet
import com.oneuibook.siren.next.browse.Win
import com.oneuibook.siren.next.ci.FrameStats
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.SongNote
import com.oneuibook.siren.next.desktop.Zoomed
import com.oneuibook.siren.next.desktop.design.LocalBeat
import com.oneuibook.siren.next.desktop.design.Way
import com.oneuibook.siren.next.desktop.design.growsFrom
import com.oneuibook.siren.next.desktop.design.rememberBeat
import com.oneuibook.siren.next.desktop.design.GroundBack
import com.oneuibook.siren.next.desktop.design.GroundFollows
import com.oneuibook.siren.next.desktop.design.LocalGround
import com.oneuibook.siren.next.desktop.design.Film
import com.oneuibook.siren.next.desktop.design.Menus
import com.oneuibook.siren.next.desktop.design.PlainSheet
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.Zn
import com.oneuibook.siren.next.desktop.design.chrome
import com.oneuibook.siren.next.desktop.design.Times
import com.oneuibook.siren.next.desktop.design.overCover
import com.oneuibook.siren.next.desktop.design.pane
import com.oneuibook.siren.next.desktop.design.rememberFilm
import com.oneuibook.siren.next.desktop.design.rememberGoing
import com.oneuibook.siren.next.desktop.design.twice
import com.oneuibook.siren.next.desktop.frame.LocalWindowFrame
import com.oneuibook.siren.next.desktop.screens.pc.dropped
import com.oneuibook.siren.next.desktop.screens.settings.AheadDialog
import com.oneuibook.siren.next.desktop.screens.settings.FontDialog
import com.oneuibook.siren.next.desktop.screens.settings.LosslessSetup
import com.oneuibook.siren.next.desktop.screens.settings.ServerDialog
import com.oneuibook.siren.next.desktop.screens.tour.AppTourDialog
import com.oneuibook.siren.next.desktop.share.ShareWindow
import com.oneuibook.siren.next.desktop.wheels
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.look.CoverLook
import com.oneuibook.siren.next.settings.Fonts
import com.oneuibook.siren.next.settings.Ground
import com.oneuibook.siren.next.settings.Lettered
import com.oneuibook.siren.next.settings.LocalPreviewHost
import com.oneuibook.siren.next.settings.PreviewHost
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.LocalMenus
import com.oneuibook.siren.next.ui.MenuHost
import com.oneuibook.siren.next.ui.menuTouches
import com.oneuibook.siren.next.ui.tap
import java.awt.Cursor
import kotlin.math.roundToInt

internal const val TAG_PAGE = "pc_page"
internal const val TAG_EDGE = "pc_panel_edge"
internal const val TAG_MENU_EDGE = "pc_menu_edge"

/**
 * The window's whole inside (docs/PC_FOUNDATION_PLAN.md 4.6), one frame at every size: the upper row, the menu at the left, the page,
 * the panel of what plays at the right, the play bar along the foot; or what plays over all of the window. The menu, the page, the panel and
 * the bar are panes on the playing cover ([com.oneuibook.siren.next.desktop.design.CoverGround]). [top]: what lies over all of it
 * at the window's upper edge; [full]: the window covers the screen. Made small ([ShellState.mini]) the window shows [MiniWindow] alone.
 */
@Composable
fun PcShell(app: PcApp, full: Boolean = false, menus: MenuHost = remember { MenuHost() }, top: @Composable BoxScope.() -> Unit = {}) =
    CompositionLocalProvider(LocalContext provides app, LocalDesk provides app.desk, LocalMenus provides menus) { key(app.language.now, app.shell.anew) { app.desk.Fields { Zoomed(app.zoom.now) { Lettered { Root(app, full, menus, top) } } } } }

@Composable
private fun Root(app: PcApp, full: Boolean, menus: MenuHost, top: @Composable BoxScope.() -> Unit) {
    val m = app.browse
    val shell = app.shell
    val s by app.store.state.collectAsState()
    val pm = remember { PlayerMenus(app, menus, shell) }
    val scope = rememberCoroutineScope()
    val p = remember { Player(app, shell, pm, scope) }
    val actions = remember { PcActions(app, { pm.sleepMenu() }) { shell.whole(true) } }
    menus.others = { app.coverEdit != null }
    // (the app ended while it read the user's font file: it is dropped, and that is said once)
    LaunchedEffect(Fonts.dropped) { if (Fonts.dropped) { app.say(app.getString(R.string.font_file_dropped)); Fonts.toldDropped() } }
    // (first on the way back's list, so last asked: with nothing left to close, to where the user was before)
    BackHandler(app.trail.hasBack) { app.trail.back() }
    LaunchedEffect(app) { snapshotFlow { app.trail.place() }.collect { app.trail.seen(); FrameStats.moveTouched("page") } }

    // (Siren 링크: the device driven from here went away; the player that covers the window showed that one)
    val left by app.link.remote.left.collectAsState()
    LaunchedEffect(left) { if (left) { app.link.remote.leftSeen(); shell.whole(false); shell.drawer = false } }
    // (what asks, picks or shows something has no room in the small window)
    val asks = menus.open
    LaunchedEffect(asks) { if (asks) shell.mini(false) }

    val theme by m.app.theme.collectAsState()
    val accent by m.app.accentKey.collectAsState()
    val rgb by m.app.rgb.collectAsState()
    val dark = m.app.dark(isSystemInDarkTheme()).also { theme.length; rgb.inv() }
    val look = Look(dark, m.app.accent(app, dark, accent, m.coverAccent))
    SideEffect { app.painted = look }
    val mode = LocalInputModeManager.current
    SideEffect {
        app.shortcuts.player = p
        app.shortcuts.over = { menus.open }
        app.shortcuts.playPreview = { m.preview?.play(actions) }
        app.shortcuts.tabbing = { mode.inputMode == InputMode.Keyboard }
    }
    Follow(app, shell)

    CompositionLocalProvider(LocalBeat provides rememberBeat(app, s.playback.playing), LocalLook provides look, LocalBrowseActions provides actions) {
        val per = LocalDensity.current.density
        val hover = remember { PeekPointer() }
        BoxWithConstraints(Modifier.fillMaxSize().background(look.bg).menuTouches(menus).dropped(app).wheels(app, app.wheels).then(if (shell.autoHide && !shell.mini) Modifier.follows(hover) else Modifier)) {
            val mini = shell.mini
            val inside = IntSize(constraints.maxWidth, constraints.maxHeight)
            // (while the window is the small one the large one stays laid out as it was: what is open in it is the same when it is back)
            val large = remember { arrayOf(inside) }
            if (!mini) large[0] = inside
            // (by [per], which this is drawn again for: with everything larger the window has as many pixels, and Compose would take it for the same)
            val w = large[0].width / per
            val h = large[0].height / per
            val win = WindowSpec(w, h, displayLong = maxOf(w, h), displayShort = minOf(w, h), density = 1f, statusBar = false)
            val time = rememberPlayTime(app)
            val ready by app.art.ready.collectAsState()
            val art = s.track?.let { ready[it.id] }
            val wide = w >= ShellState.ALL_THREE
            LaunchedEffect(wide) { if (wide) shell.drawer = false }
            val cover = Ground.now == Ground.PICTURE
            val ground = shell.ground
            GroundFollows(ground, art?.cover.takeIf { cover }, cover && s.track?.artUrl != null)
            val onPage = if (ground.covered) look.overCover(0.3f) else look
            val onPane = if (ground.covered) look.overCover(0.4f) else look
            // (the panel on its way out is still as it was)
            val beside = w >= ShellState.BESIDE
            val side = shell.side(w)
            val out = shell.panelOut
            out.Goes(shell.panel != null, "panel")
            // (the left menu between its icons and its names, by the user's hand; where the window has no room for names it is its icons at once)
            val names = side > Sizes.SIDE_FOLDED
            shell.menuOut.Goes(!shell.folded, "menu")
            val open by rememberUpdatedState({ if (wide && !shell.autoHide) shell.menuOut.k else 0f })
            val sideNow by rememberUpdatedState({
                fun named(panel: Boolean) = ShellState.side(w, false, shell.menuW.roundToInt(), panel).toFloat()
                if (wide && !shell.autoHide) lerp(Sizes.SIDE_FOLDED.toFloat(), lerp(named(false), named(true), out.k), shell.menuOut.k) else side.toFloat()
            })
            // (what the user has open beside the pages)
            val stand = (shell.panel != null) to shell.folded
            val last = remember { PanelLast() }
            last.see(shell, ShellState.panelMost(w, side))
            val film = rememberFilm(app, s, !mini && (shell.whole || out.seen && last.tab == PanelTab.NOW))
            CompositionLocalProvider(LocalWin provides Win(w, h), LocalPreviewHost provides PreviewHost(win, false), LocalPagesCovered provides { shell.whole || shell.mini }) {
                // (under what plays over the whole window nothing is drawn, once it is there, and no key gets to it)
                val whole = shell.wholeOut
                whole.Goes(shell.whole, "whole")
                val covered = mini || whole.stands
                val focus = LocalFocusManager.current
                LaunchedEffect(shell.whole, mini) { if (shell.whole || mini) focus.clearFocus() }
                CompositionLocalProvider(LocalWindowFrame provides if (shell.whole && !mini) null else LocalWindowFrame.current) {
                    CompositionLocalProvider(LocalGround provides ground, LocalLook provides onPage) {
                    GroundBack(ground, inside, Modifier.gone(covered && !mini, inside), bare = mini)
                    Column(Modifier.fillMaxSize().gone(covered, large[0])) {
                        CompositionLocalProvider(LocalLook provides onPane) { TopRow(p, { sideNow() }, { open() }, full) { if (wide && !shell.autoHide) shell.fold(!shell.folded) else shell.drawer = !shell.drawer } }
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            val panel = if (shell.panel != null) last.wide else null
                            Row(Modifier.fillMaxSize()) {
                                if (shell.autoHide) Spacer(Modifier.width(side.dp)) else Box(Modifier.layout { m, c ->
                                    val from = Sizes.GAP.dp.roundToPx()
                                    val all = sideNow().dp.roundToPx()
                                    val p = m.measure(Constraints.fixed(all - from - lerp(ShellState.beside(Sizes.SIDE_FOLDED).dp, from.toDp(), open()).roundToPx(), c.maxHeight))
                                    layout(all, c.maxHeight) { p.place(from, 0) }
                                }.chrome(RoundedCornerShape(Sizes.SHEET.dp), 1)) {
                                    val stands = with(LocalDensity.current) { side.dp.roundToPx() - Sizes.GAP.dp.roundToPx() - ShellState.beside(side).dp.roundToPx() }
                                    CompositionLocalProvider(LocalLook provides onPane) { SideMenu(app, names, Modifier.pageStep(shell.menuStep, stand, stands).padding(top = 6.dp)) }
                                }
                                val pageW = ShellState.page(w, side, panel)
                                val gap = Sizes.GAP.dp
                                val panelW = last.wide.dp
                                PlainSheet(Modifier.layout { m, c ->
                                    // (its right end stays at the panel's left one, wherever that is)
                                    val p = m.measure(Constraints.fixed(c.maxWidth - gap.roundToPx() - if (beside) out.of(panelW.roundToPx() + gap.roundToPx()) else 0, c.maxHeight))
                                    layout(p.width, p.height) { p.place(0, 0) }
                                }.testTag(TAG_PAGE), firm = true) {
                                    val stands = with(LocalDensity.current) { large[0].width - side.dp.roundToPx() - gap.roundToPx() - if (beside && panel != null) panelW.roundToPx() + gap.roundToPx() else 0 }
                                    val at = with(LocalDensity.current) { side.dp.roundToPx() }
                                    Box(Modifier.pageStep(shell.pageStep, stand, stands, at) { (sideNow() * per).roundToInt() }) { PageHost(app, s, pageW, h) }
                                }
                            }
                            if (wide && !shell.autoHide) MenuEdge(shell, side) { sideNow() - lerp(Sizes.GAP * 0.75f, Sizes.GAP.toFloat(), open()) }
                            // (a play of its own over the page where there is no room beside it)
                            if (panel != null && !beside) Box(Modifier.fillMaxSize().tap(Mark.NONE) { shell.open(null) })
                            if (out.seen) Side(p, s, last.tab, art, film, beside, last.wide, last.most)
                            if (shell.autoHide) {
                                Peeks(app, hover, menus, h)
                                CompositionLocalProvider(LocalLook provides onPane) { HiddenMenu(app, shell, hover) }
                            }
                        }
                        Box(Modifier.fillMaxWidth().padding(if (Zn.a) 0.dp else Sizes.GAP.dp).chrome(RoundedCornerShape(Sizes.SHEET.dp), 2)) {
                            CompositionLocalProvider(LocalLook provides onPane) { PlayBar(p, s, time, w) }
                        }
                    }
                    CompositionLocalProvider(LocalLook provides onPane) {
                        if (!shell.autoHide && !mini) Drawer(app, shell)
                        if (mini) MiniWindow(p, s, time, inside.width / per, inside.height / per)
                    }
                    }
                }
                BackHandler(shell.panel != null && w < ShellState.BESIDE) { shell.open(null) }
                BackHandler(shell.drawer) { shell.drawer = false }
                BackHandler(shell.whole) { shell.whole(false) }
                // (nothing is closed or gone back from that is not seen)
                BackHandler(mini) {}
                if (!mini && whole.seen) {
                    val cover by rememberUpdatedState({ WholeSpot(w, h, shell.wholeTab != null, full).still(Looks.coverLook != CoverLook.FULL).let { Rect(Offset(it.left, it.top) * per, Size(it.w, it.h) * per) } })
                    Box(Modifier.fillMaxSize().growsFrom(whole, { shell.barCover }) { cover() }) { WholePlayer(p, s, time, art, film, full) }
                }
                // (in the small window what is said stands in its middle, not over its foot)
                val low = inside.height / per
                SongNote(app, if (mini) ((low - 68f) / 2f).coerceAtLeast(0f) else 96f)
                ItemSheets(m, actions, notices = false)
                // (the server window stands in its place, and the tour is there again after)
                if (shell.server == null) shell.tour?.let { AppTourDialog(app, it) }
                if (shell.setup) LosslessSetup(app)
                shell.fonts?.let { FontDialog(app, it) }
                shell.server?.let { key(it) { ServerDialog(app, it) } }
                shell.ahead?.let { AheadDialog(app, it) }
                app.linking?.let { LyricsLinkSheet(app, it) }
                app.editing?.let { LyricsEditSheet(app, it) }
                app.lyricsInfo?.let { LyricsInfoSheet(app, it) }
                app.myMotionAsk?.let { MyMotionSheet(app, it) }
                app.sharing?.let { j -> ShareWindow(app, j) { if (app.sharing === j) app.sharing = null } }
                app.coverEdit?.let { j -> CoverEditor(j) { if (app.coverEdit === j) app.coverEdit = null } }
                // (over the windows above too: what the share window says, it says while it is up)
                Notice(m.menu, if (mini) ((low - 42f) / 2f).coerceAtLeast(0f) else 96f)
                Menus(menus)
                CompositionLocalProvider(LocalLook provides if (shell.whole && !mini) Look(true, look.accent) else look) { top() }
                app.desk.Load()
                app.desk.Tips()
            }
        }
    }
}

/** Kept as it is, [size] px large, but neither seen, read out nor reached by the keyboard. */
private fun Modifier.gone(on: Boolean, size: IntSize) = then(if (on) Modifier.clearAndSetSemantics {} else Modifier).layout { m, c ->
    val p = m.measure(if (on) Constraints.fixed(size.width, size.height) else c)
    layout(c.constrainWidth(p.width), c.constrainHeight(p.height)) { if (!on) p.place(0, 0) }
}

/** What the right panel had in it, how wide it was and may be: what it still is on its way out. */
private class PanelLast {
    var tab = PanelTab.NOW
        private set
    /** dp. */
    var wide = 0f
        private set
    var most = 0f
        private set

    fun see(shell: ShellState, most: Float) {
        val now = shell.panel
        if (now == null && wide > 0f) return
        tab = now ?: tab
        this.most = most
        wide = minOf(shell.panelW, most)
    }
}

/**
 * The panel of what plays, [width] dp wide: beside the page, which makes room for it as it comes, or over its right end. It slides by the
 * whole of its width, never clear. The gap before it is drawn wider and narrower, up to [most] dp in this window, and pressed twice it is as
 * wide as at first.
 */
@Composable
private fun Side(p: Player, s: com.oneuibook.siren.next.state.PlayerState, tab: PanelTab, art: com.oneuibook.siren.next.art.Art?, film: Film?, beside: Boolean, width: Float, most: Float) {
    val shell = p.shell
    val out = shell.panelOut
    val room by rememberUpdatedState(most)
    val gap = Sizes.GAP.dp
    val wide = width.dp
    Row(Modifier.layout { m, c ->
        val all = m.measure(Constraints.fixedHeight(c.maxHeight))
        layout(c.maxWidth, c.maxHeight) { all.placeWithLayer(c.maxWidth - gap.roundToPx() - out.of(wide.roundToPx() + gap.roundToPx()), 0) }
    }) {
        Box(Modifier.width(gap).fillMaxHeight().testTag(TAG_EDGE).pointerHoverIcon(PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR))).twice { shell.widen(Sizes.PANEL_MIN.toFloat(), true) }.pointerInput(shell) {
            var at = 0f
            detectHorizontalDragGestures({ at = minOf(shell.panelW, room) }, { shell.widen(minOf(at, room), true) }, { shell.widen(minOf(at, room), true) }) { c, by -> c.consume(); at -= by / density; shell.widen(minOf(at, room), false) }
        })
        // (over the page its shadow comes and goes with it)
        val over = if (beside) Modifier else Modifier.graphicsLayer { shadowElevation = 24.dp.toPx() * out.k; shape = RoundedCornerShape(Sizes.SHEET.dp); clip = false }
        RightPanel(p, s, tab, art, film, Modifier.width(wide).fillMaxHeight().then(over))
    }
}

/** What is over the page while the left menu is by ☰: a shade, and a press on it puts the menu away. */
@Composable
private fun Shade(shell: ShellState) {
    val k = rememberGoing(if (shell.drawer) 1f else 0f, tween(Times.PAGE), "shade")
    Box(Modifier.fillMaxSize().drawBehind { if (k() > 0f) drawRect(Color.Black, alpha = 0.18f * k()) })
    if (shell.drawer) Box(Modifier.fillMaxSize().tap(Mark.NONE) { shell.drawer = false })
}

/** Something [gap] from the window's left edge that slides over the page from beyond it, never clear, as the right panel does ([Side]); its shadow of [shape] comes and goes with it. */
@Composable
private fun FromLeft(on: Boolean, gap: Dp, shape: Shape, content: @Composable () -> Unit) {
    val out = remember { Way(on) }
    out.Goes(on, "menu")
    if (out.seen) Box(Modifier.layout { m, c ->
        val p = m.measure(c)
        layout(p.width, p.height) { p.placeWithLayer(gap.roundToPx() - ((1f - out.k) * (p.width + gap.roundToPx())).roundToInt(), 0) }
    }.graphicsLayer { shadowElevation = 24.dp.toPx() * out.k; this.shape = shape; clip = false }) { content() }
}

/** The left menu that hides itself, over the page between the upper row and the play bar; by ☰ the page is shaded, and a press on it puts the menu away. */
@Composable
private fun HiddenMenu(app: PcApp, shell: ShellState, hover: PeekPointer) {
    val shape = RoundedCornerShape(Sizes.SHEET.dp)
    Shade(shell)
    FromLeft(shell.drawer || shell.peek.open, Sizes.GAP.dp, shape) {
        Box(Modifier.pane(shape).width((shell.menuW - 2 * Sizes.GAP).dp).fillMaxHeight().onFocusChanged { hover.keys = it.hasFocus }.tap(Mark.NONE) {}) {
            SideMenu(app, true, Modifier.fillMaxWidth().padding(top = 6.dp)) { shell.drawer = false }
        }
    }
}

/** The gap after the left menu, [side] dp wide with it, [at] dp from the window's edge: drawn, the menu is wider and narrower, or folded and open; pressed twice it is as wide as at first. */
@Composable
private fun MenuEdge(shell: ShellState, side: Int, at: () -> Float) {
    val now by rememberUpdatedState(side.toFloat())
    Box(Modifier.offset { IntOffset(at().dp.roundToPx(), 0) }.width(Sizes.GAP.dp).fillMaxHeight().testTag(TAG_MENU_EDGE).pointerHoverIcon(PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR)))
        .twice { shell.drawMenu(Sizes.SIDE.toFloat(), true) }.pointerInput(shell) {
            var at = 0f
            detectHorizontalDragGestures({ at = now }, { shell.drawMenu(at, true) }, { shell.drawMenu(at, true) }) { c, by -> c.consume(); at += by / density; shell.drawMenu(at, false) }
        })
}

/** The left menu with its names over a window that has room for its icons only. */
@Composable
private fun Drawer(app: PcApp, shell: ShellState) {
    Shade(shell)
    FromLeft(shell.drawer, 0.dp, RectangleShape) {
        Box(Modifier.pane(RectangleShape).width(shell.menuW.dp).fillMaxHeight().padding(top = Sizes.TOP.dp).tap(Mark.NONE) {}) { SideMenu(app, true, Modifier.fillMaxWidth()) { shell.drawer = false } }
    }
}

/** What follows the playing song, whatever page is open. */
@Composable
private fun Follow(app: PcApp, shell: ShellState) {
    val m = app.browse
    val s by app.store.state.collectAsState()
    val liked by m.liked.ids.collectAsState()
    val checks by m.checks.collectAsState()
    val id = s.track?.id
    LaunchedEffect(id) { id?.takeIf { it.source == Source.SPOTIFY }?.let { m.liked.check(listOf(it.local)) } }
    // (the song's heart follows the liked songs the pages know; the cover's colour is the "album" accent)
    LaunchedEffect(id, liked, checks) {
        val t = app.store.value.track ?: return@LaunchedEffect
        val spotify = t.id.source == Source.SPOTIFY
        val on = t.copy(liked = if (spotify) t.id.local in liked else t.liked, appLiked = (if (spotify) t.id.local else t.id.value) in checks)
        if (on != t) app.store.update { if (it.track?.id == t.id) it.copy(track = it.track?.copy(liked = on.liked, appLiked = on.appLiked)) else it }
    }
    // (what a song from Spotify came in, for the way to lossless to be shown again)
    LaunchedEffect(id, app.soloist.quality) { if (id?.source == Source.SPOTIFY) app.hint.heard(id.value, app.soloist.quality?.lossless) }
    LaunchedEffect(s.palette) { m.coverAccent = s.palette.corners.firstOrNull() ?: 0 }
    // (a tapped YouTube Music song's mark until the player has it)
    LaunchedEffect(id, m.opening) { m.opened(id?.value) }
    LaunchedEffect(shell.standby) { if (shell.standby) app.keepAwake() }
    // (what the account plays elsewhere is asked when the song is looked at, as on the phone)
    val looks by rememberUpdatedState(shell.whole || shell.mini || shell.panel == PanelTab.NOW)
    LaunchedEffect(app) { snapshotFlow { looks }.collect { if (it && app.auth.loggedIn) app.connect.onPlayerShown() } }
}
