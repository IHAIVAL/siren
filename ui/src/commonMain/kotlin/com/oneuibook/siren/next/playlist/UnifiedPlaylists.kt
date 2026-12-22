package com.oneuibook.siren.next.playlist

import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.core.ffi.Now
import com.oneuibook.siren.next.core.ffi.PlaylistDone
import com.oneuibook.siren.next.core.ffi.PlaylistFile
import com.oneuibook.siren.next.core.ffi.PlaylistHead
import com.oneuibook.siren.next.core.ffi.PlaylistNews
import com.oneuibook.siren.next.core.ffi.SeenLikes
import com.oneuibook.siren.next.core.ffi.Service
import com.oneuibook.siren.next.core.ffi.Song
import com.oneuibook.siren.next.core.ffi.SongLinkFile
import com.oneuibook.siren.next.core.ffi.WholePlaylist
import com.oneuibook.siren.next.core.ffi.playlistEntryJson
import com.oneuibook.siren.next.core.ffi.playlistEntryOf
import com.oneuibook.siren.next.core.ffi.playlistJson
import com.oneuibook.siren.next.core.ffi.playlistOf
import com.oneuibook.siren.next.core.ffi.songBest
import com.oneuibook.siren.next.core.ffi.songMatch
import com.oneuibook.siren.next.core.ffi.songNorm
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.browse.YTM_ROW
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmStream
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.io.File
import com.oneuibook.siren.next.core.ffi.Entry as CoreEntry
import com.oneuibook.siren.next.core.ffi.Match as CoreMatch
import com.oneuibook.siren.next.core.ffi.sameSong as coreSameSong
import com.oneuibook.siren.next.core.ffi.sameSongs as coreSameSongs

/**
 * Shared playlists ("공용 플레이리스트", old UnifiedPlaylist, PORT_PLAN 3.1–3.2): Spotify songs and songs on this phone in
 * one list, kept in `files/unified_playlists_v1.json` by the core (core/siren-sync). The app's own likes
 * (＋) are one of them, with the fixed id [LIKED_ID] (old 12-02, "그럼 저거 로컬 플레이리스트, 좋아요만 동작하게 하자": no
 * Spotify call then; [SpotifySync] sends them later, in batches).
 *
 * [dir]: the app's files folder; [likedName]: the liked songs' playlist name when it is made; [sync]: what is written
 * down for Spotify (old SpotifySync.liked / addedToAppPlaylist / appPlaylistDeleted).
 */
