package com.oneuibook.siren.next.desktop.shell

import androidx.compose.ui.geometry.Rect
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.ItemMenu
import com.oneuibook.siren.next.browse.MyMotionAsk
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.SharePick
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.desktop.Pc
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.clipOf
import com.oneuibook.siren.next.desktop.design.menuHead
import com.oneuibook.siren.next.desktop.design.menuNote
import com.oneuibook.siren.next.desktop.ffi.soundPlaces
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.local.ofYtm
import com.oneuibook.siren.next.output.Outputs
import com.oneuibook.siren.next.playback.SleepTimer
import com.oneuibook.siren.next.playlist.AppLike
import com.oneuibook.siren.next.settings.CanvasLook
import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.MenuEntry
import com.oneuibook.siren.next.ui.MenuHost
import com.oneuibook.siren.next.ui.SongInfoLoad
import com.oneuibook.siren.next.ytm.Ytm
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/** The playing song's menus. */
internal class PlayerMenus(private val app: PcApp, private val host: MenuHost, private val shell: ShellState) {
    private fun leave() = shell.leave()
    private fun str(id: Int, vararg a: Any) = app.getString(id, *a)

    /** Which of the playing song's artists to go to, beside the press. */
    fun artists(rows: List<MenuEntry>) = host.pop(rows)

    /** The quality line: where the song comes from and what it is, and where the sound goes. */
    fun sound() {
        val s = app.store.value
        val spotify = Quality.source(s) == Source.SPOTIFY
        val from = Quality.source(s)?.let { str(if (spotify) R.string.nav_source_spotify else if (it == Source.YTM) R.string.nav_source_ytm else R.string.nav_source_local) }
        val quality = Quality.of(s)
        val figures = quality?.steps()?.first()
            ?: if (Quality.spotifyApp(s)) str(R.string.quality_by_app) else null
        val song = listOfNotNull(from, figures).joinToString(" · ")
        // (another device plays: what comes out of it is its own)
        if (s.output.elsewhere) {
            host.pop(listOf(MenuEntry(if (from == null) str(R.string.snd_song_unknown) else str(R.string.snd_song_fmt, from), BIcon.WAVE),
                MenuEntry(str(R.string.snd_switch_output), glyph = app.glyphOf(s.output)) { output() }), heading = str(R.string.quality_remote, Outputs.nameOf(s.output, app.link.peers.value, app.link.friends.value)), anchor = host.anchor("quality"))
            return
        }
        // (the way to lossless, where songs come in less though it is on)
        val how = if (spotify && app.hint.due) MenuEntry(str(R.string.sol_how_open), BIcon.INFO) { leave(); shell.setup = true } else null
        host.pop(listOfNotNull(MenuEntry(if (song.isEmpty()) str(R.string.snd_song_unknown) else str(R.string.snd_song_fmt, song), BIcon.WAVE),
            MenuEntry(str(R.string.snd_output_fmt, app.out.device ?: str(R.string.pc_default_output)), glyph = Glyph.DEVICE_PC), how),
            heading = str(R.string.pc_this), anchor = host.anchor("quality"))
    }

