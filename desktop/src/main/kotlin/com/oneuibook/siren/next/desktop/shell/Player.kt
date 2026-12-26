package com.oneuibook.siren.next.desktop.shell

import android.os.SystemClock
import androidx.compose.runtime.snapshotFlow
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Desk
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.SeenPlace
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.SongChange
import com.oneuibook.siren.next.desktop.design.Times
import com.oneuibook.siren.next.desktop.screens.library.Keeps
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.playlist.AppLike
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/** What the buttons of the playing song do, wherever they stand: the play bar, the panel, the whole window. */
internal class Player(val app: PcApp, val shell: ShellState, val menus: PlayerMenus, private val scope: CoroutineScope) {
    fun toggle() = app.toggle()
    fun next() { change.pressed(1); app.play.next() }
    fun previous() { change.pressed(-1); app.play.previous() }
    /** How the covers change with the song. */
    val change = SongChange(app)
    fun seek(ms: Long) = app.play.seek(ms)
    /** Who hears where [skip] goes (a test has its own). */
    internal var told: (Long) -> Unit = ::seek

    /**
     * [by] ms on in the song, or back. The key that does it comes thirty times a second while it is held, and every one adds to the
     * way; the player is told of the place a few times a second (Spotify is asked over the network).
     */
    fun skip(by: Long) {
        val s = app.store.value
        val length = s.track?.durationMs?.takeIf { it > 0 } ?: return
        val from = if (skipping?.isActive == true) to else s.playback.positionAt(SystemClock.elapsedRealtime())
        // (never over its end: that would be the next song)
        to = (from + by).coerceIn(0, maxOf(0, maxOf(length - 1_000, minOf(from, length))))
        if (skipping?.isActive == true) return
        told(to)
        var last = to
        skipping = scope.launch { while (true) { delay(SKIP_MS); if (to == last) break; last = to; told(to) } }
    }
    private var to = 0L
    private var skipping: Job? = null

    fun shuffle() = app.play.toggleShuffle()
    /** The same by a key, where no button shows it. */
    fun shuffleSaid() {
        val on = !app.store.value.shuffle
        shuffle()
        app.say(app.getString(if (on) R.string.pc_shuffle_on else R.string.pc_shuffle_off))
    }
    fun repeat() {
        app.play.cycleRepeat()
        app.say(app.getString(when (app.store.value.repeat) { RepeatMode.ONE -> R.string.repeat_one; RepeatMode.ALL -> R.string.repeat_all; else -> R.string.repeat_off }))
    }
    fun like() = AppLike.toggle(app)

    /** Silent, and back to how loud it was. */
    fun mute() {
        val now = app.loud.level()
        if (now < 0f) return
        if (now > 0f) { before = now; app.loud.set(0f, true) } else app.loud.set(before, true)
    }
    private var before = 0.5f

    /** The page of the playing song's artist; asked for only when the player does not know which it is. */
    fun artist() {
        val t = app.store.value.track ?: return
        val name = t.artist.substringBefore(", ")
        when (t.id.source) {
            Source.YTM -> if (t.artistId.isNotEmpty()) open { app.browse.openYtm(YtmItem(YtmKind.ARTIST, t.artistId, name)) }
            Source.LOCAL -> app.library.byId()[t.id.value]?.let { f -> open { app.browse.open(Route.Detail(LocalLibrary.groupItem(f.artistKey, listOf(f), false))) } }
            Source.SPOTIFY -> app.io.execute {
                val a = if (t.artistId.isNotEmpty()) JSONObject().put("id", t.artistId).put("name", name)
                    else runCatching { app.browse.spotify.get("/tracks/${t.id.local}").optJSONArray("artists")?.optJSONObject(0) }.getOrNull() ?: return@execute
                val id = a.optString("id").ifEmpty { return@execute }
                app.main.post { open { app.browse.open(Route.Artist(BrowseItem("artist", id, "spotify:artist:$id", a.optString("name", name)))) } }
            }
            else -> {}
        }
    }

