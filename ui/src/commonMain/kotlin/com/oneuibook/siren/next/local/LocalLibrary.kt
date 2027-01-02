package com.oneuibook.siren.next.local

import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.SongName
import com.oneuibook.siren.next.browse.SongTerm
import com.oneuibook.siren.next.core.ffi.albumDisc
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale
import java.util.concurrent.Executor

/** What a song's file says of it, for the song info; "" or 0: not known. [added]: s since 1970. */
data class FileFacts(
    val format: String = "", val kbps: Int = 0, val bytes: Long = 0, val place: String = "", val added: Long = 0,
    val year: Int = 0, val genre: String = "", val composer: String = "",
)

/** What explore puts a song under: its genre and the folder its file is in ("Music/Vaundy"; a music server's name); "": not known. */
data class SongShelf(val genre: String = "", val folder: String = "")

/**
 * On-device music (old LocalMusic's library half) as the pages and the player see it: the songs, newest first, and the
 * rules that make albums, artists and lists of them. Where the songs come from is each app's own (the phone's
 * MediaStore, local/PhoneLibrary; the PC's folders).
 */
abstract class LocalLibrary(
    permitted: Boolean,
    /** Where [find] looks (the app's: a thread of its own, so nothing being read or fetched for the library is before it). */
    finder: Executor,
) {
    /** [permitted]: the files may be read; [loaded]: they were read ([songs] may still be empty). */
    data class State(val permitted: Boolean = false, val loaded: Boolean = false, val songs: List<LocalSong> = emptyList())

    protected val flow = MutableStateFlow(State(permitted = permitted))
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

    /** Whether the songs may be read (Android's permission; a PC asks for none). */
    abstract fun hasPermission(): Boolean

    /** Reads the songs, then runs [done] on the reading thread (at once without the permission). */
    abstract fun load(done: (() -> Unit)? = null)

    /** Reads them again (a setting that groups them changed, the permission was given). */
    abstract fun reload(done: (() -> Unit)? = null)

    /** Whether the user gave the album a cover of their own. */
    abstract fun hasCover(albumKey: String): Boolean

    /** The picture at [image] (its address, as the picker gives it) as the cover of the whole album. */
    abstract fun setCover(albumKey: String, image: String, done: (Boolean) -> Unit = {})

    /** Back to the album's own picture. */
    abstract fun clearCover(albumKey: String)

    /** Whether the discs of an album stand together as one (the servers' songs are grouped the same way). */
    open fun mergeDiscs(): Boolean = true

    /** The music servers' songs are now [l] ([com.oneuibook.siren.next.net.NetMusic]): they join this device's own in [songs], newest first. */
    abstract fun setNet(l: List<LocalSong>)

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

    /** The songs by their track ids, made again when the songs change (the queue asks for some fifty songs one by one at a tap, on the main thread). */
    @Volatile private var ids: Pair<List<LocalSong>, Map<String, LocalSong>>? = null

    fun byId(): Map<String, LocalSong> {
        val l = songs
        return ids?.takeIf { it.first === l }?.second ?: l.associateBy { it.trackId.value }.also { ids = l to it }
    }

    /** The songs of the user's other devices played here from there, by their track ids ([com.oneuibook.siren.next.link.LentSongs]; the app sets it). They are in no list. */
    @Volatile var lent: (String) -> LocalSong? = { null }

    /** The song of the track [id], of this library or lent by another device; the PC also knows those opened by themselves, which are in no list. */
    open fun song(id: String): LocalSong? = byId()[id] ?: lent(id)

    /** [song]'s file, asked for one song at a time (a worker thread); null when nothing is known of it. */
    open fun fileOf(song: LocalSong): FileFacts? = null

    /** What is done to [song]'s level as it plays now, in dB (ReplayGain); null: nothing is, or it has no tags. A worker thread. */
    @Volatile var gain: ((LocalSong) -> Float?)? = null
    fun gainOf(song: LocalSong): Float? = runCatching { gain?.invoke(song) }.getOrNull()

    /** Every song's genre and folder by its track id, read in one go: [shelves] asks. */
    protected open fun readShelves(): Map<String, SongShelf> = emptyMap()

    @Volatile private var shelved: Pair<List<LocalSong>, Map<String, SongShelf>>? = null

    /** The genres and folders of the songs as they are now, when they were read already. */
    fun shelvesNow(): Map<String, SongShelf>? = shelved?.takeIf { it.first === songs }?.second

    /** The genres and folders of the songs, read once until the songs change (a worker thread). */
    fun shelves(): Map<String, SongShelf> = shelvesNow() ?: songs.let { l -> runCatching { readShelves() }.getOrDefault(emptyMap()).also { shelved = l to it } }

    companion object {
        /** (base name, disc number) if the album name ends in a disc marker ("Best (Disc 2)", "Best - CD1", "앨범 디스크 2"), else null. */
        fun splitDisc(album: String?): Pair<String, Int>? = album?.let { albumDisc(it.wire()) }?.let { it.album to it.disc }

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
         * Every song with its album's picture key, [art] of the album's representative song (first disc, first track): one
         * key, decoded once, shared by every song of the album, all discs included.
         */
        fun withAlbumArt(l: List<LocalSong>, art: (LocalSong) -> String): List<LocalSong> {
            val reps = HashMap<String, LocalSong>()
            for (t in l) { val r = reps[t.albumKey]; if (r == null || order(t) < order(r)) reps[t.albumKey] = t }
            val keys = HashMap<String, String>()
            return l.map { t -> t.copy(art = keys.getOrPut(t.albumKey) { art(reps[t.albumKey] ?: t) }) }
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
            SHOW_PHONE -> songs.filter { it.server == null }
            SHOW_NET -> songs.filter { it.server != null }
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
            // (a song on another device has no page here)
            artistUri = if (t.lender == null) t.artistKey else "", artistName = t.artist, added = t.added * 1000)

        fun groupItem(key: String, l: List<LocalSong>, album: Boolean): BrowseItem {
            val f = l.first()
            return BrowseItem(if (album) TYPE_ALBUM else TYPE_ARTIST, key, key,
                if (album) (f.albumGroup ?: f.album.ifEmpty { f.title }) else f.artist, if (album) f.artist else "", f.art.ifEmpty { null },
                bigImage = f.art.ifEmpty { null }, count = l.size)
        }

        /** The last songs looked in, their names read once: a letter typed looks in the same ones. */
        @Volatile private var read: Pair<List<LocalSong>, List<SongName>>? = null

        /**
         * Songs [q] names, the best fit first, then as they stand in [songs] (the newest first): by title and artist as the
         * likes are found ([SongName]: words in any order, spaces or none), then whatever has [q] in its title, artist or
         * album just as typed (old localSearch).
         */
        fun search(songs: List<LocalSong>, q: String): List<LocalSong> {
            val s = q.lowercase(Locale.ROOT)
            val term = SongTerm.of(q)
            val names = read?.takeIf { it.first === songs }?.second ?: songs.map { SongName(it.title, it.artist) }.also { read = songs to it }
            fun rank(i: Int, t: LocalSong): Int? = term?.let(names[i]::rank)
                ?: LAST.takeIf { t.title.lowercase(Locale.ROOT).contains(s) || t.artist.lowercase(Locale.ROOT).contains(s) || t.album.lowercase(Locale.ROOT).contains(s) }
            return songs.withIndex().mapNotNull { (i, t) -> if (t.twin) null else rank(i, t)?.let { it to t } }.sortedBy { it.first }.map { it.second }
        }
        private const val LAST = 9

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
