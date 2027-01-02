package com.oneuibook.siren.next.ci

import android.system.Os
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.locks.LockSupport

/**
 * docs/STUTTER_ROUND5_PLAN.md W0-2 and W0-6: whether the RenderThread works or waits while the player moves, and where. The
 * record had only how long a frame's drawing took: 14 to 17 ms on the lyrics' way of one build that took 3 ms another day.
 *
 * Read from this app's own `/proc/self/task`, so it needs no permission and no developer option. Test builds only, on a thread
 * of its own: for each movement what the RenderThread ran and how long it waited for a core; for those looked at closely (the
 * lyrics' ways) also every [EVERY_NS] the system call it is in, its page faults, and which threads worked most. What cannot be
 * read is said to be so; nothing is changed to make it readable. Names of code and of device files only: nothing of the song or
 * the user (a common file is "file").
 */
internal object RenderWatch {
    private const val EVERY_NS = 4_000_000L
    /** How often a way not looked at closely asks whether it is over. */
    private const val STEP_NS = 50_000_000L
    /** A way that never ends (its end was not told) is given up. */
    private const val MOST_NS = 30_000_000_000L
    /** Linux counts a thread's user and kernel time, as `stat` tells it, in hundredths of a second. */
    private const val TICK_MS = 10L
    private const val WORKERS = 6
    private const val PLACES = 5

    /** What the ways of one name came to. Guarded by itself. */
    class Sum {
        var ways = 0
        /** Those of them whose time could not be read: in no sum here, so in no share or average either. */
        var unread = 0
        var spanNs = 0L; var ranNs = 0L; var waitedNs = 0L
        /** The main thread in the same ways, those it was read at both ends of: how long they were, what it ran, and how long it waited for a core. */
        var mainSpanNs = 0L; var mainRanNs = 0L; var mainWaitedNs = 0L
        /** Those looked at closely whose `stat` was read at both ends: how many, their share of the time, and what only they tell. */
        var closeWays = 0; var closeNs = 0L; var userMs = 0L; var kernelMs = 0L; var minor = 0L; var major = 0L
        var looks = 0
        /** What could not be read, each by itself: ways without the main thread's time; `stat` of those looked at closely; looks without an answer; threads there before whose time was missing at one end. */
        var mainUnread = 0; var closeUnread = 0; var looksUnread = 0; var threadsUnread = 0
        val where = HashMap<String, Int>()
        val threads = HashMap<String, Long>()
        /** What could not be read ("syscall"). */
        val dark = LinkedHashSet<String>()
    }

    /** [tail]: how long after its end the RenderThread is still looked at for [during], in no sum. */
    private class Way(val sum: Sum, val close: Boolean, val tail: Long) { @Volatile var until = Long.MAX_VALUE }

    // ---- the last looks with their times, for a frame looked at by itself ([during]; guarded by lookAt) ----
    private const val LOOKS = 1024
    private val lookAt = LongArray(LOOKS)
    private val lookWas = arrayOfNulls<String>(LOOKS)
    private var lookHead = 0
    private fun kept(at: Long, place: String) = synchronized(lookAt) { lookAt[lookHead] = at; lookWas[lookHead] = place; lookHead = (lookHead + 1) % LOOKS }

    /**
     * Where the RenderThread was from [from] to [to] (System.nanoTime), the most first: "ioctl kgsl-3d0 61 %, running 22 % (18 looks)"; null: nobody
     * looked then. The record of 2027-01-02 had frames of 105 to 190 ms after folds and turns whose time was all the RenderThread's, and not
     * whether it worked or waited in them.
     */
    fun during(from: Long, to: Long): String? = synchronized(lookAt) {
        val of = HashMap<String, Int>()
        for (i in 0 until LOOKS) lookWas[i]?.takeIf { lookAt[i] in from..to }?.let { of.merge(it, 1, Int::plus) }
        val n = of.values.sum()
        if (n == 0) null else of.entries.sortedByDescending { it.value }.take(PLACES).joinToString { "${it.key} ${Math.round(100f * it.value / n)} %" } + " ($n looks)"
    }

    /** Where the threads are read (a test's own folder). */
    @Volatile internal var tasks = File("/proc/self/task")
    /** The main thread's number, which is the process' own (a test's: its own; null: there is no Android). */
    @Volatile internal var mainThread: () -> String? = ::ownNumber
    /** What watching costs, measured ([WayTrial]'s pair): movements begun while this is set are not looked at at all. */
    @Volatile internal var off = false
    private val waiting = ConcurrentLinkedQueue<Way>()
    @Volatile private var thread: Thread? = null
    @Volatile private var newest: Way? = null

