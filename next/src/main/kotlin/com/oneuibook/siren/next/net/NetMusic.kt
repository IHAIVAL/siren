package com.oneuibook.siren.next.net

import android.content.Context
import android.content.SharedPreferences
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.core.ffi.PhoneSong
import com.oneuibook.siren.next.core.ffi.Server
import com.oneuibook.siren.next.core.ffi.ServerFailure
import com.oneuibook.siren.next.core.ffi.ServerFolder
import com.oneuibook.siren.next.core.ffi.ServerJob
import com.oneuibook.siren.next.core.ffi.ServerLane
import com.oneuibook.siren.next.core.ffi.ServerMusic
import com.oneuibook.siren.next.core.ffi.ServerNaming
import com.oneuibook.siren.next.core.ffi.ServerShell
import com.oneuibook.siren.next.core.ffi.ServerSong
import com.oneuibook.siren.next.core.ffi.ServerStatus
import com.oneuibook.siren.next.core.ffi.ServerStream
import com.oneuibook.siren.next.core.ffi.ServerTags
import com.oneuibook.siren.next.core.ffi.ServerTried
import com.oneuibook.siren.next.core.ffi.Staying
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.local.PhoneLibrary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.IOException
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/** A file's tags as read from its first bytes. Blank / 0: not in the tags. */
data class NetTags(
    val title: String = "", val artist: String = "", val album: String = "", val albumArtist: String = "",
    val track: Int = 0, val disc: Int = 0, val durationMs: Long = 0,
) {
    internal fun core() = ServerTags(title.wire(), artist.wire(), album.wire(), albumArtist.wire(), track, disc, durationMs)
}

/** A server's song, as the core reads it (from the phone when it is here), for the phone's own player and tag reader. */
class NetDataSource(private val song: ServerSong) : MediaDataSource() {
    /** It is read from the phone, not from the server. */
    val here: Boolean get() = song.isHere()

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (size <= 0) return 0
        val b = try { song.read(position, size.toUInt()) } catch (e: ServerFailure) { throw IOException(e) }
        if (b.isEmpty()) return -1
        b.copyInto(buffer, offset)
        return b.size
    }

    override fun getSize(): Long = song.size()
    override fun close() = song.shut()
}

/**
 * The user's music servers inside 내 기기 음악 (docs/NETWORK_SOURCES_PLAN.md). The core scans them, reads, keeps and copies
 * their songs; this keeps the servers with their passwords ([NetSources]), lends the core the phone's readers and threads
 * and SMB ([SmbFs]), and shows what it tells: the songs in [library], [status], [reach], [keep] and [cache].
 */
