package com.oneuibook.siren.next.desktop

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.Pages
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.CoverEditor
import com.oneuibook.siren.next.browse.Desk
import com.oneuibook.siren.next.browse.ItemMenu
import com.oneuibook.siren.next.browse.ItemSheets
import com.oneuibook.siren.next.browse.LocalDesk
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.LocalPageHead
import com.oneuibook.siren.next.browse.LocalPagesCovered
import com.oneuibook.siren.next.browse.LocalWin
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.browse.MyMotionAsk
import com.oneuibook.siren.next.browse.MyMotionSheet
import com.oneuibook.siren.next.browse.PageHead
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.SharePick
import com.oneuibook.siren.next.browse.SplitMove
import com.oneuibook.siren.next.browse.Win
import com.oneuibook.siren.next.browse.pageStart
import com.oneuibook.siren.next.ci.FrameStats
import com.oneuibook.siren.next.desktop.ffi.soundPlaces
import com.oneuibook.siren.next.layout.Layout
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.look.GlassBack
import com.oneuibook.siren.next.look.LocalGlassBack
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.playback.SleepTimer
import com.oneuibook.siren.next.state.Panel
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.playlist.AppLike
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.local.ofYtm
import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.spotify.DeviceNames
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.ui.Dock
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.LocalMenus
import com.oneuibook.siren.next.ui.MenuEntry
import com.oneuibook.siren.next.ui.MenuHost
import com.oneuibook.siren.next.ui.MenuLayer
import com.oneuibook.siren.next.ui.PlateauActions
import com.oneuibook.siren.next.ui.PlayerHost
import com.oneuibook.siren.next.ui.PlayerMotion
import com.oneuibook.siren.next.ui.PlayerScreen
import com.oneuibook.siren.next.ui.SongInfoLoad
import com.oneuibook.siren.next.ui.menuTouches
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date

/**
 * The window's whole inside: the phone's AppShell for the PC, laid out as [PcLayout] says.
 * The pages with the bottom bar, the player beside or over them, and the sheets and menus over both. [screen]: its two sides in dp
 * (null: the window's), which tell a tablet's shape from a phone's. [top]: what lies over all of it at the window's upper edge.
 */
@Composable
fun PcShell(app: PcApp, screen: Pair<Float, Float>? = null, given: PlayerMotion? = null, menus: MenuHost = remember { MenuHost() }, top: @Composable BoxScope.() -> Unit = {}) =
    CompositionLocalProvider(LocalContext provides app, LocalDesk provides app.desk) { app.desk.Fields { Shell(app, screen, given, menus, top) } }

