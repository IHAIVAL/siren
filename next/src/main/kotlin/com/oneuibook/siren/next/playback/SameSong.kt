package com.oneuibook.siren.next.playback

import android.os.SystemClock
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Elsewhere
import com.oneuibook.siren.next.browse.Items
import com.oneuibook.siren.next.core.ffi.SongLinkFile
import com.oneuibook.siren.next.core.ffi.Usable
import com.oneuibook.siren.next.core.ffi.surelySame
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.spotify.DeviceNames
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmCatalog
import com.oneuibook.siren.next.ytm.YtmFallback
import com.oneuibook.siren.next.ytm.YtmHandoff
import com.oneuibook.siren.next.ytm.YtmKind
import com.oneuibook.siren.next.ytm.YtmSearch
import com.oneuibook.siren.next.ytm.YtmStream

/**
 * The same song on another source, wherever it is asked for: 폴백 모드, a shared playlist's song its source can't play, a
 * song's menu. One place looks for it on each source; what is found is written down ([links], files/song_links_v1.json).
 */
class SameSong(private val app: SirenApp, private val quiet: Boolean) : Elsewhere {
    /** The songs of different sources found to be the same one, and those the user said are not (UNIFIED_MODE_PLAN §4.1). */
    internal val links by lazy { SongLinkFile.open(app.filesDir.absolutePath.wire()) }

    init { if (!quiet) YtmFallback.songs.keepLinks(links) }

    private fun pair(a: String, b: String, byIsrc: Boolean = false) { if (!quiet) links.put(a.wire(), b.wire(), byIsrc, System.currentTimeMillis()) }
    private fun rejected(a: String, b: String) = links.isRejected(a.wire(), b.wire())
    private fun Entry.key() = trackId()?.value.orEmpty()

    // ---- on each source

    /** The best of the phone's songs for [e]: an ISRC match first, a name match only when the lengths are close (roadmap P3). */
    fun onPhone(e: Entry): Entry? = UnifiedPlaylists.best(e,
        UnifiedPlaylists.sameSongs(e.title, e.artist, app.library.songs, { it.title }, { it.artist }).filter { app.local.playable(it) && !rejected(e.key(), it.trackId.value) }
            .mapNotNull { Entry.fromItem(LocalLibrary.item(it)) })

    /** [e] on Spotify (a worker thread): by ISRC, else by title and first artist; null when it is not there, signed out, or the search failed. */
    fun onSpotify(e: Entry): Entry? {
        if (!app.auth.loggedIn) return null
        val q = if (e.isrc.isNotEmpty()) "isrc:" + e.isrc
            else "track:\"" + e.title + "\" artist:\"" + e.artist.split(Regex("\\s*[,&;/]\\s*"))[0] + "\""
        val a = runCatching { search(q) }.getOrNull() ?: return null
        // (roadmap P3: every result read, an ISRC match before a name match, and a name match only when the lengths are close)
        val found = (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            Entry.fromItem(Items.item(o))?.copy(isrc = o.optJSONObject("external_ids")?.optString("isrc").orEmpty())
        }
        return UnifiedPlaylists.best(e, found.filter { !rejected(e.key(), it.key()) })
    }

    private fun search(q: String) = app.browse.spotify.get("/search?type=track&limit=10&q=" + SpotifyBrowse.enc(q)).optJSONObject("tracks")?.optJSONArray("items")

    /** One lookup at a time: a song looked up ahead and then wanted at once is asked for once. */
    private val lookLock = Any()

    /** [w] on YouTube Music: the Songs search first, the plain search when that doesn't have it (a worker thread). */
    fun onYtm(w: YtmFallback.Want): YtmFallback.Found {
        val c = Ytm.catalog
        // (the plain search's answer is asked once: its songs first, its albums when it has no song for this)
        val asked = HashMap<String, YtmSearch>()
        fun plain(q: String) = asked.getOrPut(q) { c.search(q) }
        val found = synchronized(lookLock) {
            YtmFallback.lookup(w, SystemClock.elapsedRealtime(),
                songs = { q -> c.searchList(q, YtmCatalog.PARAMS_SONGS) },
                all = { q -> plain(q).let { r -> listOfNotNull(r.top) + r.songs + r.videos } },
                albums = { want -> YtmFallback.albumTracks(want, { q -> plain(q).albums }, { id -> c.detail(id, YtmKind.ALBUM).tracks }) },
                ordinary = if (quiet) null else YtmStream.streams)
        }
        // (not there, but among the phone's music: its row says it can play)
        if (found !is YtmFallback.Found.Song && w.uri.startsWith(TRACK) && app.library.state.value.loaded) {
            val e = Entry(UnifiedPlaylists.SRC_SPOTIFY, w.uri.removePrefix(TRACK), w.uri, w.title, w.artist, w.album, durationMs = w.durationMs)
            onPhone(e)?.let { if (surelySame(e.wire(), it.wire())) YtmFallback.songs.onPhone(w.uri.wire()) }
        }
        return found
    }