    /** The page of its album, where the song says which. */
    fun album() {
        val t = app.store.value.track ?: return
        when (t.id.source) {
            Source.LOCAL -> app.library.byId()[t.id.value]?.let { f -> open { app.browse.open(Route.Detail(LocalLibrary.groupItem(f.albumKey, listOf(f), true))) } }
            Source.YTM -> if (t.albumId.isNotEmpty()) open { app.browse.openItem(Ytm.item(YtmItem(YtmKind.ALBUM, t.albumId, t.album)).copy(image = t.artUrl), null) }
            Source.SPOTIFY -> if (t.albumId.isNotEmpty()) open { app.browse.open(Route.Detail(BrowseItem("album", t.albumId, "spotify:album:${t.albumId}", t.album, image = t.artUrl))) }
            else -> {}
        }
    }

    /** The song ⏭ goes to, where it is known. */
    fun nextSong(): Desk.TipSong? = app.store.value.upNext.firstOrNull()?.let { Desk.TipSong(app.getString(R.string.pc_next_song), it.title, it.artist, it.artUrl) }

    /** The song before the playing one: known only of the lists this PC goes through itself. */
    fun songBefore(): Desk.TipSong? {
        val word = app.getString(R.string.pc_previous_song)
        if (app.link.remote.on) return null
        val mixed = app.play.mixed
        if (mixed.isActive) return mixed.fullQueue().getOrNull(mixed.index - 1)?.let { Desk.TipSong(word, it.title, it.artist, it.art.ifEmpty { null }) }
        if (!app.play.localOwns) return null
        val q = app.local.brain.phoneQueue()
        return q.songs.getOrNull(q.index.toInt() - 1)?.let(LocalSong::of)?.let { Desk.TipSong(word, it.title, it.artist, it.art.ifEmpty { null }) }
    }

    /** The page the playing song plays from with its row in view; its album's where that is not known. */
    fun whereItPlays() {
        val s = app.store.value
        if (s.track == null) return
        val page = s.context.uri?.takeIf { it.isNotEmpty() }?.let { placeOf(it, s.context) }
        if (page == null) album() else open { if (page.uri == LIKED) Keeps.open(app, Keeps.LIKED) else if (here() != page.uri) app.browse.openItem(page, null) }
        looking?.cancel()
        looking = scope.launch {
            // (the page before it is gone by then: it may have the song too)
            delay(Times.PAGE * 2L)
            val at = app.trail.place()
            app.desk.toNow = true
            // (a page that never has it must not jump later)
            try { withTimeoutOrNull(LOOK_MS) { snapshotFlow { app.desk.toNow && app.trail.place() == at }.first { !it } } } finally { app.desk.toNow = false }
        }
    }
    private var looking: Job? = null

    /** What the page on top is of. */
    private fun here(): String? = when (val r = app.browse.stack().lastOrNull()) {
        is Route.Detail -> r.item.uri
        is Route.Artist -> r.item.uri
        is Route.Shared -> UnifiedPlaylists.URI_PREFIX + r.id
        else -> null
    }

    /** The page of the place [uri], as the recent tiles know it. */
    private fun placeOf(uri: String, from: PlayContext): BrowseItem? {
        val m = app.browse
        if (uri == LIKED || uri.endsWith(":collection")) return BrowseItem("liked", LIKED, LIKED, "")
        val e = m.seen().firstOrNull { it.uri == uri } ?: SeenPlace(uri, from.name, from.artUrl)
        m.ytmPlace(e)?.let { return it }
        m.sharedPlace(e)?.let { return it }
        m.localPlace(e)?.let { return it }
        val p = uri.split(":")
        return if (p.size == 3 && p[0] == "spotify" && p[1] in SPOTIFY_PAGES) BrowseItem(p[1], p[2], uri, e.title, image = e.image) else null
    }

    private fun open(page: () -> Unit) { shell.leave(); page() }

    private companion object {
        const val SKIP_MS = 250L
        const val LOOK_MS = 10_000L
        const val LIKED = "liked"
        val SPOTIFY_PAGES = setOf("playlist", "album", "artist")
    }
}
