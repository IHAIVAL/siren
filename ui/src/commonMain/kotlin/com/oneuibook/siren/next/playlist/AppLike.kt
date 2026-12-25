package com.oneuibook.siren.next.playlist

import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track

/** The playing song's like, as the player's ＋ gives and takes it back (PlayerMenus), for what has no sheet: the watch. */
object AppLike {
    fun entryOf(app: SirenApp, t: Track): UnifiedPlaylists.Entry? =
        if (t.id.source == Source.LOCAL) app.library.byId()[t.id.value]?.let { UnifiedPlaylists.Entry.fromItem(LocalLibrary.item(it)) }
        else UnifiedPlaylists.Entry.fromTrack(t)

    /** The one ✓ every song list reads: Spotify's likes and the app's (AppShell writes it into the player's song on screen). */
    fun isLiked(app: SirenApp, t: Track): Boolean = (if (t.id.source == Source.SPOTIFY) t.id.local else t.id.value) in app.browse.checks.value

    /**
     * The ✓ goes at once, in the player and in every list (R2: one value). A song only Spotify had liked is taken into the
     * app's likes first, so its take-back goes to Spotify with the others.
     */
    fun unlike(app: SirenApp, t: Track, e: UnifiedPlaylists.Entry) {
        val pl = app.playlists
        if (!pl.isLiked(t.id)) pl.importLiked(listOf(e))
        if (pl.isLiked(t.id)) pl.toggleLiked(e)
        if (t.id.source == Source.SPOTIFY) app.browse.liked.drop(t.id.local)
    }

    fun toggle(app: SirenApp) {
        val t = app.store.value.track ?: return
        val e = entryOf(app, t) ?: return
        if (isLiked(app, t)) unlike(app, t, e) else app.playlists.toggleLiked(e)
    }

    /** The same for a song of a list, [e]: its row's ♡ (a PC's table). */
    fun toggle(m: BrowseModel, e: UnifiedPlaylists.Entry) {
        val pl = m.playlists ?: return
        val id = e.trackId() ?: return
        val key = if (id.source == Source.SPOTIFY) id.local else id.value
        if (key in m.checks.value && !pl.isLiked(id)) pl.importLiked(listOf(e))
        val was = key in m.checks.value
        pl.toggleLiked(e)
        if (was && id.source == Source.SPOTIFY) m.liked.drop(id.local)
    }
}
