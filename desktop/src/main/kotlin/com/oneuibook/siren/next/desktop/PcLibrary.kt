package com.oneuibook.siren.next.desktop

import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.oneuibook.siren.next.desktop.ffi.MusicException
import com.oneuibook.siren.next.desktop.ffi.MusicFolders
import com.oneuibook.siren.next.desktop.ffi.MusicProgress
import com.oneuibook.siren.next.desktop.ffi.MusicSong
import com.oneuibook.siren.next.local.FileFacts
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.local.SongShelf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * 내 기기 음악 on the PC: the songs in the folders the user chose, kept in [dir] as they were last read, and those of the user's
 * music servers beside them ([setNet]). A song in a folder has a music server song's id too ("local:net.<place>.<key>"), so what is
 * remembered of it can be the phone's own; which it is says [LocalSong.server].
 */
class PcLibrary(private val dir: File, private val prefs: SharedPreferences, private val unknown: () -> String) :
    LocalLibrary(true, Executors.newSingleThreadExecutor { Thread(it, "siren-find").apply { isDaemon = true } }) {

    /** [folders]: the user's; [unread]: how many songs' tags are still to be read (0 also while files are looked for); null: nothing is going on. */
    data class Scan(val folders: List<String>, val unread: Int? = null)

    private val scans = Executors.newSingleThreadExecutor { Thread(it, "siren-scan").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }
    private val scanFlow = MutableStateFlow(Scan(prefs.getString(FOLDERS, null)?.lines()?.filter { it.isNotEmpty() }.orEmpty()))
    val scan: StateFlow<Scan> = scanFlow
    private val music = MusicFolders(File(dir, "index.json").path, scanFlow.value.folders)
    /** The files of the folders' songs by their track ids. */
    @Volatile private var files: Map<String, MusicSong> = emptyMap()

    @Volatile private var byIds: Map<String, LocalSong> = emptyMap()

    /** The file of a song in the folders; null for a music server's. */
    fun file(id: String): MusicSong? = files[id] ?: opened[id]?.first
    override fun song(id: String): LocalSong? = byIds[id] ?: opened[id]?.second ?: lent(id)

    /** Songs that were opened by themselves ([open]): in no list, and known while the app runs. */
    private val opened = ConcurrentHashMap<String, Pair<MusicSong, LocalSong>>()

    /** The song in [f]: the folders' own when it lies in one of them, else one by itself, whose folder stays out; null: no music. Reads it. */
    fun open(f: File): LocalSong? {
        files.entries.firstOrNull { File(it.value.file) == f }?.let { byIds[it.key] }?.let { return it }
        val s = music.open(f.path, unknown()) ?: return null
        return songOf(s).let { it.copy(art = artOf(it.albumKey)) }.also { opened[it.trackId.value] = s to it }
    }

    private fun songOf(s: MusicSong) =
        LocalSong(0, "net:" + s.id, s.title, s.artist, s.album, 0, s.durationMs, s.added, s.disc, s.track, s.albumKey, s.albumGroup, net = s.id)

    /** What is known of a music server's song, and the picture of an album there (made from its server when it is not here yet); set by the app. */
    @Volatile var netFile: ((LocalSong) -> FileFacts?)? = null
    @Volatile var netArt: ((String) -> File?)? = null
    /** Makes a picture file that is not there yet (of an album on another of the user's devices); set by the app. */
    @Volatile var missingArt: (File) -> Unit = {}

    fun useFolders(l: List<String>) {
        // (a line each: no folder's name has a line end in it)
        prefs.edit().putString(FOLDERS, l.joinToString("\n")).apply()
        scanFlow.update { it.copy(folders = l) }
        reload()
    }

    override fun hasPermission(): Boolean = true

    override fun readShelves(): Map<String, SongShelf> =
        files.mapValues { (_, f) -> SongShelf(folder = File(f.file).parent.orEmpty().replace('\\', '/')) } +
            songs.filter { it.server != null }.associate { it.trackId.value to SongShelf(folder = netFile?.invoke(it)?.place.orEmpty()) }

    override fun fileOf(song: LocalSong): FileFacts? = if (song.far != null) netFile?.invoke(song) else null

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
            // (in one go: the user may choose folders in this very moment, and theirs must stay)
            val l = scanFlow.updateAndGet { Scan(it.folders, if (it.folders.isEmpty()) null else 0) }.folders
            // (how many are left is said each time; the list itself is made anew now and then: that takes as long as it is, and
            // every page that shows it goes through all of it again)
            var shownAt: Long? = null
            try {
                music.scan(l, object : MusicProgress {
                    override fun found(songs: UInt, read: UInt) {
                        scanFlow.update { it.copy(unread = (songs - read).toInt()) }
                        if (shownAt?.let { System.nanoTime() - it < SHOW_EVERY_NS } == true) return
                        show()
                        shownAt = System.nanoTime()
                    }
                })
            } catch (_: MusicException) { }
            show()
            scanFlow.update { it.copy(unread = null) }
            done?.invoke()
        }
    }

    override fun mergeDiscs(): Boolean = prefs.getBoolean(MERGE, true)

    /** The servers' songs are to be put together anew too ([regroup]); set by the app. */
    @Volatile var netRegroup: (() -> Unit)? = null

    /** An album's discs are to be one, or no longer; or what stands for a missing name is another. The files are not read again. */
    fun regroup() = scans.execute { if (flow.value.loaded) show(); netRegroup?.invoke() }

    private fun show() {
        val found = music.songs(mergeDiscs(), unknown())
        val songs = found.map(::songOf).sortedByDescending { it.added }
        files = found.associateBy { "local:net." + it.id }
        join(loaded = true) { mine = songs }
    }

    /** The folders' songs and the servers', without their pictures. */
    private var mine: List<LocalSong> = emptyList()
    private var net: List<LocalSong> = emptyList()
    private val mix = Any()

    override fun setNet(l: List<LocalSong>) = join { net = l }

    private fun join(loaded: Boolean = false, change: () -> Unit) = synchronized(mix) {
        change()
        val songs = withAlbumArt(both(mine, net)) { artOf(it.albumKey) }
        byIds = songs.associateBy { it.trackId.value }
        flow.value = State(permitted = true, loaded = loaded || flow.value.loaded, songs = songs)
    }

    // ---- pictures: "file://album/<the user's own cover's time, or 0>/<album key>"

    private fun artOf(albumKey: String) = "$ART${own(albumKey).lastModified()}/$albumKey"

    private fun own(albumKey: String) = File(dir, "covers/" + MessageDigest.getInstance("SHA-1").digest(albumKey.toByteArray()).joinToString("") { "%02x".format(it) })

    /** The picture [art] names, no smaller than [px] where it can; reads files. Another picture of this computer's: "file:" and its path. */
    fun picture(art: String, px: Int): Bitmap? {
        val bytes = if (art.startsWith(ART)) {
            val key = art.removePrefix(ART).substringAfter('/')
            own(key).takeIf { it.isFile }?.readBytes() ?: if (key.startsWith(MINE)) music.picture(key) else netArt?.invoke(key)?.readBytes()
        } else runCatching { File(art.substringBefore("?v=").removePrefix("file://")).also { if (!it.isFile) missingArt(it) }.readBytes() }.getOrNull()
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
        /** The list is made anew this long after it was last, while the folders are read. */
        private const val SHOW_EVERY_NS = 1_500_000_000L
        const val FOLDERS = "pc_music_folders"
        /** 여러 디스크 앨범 하나로 묶기, as on the phone. */
        const val MERGE = "merge_discs"
        private const val ART = "file://album/"
        /** The albums in the folders; another place's are a server's. */
        private const val MINE = "lalbumn:${LocalSong.HERE}:"
    }
}
