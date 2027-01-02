package com.oneuibook.siren.next

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import com.oneuibook.siren.next.local.ofYtm
import com.oneuibook.siren.next.look.glassSource
import dev.chrisbanes.haze.rememberHazeState
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseHost
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.ItemSheets
import com.oneuibook.siren.next.browse.KeysSettle
import com.oneuibook.siren.next.browse.keysRoot
import com.oneuibook.siren.next.browse.keysTo
import com.oneuibook.siren.next.browse.openArtist
import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.settings.Fonts
import com.oneuibook.siren.next.settings.Lettered
import com.oneuibook.siren.next.settings.Updater
import com.oneuibook.siren.next.state.Panel
import com.oneuibook.siren.next.state.PlayerState
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.Dock
import com.oneuibook.siren.next.ui.PlateauActions
import com.oneuibook.siren.next.ui.PlayerHost
import com.oneuibook.siren.next.ui.PlayerMotion
import com.oneuibook.siren.next.ui.PlayerScreen
import com.oneuibook.siren.next.ui.LocalMenus
import com.oneuibook.siren.next.ui.MenuHost
import com.oneuibook.siren.next.ui.MenuLayer
import com.oneuibook.siren.next.ui.menuTouches
import com.oneuibook.siren.next.ui.StatusInk
import com.oneuibook.siren.next.ui.Apply

/**
 * The display's long and short sides (dp) when a test stands in for a device (null: the real display). The display's
 * shape tells a foldable's inner screen from a tablet ([WindowKind.of]).
 */
val LocalDisplayDp = androidx.compose.runtime.staticCompositionLocalOf<Pair<Float, Float>?> { null }

/**
 * The app (N8): the browse pages (the browse thread's [BrowseHost]) with the bottom bar, the player over them, and the
 * song sheets (＋ ⋮) over both.
 */
@Composable
fun AppShell(app: SirenApp, given: PlayerMotion? = null) = Lettered { Shell(app, given) }

