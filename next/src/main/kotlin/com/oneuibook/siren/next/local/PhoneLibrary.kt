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
import java.util.concurrent.Executor

/**
 * The phone's on-device music (old LocalMusic's library half): one MediaStore query on a background thread, no per-file
 * work. What the pages and the player read of it is [LocalLibrary].
 */
class PhoneLibrary(
    private val app: Context,
    private val io: Executor,
    private val prefs: SharedPreferences,
    /** The songs' rows (tests give their own). */
    private val rows: () -> Cursor? = {
        app.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, COLUMNS, MediaStore.Audio.Media.IS_MUSIC + "!=0", null,
            MediaStore.Audio.Media.DATE_ADDED + " DESC")
    },
    private val permitted: () -> Boolean = { app.checkSelfPermission(permission()) == PackageManager.PERMISSION_GRANTED },
    finder: Executor = io,
    /** The row of one song's file, [FILE] (tests give their own). */
    private val fileRow: (Long) -> Cursor? = { id ->
        app.contentResolver.query(ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id), FILE, null, null, null)
    },
    /** The songs' rows of [SHELF] (tests give their own). */
    private val shelfRows: () -> Cursor? = {
        app.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, SHELF, MediaStore.Audio.Media.IS_MUSIC + "!=0", null, null)
    },
) : LocalLibrary(runCatching { permitted() }.getOrDefault(false), finder) {
    private var loading = false
    private val afterLoad = ArrayList<() -> Unit>()

    override fun hasPermission(): Boolean = runCatching { permitted() }.getOrDefault(false)

    /** Multi-disc albums as one (old pref merge_discs, on unless switched off). */
    override fun mergeDiscs(): Boolean = prefs.getBoolean("merge_discs", true)

    /**
     * Reads the library; calls made while a read is running wait for it instead of starting another. [done] runs on the
     * reading thread once the songs are there (at once without the permission).
     */
    override fun load(done: (() -> Unit)?) {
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

    override fun setNet(l: List<LocalSong>) {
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

    /** What is known of a music server's song ([LocalSong.net]) ([com.oneuibook.siren.next.net.NetMusic]; the app sets it). */
    @Volatile var netFile: ((LocalSong) -> FileFacts?)? = null

    override fun fileOf(song: LocalSong): FileFacts? = runCatching {
        if (song.net != null) netFile?.invoke(song)
        else if (song.ytm != null || !hasPermission()) null
        else fileRow(song.id)?.use { if (it.moveToFirst()) fileFacts(it) else null }
    }.getOrNull()

    override fun readShelves(): Map<String, SongShelf> {
        val out = HashMap<String, SongShelf>()
        if (hasPermission()) shelfRows()?.use { c ->
            while (c.moveToNext()) out["local:" + c.getLong(0)] = SongShelf(words(c, 1), words(c, 2).trimEnd('/'))
        }
        for (t in net) out[t.trackId.value] = SongShelf(folder = netFile?.invoke(t)?.place.orEmpty())
        return out
    }

    /** Held while the phone's and the servers' songs are put together. */
    private val mix = Any()

    /** Reads the library again (the disc-merge setting changed, the permission was given). */
    override fun reload(done: (() -> Unit)?) {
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

    override fun hasCover(albumKey: String): Boolean = LocalArt.coverFile(app.filesDir, albumKey).exists()

    /**
     * [image], a picture the user picked, as the cover of the whole album: every song of it, the player and the
     * notification (old setCover: read at about 1200 a side at most, its centre square, JPEG 92).
     */
    override fun setCover(albumKey: String, image: String, done: (Boolean) -> Unit) = io.execute {
        val ok = runCatching {
            val out = LocalArt.coverFile(app.filesDir, albumKey)
            out.parentFile?.mkdirs()
            val b = android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(app.contentResolver, android.net.Uri.parse(image))) { dec, info, _ ->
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

    /** [jpeg], which came with songs another of the user's devices sent, as the album's cover; the user's own stays. Not on the main thread. */
    fun giveCover(albumKey: String, jpeg: ByteArray) {
        if (hasCover(albumKey)) return
        runCatching { LocalArt.coverFile(app.filesDir, albumKey).run { parentFile?.mkdirs(); writeBytes(jpeg) } }.onSuccess { refreshArt(albumKey) }
    }

    /** Back to the album's own picture. */
    override fun clearCover(albumKey: String) = io.execute {
        runCatching { LocalArt.coverFile(app.filesDir, albumKey).delete() }
        refreshArt(albumKey)
    }

    /** Every song of the album takes its picture key again (old refreshArt: no reading of the files again). */
    private fun refreshArt(albumKey: String) {
        val l = artOf(songs)
        flow.value = flow.value.copy(songs = l)
        l.firstOrNull { it.albumKey == albumKey }?.let { onArt?.invoke(albumKey, it.art) }
    }

    companion object {
        val COLUMNS = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.DATE_ADDED, MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.ALBUM_ARTIST,
        )

        private val FILE = arrayOf(
            MediaStore.Audio.Media.MIME_TYPE, MediaStore.Audio.Media.BITRATE, MediaStore.Audio.Media.SIZE, MediaStore.Audio.Media.RELATIVE_PATH,
            MediaStore.Audio.Media.DATE_ADDED, MediaStore.Audio.Media.YEAR, MediaStore.Audio.Media.GENRE, MediaStore.Audio.Media.COMPOSER,
        )

        private val SHELF = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.GENRE, MediaStore.Audio.Media.RELATIVE_PATH)

        private fun words(cur: Cursor, i: Int) = cur.getString(i)?.trim().orEmpty().takeIf { it != "<unknown>" }.orEmpty()

        /** The row of [FILE] where [cur] stands. */
        fun fileFacts(cur: Cursor): FileFacts = FileFacts(format(words(cur, 0)), cur.getInt(1) / 1000, cur.getLong(2), words(cur, 3).trimEnd('/'),
            cur.getLong(4), cur.getInt(5), words(cur, 6), words(cur, 7))

        /** A file's kind by its type, as the quality line names them. */
        private fun format(mime: String): String = when (val m = mime.substringAfter('/').removePrefix("x-").lowercase(java.util.Locale.ROOT)) {
            "mpeg", "mp3" -> "MP3"
            "aac", "aac-adts", "mp4a-latm" -> "AAC"
            "mp4", "m4a" -> "M4A"
            else -> m.uppercase(java.util.Locale.ROOT)
        }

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
         * Every song with its album's picture key: the user's cover ([cover], by album key) if set, else the MediaStore
         * thumbnail of the album's representative song.
         */
        fun withArt(l: List<LocalSong>, netArt: (String) -> String = { "" }, cover: (String) -> String? = { null }): List<LocalSong> =
            withAlbumArt(l) { r ->
                cover(r.albumKey) ?: (if (r.net != null) netArt(r.albumKey)
                    else ContentUris.withAppendedId(MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI, r.albumId).toString() + "#song=" + r.uri)
            }
    }
}