class UnifiedPlaylists(
    private val dir: File,
    private val likedName: () -> String,
    var sync: Sync? = null,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /**
     * Siren 링크 L3 (own-device sync through Google Drive, docs/SIREN_LINK_PLAN.md §7): this device's id, written on
     * the rows of songs on this phone (another device's number means another file), and on a new order.
     */
    @Volatile var device: () -> String = { "" }
    /** A playlist was changed HERE (not by [applyRemote]): the Drive sync sends it; called outside the lock. */
    @Volatile var changed: ((String) -> Unit)? = null

    /** What [SpotifySync] is told (old static calls). */
    interface Sync {
        fun liked(uri: String, on: Boolean)
        fun added(playlistId: String, uris: List<String>)
        fun deleted(playlistId: String)
    }

    /** How sure a song from another source is the same recording (roadmap P3): by ISRC, by name only, or not. */
    enum class Match { NONE, NAME, ISRC }

    /** One song of a shared playlist (old Entry; the JSON names are the old ones). */
    data class Entry(
        val source: String = SRC_SPOTIFY,
        /** The source's own id: the Spotify track id, MediaStore's number for a file on the phone, a YouTube Music video id. */
        val id: String = "",
        val uri: String = "",
        val title: String = "",
        val artist: String = "",
        val album: String = "",
        val art: String = "",
        val artistUri: String = "",
        val albumUri: String = "",
        /** The recording's ISRC when Spotify gave one: finds the same song in another source exactly. */
        val isrc: String = "",
        val durationMs: Long = 0,
        /**
         * Siren 링크 L3: the row's own id (random, the same on every device), how rows are told apart when two devices'
         * lists are put together; when it was added; for a song on a phone, which device's file it is ([dev]), and,
         * for another device's file, its number and uri there ([oid], [ouri]) while [id] / [uri] are this phone's file
         * of the same song (or a stand-in that plays nothing).
         */
        val rid: String = "",
        val at: Long = 0,
        val dev: String = "",
        val oid: String = "",
        val ouri: String = "",
    ) {
        /** The same song row: what it plays and shows; the sync's marks ([rid], [at], [dev], [oid], [ouri]) aside. */
        override fun equals(other: Any?): Boolean = other is Entry && source == other.source && id == other.id && uri == other.uri &&
            title == other.title && artist == other.artist && album == other.album && art == other.art && artistUri == other.artistUri &&
            albumUri == other.albumUri && isrc == other.isrc && durationMs == other.durationMs

        override fun hashCode(): Int = listOf(source, id, uri, title, artist, album, art, artistUri, albumUri, isrc, durationMs).hashCode()

        val local: Boolean get() = source == SRC_LOCAL
        /** A song of a music server ("net.<server>.<key>"): the same id on every device that has the server. */
        val net: Boolean get() = local && id.startsWith("net.")
        /** A YouTube Music song (user 12-12): this phone's player plays it from its stream. */
        val ytm: Boolean get() = source == SRC_YTM
        /** Played by this phone's own player (a file or a YouTube Music song), not by Spotify. */
        val phone: Boolean get() = local || ytm

        /** The player's id of this song. */
        fun trackId(): TrackId? = runCatching {
            TrackId.of(if (local) Source.LOCAL else if (ytm) Source.YTM else Source.SPOTIFY, id.ifEmpty { uri.substringAfterLast(':') })
        }.getOrNull()

        /** The player's track (old toTrack: 3:30 when the length is unknown). */
        fun toTrack(): Track? = trackId()?.let { Track(it, title, artist, album, if (durationMs > 0) durationMs else 210_000L, art.ifEmpty { null }) }

        /** A song row's item (old toItem: "ltrack" for a file on the phone). */
        fun toItem(): BrowseItem = if (local) BrowseItem(LocalLibrary.TYPE_TRACK, "local:$id", uri, title, artist, art.ifEmpty { null },
            durationMs = durationMs, albumUri = albumUri, albumName = album, artistUri = artistUri, artistName = artist)
        else if (ytm) BrowseItem(Ytm.TYPE_SONG, id, uri, title, artist, art.ifEmpty { null }, durationMs = durationMs, albumName = album, artistName = artist)
        else BrowseItem("track", id, uri, title, artist, art.ifEmpty { null }, durationMs = durationMs, albumUri = albumUri, albumName = album,
            artistUri = artistUri, artistName = artist)

        /** The row as the file has it (core/siren-sync, entry.rs). */
        fun toJson(): JSONObject = JSONObject(playlistEntryJson(wire()))

        internal fun wire() = CoreEntry(source.wire(), id.wire(), uri.wire(), title.wire(), artist.wire(), album.wire(), art.wire(),
            artistUri.wire(), albumUri.wire(), isrc.wire(), durationMs, rid.wire(), at, dev.wire(), oid.wire(), ouri.wire())

        companion object {
            /** Null for a row without a uri, or a YouTube Music song whose video id is not whole. */
            fun fromJson(o: JSONObject?): Entry? = o?.let { playlistEntryOf(it.toString().wire()) }?.let { of(it) }

            internal fun of(e: CoreEntry) = Entry(e.source, e.id, e.uri, e.title, e.artist, e.album, e.art, e.artistUri, e.albumUri, e.isrc,
                e.durationMs, e.rid, e.at, e.dev, e.oid, e.ouri)

            /** A song row's item (old fromItem): a Spotify song, a file on the phone or a YouTube Music song; else null. */
            fun fromItem(it: BrowseItem?): Entry? {
                if (it == null || it.uri.isEmpty()) return null
                return when {
                    it.type == YTM_ROW || Ytm.isYtmSong(it) || (it.uri.startsWith(YTM_URI) && !Ytm.isYtm(it)) -> it.uri.removePrefix(YTM_URI).takeIf { v -> YtmStream.isVideoId(v) }?.let { v ->
                        Entry(SRC_YTM, v, YTM_URI + v, it.title, it.artistName.ifEmpty { it.subtitle }, it.albumName, it.image.orEmpty(), durationMs = it.durationMs)
                    }
                    it.type == LocalLibrary.TYPE_TRACK -> Entry(SRC_LOCAL, it.id.removePrefix("local:"), it.uri, it.title, it.subtitle, it.albumName,
                        it.image.orEmpty(), it.artistUri, it.albumUri, "", it.durationMs)
                    it.isTrack || it.type == "episode" -> Entry(SRC_SPOTIFY, it.id, it.uri, it.title, it.subtitle, it.albumName, it.image.orEmpty(),
                        it.artistUri, it.albumUri, "", it.durationMs)
                    else -> null
                }
            }

            /** The player's song (old fromTrack); [uri]: a file's content uri (the player's id holds only its number). */
            fun fromTrack(t: Track?, uri: String? = null): Entry? {
                if (t == null) return null
                if (t.id.source == Source.YTM) return Entry(SRC_YTM, t.id.local, YTM_URI + t.id.local, t.title, t.artist, t.album, t.artUrl.orEmpty(), durationMs = t.durationMs)
                val local = t.id.source == Source.LOCAL
                if (!local && t.id.source != Source.SPOTIFY) return null
                val u = uri ?: if (local) return null else "spotify:track:" + t.id.local
                return Entry(if (local) SRC_LOCAL else SRC_SPOTIFY, t.id.local, u, t.title, t.artist, t.album, t.artUrl.orEmpty(),
                    artistUri = if (!local && t.artistId.isNotEmpty()) "spotify:artist:" + t.artistId else "",
                    albumUri = if (!local && t.albumId.isNotEmpty()) "spotify:album:" + t.albumId else "", durationMs = t.durationMs)
            }
        }
    }

    /**
     * One shared playlist (old Playlist). [cover]: the picture the user chose (b83 item 9): a photo kept in
     * [coverFile] as a picture key ("file://…?v=…", read by LocalArt), or one of its songs' pictures; "" = the first
     * song's, as before.
     */
    data class Playlist(
        val id: String, val name: String, val desc: String = "", val tracks: List<Entry> = emptyList(), val cover: String = "",
        /**
         * Siren 링크 L3 ([PlaylistMerge]): when the name and description were set, when the cover was chosen, when (and on
         * which device) the songs were last put in another order, and the rows taken out (row id → when).
         */
        val nameAt: Long = 0, val coverAt: Long = 0, val orderAt: Long = 0, val orderBy: String = "",
        val gone: Map<String, Long> = emptyMap(),
    ) {
        /** The playlist's picture, the one place every list row, page, sheet and the player read it from (old coverArt). */
        fun coverArt(): String = cover.ifEmpty { autoCover() }
        /** The first song's picture: the cover when none was chosen. */
        fun autoCover(): String = tracks.firstOrNull { it.art.isNotEmpty() }?.art.orEmpty()
        /** The songs' pictures, each once, in order: what the cover can be chosen from. */
        fun songCovers(): List<String> = tracks.map { it.art }.filter { it.isNotEmpty() }.distinct()
        val liked: Boolean get() = id == LIKED_ID

        /** The playlist as the file has it (core/siren-sync, entry.rs). */
        fun toJson(): JSONObject = JSONObject(playlistJson(wire()))

        internal fun wire() = WholePlaylist(
            PlaylistHead(id.wire(), name.wire(), desc.wire(), cover.wire(), nameAt, coverAt, orderAt, orderBy.wire(), gone.mapKeys { it.key.wire() }),
            tracks.map { it.wire() })

        companion object {
            /** Null without an id or a name. */
            fun fromJson(o: JSONObject?): Playlist? = o?.let { playlistOf(it.toString().wire()) }?.let { of(it) }

            internal fun of(p: WholePlaylist) = of(p.head, p.rows.map { Entry.of(it) })
            internal fun of(h: PlaylistHead, tracks: List<Entry>) =
                Playlist(h.id, h.name, h.desc, tracks, h.cover, h.nameAt, h.coverAt, h.orderAt, h.orderBy, h.gone)
        }
    }

    companion object {
        const val SRC_SPOTIFY = "spotify"
        const val SRC_LOCAL = "local"
        const val SRC_YTM = "ytm"
        /** A YouTube Music song's uri: this and its video id (as its player id "ytm:<id>"). */
        const val YTM_URI = "ytm:"
        const val FILE_NAME = "unified_playlists_v1.json"
        const val LIKED_ID = "upl_liked"
        /** Set once Spotify's own liked songs were taken into the app's likes ([importLiked]). */
        const val PREF_LIKES_TAKEN = "likes_taken_from_spotify"
        /** The playing place's uri of a shared playlist (old "upl:<id>"). */
        const val URI_PREFIX = "upl:"
        /** The folder of the chosen photos: the one LocalArt reads "file://" keys from (with the phone albums' own covers). */
        const val COVER_DIR = "covers"
        private const val FILE_KEY = "file://"

        /** Whether [cover] is a photo kept on this phone (its file is not synced: each device keeps its own). */
        fun isPhotoCover(cover: String): Boolean = cover.startsWith(FILE_KEY) && cover.substringBefore('?').contains("/$COVER_DIR/")

        /** Title or artist without brackets, "feat." parts, " - Remastered" tails, case, spaces and punctuation. */
        fun norm(s: String?): String = songNorm(s.wire())

        /** The same song (old sameSong): the same title and first artist, the artists may hold one another. */
        fun sameSong(title1: String?, artist1: String?, title2: String?, artist2: String?): Boolean =
            coreSameSong(title1.wire(), artist1.wire(), title2.wire(), artist2.wire())

        /** Those of [songs] that are the same song ([sameSong]), asked at once: a whole library. */
        fun <T> sameSongs(title: String?, artist: String?, songs: List<T>, titleOf: (T) -> String, artistOf: (T) -> String): List<T> =
            coreSameSongs(title.wire(), artist.wire(), songs.map { titleOf(it).wire() }, songs.map { artistOf(it).wire() }).map { songs[it.toInt()] }

        /**
         * [found] against [want]: the same ISRC is the same recording; otherwise the same title and first artist, and,
         * when both lengths are known, no more than 15 s apart (else another version: a live take, an edit, a remix).
         */
        fun match(want: Entry, found: Entry): Match = when (songMatch(want.song(), found.song())) {
            CoreMatch.ISRC -> Match.ISRC
            CoreMatch.NAME -> Match.NAME
            CoreMatch.NONE -> Match.NONE
        }

        private fun Entry.song() = Song(title.wire(), artist.wire(), isrc.wire(), durationMs)

        /**
         * The places in [tracks] of files that can't be played now (roadmap P3, shown dimmed): gone from the phone
         * (neither MediaStore's number in [ids] nor the uri in [uris]), or every file when the music permission was taken
         * back. Nothing while the library is still being read ([loaded] false), so no row dims early.
         */
        fun unplayable(tracks: List<Entry>, permitted: Boolean, loaded: Boolean, ids: Set<String>, uris: Set<String>): Set<Int> {
            if (!loaded) return emptySet()
            return tracks.indices.filter { i -> val e = tracks[i]; e.local && (!permitted || (e.id !in ids && e.uri !in uris)) }.toSet()
        }

        /** The best stand-in for [want] among [found], in their order: the first ISRC match, else the first name match. */
        fun best(want: Entry, found: List<Entry>): Entry? = songBest(want.song(), found.map { it.song() })?.let { found[it.toInt()] }
    }

    private val lock = Any()
    /** The file and every change of it (core/siren-sync, playlists.rs); the screens read [cache], what it last told. */
    private var kept: PlaylistFile? = null
    private var cache: List<Playlist> = emptyList()
    private val _version = MutableStateFlow(0)
    /** Bumped on every change: pages draw again. */
    val version: StateFlow<Int> = _version
    private val _likedIds = MutableStateFlow<Set<TrackId>>(emptySet())
    /** The app's liked songs, as player ids (＋'s ✓, the ✓ in song lists). */
    val likedIds: StateFlow<Set<TrackId>> = _likedIds

    private fun outside() = Now(now(), device().wire(), likedName().wire())

    private fun file(): PlaylistFile = kept ?: PlaylistFile.open(dir.absolutePath.wire(), outside()).also { f ->
        kept = f
        cache = emptyList()
        f.first()?.let { take(it) }
    }

    /** What the core changed, taken over into [cache]. */
    private fun take(n: PlaylistNews) {
        val changed = n.changed.associateBy { it.head.id }
        val old = cache.associateBy { it.id }
        cache = n.ids.mapNotNull { id ->
            val c = changed[id] ?: return@mapNotNull old[id]
            val rows = old[id]?.tracks.orEmpty()
            val from = c.from.toInt(); val to = from + c.cut.toInt()
            Playlist.of(c.head, rows.subList(0, from) + c.rows.map { Entry.of(it) } + rows.subList(to, rows.size))
        }
        _likedIds.value = cache.firstOrNull { it.id == LIKED_ID }?.tracks?.mapNotNull { it.trackId() }?.toSet() ?: emptySet()
    }

    /** One change ([f]), and what is new of it. */
    private fun edit(f: PlaylistFile.(Now) -> PlaylistDone): PlaylistDone = synchronized(lock) {
        file().f(outside()).also { d -> d.news?.let { take(it); _version.value++ } }
    }

    private fun told(id: String) { changed?.invoke(id) }

    fun list(): List<Playlist> = synchronized(lock) { file(); cache }

    fun get(id: String?): Playlist? = if (id == null) null else list().firstOrNull { it.id == id }

    /** A new playlist on top; null without a name. */
    fun create(name: String?, desc: String?): Playlist? {
        val d = edit { create(name.wire(), desc.wire(), it) }
        if (!d.ok) return null
        return get(d.id).also { told(d.id) }
    }

    fun rename(id: String, name: String?, desc: String?): Boolean =
        edit { rename(id.wire(), name.wire(), desc.wire(), it) }.ok.also { if (it) told(id) }

    fun delete(id: String): Boolean = edit { delete(id.wire(), it) }.ok.also { if (it) { sync?.deleted(id); told(id) } }

    // ---- the chosen cover (b83 item 9)

    /** Where [id]'s chosen photo is kept: `covers/<id>.jpg` (ids start "upl_", so no phone album's cover is named so). */
    fun coverFile(id: String): File = File(File(dir, COVER_DIR), "$id.jpg")

    /**
     * [id]'s cover is one of its songs' pictures ([art] among [Playlist.songCovers]), or the first song's again ([art]
     * ""); a photo chosen before is deleted. False for anything else.
     */
    fun setCover(id: String, art: String): Boolean = edit { setCover(id.wire(), art.wire(), it) }.ok.also { if (it) told(id) }

    /**
     * [id]'s cover is the photo just written to [coverFile]. The key changes with every photo ([stamp]), so no picture
     * kept in memory under the last one is shown. False when the file isn't there.
     */
    fun coverFromFile(id: String, stamp: Long = System.currentTimeMillis()): Boolean =
        edit { coverFromFile(id.wire(), stamp, it) }.ok.also { if (it) told(id) }

    // ---- likes kept in the app

    /** The liked songs' playlist, made (named [likedName]) when [make] and it is not there. */
    fun liked(make: Boolean): Playlist? = get(LIKED_ID) ?: if (!make) null else { edit { makeLiked(it) }; get(LIKED_ID) }

    /** Whether [t] is among the app's liked songs. */
    fun isLiked(t: TrackId?): Boolean {
        if (t == null) return false
        list()
        return t in likedIds.value
    }

    /**
     * Likes [e] in the app (newest first), or takes the like back; returns whether it is liked now. A Spotify song is
     * written down for Spotify too (old 12-02: the app's likes go there, gathered; files on the phone stay here).
     */
    fun toggleLiked(e: Entry?): Boolean {
        if (e == null) return false
        val d = edit { toggleLiked(e.wire(), it) }
        if (d.news == null) return false
        d.likes.forEach { sync?.liked(it.uri, it.on) }
        told(LIKED_ID)
        return d.ok
    }

    /**
     * Spotify's own liked songs taken into the app's likes once (user 12-11: ♡ is the one like, the app's), after the
     * app's own and in Spotify's order; songs already liked here are left as they are. Nothing goes to Spotify (they
     * are liked there already). How many were added.
     */
    fun importLiked(es: List<Entry>): Int =
        edit { now -> importLiked(es.map { it.wire() }, now) }.count.toInt().also { if (it > 0) told(LIKED_ID) }

    /**
     * The likes given in a service's own app ([s], its list as it is now) come into the app's: all of them the first
     * time, later those that are new since [seen]. They only come in, and nothing goes back to the service. How many came.
     */
    fun takeLikes(s: Service, seen: SeenLikes): Int =
        edit { takeLikes(s, seen, it) }.count.toInt().also { if (it > 0) told(LIKED_ID) }

    /**
     * The songs of [id] with the same song of several sources in one: the places of each one's rows in
     * [Playlist.tracks] ([links]: the songs known to be the same, or known not to be).
     */
    fun together(id: String, links: SongLinkFile?): List<List<Int>> =
        synchronized(lock) { file().together(id.wire(), links) }.map { l -> l.map { it.toInt() } }

    fun addEntry(id: String, e: Entry?): Boolean = e != null && addEntries(id, listOf(e)) > 0

    /** Adds several songs at once (one save), e.g. a whole album; how many were added. */
    fun addEntries(id: String, es: List<Entry?>): Int {
        val add = es.filterNotNull().filter { it.uri.isNotEmpty() }
        val n = edit { now -> add(id.wire(), add.map { it.wire() }, now) }.count.toInt()
        if (n == 0) return 0
        told(id)
        if (id == LIKED_ID) add.forEach { sync?.liked(it.uri, true) } else sync?.added(id, add.map { it.uri })
        return n
    }

    fun removeTrack(id: String, index: Int): Boolean {
        if (index < 0) return false
        val d = edit { remove(id.wire(), index.toUInt(), it) }
        if (!d.ok) return false
        told(id)
        // (taken out of the liked songs is a like taken back; other playlists' removals stay in the app)
        d.likes.forEach { sync?.liked(it.uri, it.on) }
        return true
    }

    fun moveTrack(id: String, from: Int, to: Int): Boolean {
        if (from < 0 || to < 0) return false
        return edit { moveTrack(id.wire(), from.toUInt(), to.toUInt(), it) }.ok.also { if (it) told(id) }
    }

    // ---- Siren 링크 L3: the Drive sync's side (docs/SIREN_LINK_PLAN.md §7)

    /** Every playlist id this phone knows: kept ones and deleted ones. */
    fun syncIds(): Set<String> = synchronized(lock) { file().syncIds().toSet() }

    /** [id] as the sync sees it: the playlist (or null) and when it was deleted (0: never). */
    fun syncState(id: String): Pair<Playlist?, Long> = synchronized(lock) { get(id) to file().droppedAt(id.wire()) }

    /**
     * Another device's change, put together with this phone's ([PlaylistMerge]): [p] replaces the playlist (null: it is
     * deleted, at [droppedAt]). Nothing goes to Spotify or YouTube Music (the device that made the change sent it) and
     * [changed] is not called. A new playlist goes on top, under the liked songs.
     */
    fun applyRemote(id: String, p: Playlist?, droppedAt: Long) = applyRemote(id) { _, _ -> p to droppedAt }

    /**
     * As above, with [f] given what is here now (under the lock: a change made here meanwhile is not lost, [f] puts it
     * together) and returning the playlist and when it was deleted.
     */
    fun applyRemote(id: String, f: (Playlist?, Long) -> Pair<Playlist?, Long>) {
        synchronized(lock) {
            val (cur, at) = syncState(id)
            val (p, droppedAt) = f(cur, at)
            edit { apply(id.wire(), p?.wire(), droppedAt, it) }
        }
    }

    /** Reads the file again (tests). */
    fun resetForTest() = synchronized(lock) { kept = null; file(); Unit }
}