@Composable
private fun Shell(app: PcApp, screen: Pair<Float, Float>?, given: PlayerMotion?, menus: MenuHost, corner: @Composable BoxScope.() -> Unit) {
    val scope = rememberCoroutineScope()
    val motion = given ?: remember { PlayerMotion(scope) }
    val m = app.browse
    val density = LocalDensity.current.density
    val s by app.store.state.collectAsState()
    val liked by m.liked.ids.collectAsState()
    menus.others = { app.coverEdit != null }
    // (first on the way back's list, so last asked: with nothing left to close, to where the user was before)
    BackHandler(app.trail.hasBack) { app.trail.back() }
    LaunchedEffect(app) { snapshotFlow { app.trail.place() }.collect { app.trail.seen(); FrameStats.moveTouched("page") } }
    val split = remember { mutableStateOf(false) }
    val wide = remember { mutableStateOf(false) }
    /** Lyrics and queue open beside the pages while the player is down (layout 3). */
    val panel = remember { mutableStateOf(false) }
    /** Out of the way of a page that opens. */
    val leave = {
        motion.run(motion.sheet, 0f)
        if (split.value) motion.run(motion.expand, 0f) else motion.run(motion.open, 0f)
        Unit
    }
    val pm = remember { PcMenus(app, menus, { wide.value }, openQueue = { motion.openQueue() }, leave = leave) }
    val actions = remember { PcActions(app, { pm.sleepMenu() }) { motion.run(motion.open, 1f) } }
    val plateau = remember { PcPlateau(app, motion, pm, leave) }

    val theme by m.app.theme.collectAsState()
    val accentKey by m.app.accentKey.collectAsState()
    val dark = m.app.dark(isSystemInDarkTheme()).also { theme.length }
    val look = Look(dark, m.app.accent(app, dark, accentKey, m.coverAccent))
    SideEffect { app.painted = look }
    val mode = LocalInputModeManager.current
    SideEffect {
        // (in a narrow window with the player down it comes up with them)
        app.shortcuts.lyrics = {
            if (!panel.value && motion.open.targetValue < 0.5f) { motion.run(motion.open, 1f); if (motion.lyrics.targetValue < 0.5f) motion.toggleLyrics() }
            else motion.show(Panel.LYRICS)
        }
        app.shortcuts.over = { menus.open }
        app.shortcuts.tabbing = { mode.inputMode == InputMode.Keyboard }
    }

    // (the plateau's heart and ✓ follow the liked songs the pages know; the cover's colour is the "album" accent)
    val tid = s.track?.id
    LaunchedEffect(tid) { tid?.takeIf { it.source == Source.SPOTIFY }?.let { m.liked.check(listOf(it.local)) } }
    val checks by m.checks.collectAsState()
    LaunchedEffect(tid, liked, checks) {
        val t = app.store.value.track ?: return@LaunchedEffect
        val spotify = t.id.source == Source.SPOTIFY
        val on = t.copy(liked = if (spotify) t.id.local in liked else t.liked, appLiked = (if (spotify) t.id.local else t.id.value) in checks)
        if (on != t) app.store.update { if (it.track?.id == t.id) it.copy(track = it.track?.copy(liked = on.liked, appLiked = on.appLiked)) else it }
    }
    // (what the account plays elsewhere is asked when the player comes up, as on the phone)
    LaunchedEffect(app) { snapshotFlow { motion.open.targetValue > 0.5f }.collect { if (it && app.auth.loggedIn) app.connect.onPlayerShown() } }
    LaunchedEffect(s.palette) { m.coverAccent = s.palette.corners.firstOrNull() ?: 0 }
    // (their sheets have not come over yet)
    LaunchedEffect(app.linking, app.editing, app.sharing, app.lyricsInfo) {
        if (app.linking == null && app.editing == null && app.sharing == null && app.lyricsInfo == null) return@LaunchedEffect
        app.linking = null; app.editing = null; app.sharing = null; app.lyricsInfo = null
        app.say(app.getString(R.string.pc_not_yet))
    }

    CompositionLocalProvider(LocalMenus provides menus, LocalLook provides look, com.oneuibook.siren.next.browse.LocalBrowseActions provides actions) {
        BoxWithConstraints(Modifier.fillMaxSize().menuTouches(menus)) {
            val display = screen ?: (maxWidth.value to maxHeight.value)
            val win = WindowSpec(maxWidth.value, maxHeight.value, displayLong = maxOf(display.first, display.second, maxWidth.value),
                displayShort = minOf(display.first, display.second), density = density, statusBar = false)
            val kind = WindowKind.of(win)
            // (layout 3 has the player along the foot and opens it over the pages. The player goes to its place there and back
            // before the window is laid out the other way, so no frame shows it where it does not belong)
            val row = app.layout.kind == 3 && win.w >= PcLayout.WIDE
            var alone by remember { mutableStateOf(row) }
            LaunchedEffect(row) {
                if (row) { if (kind.split && motion.expand.targetValue < 0.5f) motion.open.snapTo(0f); motion.expand.snapTo(1f) }
                else if (alone) { motion.expand.snapTo(motion.open.targetValue); if (kind.split && app.store.value.track != null) motion.open.snapTo(1f) }
                alone = row
            }
            val splits = kind.split && !alone
            split.value = splits
            panel.value = alone
            wide.value = win.w >= Desk.MENU_FROM
            // (a wide window shows the player beside the pages once something plays)
            val hasTrack = s.track != null
            LaunchedEffect(splits, row, hasTrack) { if (splits && !row && hasTrack && motion.open.targetValue < 1f) motion.run(motion.open, 1f) }
            val host = remember { object : PlayerHost { override fun output() = pm.output() } }
            // (the music bar's drag up opens the player with the finger)
            val span = if (splits) Dock.spot(win).bar.t.coerceAtLeast(120f) else OPEN_DRAG_DP
            val lift = remember(span) { { dy: Float -> motion.drag(motion.open, -dy / span); Unit } }
            val letGo = remember(span) { { vy: Float ->
                val k = motion.open.value
                motion.run(motion.open, if (vy < -OPEN_FLING_DP || (vy <= OPEN_FLING_DP && k > 0.35f)) 1f else 0f); Unit
            } }
            val back = rememberHazeState()
            Box(Modifier.fillMaxSize().hazeSource(back)) {
                val beside by remember(motion) { derivedStateOf { motion.open.value >= 1f } }
                val barFolded = remember { mutableStateOf(false) }
                // (a narrow window is a phone's in every layout)
                val places = app.layout.kind >= 2 && win.w >= PcLayout.WIDE
                PlayerScreen(app, win, motion, host, plateau, barFolded = { barFolded.value && m.nav.collapses.value }, row = if (alone) remember(win.w, win.h) { PlayRow.spot(win.w, win.h) } else null,
                    pagesStart = if (places) PcLayout.library(win.w, win.w, app.layout.narrow) else 0f) { mod, besideW ->
                    val over = { motion.open.value >= Layout.GROW_OPAQUE }
                    val covered = remember(besideW, motion) { if (besideW > 0f) ({ motion.expand.value >= 1f }) else over }
                    BoxWithConstraints(mod) {
                        val pane = maxWidth.value
                        val panelW = PcLayout.panel(win.w)
                        val panel = if (alone && hasTrack && motion.panel() != null) panelW else 0f
                        val panelNow = animateFloatAsState(panel, tween(250), label = "panel")
                        val foot = if (alone && hasTrack) PlayRow.ROOM else 0f
                        val rowNow = animateFloatAsState(if (alone && hasTrack) 1f else 0f, tween(250), label = "row")
                        val library = if (places) PcLayout.library(win.w, if (besideW > 0f && hasTrack) besideW else pane - panel, app.layout.narrow) else 0f
                        val column = animateFloatAsState(library, tween(250), label = "library")
                        val head = remember(places, library, panel) { if (places) PageHead(PcLayout.HEAD.dp, avatar = false, start = library.dp, end = panel.dp, endNow = { panelNow.value.dp }) { column.value.dp } else PageHead() }
                        val move = remember(besideW, motion, places) { if (besideW > 0f && !places) SplitMove({ motion.open.value }, besideW) else null }
                        // (the pages lie under the library and the row, whose glass shows their background)
                        CompositionLocalProvider(LocalPagesCovered provides covered, LocalPageHead provides head) {
                            Pages(app, Modifier.fillMaxSize(), win, kind, actions, beside, barFolded, over, lift, letGo, move, rowRoom = foot.takeIf { alone }, still = true, top = if (!places) null else ({ pages ->
                                LibraryColumn(app, app.layout, library, { column.value }, pages) { rowNow.value * (PlayRow.ROOM - PcLayout.GAP) }
                                PlacesRow(app, app.layout, pane - library - panel, pages, Modifier.align(Alignment.TopCenter).pageStart(head))
                                if (alone) {
                                    SidePanel(app, motion, plateau, panelW, { panelNow.value }, foot, leave)
                                    if (rowNow.value > 0f) with(PlayRow) { Row(app, motion, win.w, win.h, pages, { rowNow.value }, plateau, lift, letGo) { motion.run(motion.open, 1f) } }
                                }
                            })) { motion.run(motion.open, 1f) }
                        }
                    }
                }
            }
            val glass = remember(back, s.palette) { GlassBack(back, s.palette.glow.take(2).takeIf { s.track != null && it.size >= 2 }) }
            CompositionLocalProvider(LocalGlassBack provides glass, LocalWin provides Win(win.w, win.h)) {
                SongNote(app)
                ItemSheets(m, actions)
                app.myMotionAsk?.let { MyMotionSheet(app, it) }
                app.coverEdit?.let { j -> CoverEditor(j) { if (app.coverEdit === j) app.coverEdit = null } }
                MenuLayer(menus, dark)
                corner()
                app.desk.Load()
                app.desk.Tips()
            }
        }
    }
}