    /** From the first window on. */
    fun start() {
        if (thread != null) return
        thread = Thread({ while (true) { val w = waiting.poll(); if (w == null) LockSupport.park(this) else follow(w) } }, OWN).apply { isDaemon = true; start() }
    }

    /** A movement begins; what it comes to goes to [sum]. [close]: looked at every [EVERY_NS], and for [tail] ns after it ([during]). Costs the caller nothing but the word. */
    fun began(sum: Sum, close: Boolean, tail: Long = 0L) {
        val t = thread ?: return
        newest?.let { if (it.until == Long.MAX_VALUE) it.until = System.nanoTime() }
        if (off) { newest = null; return }
        val w = Way(sum, close, tail)
        newest = w
        waiting += w
        LockSupport.unpark(t)
    }

    /** The movement of [sum] ends at [at] (a finger's: goes on until then, unless it is told again). */
    fun ends(sum: Sum, at: Long) { newest?.takeIf { it.sum === sum }?.let { it.until = at; LockSupport.unpark(thread) } }

    private fun follow(w: Way) {
        val tid = renderThread()
        val from = System.nanoTime()
        val a = tid?.let { sched(it) }
        val main = mainThread(); val m = main?.let { sched(it) }
        val s = if (w.close) tid?.let { stat(it) } else null
        val all = if (w.close) everyone() else null
        val look = if (w.close && tid != null) Look(tid) else null
        try {
            while (true) {
                val now = System.nanoTime()
                if (now >= w.until || waiting.isNotEmpty() || now - from > MOST_NS) break
                look?.at(w.sum)
                LockSupport.parkNanos(this, minOf(if (w.close) EVERY_NS else STEP_NS, w.until - now))
            }
            summed(w, tid, main, from, a, m, s, all)
            if (w.tail > 0L) while (look != null && waiting.isEmpty() && System.nanoTime() < w.until + w.tail) { look.at(null); LockSupport.parkNanos(this, EVERY_NS) }
        } finally { look?.close() }
    }

    /** The way [w], over now, goes to its sum; what was read as it began: the RenderThread's time [a] and [s], the main one's [m], everyone's [all]. */
    private fun summed(w: Way, tid: String?, main: String?, from: Long, a: Pair<Long, Long>?, m: Pair<Long, Long>?, s: Stat?, all: Map<String, One>?) {
        val b = tid?.let { sched(it) }
        val n = if (m != null) sched(main!!) else null
        val span = System.nanoTime() - from
        val z = if (s != null) stat(tid!!) else null
        val end = if (all != null) everyone() else null
        synchronized(w.sum) {
            val sum = w.sum
            sum.ways++
            if (m != null && n != null) { sum.mainSpanNs += span; sum.mainRanNs += n.first - m.first; sum.mainWaitedNs += n.second - m.second }
            else if (main != null) sum.mainUnread++
            if (a == null || b == null) { sum.unread++; sum.dark += if (tid == null) "RenderThread" else "schedstat"; return }
            sum.spanNs += span; sum.ranNs += b.first - a.first; sum.waitedNs += b.second - a.second
            if (!w.close) return
            if (s == null || z == null) { sum.closeUnread++; sum.dark += "stat" }
            else { sum.closeWays++; sum.closeNs += span; sum.userMs += (z.user - s.user) * TICK_MS; sum.kernelMs += (z.kernel - s.kernel) * TICK_MS; sum.minor += z.minor - s.minor; sum.major += z.major - s.major }
            for ((id, t) in end!!) {
                val was = all!![id]
                if (t.ran == null || was != null && was.ran == null && was.same(t)) sum.threadsUnread++
                val d = ranSince(was, t); if (d > 0L) sum.threads.merge(t.name, d, Long::plus)
            }
        }
    }

    /**
     * What the thread [b] ran since it was [a] (null: it was not there). Its count goes from its making, so one made since tells
     * all of it, also where it was given the number of one that had ended; one there before whose count could not be read, nothing.
     */
    internal fun ranSince(a: One?, b: One): Long {
        val to = b.ran ?: return 0L
        return if (a == null || !a.same(b)) to else a.ran?.let { to - it } ?: 0L
    }

