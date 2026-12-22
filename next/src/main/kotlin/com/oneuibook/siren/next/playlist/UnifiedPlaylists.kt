package com.oneuibook.siren.next.playlist

import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.browse.YTM_ROW
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmStream
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID

/**
 * Shared playlists ("공용 플레이리스트", old UnifiedPlaylist, PORT_PLAN 3.1–3.2): Spotify songs and songs on this phone in
 * one list, kept in `files/unified_playlists_v1.json` (written to a temporary file, then swapped in). The app's own likes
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

        fun toJson(): JSONObject = JSONObject().put("source", source).put("id", id).put("uri", uri).put("title", title).put("artist", artist)
            .put("album", album).put("art", art).put("artistUri", artistUri).put("albumUri", albumUri).put("isrc", isrc).put("durationMs", durationMs)
            .also { o ->
                if (rid.isNotEmpty()) o.put("rid", rid)
                if (at != 0L) o.put("at", at)
                if (dev.isNotEmpty()) o.put("dev", dev)
                if (oid.isNotEmpty()) o.put("oid", oid).put("ouri", ouri)
            }

        companion object {
            fun fromJson(o: JSONObject?): Entry? {
                if (o == null) return null
                val e = Entry(o.optString("source", SRC_SPOTIFY), o.optString("id", ""), o.optString("uri", ""), o.optString("title", ""),
                    o.optString("artist", ""), o.optString("album", ""), o.optString("art", ""), o.optString("artistUri", ""),
                    o.optString("albumUri", ""), o.optString("isrc", ""), o.optLong("durationMs", 0L),
                    o.optString("rid", ""), o.optLong("at", 0L), o.optString("dev", ""), o.optString("oid", ""), o.optString("ouri", ""))
                if (e.uri.isEmpty()) return null
                // (YouTube Music songs play again since 12-12, from their streams: kept when their video id is whole)
                if (e.source == SRC_YTM || e.uri.startsWith(YTM_URI)) {
                    val v = e.id.ifEmpty { e.uri.removePrefix(YTM_URI) }
                    return if (YtmStream.isVideoId(v)) e.copy(source = SRC_YTM, id = v, uri = YTM_URI + v) else null
                }
                return e
            }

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

        fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("desc", desc).put("cover", cover)
            .put("tracks", JSONArray().also { a -> tracks.forEach { a.put(it.toJson()) } })
            .also { o ->
                if (nameAt != 0L) o.put("nameAt", nameAt)
                if (coverAt != 0L) o.put("coverAt", coverAt)
                if (orderAt != 0L) o.put("orderAt", orderAt).put("orderBy", orderBy)
                if (gone.isNotEmpty()) o.put("gone", JSONObject().also { g -> gone.toSortedMap().forEach { (k, v) -> g.put(k, v) } })
            }

        companion object {
            fun fromJson(o: JSONObject?): Playlist? {
                if (o == null) return null
                val id = o.optString("id", ""); val name = o.optString("name", "")
                if (id.isEmpty() || name.isEmpty()) return null
                val a = o.optJSONArray("tracks")
                val l = ArrayList<Entry>()
                if (a != null) for (i in 0 until a.length()) Entry.fromJson(a.optJSONObject(i))?.let { l += it }
                val gone = HashMap<String, Long>()
                o.optJSONObject("gone")?.let { g -> for (k in g.keys()) gone[k] = g.optLong(k) }
                return Playlist(id, name, o.optString("desc", ""), l, o.optString("cover", ""), o.optLong("nameAt", 0L),
                    o.optLong("coverAt", 0L), o.optLong("orderAt", 0L), o.optString("orderBy", ""), gone)
            }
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
        private const val RID_CHARS = "abcdefghijkmnpqrstuvwxyz23456789"
        private val rnd = java.security.SecureRandom()

        /** A row id: 10 random characters (Siren 링크 L3). */
        fun newRid(): String = String(CharArray(10) { RID_CHARS[rnd.nextInt(RID_CHARS.length)] })

        /** Whether [cover] is a photo kept on this phone (its file is not synced: each device keeps its own). */
        fun isPhotoCover(cover: String): Boolean = cover.startsWith(FILE_KEY) && cover.substringBefore('?').contains("/$COVER_DIR/")

        /** Title or artist without brackets, "feat." parts, " - Remastered" tails, case, spaces and punctuation. */
        fun norm(s: String?): String {
            if (s == null) return ""
            var x = s.lowercase(Locale.ROOT).replace(Regex("[(\\[（【][^)\\]）】]*[)\\]）】]"), " ")
            val dash = x.indexOf(" - ")
            if (dash > 0) x = x.substring(0, dash)
            x = x.replace(Regex("\\b(feat|ft)\\.?\\s.*$"), "")
            val b = StringBuilder()
            for (c in x) if (Character.isLetterOrDigit(c)) b.append(c)
            return b.toString()
        }

        private fun firstArtist(a: String?): String {
            if (a == null) return ""
            return norm(a.split(Regex("\\s*(,|&|;|/|×| x | feat\\.? | ft\\.? |、)\\s*"))[0])
        }

        /** The same song (old sameSong): the same title and first artist, the artists may hold one another. */
        fun sameSong(title1: String?, artist1: String?, title2: String?, artist2: String?): Boolean {
            val t1 = norm(title1); val t2 = norm(title2)
            if (t1.isEmpty() || t1 != t2) return false
            val a1 = firstArtist(artist1); val a2 = firstArtist(artist2)
            if (a1.isEmpty() || a2.isEmpty()) return false
            return a1 == a2 || a1.contains(a2) || a2.contains(a1) || norm(artist1).contains(a2) || norm(artist2).contains(a1)
        }

        /** A same-name song this much longer or shorter is taken as another version (a live take, an edit, a remix). */
        const val NAME_GAP_MS = 15_000L

        /**
         * [found] against [want]: the same ISRC is the same recording; otherwise the same title and first artist, and,
         * when both lengths are known, no more than [NAME_GAP_MS] apart.
         */
        fun match(want: Entry, found: Entry): Match {
            if (want.isrc.isNotEmpty() && want.isrc.equals(found.isrc, ignoreCase = true)) return Match.ISRC
            if (!sameSong(want.title, want.artist, found.title, found.artist)) return Match.NONE
            if (want.durationMs > 0 && found.durationMs > 0 && Math.abs(want.durationMs - found.durationMs) > NAME_GAP_MS) return Match.NONE
            return Match.NAME
        }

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
        fun best(want: Entry, found: List<Entry>): Entry? =
            found.firstOrNull { match(want, it) == Match.ISRC } ?: found.firstOrNull { match(want, it) == Match.NAME }
    }

    private val lock = Any()
    private var cache: MutableList<Playlist>? = null
    /**
     * Playlists deleted here or on another device (id → when), kept so the Drive sync deletes them everywhere (Siren
     * 링크 L3). In the file as `{"id", "gone"}` items, which an older Siren skips (no name).
     */
    private val dropped = HashMap<String, Long>()
    private val _version = MutableStateFlow(0)
    /** Bumped on every change: pages draw again. */
    val version: StateFlow<Int> = _version
    private val _likedIds = MutableStateFlow<Set<TrackId>>(emptySet())
    /** The app's liked songs, as player ids (＋'s ✓, the ✓ in song lists). */
    val likedIds: StateFlow<Set<TrackId>> = _likedIds

    private fun file() = File(dir, FILE_NAME)

    private fun loaded(): MutableList<Playlist> {
        cache?.let { return it }
        val l = ArrayList<Playlist>()
        dropped.clear()
        var named = false
        runCatching {
            val f = file()
            if (f.isFile && f.length() in 1..(8L * 1024 * 1024)) {
                val a = JSONArray(f.readText(StandardCharsets.UTF_8))
                for (i in 0 until a.length()) {
                    val o = a.optJSONObject(i) ?: continue
                    if (o.has("gone") && !o.has("name")) { o.optString("id").takeIf { it.isNotEmpty() }?.let { dropped[it] = o.optLong("gone") }; continue }
                    Playlist.fromJson(o)?.let { p ->
                        // (rows from before the Drive sync get their ids once, and the file is written again)
                        val t = p.tracks.map { e -> if (e.rid.isEmpty()) { named = true; stamp(e) } else e }
                        l += p.copy(cover = checkedCover(p), tracks = t)
                    }
                }
            }
        }
        cache = l
        if (named) save(l, bump = false) else publish(l)
        return l
    }

    private fun publish(l: List<Playlist>) {
        _likedIds.value = l.firstOrNull { it.id == LIKED_ID }?.tracks?.mapNotNull { it.trackId() }?.toSet() ?: emptySet()
    }

    private fun save(l: MutableList<Playlist>, bump: Boolean = true) {
        publish(l)
        if (bump) _version.value++
        runCatching {
            val text = JSONArray().also { a ->
                l.forEach { a.put(it.toJson()) }
                dropped.toSortedMap().forEach { (k, v) -> a.put(JSONObject().put("id", k).put("gone", v)) }
            }.toString()
            val f = file()
            f.parentFile?.mkdirs()
            val tmp = File(f.parentFile, "$FILE_NAME.tmp")
            tmp.writeText(text, StandardCharsets.UTF_8)
            if (!tmp.renameTo(f)) { f.writeText(text, StandardCharsets.UTF_8); tmp.delete() }
        }
    }

    private fun replace(l: MutableList<Playlist>, p: Playlist) { val i = l.indexOfFirst { it.id == p.id }; if (i >= 0) l[i] = p }

    /** A row about to be put in: a fresh row id, when, and (a song on this phone) this device's. */
    private fun stamp(e: Entry): Entry = e.copy(rid = newRid(), at = if (e.at != 0L) e.at else now(),
        dev = if (e.net) "" else if (e.local && e.dev.isEmpty() && e.oid.isEmpty()) device() else e.dev)

    /** [rows] taken out of [p]: written down as gone (row id → now) for the Drive sync. */
    private fun without(p: Playlist, rows: List<Entry>): Playlist {
        if (rows.isEmpty()) return p
        val t = now()
        val ids = rows.map { it.rid }.toSet()
        return p.copy(tracks = p.tracks.filterNot { it.rid in ids }, gone = p.gone + rows.filter { it.rid.isNotEmpty() }.associate { it.rid to t })
    }

    private fun told(id: String) { changed?.invoke(id) }

    fun list(): List<Playlist> = synchronized(lock) { ArrayList(loaded()) }

    fun get(id: String?): Playlist? = if (id == null) null else synchronized(lock) { loaded().firstOrNull { it.id == id } }

    /** A new playlist on top; null without a name. */
    fun create(name: String?, desc: String?): Playlist? {
        if (name.isNullOrBlank()) return null
        return synchronized(lock) {
            val l = loaded()
            val p = Playlist("upl_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12), name.trim(), desc?.trim().orEmpty(), nameAt = now())
            l.add(0, p)
            save(l)
            p
        }.also { told(it.id) }
    }

    fun rename(id: String, name: String?, desc: String?): Boolean {
        if (name.isNullOrBlank()) return false
        return synchronized(lock) {
            val l = loaded()
            val p = l.firstOrNull { it.id == id } ?: return false
            replace(l, p.copy(name = name.trim(), desc = desc?.trim().orEmpty(), nameAt = now()))
            save(l)
            true
        }.also { if (it) told(id) }
    }

    fun delete(id: String): Boolean {
        val gone = synchronized(lock) {
            val l = loaded()
            val i = l.indexOfFirst { it.id == id }
            if (i < 0) return false
            l.removeAt(i)
            dropped[id] = now()
            save(l)
            runCatching { coverFile(id).delete() }
            true
        }
        if (gone) { sync?.deleted(id); told(id) }
        return gone
    }

    // ---- the chosen cover (b83 item 9)

    /** Where [id]'s chosen photo is kept: `covers/<id>.jpg` (ids start "upl_", so no phone album's cover is named so). */
    fun coverFile(id: String): File = File(File(dir, COVER_DIR), "$id.jpg")

    /**
     * A stored [Playlist.cover] as it can be shown: a photo's key points at this folder's [coverFile] again (the files
     * folder may have moved) and is dropped when the file is gone; anything else as it is.
     */
    private fun checkedCover(p: Playlist): String {
        // (a phone album's own cover chosen from the songs is a "file://" key too, but of another file)
        if (!p.cover.startsWith(FILE_KEY) || !p.cover.substringBefore('?').endsWith("/$COVER_DIR/${p.id}.jpg")) return p.cover
        val f = coverFile(p.id)
        if (!f.isFile) return ""
        return FILE_KEY + f.absolutePath + "?v=" + p.cover.substringAfterLast("?v=", "0")
    }

    /**
     * [id]'s cover is one of its songs' pictures ([art] among [Playlist.songCovers]), or the first song's again ([art]
     * ""); a photo chosen before is deleted. False for anything else.
     */
    fun setCover(id: String, art: String): Boolean = synchronized(lock) {
        val l = loaded()
        val p = l.firstOrNull { it.id == id } ?: return false
        if (art.isNotEmpty() && art !in p.songCovers()) return false
        runCatching { coverFile(id).delete() }
        if (p.cover != art) { replace(l, p.copy(cover = art, coverAt = now())); save(l) }
        true
    }.also { if (it) told(id) }

    /**
     * [id]'s cover is the photo just written to [coverFile]. The key changes with every photo ([stamp]), so no picture
     * kept in memory under the last one is shown. False when the file isn't there.
     */
    fun coverFromFile(id: String, stamp: Long = System.currentTimeMillis()): Boolean = synchronized(lock) {
        val l = loaded()
        val p = l.firstOrNull { it.id == id } ?: return false
        val f = coverFile(id)
        if (!f.isFile || f.length() == 0L) return false
        replace(l, p.copy(cover = FILE_KEY + f.absolutePath + "?v=" + stamp, coverAt = now()))
        save(l)
        true
    }.also { if (it) told(id) }

    // ---- likes kept in the app

    /** The liked songs' playlist, made (named [likedName]) when [make] and it is not there. */
    fun liked(make: Boolean): Playlist? = synchronized(lock) {
        val l = loaded()
        l.firstOrNull { it.id == LIKED_ID } ?: if (!make) null else Playlist(LIKED_ID, likedName()).also { l.add(0, it); save(l) }
    }

    private fun same(e: Entry, t: TrackId) = e.trackId() == t

    /** Whether [t] is among the app's liked songs. */
    fun isLiked(t: TrackId?): Boolean {
        if (t == null) return false
        synchronized(lock) { loaded() }
        return t in likedIds.value
    }

    /**
     * Likes [e] in the app (newest first), or takes the like back; returns whether it is liked now. A Spotify song is
     * written down for Spotify too (old 12-02: the app's likes go there, gathered; files on the phone stay here).
     */
    fun toggleLiked(e: Entry?): Boolean {
        val t = e?.trackId() ?: return false
        val sent = ArrayList<Pair<String, Boolean>>()
        val now = synchronized(lock) {
            val l = loaded()
            val p = l.firstOrNull { it.id == LIKED_ID }
            if (p != null && p.tracks.any { same(it, t) }) {
                p.tracks.filter { same(it, t) }.forEach { sent += it.uri to false }
                replace(l, without(p, p.tracks.filter { same(it, t) }))
                save(l)
                false
            } else {
                if (e.uri.isEmpty()) return false
                val base = p ?: Playlist(LIKED_ID, likedName()).also { l.add(0, it) }
                if (p == null) save(l)
                replace(l, base.copy(tracks = listOf(stamp(e)) + base.tracks))
                save(l)
                sent += e.uri to true
                true
            }
        }
        sent.forEach { (u, on) -> sync?.liked(u, on) }
        told(LIKED_ID)
        return now
    }

    /**
     * Spotify's own liked songs taken into the app's likes once (user 12-11: ♡ is the one like, the app's), after the
     * app's own and in Spotify's order; songs already liked here are left as they are. Nothing goes to Spotify (they
     * are liked there already). How many were added.
     */
    fun importLiked(es: List<Entry>): Int = synchronized(lock) {
        val l = loaded()
        val p = l.firstOrNull { it.id == LIKED_ID }
        val have = p?.tracks?.mapNotNull { it.trackId() }?.toMutableSet() ?: mutableSetOf()
        val add = es.filter { it.uri.isNotEmpty() && it.trackId()?.let(have::add) == true }.map { stamp(it) }
        if (add.isEmpty()) return 0
        val base = p ?: Playlist(LIKED_ID, likedName()).also { l.add(0, it) }
        replace(l, base.copy(tracks = base.tracks + add))
        save(l)
        add.size
    }.also { if (it > 0) told(LIKED_ID) }

    fun addEntry(id: String, e: Entry?): Boolean = e != null && addEntries(id, listOf(e)) > 0

    /** Adds several songs at once (one save), e.g. a whole album; how many were added. */
    fun addEntries(id: String, es: List<Entry?>): Int {
        val add = es.filterNotNull().filter { it.uri.isNotEmpty() }
        val n = synchronized(lock) {
            val l = loaded()
            val p = l.firstOrNull { it.id == id } ?: return 0
            if (add.isEmpty()) return 0
            replace(l, p.copy(tracks = p.tracks + add.map { stamp(it) }))
            save(l)
            add.size
        }
        told(id)
        if (id == LIKED_ID) add.forEach { sync?.liked(it.uri, true) } else sync?.added(id, add.map { it.uri })
        return n
    }

    fun removeTrack(id: String, index: Int): Boolean {
        val gone = synchronized(lock) {
            val l = loaded()
            val p = l.firstOrNull { it.id == id } ?: return false
            if (index !in p.tracks.indices) return false
            val g = p.tracks[index]
            replace(l, if (g.rid.isNotEmpty()) without(p, listOf(g)) else p.copy(tracks = p.tracks.filterIndexed { i, _ -> i != index }))
            save(l)
            g
        }
        told(id)
        // (taken out of the liked songs is a like taken back; other playlists' removals stay in the app)
        if (id == LIKED_ID) sync?.liked(gone.uri, false)
        return true
    }

    fun moveTrack(id: String, from: Int, to: Int): Boolean = synchronized(lock) {
        val l = loaded()
        val p = l.firstOrNull { it.id == id } ?: return false
        if (from !in p.tracks.indices || to !in p.tracks.indices || from == to) return false
        val t = p.tracks.toMutableList()
        t.add(to, t.removeAt(from))
        replace(l, p.copy(tracks = t, orderAt = now(), orderBy = device()))
        save(l)
        true
    }.also { if (it) told(id) }

    // ---- Siren 링크 L3: the Drive sync's side (docs/SIREN_LINK_PLAN.md §7)

    /** Every playlist id this phone knows: kept ones and deleted ones. */
    fun syncIds(): Set<String> = synchronized(lock) { loaded().map { it.id }.toSet() + dropped.keys }

    /** [id] as the sync sees it: the playlist (or null) and when it was deleted (0: never). */
    fun syncState(id: String): Pair<Playlist?, Long> = synchronized(lock) { loaded().firstOrNull { it.id == id } to (dropped[id] ?: 0L) }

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
            val l = loaded()
            val (p, droppedAt) = f(l.firstOrNull { it.id == id }, dropped[id] ?: 0L)
            if (droppedAt > 0) dropped[id] = droppedAt else dropped.remove(id)
            val i = l.indexOfFirst { it.id == id }
            if (p == null) {
                if (i >= 0) { l.removeAt(i); runCatching { coverFile(id).delete() } }
            } else {
                val q = if (id == LIKED_ID) p.copy(name = l.getOrNull(i)?.name ?: likedName()) else p
                if (i >= 0) l[i] = q.copy(cover = checkedCover(q))
                else l.add(if (l.firstOrNull()?.id == LIKED_ID && id != LIKED_ID) 1 else 0, q.copy(cover = checkedCover(q)))
            }
            save(l)
        }
    }

    /** Reads the file again (tests). */
    fun resetForTest() = synchronized(lock) { cache = null; loaded(); Unit }
}
