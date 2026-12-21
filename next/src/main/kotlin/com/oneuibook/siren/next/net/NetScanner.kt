package com.oneuibook.siren.next.net

/**
 * The two-step scan of one server (plan 5.1).
 *
 * 1. [list]: the chosen folders are walked; every music file's path, size and time is kept. Files seen before keep
 *    their key and tags when they did not change; a file that vanished and one that appeared with the same name and
 *    size are the same song moved (its key, so its lyrics and likes, go with it).
 * 2. [tag]: the files not read yet get their tags, one at a time; a new file whose tags, size and length match a vanished
 *    one takes that one's key too (a renamed file). [progress] is told after each batch so the songs show as they come.
 *
 * Pure: the server is a [NetFs], the tags come from [tags]; it can stop between files ([cancel]).
 */
class NetScanner(
    private val fs: NetFs,
    private val roots: List<String>,
    private val tags: (NetEntry) -> NetTags?,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /** Files of the last index that [list] did not find again: [tag] may still match a renamed one to them. */
    private var vanished: List<NetFile> = emptyList()
    /** Keys [list] made for files it saw for the first time (only those may turn out to be a renamed one). */
    private var freshKeys: Set<String> = emptySet()

    /** Folders walked at most this deep below a root, and at most this many files (a whole disk picked by mistake). */
    var maxDepth = 16
    var maxFiles = 200_000

    /** Step 1. Throws [java.io.IOException] when a root cannot be read (a sub-folder that cannot be read is passed over). */
    fun list(old: NetIndex, cancel: () -> Boolean = { false }): NetIndex {
        val found = ArrayList<NetEntry>()
        val covers = HashMap<String, String>()
        val seenDirs = HashSet<String>()
        for (root in roots.map(::netCleanPath).distinct()) {
            // (a root inside another root is walked once)
            if (roots.map(::netCleanPath).any { it != root && (it.isEmpty() || root.startsWith("$it/")) }) continue
            val stack = ArrayDeque<Pair<String, Int>>()
            stack.addLast(root to 0)
            var first = true
            while (stack.isNotEmpty() && found.size < maxFiles) {
                if (cancel()) throw java.io.InterruptedIOException("cancelled")
                val (dir, depth) = stack.removeLast()
                if (!seenDirs.add(dir)) continue
                val l = try { fs.list(dir) } catch (e: java.io.IOException) { if (first) throw e else continue }
                first = false
                val images = ArrayList<String>()
                for (e in l.sortedBy { it.name }) {
                    when {
                        e.dir -> if (!NetNames.skipDir(e.name) && depth < maxDepth) stack.addLast(e.path to depth + 1)
                        NetNames.isAudio(e.name) -> found += e
                        NetNames.isImage(e.name) -> images += e.name
                    }
                }
                NetNames.cover(images)?.let { covers[dir] = netJoin(dir, it) }
            }
        }
        val byPath = old.files.associateBy { it.path }
        val keep = HashSet<String>()
        val out = ArrayList<NetFile>(found.size)
        val fresh = ArrayList<NetEntry>()
        for (e in found) {
            val o = byPath[e.path]
            if (o == null) { fresh += e; continue }
            keep += o.key
            out += if (o.size == e.size && o.modified == e.modified) o else NetFile(o.key, e.path, e.size, e.modified, o.added)
        }
        // (moved: the same file name and size as one that is gone)
        val gone = old.files.filter { it.key !in keep && it.path !in found.mapTo(HashSet()) { f -> f.path } }.toMutableList()
        val nowS = now() / 1000
        val used = HashSet(keep)
        val made = HashSet<String>()
        for (e in fresh) {
            val m = gone.firstOrNull { it.size == e.size && it.path.substringAfterLast('/') == e.name }
            if (m != null) {
                gone.remove(m); used += m.key
                out += m.copy(path = e.path, modified = e.modified)
                continue
            }
            out += NetFile(newKey(e.path, used).also { made += it }, e.path, e.size, e.modified, nowS)
        }
        vanished = gone
        freshKeys = made
        return NetIndex(out, covers, now())
    }

    /**
     * Step 2: the files of [index] not read yet get their tags; [progress] gets the index so far after every [batch]
     * files. Stops (and hands back what it has) when [cancel] says so.
     */
    fun tag(index: NetIndex, batch: Int = 25, cancel: () -> Boolean = { false }, progress: (NetIndex) -> Unit = {}): NetIndex {
        val files = index.files.toMutableList()
        val used = files.mapTo(HashSet()) { it.key }
        var n = 0
        for (i in files.indices) {
            val f = files[i]
            if (f.tagged) continue
            if (cancel()) break
            val t = runCatching { tags(NetEntry(f.path, f.path.substringAfterLast('/'), false, f.size, f.modified)) }.getOrNull()
            var nf = f.withTags(t)
            // (renamed: same size, title, artist and length as one that is gone; only for a file new in this scan)
            if (t != null && t.title.isNotBlank()) {
                val m = vanished.firstOrNull { v ->
                    v.tagged && v.size == f.size && v.title == nf.title && v.artist == nf.artist && kotlin.math.abs(v.durationMs - nf.durationMs) <= 1000
                }
                if (m != null && f.key in freshKeys && m.key !in used) {
                    vanished = vanished - m
                    used.remove(f.key); used += m.key
                    nf = nf.copy(key = m.key, added = m.added)
                }
            }
            files[i] = nf
            if (++n % batch == 0) progress(index.copy(files = files.toList()))
        }
        return index.copy(files = files)
    }

    private fun newKey(path: String, used: MutableSet<String>): String {
        var k = NetNames.hash(path)
        var n = 1
        while (k in used) k = NetNames.hash(path + "#" + n++)
        used += k
        return k
    }
}