@Composable
private fun Shell(app: SirenApp, given: PlayerMotion?) {
    val scope = rememberCoroutineScope()
    // (a test hands its own, already in the state it pictures)
    val motion = given ?: com.oneuibook.siren.next.ui.rememberPlayerMotion(scope)
    val activity = LocalContext.current as Activity
    val d = LocalDensity.current
    val m = app.browse
    val s by app.store.state.collectAsState()
    val liked by m.liked.ids.collectAsState()
    // the one menu host (old GlassMenu): popovers and sheets over everything, closed first by Back
    val menus = remember { MenuHost() }
    menus.others = { app.coverEdit != null || app.sharing != null }
    // the app tour on the first launch, once (old MainActivity: TourPage.shouldAutoShow)
    // (3.6.0 item 7: after an update, the 새 기능 page once; a first install has the tour, and that version's page as seen)
    LaunchedEffect(Unit) {
        when {
            com.oneuibook.siren.next.settings.Tour.shouldAutoShow(m.prefs) -> {
                com.oneuibook.siren.next.settings.Tour.firstStart(m.prefs)
                com.oneuibook.siren.next.settings.News.markSeen(m.prefs)
                m.open(com.oneuibook.siren.next.browse.Route.Settings("tour"))
            }
            com.oneuibook.siren.next.settings.News.shouldAutoShow(m.prefs) -> m.open(com.oneuibook.siren.next.browse.Route.Settings("news"))
        }
    }
    // (the app ended while it read the user's font file: it is dropped, and that is said once)
    LaunchedEffect(Fonts.dropped) { if (Fonts.dropped) { app.say(activity.getString(com.oneuibook.siren.next.R.string.font_file_dropped)); Fonts.toldDropped() } }
    var split by remember { mutableStateOf(false) }
    val pm = remember {
        PlayerMenus(app, activity, menus, openQueue = { if (motion.asideFits && motion.open.targetValue <= 0f) motion.openAside(com.oneuibook.siren.next.ui.SideTab.QUEUE) else motion.openQueue() }, leave = {
            motion.run(motion.sheet, 0f)
            if (split) motion.run(motion.expand, 0f) else motion.run(motion.open, 0f)
        })
    }
    val actions = remember { ShellActions(app, activity, { pm.sleepMenu() }) { motion.run(motion.open, 1f) } }
    // the song sheets and menus over the player follow the app's theme as the pages do (old popTint; b30 white sheet)
    val theme by m.app.theme.collectAsState()
    val accentKey by m.app.accentKey.collectAsState()
    val dark = m.app.dark(androidx.compose.foundation.isSystemInDarkTheme()).also { theme.length }
    val look = com.oneuibook.siren.next.browse.Look(dark, m.app.accent(activity, dark, accentKey, m.coverAccent))
    // (2.0.1 S3: the bars' icons follow the app's theme, not the system's; the player and the artist page say over it)
    androidx.compose.runtime.SideEffect { com.oneuibook.siren.next.ui.StatusInk.theme = !dark }
    StatusInk.Apply(activity.window)
    // (2.5.0 round S1: ⋮ 스탠바이 모드, on while the player is open)
    com.oneuibook.siren.next.ui.Standby.Apply(activity.window) { motion.open.targetValue >= 0.5f }

    // the plateau's heart follows the liked songs the pages know; the playing cover's colour is the "album" accent
    val tid = s.track?.id
    LaunchedEffect(tid) { tid?.takeIf { it.source == Source.SPOTIFY }?.let { m.liked.check(listOf(it.local)) } }
    LaunchedEffect(tid, liked) {
        val t = app.store.value.track ?: return@LaunchedEffect
        if (t.id.source == Source.SPOTIFY) { val on = t.id.local in liked; if (on != t.liked) app.store.update { it.copy(track = it.track?.copy(liked = on)) } }
    }
    // ＋'s ✓ (PORT_PLAN 3.1, old likeChanged; user card 12-12: ＋ likes again): the same one value the ✓ in every song
    // list reads (R2: Spotify's likes and the app's), so the two never disagree
    val checks by m.checks.collectAsState()
    LaunchedEffect(tid, checks) {
        val t = app.store.value.track ?: return@LaunchedEffect
        val on = (if (t.id.source == Source.SPOTIFY) t.id.local else t.id.value) in checks
        if (on != t.appLiked) app.store.update { it.copy(track = it.track?.copy(appLiked = on)) }
    }
    LaunchedEffect(s.palette) {
        // (it colours the pages and the bar: under the player open over them they have it once the song's change is over)
        if (m.flow?.beneath == true) { kotlinx.coroutines.delay(com.oneuibook.siren.next.look.Moving.REST_MS); com.oneuibook.siren.next.look.Moving.rest() }
        m.coverAccent = s.palette.corners.firstOrNull() ?: 0
    }
    // (user 12-22: a tap on the new version's notification opens Settings > 정보 and offers it there; its own check then
    // stands for the daily one, so the offer comes once)
    val updateAsk by com.oneuibook.siren.next.settings.UpdateNotice.asked.collectAsState()
    LaunchedEffect(Unit) { if (!updateAsk) Updater.autoCheck(activity, m.prefs) { com.oneuibook.siren.next.settings.offer(activity, it) } }
    LaunchedEffect(updateAsk) {
        if (!updateAsk) return@LaunchedEffect
        com.oneuibook.siren.next.settings.UpdateNotice.taken()
        motion.run(motion.sheet, 0f)
        if (split) motion.run(motion.expand, 0f) else motion.run(motion.open, 0f)
        com.oneuibook.siren.next.browse.Route.Settings("about").let { if (m.stack().lastOrNull() != it) m.open(it) }
        Updater.check { r, err ->
            if (err == null) Updater.known = r
            if (activity.isFinishing) return@check
            if (r != null) com.oneuibook.siren.next.settings.offer(activity, r)
            else android.widget.Toast.makeText(activity, if (err != null) com.oneuibook.siren.next.R.string.upd_failed else com.oneuibook.siren.next.R.string.upd_latest, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    // (user 12-25: the watch's Siren goes along with this one; where it could not, that is said)
    com.oneuibook.siren.next.watch.Watch.Notice(activity) {
        motion.run(motion.sheet, 0f)
        if (split) motion.run(motion.expand, 0f) else motion.run(motion.open, 0f)
        com.oneuibook.siren.next.browse.Route.Settings("watch").let { if (m.stack().lastOrNull() != it) m.open(it) }
    }
    // (12-12 item 4: a file opened from another app plays, and the player opens for it)
    val fileOpened by DefaultApp.openPlayer.collectAsState()
    LaunchedEffect(fileOpened) { if (fileOpened) { DefaultApp.opened(); if (motion.asideFits) motion.openAside(com.oneuibook.siren.next.ui.SideTab.NOW) else motion.run(motion.open, 1f) } }
    // (user 12-23: the Siren this device was the remote of is gone, so the player that showed it closes)
    val remoteLeft by app.link.remote.left.collectAsState()
    LaunchedEffect(remoteLeft) { if (remoteLeft) { app.link.remote.leftSeen(); motion.shut() } }
    // (the card widget, user 12-13: a tap on its cover opens the player, its lyrics button the lyrics page, its 이어서 재생
    // button the queue; a tap that started the app waits a moment for the last queue to come back)
    // (12-25: each request is worked through to its end, and only a newer one takes its place. It was this effect's key: taken,
    // it stopped the effect a frame later, and so the wait for the song and what comes after the player's opening)
    LaunchedEffect(Unit) {
        com.oneuibook.siren.next.widget.WidgetOpen.asked.filterNotNull().collectLatest { ask ->
            com.oneuibook.siren.next.widget.WidgetOpen.taken()
            if (app.store.value.track == null) kotlinx.coroutines.withTimeoutOrNull(com.oneuibook.siren.next.widget.WidgetOpen.WAIT_MS) { app.store.state.first { it.track != null } }
            if (app.store.value.track == null) return@collectLatest
            // (beside a tablet's page there is a panel for each of the three)
            if (motion.asideFits && motion.open.targetValue <= 0f) {
                motion.openAside(when (ask) {
                    com.oneuibook.siren.next.widget.WidgetOpen.Target.PLAYER -> com.oneuibook.siren.next.ui.SideTab.NOW
                    com.oneuibook.siren.next.widget.WidgetOpen.Target.LYRICS -> com.oneuibook.siren.next.ui.SideTab.LYRICS
                    com.oneuibook.siren.next.widget.WidgetOpen.Target.QUEUE -> com.oneuibook.siren.next.ui.SideTab.QUEUE
                })
                return@collectLatest
            }
            motion.run(motion.open, 1f).join()
            when (ask) {
                com.oneuibook.siren.next.widget.WidgetOpen.Target.PLAYER -> {}
                com.oneuibook.siren.next.widget.WidgetOpen.Target.LYRICS -> if (motion.second != Panel.LYRICS && !(motion.lyrics.targetValue > 0.5f && motion.sheet.targetValue < 0.5f)) motion.toggleLyrics()
                com.oneuibook.siren.next.widget.WidgetOpen.Target.QUEUE -> motion.openQueue()
            }
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalMenus provides menus, com.oneuibook.siren.next.browse.LocalLook provides look,
        com.oneuibook.siren.next.browse.LocalBrowseActions provides actions) {
    BoxWithConstraints(Modifier.fillMaxSize().menuTouches(menus).keysRoot()) {
        KeysSettle()
        val bars = WindowInsets.systemBars
        val display = activity.windowManager.maximumWindowMetrics.bounds
        val (long, short) = WindowKind.display(maxWidth.value, maxHeight.value,
            LocalDisplayDp.current ?: (maxOf(display.width(), display.height()) / d.density to minOf(display.width(), display.height()) / d.density))
        val measured = WindowSpec(
            maxWidth.value, maxHeight.value,
            // (old MainActivity: the status bar's top, the navigation bar's bottom and, apart, the gesture area's bottom)
            Insets(bars.getTop(d) / d.density, WindowInsets.navigationBars.getBottom(d) / d.density,
                WindowInsets.mandatorySystemGestures.getBottom(d) / d.density,
                // (the camera's hole or the three buttons at either side of a phone on its side: the bar and the pages stand clear of them)
                maxOf(WindowInsets.displayCutout.getLeft(d, LayoutDirection.Ltr), WindowInsets.navigationBars.getLeft(d, LayoutDirection.Ltr)) / d.density,
                maxOf(WindowInsets.displayCutout.getRight(d, LayoutDirection.Ltr), WindowInsets.navigationBars.getRight(d, LayoutDirection.Ltr)) / d.density),
            long, short,
            d.density,
            // (now-playing bar §1: the strip's auto setting has none in a window shared with another app)
            multiWindow = activity.isInMultiWindowMode,
            corner = screenCorner(androidx.compose.ui.platform.LocalView.current.display) / d.density,
            sideForms = true,
            pcView = com.oneuibook.siren.next.settings.Looks.pcView(long, short),
        )
        // (the one decision of what this window is, and all that is laid out in it goes by it: [WindowSpec.decided])
        val held = remember { arrayOfNulls<WindowKind.Held>(1) }
        val win = WindowKind.settled(measured, held[0]).also { held[0] = WindowKind.Held(it) }
        val kind = WindowKind.of(win)
        split = kind.split
        com.oneuibook.siren.next.ci.WindowWatch(win, kind, if (given == null) display.width() > display.height() else win.w > win.h, motion)
        // (what a frame record says of the window it was taken in)
        androidx.compose.runtime.DisposableEffect(win.w, win.h, kind) {
            com.oneuibook.siren.next.ci.Conditions.window = {
                "window ${Math.round(win.w)} x ${Math.round(win.h)} dp, ${kind.name.lowercase()}" + if (!kind.split) "" else if (motion.expand.value > 0.5f) ", the player all over it" else ", the player beside the pages"
            }
            onDispose { }
        }
        // (folded, turned or made another size: what stood is put where it belongs in the new window, before anything below goes by it.
        // User 12-06 05:52 KST "전체화면에서 접으면 => 플레이어 / 스플릿뷰에서 접으면 => 탐색메뉴", b32 "여기서 열면 스플릿뷰일지 전체화면일지 옵션
        // 토글로 주자", 2027-01-02 "걍 모든 전환, 가로 세로 등등")
        val hasTrack = s.track != null
        val passages = com.oneuibook.siren.next.ui.rememberPassages(motion)
        passages.window(com.oneuibook.siren.next.ui.Passage.shape(kind), win.displayLong to win.displayShort, hasTrack, hasTrack || m.opening != null) {
            m.prefs.getString(UNFOLD_PLAYER, UNFOLD_SPLIT) == UNFOLD_FULL }
        LaunchedEffect(passages.count) { passages.settle() }
        motion.pagesWait.window(win, kind.split)
        // a split window shows the player beside the pages once something plays; dragged away by its handle it stays away
        // until the music bar or a song brings it back (b19 item 6)
        LaunchedEffect(hasTrack) { if (hasTrack) passages.songCame() }
        // (2.0.0 item 25 O2: the player opened or expanded while a song plays on another device asks Spotify once where
        // it plays; another device may have taken it without a word to this one)
        LaunchedEffect(Unit) {
            var was = false to false
            androidx.compose.runtime.snapshotFlow { (motion.open.targetValue >= 1f) to (motion.expand.targetValue >= 1f) }.collect { now ->
                if ((now.first && !was.first) || (now.second && !was.second)) app.spotify.onPlayerShown()
                was = now
            }
        }
        val kindNow = androidx.compose.runtime.rememberUpdatedState(kind)
        val plateau = remember {
            object : PlateauActions {
                override fun toggle() = app.play.toggle()
                override fun next() = app.play.next()
                override fun previous() = app.play.previous()
                override fun previousSong() = app.play.previousSong()
                override fun seek(ms: Long) = app.play.seek(ms)
                override fun shuffle() = app.play.toggleShuffle()
                // (old repeatBtn: a short toast names the mode it went to. Ally QA 12-06: Next showed none)
                override fun repeat() {
                    val to = app.play.repeat()
                    android.widget.Toast.makeText(activity, when (to) {
                        com.oneuibook.siren.next.state.RepeatMode.ONE -> R.string.repeat_one
                        com.oneuibook.siren.next.state.RepeatMode.ALL -> R.string.repeat_all
                        else -> R.string.repeat_off
                    }, android.widget.Toast.LENGTH_SHORT).show()
                }
                override fun add() = pm.plus()
                override fun more() = pm.more(itemOf(app.store.value))
                override fun output() = pm.output()
                override fun quality() = pm.sound()
                // (3.6.4: the volume bar, PlayerVolume)
                override fun volume() = com.oneuibook.siren.next.playback.PlayerVolume.level(app)
                override fun setVolume(v: Float, done: Boolean) =
                    com.oneuibook.siren.next.playback.PlayerVolume.set(app, v, done)
                override fun artist() {
                    // (old goArtist + leaveForPage: the artist's page; the player makes room for it)
                    // (3.16.0: a file's artist is the phone's page of them)
                    val file = app.store.value.track?.takeIf { it.id.source == Source.LOCAL }?.let { app.library.byId()[it.id.value] }
                    if (file != null) {
                        motion.run(motion.sheet, 0f)
                        if (kindNow.value.split) motion.run(motion.expand, 0f) else motion.run(motion.open, 0f)
                        m.open(com.oneuibook.siren.next.browse.Route.Detail(com.oneuibook.siren.next.local.LocalLibrary.groupItem(file.artistKey, listOf(file), false)))
                        return
                    }
                    // (of several, the one picked; the player stays until then)
                    val t = app.store.value.track?.takeIf { it.id.source == Source.SPOTIFY || it.id.source == Source.YTM } ?: return
                    com.oneuibook.siren.next.browse.ArtistPick.playing(app, t, { one ->
                        motion.run(motion.sheet, 0f)
                        if (kindNow.value.split) motion.run(motion.expand, 0f) else motion.run(motion.open, 0f)
                        m.openArtist(one, t.id.source == Source.YTM)
                    }) { rows -> menus.sheet(t.title, t.artist, t.artUrl, rows) }
                }
            }
        }
        val host = remember { object : PlayerHost { override fun output() = pm.output() } }
        // the music bar's drag up opens the player with the finger: its top edge goes with the finger from the bar's place
        // to the window's top (docs/CIDER_MOTION_PLAN.md 8-3; over the whole window it was open after 280dp, old
        // MainActivity.OPEN_DRAG_DP, and ran away from the finger)
        val barFolded = remember { mutableStateOf(false) }
        // (a tablet on its side has the library's column at its left in place of the tabs, an unfolded foldable until the player comes)
        // (the one coming in place of the other, as the window is made another size: both are there for a quarter of a second, [ShellWay])
        val shell = com.oneuibook.siren.next.ui.rememberShellWay()
        val moves = com.oneuibook.siren.next.browse.rememberAnimationsOn()
        val resized = shell.window(win, WindowKind.lies(win, LocalDisplayDp.current?.let { it.first > it.second } ?: (display.width() > display.height()))) {
            // (nobody sees the pages under the player; the one search field goes over from the one place to the other at once, the user writing in it)
            !moves || m.searching || motion.open.targetValue > 0f && !(kind.split && motion.expand.targetValue <= 0f) }
        shell.Runs()
        val columned = shell.columnIn(win)
        val stands = if (columned == null) null else com.oneuibook.siren.next.ui.rememberColumnWay(WindowKind.of(columned), columned, motion, app.browse.prefs, shell.last().takeIf { resized })
        shell.keeps(stands)
        val column = stands.takeIf { com.oneuibook.siren.next.layout.LibraryColumn.on(kind) }
        // (what the row's lyrics and queue buttons open stands at its right, with the player down)
        val aside = com.oneuibook.siren.next.ui.SidePane.way(motion, m.prefs, win, column != null, hasTrack || m.opening != null)
        val spot = remember(win) { { com.oneuibook.siren.next.ui.Dock.spot(win, barFolded.value && app.browse.nav.collapses.value) } }
        val lift = remember(spot) { { dy: Float -> motion.drag(motion.open, -dy / com.oneuibook.siren.next.layout.Layout.openTravel(spot())); Unit } }
        // (old MainActivity.onMiniDragEnd: open on a flick up faster than 400dp/s, or pulled far enough when not flung down)
        val letGo = remember(spot, kind) { { vy: Float ->
            val span = com.oneuibook.siren.next.layout.Layout.openTravel(spot())
            val far = motion.at(motion.open) * span > if (kind.split) OPEN_PAST_BESIDE * span else OPEN_PAST_DP
            motion.run(motion.open, if (vy < -OPEN_FLING_DP || (vy <= OPEN_FLING_DP && far)) 1f else 0f, -vy / span); Unit
        } }
        val barCovered = remember(spot, kind) { { motion.open.value >= com.oneuibook.siren.next.layout.Layout.opaqueAt(kind, spot()) } }
        // (the pages shrink and the tabs go down under a player that comes over the whole window, not beside one)
        val under = remember(kind, motion) { if (kind.split) ({ 0f }) else ({ motion.open.value }) }
        val ready = remember(kind, motion) { if (kind.split) ({ false }) else ({ motion.ahead }) }
        val pictured = remember(kind, motion) { if (kind.split) ({ false }) else ({ motion.pictured || motion.pagesKept }) }
        // (the app under the menus is recorded: their glass blurs it, old GlassMenu over Glass.Backdrop. Ally QA 12-06: the
        // old sheets were frosted with the cover's colours in them, Next's plain white)
        val appBack = rememberHazeState()
        // (the column a foldable's user has open over a page shuts for a finger beside that too, and that does there what it does)
        val drawer = column?.fold?.takeIf { it.leaves }
        // (a keyboard is at what stands over the app, not at what is under it)
        Box(Modifier.fillMaxSize().keysTo { !menus.open && !app.lossless.setup }.glassSource(appBack).then(if (drawer == null) Modifier else Modifier.pointerInput(drawer, win) { awaitEachGesture {
            val at = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position
            if (drawer.over && (at.x > drawer.edge * density || at.y > size.height - com.oneuibook.siren.next.ui.PlayBar.room(win) * density)) drawer.shut()
        } })) {
            // (the pages make room for the player beside them once it is there, not on its way: b32 item 2; the music bar
            // is drawn until the player growing out of it covers it)
            val beside by remember(motion) { androidx.compose.runtime.computedStateOf { motion.open.value >= 1f } }
            PlayerScreen(app, win, motion, host, plateau, barFolded = { barFolded.value && app.browse.nav.collapses.value }, keepPages = true) { mod, room ->
                // (under the player all over the window that is folded or turned they go on with what they had, [PagesWait])
                val o = motion.pagesWait.held(PagesIn(win, kind, columned ?: win, stands, column, aside, barCovered, lift, letGo, under, ready, pictured, resized && moves, androidx.compose.ui.platform.LocalConfiguration.current))
                val lines = remember(o.win) { com.oneuibook.siren.next.layout.SplitShare.pageWidths(o.kind, o.win) }
                val besideW by remember(room, lines, o.column) { androidx.compose.runtime.computedStateOf { if (!o.kind.split) 0f else room.beside().let { o.column?.rest(it) ?: com.oneuibook.siren.next.browse.SplitMove.rest(it, lines) } } }
                remember(room, o.column) { o.column?.beside(room) }
                val asideW = if (o.aside == null || o.aside.narrow) 0f else com.oneuibook.siren.next.ui.SidePane.room(o.win)
                val comes = if (!shell.going || o.stands == null) null else remember(o.stands, o.column != null, besideW, o.kind.split && beside, o.aside?.narrow) {
                    val panel = if (o.aside?.narrow == true) com.oneuibook.siren.next.ui.SidePane.room(o.win) else 0f
                    com.oneuibook.siren.next.ui.ShellComes(o.stands, o.column != null, (if (o.kind.split && beside) besideW else o.win.w) - panel, panel, shell::k)
                }
                val move = comes?.move ?: remember(besideW, motion, lines, room, o.column, o.column?.fold?.folded, o.column?.fold?.turning, asideW) {
                    if (besideW <= 0f) (if (asideW > 0f) o.column?.aside(asideW) { motion.aside.value } else o.column?.turning()) else o.column?.move(besideW, room.beside) ?: com.oneuibook.siren.next.browse.SplitMove({ motion.open.value }, besideW, lines, room.beside)
                }
                // (b83 item 7: an album page's moving cover stops under the player: a phone's player over the pages, the
                // split's player at full screen)
                val covered = remember(besideW, motion) {
                    if (besideW > 0f) ({ motion.expand.value >= 1f }) else ({ motion.open.value >= com.oneuibook.siren.next.layout.Layout.GROW_OPAQUE })
                }
                androidx.compose.runtime.CompositionLocalProvider(com.oneuibook.siren.next.browse.LocalPagesCovered provides covered,
                    androidx.compose.ui.platform.LocalConfiguration provides o.conf) {
                    Pages(app, mod, o.win, o.kind, actions, o.kind.split && beside, barFolded, o.barCovered, o.lift, o.letGo, move, miniDown = motion::drawAhead, miniUp = motion::touchOver, under = o.under, ready = o.ready, pictured = o.pictured, pageW = room.now, column = o.column,
                        row = {
                            com.oneuibook.siren.next.ui.PlayBar(app, o.barWin, motion, plateau, o.lift, o.letGo, risen = shell::k, goes = o.column == null, glides = o.glides)
                            if (o.column != null) com.oneuibook.siren.next.ui.SidePane(app, o.win, motion, plateau)
                        }, aside = o.aside, comes = comes) { motion.run(motion.open, 1f) }
                }
            }
        }
        // the song sheets over everything, the player included, and the menu over them
        val glassBack = remember(appBack, s.palette) { com.oneuibook.siren.next.look.GlassBack(appBack, s.palette.glow.take(2).takeIf { s.track != null && it.size >= 2 }) }
        androidx.compose.runtime.CompositionLocalProvider(com.oneuibook.siren.next.look.LocalGlassBack provides glassBack,
            com.oneuibook.siren.next.browse.LocalWin provides com.oneuibook.siren.next.browse.Win(win.w, win.h)) {
            ItemSheets(m, actions, notices = false)
            // "가사 직접 연결" from the Aa menu (b32 item 8)
            app.linking?.let { com.oneuibook.siren.next.browse.LyricsLinkSheet(app, it) }
            app.lyricsInfo?.let { com.oneuibook.siren.next.browse.LyricsInfoSheet(app, it) }
            app.editing?.let { com.oneuibook.siren.next.browse.LyricsEditSheet(app, it) }
            // (3.2.0 C3: "내 움직이는 커버" from the player's ⋮ or an album page's menu)
            app.myMotionAsk?.let { com.oneuibook.siren.next.browse.MyMotionSheet(app, it) }
            // (3.3.0 E3: the edit screen over the sheet it came from)
            app.coverEdit?.let { j -> com.oneuibook.siren.next.browse.CoverEditor(j) { if (app.coverEdit === j) app.coverEdit = null } }
            // (the pictures to share: of the lyrics, a song, an album or a playlist)
            app.sharing?.let { j -> com.oneuibook.siren.next.share.ShareScreen(app, j) { if (app.sharing === j) app.sharing = null } }
            // (Spotify 무손실: its first setup, opened from 설정 > 소리 or the quality line; it stays while the user is in Spotify's app)
            if (app.lossless.setup) com.oneuibook.siren.next.browse.LosslessSetup(app, actions)
            com.oneuibook.siren.next.settings.LosslessAge(app)
            // (over the sheets above too: what the share sheet says, it says while it is up)
            com.oneuibook.siren.next.browse.Notice(m.menu)
            MenuLayer(menus, dark)
            // (user 12-07: the web player's sign-in is required; over everything until it is there)
            com.oneuibook.siren.next.browse.WebSignInGate(m)
            com.oneuibook.siren.next.ci.WayTrialLayer(app, motion)
            if (BuildConfig.TEST_APP) com.oneuibook.siren.next.ci.GraphicsCheckLayer()
        }
    }
    }
}

/** What the pages take from the window and from what stands round them in it ([com.oneuibook.siren.next.ui.PagesWait]). */
private class PagesIn(
    val win: WindowSpec, val kind: WindowKind, val barWin: WindowSpec, val stands: com.oneuibook.siren.next.ui.ColumnWay?, val column: com.oneuibook.siren.next.ui.ColumnWay?,
    val aside: com.oneuibook.siren.next.ui.SidePane.Way?, val barCovered: () -> Boolean, val lift: (Float) -> Unit, val letGo: (Float) -> Unit,
    val under: () -> Float, val ready: () -> Boolean, val pictured: () -> Boolean, val glides: Boolean, val conf: android.content.res.Configuration,
)

/**
 * The corner radius (px) of the screen [display] is on now, the largest of its four (a foldable's cover screen has smaller
 * ones at the hinge); 0 where it tells none. Read again with each window the shell measures: a fold swaps the screen under
 * the same display. The display's own, not the window's insets': those have none for a corner the window does not reach.
 */
internal fun screenCorner(display: android.view.Display?): Float =
    (0..3).maxOf { display?.getRoundedCorner(it)?.radius ?: 0 }.toFloat()

/** The playing song as a browse item, for the song sheets. */
private fun itemOf(s: PlayerState): BrowseItem? {
    val t = s.track ?: return null
    if (t.id.source != Source.SPOTIFY) return null
    return BrowseItem("track", t.id.local, "spotify:track:" + t.id.local, t.title, t.artist, t.artUrl, t.artUrl, durationMs = t.durationMs,
        albumName = t.album, artistName = t.artist)
}

/** What a tap on a song or a list plays, on the phone's pages and on the watch ([com.oneuibook.siren.next.watch.WatchShelf]). */
internal abstract class PlayActions(protected val app: SirenApp) : BrowseActions {
    /** Another song was picked: one still being opened no longer plays over it ([com.oneuibook.siren.next.browse.YtmTaps]). */
    private fun picked() { app.browse.opening = null }
    override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {
        picked()
        app.play.playContext(contextUri, offsetUri, fallbackUris, fallbackIndex)
    }
    override fun playUris(uris: List<String>, index: Int) { picked(); app.play.playUris(uris, index) }
    /**
     * Songs that are not all Spotify's were picked while Spotify plays on another Siren's own player: they play there too, over the
     * link ([com.oneuibook.siren.next.link.Link.joinOwner]). A speaker, which takes Spotify's songs only, is left as it is.
     */
    private fun toSiren() { app.link.joinOwner() }
    override fun playShared(id: String, index: Int, shuffle: Boolean) {
        picked()
        val pl = app.playlists.get(id) ?: return
        if (pl.tracks.any { it.source != com.oneuibook.siren.next.playlist.UnifiedPlaylists.SRC_SPOTIFY }) toSiren()
        // (Siren 링크: a remote plays it on the device it is the remote of)
        if (!app.link.remote.playMixed(pl, index, shuffle)) app.mixed.play(pl, index, shuffle)
    }
    override fun playSongs(songs: List<com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry>, index: Int, uri: String, title: String, shuffle: Boolean) {
        picked()
        if (songs.any { it.source != com.oneuibook.siren.next.playlist.UnifiedPlaylists.SRC_SPOTIFY }) toSiren()
        if (!app.link.remote.on) {
            app.mixed.play(songs, com.oneuibook.siren.next.state.PlayContext(com.oneuibook.siren.next.state.ContextKind.PLAYLIST, title, uri = uri), index, shuffle)
            return
        }
        // (Siren 링크: the other device is told of a list both have, and the likes are one: from the same song there)
        val song = songs.getOrNull(index) ?: return
        val likes = app.playlists.get(com.oneuibook.siren.next.playlist.UnifiedPlaylists.LIKED_ID)
        val at = likes?.tracks?.indexOfFirst { it.uri == song.uri } ?: -1
        // (one that is not liked: as a tap on it alone)
        if (likes != null && at >= 0) app.link.remote.playMixed(likes, at, shuffle) else app.browse.openItem(song.toItem(), this)
    }
    override fun playLocal(ids: List<String>, index: Int, sourceKey: String?, sourceTitle: String?, shuffle: Boolean) {
        picked()
        val by = app.library.byId()
        val list = ids.mapNotNull { by[it] }
        val at = list.indexOfFirst { it.trackId.value == ids.getOrNull(index) }.coerceAtLeast(0)
        toSiren()
        app.play.playLocal(list, at, sourceKey, sourceTitle, shuffle)
    }
    override fun playYtm(songs: List<com.oneuibook.siren.next.ytm.YtmItem>, index: Int, placeUri: String?, placeTitle: String?) {
        val list = songs.filter { it.playable }.map { com.oneuibook.siren.next.local.LocalSong.ofYtm(it) }
        if (list.isEmpty()) return
        val at = list.indexOfFirst { it.ytm == songs.getOrNull(index)?.id }.coerceAtLeast(0)
        toSiren()
        app.play.playLocal(list, at, placeUri, if (placeUri != null) placeTitle else "YouTube Music")
    }
    override fun settingsRestored() = app.settingsRestored()
    override fun enqueue(e: com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry, next: Boolean) = enqueueAll(listOf(e), next)
    override fun enqueueAll(l: List<com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry>, next: Boolean): com.oneuibook.siren.next.core.ffi.Added {
        // (a song Spotify can't take goes into the queue of the Siren whose Spotify player is followed)
        if (l.any { it.source != com.oneuibook.siren.next.playlist.UnifiedPlaylists.SRC_SPOTIFY }) toSiren()
        return app.play.enqueueAll(l, next)
    }
    override fun ytmRadio(song: com.oneuibook.siren.next.ytm.YtmItem, name: String) { toSiren(); app.play.playYtmRadio(com.oneuibook.siren.next.local.LocalSong.ofYtm(song), name) }
}

/** What the pages ask of the shell. */
private class ShellActions(app: SirenApp, private val activity: Activity, private val sleep: () -> Unit, private val open: () -> Unit) : PlayActions(app) {
    override fun sleepTimer() = sleep()
    override fun sleepStatus(): String? = app.sleep.status(activity)
    // (YTM mode: Google's sign-in page; once kept, the account's name and picture are read in the background)
    override fun signIn(source: Source) {
        if (source != Source.YTM) return
        com.oneuibook.siren.next.ytm.YtmLogin.open(activity) { ok ->
            if (ok) Thread { runCatching { com.oneuibook.siren.next.ytm.Ytm.library.account() } }.start()
        }
    }
    override fun askLocalPermission() {
        val p = mutableListOf(com.oneuibook.siren.next.local.PhoneLibrary.permission())
        runCatching { activity.requestPermissions(p.toTypedArray(), MainActivity.REQ_LOCAL) }
    }
    override fun openPlayer() = open()
    // (user b19 item 1: "Spotify 연결" on Home closed the app: with no Client ID yet authorizeUrl threw. As the old
    // Pages.connect: without one, the step-by-step setup guide where it is made and entered (old SetupGuidePage, P1);
    // and a browser that is missing never crashes it)
    override fun login() {
        if (!app.auth.configured) { app.browse.open(com.oneuibook.siren.next.browse.Route.Settings("guide")); return }
        runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(app.auth.authorizeUrl()))) }
    }
    override fun checkUpdate() = Updater.check { r, _ -> Updater.known = r; r?.let { activity.runOnUiThread { com.oneuibook.siren.next.settings.offer(activity, it) } } }
    override fun updateKnown(): Boolean = Updater.known != null
    override fun loggedOut() { app.store.update { PlayerState() }; app.soloist?.one?.signOut() }
    override fun lyricsChanged(clearCache: Boolean) = app.lyrics.reset(app.store.value, clearCache)
}

/** The music bar's drag up opens the player when let go faster than this (dp a second, old Ui.dpf(400)). */
private const val OPEN_FLING_DP = 400f
/** Or past this: dp of the finger's way where the player comes over the whole window, a share of all of it beside the pages (old: 35 %, of 280dp). */
private const val OPEN_PAST_DP = 100f
private const val OPEN_PAST_BESIDE = 0.35f

/** Settings > 화면 > 펼쳤을 때 플레이어: how a player opened on the cover screen shows once the phone is unfolded. */
const val UNFOLD_PLAYER = "unfold_player"
const val UNFOLD_SPLIT = "split"
const val UNFOLD_FULL = "full"
