package com.oneuibook.siren.next.local

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.database.Cursor
import android.os.Build
import android.provider.MediaStore
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.core.ffi.PhoneSong
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale
import java.util.concurrent.Executor

/**
 * A song file on the device, as MediaStore lists it (old Player.Track of LocalMusic). [id] is MediaStore's number;
 * [albumKey] groups it ("lalbum:<album id>", or one key for every disc of a merged album); [art] the picture key of
 * its album ([LocalArt]).
 */
data class LocalSong(
    val id: Long, val uri: String, val title: String, val artist: String, val album: String, val albumId: Long,
    val durationMs: Long, val added: Long, val disc: Int, val trackNo: Int,
    val albumKey: String, val albumGroup: String? = null, val art: String = "",
    /**
     * A YouTube Music song played by this phone's player from YouTube's stream (user 12-12 "직접받기"): its video id.
     * Null for a song file. Its [id] is 0, its [uri] "ytm:" + the id (no file, no tags).
     */
    val ytm: String? = null,
    /** A YouTube Music song's album (browse id) and first artist (channel id), "" unknown: the player's album and artist taps. */
    val ytmAlbum: String = "",
    val ytmArtist: String = "",
    /**
     * A song file on one of the user's music servers (docs/NETWORK_SOURCES_PLAN.md): "<server id>.<key>"
     * ([com.oneuibook.siren.next.net.NetSongs]). Null for a file on the phone. Its [id] is 0, its [uri] "net:" + this.
     */
    val net: String? = null,
    /**
     * A music server's song that is on the phone too (same title, artist and length, plan Q7): the lists of every song
     * show the phone's only; its own album stays whole.
     */
    val twin: Boolean = false,
) {
    val trackId: TrackId get() = when {
        ytm != null -> TrackId("ytm:$ytm")
        net != null -> TrackId("local:net.$net")
        else -> TrackId("local:$id")
    }
    /** Played from a stream (YouTube Music) or over the network (a music server), not from a file on the phone. */
    val streamed: Boolean get() = ytm != null || net != null
    val artistKey: String get() = ARTIST_PREFIX + artist

    /** The player's track for it. */
    fun track(): Track = Track(trackId, title, artist, albumGroup ?: album, durationMs, art.ifEmpty { null }, albumId = ytmAlbum, artistId = ytmArtist)

    internal fun core() = PhoneSong(id, uri, title, artist, album, albumId, durationMs, added, disc, trackNo, albumKey, albumGroup, art, ytm, ytmAlbum, ytmArtist, net)

    companion object {
        internal fun of(s: PhoneSong) = LocalSong(s.id, s.uri, s.title, s.artist, s.album, s.albumId, s.durationMs, s.added, s.disc, s.trackNo, s.albumKey,
            s.albumGroup, s.art, s.ytm, s.ytmAlbum, s.ytmArtist, s.net)

        const val ARTIST_PREFIX = "lartist:"

        /** A YouTube Music song to play from its stream ([ytm]). */
        fun ofYtm(videoId: String, title: String, artist: String, album: String, durationMs: Long, art: String,
                  albumId: String = "", artistId: String = ""): LocalSong =
            LocalSong(0, "ytm:$videoId", title, artist, album, 0, durationMs, 0, 0, 0, "", null, art, videoId, albumId, artistId)

        /** A YouTube Music row's song (search, pages, up-next), with its album and artist pages. */
        fun ofYtm(it: com.oneuibook.siren.next.ytm.YtmItem): LocalSong {
            // (b97: what YouTube Music says the row is, for the self test: a song's audio, a music video or an upload)
            com.oneuibook.siren.next.ytm.YtmStream.noteType(it.id, it.videoType)
            return ofYtm(it.id, it.title, it.artist.ifEmpty { it.subtitle }, it.album, it.durationMs, it.thumb, it.albumId, it.artistId)
        }
    }
}

