package com.oneuibook.siren.next.desktop.shell

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.local.ofYtm
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.YtmItem

/** What the pages ask of the shell. */
internal class PcActions(private val app: PcApp, private val sleep: () -> Unit, private val open: () -> Unit) : BrowseActions {
    override fun sleepTimer() = sleep()
    override fun sleepStatus(): String? = app.sleep.status(app)
    /** Another song was picked: one still being opened no longer plays over it (YtmTaps). */
    private fun picked() { app.browse.opening = null; app.startsHere() }
    /** Nothing plays: a press is never without an answer (user 12-26, of the ▶ over the covers: "안눌림"). */
    private fun nothing(why: Int? = null) { app.say(app.getString(why ?: R.string.why_cant_play_this)) }
    override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) { picked(); app.play.playContext(contextUri, offsetUri, fallbackUris, fallbackIndex) }
    override fun playUris(uris: List<String>, index: Int) { picked(); app.play.playUris(uris, index) }
    /** As on the phone ([com.oneuibook.siren.next.link.Link.joinOwner]): songs not all Spotify's go to the Siren whose Spotify player has the song. */
    private fun toSiren() { app.link.joinOwner() }
    override fun playShared(id: String, index: Int, shuffle: Boolean) {
        val pl = app.playlists.get(id)
        if (pl == null || pl.tracks.isEmpty()) { nothing(R.string.pc_list_empty.takeIf { pl != null }); return }
        picked()
        if (pl.tracks.any { it.source != UnifiedPlaylists.SRC_SPOTIFY }) toSiren()
        // (Siren 링크: a remote plays it on the device it is the remote of)
        if (!app.link.remote.playMixed(pl, index, shuffle)) app.play.mixed.play(pl, index, shuffle)
    }
    override fun playLocal(ids: List<String>, index: Int, sourceKey: String?, sourceTitle: String?, shuffle: Boolean) {
        val list = ids.mapNotNull(app.folders::song)
        if (list.isEmpty()) { nothing(); return }
        picked()
        toSiren()
        app.play.playLocal(list, list.indexOfFirst { it.trackId.value == ids.getOrNull(index) }.coerceAtLeast(0), sourceKey, sourceTitle, shuffle)
    }
    override fun playLent(s: LocalSong) { picked(); toSiren(); app.play.playLocal(listOf(app.link.borrowed(s)), 0) }
    override fun playYtm(songs: List<YtmItem>, index: Int, placeUri: String?, placeTitle: String?) {
        val list = songs.filter { it.playable }
        if (list.isEmpty()) { nothing(); return }
        val at = list.indexOfFirst { it.id == songs.getOrNull(index)?.id }.coerceAtLeast(0)
        toSiren()
        app.play.playLocal(list.map { LocalSong.ofYtm(it) }, at, placeUri, if (placeUri != null) placeTitle else "YouTube Music")
    }
    override fun playSongs(songs: List<Entry>, index: Int, uri: String, title: String, shuffle: Boolean) {
        if (songs.isEmpty()) { nothing(); return }
        picked()
        if (songs.any { it.source != UnifiedPlaylists.SRC_SPOTIFY }) toSiren()
        if (!app.link.remote.on) { app.play.mixed.play(songs, PlayContext(ContextKind.PLAYLIST, title, uri = uri), index, shuffle); return }
        // (Siren 링크, as on the phone: the other device is told of a list both have, and the likes are one; else the tapped song alone)
        val song = songs.getOrNull(index) ?: return
        val likes = app.playlists.get(UnifiedPlaylists.LIKED_ID)
        val at = likes?.tracks?.indexOfFirst { it.uri == song.uri } ?: -1
        if (likes != null && at >= 0) app.link.remote.playMixed(likes, at, shuffle) else app.browse.openItem(song.toItem(), this)
    }
    override fun enqueue(e: Entry, next: Boolean) = enqueueAll(listOf(e), next)
    override fun enqueueAll(l: List<Entry>, next: Boolean): com.oneuibook.siren.next.core.ffi.Added {
        if (l.any { it.source != UnifiedPlaylists.SRC_SPOTIFY }) toSiren()
        return app.play.enqueueAll(l, next)
    }
    override fun ytmRadio(song: YtmItem, name: String) { toSiren(); app.play.playYtmRadio(LocalSong.ofYtm(song), name) }
    override fun signIn(source: Source) { if (source == Source.YTM) app.google.signIn() }
    override fun openPlayer() = open()
    override fun login() { if (!app.account.signIn()) app.browse.open(Route.Settings("guide")) }
    override fun updateKnown() = app.update.known
    override fun checkUpdate() { app.browse.open(Route.Settings("about")); app.update.look() }
    override fun loggedOut() = app.account.gone()
    override fun lyricsChanged(clearCache: Boolean) = app.lyrics.reset(app.store.value, clearCache)
}
