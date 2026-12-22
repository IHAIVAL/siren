package com.oneuibook.siren.next.net

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.Executor

/**
 * "기기에 저장" (plan 6): the songs of the user's own servers picked to stay on this phone. They are copied one after
 * another into [dir] while their server is there, go on where they stopped at the next start or when the server is back,
 * and stay until the user takes them off, whatever the play cache's size is and even when the server drops the song.
 * Only files of the user's own servers come here, never a YouTube Music stream.
 *
 * What is wanted is in [LIST] (each song's [NetFile]); a song that is here is a file "<server>.<key>-<modified>-<size>".
 * A song changed on its server plays from the old copy until the new one is here.
 */
class NetKeep(
    private val dir: File,
    /** Copies one song at a time. */
    private val io: Executor,
    /** The reader of a server, null when it cannot be had now. */
    private val fs: (server: String) -> NetFs?,
    /** Takes a whole copy out of the play cache into the file given; false when it has none. */
    private val fromCache: (String, NetFile, File) -> Boolean = { _, _, _ -> false },
    /** A song came to stay (its picture and lyrics are fetched with it). */
    private val onSaved: (String, NetFile) -> Unit = { _, _ -> },
    private val free: () -> Long = { dir.usableSpace },
    private val pause: (Long) -> Unit = { Thread.sleep(it) },
) {
    enum class Stuck { FULL, AWAY }

    /** [wanted] songs, [saved] of them here; [running]: being copied now; [stuck]: why it waits, null when nothing is left or it runs. */
    data class State(val wanted: Int = 0, val saved: Int = 0, val running: Boolean = false, val stuck: Stuck? = null)

    private val flow = MutableStateFlow(State())
    val state: StateFlow<State> = flow

    private val want = LinkedHashMap<String, NetFile>()
    @Volatile private var wantedNow: Set<String> = emptySet()
    /** Songs here by their id, whichever version. */
    @Volatile private var files: Map<String, File> = emptyMap()
    private var queued = false
    /** Asked for again while a run was on its way. */
    private var again = false
    @Volatile private var running = false

    init { synchronized(want) { load(); scanFiles(); tell(null) } }

    private fun name(net: String, f: NetFile) = "$net-${f.modified}-${f.size}"

    private fun load() {
        val a = runCatching { JSONArray(File(dir, LIST).readText()) }.getOrNull() ?: return
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val net = o.optString("n", "")
            if (NetSongs.split(net) != null) want[net] = o.optJSONObject("f")?.let(NetFile::of) ?: continue
        }
        wantedNow = want.keys.toHashSet()
    }

    private fun save() {
        wantedNow = want.keys.toHashSet()
        runCatching {
            dir.mkdirs()
            val tmp = File(dir, "$LIST.tmp")
            tmp.writeText(JSONArray(want.map { (n, f) -> JSONObject().put("n", n).put("f", f.toJson()) }).toString())
            if (!tmp.renameTo(File(dir, LIST))) { File(dir, LIST).delete(); tmp.renameTo(File(dir, LIST)) }
        }
    }

    private fun scanFiles() {
        val m = HashMap<String, File>()
        for (f in dir.listFiles().orEmpty()) if (SONG.matches(f.name) && (f.length() == f.name.substringAfterLast('-').toLongOrNull())) {
            val net = f.name.substringBefore('-')
            // (two versions: the one wanted)
            if (net !in m || want[net]?.let { name(net, it) } == f.name) m[net] = f
        }
        files = m
    }

    private fun tell(stuck: Stuck?) {
        val w = want.size
        val here = want.count { (n, f) -> files[n]?.name == name(n, f) }
        flow.value = State(w, here, running, if (here == w || running) null else stuck)
    }

    /** Whether the user picked the song [net] to stay here. */
    fun wanted(net: String): Boolean = net in wantedNow

    /** Whether the song [net] is here whole (perhaps an older version of it). */
    fun has(net: String): Boolean = net in files

    /** The song [net]'s file, or null. */
    fun file(net: String): File? = files[net]?.takeIf { it.exists() }

    /** The words that lay beside the song [net] on its server, kept with it. */
    fun lyrics(net: String): File = File(dir, "$net.lrc")

    /** What is kept of the song [net]; null when it isn't wanted. */
    fun entry(net: String): NetFile? = synchronized(want) { want[net] }

    /** These songs shall stay on the phone, in this order. */
    fun add(l: List<Pair<String, NetFile>>) {
        synchronized(want) { for ((n, f) in l) if (n !in want) want[n] = f; save(); tell(null) }
        go()
    }

    /** These need not stay any more: their files go. */
    fun remove(l: Collection<String>) {
        synchronized(want) {
            for (n in l) want.remove(n)
            save()
            files = files - l.toSet()
            tell(flow.value.stuck)
        }
        io.execute { sweep() }
    }

    /** Everything of server [id] goes, or everything there is (null). */
    fun clear(id: String?) = remove(synchronized(want) { want.keys.filter { id == null || it.startsWith("$id.") } })

    /** Deletes the files nobody wants. */
    private fun sweep() {
        val w = synchronized(want) { HashMap(want) }
        for (f in dir.listFiles().orEmpty()) {
            if (f.name.startsWith(LIST)) continue
            val net = f.name.substringBefore('-').removeSuffix(".lrc")
            // (and what is half copied of a version that is no more)
            if (net !in w || f.name.endsWith(PART) && f.name != name(net, w.getValue(net)) + PART) f.delete()
        }
    }

    /**
     * Server [id] was scanned: songs changed there are fetched again, ones moved keep their file. A song that is gone
     * from the server and isn't here yet cannot come any more.
     */
    fun scanned(id: String, index: NetIndex) {
        val more = synchronized(want) {
            var changed = false; var fetch = false
            for ((n, f) in want.filterKeys { it.startsWith("$id.") }) {
                val now = index.byKey[n.substringAfter('.')]
                if (now == null) { if (n !in files) { want.remove(n); changed = true } }
                else if (now != f) { want[n] = now; changed = true; if (name(n, now) != name(n, f)) fetch = true }
            }
            if (changed) { save(); tell(flow.value.stuck) }
            fetch
        }
        if (more) go()
    }

    /** The songs of server [id] that are here and that [index] has no more. */
    fun gone(id: String, index: NetIndex): List<NetFile> = synchronized(want) {
        want.filter { (n, f) -> n.startsWith("$id.") && f.key !in index.byKey && n in files }.values.toList()
    }

    /** What is still to come is fetched (a start, the server or the space is back). */
    fun go() {
        synchronized(want) {
            if (want.all { (n, f) -> files[n]?.name == name(n, f) }) return
            if (queued) { again = true; return }
            queued = true
        }
        io.execute {
            try { run() } finally {
                val more = synchronized(want) { queued = false; again.also { again = false } }
                if (more) go()
            }
        }
    }

    private fun run() {
        sweep()
        val away = HashSet<String>()
        val passed = HashSet<String>()
        var stuck: Stuck? = null
        while (true) {
            val (net, f) = synchronized(want) {
                want.entries.firstOrNull { (n, f) -> files[n]?.name != name(n, f) && n !in passed && n.substringBefore('.') !in away }?.let { it.key to it.value }
            } ?: break
            running = true
            if (!flow.value.running) synchronized(want) { tell(null) }
            when (copy(net, f)) {
                Got.HERE -> {
                    val to = File(dir, name(net, f))
                    synchronized(want) {
                        val was = files[net]
                        if (net in want) {
                            files = files + (net to to)
                            // (the version before)
                            if (was != null && was != to) was.delete()
                        } else to.delete()
                        tell(null)
                    }
                    runCatching { onSaved(net, f) }
                }
                Got.AWAY -> { away += net.substringBefore('.'); stuck = stuck ?: Stuck.AWAY }
                Got.FULL -> { stuck = Stuck.FULL; break }
                Got.NOT -> passed += net
            }
        }
        running = false
        synchronized(want) { tell(stuck) }
    }

    private enum class Got { HERE, AWAY, FULL, NOT }

    private fun copy(net: String, f: NetFile): Got {
        dir.mkdirs()
        val to = File(dir, name(net, f))
        if (fromCache(net, f, to)) return Got.HERE
        val part = File(dir, name(net, f) + PART)
        var at = part.length()
        if (at > f.size) { part.delete(); at = 0 }
        if (free() < f.size - at + SPARE) return Got.FULL
        var tries = 0
        try {
            RandomAccessFile(part, "rw").use { r ->
                r.seek(at)
                val b = ByteArray(BLOCK)
                while (at < f.size) {
                    if (!wanted(net)) return Got.NOT
                    val n = try {
                        val from = fs(net.substringBefore('.')) ?: return Got.AWAY
                        from.read(f.path, at, b, 0, minOf(b.size.toLong(), f.size - at).toInt())
                    } catch (e: IOException) {
                        if (e is NetError && (e.kind == NetError.NO_FOLDER)) return Got.NOT
                        if (++tries >= NetRange.TRIES) return Got.AWAY
                        pause(NetRange.BACKOFF_MS * tries)
                        continue
                    }
                    // (shorter than the scan said: another file by now, the next scan sees it)
                    if (n <= 0) { part.delete(); return Got.NOT }
                    r.write(b, 0, n)
                    at += n
                    tries = 0
                }
            }
        } catch (_: IOException) {
            return Got.FULL
        }
        return if (part.renameTo(to)) Got.HERE else Got.NOT
    }

    /** The bytes the saved songs take. Not the main thread. */
    fun used(): Long = dir.listFiles().orEmpty().filter { it.name != LIST }.sumOf { it.length() }

    /** Songs are being copied right now. */
    val busy: Boolean get() = running

    companion object {
        /** In filesDir. */
        const val DIR = "netkeep"
        private const val LIST = "list.json"
        private const val PART = ".part"
        private const val BLOCK = 512 * 1024
        /** Left free on the phone. */
        private const val SPARE = 500L * 1024 * 1024
        private val SONG = Regex("[0-9a-f]{8}\\.[0-9a-f]+--?\\d+-\\d+")
    }
}