/**
 * On-device music (old LocalMusic's library half): one MediaStore query on a background thread, no per-file work. The
 * songs come newest first; albums and artists are groups of them.
 */
class LocalLibrary(
    private val app: Context,
    private val io: Executor,
    private val prefs: SharedPreferences,
    /** The songs' rows (tests give their own). */
    private val rows: () -> Cursor? = {
        app.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, COLUMNS, MediaStore.Audio.Media.IS_MUSIC + "!=0", null,
            MediaStore.Audio.Media.DATE_ADDED + " DESC")
    },
    private val permitted: () -> Boolean = { app.checkSelfPermission(permission()) == PackageManager.PERMISSION_GRANTED },
    /** Where [find] looks (the app's: a thread of its own, so nothing being read or fetched on [io] is before it). */
    finder: Executor = io,
) {
    /** [permitted]: the files may be read; [loaded]: they were read ([songs] may still be empty). */
    data class State(val permitted: Boolean = false, val loaded: Boolean = false, val songs: List<LocalSong> = emptyList())

    private val flow = MutableStateFlow(State(permitted = runCatching { permitted() }.getOrDefault(false)))
    val state: StateFlow<State> = flow
    val songs: List<LocalSong> get() = flow.value.songs

    /** What [find] found last: the songs it looked in, the term, the rows. */
    private class Found(val songs: List<LocalSong>, val q: String, val rows: List<BrowseItem>)
    @Volatile private var last: Found? = null
    private val finding = finder.asCoroutineDispatcher()

    /** What [find] found last, when that was [q] in [songs]. */
    fun found(songs: List<LocalSong>, q: String): List<BrowseItem>? = last?.takeIf { it.songs === songs && it.q == q }?.rows

    /** The rows of [songs] with [q] in them ([search]), off the caller's thread; one whose caller has gone is not looked for. */
    suspend fun find(songs: List<LocalSong>, q: String): List<BrowseItem> =
        found(songs, q) ?: withContext(finding) { search(songs, q).map(::item).also { last = Found(songs, q, it) } }

    private var loading = false
    private val afterLoad = ArrayList<() -> Unit>()

    fun hasPermission(): Boolean = runCatching { permitted() }.getOrDefault(false)

    /** Multi-disc albums as one (old pref merge_discs, on unless switched off). */
    fun mergeDiscs(): Boolean = prefs.getBoolean("merge_discs", true)

    /**
     * Reads the library; calls made while a read is running wait for it instead of starting another. [done] runs on the
     * reading thread once the songs are there (at once without the permission).
     */
    fun load(done: (() -> Unit)? = null) {
        if (!hasPermission()) {
            // (a music server's songs need no permission: they show without the phone's)
            val n = net
            flow.value = if (n.isEmpty()) flow.value.copy(permitted = false) else flow.value.copy(permitted = false, songs = artOf(n))
            done?.invoke(); return
        }
        synchronized(afterLoad) {
            if (done != null) afterLoad += done
            if (loading) return
            loading = true
        }
        flow.value = flow.value.copy(permitted = true)
        io.execute {
            val unknown = runCatching { app.getString(R.string.unknown_artist) }.getOrDefault("?")
            val l = runCatching { rows()?.use { read(it, unknown, mergeDiscs()) } }.getOrNull() ?: emptyList()
            synchronized(mix) {
                media = l
                flow.value = State(permitted = true, loaded = true, songs = artOf(both(l, net)))
            }
            val cbs = synchronized(afterLoad) { loading = false; ArrayList(afterLoad).also { afterLoad.clear() } }
            cbs.forEach { runCatching { it() } }
        }
    }

    /** The phone's files as last read (MediaStore), without the servers' songs. */
    @Volatile private var media: List<LocalSong> = emptyList()

    /** The music servers' songs ([com.oneuibook.siren.next.net.NetMusic], docs/NETWORK_SOURCES_PLAN.md 4.3). */
    @Volatile private var net: List<LocalSong> = emptyList()

    /**
     * The music servers' songs are now [l] (a scan found more, a server was added or taken away): they join the phone's
     * in [songs], newest first.
     */
    fun setNet(l: List<LocalSong>) {
        // (kept at once: a read of the phone's files started after this call has them)
        synchronized(mix) { net = l }
        io.execute { synchronized(mix) {
            if (net !== l) return@execute
            val s = flow.value
            flow.value = s.copy(songs = artOf(if (s.permitted && s.loaded) both(media, l) else if (s.permitted) s.songs else l))
        } }
    }

    /** Told when the library is read again ([reload]): the app makes the servers' songs again. */
    @Volatile var onReload: (() -> Unit)? = null

    /** Held while the phone's and the servers' songs are put together. */
    private val mix = Any()

    /** Reads the library again (the disc-merge setting changed, the permission was given). */
    fun reload(done: (() -> Unit)? = null) {
        flow.value = flow.value.copy(loaded = false)
        // (the servers' songs are put together again too: the disc-merge setting groups them as well)
        onReload?.invoke()
        load(done)
    }

    /**
     * Every song with its album's picture key: the cover the user gave the album in "커버 편집" ([myCover], 3.6.0 item
     * 3), then the one of the old "커버 변경" ([coverKey]), then MediaStore's.
     */
    private fun artOf(l: List<LocalSong>): List<LocalSong> {
        val mine = myCover
        val by = if (mine == null) emptyMap() else l.groupBy { it.albumKey }
        return withArt(l, netArt = { k -> com.oneuibook.siren.next.net.NetArt.key(app.filesDir, k) }) { k -> mine?.invoke(k, by[k].orEmpty()) ?: coverKey(k) }
    }

    /**
     * 3.6.0 item 3: the cover the user gave an album in "커버 편집" (an art key), by its key and its songs; null: none.
     * The app sets it ([com.oneuibook.siren.next.art.MyMotionStore.localCover]).
     */
    @Volatile var myCover: ((String, List<LocalSong>) -> String?)? = null

    /**
     * The user's covers changed (3.6.0 item 3: one given or taken off in "커버 편집"): every album takes its picture key
     * again, and each one whose key changed is told ([onArt]). Not on the main thread; no file is read again.
     */
    fun remakeArt() = io.execute {
        val before = songs
        if (before.isEmpty()) return@execute
        val l = artOf(before)
        val was = before.associate { it.albumKey to it.art }
        val now = l.associate { it.albumKey to it.art }
        if (now == was) return@execute
        flow.value = flow.value.copy(songs = l)
        for ((k, a) in now) if (was[k] != a) onArt?.invoke(k, a)
    }

    /** Where the user's own cover for an album is kept (old coverFile), as an art key when it is there. */
    private fun coverKey(albumKey: String): String? {
        val f = LocalArt.coverFile(app.filesDir, albumKey)
        return if (f.exists()) "file://" + f.absolutePath + "?v=" + f.lastModified() else null
    }

    /** Called with (album key, its picture key now) when an album's cover changes; not on the main thread. */
    var onArt: ((String, String) -> Unit)? = null

    fun hasCover(albumKey: String): Boolean = LocalArt.coverFile(app.filesDir, albumKey).exists()

    /**
     * [image], a picture the user picked, as the cover of the whole album: every song of it, the player and the
     * notification (old setCover: read at about 1200 a side at most, its centre square, JPEG 92).
     */
    fun setCover(albumKey: String, image: android.net.Uri, done: (Boolean) -> Unit = {}) = io.execute {
        val ok = runCatching {
            val out = LocalArt.coverFile(app.filesDir, albumKey)
            out.parentFile?.mkdirs()
            val b = android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(app.contentResolver, image)) { dec, info, _ ->
                val max = maxOf(info.size.width, info.size.height)
                if (max > 1200) dec.setTargetSampleSize(maxOf(1, max / 1200))
                dec.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            }
            val side = minOf(b.width, b.height)
            val sq = android.graphics.Bitmap.createBitmap(b, (b.width - side) / 2, (b.height - side) / 2, side, side)
            java.io.FileOutputStream(out).use { sq.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, it) }
            true
        }.getOrDefault(false)
        if (ok) refreshArt(albumKey)
        done(ok)
    }

    /** Back to the album's own picture. */
    fun clearCover(albumKey: String) = io.execute {
        runCatching { LocalArt.coverFile(app.filesDir, albumKey).delete() }
        refreshArt(albumKey)
    }

    /** Every song of the album takes its picture key again (old refreshArt: no reading of the files again). */
    private fun refreshArt(albumKey: String) {
        val l = artOf(songs)
        flow.value = flow.value.copy(songs = l)
        l.firstOrNull { it.albumKey == albumKey }?.let { onArt?.invoke(albumKey, it.art) }
    }

    /** The songs' album keys by song id, made again when the songs change. */
    @Volatile private var albumIds: Pair<List<LocalSong>, Map<String, String>>? = null

    /**
     * 3.6.0 item 3: the album key ([LocalSong.albumKey]) of the song file [id] ("local:<number>"); null: not a song file
     * on the device, or not read yet.
     */
    fun albumKeyOf(id: TrackId): String? {
        if (!id.value.startsWith("local:")) return null
        val l = songs
        val m = albumIds?.takeIf { it.first === l }?.second
            ?: l.filter { it.ytm == null && isAlbumKey(it.albumKey) }.associate { it.trackId.value to it.albumKey }.also { albumIds = l to it }
        return m[id.value]
    }

    /** Songs by album ([LocalSong.albumKey]) or by artist ([LocalSong.artistKey]), newest first as the songs are. */
    fun group(byAlbum: Boolean): Map<String, List<LocalSong>> = group(songs, byAlbum)

    fun tracksFor(key: String): List<LocalSong> = songs.filter { it.albumKey == key || it.artistKey == key }

    fun byId(): Map<String, LocalSong> = songs.associateBy { it.trackId.value }

    companion object {
        val COLUMNS = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.DATE_ADDED, MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.ALBUM_ARTIST,
        )

        fun permission(): String = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

        /** The rows of [COLUMNS] as songs, without their pictures yet. */
        fun read(cur: Cursor, unknownArtist: String, merge: Boolean): List<LocalSong> {
            val l = ArrayList<LocalSong>()
            while (cur.moveToNext()) {
                val id = cur.getLong(0)
                val ar = cur.getString(2)
                val album = cur.getString(3) ?: ""
                val albumId = cur.getLong(4)
                val tr = if (cur.isNull(7)) 0 else cur.getInt(7)
                // (MediaStore packs disc × 1000 + track)
                val key = keyAlbum(album, albumId, if (tr >= 1000) tr / 1000 else 0, if (cur.isNull(8)) null else cur.getString(8), merge)
                l += LocalSong(
                    id = id, uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString(),
                    title = cur.getString(1) ?: "?", artist = if (ar == null || ar == "<unknown>") unknownArtist else ar,
                    album = album, albumId = albumId, durationMs = cur.getLong(5), added = cur.getLong(6),
                    disc = key.disc, trackNo = tr % 1000, albumKey = key.key, albumGroup = key.group,
                )
            }
            return l
        }

        /**
         * Trailing disc marker: "Disc 2", "Disk2", "CD 1", "디스크 2", "Disc II", optionally in () [] or after a dash /
         * colon. Group 1 = the album name without it, group 2 = the number (digits or I–X). (old LocalMusic.DISC)
         */
        val DISC = Regex(
            "^(.*?)[\\s\\-–—:_,]*[\\(\\[]?\\s*(?:disc|disk|cd|디스크)\\s*[\\.#]?\\s*(\\d{1,2}|[ivx]{1,4})\\s*[\\)\\]]?\\s*$", RegexOption.IGNORE_CASE)

        /** (base name, disc number) if the album name ends in a disc marker, else null. */
        fun splitDisc(album: String?): Pair<String, Int>? {
            val m = DISC.matchEntire((album ?: return null).trim()) ?: return null
            val base = m.groupValues[1].trim()
            if (base.isEmpty()) return null
            val n = m.groupValues[2]
            val disc = if (n.all { it.isDigit() }) n.toInt() else roman(n.uppercase(Locale.ROOT))
            return if (disc <= 0) null else base to disc
        }

        fun roman(s: String): Int {
            var total = 0
            var prev = 0
            for (ch in s.reversed()) {
                val v = when (ch) { 'I' -> 1; 'V' -> 5; 'X' -> 10; else -> 0 }
                if (v < prev) total -= v else { total += v; prev = v }
            }
            return total
        }

        class AlbumKey(val key: String, val group: String?, val disc: Int)

        /**
         * Album key used for grouping. Plain albums: "lalbum:<MediaStore id>". Disc albums (merging on): one key for the
         * base name + album artist, so every disc lands in the same album; the disc number fills in if the tags lack it.
         */
        fun keyAlbum(album: String, albumId: Long, disc: Int, albumArtist: String?, merge: Boolean): AlbumKey {
            val d = (if (merge) splitDisc(album) else null) ?: return AlbumKey("lalbum:$albumId", null, disc)
            val who = if (albumArtist.isNullOrEmpty() || albumArtist == "<unknown>") "" else albumArtist
            return AlbumKey("lalbumx:" + d.first.lowercase(Locale.ROOT) + "\u0001" + who.lowercase(Locale.ROOT), d.first, if (disc == 0) d.second else disc)
        }

        /** Where a song stands in its album: first disc, first track first; songs without a number last. */
        fun order(t: LocalSong): Long = t.disc * 10000L + (if (t.trackNo == 0) 9999 else t.trackNo)

        /**
         * Every song with its album's picture key: the user's cover ([cover], by album key) if set, else the MediaStore
         * thumbnail of the album's representative song (first disc, first track): one key, decoded once, shared by every
         * song of the album, all discs included.
         */
        fun withArt(l: List<LocalSong>, netArt: (String) -> String = { "" }, cover: (String) -> String? = { null }): List<LocalSong> {
            val reps = HashMap<String, LocalSong>()
            for (t in l) { val r = reps[t.albumKey]; if (r == null || order(t) < order(r)) reps[t.albumKey] = t }
            val keys = HashMap<String, String>()
            return l.map { t ->
                t.copy(art = keys.getOrPut(t.albumKey) {
                    val r = reps[t.albumKey] ?: t
                    cover(t.albumKey) ?: (if (r.net != null) netArt(t.albumKey)
                        else ContentUris.withAppendedId(MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI, r.albumId).toString() + "#song=" + r.uri)
                })
            }
        }

        /** The phone's songs and the servers' together, newest first (the phone's first when as new). */
        fun both(media: List<LocalSong>, net: List<LocalSong>): List<LocalSong> =
            if (net.isEmpty()) media else (media + twins(media, net)).sortedByDescending { it.added }

        /** [net] with those marked that are among [media] too ([LocalSong.twin]). */
        fun twins(media: List<LocalSong>, net: List<LocalSong>): List<LocalSong> {
            if (media.isEmpty()) return net
            fun key(t: LocalSong) = t.title.trim().lowercase(Locale.ROOT) + "\u0001" + t.artist.trim().lowercase(Locale.ROOT)
            val here = HashMap<String, MutableList<Long>>()
            for (t in media) if (t.durationMs > 0) here.getOrPut(key(t)) { ArrayList(1) } += t.durationMs
            return net.map { t ->
                val twin = t.durationMs > 0 && here[key(t)]?.any { kotlin.math.abs(it - t.durationMs) <= TWIN_MS } == true
                if (twin == t.twin) t else t.copy(twin = twin)
            }
        }

        /** The same recording in another file format is this much longer or shorter at the most. */
        const val TWIN_MS = 2000L

        /** Which songs a list shows (plan 10): all (one that is on the phone and on a server once), the phone's, the servers'. */
        const val SHOW = "net_show"
        const val SHOW_ALL = "all"
        const val SHOW_PHONE = "phone"
        const val SHOW_NET = "net"
        fun shown(songs: List<LocalSong>, show: String = SHOW_ALL): List<LocalSong> = when (show) {
            SHOW_PHONE -> songs.filter { it.net == null }
            SHOW_NET -> songs.filter { it.net != null }
            else -> if (songs.none { it.twin }) songs else songs.filter { !it.twin }
        }

        fun group(songs: List<LocalSong>, byAlbum: Boolean): Map<String, List<LocalSong>> {
            val m = LinkedHashMap<String, MutableList<LocalSong>>()
            for (t in songs) m.getOrPut(if (byAlbum) t.albumKey else t.artistKey) { ArrayList() } += t
            return m
        }

        const val TYPE_TRACK = "ltrack"
        const val TYPE_ALBUM = "lalbum"
        const val TYPE_ARTIST = "lartist"

        fun isLocal(it: BrowseItem): Boolean = it.type == TYPE_TRACK || it.type == TYPE_ALBUM || it.type == TYPE_ARTIST
        fun isAlbumKey(key: String): Boolean = key.startsWith("lalbum")

        fun item(t: LocalSong): BrowseItem = BrowseItem(TYPE_TRACK, t.trackId.value, t.uri, t.title, t.artist, t.art.ifEmpty { null },
            durationMs = t.durationMs, albumUri = t.albumKey, albumName = t.albumGroup ?: t.album, trackNumber = t.trackNo,
            artistUri = t.artistKey, artistName = t.artist)

        fun groupItem(key: String, l: List<LocalSong>, album: Boolean): BrowseItem {
            val f = l.first()
            return BrowseItem(if (album) TYPE_ALBUM else TYPE_ARTIST, key, key,
                if (album) (f.albumGroup ?: f.album.ifEmpty { f.title }) else f.artist, if (album) f.artist else "", f.art.ifEmpty { null },
                bigImage = f.art.ifEmpty { null }, count = l.size)
        }

        /** Songs whose title, artist or album has [q] in it (old localSearch). */
        fun search(songs: List<LocalSong>, q: String): List<LocalSong> {
            val s = q.lowercase(Locale.ROOT)
            return songs.filter { !it.twin && (it.title.lowercase(Locale.ROOT).contains(s) || it.artist.lowercase(Locale.ROOT).contains(s) || it.album.lowercase(Locale.ROOT).contains(s)) }
        }

        /** The sorts of a list page: an album's "track" (its default), else "added" first (old LocalListPage.sorted). */
        fun sorted(l: List<LocalSong>, sort: String, col: Comparator<in String> = Collator.getInstance()): List<LocalSong> = when (sort) {
            "track" -> l.sortedWith { a, b ->
                if (a.disc != b.disc) a.disc.compareTo(b.disc)
                else {
                    // (songs without a number go after the numbered ones, by title)
                    val ta = if (a.trackNo == 0) Int.MAX_VALUE else a.trackNo
                    val tb = if (b.trackNo == 0) Int.MAX_VALUE else b.trackNo
                    if (ta != tb) ta.compareTo(tb) else col.compare(a.title, b.title)
                }
            }
            "title" -> l.sortedWith { a, b -> col.compare(a.title, b.title) }
            "artist" -> l.sortedWith { a, b -> col.compare(a.artist, b.artist) }
            "duration" -> l.sortedBy { it.durationMs }
            else -> l.sortedByDescending { it.added }
        }
    }
}
