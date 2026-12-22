package com.oneuibook.siren.next.net

import android.media.MediaDataSource
import java.io.IOException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * One server file read in ranges for the player while it plays (plan 6, the way [com.oneuibook.siren.next.ytm.YtmRange]
 * feeds a YouTube Music song): a few ranges in memory, the next ones fetched ahead on [ahead]. A range that fails is
 * tried again a few times (the connection comes back by itself, [NetFs]) before the player hears of it.
 *
 * [budget]: at most this many bytes fetched in all (tag reading: a file with a huge picture in it is not read whole).
 */
class NetRange(
    private val fs: NetFs,
    private val path: String,
    val size: Long,
    private val ahead: Executor,
    private val chunk: Int = CHUNK,
    private val aheadCount: Int = AHEAD,
    private val keep: Int = KEEP,
    private val budget: Long = Long.MAX_VALUE,
    /** Bytes (from, length) that are on the phone already ([NetCache.read]); null: read from the server. */
    private val kept: (Long, Int) -> ByteArray? = { _, _ -> null },
    /** A range was given up after its tries. */
    private val lost: (IOException) -> Unit = {},
    private val pause: (Long) -> Unit = { Thread.sleep(it) },
    /** Runs once, when it is closed. */
    private val done: () -> Unit = {},
) {
    /** Where the reader is (its range): a range far from it that waits its turn on [ahead] is let go ([NetFs.inOrder]). */
    @Volatile private var here = 0L
    private class Passed : IOException("no longer wanted")

    @Volatile private var closed = false
    @Volatile private var fetched = 0L

    private val chunks = object : LinkedHashMap<Long, CompletableFuture<ByteArray>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, CompletableFuture<ByteArray>>?) = size > maxOf(keep, aheadCount + 2)
    }

    /** Copies up to [len] bytes from [pos]; -1 past the end. Throws when the bytes could not be had. */
    fun read(pos: Long, buf: ByteArray, off: Int, len: Int): Int {
        if (closed) throw IOException("closed")
        if (len <= 0) return 0
        if (pos >= size) return -1
        val i = pos / chunk
        here = i
        val data = take(i)
        for (k in 1..aheadCount) if ((i + k) * chunk < size) chunkAt(i + k)
        val at = (pos - i * chunk).toInt()
        if (at >= data.size) return -1
        val n = minOf(len, data.size - at)
        System.arraycopy(data, at, buf, off, n)
        return n
    }

    private fun take(i: Long): ByteArray {
        val f = chunkAt(i)
        try {
            return f.get(WAIT_S, TimeUnit.SECONDS)
        } catch (e: ExecutionException) {
            synchronized(chunks) { if (chunks[i] === f) chunks.remove(i) }
            // (let go just before the reader came back to it)
            if (e.cause is Passed && !closed) return take(i)
            throw (e.cause as? IOException) ?: IOException(e.cause)
        } catch (e: TimeoutException) {
            synchronized(chunks) { if (chunks[i] === f) chunks.remove(i) }
            throw IOException("timed out")
        }
    }

    private fun chunkAt(i: Long): CompletableFuture<ByteArray> = synchronized(chunks) {
        chunks[i] ?: CompletableFuture<ByteArray>().also { f ->
            chunks[i] = f
            runCatching { ahead.execute { try { f.complete(load(i)) } catch (e: Throwable) { if (e is Passed) forget(i, f); f.completeExceptionally(e) } } }
                .onFailure { f.completeExceptionally(it) }
        }
    }

    private fun forget(i: Long, f: CompletableFuture<ByteArray>) = synchronized(chunks) { if (chunks[i] === f) chunks.remove(i) }

    private fun load(i: Long): ByteArray {
        if (fs.inOrder && aheadCount > 0 && i !in here..here + aheadCount) throw Passed()
        val from = i * chunk
        val want = (minOf(size, from + chunk) - from).toInt()
        if (fetched + want > budget) throw IOException("over the read budget")
        var tries = 0
        while (true) {
            if (closed) throw IOException("closed")
            // (asked again before each try: the copy may have come this far, or be all there is after Wi-Fi dropped)
            kept(from, want)?.let { return it }
            try {
                val b = ByteArray(want)
                var got = 0
                while (got < want) {
                    val n = fs.read(path, from + got, b, got, want - got)
                    if (n < 0) break
                    if (n == 0) throw IOException("no progress")
                    got += n
                }
                if (got != want) throw IOException("the file changed: $got of $want")
                fetched += want
                return b
            } catch (e: IOException) {
                // (another file by now, or not for this account: asking again changes nothing)
                val final = e.message?.startsWith("the file changed") == true || e is NetError && (e.kind == NetError.NO_FOLDER || e.kind == NetError.SIGN_IN)
                if (final || ++tries >= TRIES) { lost(e); throw e }
                pause(BACKOFF_MS * tries)
            }
        }
    }

    fun close() {
        if (closed) return
        closed = true
        synchronized(chunks) { chunks.clear() }
        done()
    }

    companion object {
        /** 512 KB a range (≈ 4 s of a 1 000 kbps FLAC, 30 s of a 128 kbps MP3). */
        const val CHUNK = 512 * 1024
        /** Ranges fetched ahead of the one playing. */
        const val AHEAD = 6
        /** Ranges kept in memory. */
        const val KEEP = 10
        const val TRIES = 4
        const val BACKOFF_MS = 500L
        const val WAIT_S = 30L

        /** A reader for tags and pictures: small ranges, nothing ahead, at most [budget] bytes, read on the caller's thread. */
        fun forTags(fs: NetFs, path: String, size: Long, budget: Long = TAG_BUDGET, lost: (IOException) -> Unit = {}): NetRange =
            NetRange(fs, path, size, Executor { it.run() }, chunk = 64 * 1024, aheadCount = 0, keep = 16, budget = budget, lost = lost)

        /** At most this much of a file is read for its tags (a FLAC with a picture of many MB: the file names stay). */
        const val TAG_BUDGET = 8L * 1024 * 1024
    }
}

/** [NetRange] as the platform player's (or tag reader's) data source. */
class NetDataSource(private val range: NetRange) : MediaDataSource() {
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int = range.read(position, buffer, offset, size)
    override fun getSize(): Long = range.size
    override fun close() = range.close()
}