    /** "    RenderThread: ran 310 of 420 ms …", and for ways looked at closely where it was and who else worked; "" with none. */
    fun lines(sum: Sum): String = synchronized(sum) {
        if (sum.ways == 0) return ""
        val sb = StringBuilder("    RenderThread")
        if (sum.spanNs == 0L) return sb.append(": ").append(sum.dark.joinToString()).append(" not readable\n").append(mainLine(sum)).toString()
        sb.append(": ran ").append(ms(sum.ranNs)).append(" of ").append(ms(sum.spanNs)).append(" ms")
        if (sum.closeWays > 0) sb.append(" (user ").append(sum.userMs).append(", kernel ").append(sum.kernelMs).append(")")
        sb.append(", waited for a core ").append(ms(sum.waitedNs)).append(", slept ").append(ms((sum.spanNs - sum.ranNs - sum.waitedNs).coerceAtLeast(0L)))
        if (sum.closeWays > 0) sb.append("; page faults ").append(sum.minor).append(" small, ").append(sum.major).append(" large")
        if (sum.looks > 0) sb.append("; where: ").append(places(sum)).append(" (").append(sum.looks).append(" looks)")
        sb.append(dark(sum))
        sb.append('\n').append(mainLine(sum))
        if (sum.threads.isNotEmpty()) sb.append("    threads at work, ms: ")
            .append(sum.threads.entries.sortedByDescending { it.value }.take(WORKERS).joinToString { "${it.key} ${ms(it.value)}" }).append('\n')
        sb.append(unread(sum)).toString()
    }

    /** "    main thread: ran 120 of 420 ms, waited for a core 8"; "" where it was never read. */
    private fun mainLine(sum: Sum): String =
        if (sum.mainSpanNs == 0L) "" else "    main thread: ran ${ms(sum.mainRanNs)} of ${ms(sum.mainSpanNs)} ms, waited for a core ${ms(sum.mainWaitedNs)}\n"

    /** "    left out, not read: RenderThread 1 of 3 ways, its stat 1 of 2, looks 4 of 104": none of it is in the numbers above; "" where all was read. */
    private fun unread(sum: Sum): String = listOfNotNull(
        "RenderThread ${sum.unread} of ${sum.ways} ways".takeIf { sum.unread > 0 }, "main thread ${sum.mainUnread} of ${sum.ways} ways".takeIf { sum.mainUnread > 0 },
        "stat ${sum.closeUnread} of ${sum.closeWays + sum.closeUnread}".takeIf { sum.closeUnread > 0 }, "looks ${sum.looksUnread} of ${sum.looks + sum.looksUnread}".takeIf { sum.looksUnread > 0 },
        "other threads ${sum.threadsUnread}".takeIf { sum.threadsUnread > 0 },
    ).let { if (it.isEmpty()) "" else it.joinToString(prefix = "    left out, not read: ", postfix = "\n") }

    /** [sums] taken together. */
    fun joined(sums: Collection<Sum>): Sum = Sum().also { all ->
        for (s in sums) synchronized(s) {
            all.ways += s.ways; all.unread += s.unread; all.closeWays += s.closeWays; all.spanNs += s.spanNs; all.ranNs += s.ranNs; all.waitedNs += s.waitedNs
            all.closeNs += s.closeNs; all.userMs += s.userMs; all.kernelMs += s.kernelMs; all.minor += s.minor; all.major += s.major
            all.mainSpanNs += s.mainSpanNs; all.mainRanNs += s.mainRanNs; all.mainWaitedNs += s.mainWaitedNs
            all.mainUnread += s.mainUnread; all.closeUnread += s.closeUnread; all.looksUnread += s.looksUnread; all.threadsUnread += s.threadsUnread
            all.looks += s.looks; all.dark += s.dark
            for ((k, v) in s.where) all.where.merge(k, v, Int::plus)
            for ((k, v) in s.threads) all.threads.merge(k, v, Long::plus)
        }
    }

    /** One line's worth of [lines]: "ran 48 % (kernel 30), waited for a core 2, slept 50; faults a way 210; where: ioctl kgsl 35 %, futex 30 %". */
    fun shares(sum: Sum): String = synchronized(sum) {
        if (sum.spanNs == 0L) return if (sum.ways == 0) "not looked at" else sum.dark.joinToString() + " not readable"
        fun of(ns: Long, all: Long) = Math.round(100.0 * ns / all)
        "ran ${of(sum.ranNs, sum.spanNs)} %" + (if (sum.closeNs > 0) " (kernel ${of(sum.kernelMs * 1_000_000L, sum.closeNs)})" else "") +
            ", waited for a core ${of(sum.waitedNs, sum.spanNs)}, slept ${of((sum.spanNs - sum.ranNs - sum.waitedNs).coerceAtLeast(0L), sum.spanNs)}" + (if (sum.closeWays > 0) "; faults a way ${sum.minor / sum.closeWays}" else "") +
            (if (sum.looks > 0) "; where: " + places(sum) else "") + dark(sum)
    }