/** The plateau's buttons. */
private class PcPlateau(private val app: PcApp, private val motion: PlayerMotion, private val menus: PcMenus, private val leave: () -> Unit) : PlateauActions {
    override fun toggle() = app.toggle()
    override fun next() = app.play.next()
    override fun previous() = app.play.previous()
    override fun seek(ms: Long) = app.play.seek(ms)
    override fun shuffle() = app.play.toggleShuffle()
    override fun repeat() {
        app.play.cycleRepeat()
        app.say(app.getString(when (app.store.value.repeat) { RepeatMode.ONE -> R.string.repeat_one; RepeatMode.ALL -> R.string.repeat_all; else -> R.string.repeat_off }))
    }
    override fun add() = menus.plus()
    override fun more() = menus.more()
    override fun output() = menus.output()
    override fun quality() = menus.sound()
    override fun queue() = motion.show(Panel.QUEUE)
    override fun lyrics() = motion.show(Panel.LYRICS)
    override fun volume(): Float = app.level()
    override fun setVolume(v: Float, done: Boolean) = app.setLevel(v, done)

    /** The artist's page; the player makes room for it. */
    override fun artist() {
        val now = app.store.value.track
        if (now?.id?.source == Source.YTM && now.artistId.isNotEmpty()) {
            leave()
            app.browse.openYtm(YtmItem(YtmKind.ARTIST, now.artistId, now.artist.substringBefore(", ")))
            return
        }
        val file = now?.takeIf { it.id.source == Source.LOCAL }?.let { app.library.byId()[it.id.value] }
        if (file != null) {
            leave()
            app.browse.open(Route.Detail(LocalLibrary.groupItem(file.artistKey, listOf(file), false)))
            return
        }
        val t = now?.takeIf { it.id.source == Source.SPOTIFY } ?: return
        app.io.execute {
            // (asked only when the player does not know the artist)
            val a = if (t.artistId.isNotEmpty()) JSONObject().put("id", t.artistId).put("name", t.artist.substringBefore(", "))
                else runCatching { app.browse.spotify.get("/tracks/${t.id.local}").optJSONArray("artists")?.optJSONObject(0) }.getOrNull() ?: return@execute
            val id = a.optString("id").ifEmpty { return@execute }
            app.main.post {
                leave()
                app.browse.open(Route.Artist(BrowseItem("artist", id, "spotify:artist:$id", a.optString("name", t.artist))))
            }
        }
    }
}