    /**
     * b97: a YouTube Music song's Spotify track id for its Canvas: the hand-off's searches ([YtmHandoff]) and its match
     * (title, artist, length; a name written otherwise when the lengths agree). "" none; null not asked (signed out, the
     * search failed). A file's only where it is known already (null: not yet); nothing is searched for one. Blocking.
     */
    fun spotifyOf(t: com.oneuibook.siren.next.state.Track): String? {
        if (t.id.source == Source.LOCAL) return before(t.id.value, Source.SPOTIFY)?.substringAfter(':')
        if (!app.auth.loggedIn) return null
        val ym = com.oneuibook.siren.next.ytm.YtmMatch
        val w = com.oneuibook.siren.next.ytm.YtmMatch.Wanted(t.title, t.artist, t.durationMs, t.id.local)
        for (q in ym.spotifyQueries(w)) {
            val a = runCatching { search(q) }.getOrElse { return null } ?: continue
            val found = (0 until a.length()).mapNotNull { i -> Items.item(a.optJSONObject(i)) }.filter { !rejected(t.id.value, "spotify:" + it.id) }
            ym.pickAllowingNamedApart(w, found, { it.title }, { it.subtitle }, { it.durationMs })
                ?.let { return it.uri.removePrefix(TRACK).also { id -> pair("spotify:$id", t.id.value) } }
        }
        return ""
    }

    // ---- a song's menu

    /** Which sources can play a song now. */
    fun usable() = Usable(
        spotify = app.auth.loggedIn && !YtmFallback.cantPlay(app.browse.profile.value?.product),
        ytm = YtmFallback.signedIn(),
        phone = app.library.state.value.let { it.permitted && it.loaded && it.songs.isNotEmpty() },
        // (another Siren takes every source's songs, a speaker or the Spotify app only Spotify's)
        elsewhere = app.store.value.output.let { it.remote && !DeviceNames.isSirenName(it.name) })

    override fun sources(it: BrowseItem): List<Source> {
        val own = Entry.fromItem(it)?.trackId()?.source ?: return emptyList()
        return PlayOrder.others(own, app.browse.prefs, usable())
    }

    override fun onPhone(it: BrowseItem): Boolean = find(it, Source.LOCAL) != null

    private fun before(id: String, on: Source): String? = links.on(id.wire(), on.prefix, System.currentTimeMillis())
        ?.takeIf { on != Source.LOCAL || app.library.byId()[it] != null }

    override fun find(it: BrowseItem, on: Source): String? {
        val e = Entry.fromItem(it) ?: return null
        val me = e.key()
        before(me, on)?.let { return it }
        if (on == Source.YTM) {
            val uri = if (e.uri.startsWith(TRACK)) e.uri else me
            return (onYtm(YtmFallback.Want(uri, e.title, e.artist, e.durationMs, it.image, e.album)) as? YtmFallback.Found.Song)?.let { "ytm:" + it.item.id }
        }
        val id = if (e.ytm) {
            // (a YouTube Music song's names are not Spotify's: the hand-off's looser searches)
            val phone = if (on == Source.LOCAL) app.library.songs.filter { app.local.playable(it) } else emptyList()
            when (val r = YtmHandoff.find(Ytm.ytmItem(it), phone.map { YtmHandoff.Candidate(it.trackId.value, it.title, it.artist, it.durationMs) }, app.auth.loggedIn,
                listOf(on), rejected = { x -> rejected(me, x) }) { q -> YtmHandoff.candidates(search(q)) }) {
                is YtmHandoff.Result.Local -> r.id
                is YtmHandoff.Result.Spotify -> "spotify:" + r.uri.removePrefix(TRACK)
                is YtmHandoff.Result.Missing -> null
            }
        } else (if (on == Source.LOCAL) onPhone(e) else onSpotify(e))?.key()
        EventLogs.looked(e.title, me, on.prefix, id)
        return id?.also { pair(me, it) }
    }

    override fun isFound(it: BrowseItem, on: Source): Boolean = Entry.fromItem(it)?.let { before(it.key(), on) } != null

    override fun reject(it: BrowseItem, on: Source) {
        val e = Entry.fromItem(it) ?: return
        val uri = if (e.uri.startsWith(TRACK)) e.uri else e.key()
        before(e.key(), on)?.let { YtmFallback.songs.reject(uri.wire(), it.wire()) }
    }

    private companion object { const val TRACK = "spotify:track:" }
}
