package com.oneuibook.siren.next.net

import java.io.IOException

/**
 * A music server in memory for the tests (plan 11 "FakeFs"): files by path with their bytes and times; folders are
 * whatever the paths imply. [failReads] makes that many next reads fail (a dropped connection), [down] fails everything.
 */
class FakeFs : NetFs {
    class F(var bytes: ByteArray, var modified: Long)

    val files = LinkedHashMap<String, F>()
    var failReads = 0
    var down = false
    var reads = 0
    var lists = 0
    val unreadable = HashSet<String>()
    private val shut = java.util.concurrent.CountDownLatch(1)
    /** Closed, or about to be: the app closes a server's connection on a thread of its own. */
    fun closes() = shut.await(5, java.util.concurrent.TimeUnit.SECONDS)

    fun put(path: String, bytes: ByteArray = ByteArray(1000) { (it % 251).toByte() }, modified: Long = 1000L) { files[path] = F(bytes, modified) }

    override fun list(dir: String): List<NetEntry> {
        if (down) throw NetError(NetError.UNREACHABLE, "down")
        if (dir in unreadable) throw IOException("cannot read $dir")
        lists++
        val pre = if (dir.isEmpty()) "" else "$dir/"
        if (dir.isNotEmpty() && files.keys.none { it.startsWith(pre) }) throw NetError(NetError.NO_FOLDER, "no $dir")
        val out = LinkedHashMap<String, NetEntry>()
        for ((p, f) in files) {
            if (!p.startsWith(pre)) continue
            val rest = p.substring(pre.length)
            val name = rest.substringBefore('/')
            out[name] = if (rest.contains('/')) NetEntry(pre + name, name, true, 0, 0) else NetEntry(p, name, false, f.bytes.size.toLong(), f.modified)
        }
        return out.values.toList()
    }

    override fun stat(path: String): NetEntry? {
        if (down) throw NetError(NetError.UNREACHABLE, "down")
        val f = files[path] ?: return null
        return NetEntry(path, path.substringAfterLast('/'), false, f.bytes.size.toLong(), f.modified)
    }

    override fun read(path: String, pos: Long, buf: ByteArray, off: Int, len: Int): Int {
        if (down) throw NetError(NetError.UNREACHABLE, "down")
        if (failReads > 0) { failReads--; throw IOException("connection dropped") }
        reads++
        val f = files[path] ?: throw NetError(NetError.NO_FOLDER, "no $path")
        if (pos >= f.bytes.size) return -1
        val n = minOf(len, f.bytes.size - pos.toInt())
        System.arraycopy(f.bytes, pos.toInt(), buf, off, n)
        return n
    }

    override fun close() { shut.countDown() }
}