    /** " | main thread ran 21 %, waited for a core 2", and what this watching itself ran where all threads were looked at; "" where neither was read. */
    fun others(sum: Sum): String = synchronized(sum) {
        (if (sum.mainSpanNs == 0L) "" else " | main thread ran ${Math.round(100.0 * sum.mainRanNs / sum.mainSpanNs)} %, waited for a core ${Math.round(100.0 * sum.mainWaitedNs / sum.mainSpanNs)}") +
            (sum.threads[OWN]?.takeIf { sum.spanNs > 0L }?.let { String.format(Locale.US, " | this watching ran %.1f %%", 100.0 * it / sum.spanNs) } ?: "")
    }

    /** "; not readable: stat (1 of 3 ways left out)"; "" where all was read. */
    private fun dark(sum: Sum): String =
        if (sum.dark.isEmpty()) "" else "; not readable: " + sum.dark.joinToString() + if (sum.unread > 0) " (${sum.unread} of ${sum.ways} ways left out)" else ""

    /** "ioctl kgsl 61 %, running 22 %": the shares of [sum]'s looks, the most first. */
    fun places(sum: Sum): String = synchronized(sum) {
        sum.where.entries.sortedByDescending { it.value }.take(PLACES).joinToString { "${it.key} ${Math.round(100f * it.value / sum.looks)} %" }
    }

    private fun ms(ns: Long) = String.format(Locale.US, "%.0f", ns / 1e6)

    // ---- the files ----

    private var tidWas: String? = null

    private fun name(tid: String): String? = runCatching { File(tasks, "$tid/comm").readText().trim() }.getOrNull()

    /** The thread that draws the app's windows; it is made with the first of them and stays. */
    internal fun renderThread(): String? {
        tidWas?.let { if (name(it) == RENDER) return it }
        return tasks.list()?.firstOrNull { name(it) == RENDER }.also { tidWas = it }
    }

    /** What [tid] ran and how long it waited for a core since it was made, ns (`schedstat`'s first two). */
    internal fun sched(tid: String): Pair<Long, Long>? = runCatching {
        File(tasks, "$tid/schedstat").readText().trim().split(' ').let { it[0].toLong() to it[1].toLong() }
    }.getOrNull()

    internal class Stat(val state: Char, val minor: Long, val major: Long, val user: Long, val kernel: Long)

    internal fun stat(tid: String): Stat? = runCatching { statOf(File(tasks, "$tid/stat").readText()) }.getOrNull()

    /** Of proc(5)'s line, whose second word, the thread's name, may hold anything: the numbers after its last bracket. */
    internal fun statOf(line: String): Stat {
        val f = line.substring(line.lastIndexOf(')') + 2).trim().split(' ')
        return Stat(f[0][0], f[7].toLong(), f[9].toLong(), f[11].toLong(), f[12].toLong())
    }

    /** A thread as it was found: [made], when it was made (in the system's ticks; -1: not told), and what it [ran] since, ns (null: not readable). */
    internal class One(val name: String, val made: Long, val ran: Long?) {
        /** [o], found later under the same number, is this thread. One made in this one's place has another time, or ran less than it had. */
        fun same(o: One) = name == o.name && (made < 0 || o.made < 0 || made == o.made) && (ran == null || o.ran == null || o.ran >= ran)
    }

    /** Every thread by its number. Its name and when it was made are in one file, so this reads no more than the name alone would. */
    private fun everyone(): Map<String, One> {
        val out = HashMap<String, One>()
        for (t in tasks.list().orEmpty()) out[t] = one(t) ?: continue
        return out
    }

    internal fun one(tid: String): One? {
        val ran = sched(tid)?.first
        val line = runCatching { File(tasks, "$tid/stat").readText() }.getOrNull()
        val told = line?.let { l -> runCatching { One(l.substring(l.indexOf('(') + 1, l.lastIndexOf(')')), l.substring(l.lastIndexOf(')') + 2).trim().split(' ')[19].toLong(), ran) }.getOrNull() }
        return told ?: name(tid)?.let { One(it, -1L, ran) }
    }

    /** The open file of [tid]'s system call, read again and again. */
    private class Look(private val tid: String) {
        private val file = runCatching { RandomAccessFile(File(tasks, "$tid/syscall"), "r") }.getOrNull()
        private val buf = ByteArray(256)
        private val fds = HashMap<Long, String>()

