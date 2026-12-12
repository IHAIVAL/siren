package com.oneuibook.siren.next.ytm

import android.media.MediaDataSource
import java.io.IOException
import java.net.URL
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import javax.net.ssl.HttpsURLConnection

/** A media fetch YouTube refused: [code] is the HTTP status. */
class YtmFetchError(val code: Int) : IOException("HTTP $code")

/**
 * A stream's bytes, read in small ranges (googlevideo serves a whole file to a native client slowly or not at all; the
 * approach BitChord takes, re-done here). A few ranges are kept in memory, the next ones fetched ahead; nothing is
 * written to a file. An address YouTube stops taking (403 / 404 / 410) is asked for again once ([refresh]).
 *
 * [fetch]: the bytes from..to (inclusive) of an address, fetched with that User-Agent; [ahead] runs the fetches (a few
 * worker threads in the app, at once in tests).
 */
class YtmRange(
    audio: YtmAudio,
    private val fetch: (url: String, ua: String, from: Long, to: Long) -> ByteArray,
    private val refresh: () -> YtmAudio?,
    private val ahead: Executor,
    private val chunk: Int = CHUNK,
) {
    @Volatile var audio: YtmAudio = audio
        private set
    val size: Long get() = audio.bytes
    @Volatile private var refreshed = false
    @Volatile private var closed = false

    private val chunks = object : LinkedHashMap<Long, CompletableFuture<ByteArray>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, CompletableFuture<ByteArray>>?) = size > KEEP
    }

    /** Copies up to [len] bytes from [pos]; -1 past the end. Throws when the bytes could not be had. */
    fun read(pos: Long, buf: ByteArray, off: Int, len: Int): Int {
        if (closed) throw IOException("closed")
        if (pos >= size || len <= 0) return if (len <= 0) 0 else -1
        val i = pos / chunk
        val data = take(i)
        // (the ones after it come while this plays)
        for (k in 1..AHEAD) if ((i + k) * chunk < size) chunkAt(i + k)
        val at = (pos - i * chunk).toInt()
        if (at >= data.size) return -1
        val n = minOf(len, data.size - at)
        System.arraycopy(data, at, buf, off, n)
        return n
    }

    private fun take(i: Long): ByteArray {
        val f = chunkAt(i)
        return try {
            f.get(WAIT_S, TimeUnit.SECONDS)
        } catch (e: ExecutionException) {
            synchronized(chunks) { if (chunks[i] === f) chunks.remove(i) }
            throw (e.cause as? IOException) ?: IOException(e.cause)
        } catch (e: TimeoutException) {
            synchronized(chunks) { if (chunks[i] === f) chunks.remove(i) }
            throw IOException("timed out")
        }
    }

    private fun chunkAt(i: Long): CompletableFuture<ByteArray> = synchronized(chunks) {
        chunks[i] ?: CompletableFuture<ByteArray>().also { f ->
            chunks[i] = f
            ahead.execute { try { f.complete(load(i)) } catch (e: Throwable) { f.completeExceptionally(e) } }
        }
    }

    private fun load(i: Long): ByteArray {
        val from = i * chunk
        val to = minOf(size, from + chunk) - 1
        var tries = 0
        while (true) {
            if (closed) throw IOException("closed")
            val a = audio
            try {
                val b = fetch(a.url, a.ua, from, to)
                if (b.size.toLong() != to - from + 1) throw IOException("short range: ${b.size} of ${to - from + 1}")
                return b
            } catch (e: YtmFetchError) {
                // (the address expired or was refused: asked for again once, then the song fails)
                if (e.code in REFUSED && !refreshed) {
                    refreshed = true
                    val fresh = refresh() ?: throw e
                    if (fresh.bytes != a.bytes) throw IOException("the stream changed")
                    audio = fresh
                    continue
                }
                throw e
            } catch (e: IOException) {
                if (++tries >= TRIES) throw e
            }
        }
    }

    fun close() {
        closed = true
        synchronized(chunks) { chunks.clear() }
    }

    companion object {
        /** 512 KB a range: what googlevideo serves the VR client reliably (BitChord's measured figure). */
        const val CHUNK = 512 * 1024
        /** Ranges fetched ahead of the one playing (at 128 kbps one range is ~32 s). */
        const val AHEAD = 2
        /** Ranges kept in memory (3 MB at most). */
        const val KEEP = 6
        const val TRIES = 3
        const val WAIT_S = 30L
        val REFUSED = setOf(403, 404, 410)

        /** The app's fetch: https on YouTube's media hosts only, no redirects, the client's User-Agent. */
        fun httpsFetch(url: String, ua: String, from: Long, to: Long): ByteArray {
            if (!YtmStream.isAllowedMediaUrl(url)) throw IOException("not a YouTube media address")
            val con = URL("$url&range=$from-$to").openConnection() as HttpsURLConnection
            try {
                con.instanceFollowRedirects = false
                con.connectTimeout = 10_000; con.readTimeout = 20_000
                con.setRequestProperty("User-Agent", ua)
                val code = con.responseCode
                if (code !in 200..206) throw YtmFetchError(code)
                return con.inputStream.use { it.readBytes() }
            } finally {
                con.disconnect()
            }
        }
    }
}

/** [YtmRange] as the platform player's data source. */
class YtmSource(private val range: YtmRange) : MediaDataSource() {
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int = range.read(position, buffer, offset, size)
    override fun getSize(): Long = range.size
    override fun close() = range.close()
}