/** The player's menus (the phone's PlayerMenus), with what there is on a PC. */
private class PcMenus(private val app: PcApp, private val host: MenuHost, private val wide: () -> Boolean, private val openQueue: () -> Unit, private val leave: () -> Unit) {
    private fun str(id: Int, vararg a: Any) = app.getString(id, *a)

    /** The quality line: where the song comes from and what it is, and where the sound goes. */
    fun sound() {
        val s = app.store.value
        val spotify = Quality.source(s) == Source.SPOTIFY
        val from = Quality.source(s)?.let { str(if (spotify) R.string.nav_source_spotify else if (it == Source.YTM) R.string.nav_source_ytm else R.string.nav_source_local) }
        val quality = Quality.of(s)
        val figures = quality?.steps()?.first()?.let { if (spotify && quality == Quality.SPOTIFY_WEB) it + " · " + str(R.string.snd_song_web) else it }
            ?: if (Quality.spotifyApp(s)) str(R.string.quality_by_app) else null
        val song = listOfNotNull(from, figures).joinToString(" · ")
        // (another device plays: what comes out of it is its own)
        if (s.output.elsewhere) {
            host.pop(listOf(MenuEntry(if (from == null) str(R.string.snd_song_unknown) else str(R.string.snd_song_fmt, from), BIcon.WAVE),
                MenuEntry(str(R.string.snd_switch_output), glyph = app.glyphOf(s.output.type)) { output() }), heading = str(R.string.quality_remote, s.output.name), anchor = host.anchor("quality"))
            return
        }
        host.pop(listOf(MenuEntry(if (song.isEmpty()) str(R.string.snd_song_unknown) else str(R.string.snd_song_fmt, song), BIcon.WAVE),
            MenuEntry(str(R.string.snd_output_fmt, app.out.device ?: str(R.string.pc_default_output)), glyph = Glyph.DEVICE_PC)),
            heading = str(R.string.pc_this), anchor = host.anchor("quality"))
    }

