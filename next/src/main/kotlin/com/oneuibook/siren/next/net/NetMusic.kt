package com.oneuibook.siren.next.net

import android.content.Context
import android.content.SharedPreferences
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.local.PhoneLibrary
import com.oneuibook.siren.next.local.LocalSong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.IOException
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
    private val library: PhoneLibrary,
    /** Connects to a server (tests: a [NetFs] in memory). */
    private val connect: (NetServer, String?) -> NetFs = ::openFs,
    private val tags: (NetFs, NetEntry) -> NetTags? = ::readTags,
    private val picture: (NetFs, String) -> ByteArray? = ::readPicture,
    private val scanIo: Executor = Executors.newSingleThreadExecutor { r -> Thread(r, "siren-net-scan").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } },
    /** The player's range fetches (the one playing and the ones ahead). */
    private val fetch: Executor = Executors.newFixedThreadPool(3) { r -> Thread(r, "siren-net-range").apply { isDaemon = true } },
    private val clock: () -> Long = System::currentTimeMillis,
    /** Copies the playing songs whole ([NetCache]). */
    cacheIo: Executor = Executors.newSingleThreadExecutor { r -> Thread(r, "siren-net-cache").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } },
    /** Asks which servers are there ([NetReach]). */
    reachIo: Executor = Executors.newSingleThreadExecutor { r -> Thread(r, "siren-net-reach").apply { isDaemon = true } },
    probe: ((String, Int) -> Boolean)? = null,
    /** Copies the songs that are to stay ([NetKeep]). */
    keepIo: Executor = Executors.newSingleThreadExecutor { r -> Thread(r, "siren-net-keep").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } },
) {
    private val prefs = prefs
    val sources = NetSources(prefs)
    val cache = NetCache(File(app.cacheDir, NetCache.DIR), { prefs.getInt(NetCache.PREF, NetCache.DEFAULT_MB) * 1024L * 1024L }, cacheIo, clock)
    val reach = if (probe == null) NetReach(reachIo, clock = clock) else NetReach(reachIo, probe, clock)

    /** "기기에 저장" (plan 6): the songs picked to stay on this phone. */
    val keep = NetKeep(File(app.filesDir, NetKeep.DIR), keepIo,
        fs = { id -> if (atHome && id !in reach.down.value) sources.get(id)?.let(::fsOrNull) else null },
        fromCache = { net, f, to -> cache.handOver(net, f, to) }, onSaved = ::savedWith)

    /** On Wi-Fi, a cable or a VPN (not mobile data alone): only then are songs copied to the phone. */
    @Volatile private var atHome = true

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
     * for a day, or not to its end, is scanned again.
     */
    fun start(ready: () -> Unit = {}) {
        scanIo.execute {
            for (s in sources.list()) {
                val i = NetIndex.load(indexFile(s.id))
                indexes[s.id] = i
                setStatus(s.id) { it.copy(found = i.files.size, tagged = i.files.count { f -> f.tagged }, scanned = i.scanned) }
            }
            runCatching { publish() }
            cache.tidy()
            check()
            ready()
            keep.go()
            for (s in sources.list()) {
                val i = indexes[s.id]
                // (or the app ended in the middle of reading the tags: the rest of them)
                if (i == null || clock() - i.scanned > DAY_MS || i.files.any { !it.tagged }) scan(s.id, byUser = false)
            }
        }
    }

    /** Adds or changes [s] ([password] null: kept); its songs are scanned again from the start when its place changed. */
    fun save(s: NetServer, password: String?): Boolean = put(s, password).also { if (it) told(s.id, clock()) }

    /** A server was added, changed or taken away here ([told] to the user's other Sirens). */
    @Volatile var changed: ((String) -> Unit)? = null
    private fun told(id: String, at: Long) { sources.stamp(id, at); changed?.invoke(id) }

    /** The servers as the user's other Sirens keep them too ([com.oneuibook.siren.next.link.LinkShare]). */
    val shared = Shared()

    inner class Shared {
        fun servers() = sources.list()
        /** When each was last changed on some device; one taken away as a negative time. */
        fun stamps() = sources.stamps()
        /** [s] from another device: as it is there; this device's password and trusted certificate stay when the place is the same. */
        fun put(s: NetServer, at: Long) {
            val mine = sources.get(s.id)
            val same = mine != null && mine.samePlace(s) && mine.port == s.port
            // (its password was never typed here: not tried without one, or the server may lock the account)
            if (s.user.isNotEmpty() && !same) sources.needPassword(s.id, true)
            // (a password goes only to the place it was typed for)
            if (this@NetMusic.put(if (same) s.copy(pin = mine!!.pin) else s, if (same) null else "", typed = false)) sources.stamp(s.id, at)
        }
        fun drop(id: String, at: Long) { if (sources.get(id) != null) take(id); sources.stamp(id, -at) }
    }

    private fun put(s: NetServer, password: String?, typed: Boolean = true): Boolean {
        val before = sources.get(s.id)
        val need = !typed && sources.needsPassword(s.id)
        if (!sources.save(s, password)) return false
        if (need) sources.needPassword(s.id, true)
        if (before == null || password != null || before.copy(name = s.name, folders = s.folders) != s) closeFs(s.id)
        if (before != null && !before.samePlace(s)) {
            // (another server: what was found on the old one is not it)
            bump(s.id)
            cache.clear(s.id)
            keep.clear(s.id)
            scanIo.execute { indexes.remove(s.id); NetIndex.remove(indexFile(s.id)); publish() }
        }
        reach.forget(s.id)
        scan(s.id)
        return true
    }

    /** Takes [id] away with its scan, its pictures and its password. */
    fun remove(id: String) { take(id); told(id, -clock()) }

    private fun take(id: String) {
        bump(id)
        sources.remove(id)
        closeFs(id)
        cache.clear(id)
        keep.clear(id)
        reach.forget(id)
        scanIo.execute {
            indexes.remove(id)
            runCatching { dir(id).deleteRecursively() }
            runCatching { File(File(app.filesDir, NetArt.DIR), id).deleteRecursively() }
            statusFlow.value = statusFlow.value - id
            publish()
        }
    }

    /** Tries [s] with [password]: lists its first folder. Null when it works, else the [NetError] kind. Not the main thread. */
    fun check(s: NetServer, password: String?): String? = failure(s, password)?.kind

    /** As [check], with what else is known of the failure (the certificate it was about). */
    fun failure(s: NetServer, password: String?): NetError? {
        fun of(e: Throwable) = e as? NetError ?: NetError(NetError.OTHER, e.message ?: "failed", e)
        val fs = runCatching { connect(s, password) }.getOrElse { return of(it) }
        return try {
            fs.list(s.folders.firstOrNull() ?: "")
            null
        } catch (e: Exception) { of(e) } finally { runCatching { fs.close() } }
    }

    /** The folders in [dir] of [s] (the folder picker), or the [NetError] kind. Not the main thread. */
    fun folders(s: NetServer, password: String?, dir: String): Result<List<String>> = runCatching {
        val fs = connect(s, password)
        try { fs.list(dir).filter { it.dir && !NetNames.skipDir(it.name) }.map { it.path }.sorted() } finally { runCatching { fs.close() } }
    }

    private val userScans = java.util.concurrent.atomic.AtomicInteger()
    /** A scan the user asked for runs or waits its turn (the test app does not go to sleep in it). */
    val scanningForUser: Boolean get() = userScans.get() > 0

    /** Scans [id] again (its listing, then the tags of the files new or changed); [byUser]: not the app's own daily one. */
    fun scan(id: String, byUser: Boolean = true) {
        val gen = generation[id] ?: 0
        setStatus(id) { it.copy(scanning = true, error = null) }
        if (byUser) userScans.incrementAndGet()
        scanIo.execute { try { scanNow(id, gen) } finally { if (byUser) userScans.decrementAndGet() } }
    }

    private fun scanNow(id: String, gen: Int) {
        val s = sources.get(id)
        if (s == null || (generation[id] ?: 0) != gen) { setStatus(id) { it.copy(scanning = false) }; return }
        val stop = { (generation[id] ?: 0) != gen }
        if (sources.needsPassword(id)) { setStatus(id) { it.copy(scanning = false, error = NetError.NO_PASSWORD) }; return }
        try {
            val fs = fs(s)
            val sc = NetScanner(fs, s.folders, { e -> tags(fs, e) }, clock)
            var i = sc.list(indexes[id] ?: NetIndex.load(indexFile(id)), stop)
            keep(id, i)
            setStatus(id) { it.copy(found = i.files.size, tagged = i.files.count { f -> f.tagged }) }
            noArt.clear()
            keep.scanned(id, i)
            // (a big library is not written and shown again after every few songs: it takes longer than reading them)
            var last = System.nanoTime(); var cost = 0L
            i = sc.tag(i, cancel = stop) { part ->
                setStatus(id) { it.copy(tagged = part.files.count { f -> f.tagged }) }
                val t = System.nanoTime()
                indexes[id] = part
                if (cost == 0L || t - last > maxOf(SHOW_NS, cost * 20)) {
                    keep(id, part)
                    last = System.nanoTime(); cost = maxOf(1, last - t)
                }
            }
            if (!stop()) { keep(id, i); keep.scanned(id, i); reach.found(id) }
            setStatus(id) { it.copy(scanning = false, found = i.files.size, tagged = i.files.count { f -> f.tagged }, scanned = i.scanned) }
        } catch (e: Throwable) {
            if (e is IOException && !stop()) failed(s, e)
            // (what was read before the server went is kept)
            if (!stop()) indexes[id]?.let { keep(id, it) }
            setStatus(id) { it.copy(scanning = false, error = (e as? NetError)?.kind ?: if (stop()) null else NetError.OTHER) }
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
            val i0 = indexes[s.id] ?: continue
            // (saved on the phone and gone from the server: still the user's songs)
            val i = keep.gone(s.id, i0).let { g -> if (g.isEmpty()) i0 else i0.copy(files = i0.files + g) }
            val r = NetSongs.of(s, i, merge, unknown) { k -> NetArt.key(app.filesDir, k) }
            songs += r.songs
            pics += r.art
        }
        art.keys.retainAll(pics.keys); art.putAll(pics)
        library.setNet(songs)
    }

    /** The song [net] ("<server>.<key>") for the player; null when its server cannot be had. Not the main thread. */
    fun dataSource(net: String): MediaDataSource? {
        val (s, f) = find(net) ?: return null
        keep.file(net)?.let { k -> runCatching { KeptSource(k) }.getOrNull()?.let { return it } }
        cache.open(net, f)?.let { return it }
        val fs = fsOrNull(s) ?: return null
        // (read in order: a thread of its own asks for the ranges one after another)
        val own = if (fs.inOrder) Executors.newSingleThreadExecutor { r -> Thread(r, "siren-net-stream").apply { isDaemon = true } } else null
        return NetDataSource(NetRange(fs, f.path, f.size, own ?: fetch, kept = { from, len -> cache.read(net, f, from, len) }, lost = { e -> failed(s, e) },
            done = { own?.shutdownNow() }))
    }

    /** The songs playing now and next: copied whole into the play cache, as far as its setting allows; not on mobile data. */
    fun playing(now: String?, next: String?) = cache.want(listOfNotNull(now, next).filter { atHome && !keep.has(it) }.distinct().mapNotNull { n ->
        find(n)?.let { (s, f) -> NetCache.Want(n, f) { fsOrNull(s) } }
    })

    /** False when the song [net] can't be played now: its server can't be had and it isn't kept on the phone. */
    fun playable(net: String): Boolean {
        val (id, key) = NetSongs.split(net) ?: return false
        if (keep.has(net)) return true
        if (id !in reach.down.value) return true
        return indexes[id]?.byKey?.get(key)?.let { cache.has(net, it) } ?: false
    }

    /** Whether servers are asked at all on the network there is now. */
    fun reachable(): Boolean = atHome || mobile

    /** Android 17 (targetSdk 37): a server on the home network is behind the permission Siren 링크 uses too. */
    fun permitted(): Boolean = android.os.Build.VERSION.SDK_INT < 37 ||
        app.checkSelfPermission(PERMISSION) == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** Asks the servers again whether they are there (a page of their songs is shown, a dimmed song was tapped). */
    fun check(again: Boolean = false) = reach.check(sources.list(), again, ::back)

    /** Servers answered again: the copies go on. */
    private fun back() { cache.again(); keep.go() }

    /** "모바일 데이터에서도 재생" (plan Q10; off): servers are asked on mobile data too. */
    var mobile: Boolean
        get() = prefs.getBoolean(PREF_MOBILE, false)
        set(on) {
            prefs.edit().putBoolean(PREF_MOBILE, on).apply()
            onNetwork(lastNetwork, atHome)
        }
    @Volatile private var lastNetwork: Any? = null

    /** The phone's network changed ([NetReach.onNetwork]): the old connections are let go, a song half copied goes on. */
    fun onNetwork(network: Any?, home: Boolean) {
        val l = sources.list()
        lastNetwork = network
        atHome = home
        if (reach.onNetwork(network, home || network != null && mobile, l, ::back)) {
            val old = synchronized(fss) { fss.values.toList() }
            if (old.isNotEmpty()) Thread { old.forEach { runCatching { it.reset() } } }.start()
        }
    }

    private fun failed(s: NetServer, e: IOException) {
        if (e is NetError && e.kind == NetError.UNREACHABLE) reach.lost(s.id)
    }

    /** The song [net]'s bytes (from, length), for its ReplayGain and figures; null when they cannot be had. */
    fun part(net: String, from: Long, len: Int): ByteArray? {
        val (s, f) = find(net) ?: return null
        val b = ByteArray(maxOf(0, minOf(len.toLong(), size(net) - from).toInt()))
        keep.file(net)?.let { k -> return runCatching { java.io.RandomAccessFile(k, "r").use { it.seek(from); it.readFully(b) }; b }.getOrNull() }
        cache.read(net, f, from, b.size)?.let { return it }
        val fs = fsOrNull(s) ?: return null
        var got = 0
        while (got < b.size) { val n = fs.read(f.path, from + got, b, got, b.size - got); if (n <= 0) break; got += n }
        return if (got == b.size) b else null
    }

    /** The song [net]'s size in bytes (0 unknown). */
    fun size(net: String): Long = keep.file(net)?.length() ?: find(net)?.second?.size ?: 0L

    /** A reader of the song's first ranges (its figures), nothing ahead. */
    fun probe(net: String): MediaDataSource? {
        val (s, f) = find(net) ?: return null
        (keep.file(net) ?: cache.whole(net, f))?.let { k -> runCatching { KeptSource(k) }.getOrNull()?.let { return it } }
        val fs = fsOrNull(s) ?: return null
        return NetDataSource(NetRange.forTags(fs, f.path, f.size))
    }

    private fun find(net: String): Pair<NetServer, NetFile>? {
        val (id, key) = NetSongs.split(net) ?: return null
        val s = sources.get(id) ?: return null
        val f = indexes[id]?.byKey?.get(key) ?: keep.entry(net) ?: return null
        return s to f
    }

    /** "기기에 저장" for these songs ([LocalSong.net]); [on] false: they need not stay any more. */
    fun keepSongs(nets: List<String>, on: Boolean) {
        if (on) keep.add(nets.distinct().mapNotNull { n -> find(n)?.let { n to it.second } })
        else {
            keep.remove(nets)
            // (one that is only here goes from the lists with its file)
            scanIo.execute { publish() }
        }
    }

    /** Each server tried out for the self-test. Not the main thread. */
    fun selfTest(): List<NetCheck.Result> = sources.list().map { s ->
        if (sources.needsPassword(s.id)) NetCheck.Result(false, NetError.NO_PASSWORD, s.kind)
        else NetCheck.run(s, { connect(s, sources.password(s.id)) }, indexes[s.id]?.files?.maxByOrNull { it.size })
    }

    /** Every song kept on the phone may go. */
    fun keepClear() { keep.clear(null); scanIo.execute { publish() } }

    /** With a song that came to stay: its words and its album's picture. */
    private fun savedWith(net: String, f: NetFile) {
        words(net)
        val key = library.albumKeyOf(com.oneuibook.siren.next.state.TrackId("local:net.$net")) ?: return
        val pic = NetArt.file(app.filesDir, key) ?: return
        if (!pic.exists()) makeArt(pic)
    }

    /** The words that lie beside the song [net] on its server (.lrc, in whatever encoding), or null. Not the main thread. */
    fun words(net: String): String? {
        val here = keep.lyrics(net)
        runCatching { if (here.exists()) return here.readText() }
        val (s, f) = find(net) ?: return null
        if (f.lrc.isEmpty() || s.id in reach.down.value) return null
        val fs = fsOrNull(s) ?: return null
        val b = runCatching { NetArt.readAll(fs, f.lrc, WORDS_MAX) }.getOrNull() ?: return null
        return NetText.decode(b).also { t -> if (keep.wanted(net)) runCatching { here.writeText(t) } }
    }

    /** The connection to [s], null when it cannot be had (noted, so its songs dim). */
    private fun fsOrNull(s: NetServer): NetFs? = try { fs(s) } catch (e: IOException) { failed(s, e); null } catch (_: RuntimeException) { null }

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
        const val PERMISSION = com.oneuibook.siren.next.link.Link.PERMISSION
        const val DAY_MS = 24L * 3600 * 1000
        const val PREF_MOBILE = "net_mobile"
        /** Songs whose tags were read are shown this often at the most. */
        private const val SHOW_NS = 3_000_000_000L
        /** A file of words bigger than this is none. */
        private const val WORDS_MAX = 512L * 1024

        fun openFs(s: NetServer, password: String?): NetFs = when (s.kind) {
            NetServer.SMB -> SmbFs(s.host, s.port, s.share, s.user, s.domain, password)
            NetServer.DAV -> DavFs(s.host, s.port, s.share, s.user, password, NetTls(s.host, s.port, s.pin))
            NetServer.FTP -> FtpFs(s.host, s.port, s.user, password, s.plain, NetTls(s.host, s.port, s.pin))
            else -> throw NetError(NetError.OTHER, "unknown kind ${s.kind}")
        }

        /** A file's tags, read from its first bytes by the platform's reader (at most [NetRange.TAG_BUDGET]). */
        fun readTags(fs: NetFs, e: NetEntry): NetTags? {
            val mmr = MediaMetadataRetriever()
            // (the connection broke: nothing is known of the file, which is not the same as a file without tags)
            var lost: IOException? = null
            return try {
                mmr.setDataSource(NetDataSource(NetRange.forTags(fs, e.path, e.size, lost = { x -> if (broke(x)) lost = x })))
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
            }.also { lost?.let { x -> throw x } }
        }

        /** Whether [e] is about the connection, not about the file. */
        private fun broke(e: IOException): Boolean = if (e is NetError) e.kind == NetError.UNREACHABLE else e.message?.startsWith("the file changed") != true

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
