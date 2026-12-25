package com.oneuibook.siren.next.desktop

import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.oneuibook.siren.next.desktop.ffi.MusicException
import com.oneuibook.siren.next.desktop.ffi.MusicFolders
import com.oneuibook.siren.next.desktop.ffi.MusicProgress
import com.oneuibook.siren.next.desktop.ffi.MusicSong
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.local.SongShelf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.Executors

/**
 * 내 기기 음악 on the PC: the songs in the folders the user chose, kept in [dir] as they were last read. A song's id is a
 * music server song's ("local:net.<place>.<key>"), so what is remembered of it can be the phone's own.
 */
class PcLibrary(private val dir: File, private val prefs: SharedPreferences, private val unknown: () -> String) :
    LocalLibrary(true, Executors.newSingleThreadExecutor { Thread(it, "siren-find").apply { isDaemon = true } }) {

    /** [folders]: the user's; [unread]: how many songs' tags are still to be read (0 also while files are looked for); null: nothing is going on. */
    data class Scan(val folders: List<String>, val unread: Int? = null)

    private val scans = Executors.newSingleThreadExecutor { Thread(it, "siren-scan").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }
    private val scanFlow = MutableStateFlow(Scan(prefs.getString(FOLDERS, null)?.lines()?.filter { it.isNotEmpty() }.orEmpty()))
    val scan: StateFlow<Scan> = scanFlow
    private val music = MusicFolders(File(dir, "index.json").path, scanFlow.value.folders)
    /** The files by the songs' track ids. */
    @Volatile private var files: Map<String, MusicSong> = emptyMap()

    @Volatile private var byIds: Map<String, LocalSong> = emptyMap()

    fun file(id: String): MusicSong? = files[id]
    fun song(id: String): LocalSong? = byIds[id]

    fun useFolders(l: List<String>) {
        // (a line each: no folder's name has a line end in it)
        prefs.edit().putString(FOLDERS, l.joinToString("\n")).apply()
        scanFlow.value = scanFlow.value.copy(folders = l)
        reload()
    }

    override fun hasPermission(): Boolean = true

    override fun readShelves(): Map<String, SongShelf> =
        files.mapValues { (_, f) -> SongShelf(folder = File(f.file).parent.orEmpty().replace('\\', '/')) }

    /** What is known already first, then what is new in the folders. */
    override fun load(done: (() -> Unit)?) {
        scans.execute {
            // ([done] as soon as the songs of last time are there; what changed in the folders since comes after)
            val kept = !flow.value.loaded && music.songs(true, "").isNotEmpty()
            if (kept) { show(); done?.invoke() }
            reload(if (kept) null else done)
        }
    }

    override fun reload(done: (() -> Unit)?) {
        music.stop()
        scans.execute {
            val l = scanFlow.value.folders
            scanFlow.value = Scan(l, if (l.isEmpty()) null else 0)
            // (how many are left is said each time; the list itself is made anew now and then: that takes as long as it is, and
            // every page that shows it goes through all of it again)
            var shownAt: Long? = null
            try {
                music.scan(l, object : MusicProgress {
                    override fun found(songs: UInt, read: UInt) {
                        scanFlow.value = scanFlow.value.copy(unread = (songs - read).toInt())
                        if (shownAt?.let { System.nanoTime() - it < SHOW_EVERY_NS } == true) return
                        show()
                        shownAt = System.nanoTime()
                    }
                })
            } catch (_: MusicException) { }
            show()
            scanFlow.value = scanFlow.value.copy(unread = null)
            done?.invoke()
        }
    }

    private fun show() {
        val found = music.songs(true, unknown())
        // (one for all the songs of an album: its key is hashed and the user's own cover looked for on the disk)
        val art = HashMap<String, String>()
        val songs = found.map { s ->
            LocalSong(0, "net:" + s.id, s.title, s.artist, s.album, 0, s.durationMs, s.added, s.disc, s.track, s.albumKey, s.albumGroup, art.getOrPut(s.albumKey) { artOf(s.albumKey) }, net = s.id)
        }.sortedByDescending { it.added }
        files = found.associateBy { "local:net." + it.id }
        byIds = songs.associateBy { it.trackId.value }
        flow.value = State(permitted = true, loaded = true, songs = songs)
    }

    // ---- pictures: "file://album/<the user's own cover's time, or 0>/<album key>"

    private fun artOf(albumKey: String) = "$ART${own(albumKey).lastModified()}/$albumKey"

    private fun own(albumKey: String) = File(dir, "covers/" + MessageDigest.getInstance("SHA-1").digest(albumKey.toByteArray()).joinToString("") { "%02x".format(it) })

    /** The picture [art] names, no smaller than [px] where it can; reads files. Another picture of this computer's: "file:" and its path. */
    fun picture(art: String, px: Int): Bitmap? {
        val bytes = if (art.startsWith(ART)) {
            val key = art.removePrefix(ART).substringAfter('/')
            own(key).takeIf { it.isFile }?.readBytes() ?: music.picture(key)
        } else runCatching { File(art.substringBefore("?v=").removePrefix("file://")).readBytes() }.getOrNull()
        return bytes?.let { decode(it, px) }
    }

    private fun decode(b: ByteArray, px: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(b, 0, b.size, o)
        val small = minOf(o.outWidth, o.outHeight)
        if (small <= 0) return null
        var s = 1
        while (small / (s * 2) >= px) s *= 2
        return BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = s })
    }

    override fun hasCover(albumKey: String): Boolean = own(albumKey).isFile

    override fun setCover(albumKey: String, image: String, done: (Boolean) -> Unit) {
        scans.execute {
            val ok = runCatching {
                val b = File(URI(image)).readBytes()
                check(decode(b, 320) != null)
                val f = own(albumKey)
                f.parentFile.mkdirs()
                f.writeBytes(b)
            }.isSuccess
            if (ok) show()
            done(ok)
        }
    }

    override fun clearCover(albumKey: String) = scans.execute { if (own(albumKey).delete()) show() }

    fun close() { music.stop(); scans.shutdownNow() }

    companion object {
        const val FOLDERS = "pc_music_folders"
        /** The list is made anew this long after it was last, while the folders are read. */
        const val SHOW_EVERY_NS = 1_500_000_000L
        private const val ART = "file://album/"
    }
}