    /**
     * Where the music plays, one short list: this PC, the user's other Sirens (Siren 링크), then the Spotify account's other devices,
     * which play it themselves. Who is in it and in which order is the phone's rule ([Outputs.rows]). Under it this PC's own outputs, only
     * where there is one to choose: they hold for the user's own files and YouTube Music (Spotify always plays where Windows does).
     */
    fun output() {
        val s = app.store.value
        val spotify = s.track?.id?.source == Source.SPOTIFY
        val connect = app.auth.loggedIn && (spotify || s.track == null)
        var devices: List<Device>? = null
        var asking = connect
        var limited = false
        var places: List<com.oneuibook.siren.next.desktop.ffi.SoundPlace> = emptyList()
        fun rows(): List<MenuEntry> {
            val link = app.link
            val out = app.store.value.output
            val e = ArrayList<MenuEntry>()
            e += menuHead(str(R.string.pc_devices))
            e += MenuEntry(str(R.string.pc_this), glyph = Glyph.DEVICE_PC, checked = !out.elsewhere, checkable = true) { app.toThisPc() }
            link.kept.takeIf { it.isNotEmpty() }?.let { e += MenuEntry(str(R.string.link_own_again, it), BIcon.BACK) { link.ownAgain() } }
            val paired = link.on && link.paired()
            // (Spotify's app on this PC is this PC)
            val there = devices.orEmpty().filter { !app.device.owns(it.id) && !Pc.isHere(it.name, it.type) }
            val others = Outputs.rows(out, emptyList(), null, there, null, spotify = connect, sirens = if (paired) link.peers.value else emptyList(), sirenLost = link.remote.lost,
                friends = link.friends.value)
            for (r in others) when (r) {
                is Outputs.Row.Siren -> e += siren(r)
                is Outputs.Row.Connect -> e += MenuEntry(r.name, glyph = r.glyph, checked = r.current, checkable = true, dim = r.device.restricted) { app.connect.transfer(r.device) }
                else -> {}
            }
            // (one line at the most of what is missing)
            val alone = e.size == 2
            when {
                asking -> e += menuNote(str(R.string.pc_devices_looking))
                limited -> e += menuNote(str(R.string.output_limit))
                paired && link.peers.value.isEmpty() -> e += menuNote(str(R.string.link_searching))
                connect && alone -> e += menuNote(str(R.string.output_no_devices))
            }
            if (!paired) e += MenuEntry(str(R.string.pc_link_connect), BIcon.PLUS) { leave(); app.browse.open(Route.Settings("link")) }
            if (!spotify && !out.elsewhere && places.size > 1) {
                e += menuHead(str(R.string.pc_outputs))
                val at = app.place?.takeIf { p -> places.any { it.id == p } }
                e += MenuEntry(str(R.string.pc_default_output), glyph = Glyph.SPEAKER, checked = at == null, checkable = true) { app.goTo(null) }
                for (p in places) e += MenuEntry(p.name, glyph = Glyph.SPEAKER, checked = at == p.id, checkable = true) { app.goTo(p.id) }
            }
            return e
        }
        host.pop(rows(), anchor = host.anchor("device"), minWDp = 288f)
        val mine = host.key
        fun again() = app.main.post { if (host.key == mine) host.update(rows()) }.let {}
        finding?.cancel()
        finding = combine(app.link.running, app.link.peers, app.link.friends) { _, _, _ -> }.onEach { again() }.launchIn(scope)
        app.link.wake()
        if (!spotify) app.io.execute { places = runCatching { soundPlaces() }.getOrDefault(emptyList()); again() }
        if (connect) app.connect.devices({ l -> devices = l; asking = false; again() }, { e -> limited = e.code == 429; asking = false; again() })
    }

    private val scope = MainScope()
    /** The list that is open hears of Sirens that come and go. */
    private var finding: Job? = null

    /**
     * Another Siren of the user's, with what it plays in small under its name. What a pick does is the phone's rule ([Outputs.pick]).
     * Its song is said only while it plays there: a phone that shows what this window shows, because Spotify tells it, says the same song.
     */
    private fun siren(r: Outputs.Row.Siren): MenuEntry {
        val p = r.peer
        // (by its title alone: each player of Spotify's joins the artists its own way)
        val here = app.store.value.track?.title?.trim()
        val song = p.title.takeIf { p.playing && it.isNotEmpty() && !it.trim().equals(here, true) }
        return MenuEntry(p.name, glyph = Outputs.sirenGlyph(p.form), checked = r.current, checkable = true, under = song?.let { str(R.string.pc_link_plays, it) }) {
            val s = app.store.value
            for (step in Outputs.pick(r, s.output, null, somethingHere = s.track != null, playing = s.playback.playing)) when (step) {
                is Outputs.Step.Hand -> app.link.hand(step.peer)
                is Outputs.Step.Attach -> app.link.attach(step.peer)
                else -> {}
            }
        }
    }

