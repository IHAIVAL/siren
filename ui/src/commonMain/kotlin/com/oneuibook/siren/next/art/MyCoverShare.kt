package com.oneuibook.siren.next.art

import com.oneuibook.siren.next.browse.ArtistArt
import com.oneuibook.siren.next.core.ffi.Cover
import com.oneuibook.siren.next.core.ffi.CoverCrop
import com.oneuibook.siren.next.core.ffi.CoverPhoto
import com.oneuibook.siren.next.core.ffi.GivenCover
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.local.LocalSong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import kotlin.math.roundToInt

/**
 * C7 (docs/CUSTOM_MOTION_PLAN.md; user card 12-19 18:47 KST): the user's own covers ([MyMotionStore]) kept the same on the
 * user's devices over Siren 링크. The core says when and fetches the files (core/siren-link, share/covers.rs and files.rs);
 * here is what a cover is on this device: what it has, by keys every device understands, and what comes from another.
 *
 *  - A cover given on another device shows once all its files are here and passed what a picked one must ([MyMotionGate],
 *    [MyCoverGate]); until then the old one stays. One taken off goes at once.
 *  - An album of files on the device goes by its name and most of its songs' artist: its own key ([Keys.local]) is this
 *    device's number of it. A song file goes by its name (its bind has that beside its id).
 *  - The photo a crop is of comes last: it is only for cropping again.
 *
 * All but [portable] from the link's thread. [songs]: the song files here, none while they are not read.
 */
class MyCoverShare(private val store: MyMotionStore, private val songs: () -> List<LocalSong>) {
    /** Covers given on another device: still coming, without room here, and not shown here because they can't be played. */
    data class Waiting(val coming: Int = 0, val full: Int = 0, val refused: Int = 0)

    private val flow = MutableStateFlow(Waiting())
    val waiting: StateFlow<Waiting> = flow

    private val record get() = store.record
    private val dir get() = File(store.dir, DIR)

    fun keys(): List<String> = record.keys().mapNotNull { portable(it) }.distinct()

    /** What [key] has here, or that it was taken off; null: nothing of it is known. */
    fun cover(key: String): Cover? = own(key).mapNotNull { of(it) }.maxByOrNull { it.at }

    private fun of(key: String): Cover? {
        record.coming(key)?.let { return cover(key, it.bind, it.bytes, it.pic) }
        record.bind(key)?.takeIf { store.kept(it.clip) }?.let { b ->
            val pic = record.pic(b.clip)
            return cover(key, b, pic?.bytes ?: record.clip(b.clip)?.bytes ?: 0L, pic)
        }
        return record.gone(key)?.let { Cover(it, null, emptyList()) }
    }

    private fun cover(key: String, b: MyMotionRecord.Bind, bytes: Long, pic: MyMotionRecord.PicRec?): Cover {
        val photo = pic?.let { CoverPhoto(it.shape.key, it.src, crop(it.box), it.alt?.let { n -> crop(n.copy(sq = 0.5f)) }) }
        return Cover(b.at, GivenCover(b.clip, b.label.wire(), b.ms, bytes, photo), record.artsOf(key).map { it.wire() })
    }

    /** [c] is what [key] has from now on; false: no such song or album here (or a cover of a newer Siren's making). */
    fun put(key: String, c: Cover): Boolean {
        val keys = own(key)
        val g = c.given
        val pic = g?.photo?.let { p ->
            MyMotionRecord.PicRec(MyCoverGate.Shape.of(p.shape) ?: return false, 0, 0, p.src, box(p.crop), g.bytes, c.at, p.narrow?.let { box(it).copy(sq = 0.5f) })
        }
        if (keys.isEmpty()) return false
        synchronized(store) {
            for (k in keys) {
                if (g == null) { forgetFile(k); store.drop(k, c.at); continue }
                val b = MyMotionRecord.Bind(g.id, c.at, g.label, g.ms)
                if (store.kept(g.id)) {
                    // (the same crop made here of another copy of the photo: from now on of the one every device has)
                    if (pic != null) record.pic(g.id)?.takeIf { it.src != pic.src || it.box != pic.box || it.alt != pic.alt }?.let {
                        record.putPic(g.id, it.copy(src = pic.src, box = pic.box, alt = pic.alt))
                    }
                    forgetFile(k); store.bind(k, b)
                } else record.putComing(k, MyMotionRecord.Coming(b, g.bytes, pic))
                c.pictures.forEach { record.putArt(it, k) }
            }
        }
        store.changedNow()
        count()
        return true
    }

