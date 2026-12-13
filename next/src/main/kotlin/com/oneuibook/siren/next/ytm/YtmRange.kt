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
    /** The wall clock (an address's expiry, the gap between two asks), and a wait between tries. */
    private val now: () -> Long = System::currentTimeMillis,
    private val pause: (Long) -> Unit = { Thread.sleep(it) },
    /**
     * b97: the stream gave up (the range at byte `at` could not be had; `refreshed`: its address had been asked for
     * again): told before the player hears of it, so the reason is kept ([YtmStream.noteBreak]).
     */
    private val broke: (audio: YtmAudio, at: Long, e: Throwable, refreshed: Boolean) -> Unit = { _, _, _, _ -> },
    /**
     * 2.8.5: ranges that came, or are coming, with the address before the first sound ([YtmStream.head]: byte offset →
     * the range): the first read does not wait for a fetch of its own. One that failed or does not fit is fetched as
     * any other.
     */
    head: Map<Long, CompletableFuture<ByteArray>> = emptyMap(),
) {
    @Volatile var audio: YtmAudio = audio
        private set
    val size: Long get() = audio.bytes
    /** When the address was last asked for again (0: never): a refusal soon after that one fails the song. */
    @Volatile private var refreshedAt = 0L
    @Volatile private var closed = false

    private val chunks = object : LinkedHashMap<Long, CompletableFuture<ByteArray>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, CompletableFuture<ByteArray>>?) = size > KEEP
    }

    init {
        for ((from, f) in head) {
            if (from % chunk != 0L || from >= size) continue
            val i = from / chunk
            val want = (minOf(size, from + chunk) - from).toInt()
            val mine = CompletableFuture<ByteArray>()
            chunks[i] = mine
            f.whenComplete { b, _ ->
                if (b != null && b.size == want) mine.complete(b)
                else runCatching { ahead.execute { try { mine.complete(load(i)) } catch (e: Throwable) { mine.completeExceptionally(e) } } }
                    .onFailure { mine.completeExceptionally(it) }
            }
        }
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

    /**
     * The [i]-th range, waited for. A range fetched ahead that failed (the network gone for a while with the screen
     * off) is fetched once more now, before the player is told: the song goes on where it was.
     */
    private fun take(i: Long): ByteArray = try {
        takeOnce(i)
    } catch (e: IOException) {
        if (!closed && e.message != "closed") runCatching { broke(audio, i * chunk, e, refreshedAt != 0L) }
        throw e
    }

    private fun takeOnce(i: Long): ByteArray {
        var last: IOException? = null
        repeat(ROUNDS) {
            if (closed) throw IOException("closed")
            val f = chunkAt(i)
            try {
                return f.get(WAIT_S, TimeUnit.SECONDS)
            } catch (e: ExecutionException) {
                synchronized(chunks) { if (chunks[i] === f) chunks.remove(i) }
                val c = e.cause
                // (refused, or answered wrong: no second round; only a network that was gone gets one)
                if (c is YtmFetchError || c?.message?.let { m -> m == "the stream changed" || m == "closed" || m.startsWith("short range") } == true)
                    throw (c as? IOException) ?: IOException(c)
                last = (c as? IOException) ?: IOException(c)
            } catch (e: TimeoutException) {
                synchronized(chunks) { if (chunks[i] === f) chunks.remove(i) }
                last = IOException("timed out")
            }
        }
        throw last ?: IOException("no bytes")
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
            // (an address about to expire, the song paused for hours or long: asked for again before it is refused)
            if (audio.expiresAtMs - now() < EARLY_MS && now() - refreshedAt > REFRESH_GAP_MS) refresh(audio)
            val a = audio
            try {
                val b = fetch(a.url, a.ua, from, to)
                if (b.size.toLong() != to - from + 1) throw IOException("short range: ${b.size} of ${to - from + 1}")
                return b
            } catch (e: YtmFetchError) {
                // (the address expired or was refused: asked for again, mid-song too; refused again right after: the song fails)
                if (e.code in REFUSED && (refreshedAt == 0L || now() - refreshedAt > REFRESH_GAP_MS)) {
                    if (!refresh(a)) throw e
                    continue
                }
                throw e
            } catch (e: IOException) {
                if (e.message == "the stream changed") throw e
                if (++tries >= TRIES) throw e
                pause(BACKOFF_MS * tries)
            }
        }
    }

    /** A new address for the same stream; false when none came. Throws when YouTube now serves another file. */
    private fun refresh(was: YtmAudio): Boolean = synchronized(this) {
        // (another range's fetch asked already: its answer is taken)
        if (audio !== was) return true
        refreshedAt = maxOf(1L, now())
        val fresh = refresh() ?: return false
        if (fresh.bytes != was.bytes) throw IOException("the stream changed")
        audio = fresh
        true
    }

    fun close() {
        closed = true
        synchronized(chunks) { chunks.clear() }
    }

    companion object {
        /** 512 KB a range: what googlevideo serves the VR client reliably (BitChord's measured figure). */
        const val CHUNK = 512 * 1024
        /**
         * Ranges fetched ahead of the one playing (at 128 kbps one range is ~32 s: two minutes ahead, so a network gap
         * with the screen off is not heard).
         */
        const val AHEAD = 4
        /** Ranges kept in memory (4 MB at most). */
        const val KEEP = 8
        const val TRIES = 3
        /** Wait before the next try of a range: this, then twice this. */
        const val BACKOFF_MS = 400L
        /** A range a read waits for is fetched again this many times over before the player hears of the failure. */
        const val ROUNDS = 2
        const val WAIT_S = 30L
        /** An address within this of its expiry is asked for again before use. */
        const val EARLY_MS = 60_000L
        /** Two asks for an address at least this far apart: a refusal right after a fresh one fails the song. */
        const val REFRESH_GAP_MS = 60_000L
        val REFUSED = setOf(403, 404, 410)

        /** The app's fetch: https on YouTube's media hosts only, no redirects, the client's User-Agent. */
        fun httpsFetch(url: String, ua: String, from: Long, to: Long): ByteArray {
            if (!YtmStream.isAllowedMediaUrl(url)) throw IOException("not a YouTube media address")
            val con = URL("$url&range=$from-$to").openConnection() as HttpsURLConnection
            try {
                con.instanceFollowRedirects = false
                con.connectTimeout = 10_000; con.readTimeout = 20_000
                // (an InnerTubeX address's own headers: Origin, Referer and the like; never a cookie)
                for ((k, v) in YtmStream.headersFor(url)) if (!k.equals("User-Agent", true)) con.setRequestProperty(k, v)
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