    /**
     * Where the sound goes: for a Spotify song this PC or another of the account's devices (which then plays it itself), for
     * the user's own files and YouTube Music one of this PC's outputs. Spotify's player here always plays where Windows does.
     */
    fun output() {
        val anchor = host.anchor("device")
        val s = app.store.value
        if (s.track?.id?.source == Source.SPOTIFY && app.auth.loggedIn) {
            fun rows(all: List<Device>?, limited: Boolean): List<MenuEntry> {
                val out = app.store.value.output
                // (another Siren's own player is listed only while it is the one playing, as on the phone; Spotify's app on this PC is this PC)
                val others = all.orEmpty().filter { !app.device.owns(it.id) && !Pc.isHere(it.name, it.type) && (!DeviceNames.isRegistered(it.name) || out.remote && it.id == out.id) }
                return listOf(MenuEntry(str(R.string.pc_this), glyph = Glyph.DEVICE_PC, checked = !out.elsewhere, checkable = true) { app.toThisPc() }) +
                    others.map { d ->
                        MenuEntry(d.name, glyph = app.glyphOf(d.type), checked = out.remote && d.id == out.id, checkable = true, dim = d.restricted) { app.connect.transfer(d) }
                    } +
                    (if (others.isEmpty()) listOf(MenuEntry(str(if (limited) R.string.output_limit else R.string.output_no_devices))) else emptyList()) +
                    MenuEntry(str(R.string.open_spotify_app), BIcon.LINK) { ItemMenu.openInSpotify(app, "spotify:") }
            }
            app.connect.devices({ l -> app.main.post { host.pop(rows(l, false), anchor = anchor) } }, { e -> app.main.post { host.pop(rows(null, e.code == 429), anchor = anchor) } })
            return
        }
        app.io.execute {
            val places = soundPlaces()
            app.main.post {
                val at = app.place?.takeIf { p -> places.any { it.id == p } }
                host.pop(listOf(MenuEntry(str(R.string.pc_default_output), glyph = Glyph.DEVICE_PC, checked = at == null, checkable = true) { app.goTo(null) }) +
                    places.map { p -> MenuEntry(p.name, glyph = Glyph.DEVICE_PC, checked = at == p.id, checkable = true) { app.goTo(p.id) } } +
                    MenuEntry(str(R.string.pc_output_note)), heading = str(R.string.pc_this), anchor = anchor)
            }
        }
    }

    /** ＋: the song is liked at once, and the sheet of playlists it can go to comes up (the phone's). */
    fun plus() {
        val t = app.store.value.track ?: return
        val e = AppLike.entryOf(app, t) ?: return
        if (!t.appLiked) app.playlists.toggleLiked(e)
        val menu = app.browse.menu
        menu.unlike = { AppLike.unlike(app, t, e) }
        menu.sharing = SharePick(listOf(e.toItem()), t.title, t.artUrl)
    }