    /** A song's cover changed on another device, by its name [key]: the file of that song here goes with it. */
    private fun forgetFile(key: String) { if (key.startsWith("n:")) store.twins(key).filter { portable(it) == null }.forEach { record.forget(it) } }

    /** The files to fetch: of the newest cover first, then the photos to crop again from. */
    fun wanted(): List<String> {
        val room = room()
        count(room)
        val coming = record.coming().map { it.second }.filter { !it.refused && it.bytes <= room }.sortedByDescending { it.bind.at }
        val files = coming.flatMap { files(it) }.filter { !File(dir, it).isFile }
        val photos = record.picIds().mapNotNull { record.pic(it)?.src }.filter { !store.srcFile(it).isFile }.map { it + MyMotionStore.SRC_END }
        return (files + photos).distinct()
    }

    private fun room() = MyMotionGate.TOTAL_CAP - store.bytes() - store.photoBytes()

    private fun files(c: MyMotionRecord.Coming): List<String> {
        val id = c.bind.clip
        val pic = c.pic ?: return listOf("$id.mp4")
        return listOfNotNull(store.photoFile(id).name, store.squareFile(id).name.takeIf { pic.shape != MyCoverGate.Shape.SQUARE },
            store.narrowFile(id).name.takeIf { pic.alt != null })
    }

    /** The file [name] of a cover that is on this device; null: there is none. */
    fun file(name: String): File? {
        val id = name.removePrefix(MyMotionStore.PHOTO_PREFIX).substringBefore('.').substringBefore('_')
        val files = when {
            record.clip(id) != null -> listOf(File(store.dir, "$id.mp4"))
            record.pic(id) != null -> listOf(store.photoFile(id), store.squareFile(id), store.narrowFile(id))
            record.picIds().any { record.pic(it)?.src == id } -> listOf(store.srcFile(id))
            else -> emptyList()
        }
        return files.firstOrNull { it.name == name && it.isFile }
    }

    /** The missing file [name] came, whole, at [file]. */
    fun came(name: String, file: File) {
        if (name.endsWith(MyMotionStore.SRC_END)) {
            val src = name.removeSuffix(MyMotionStore.SRC_END)
            if (MyCoverIo.size(file) != null) synchronized(store) {
                if (record.picIds().any { record.pic(it)?.src == src }) file.renameTo(store.srcFile(src))
            }
            return
        }
        dir.mkdirs()
        val here = File(dir, name)
        if (!file.renameTo(here)) runCatching { file.copyTo(here, true) }
        val whole = record.coming().map { it.second }.filter { !it.refused && files(it).all { f -> File(dir, f).isFile } }
        for (c in whole.distinctBy { it.bind.clip }) take(c)
        count()
    }

    /** Every file of [c] is here: judged as a picked one is, then shown, and told to the devices that ask this one for it. */
    private fun take(c: MyMotionRecord.Coming) {
        val id = c.bind.clip
        val put = runCatching { if (c.pic == null) video(id) else photo(id, c.pic) }.getOrElse { { "unread" } }
        val keys = synchronized(store) {
            val keys = record.coming().filter { it.second.bind.clip == id }
            val why = if (keys.isEmpty()) null else put()
            if (why != null) store.lastRefusal = "from another device: $why"
            for ((k, x) in keys) if (why != null) record.putComing(k, x.copy(refused = true)) else { forgetFile(k); store.bind(k, x.bind) }
            files(c).forEach { File(dir, it).delete() }
            if (why == null) keys.map { it.first } else emptyList()
        }
        if (keys.isEmpty()) return
        store.changedNow()
        keys.forEach { store.told(it) }
    }

    /** Judges the video [id]; what comes back puts it in its place, and says why it could not (null: it did). */
    private fun video(id: String): () -> String? {
        val f = File(dir, "$id.mp4")
        if (MyMotionStore.sha1(f).take(24) != id) return { "not the same file" }
        val p0 = store.probe(f) ?: return { "not a video" }
        val still = File(dir, "$id.jpg")
        val p = p0.copy(bytes = f.length(), plays = store.firstPicture(f, still, ClipStrip.STILL_MAX) && still.length() > 0L)
        val v = MyMotionGate.check(p)
        val shape = v.shape
        if (!v.ok || shape == null) { still.delete(); return { "lines: " + v.failed.joinToString(",") { it.name.lowercase() } } }
        val ready = store.clipReady(id, f, still, p, shape)
        return { if (store.putClip(id, ready)) null else "not kept" }
    }

