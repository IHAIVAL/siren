package com.oneuibook.siren.next

import android.app.Activity
import android.content.Intent
import android.media.AudioManager
import androidx.compose.runtime.snapshotFlow
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.ItemMenu
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.output.OutputPick
import com.oneuibook.siren.next.output.Outputs
import com.oneuibook.siren.next.settings.SystemEq
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.MenuEntry
import com.oneuibook.siren.next.ui.MenuHost
import com.oneuibook.siren.next.ui.SongInfoLoad
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.takeWhile

/**
 * The player's menus, each the 0.20.0 one (docs/NEXT_FIX_PLAN.md 17–20), shown through the one [MenuHost]:
 * the quality line's sound popover, the output popover, ＋, ⋮ and the sleep timer's choices.
 * [leave] gets the player out of the way of a page that opens (old close()).
 */
class PlayerMenus(
    private val app: SirenApp,
    private val activity: Activity,
    private val host: MenuHost,
    private val openQueue: () -> Unit,
    private val leave: () -> Unit,
) {
    private fun str(id: Int, vararg a: Any) = activity.getString(id, *a)
    private val outputs = OutputPick(app)
    private val scope = MainScope()
    /** The list of devices that is open, kept as things are. */
    private var following: Job? = null

    /** Tap on the quality line (old audioInfoSheet): the song's quality, the output, mixer and volume, then the switches. */
    fun sound() {
        val s = app.store.value
        val now = app.routes.now.value.current
        val e = ArrayList<MenuEntry>()
        val q = Quality.of(s)
        // (another device plays: its name at the head, and none of this phone's own output, mixer and volume)
        val remote = s.output.remote
        // (user 12-12 "재생소스 확인법": the song's source first; "web player quality" only for Spotify's, whose figures are its web player's)
        val src = Quality.source(s)
        val from = when (src) {
            com.oneuibook.siren.next.state.Source.SPOTIFY -> str(R.string.nav_source_spotify)
            com.oneuibook.siren.next.state.Source.YTM -> if (com.oneuibook.siren.next.ytm.YtmFallback.isStandIn(s.track?.id?.local.orEmpty()))
                str(R.string.playing_from_fallback) else str(R.string.nav_source_ytm)
            com.oneuibook.siren.next.state.Source.LOCAL -> str(R.string.nav_source_local)
            null -> null
        }
        val figures = q?.steps()?.first()?.let { if (q == Quality.SPOTIFY_WEB && src == com.oneuibook.siren.next.state.Source.SPOTIFY) it + " · " + str(R.string.snd_song_web) else it }
        val songLine = listOfNotNull(from, figures).joinToString(" · ")
        e += MenuEntry(if (songLine.isNotEmpty() && !(q == null && s.output.kind == OutputDevice.Kind.CONNECT)) str(R.string.snd_song_fmt, songLine) else str(R.string.snd_song_unknown), BIcon.WAVE)
        val kind = when (now?.kind) {
            OutputDevice.Kind.BLUETOOTH -> str(R.string.snd_kind_bt)
            OutputDevice.Kind.USB -> str(R.string.snd_kind_usb)
            OutputDevice.Kind.WIRED -> str(R.string.snd_kind_wired)
            else -> str(R.string.snd_kind_speaker)
        }
        if (!remote) e += MenuEntry(str(R.string.snd_output_fmt, kind), glyph = now?.let { Outputs.routeGlyph(it) } ?: Glyph.DEVICE_PHONE)
        val am = activity.getSystemService(AudioManager::class.java)
        if (am != null && !remote) {
            runCatching {
                val sr = am.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toInt()
                val fb = am.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toInt()
                if (sr != null && fb != null) e += MenuEntry(str(R.string.snd_mixer_fmt, Quality.khzText(sr / 1000f), fb), BIcon.SLIDERS)
            }
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            if (max > 0) e += MenuEntry(str(R.string.snd_volume_fmt, Math.round(100f * am.getStreamVolume(AudioManager.STREAM_MUSIC) / max)), BIcon.WAVE)
        }
        // (songs keep coming in less than lossless: the way to pick it, docs/SOLOIST_SCREENS.md 4)
        if (!remote && app.lossless.hint.due) e += MenuEntry(str(R.string.sol_how_open), BIcon.INFO) { app.lossless.setup = true }
        // (Spotify's web player is never hi-res: old tier "none")
        if (!remote) e += MenuEntry(str(R.string.hires_none), BIcon.WAVE)
        if (SystemEq.available(activity)) e += MenuEntry(str(R.string.eq_title), BIcon.SLIDERS) { SystemEq.open(activity) }
        e += MenuEntry(str(R.string.snd_switch_output), glyph = now?.let { Outputs.routeGlyph(it) } ?: Glyph.DEVICE_PHONE) { output() }
        e += MenuEntry(str(R.string.snd_system), BIcon.SETTINGS) {
            runCatching { activity.startActivity(Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)) }
        }
        e += MenuEntry(str(R.string.sound_more), BIcon.SETTINGS) { leave(); app.browse.open(Route.Settings("sound")) }
        host.pop(e, heading = if (remote) str(R.string.quality_remote, Outputs.nameOf(s.output, app.link.peers.value, app.link.friends.value)) else now?.name?.takeIf { it.isNotEmpty() } ?: str(R.string.this_device),
            anchor = host.anchor("quality"))
    }

    /**
     * The output label (old deviceMenuAt, with the unified list of §4): the phone's outputs and the Spotify Connect
     * devices asked once, the one playing checked, "Spotify 앱 열기" last; it grows from the label that was tapped.
     */
    fun output() {
        val a = host.anchor("device")
        app.routes.read()
        val spotify = outputs.spotify
        val build = { connect: List<com.oneuibook.siren.next.spotify.Device>?, limited: Boolean ->
            val rows = outputs.rows(connect, limited)
            val e = ArrayList<MenuEntry>()
            for (r in rows) when (r) {
                is Outputs.Row.Local, is Outputs.Row.Siren, is Outputs.Row.Connect ->
                    e += MenuEntry(outputs.name(activity, r), glyph = outputs.glyph(activity, r), checked = r.current, checkable = true,
                        dim = r is Outputs.Row.Connect && r.device.restricted) { pick(r) }
                is Outputs.Row.ConnectNote -> e += MenuEntry(str(if (r.limited) R.string.output_limit else R.string.output_no_devices), kind = MenuEntry.Kind.NOTE)
                Outputs.Row.FindBluetooth -> e += MenuEntry(str(R.string.output_find_bt), glyph = Glyph.BLUETOOTH) { pick(r) }
            }
            app.link.kept.takeIf { it.isNotEmpty() }?.let { e += MenuEntry(str(R.string.link_own_again, it), BIcon.BACK) { app.link.ownAgain() } }
            if (spotify) e += MenuEntry(str(R.string.open_spotify_app), BIcon.LINK) { ItemMenu.openInSpotify(activity, "spotify:") }
            e
        }
        val show = { connect: List<com.oneuibook.siren.next.spotify.Device>?, limited: Boolean ->
            host.pop(build(connect, limited), anchor = a)
            // (N4: still open 5 s later: the list once more, rows replaced in place, so a device just switched on shows)
            val k = host.key
            var heard = connect; var short = limited
            if (spotify) app.main.postDelayed({
                if (host.key == k && host.shown != null && !host.closing)
                    app.spotify.devices({ l -> app.main.post { if (host.key == k && host.shown != null) { heard = l; short = false; host.update(build(l, false)) } } }, {})
            }, Outputs.REFETCH_MS)
            // (what plays moves by itself to the Siren that began last, 01-02: the check goes with it, and Sirens come and go, while it is open)
            following?.cancel()
            following = combine(app.store.state.map { it.output }.distinctUntilChanged(), app.link.peers, app.link.friends,
                snapshotFlow { host.key == k && host.shown != null && !host.closing }) { _, _, _, open -> open }
                .takeWhile { it }.onEach {
                    val now = build(heard, short)
                    // (nothing is laid out again where the list says the same)
                    fun said(l: List<MenuEntry>?) = l?.map { Triple(it.title, it.checked, it.dim) }
                    if (said(now) != said((host.shown as? MenuHost.Pop)?.entries)) host.update(now)
                }.launchIn(scope)
        }
        if (spotify) outputs.devices { l, limited -> show(l, limited) }
        else show(null, false)
    }

    private fun pick(row: Outputs.Row) = outputs.pick(row, activity)

    private fun entryOf(t: com.oneuibook.siren.next.state.Track) = com.oneuibook.siren.next.playlist.AppLike.entryOf(app, t)

    /**
     * ＋ (old plusTap, PORT_PLAN 3.1; user card 12-12 "＋를 예전처럼 되돌리기", as in 2.5.0): the song is liked in the app at
     * once, any source, no Spotify call (＋ turns into the accent ✓; [com.oneuibook.siren.next.spotify.SpotifySync] sends it
     * later, in batches), then the shared playlists rise as a sheet whose first row takes the like back.
     */
    fun plus() {
        val t = app.store.value.track ?: return
        val e = entryOf(t) ?: return
        val pl = app.playlists
        if (!t.appLiked) pl.toggleLiked(e)
        val menu = app.browse.menu
        menu.unlike = { unlike(t, e) }
        menu.sharing = com.oneuibook.siren.next.browse.SharePick(listOf(e.toItem()), t.title, t.artUrl)
    }

    /**
     * The sheet's first row: the ✓ goes at once, in the player and in every list (R2: one value). A song only Spotify had
     * liked is taken into the app's likes first, so its take-back goes to Spotify with the others.
     */
    private fun unlike(t: com.oneuibook.siren.next.state.Track, e: com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry) = com.oneuibook.siren.next.playlist.AppLike.unlike(app, t, e)

    /** ⋮ (old moreMenu): the song's actions as a sheet with the song on top. */
    fun more(item: BrowseItem?) {
        val t = app.store.value.track ?: return
        val menu = app.browse.menu
        val e = ArrayList<MenuEntry>()
        val uri = item?.uri
        if (uri != null) e += MenuEntry(str(R.string.open_in_spotify), BIcon.LINK) { ItemMenu.openInSpotify(activity, uri) }
        if (item != null && uri.orEmpty().startsWith("spotify:track:")) e += MenuEntry(str(R.string.radio_song), BIcon.INFINITY) {
            leave()
            menu.radio(item) { p -> if (p != null) app.main.post { app.play.playContext(p.uri, null, emptyList(), 0) } }
        }
        // (a YouTube Music song: its radio from YouTube Music, user 12-12; the song plays on and its radio follows)
        if (t.id.source == Source.YTM) e += MenuEntry(str(R.string.radio_song), BIcon.INFINITY) {
            leave()
            app.play.playYtmRadio(com.oneuibook.siren.next.local.LocalSong.ofYtm(t.id.local, t.title, t.artist, t.album, t.durationMs, t.artUrl.orEmpty()),
                str(R.string.ytm_radio_name, t.title))
        }
        // (UNIFIED_MODE_PLAN §4.2: the same song from another source; a song playing in another's place that is the wrong one)
        entryOf(t)?.toItem()?.let { x ->
            if (app.browse.elsewhere?.sources(x).orEmpty().isNotEmpty()) e += MenuEntry(str(R.string.play_elsewhere), BIcon.REPEAT) { menu.elsewhere = x }
        }
        if (app.play.standingIn) e += MenuEntry(str(R.string.not_this), BIcon.CLOSE) { menu.say(R.string.not_this_done); app.play.notThis() }
        // (12-12 item 3, upstream Prism B1A1: "싫어요" on a YouTube Music song is YouTube Music's own dislike when signed in,
        // and the song is skipped either way)
        if (t.id.source == Source.YTM && com.oneuibook.siren.next.ytm.YtmStream.isVideoId(t.id.local)) e += MenuEntry(str(R.string.ytm_dislike), BIcon.CLOSE) {
            val vid = t.id.local
            val catalog = com.oneuibook.siren.next.ytm.Ytm.catalog
            if (catalog.signedIn) app.io.execute { runCatching { catalog.dislike(vid) } }
            menu.say(R.string.ytm_disliked_skip)
            app.play.next()
        }
        // (3.16.0, UNIFIED_GAPS_PLAN 1 item 4: a YouTube Music song by its own page; a file as itself, docs/SHARE_SOUND_PLAN.md 2)
        SongInfoLoad.itemOf(app, t)?.let { ItemMenu.sharing(activity, app.browse.elsewhere, it) }?.let { go ->
            e += MenuEntry(str(R.string.share), BIcon.LINK) { if (!go()) menu.say(R.string.action_failed) }
        }
        e += MenuEntry(str(R.string.up_next), BIcon.LIST) { openQueue() }
        // (Canvas, T3: on every screen, only for a song with a clip; the two-column player has no tap for it)
        // (2.9.5: a Canvas clip under the Canvas setting, a moving cover under its own switch)
        // (3.3.0 E4: none over a photo of the user's)
        val photo = t.id in app.myMotion.hides.value
        val canvasHere = !photo && app.canvas.ready.value[t.id] != null && com.oneuibook.siren.next.settings.CanvasLook.clipsOn()
        // (3.7.2, user card 12-22 "⋮ 한 줄은 Canvas만": the ⋮ "Canvas 잠시 끄기" stills the Canvas clips only, not the moving covers)
        val motionHere = !photo && app.motion.ready.value[t.id] != null && com.oneuibook.siren.next.settings.Looks.appleMotion
        // (3.2.0 C2: the user's own moving cover too)
        val myHere = app.myMotion.ready.value[t.id] != null
        if (canvasHere || motionHere || myHere) {
            val covered = t.id in app.canvas.covers.value
            e += MenuEntry(str(if (covered) R.string.canvas_show_clip else R.string.canvas_show_cover), if (covered) BIcon.VIDEO else BIcon.ALBUM) {
                app.canvas.showCover(t.id, !covered)
            }
        }
        // (3.2.0 C3, docs/CUSTOM_MOTION_PLAN.md 3: the user's own moving cover for this song or its album, every song)
        e += MenuEntry(str(R.string.my_motion), BIcon.ALBUM) {
            app.myMotionAsk = com.oneuibook.siren.next.browse.MyMotionAsk(t, t.artist, t.album, t.artUrl)
        }
        // (user 12-08 "플레이어에서 캔버스 끄기 삼점매뉴 안에(일시적)": every song, this run of the app only; back on from here)
        canvasForNow()?.let { e += it }
        // (a Spotify playlist takes Spotify's songs only: a queue with others in it goes whole into a shared one, below)
        if (app.store.value.let { s -> (s.upNext + t).all { it.id.source == Source.SPOTIFY } }) e += MenuEntry(str(R.string.queue_save), BIcon.PLAYLIST_GO) {
            val s = app.store.value
            val uris = (listOfNotNull(s.track) + s.upNext).filter { it.id.source == Source.SPOTIFY }.map { "spotify:track:" + it.id.local }.distinct()
            val name = s.context.name.ifEmpty {
                str(R.string.queue_save_name, java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date()))
            }
            menu.savingQueue = name to uris
        }
        // (UNIFIED_MODE_PLAN §4.3: the queue with every source's songs, into a shared playlist, a new one or one there is)
        val whole = app.queueEntries()
        if (whole.isNotEmpty()) e += MenuEntry(str(R.string.queue_save_shared), BIcon.QUEUE) {
            menu.sharing = com.oneuibook.siren.next.browse.SharePick(whole.map { it.toItem() }, app.store.value.context.name, whole.first().art.ifEmpty { null })
        }
        val st = app.sleep.status(activity)
        e += MenuEntry(if (st == null) str(R.string.sleep_timer) else str(R.string.sleep_timer) + " · " + st, BIcon.CLOCK, checked = app.sleep.active()) {
            sleepMenu(host.anchor("more"))
        }
        if (SystemEq.available(activity)) e += MenuEntry(str(R.string.eq_title), BIcon.WAVE) { leave(); SystemEq.open(activity) }
        // (2.5.0 round S1: the bars hidden and the screen kept on while the player is open; off when it is left)
        val standby = com.oneuibook.siren.next.ui.Standby
        e += MenuEntry(str(R.string.standby_mode), BIcon.EXPAND, checked = standby.on, checkable = true) { standby.on = !standby.on }
        host.sheet(t.title, t.artist, t.artUrl, e)
    }

    /**
     * The ⋮ row that turns Canvas off for now, or back on ([com.oneuibook.siren.next.settings.CanvasLook.offForNow]);
     * none while Canvas is off in Settings. The Canvas clips only: moving covers are switched in Settings (3.7.2).
     */
    private fun canvasForNow(): MenuEntry? {
        val look = com.oneuibook.siren.next.settings.CanvasLook
        val title = look.menuTitle() ?: return null
        return MenuEntry(str(title), if (look.offForNow) BIcon.VIDEO else BIcon.CLOSE) { look.toggleForNow() }
    }

    /** The sleep timer's choices (old GlassMenu.sleepEntries): off while it runs, the minutes, the end of this song. */
    fun sleepMenu(anchor: androidx.compose.ui.geometry.Rect = host.anchor()) {
        val e = ArrayList<MenuEntry>()
        if (app.sleep.active()) e += MenuEntry(str(R.string.sleep_off), BIcon.CLOSE) { app.sleep.cancel(activity) }
        for (m in com.oneuibook.siren.next.playback.SleepTimer.MINUTES) e += MenuEntry(str(R.string.sleep_min, m), BIcon.CLOCK) { app.sleep.start(activity, m) }
        e += MenuEntry(str(R.string.sleep_end_track), BIcon.NOTE, checked = app.sleep.endOfSong) { app.sleep.stopAtEndOfSong(activity) }
        host.pop(e, heading = str(R.string.sleep_timer), anchor = anchor)
    }
}