    /** ⋮: the song's actions, out of the button; in a narrow window as a sheet with the song on top. */
    fun more() {
        val s = app.store.value
        val t = s.track ?: return
        val menu = app.browse.menu
        val e = ArrayList<MenuEntry>()
        if (t.id.source == Source.SPOTIFY) {
            val item = BrowseItem("track", t.id.local, "spotify:track:" + t.id.local, t.title, t.artist, t.artUrl, t.artUrl, durationMs = t.durationMs, albumName = t.album, artistName = t.artist)
            e += MenuEntry(str(R.string.open_in_spotify), BIcon.LINK) { ItemMenu.openInSpotify(app, item.uri) }
            e += MenuEntry(str(R.string.radio_song), BIcon.INFINITY) {
                leave()
                menu.radio(item) { p -> if (p != null) app.main.post { app.play.playContext(p.uri, null, emptyList(), 0) } }
            }
            // (a Spotify playlist takes Spotify's songs only: a queue with others in it goes whole into a shared one, below)
            if (s.upNext.all { it.id.source == Source.SPOTIFY }) e += MenuEntry(str(R.string.queue_save), BIcon.PLAYLIST_GO) {
                val now = app.store.value
                val uris = (listOfNotNull(now.track) + now.upNext).filter { it.id.source == Source.SPOTIFY }.map { "spotify:track:" + it.id.local }.distinct()
                menu.savingQueue = now.context.name.ifEmpty { str(R.string.queue_save_name, DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date())) } to uris
            }
        }
        if (t.id.source == Source.YTM) {
            e += MenuEntry(str(R.string.radio_song), BIcon.INFINITY) {
                leave()
                app.play.playYtmRadio(LocalSong.ofYtm(t.id.local, t.title, t.artist, t.album, t.durationMs, t.artUrl.orEmpty(), t.albumId, t.artistId), str(R.string.ytm_radio_name, t.title))
            }
            e += MenuEntry(str(R.string.ytm_dislike), BIcon.CLOSE) {
                if (Ytm.catalog.signedIn) app.io.execute { runCatching { Ytm.catalog.dislike(t.id.local) } }
                menu.say(R.string.ytm_disliked_skip)
                app.play.next()
            }
        }
        // (a YouTube Music song by its own page, a file by the same song's where that is known)
        SongInfoLoad.itemOf(app, t)?.let { ItemMenu.shareable(app.browse.elsewhere, it) }?.let { shared ->
            e += MenuEntry(str(R.string.share), BIcon.LINK) { if (!ItemMenu.share(app, shared)) menu.say(R.string.action_failed) }
        }
        AppLike.entryOf(app, t)?.toItem()?.let { x ->
            if (app.browse.elsewhere?.sources(x).orEmpty().isNotEmpty()) e += MenuEntry(str(R.string.play_elsewhere), BIcon.REPEAT) { menu.elsewhere = x }
        }
        if (app.play.standingIn) e += MenuEntry(str(R.string.not_this), BIcon.CLOSE) { menu.say(R.string.not_this_done); app.play.notThis() }
        e += MenuEntry(str(R.string.up_next), BIcon.LIST) { openQueue() }
        e += MenuEntry(str(R.string.my_motion), BIcon.ALBUM) { app.myMotionAsk = MyMotionAsk(t, t.artist, t.album, t.artUrl) }
        val whole = app.queueEntries()
        if (whole.isNotEmpty()) e += MenuEntry(str(R.string.queue_save_shared), BIcon.QUEUE) {
            menu.sharing = SharePick(whole.map { it.toItem() }, app.store.value.context.name, whole.first().art.ifEmpty { null })
        }
        val left = app.sleep.status(app)
        e += MenuEntry(if (left == null) str(R.string.sleep_timer) else str(R.string.sleep_timer) + " · " + left, BIcon.CLOCK, checked = app.sleep.active()) { sleepMenu(host.anchor("more")) }
        // (a narrow window is a phone's)
        if (wide()) host.pop(e, anchor = host.anchor("more")) else host.sheet(t.title, t.artist, t.artUrl, e)
    }

    fun sleepMenu(anchor: Rect = host.anchor()) {
        val e = ArrayList<MenuEntry>()
        if (app.sleep.active()) e += MenuEntry(str(R.string.sleep_off), BIcon.CLOSE) { app.sleep.cancel(app) }
        for (n in SleepTimer.MINUTES) e += MenuEntry(str(R.string.sleep_min, n), BIcon.CLOCK) { app.sleep.start(app, n) }
        e += MenuEntry(str(R.string.sleep_end_track), BIcon.NOTE, checked = app.sleep.endOfSong) { app.sleep.stopAtEndOfSong(app) }
        host.pop(e, heading = str(R.string.sleep_timer), anchor = anchor)
    }
}