    /** As [video], the photo crop [id]. */
    private fun photo(id: String, pic: MyMotionRecord.PicRec): () -> String? {
        val names = files(MyMotionRecord.Coming(MyMotionRecord.Bind(id, 0L, ""), 0L, pic))
        val files = names.map { File(dir, it) }
        val bytes = files.map { it.readBytes() }
        if (MyMotionStore.sha1(bytes.reduce { a, b -> a + b }).take(24) != id) return { "not the same file" }
        val sizes = files.map { MyCoverIo.size(it) ?: return { "not a picture" } }
        val (w, h) = sizes[0]
        if (MyCoverGate.check(w, h).isNotEmpty() || MyCoverGate.shapeOf(w, h) != pic.shape) return { "shape" }
        val narrow = if (pic.alt != null) sizes.last() else intArrayOf(0, 0)
        val line = pic.copy(w = w, h = h, bytes = bytes.sumOf { it.size.toLong() }, altW = narrow[0], altH = narrow[1])
        return {
            store.coverDir.mkdirs()
            if (files.all { it.renameTo(File(store.coverDir, it.name)) }) { record.putPic(id, line); null } else "not kept"
        }
    }

    private fun count(room: Long = room()) {
        val all = record.coming().map { it.second }.distinctBy { it.bind.clip }
        val (refused, open) = all.partition { it.refused }
        val full = open.count { it.bytes > room }
        flow.value = Waiting(open.size - full, full, refused.size)
    }

    // ---- the keys ----

    /** [key] as every device understands it; null: it means something on this one only (or the album isn't read yet). */
    fun portable(key: String): String? = when {
        key.startsWith(ALBUM_HERE) -> albums().firstOrNull { it.key == key }?.name
        !travels(key) -> null
        else -> key
    }

    /** The on-device albums' keys, as every device understands them: those the user gave a cover (or had). */
    fun albumKeys(): List<String> = record.keys().filter { it.startsWith(ALBUM_HERE) }.mapNotNull { portable(it) }.distinct()

    /** The keys here that a portable one stands for; none: no such album here, or no key of ours. */
    private fun own(key: String): List<String> {
        if (key.startsWith(ALBUM)) {
            val all = albums()
            val (artist, album) = key.substring(ALBUM.length).split('|').let { if (it.size == 2) it[0] to it[1] else return emptyList() }
            return (all.filter { it.name == key }.ifEmpty { all.filter { it.album == album && artist in it.artists } }).map { it.key }
        }
        return listOf(key).filter { travels(it) && !it.startsWith(ALBUM_HERE) }
    }

    /** An album of files on the device: its [key] here, its [name] everywhere, its songs' artists. */
    private class Album(val key: String, val name: String, val album: String, val artists: Set<String>)

    @Volatile private var known: Pair<List<LocalSong>, List<Album>>? = null

    private fun albums(): List<Album> {
        val l = songs()
        known?.takeIf { it.first === l }?.let { return it.second }
        val made = l.filter { it.albumKey.startsWith("lalbum:") }.groupBy { it.albumKey }.mapNotNull { (k, s) ->
            val name = s[0].albumGroup ?: s[0].album
            val by = s.groupingBy { MyMotionStore.Keys.firstArtist(it.artist) }.eachCount()
            val most = by.entries.sortedWith(compareBy({ -it.value }, { it.key })).first().key
            val full = MyMotionStore.Keys.album(most, name)?.removePrefix("a:") ?: return@mapNotNull null
            Album(MyMotionStore.Keys.local(k), ALBUM + full, full.substringAfter('|'), by.keys.map { ArtistArt.norm(it) }.toSet())
        }
        known = l to made
        return made
    }

    companion object {
        /** In the store's folder: the files that came of covers not whole yet. */
        const val DIR = "coming"
        /** An on-device album by its number here, and by its artist and name for every device. */
        private const val ALBUM_HERE = "l:lalbum:"
        private const val ALBUM = "d:"

        /** Whether [key] means the same on every device, or can be said so that it does. */
        fun travels(key: String): Boolean = when {
            // (a song in a PC's own folder means nothing on another device)
            key.startsWith("t:local:") -> LocalSong.serverSong(key.removePrefix("t:")) != null
            else -> listOf("t:", "n:", "a:", ALBUM_HERE, "l:lalbumn:", "l:lalbumx:").any { key.startsWith(it) }
        }

        private const val WHOLE = 1_000_000f
        private fun crop(b: CropBox): CoverCrop {
            fun part(f: Float) = (f * WHOLE).roundToInt()
            return CoverCrop(part(b.l), part(b.t), part(b.r), part(b.b), part(b.sq))
        }
        private fun box(c: CoverCrop) = CropBox(c.left / WHOLE, c.top / WHOLE, c.right / WHOLE, c.bottom / WHOLE, c.square / WHOLE)
    }
}
