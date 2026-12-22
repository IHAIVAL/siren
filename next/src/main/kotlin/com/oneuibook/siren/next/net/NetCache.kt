package com.oneuibook.siren.next.net

import android.media.MediaDataSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor

/**
 * The play cache (plan 6, user card 12-22 "캐시 켬, 기본 1GB"): the playing song and the one after it are copied whole
 * into [dir] while the first one plays, so Wi-Fi may drop and a song heard again needs no server. At most [limit] bytes
 * (0: off); the songs not heard for longest go first. Only files of the user's own servers come here, never a
 * YouTube Music stream.
 *
 * A song is kept as "<server>.<key>-<modified>-<size>": one changed on its server is not the kept one any more.
 */
class NetCache(
    private val dir: File,
    private val limit: () -> Long,
    /** Copies one song at a time. */
    private val io: Executor,
    private val clock: () -> Long = System::currentTimeMillis,
    private val free: () -> Long = { dir.usableSpace },
    private val pause: (Long) -> Unit = { Thread.sleep(it) },
) {
    /** A song to copy: [net] ("<server>.<key>"), its file, and its server's reader (null: not to be had). */
    class Want(val net: String, val file: NetFile, val fs: () -> NetFs?)

    private class Fill(val part: File) { @Volatile var written = 0L }

    private val version = MutableStateFlow(0)
    /** The kept songs' file names, for [has]. */
    @Volatile private var names: Set<String> = emptySet()
    /** Raised when a song came into the cache or left it. */
    val changes: StateFlow<Int> = version

    @Volatile private var wanted: List<Want> = emptyList()
    private val fills = ConcurrentHashMap<String, Fill>()

    private fun name(net: String, f: NetFile) = "$net-${f.modified}-${f.size}"

    /** Takes away what an earlier run left half copied. */
    fun tidy() = io.execute { dir.listFiles()?.filter { it.name.endsWith(PART) }?.forEach { it.delete() }; trim(); changed() }

    /** Whether the whole song [net] is on the phone, without asking the storage (lists ask for every row). */
    fun has(net: String, f: NetFile): Boolean = name(net, f) in names

    private fun changed() { names = kept().mapTo(HashSet()) { it.name }; version.value++ }

    /** The whole song [net] on the phone, or null. */
    fun whole(net: String, f: NetFile): File? = File(dir, name(net, f)).takeIf { it.length() == f.size && f.size > 0 }

    /** Hands the whole song [net] over to [to] (it is to stay on the phone, [NetKeep]); false when it isn't here. */
    fun handOver(net: String, f: NetFile, to: File): Boolean {
        val k = whole(net, f) ?: return false
        return k.renameTo(to).also { if (it) changed() }
    }

    /** The kept song [net] for the player (it now counts as just heard), or null. */
    fun open(net: String, f: NetFile): KeptSource? {
        val k = whole(net, f) ?: return null
        k.setLastModified(clock())
        return runCatching { KeptSource(k) }.getOrNull()
    }

    /** [len] bytes of the song [net] from [from], if they are here already (a song still being copied: its first part). */
    fun read(net: String, f: NetFile, from: Long, len: Int): ByteArray? {
        val n = name(net, f)
        val file = whole(net, f) ?: fills[n]?.takeIf { it.written >= from + len }?.part ?: return null
        return runCatching { RandomAccessFile(file, "r").use { r -> r.seek(from); ByteArray(len).also { r.readFully(it) } } }.getOrNull()
    }

    /** The songs to have here now, the playing one first; a copy of any other stops. */
    fun want(l: List<Want>) {
        wanted = l
        for (w in l) io.execute { fill(w) }
    }

    /** The server is back: what was wanted and isn't here is copied on from where it stopped. */
    fun again() = want(wanted)

    private fun isWanted(w: Want, n: String) = wanted.any { name(it.net, it.file) == n && it.net == w.net }

    private fun fill(w: Want) {
        val n = name(w.net, w.file)
        // (what is left of songs no longer wanted)
        for ((k, v) in fills) if (wanted.none { name(it.net, it.file) == k }) { fills.remove(k); v.part.delete() }
        val size = w.file.size
        if (!isWanted(w, n) || size <= 0 || size > limit() || whole(w.net, w.file) != null) return
        dir.mkdirs()
        val out = fills[n] ?: Fill(File(dir, n + PART)).also { it.part.delete(); fills[n] = it }
        if (free() < size - out.written + SPARE) return
        val fs = w.fs() ?: return
        var tries = 0
        try {
            RandomAccessFile(out.part, "rw").use { r ->
                r.seek(out.written)
                val b = ByteArray(BLOCK)
                while (out.written < size) {
                    if (!isWanted(w, n)) return
                    val got = try {
                        fs.read(w.file.path, out.written, b, 0, minOf(b.size.toLong(), size - out.written).toInt())
                    } catch (e: IOException) {
                        // (kept as far as it came: [again] goes on from there)
                        if (++tries >= NetRange.TRIES) return
                        pause(NetRange.BACKOFF_MS * tries)
                        continue
                    }
                    // (shorter than the scan said: another file by now)
                    if (got <= 0) { fills.remove(n); out.part.delete(); return }
                    r.write(b, 0, got)
                    out.written += got
                    tries = 0
                }
            }
        } catch (_: IOException) {
            // (the phone's storage: nothing kept of it)
            fills.remove(n); out.part.delete(); return
        }
        // (an older version of the same song goes)
        dir.listFiles()?.filter { it.name.startsWith(w.net + "-") && it != out.part }?.forEach { it.delete() }
        val to = File(dir, n)
        if (out.part.renameTo(to)) to.setLastModified(clock()) else out.part.delete()
        fills.remove(n)
        trim()
        changed()
    }

    /** Down to [limit]: the songs not heard for longest go first, the wanted ones last. */
    private fun trim() {
        val keep = wanted.mapTo(HashSet()) { name(it.net, it.file) }
        val l = kept().sortedWith(compareBy({ it.name in keep }, { it.lastModified() }))
        var sum = l.sumOf { it.length() }
        val max = limit()
        for (f in l) { if (sum <= max) break; sum -= f.length(); f.delete() }
    }

    private fun kept(): List<File> = dir.listFiles()?.filter { !it.name.endsWith(PART) } ?: emptyList()

    /** The bytes the kept songs take. Not the main thread. */
    fun used(): Long = kept().sumOf { it.length() }

    /** The limit was changed. */
    fun limitChanged() = io.execute { trim(); changed() }

    /** Every kept song goes ([server]: only that one's). */
    fun clear(server: String? = null) {
        wanted = wanted.filter { server != null && !it.net.startsWith("$server.") }
        io.execute {
            for ((k, v) in fills) if (server == null || k.startsWith("$server.")) { fills.remove(k); v.part.delete() }
            kept().filter { server == null || it.name.startsWith("$server.") }.forEach { it.delete() }
            changed()
        }
    }

    companion object {
        /** In cacheDir. */
        const val DIR = "netcache"
        /** The most it may take, in MB (0: off). */
        const val PREF = "net_cache_mb"
        const val DEFAULT_MB = 1024
        /** What the setting offers, in MB. */
        val STEPS = listOf(0, 512, 1024, 2048, 4096, 8192)
        private const val PART = ".part"
        private const val BLOCK = 512 * 1024
        /** Left free on the phone. */
        private const val SPARE = 300L * 1024 * 1024
    }
}

/** A song kept on the phone as the player's (or tag reader's) data source; it plays on even if the file is taken away. */
class KeptSource(file: File) : MediaDataSource() {
    private val r = RandomAccessFile(file, "r")
    private val length = r.length()

    @Synchronized
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (size <= 0) return 0
        if (position >= length) return -1
        r.seek(position)
        return r.read(buffer, offset, size)
    }

    override fun getSize(): Long = length
    @Synchronized
    override fun close() = r.close()
}
