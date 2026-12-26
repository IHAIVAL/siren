package com.oneuibook.siren.next.desktop.shell

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.SongChange
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.playlist.AppLike
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind
import org.json.JSONObject

/** What the buttons of the playing song do, wherever they stand: the play bar, the panel, the whole window. */
internal class Player(val app: PcApp, val shell: ShellState, val menus: PlayerMenus) {
    fun toggle() = app.toggle()
    fun next() { change.pressed(1); app.play.next() }
    fun previous() { change.pressed(-1); app.play.previous() }
    /** How the covers change with the song. */
    val change = SongChange(app)
    fun seek(ms: Long) = app.play.seek(ms)
    fun shuffle() = app.play.toggleShuffle()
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

    private fun open(page: () -> Unit) { shell.leave(); page() }
}
