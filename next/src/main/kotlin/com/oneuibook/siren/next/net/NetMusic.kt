package com.oneuibook.siren.next.net

import android.content.Context
import android.content.SharedPreferences
import android.media.MediaMetadataRetriever
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalSong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * The user's music servers inside 내 기기 음악 (docs/NETWORK_SOURCES_PLAN.md): their kept scans become songs of
 * [library], scans run one at a time on a thread of their own, the player reads a song through [dataSource], an
 * album's picture is fetched the first time it is shown ([makeArt]).
 *
 * Kept on the phone, per server: filesDir/net/<id>/index.json (the scan) and filesDir/netart/<id>/ (album pictures).
 * Nothing is written to a server.
 */
class NetMusic(
    private val app: Context,
    prefs: SharedPreferences,
    private val library: LocalLibrary,
    /** Connects to a server (tests: a [NetFs] in memory). */
    private val connect: (NetServer, String?) -> NetFs = ::openFs,
    private val tags: (NetFs, NetEntry) -> NetTags? = ::readTags,
    private val picture: (NetFs, String) -> ByteArray? = ::readPicture,
    private val scanIo: Executor = Executors.newSingleThreadExecutor { r -> Thread(r, "siren-net-scan").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } },
    /** The player's range fetches (the one playing and the ones ahead). */
    private val fetch: Executor = Executors.newFixedThreadPool(3) { r -> Thread(r, "siren-net-range").apply { isDaemon = true } },
    private val clock: () -> Long = System::currentTimeMillis,
) {
    val sources = NetSources(prefs)

    /**
     * A server's scan as the app shows it: [scanning] while it runs; [found] files listed, [tagged] of them read;
     * [error]: the last scan's failure ([NetError] kinds), null when it went well; [scanned] when it last ended (ms).
     */
    data class Status(val scanning: Boolean = false, val found: Int = 0, val tagged: Int = 0, val error: String? = null, val scanned: Long = 0)

    private val statusFlow = MutableStateFlow<Map<String, Status>>(emptyMap())
    val status: StateFlow<Map<String, Status>> = statusFlow

    private val indexes = ConcurrentHashMap<String, NetIndex>()
    private val art = ConcurrentHashMap<String, NetSongs.AlbumArt>()
    private val fss = HashMap<String, NetFs>()
    /** Raised when a server is changed or taken away: its running scan stops. */
    private val generation = ConcurrentHashMap<String, Int>()
    /** Albums with no picture to be had (not asked again until the next scan). */
    private val noArt = ConcurrentHashMap.newKeySet<String>()

    private fun dir(id: String) = File(File(app.filesDir, "net"), id)
    private fun indexFile(id: String) = File(dir(id), "index.json")

    /**
     * Reads the kept scans (songs show at once), then [ready] runs (on the scan thread), then each server not scanned
     * for a day is scanned again.
     */
    fun start(ready: () -> Unit = {}) {
        scanIo.execute {
            for (s in sources.list()) {
                val i = NetIndex.load(indexFile(s.id))
                indexes[s.id] = i
                setStatus(s.id) { it.copy(found = i.files.size, tagged = i.files.count { f -> f.tagged }, scanned = i.scanned) }
            }
            runCatching { publish() }
            ready()
            for (s in sources.list()) if (clock() - (indexes[s.id]?.scanned ?: 0L) > DAY_MS) scan(s.id)
        }
    }

    /** Adds or changes [s] ([password] null: kept); its songs are scanned again from the start when its place changed. */
    fun save(s: NetServer, password: String?): Boolean {
        val before = sources.get(s.id)
        if (!sources.save(s, password)) return false
        if (before == null || before.host != s.host || before.port != s.port || before.share != s.share || before.user != s.user ||
            before.domain != s.domain || password != null) closeFs(s.id)
        if (before != null && (before.host != s.host || before.share != s.share)) {
            // (another server: what was found on the old one is not it)
            bump(s.id)
            scanIo.execute { indexes.remove(s.id); runCatching { indexFile(s.id).delete() }; publish() }
        }
        scan(s.id)
        return true
    }

    /** Takes [id] away with its scan, its pictures and its password. */
    fun remove(id: String) {
        bump(id)
        sources.remove(id)
        closeFs(id)
        scanIo.execute {
            indexes.remove(id)
            runCatching { dir(id).deleteRecursively() }
            runCatching { File(File(app.filesDir, NetArt.DIR), id).deleteRecursively() }
            statusFlow.value = statusFlow.value - id
            publish()
        }
    }

    /** Tries [s] with [password]: lists its first folder. Null when it works, else the [NetError] kind. Not the main thread. */
    fun check(s: NetServer, password: String?): String? {
        val fs = runCatching { connect(s, password) }.getOrElse { return (it as? NetError)?.kind ?: NetError.OTHER }
        return try {
            fs.list(s.folders.firstOrNull() ?: "")
            null
        } catch (e: NetError) { e.kind } catch (e: Exception) { NetError.OTHER } finally { runCatching { fs.close() } }
    }

    /** The folders in [dir] of [s] (the folder picker), or the [NetError] kind. Not the main thread. */
    fun folders(s: NetServer, password: String?, dir: String): Result<List<String>> = runCatching {
        val fs = connect(s, password)
        try { fs.list(dir).filter { it.dir && !NetNames.skipDir(it.name) }.map { it.path }.sorted() } finally { runCatching { fs.close() } }
    }

    /** Scans [id] again (its listing, then the tags of the files new or changed). */
    fun scan(id: String) {
        val gen = generation[id] ?: 0
        setStatus(id) { it.copy(scanning = true, error = null) }
        scanIo.execute {
            val s = sources.get(id)
            if (s == null || (generation[id] ?: 0) != gen) { setStatus(id) { it.copy(scanning = false) }; return@execute }
            val stop = { (generation[id] ?: 0) != gen }
            try {
                val fs = fs(s)
                val sc = NetScanner(fs, s.folders, { e -> tags(fs, e) }, clock)
                var i = sc.list(indexes[id] ?: NetIndex.load(indexFile(id)), stop)
                keep(id, i)
                setStatus(id) { it.copy(found = i.files.size, tagged = i.files.count { f -> f.tagged }) }
                noArt.clear()
                i = sc.tag(i, cancel = stop) { part ->
                    keep(id, part)
                    setStatus(id) { it.copy(tagged = part.files.count { f -> f.tagged }) }
                }
                if (!stop()) keep(id, i)
                setStatus(id) { it.copy(scanning = false, found = i.files.size, tagged = i.files.count { f -> f.tagged }, scanned = i.scanned) }
            } catch (e: Throwable) {
                setStatus(id) { it.copy(scanning = false, error = (e as? NetError)?.kind ?: if (stop()) null else NetError.OTHER) }
            }
        }
    }

    private fun keep(id: String, i: NetIndex) {
        if (sources.get(id) == null) return
        indexes[id] = i
        runCatching { NetIndex.save(indexFile(id), i) }
        publish()
    }

    /** Every server's songs into [library]. */
    fun publish() {
        val unknown = runCatching { app.getString(R.string.unknown_artist) }.getOrDefault("?")
        val merge = library.mergeDiscs()
        val songs = ArrayList<LocalSong>()
        val pics = HashMap<String, NetSongs.AlbumArt>()
        for (s in sources.list()) {
            val i = indexes[s.id] ?: continue
            val r = NetSongs.of(s, i, merge, unknown) { k -> NetArt.key(app.filesDir, k) }
            songs += r.songs
            pics += r.art
        }
        art.keys.retainAll(pics.keys); art.putAll(pics)
        library.setNet(songs)
    }

    /** The song [net] ("<server>.<key>") for the player; null when its server cannot be had. Not the main thread. */
    fun dataSource(net: String): NetDataSource? {
        val (fs, f) = file(net) ?: return null
        return NetDataSource(NetRange(fs, f.path, f.size, fetch))
    }

    /** The song [net]'s bytes (from, length), for its ReplayGain and figures; null when they cannot be had. */
    fun part(net: String, from: Long, len: Int): ByteArray? {
        val (fs, f) = file(net) ?: return null
        val b = ByteArray(maxOf(0, minOf(len.toLong(), f.size - from).toInt()))
        var got = 0
        while (got < b.size) { val n = fs.read(f.path, from + got, b, got, b.size - got); if (n <= 0) break; got += n }
        return if (got == b.size) b else null
    }

    /** The song [net]'s size in bytes (0 unknown). */
    fun size(net: String): Long = find(net)?.second?.size ?: 0L

    /** A reader of the song's first ranges (its figures), nothing ahead. */
    fun probe(net: String): NetDataSource? {
        val (fs, f) = file(net) ?: return null
        return NetDataSource(NetRange.forTags(fs, f.path, f.size))
    }

    private fun find(net: String): Pair<NetServer, NetFile>? {
        val (id, key) = NetSongs.split(net) ?: return null
        val s = sources.get(id) ?: return null
        val f = indexes[id]?.files?.firstOrNull { it.key == key } ?: return null
        return s to f
    }

    private fun file(net: String): Pair<NetFs, NetFile>? {
        val (s, f) = find(net) ?: return null
        val fs = runCatching { fs(s) }.getOrNull() ?: return null
        return fs to f
    }

    /** Makes the album picture [f] (filesDir/netart/<server>/<hash>.jpg) from its server; false when there is none. */
    fun makeArt(f: File): Boolean {
        val server = f.parentFile?.name ?: return false
        val albumKey = NetSongs.ALBUM_PREFIX + server + ":" + f.name.removeSuffix(".jpg")
        if (albumKey in noArt) return false
        val src = art[albumKey] ?: return false
        val s = sources.get(src.server) ?: return false
        val fs = runCatching { fs(s) }.getOrNull() ?: return false
        val ok = runCatching { NetArt.make(f, fs, src, picture) }.getOrDefault(false)
        if (!ok) noArt += albumKey
        return ok
    }

    private fun fs(s: NetServer): NetFs = synchronized(fss) {
        fss[s.id] ?: connect(s, sources.password(s.id)).also { fss[s.id] = it }
    }

    private fun closeFs(id: String) {
        val f = synchronized(fss) { fss.remove(id) }
        if (f != null) Thread { runCatching { f.close() } }.start()
    }

    private fun bump(id: String) { generation.merge(id, 1, Int::plus) }

    private fun setStatus(id: String, f: (Status) -> Status) {
        synchronized(statusFlow) { statusFlow.value = statusFlow.value + (id to f(statusFlow.value[id] ?: Status())) }
    }

    companion object {
        const val DAY_MS = 24L * 3600 * 1000

        fun openFs(s: NetServer, password: String?): NetFs = when (s.kind) {
            NetServer.SMB -> SmbFs(s.host, s.port, s.share, s.user, s.domain, password)
            else -> throw NetError(NetError.OTHER, "unknown kind ${s.kind}")
        }

        /** A file's tags, read from its first bytes by the platform's reader (at most [NetRange.TAG_BUDGET]). */
        fun readTags(fs: NetFs, e: NetEntry): NetTags? {
            val mmr = MediaMetadataRetriever()
            return try {
                mmr.setDataSource(NetDataSource(NetRange.forTags(fs, e.path, e.size)))
                fun s(k: Int) = mmr.extractMetadata(k)?.trim().orEmpty()
                fun n(k: Int) = s(k).substringBefore('/').trim().toIntOrNull() ?: 0
                NetTags(s(MediaMetadataRetriever.METADATA_KEY_TITLE), s(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                    s(MediaMetadataRetriever.METADATA_KEY_ALBUM), s(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST),
                    n(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER), n(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER),
                    s(MediaMetadataRetriever.METADATA_KEY_DURATION).toLongOrNull() ?: 0L)
            } catch (_: Exception) {
                null
            } finally {
                runCatching { mmr.release() }
            }
        }

        /** The picture inside a song file, or null. */
        fun readPicture(fs: NetFs, path: String): ByteArray? {
            val e = fs.stat(path) ?: return null
            val mmr = MediaMetadataRetriever()
            return try {
                mmr.setDataSource(NetDataSource(NetRange.forTags(fs, path, e.size, budget = 16L * 1024 * 1024)))
                mmr.embeddedPicture
            } catch (_: Exception) {
                null
            } finally {
                runCatching { mmr.release() }
            }
        }
    }
}