    /** ⋯: the song's actions. */
    fun more() {
        val s = app.store.value
        val t = s.track ?: return
        val menu = app.browse.menu
        val e = ArrayList<MenuEntry>()
        // (the phone's ＋ likes the song too: here ♡ is a button of its own)
        AppLike.entryOf(app, t)?.let { x -> e += MenuEntry(str(R.string.a11y_add), BIcon.PLUS) { menu.sharing = SharePick(listOf(x.toItem()), t.title, t.artUrl) } }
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
        // (a YouTube Music song by its own page, a file as itself)
        SongInfoLoad.itemOf(app, t)?.let { ItemMenu.sharing(app, app.browse.elsewhere, it) }?.let { go ->
            e += MenuEntry(str(R.string.share), BIcon.LINK) { if (!go()) menu.say(R.string.action_failed) }
        }
        AppLike.entryOf(app, t)?.toItem()?.let { x ->
            if (app.browse.elsewhere?.sources(x).orEmpty().isNotEmpty()) e += MenuEntry(str(R.string.play_elsewhere), BIcon.REPEAT) { menu.elsewhere = x }
        }
        if (app.play.standingIn) e += MenuEntry(str(R.string.not_this), BIcon.CLOSE) { menu.say(R.string.not_this_done); app.play.notThis() }
        e += MenuEntry(str(R.string.up_next), BIcon.LIST) { shell.open(PanelTab.QUEUE); shell.leave() }
        // (as on the phone: this song's cover in its clip's stead, until the app is closed)
        val covered = t.id in app.canvas.covers.value
        if (covered || app.clipOf(t.id) != null) e += MenuEntry(str(if (covered) R.string.canvas_show_clip else R.string.canvas_show_cover), if (covered) BIcon.VIDEO else BIcon.ALBUM) { app.canvas.showCover(t.id, !covered) }
        // (Canvas for every song, until the app is closed or it is turned on again; no row while the settings have it off)
        CanvasLook.menuTitle()?.let { e += MenuEntry(str(it), if (CanvasLook.offForNow) BIcon.VIDEO else BIcon.CLOSE) { CanvasLook.toggleForNow() } }
        e += MenuEntry(str(R.string.my_motion), BIcon.ALBUM) { app.myMotionAsk = MyMotionAsk(t, t.artist, t.album, t.artUrl) }
        val whole = app.queueEntries()
        if (whole.isNotEmpty()) e += MenuEntry(str(R.string.queue_save_shared), BIcon.QUEUE) {
            menu.sharing = SharePick(whole.map { it.toItem() }, app.store.value.context.name, whole.first().art.ifEmpty { null })
        }
        val left = app.sleep.status(app)
        e += MenuEntry(if (left == null) str(R.string.sleep_timer) else str(R.string.sleep_timer) + " · " + left, BIcon.CLOCK, checked = app.sleep.active()) { sleepMenu(host.anchor("more")) }
        // (the screen stays on while what plays covers the window)
        if (shell.whole) e += MenuEntry(str(R.string.standby_mode), BIcon.EXPAND, checked = shell.standby, checkable = true) { shell.standBy(!shell.standby) }
        e += MenuEntry(str(R.string.pc_song_info), BIcon.INFO) { leave(); shell.open(PanelTab.INFO) }
        host.pop(e, anchor = host.anchor("more"))
    }

    fun sleepMenu(anchor: Rect = host.anchor()) {
        val e = ArrayList<MenuEntry>()
        if (app.sleep.active()) e += MenuEntry(str(R.string.sleep_off), BIcon.CLOSE) { app.sleep.cancel(app) }
        for (n in SleepTimer.MINUTES) e += MenuEntry(str(R.string.sleep_min, n), BIcon.CLOCK) { app.sleep.start(app, n) }
        e += MenuEntry(str(R.string.sleep_end_track), BIcon.NOTE, checked = app.sleep.endOfSong) { app.sleep.stopAtEndOfSong(app) }
        host.pop(e, heading = str(R.string.sleep_timer), anchor = anchor)
    }

    /** The account button's: which music the pages show, and what belongs to the app itself. */
    fun account() {
        val m = app.browse
        val e = ArrayList<MenuEntry>()
        e += menuHead(str(R.string.pc_modes))
        for (mode in m.modes) e += MenuEntry(str(if (mode == BrowseMode.LOCAL) R.string.pc_music else NavTabs.label(NavTabs.SOURCE, mode)), icon(mode), checked = m.mode == mode, checkable = true) { m.pickMode(mode); if (m.tab != Tab.HOME || m.stack().isNotEmpty()) m.show(Tab.HOME, emptyList()) }
        e += menuHead("Siren")
        val left = app.sleep.status(app)
        e += MenuEntry(if (left == null) str(R.string.sleep_timer) else str(R.string.sleep_timer) + " · " + left, BIcon.CLOCK, checked = app.sleep.active()) { sleepMenu(host.anchor("account")) }
        e += MenuEntry(str(R.string.tab_settings), BIcon.SETTINGS) { leave(); m.open(Route.Settings("main")) }
        host.pop(e, heading = m.profileFor(m.mode.source ?: Source.SPOTIFY)?.name, anchor = host.anchor("account"))
    }

    private fun icon(m: BrowseMode) = when (m.source) { null -> BIcon.UNIFIED; Source.LOCAL -> BIcon.STORAGE; Source.SPOTIFY -> BIcon.SPOTIFY; Source.YTM -> BIcon.PLAY_SMALL }
}
