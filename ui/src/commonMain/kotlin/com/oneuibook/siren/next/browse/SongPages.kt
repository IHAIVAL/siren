package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.ui.MenuEntry
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmFactsKeep
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind

/**
 * The pages behind what is written of the playing song, wherever that stands (user 2027-01-02 "지금 제목이나 아티스트 눌렀을때 반응 없고
 * 커버 여닫기만 됨"): its title's is its album's, its artist's theirs. The player makes room first ([leave]); a page that stands there already
 * is not opened again. Where there is none (a plain YouTube video, a file without an album, a song of another device's own files) it is
 * [none]: what a tap there does otherwise. Main thread.
 */
object SongPages {
    fun album(app: SirenApp, leave: () -> Unit, none: () -> Unit) {
        val t = app.store.value.track ?: return none()
        fun go(item: BrowseItem) = open(app, item.uri, leave) { app.browse.open(Route.Detail(item)) }
        fun spotify(id: String, name: String) = go(BrowseItem("album", id, "spotify:album:$id", name, image = t.artUrl))
        fun ytm(id: String, name: String) = go(Ytm.item(YtmItem(YtmKind.ALBUM, id, name)).copy(image = t.artUrl))
        when (t.id.source) {
            Source.LOCAL -> file(app, t)?.takeIf { it.album.isNotBlank() }?.let { go(LocalLibrary.groupItem(it.albumKey, listOf(it), true)) } ?: none()
            Source.SPOTIFY -> if (t.albumId.isNotEmpty()) spotify(t.albumId, t.album) else later(app, t, {
                app.browse.spotify.get("/tracks/${t.id.local}").optJSONObject("album")?.let { it.optString("id") to it.optString("name", t.album) } }) {
                if (it == null || it.first.isEmpty()) none() else spotify(it.first, it.second) }
            Source.YTM -> if (t.albumId.isNotEmpty()) ytm(t.albumId, t.album) else later(app, t, { facts(app, t).song }) {
                if (it == null || it.albumId.isEmpty()) none() else ytm(it.albumId, it.album) }
            else -> none()
        }
    }

    /** Of several artists the one picked from [ask]; what they stand over stays until then. */
    fun artist(app: SirenApp, leave: () -> Unit, ask: (Track, List<MenuEntry>) -> Unit, none: () -> Unit) {
        val t = app.store.value.track ?: return none()
        when (t.id.source) {
            Source.LOCAL -> file(app, t)?.takeIf { it.artist.isNotBlank() }?.let { f ->
                open(app, f.artistKey, leave) { app.browse.open(Route.Detail(LocalLibrary.groupItem(f.artistKey, listOf(f), false))) } } ?: none()
            Source.SPOTIFY, Source.YTM -> ArtistPick.playing(app, t, { one -> open(app, one.uri, leave) { app.browse.openArtist(one, t.id.source == Source.YTM) } }, { ask(t, it) }, none)
            else -> none()
        }
    }

    private fun open(app: SirenApp, uri: String, leave: () -> Unit, page: () -> Unit) {
        leave()
        val there = when (val r = app.browse.stack().lastOrNull()) { is Route.Detail -> r.item.uri; is Route.Artist -> r.item.uri; else -> null }
        if (there != uri) page()
    }

    /** [t]'s file on this device. (Another device's own file, which this one is the remote of, may have the number of one here.) */
    private fun file(app: SirenApp, t: Track): LocalSong? = app.library.byId()[t.id.value]?.takeIf { it.title == t.title }

    /** What YouTube Music says of [t], as it is kept or asked. A worker thread. */
    internal fun facts(app: SirenApp, t: Track) = YtmFactsKeep.of(app.cacheDir).of(t.id.local, YtmPages.catalog())

    /** [read] on a worker, and [then] with what it found (null: nothing), if [t] plays still; taps until then do nothing. */
    internal fun <T> later(app: SirenApp, t: Track, read: () -> T?, then: (T?) -> Unit) {
        if (asking == t.id) return
        asking = t.id
        app.io.execute {
            val got = runCatching(read).getOrNull()
            app.main.post { if (asking == t.id) asking = null; if (app.store.value.track?.id == t.id) then(got) }
        }
    }
    internal var asking: com.oneuibook.siren.next.state.TrackId? = null
        private set
}