        /** [sum]: null: only for [during]. */
        fun at(sum: Sum?) {
            val said = runCatching { file?.let { it.seek(0); val n = it.read(buf); if (n > 0) String(buf, 0, n, Charsets.US_ASCII).trim() else null } }.getOrNull()
            val place = said?.let { placeOf(it) { fd -> fds.getOrPut(fd) { fileOf(fd) } } }
            if (place != null) kept(System.nanoTime(), place)
            if (sum != null) synchronized(sum) {
                if (place == null) { sum.looksUnread++; sum.dark += "syscall"; return }
                sum.looks++
                sum.where.merge(place, 1, Int::plus)
            }
        }

        fun close() { runCatching { file?.close() } }
    }

    /**
     * Where a thread is by its `syscall` line [said]: "running", or the call's name ("29 0x4f …": ioctl) with what its first
     * number is where that is an open file ("ioctl kgsl-3d0"). The numbers are arm64's; another machine's are told as they are.
     */
    internal fun placeOf(said: String, arm: Boolean = ARM, file: (Long) -> String): String {
        if (said.startsWith("running")) return "running"
        val w = said.split(' ')
        val nr = w[0].toIntOrNull() ?: return "?"
        // (stopped outside a call: a page being brought in)
        if (nr < 0) return "in no call"
        val call = (if (arm) CALLS[nr] else null) ?: return "call $nr"
        val fd = if (call in OF_A_FILE) w.getOrNull(1)?.removePrefix("0x")?.toLongOrNull(16) else null
        return if (fd == null || fd > 65_535) call else call + " " + file(fd)
    }

    private fun fileOf(fd: Long): String = kindOf(runCatching { Os.readlink("/proc/self/fd/$fd") }.getOrDefault(""))

    /** What an open file is, without the name of a common one: "kgsl-3d0", "binder", "sync_file", "dmabuf", "socket", "file". */
    internal fun kindOf(link: String): String = when {
        link.startsWith("/dev/") -> link.removePrefix("/dev/").substringBefore('/').let { if (it == "binderfs") "binder" else it }.take(24)
        link.startsWith("anon_inode:") -> link.removePrefix("anon_inode:").trim('[', ']').take(24)
        link.startsWith("/dmabuf") -> "dmabuf"
        link.startsWith("socket:") -> "socket"
        link.startsWith("pipe:") -> "pipe"
        link.isEmpty() -> "closed"
        else -> "file"
    }

    private const val RENDER = "RenderThread"
    private const val OWN = "siren-render"
    private fun ownNumber(): String? = runCatching { android.os.Process.myPid() }.getOrNull()?.takeIf { it > 0 }?.toString()
    // (asked for only once it is needed: a test on a plain JVM has none, and the player's own movements come through here)
    private val ARM by lazy { @Suppress("UNNECESSARY_SAFE_CALL") android.os.Build.SUPPORTED_ABIS?.firstOrNull()?.startsWith("arm64") == true }
    /** arm64's numbers (asm-generic/unistd.h) of what a drawing thread calls. */
    private val CALLS = mapOf(20 to "epoll_create", 21 to "epoll_ctl", 22 to "epoll_pwait", 23 to "dup", 24 to "dup3", 25 to "fcntl", 29 to "ioctl", 46 to "ftruncate",
        56 to "openat", 57 to "close", 62 to "lseek", 63 to "read", 64 to "write", 65 to "readv", 66 to "writev", 67 to "pread64", 72 to "pselect6", 73 to "ppoll", 80 to "fstat",
        98 to "futex", 101 to "nanosleep", 113 to "clock_gettime", 115 to "clock_nanosleep", 124 to "sched_yield", 131 to "tgkill", 167 to "prctl", 206 to "sendto", 207 to "recvfrom",
        211 to "sendmsg", 212 to "recvmsg", 215 to "munmap", 216 to "mremap", 222 to "mmap", 226 to "mprotect", 233 to "madvise", 278 to "getrandom", 279 to "memfd_create")
    /** Those whose first number is an open file. */
    private val OF_A_FILE = setOf("ioctl", "read", "write", "readv", "writev", "fcntl", "close", "dup", "dup3", "pread64", "sendto", "recvfrom", "sendmsg", "recvmsg")

    internal fun clearForTest() { tasks = File("/proc/self/task"); tidWas = null; mainThread = ::ownNumber; off = false }
}
