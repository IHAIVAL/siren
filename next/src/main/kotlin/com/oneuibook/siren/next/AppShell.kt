package com.oneuibook.siren.next

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import dev.chrisbanes.haze.hazeSource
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseHost
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.ItemSheets
import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.settings.Updater
import com.oneuibook.siren.next.state.Panel
import com.oneuibook.siren.next.state.PlayerState
import kotlinx.coroutines.flow.first
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.Dock
import com.oneuibook.siren.next.ui.rememberBarFold
import com.oneuibook.siren.next.ui.BottomBar
import com.oneuibook.siren.next.ui.PlateauActions
import com.oneuibook.siren.next.ui.PlayerHost
import com.oneuibook.siren.next.ui.PlayerMotion
import com.oneuibook.siren.next.ui.PlayerScreen
import com.oneuibook.siren.next.ui.LocalMenus
import com.oneuibook.siren.next.ui.MenuHost
import com.oneuibook.siren.next.ui.MenuLayer
import com.oneuibook.siren.next.ui.menuTouches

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
fun AppShell(app: SirenApp, given: PlayerMotion? = null) {
    val scope = rememberCoroutineScope()
    // (a test hands its own, already in the state it pictures)
    val motion = given ?: remember { PlayerMotion(scope) }
    val activity = LocalContext.current as Activity
    val d = LocalDensity.current
    val m = app.browse
    val s by app.store.state.collectAsState()
    val liked by m.liked.ids.collectAsState()
    // the one menu host (old GlassMenu): popovers and sheets over everything, closed first by Back
    val menus = remember { MenuHost() }
    menus.others = { m.menu.item != null || m.menu.picking != null || m.menu.sharing != null || m.menu.asking != null || m.menu.savingQueue != null || app.linking != null || app.lyricsInfo != null || app.editing != null || app.sharing != null || app.myMotionAsk != null || app.coverEdit != null }
    menus.closeOthers = { m.menu.close(); m.menu.picking = null; m.menu.sharing = null; m.menu.unlike = null; m.menu.answer(false); m.menu.savingQueue = null; app.linking = null; app.lyricsInfo = null; app.editing = null; app.sharing = null; app.myMotionAsk = null; app.coverEdit?.cancel?.invoke(); app.coverEdit = null }
    // the app tour on the first launch, once (old MainActivity: TourPage.shouldAutoShow)
    // (3.6.0 item 7: after an update, the 새 기능 page once; a first install has the tour, and that version's page as seen)
    LaunchedEffect(Unit) {
        when {
            com.oneuibook.siren.next.settings.Tour.shouldAutoShow(m.prefs) -> {
                com.oneuibook.siren.next.settings.News.markSeen(m.prefs)
                m.open(com.oneuibook.siren.next.browse.Route.Settings("tour"))
            }
            com.oneuibook.siren.next.settings.News.shouldAutoShow(m.prefs) -> m.open(com.oneuibook.siren.next.browse.Route.Settings("news"))
        }
    }
    var split by remember { mutableStateOf(false) }
    val pm = remember {
        PlayerMenus(app, activity, menus, openQueue = { motion.openQueue() }, leave = {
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
    com.oneuibook.siren.next.ui.StatusInk.Apply(activity.window)
    // (2.5.0 round S1: ⋮ 스탠바이 모드, on while the player is open)
    val playerOpen by remember { androidx.compose.runtime.computedStateOf { motion.open.targetValue >= 0.5f } }
    com.oneuibook.siren.next.ui.Standby.Apply(activity.window, playerOpen)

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
    LaunchedEffect(s.palette) { m.coverAccent = s.palette.corners.firstOrNull() ?: 0 }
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
    // (12-12 item 4: a file opened from another app plays, and the player opens for it)
    val fileOpened by DefaultApp.openPlayer.collectAsState()
    LaunchedEffect(fileOpened) { if (fileOpened) { DefaultApp.opened(); motion.run(motion.open, 1f) } }
    // (user 12-23: the Siren this device was the remote of is gone, so the player that showed it closes)
    val remoteLeft by app.link.remote.left.collectAsState()
    LaunchedEffect(remoteLeft) { if (remoteLeft) { app.link.remote.leftSeen(); motion.shut() } }
    // (the card widget, user 12-13: a tap on its cover opens the player, its lyrics button the lyrics page, its 이어서 재생
    // button the queue; a tap that started the app waits a moment for the last queue to come back)
    val widgetAsk by com.oneuibook.siren.next.widget.WidgetOpen.asked.collectAsState()
    LaunchedEffect(widgetAsk) {
        val ask = widgetAsk ?: return@LaunchedEffect
        com.oneuibook.siren.next.widget.WidgetOpen.taken()
        if (app.store.value.track == null) kotlinx.coroutines.withTimeoutOrNull(com.oneuibook.siren.next.widget.WidgetOpen.WAIT_MS) { app.store.state.first { it.track != null } }
        if (app.store.value.track == null) return@LaunchedEffect
        motion.run(motion.open, 1f).join()
        when (ask) {
            com.oneuibook.siren.next.widget.WidgetOpen.Target.PLAYER -> {}
            com.oneuibook.siren.next.widget.WidgetOpen.Target.LYRICS -> if (motion.second != Panel.LYRICS && !(motion.lyrics.targetValue > 0.5f && motion.sheet.targetValue < 0.5f)) motion.toggleLyrics()
            com.oneuibook.siren.next.widget.WidgetOpen.Target.QUEUE -> motion.openQueue()
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalMenus provides menus, com.oneuibook.siren.next.browse.LocalLook provides look) {
    BoxWithConstraints(Modifier.fillMaxSize().menuTouches(menus)) {
        val bars = WindowInsets.systemBars
        val display = activity.windowManager.maximumWindowMetrics.bounds
        val given = LocalDisplayDp.current
        val win = WindowSpec(
            maxWidth.value, maxHeight.value,
            // (old MainActivity: the status bar's top, the navigation bar's bottom and, apart, the gesture area's bottom)
            Insets(bars.getTop(d) / d.density, WindowInsets.navigationBars.getBottom(d) / d.density,
                WindowInsets.mandatorySystemGestures.getBottom(d) / d.density),
            given?.first ?: (maxOf(display.width(), display.height()) / d.density),
            given?.second ?: (minOf(display.width(), display.height()) / d.density),
            d.density,
            // (now-playing bar §1: the strip's auto setting has none in a window shared with another app)
            multiWindow = activity.isInMultiWindowMode,
            corner = screenCorner(androidx.compose.ui.platform.LocalView.current.display) / d.density,
        )
        val kind = WindowKind.of(win)
        split = kind.split
        // a split window shows the player beside the pages once something plays (again when the window becomes a split);
        // dragged away by its handle it stays away until the music bar or a song brings it back (b19 item 6)
        val hasTrack = s.track != null
        LaunchedEffect(kind.split, hasTrack) { if (kind.split && hasTrack && motion.open.targetValue < 1f) motion.run(motion.open, 1f) }
        // (user 12-06 05:52 KST, "전체화면에서 접으면 => 플레이어 / 스플릿뷰에서 접으면 => 탐색메뉴": folded out of the split,
        // where the player stood beside the pages, the pages stay and the music bar is under them; folded out of the full
        // window the player stays. Unfolded again the rule above opens it beside the pages, or the full window is still
        // there. A fold is the display changing; a turn keeps the display and the player)
        // (the display and the window's size can arrive a frame apart, either first: the two are compared once they have
        // stood still for a moment, against how they stood before)
        val displayNow = win.displayLong to win.displayShort
        val last = remember { object { var display = displayNow; var split = kind.split; var openedOn: Pair<Float, Float>? = null } }
        val displayState = androidx.compose.runtime.rememberUpdatedState(displayNow)
        // (the display the player was opened on: the cover screen's or the inner one's)
        LaunchedEffect(Unit) {
            androidx.compose.runtime.snapshotFlow { motion.open.targetValue > 0f }.collect { on -> if (on) last.openedOn = displayState.value }
        }
        // (2.0.0 item 25 O2: the player opened or expanded while a song plays on another device asks Spotify once where
        // it plays; another device may have taken it without a word to this one)
        LaunchedEffect(Unit) {
            var was = false to false
            androidx.compose.runtime.snapshotFlow { (motion.open.targetValue >= 1f) to (motion.expand.targetValue >= 1f) }.collect { now ->
                if ((now.first && !was.first) || (now.second && !was.second)) app.spotify.onPlayerShown()
                was = now
            }
        }
        LaunchedEffect(displayNow, kind.split) {
            repeat(FOLD_SETTLE_FRAMES) { androidx.compose.runtime.withFrameNanos { } }
            if (last.display != displayNow && last.split && !kind.split && motion.expand.targetValue < 0.5f && motion.open.targetValue > 0f)
                motion.open.snapTo(0f)
            // (b32, user "여기서 열면 스플릿뷰일지 전체화면일지 옵션 토글로 주자": a player opened on the cover screen and then
            // unfolded comes as Settings > 화면 says, beside the pages (the default) or over the whole window. Once: from
            // then on it has been open on this display, and a fold and unfold bring it back as it was, the rule above)
            val on = last.openedOn
            if (kind.split && motion.open.targetValue > 0f && on != null && on != displayNow) {
                motion.expand.snapTo(if (m.prefs.getString(UNFOLD_PLAYER, UNFOLD_SPLIT) == UNFOLD_FULL) 1f else 0f)
                last.openedOn = displayNow
            }
            last.display = displayNow
            last.split = kind.split
        }
        val kindNow = androidx.compose.runtime.rememberUpdatedState(kind)
        val plateau = remember {
            object : PlateauActions {
                override fun toggle() = app.play.toggle()
                override fun next() = app.play.next()
                override fun previous() = app.play.previous()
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
                override fun volume() = com.oneuibook.siren.next.playback.PlayerVolume.level(app, app.store.value.output, app.spotify.remoteVolume)
                override fun setVolume(v: Float, done: Boolean) =
                    com.oneuibook.siren.next.playback.PlayerVolume.set(app, app.store.value.output, v, done) { p, d -> app.spotify.setRemoteVolume(p, d) }
                override fun artist() {
                    // (old goArtist + leaveForPage: the artist's page; the player makes room for it)
                    val y = app.store.value.track?.takeIf { it.id.source == Source.YTM && it.artistId.isNotEmpty() }
                    if (y != null) {
                        // (YTM mode: a YouTube Music song's artist is its YouTube Music page)
                        motion.run(motion.sheet, 0f)
                        if (kindNow.value.split) motion.run(motion.expand, 0f) else motion.run(motion.open, 0f)
                        m.openYtm(com.oneuibook.siren.next.ytm.YtmItem(com.oneuibook.siren.next.ytm.YtmKind.ARTIST, y.artistId, y.artist.substringBefore(", ")))
                        return
                    }
                    val t = app.store.value.track?.takeIf { it.id.source == Source.SPOTIFY } ?: return
                    app.io.execute {
                        // (API diet A8: the player already knows the artist; asked only when it doesn't)
                        val a = if (t.artistId.isNotEmpty()) org.json.JSONObject().put("id", t.artistId).put("name", t.artist.substringBefore(", "))
                            else runCatching { m.spotify.get("/tracks/${t.id.local}").optJSONArray("artists")?.optJSONObject(0) }.getOrNull() ?: return@execute
                        val id = a.optString("id").ifEmpty { return@execute }
                        app.main.post {
                            motion.run(motion.sheet, 0f)
                            if (kindNow.value.split) motion.run(motion.expand, 0f) else motion.run(motion.open, 0f)
                            m.open(com.oneuibook.siren.next.browse.Route.Artist(com.oneuibook.siren.next.browse.BrowseItem("artist", id, "spotify:artist:$id", a.optString("name", t.artist))))
                        }
                    }
                }
            }
        }
        val host = remember { object : PlayerHost { override fun output() = pm.output() } }
        // the music bar's drag up opens the player with the finger: beside the pages its top edge goes with the finger
        // from the bar's place to the window's top; elsewhere it is open after 280dp (old MainActivity.OPEN_DRAG_DP)
        val span = if (kind.split) com.oneuibook.siren.next.ui.Dock.spot(win).bar.t.coerceAtLeast(120f) else OPEN_DRAG_DP
        val lift = remember(span) { { dy: Float -> motion.drag(motion.open, -dy / span); Unit } }
        // (old MainActivity.onMiniDragEnd: open on a flick up faster than 400dp/s, or past 35% when not flung down)
        val letGo = remember(span) { { vy: Float ->
            val k = motion.open.value
            motion.run(motion.open, if (vy < -OPEN_FLING_DP || (vy <= OPEN_FLING_DP && k > 0.35f)) 1f else 0f); Unit
        } }
        // (the app under the menus is recorded: their glass blurs it, old GlassMenu over Glass.Backdrop. Ally QA 12-06: the
        // old sheets were frosted with the cover's colours in them, Next's plain white)
        val appBack = rememberHazeState()
        Box(Modifier.fillMaxSize().hazeSource(appBack)) {
            // (the pages make room for the player beside them once it is there, not on its way: b32 item 2; the music bar
            // is drawn until the player growing out of it covers it)
            val beside by remember(motion) { androidx.compose.runtime.computedStateOf { motion.open.value >= 1f } }
            val barFolded = remember { mutableStateOf(false) }
            PlayerScreen(app, win, motion, host, plateau, barFolded = { barFolded.value && app.browse.nav.collapses.value }) { mod, besideW ->
                val move = remember(besideW, motion) { if (besideW > 0f) com.oneuibook.siren.next.browse.SplitMove({ motion.open.value }, besideW) else null }
                // (b83 item 7: an album page's moving cover stops under the player: a phone's player over the pages, the
                // split's player at full screen)
                val covered = remember(besideW, motion) {
                    if (besideW > 0f) ({ motion.expand.value >= 1f }) else ({ motion.open.value >= com.oneuibook.siren.next.layout.Layout.GROW_OPAQUE })
                }
                androidx.compose.runtime.CompositionLocalProvider(com.oneuibook.siren.next.browse.LocalPagesCovered provides covered) {
                    Pages(app, mod, win, kind, actions, beside, barFolded, { motion.open.value >= com.oneuibook.siren.next.layout.Layout.GROW_OPAQUE }, lift, letGo, move) { motion.run(motion.open, 1f) }
                }
            }
        }
        // the song sheets over everything, the player included, and the menu over them
        val glassBack = remember(appBack, s.palette) { com.oneuibook.siren.next.look.GlassBack(appBack, s.palette.glow.take(2).takeIf { s.track != null && it.size >= 2 }) }
        androidx.compose.runtime.CompositionLocalProvider(com.oneuibook.siren.next.look.LocalGlassBack provides glassBack,
            com.oneuibook.siren.next.browse.LocalWin provides com.oneuibook.siren.next.browse.Win(win.w, win.h)) {
            ItemSheets(m, actions)
            // "가사 직접 연결" from the Aa menu (b32 item 8)
            app.linking?.let { com.oneuibook.siren.next.browse.LyricsLinkSheet(app, it) }
            app.lyricsInfo?.let { com.oneuibook.siren.next.browse.LyricsInfoSheet(app, it) }
            app.editing?.let { com.oneuibook.siren.next.browse.LyricsEditSheet(app, it) }
            app.sharing?.let { com.oneuibook.siren.next.browse.LyricsShareSheet(app, it) }
            // (3.2.0 C3: "내 움직이는 커버" from the player's ⋮ or an album page's menu)
            app.myMotionAsk?.let { com.oneuibook.siren.next.browse.MyMotionSheet(app, it) }
            // (3.3.0 E3: the edit screen over the sheet it came from)
            app.coverEdit?.let { j -> com.oneuibook.siren.next.browse.CoverEditor(j) { if (app.coverEdit === j) app.coverEdit = null } }
            MenuLayer(menus, dark)
            // (user 12-07: the web player's sign-in is required; over everything until it is there)
            com.oneuibook.siren.next.browse.WebSignInGate(m)
        }
    }
    }
}

/**
 * The corner radius (px) of the screen [display] is on now, the largest of its four (a foldable's cover screen has smaller
 * ones at the hinge); 0 where it tells none. Read again with each window the shell measures: a fold swaps the screen under
 * the same display. The display's own, not the window's insets': those have none for a corner the window does not reach.
 */
internal fun screenCorner(display: android.view.Display?): Float =
    (0..3).maxOf { display?.getRoundedCorner(it)?.radius ?: 0 }.toFloat()

/** The browse pages with the bottom bar over their foot; scrolling down folds the bar (Settings > bottom bar). */
@Composable
private fun Pages(
    app: SirenApp, mod: Modifier, win: WindowSpec, kind: WindowKind, actions: BrowseActions, playerOpen: Boolean,
    barFolded: androidx.compose.runtime.MutableState<Boolean>, barCovered: () -> Boolean,
    lift: (Float) -> Unit, letGo: (Float) -> Unit, move: com.oneuibook.siren.next.browse.SplitMove?, openPlayer: () -> Unit,
) {
    val m = app.browse
    val s by app.store.state.collectAsState()
    val collapses by m.nav.collapses.collectAsState()
    var folded by barFolded
    val fold = remember(collapses) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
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
        val w = maxWidth.value
        @Suppress("NAME_SHADOWING") val folded = folded && !searching
        val h = maxHeight.value
        // on a split the player is beside the pages: no music bar there
        val music = (s.track != null || m.opening != null) && (!kind.split || !playerOpen)
        // the old Dock: the tablet row in a tablet-sized window (wide, ≥ 840dp: Classic.tabletDock)
        val tablet = com.oneuibook.siren.next.layout.Classic.tabletDock(win.w, win.h)
        val places by m.nav.places.collectAsState()
        val folds = folded && collapses && music && !tablet && win.w < Dock.ROW_MIN_W
        val barH = Dock.chrome(Dock.geometry(w, h, foot, tablet, places.size + 1, if (music) 1f else 0f, if (folds) 1f else 0f, win.w), h)
        // (the bar and the pages' foot under it go by the one fold)
        val barFold = rememberBarFold(folds)
        val pillPlace = remember(h, foot, tablet, win.w, raise, dens) { Dock.pillPlace(h, foot, tablet, win.w, { barFold.value }) { raise() / dens.density } }
        val cover = s.palette.corners.take(3)
        // (the pages are what the bars' frost blurs, old Glass.Backdrop)
        val backdrop = rememberHazeState()
        // (the pages size their cards for the app's window, as the shell measured it)
        androidx.compose.runtime.CompositionLocalProvider(com.oneuibook.siren.next.browse.LocalWin provides com.oneuibook.siren.next.browse.Win(win.w, win.h),
            com.oneuibook.siren.next.browse.LocalSplitMove provides move,
            com.oneuibook.siren.next.browse.LocalPillPlace provides pillPlace,
            // (3.7.0 S4: Settings > 플레이어 화면's preview: this window, and whether the player is beside the pages now)
            com.oneuibook.siren.next.settings.LocalPreviewHost provides com.oneuibook.siren.next.settings.PreviewHost(win, kind.split && playerOpen),
            // (b105 item 7: the rails size their cards for the pages' own width)
            com.oneuibook.siren.next.browse.LocalPageW provides w,
            // (12-12 item 2: the song rows' playing mark)
            com.oneuibook.siren.next.browse.LocalNowPlaying provides com.oneuibook.siren.next.browse.nowPlaying(m.opening, s.track?.id?.value, s.playback.playing,
                s.track?.let { com.oneuibook.siren.next.ytm.YtmFallback.standsFor(it.id.value) })) {
            val pagePad = remember(barH, raise, dens) { com.oneuibook.siren.next.browse.FootPadding { barH.dp + with(dens) { raise().toDp() } } }
            BrowseHost(m, actions, Modifier.fillMaxSize().hazeSource(backdrop).nestedScroll(fold),
                padding = pagePad, cover = cover, sheets = false,
                // (2.5.1 A-1: home's glow rests while the full player covers the pages; beside them, in the split, it goes on)
                paused = { !kind.split && barCovered() })
        }
        BottomBar(app, m, w, h, barFold, foot, tablet, openPlayer, Modifier.offset { androidx.compose.ui.unit.IntOffset(0, -raise()) }, showMusic = music, windowW = win.w,
            onOpenDrag = lift, onOpenRelease = letGo, backdrop = backdrop, miniCovered = barCovered)
    }
}

/** The playing song as a browse item, for the song sheets. */
private fun itemOf(s: PlayerState): BrowseItem? {
    val t = s.track ?: return null
    if (t.id.source != Source.SPOTIFY) return null
    return BrowseItem("track", t.id.local, "spotify:track:" + t.id.local, t.title, t.artist, t.artUrl, t.artUrl, durationMs = t.durationMs,
        albumName = t.album, artistName = t.artist)
}

/** What the pages ask of the shell. */
private class ShellActions(private val app: SirenApp, private val activity: Activity, private val sleep: () -> Unit, private val open: () -> Unit) : BrowseActions {
    override fun sleepTimer() = sleep()
    override fun sleepStatus(): String? = app.sleep.status(activity)
    /** Another song was picked: one still being opened no longer plays over it ([com.oneuibook.siren.next.browse.YtmTaps]). */
    private fun picked() { app.browse.opening = null }
    override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {
        picked()
        app.play.playContext(contextUri, offsetUri, fallbackUris, fallbackIndex)
    }
    override fun playUris(uris: List<String>, index: Int) { picked(); app.play.playUris(uris, index) }
    override fun playShared(id: String, index: Int, shuffle: Boolean) {
        picked()
        val pl = app.playlists.get(id) ?: return
        // (Siren 링크: a remote plays it on the device it is the remote of)
        if (app.link.remote.on) app.link.remote.playMixed(pl, index, shuffle) else app.mixed.play(pl, index, shuffle)
    }
    override fun playLocal(ids: List<String>, index: Int, sourceKey: String?, sourceTitle: String?, shuffle: Boolean) {
        picked()
        val by = app.library.byId()
        val list = ids.mapNotNull { by[it] }
        val at = list.indexOfFirst { it.trackId.value == ids.getOrNull(index) }.coerceAtLeast(0)
        app.play.playLocal(list, at, sourceKey, sourceTitle, shuffle)
    }
    override fun playYtm(songs: List<com.oneuibook.siren.next.ytm.YtmItem>, index: Int, placeUri: String?, placeTitle: String?) {
        val list = songs.filter { it.playable }.map { com.oneuibook.siren.next.local.LocalSong.ofYtm(it) }
        if (list.isEmpty()) return
        val at = list.indexOfFirst { it.ytm == songs.getOrNull(index)?.id }.coerceAtLeast(0)
        app.play.playLocal(list, at, placeUri, if (placeUri != null) placeTitle else "YouTube Music")
    }
    override fun ytmNext(song: com.oneuibook.siren.next.ytm.YtmItem): Boolean = app.play.playNext(com.oneuibook.siren.next.local.LocalSong.ofYtm(song))
    override fun ytmRadio(song: com.oneuibook.siren.next.ytm.YtmItem, name: String) = app.play.playYtmRadio(com.oneuibook.siren.next.local.LocalSong.ofYtm(song), name)
    // (YTM mode: Google's sign-in page; once kept, the account's name and picture are read in the background)
    override fun signIn(source: Source) {
        if (source != Source.YTM) return
        com.oneuibook.siren.next.ytm.YtmLogin.open(activity) { ok ->
            if (ok) Thread { runCatching { com.oneuibook.siren.next.ytm.Ytm.library.account() } }.start()
        }
    }
    override fun askLocalPermission() {
        val p = mutableListOf(com.oneuibook.siren.next.local.LocalLibrary.permission())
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
    override fun loggedOut() { app.store.update { PlayerState() } }
    override fun lyricsChanged(clearCache: Boolean) = app.lyrics.reset(app.store.value, clearCache)
}

/** The music bar's drag up opens the player when let go faster than this (dp a second, old Ui.dpf(400)). */
private const val OPEN_FLING_DP = 400f
/** Old MainActivity.OPEN_DRAG_DP: the music bar dragged this far up has the player open. */
private const val OPEN_DRAG_DP = 280f

/** Settings > 화면 > 펼쳤을 때 플레이어: how a player opened on the cover screen shows once the phone is unfolded. */
const val UNFOLD_PLAYER = "unfold_player"
const val UNFOLD_SPLIT = "split"
const val UNFOLD_FULL = "full"

/** How many frames the display and the window stand still before a fold is read from them. */
private const val FOLD_SETTLE_FRAMES = 8