/** What the pages ask of the shell. */
internal class PcActions(private val app: PcApp, private val sleep: () -> Unit, private val open: () -> Unit) : BrowseActions {
    override fun sleepTimer() = sleep()
    override fun sleepStatus(): String? = app.sleep.status(app)
    /** Another song was picked: one still being opened no longer plays over it (YtmTaps). */
    private fun picked() { app.browse.opening = null; app.startsHere() }
    override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) { picked(); app.play.playContext(contextUri, offsetUri, fallbackUris, fallbackIndex) }
    override fun playUris(uris: List<String>, index: Int) { picked(); app.play.playUris(uris, index) }
    override fun playShared(id: String, index: Int, shuffle: Boolean) {
        picked()
        app.playlists.get(id)?.let { app.play.mixed.play(it, index, shuffle) }
    }
    override fun playLocal(ids: List<String>, index: Int, sourceKey: String?, sourceTitle: String?, shuffle: Boolean) {
        picked()
        val list = ids.mapNotNull(app.folders::song)
        app.play.playLocal(list, list.indexOfFirst { it.trackId.value == ids.getOrNull(index) }.coerceAtLeast(0), sourceKey, sourceTitle, shuffle)
    }
    override fun playYtm(songs: List<YtmItem>, index: Int, placeUri: String?, placeTitle: String?) {
        val list = songs.filter { it.playable }
        if (list.isEmpty()) return
        val at = list.indexOfFirst { it.id == songs.getOrNull(index)?.id }.coerceAtLeast(0)
        app.play.playLocal(list.map { LocalSong.ofYtm(it) }, at, placeUri, if (placeUri != null) placeTitle else "YouTube Music")
    }
    override fun playSongs(songs: List<Entry>, index: Int, uri: String, title: String, shuffle: Boolean) {
        picked()
        app.play.mixed.play(songs, PlayContext(ContextKind.PLAYLIST, title, uri = uri), index, shuffle)
    }
    override fun enqueue(e: Entry, next: Boolean) = app.play.enqueue(e, next)
    override fun ytmRadio(song: YtmItem, name: String) = app.play.playYtmRadio(LocalSong.ofYtm(song), name)
    override fun signIn(source: Source) { if (source == Source.YTM) app.ytmSignIn() }
    override fun openPlayer() = open()
    override fun login() { if (!app.signIn()) app.browse.open(Route.Settings("guide")) }
    override fun updateKnown() = app.update.known
    override fun checkUpdate() { app.browse.open(Route.Settings("about")); app.update.look() }
    override fun loggedOut() { app.device.signOut()
        app.store.update { if (it.track?.id?.source == Source.SPOTIFY) PlayerState() else it }
    }
    override fun lyricsChanged(clearCache: Boolean) = app.lyrics.reset(app.store.value, clearCache)
}

private const val OPEN_FLING_DP = 400f
private const val OPEN_DRAG_DP = 280f
