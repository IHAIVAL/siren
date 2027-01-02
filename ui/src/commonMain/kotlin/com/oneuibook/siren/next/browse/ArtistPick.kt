package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.ui.MenuEntry
import com.oneuibook.siren.next.ui.SongInfoLoad

/** Where a tap on a line of artists goes: to the one there is, or, of several, to the one picked from a menu. */
object ArtistPick {
    /** One of [artists]: [open]; several: [ask] with a row for each, as the line names them. */
    fun go(artists: List<ByArtist>, open: (ByArtist) -> Unit, ask: (List<MenuEntry>) -> Unit) = when (artists.size) {
        0 -> Unit
        1 -> open(artists[0])
        else -> ask(artists.map { a -> MenuEntry(a.name, BIcon.ARTIST) { open(a) } })
    }

    /**
     * [go] for the artists of the playing song [t], a Spotify or a YouTube Music one, which the player knows only the first of.
     * The others are read when its line names more than one; where they cannot be, it is the first's page. [none]: nobody has one.
     */
    fun playing(app: SirenApp, t: Track, open: (ByArtist) -> Unit, ask: (List<MenuEntry>) -> Unit, none: () -> Unit) {
        val first = if (t.artistId.isEmpty()) null else ByArtist(t.artist.substringBefore(", "), (if (t.id.source == Source.YTM) "ytm:" else "spotify:artist:") + t.artistId)
        val several = ", " in t.artist || t.id.source == Source.YTM && " & " in t.artist
        if (first != null && !several) return open(first)
        SongPages.later(app, t, { if (t.id.source == Source.YTM) ytm(app, t) else spotify(app, t) }) { got ->
            val l = got.orEmpty().ifEmpty { listOfNotNull(first) }
            if (l.isEmpty()) none() else go(l, open, ask)
        }
    }

    /** As its album's kept answer has them, else the song asked. */
    private fun spotify(app: SirenApp, t: Track): List<ByArtist> {
        val s = app.browse.spotify
        val album = if (t.albumId.isEmpty()) null else runCatching { s.saved("/albums/${t.albumId}") }.getOrNull()
        return Items.byArtists(SongInfoLoad.fromAlbum(album, t.id.local) ?: s.get("/tracks/${t.id.local}")).filter { it.uri.isNotEmpty() }
    }

    private fun ytm(app: SirenApp, t: Track): List<ByArtist> =
        SongPages.facts(app, t).artists.map { (name, id) -> ByArtist(name, "ytm:$id") }
}

/** To the page of [artists]' one, or of the one picked; [title], [subtitle] and [art] say what they made. */
fun BrowseModel.goArtist(artists: List<ByArtist>, ytm: Boolean, title: String, subtitle: String, art: String?) =
    ArtistPick.go(artists, { openArtist(it, ytm) }) { menu.choosing = ItemMenu.Choice(title, subtitle, art, it) }