class NetMusic(
    private val app: Context,
    private val prefs: SharedPreferences,
    private val library: PhoneLibrary,
    /** The way to a server; null: SMB is the app's, the others are the core's (tests: a [NetFs] in memory). */
    private val connect: ((NetServer, String?) -> NetFs)? = null,
    private val tags: (MediaDataSource, NetEntry) -> NetTags? = { s, _ -> readTags(s) },
    private val picture: (MediaDataSource, String) -> ByteArray? = { s, _ -> readPicture(s) },
    scanIo: Executor = thread("scan", quiet = true),
    /** The player's range fetches (the one playing and the ones ahead). */
    fetch: Executor = Executors.newFixedThreadPool(3) { r -> Thread(r, "siren-net-range").apply { isDaemon = true } },
    private val clock: () -> Long = System::currentTimeMillis,
    /** Copies the playing songs whole. */
    cacheIo: Executor = thread("cache", quiet = true),
    /** Asks which servers are there. */
    reachIo: Executor = thread("reach"),
    private val probe: ((String, Int) -> Boolean)? = null,
    /** Copies the songs that are to stay. */
    keepIo: Executor = thread("keep", quiet = true),
) {
    /**
     * A server's scan as the app shows it: [scanning] while it runs; [found] files listed, [tagged] of them read;
     * [error]: the last scan's failure ([NetError] kinds), null when it went well; [scanned] when it last ended (ms).
     */
    data class Status(val scanning: Boolean = false, val found: Int = 0, val tagged: Int = 0, val error: String? = null, val scanned: Long = 0)

    private val lanes = mapOf(ServerLane.SCAN to scanIo, ServerLane.FETCH to fetch, ServerLane.CACHE to cacheIo, ServerLane.REACH to reachIo, ServerLane.KEEP to keepIo)
    private val statusFlow = MutableStateFlow<Map<String, Status>>(emptyMap())
    val status: StateFlow<Map<String, Status>> = statusFlow

    val sources = NetSources(prefs)
    val reach = NetReach()
    /** "기기에 저장" (plan 6): the songs picked to stay on this phone. */
    val keep = NetKeep { core }
    val cache = NetCache { core }

    @Volatile private var ready: () -> Unit = {}
    /** A server was added, changed or taken away here (told to the user's other Sirens). */
    @Volatile var changed: ((String) -> Unit)? = null

    private val shell = object : ServerShell {
        override fun servers() = sources.list().map { it.core() }
        override fun save(server: Server, password: String?) = sources.save(NetServer.of(server), password)
        override fun remove(id: String) = sources.remove(id)
        override fun password(id: String) = sources.password(id)?.wire()
        override fun needsPassword(id: String) = sources.needsPassword(id)
        override fun needPassword(id: String, need: Boolean) = sources.needPassword(id, need)
        override fun stamp(id: String, at: Long) = sources.stamp(id, at)

        override fun run(lane: ServerLane, job: ServerJob) = lanes.getValue(lane).execute { job.use { it.run() } }
        override fun now() = clock()
        override fun free(dir: String) = File(dir).usableSpace
        override fun cacheLimit() = prefs.getInt(NetCache.PREF, NetCache.DEFAULT_MB) * 1024L * 1024L
        override fun mobile() = mobile
        override fun naming() = ServerNaming(runCatching { app.getString(R.string.unknown_artist) }.getOrDefault("?"), library.mergeDiscs())

        override fun open(server: Server, password: String?): ServerFolder? = said {
            val s = NetServer.of(server)
            val fs = connect?.invoke(s, password) ?: if (s.kind == NetServer.SMB) SmbFs(s.host, s.port, s.share, s.user, s.domain, password) else null
            fs?.let(::NetFolder)
        }
        override fun probe(host: String, port: Int) = probe?.let { p -> runCatching { p(host, port) }.getOrDefault(false) }
        override fun tags(song: ServerSong, entry: NetEntry) = song.use { runCatching { tags(NetDataSource(it), entry) }.getOrNull()?.core() }
        override fun picture(song: ServerSong, path: String) = song.use { runCatching { picture(NetDataSource(it), path) }.getOrNull() }
        override fun savePicture(bytes: ByteArray, to: String) = runCatching { NetArt.make(File(to), bytes) }.getOrDefault(false)
        override fun oldText(bytes: ByteArray) = NetText.old(bytes)

        override fun songs(l: List<PhoneSong>) = library.setNet(l.map(LocalSong::of))
        override fun status(id: String, status: ServerStatus?) {
            statusFlow.value = if (status == null) statusFlow.value - id
                else statusFlow.value + (id to status.run { Status(scanning, found.toInt(), tagged.toInt(), error, scanned) })
        }
        override fun down(ids: List<String>) {
            val back = reach.down.value.any { it !in ids }
            reach.set(ids)
            // (the covers shown while it was away are asked for again)
            if (back) Images.version++
        }
        override fun cacheChanged() = cache.changed()
        override fun kept(wanted: List<String>, here: List<String>) = keep.all(wanted, here)
        override fun keptOne(net: String) = keep.one(net)
        override fun staying(now: Staying) = keep.now(now)
        override fun changed(id: String) { changed?.invoke(id) }
        override fun ready() = this@NetMusic.ready()
    }

    private val core: ServerMusic = ServerMusic(shell, app.filesDir.absolutePath, app.cacheDir.absolutePath)

    init { core.keptNow().let { keep.all(it.wanted, it.here); keep.now(it.now) } }

    /**
     * Reads the kept scans (songs show at once), then [ready] runs (on the scan thread), then each server not scanned
     * for a day, or not to its end, is scanned again.
     */
    fun start(ready: () -> Unit = {}) { this.ready = ready; core.start() }

    /** Adds or changes [s] ([password] null: kept); its songs are scanned again from the start when its place changed. */
    fun save(s: NetServer, password: String?): Boolean = core.save(s.core(), password?.wire())

    /** The servers as the user's other Sirens keep them too ([com.oneuibook.siren.next.link.LinkShare]). */
    val shared = Shared()

    inner class Shared {
        fun servers() = sources.list()
        /** When each was last changed on some device; one taken away as a negative time. */
        fun stamps() = sources.stamps()
        /** [s] from another device: as it is there; this device's password and trusted certificate stay when the place is the same. */
        fun put(s: NetServer, at: Long) = core.putShared(s.core(), at)
        fun drop(id: String, at: Long) = core.dropShared(id, at)
    }

    /** Takes [id] away with its scan, its pictures and its password. */
    fun remove(id: String) = core.remove(id)

    /** Tries [s] with [password]: lists its first folder. Null when it works, else the [NetError] kind. Not the main thread. */
    fun check(s: NetServer, password: String?): String? = failure(s, password)?.kind

    /** As [check], with what else is known of the failure (the certificate it was about). */
    fun failure(s: NetServer, password: String?): NetError? =
        try { core.tryOut(s.core(), password?.wire()); null } catch (e: ServerFailure) { NetError.of(e) }

    /** The folders in [dir] of [s] (the folder picker), or the [NetError] kind. Not the main thread. */
    fun folders(s: NetServer, password: String?, dir: String): Result<List<String>> =
        try { Result.success(core.folders(s.core(), password?.wire(), dir.wire())) } catch (e: ServerFailure) { Result.failure(NetError.of(e)) }

    /** A scan the user asked for runs or waits its turn (the test app does not go to sleep in it). */
    val scanningForUser: Boolean get() = core.scanningForUser()

    /** Scans [id] again (its listing, then the tags of the files new or changed); [byUser]: not the app's own daily one. */
    fun scan(id: String, byUser: Boolean = true) = core.scan(id, byUser)

    /** Every server's songs into [library]. */
    fun publish() = core.publish()

    /** The song [net] ("<server>.<key>") for the phone's own player; null when its server cannot be had. Not the main thread. */
    fun dataSource(net: String): NetDataSource? = core.song(net)?.let(::NetDataSource)

    /** The song [net] for the core's player, which connects to its server when it opens it. */
    fun stream(net: String): ServerStream = core.stream(net)

    /** The songs playing now and next: copied whole into the play cache, as far as its setting allows; not on mobile data. */
    fun playing(now: String?, next: String?) = core.playing(now, next)

    /** False when the song [net] can't be played now: its server can't be had and it isn't kept on the phone. */
    fun playable(net: String): Boolean = core.playable(net)

    /** Whether servers are asked at all on the network there is now. */
    fun reachable(): Boolean = core.reachable()

    /** Android 17 (targetSdk 37): a server on the home network is behind the permission Siren 링크 uses too. */
    fun permitted(): Boolean = android.os.Build.VERSION.SDK_INT < 37 ||
        app.checkSelfPermission(PERMISSION) == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** Asks the servers again whether they are there (a page of their songs is shown, a dimmed song was tapped). */
    fun check(again: Boolean = false) = core.check(again)

    /** "모바일 데이터에서도 재생" (plan Q10; off): servers are asked on mobile data too. */
    var mobile: Boolean
        get() = prefs.getBoolean(PREF_MOBILE, false)
        set(on) {
            prefs.edit().putBoolean(PREF_MOBILE, on).apply()
            core.mobileChanged()
        }

    /** The phone's network changed ([network]: null on none; [home]: Wi-Fi, a cable or a VPN): the old connections are let go, a song half copied goes on. */
    fun onNetwork(network: Any?, home: Boolean) = core.onNetwork(network?.toString(), home)

    /** The song [net]'s bytes (from, length), for its ReplayGain and figures; null when they cannot be had. */
    fun part(net: String, from: Long, len: Int): ByteArray? = core.part(net, from, len)

    /** The song [net]'s size in bytes (0 unknown). */
    fun size(net: String): Long = core.size(net)

    /** A reader of the song's first ranges (its figures), nothing ahead. */
    fun probe(net: String): MediaDataSource? = core.probe(net)?.let(::NetDataSource)

    /** "기기에 저장" for these songs ([LocalSong.net]); [on] false: they need not stay any more. */
    fun keepSongs(nets: List<String>, on: Boolean) = core.keepSongs(nets, on)

    /** Every song kept on the phone may go. */
    fun keepClear() = core.keepClear()

    /** Each server tried out for the self-test. Not the main thread. */
    fun selfTest(): List<ServerTried> = core.selfTest()

    /** The words that lie beside the song [net] on its server (.lrc, in whatever encoding), or null. Not the main thread. */
    fun words(net: String): String? = core.words(net)

    /** Makes the album picture [f] (filesDir/netart/<server>/<hash>.jpg) from its server; false when there is none. */
    fun makeArt(f: File): Boolean = core.makeArt(f.path)

    companion object {
        const val PERMISSION = com.oneuibook.siren.next.link.Link.PERMISSION
        const val PREF_MOBILE = "net_mobile"

        private fun thread(name: String, quiet: Boolean = false): Executor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "siren-net-$name").apply { isDaemon = true; if (quiet) priority = Thread.MIN_PRIORITY }
        }

        /** A file's tags, read from its first bytes by the platform's reader. */
        private fun readTags(s: MediaDataSource): NetTags = read(s) { mmr ->
            fun s(k: Int) = mmr.extractMetadata(k)?.trim().orEmpty()
            fun n(k: Int) = s(k).substringBefore('/').trim().toIntOrNull() ?: 0
            NetTags(s(MediaMetadataRetriever.METADATA_KEY_TITLE), s(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                s(MediaMetadataRetriever.METADATA_KEY_ALBUM), s(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST),
                n(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER), n(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER),
                s(MediaMetadataRetriever.METADATA_KEY_DURATION).toLongOrNull() ?: 0L)
        }

        /** The picture inside a song file, or null. */
        private fun readPicture(s: MediaDataSource): ByteArray? = read(s) { it.embeddedPicture }

        private fun <T> read(s: MediaDataSource, f: (MediaMetadataRetriever) -> T): T {
            val mmr = MediaMetadataRetriever()
            return try { mmr.setDataSource(s); f(mmr) } finally { runCatching { mmr.release() } }
        }
    }
}
