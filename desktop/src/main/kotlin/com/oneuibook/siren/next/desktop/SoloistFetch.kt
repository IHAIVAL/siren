package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.spotify.soloist.SoloistTrouble
import java.io.File
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.ByteBuffer
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionStage
import java.util.concurrent.Flow
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Soloist's zip from Spotify's own server to this PC: the one address [from], in an ordinary request with nothing of the
 * account, the key or the PC in it. Only because the user presses the button for it, each time (user's card 12-24 17:18 KST,
 * "누르면 Siren이 받기"; "by itself before the 90 days end" was offered with it and not chosen). What came is not opened here:
 * [SoloistFiles.take] looks at it as at a zip the user picked, for Spotify's signature before anything of it runs.
 */
class SoloistFetch(private val from: URI = URI(ADDRESS), private val most: Long = SoloistZip.MAX_BYTES, private val quietMs: Long = 30_000) {
    /** Only the server of [from], in the same way: over https there means over https only. */
    internal fun trusted(to: URI) = to.scheme == from.scheme && to.host.equals(from.host, true) && to.port == from.port && to.rawUserInfo == null

    /** The file on its way, once. */
    inner class Going {
        private val came = LinkedBlockingQueue<Any>()
        @Volatile private var stopped = false
        @Volatile private var asked: CompletableFuture<*>? = null

        /** The user does not want it any more: [into] is over in a moment, and nothing of it is left. */
        fun stop() { stopped = true; asked?.cancel(true); came.put(END) }

        /** Waits until all of it is in [file]; [said]: the part that is there, 0–1. Null: it is. Else nothing is left there. */
        fun into(file: File, said: (Float) -> Unit = {}): SoloistTrouble? {
            val client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofMillis(quietMs)).build()
            val wrong = try { get(client, file, said) } finally { client.shutdownNow() }
            if (wrong != null) file.delete()
            return wrong
        }

        private fun get(client: HttpClient, file: File, said: (Float) -> Unit): SoloistTrouble? {
            var at = from
            repeat(HOPS) {
                val answer = try { ask(client, at) } catch (_: Exception) { return SoloistTrouble(SoloistTrouble.Kind.NO_ANSWER) }
                when (val code = answer.statusCode()) {
                    200 -> return keep(answer, file, said)
                    301, 302, 303, 307, 308 -> {
                        val next = answer.headers().firstValue("Location").orElse(null)?.let { runCatching { at.resolve(it) }.getOrNull() }
                        if (next == null || !trusted(next)) return SoloistTrouble(SoloistTrouble.Kind.MOVED, code)
                        at = next
                    }
                    404, 410 -> return SoloistTrouble(SoloistTrouble.Kind.MOVED, code)
                    else -> return SoloistTrouble(SoloistTrouble.Kind.NO_ANSWER, code)
                }
            }
            return SoloistTrouble(SoloistTrouble.Kind.MOVED)
        }

        private fun ask(client: HttpClient, at: URI): HttpResponse<Pieces> {
            val a = client.sendAsync(HttpRequest.newBuilder(at).timeout(Duration.ofMillis(quietMs)).build()) { r -> Pieces(r.statusCode() == 200) }
            asked = a
            if (stopped) a.cancel(true)
            return a.get()
        }

        private fun keep(answer: HttpResponse<Pieces>, file: File, said: (Float) -> Unit): SoloistTrouble? {
            val all = answer.headers().firstValue("Content-Length").orElse(null)?.toLongOrNull() ?: 0
            if (all > most) return SoloistTrouble(SoloistTrouble.Kind.NOT_SOLOIST)
            try {
                file.absoluteFile.parentFile.mkdirs()
                // (it is there twice for a while: the zip, and what is unpacked from it)
                if (file.absoluteFile.parentFile.usableSpace < all * 3) return SoloistTrouble(SoloistTrouble.Kind.NO_ROOM)
                var got = 0L
                file.outputStream().use { o ->
                    while (true) {
                        val piece = came.poll(quietMs, TimeUnit.MILLISECONDS)
                        if (stopped || piece == null || piece is Throwable) return SoloistTrouble(SoloistTrouble.Kind.HALF)
                        if (piece === END) break
                        for (b in piece as List<*>) {
                            val part = ByteArray((b as ByteBuffer).remaining()).also(b::get)
                            got += part.size
                            if (got > most) return SoloistTrouble(SoloistTrouble.Kind.NOT_SOLOIST)
                            o.write(part)
                        }
                        if (all > 0) said((got.toFloat() / all).coerceAtMost(1f))
                        answer.body().more()
                    }
                }
                return if (all > 0 && got != all) SoloistTrouble(SoloistTrouble.Kind.HALF) else null
            } catch (_: IOException) { return SoloistTrouble(SoloistTrouble.Kind.NO_ROOM) }
        }

        /** The answer's body, one piece after the other as [keep] asks for them; not [wanted]: what stands in it is of no use. */
        private inner class Pieces(private val wanted: Boolean) : HttpResponse.BodySubscriber<Pieces> {
            @Volatile private var source: Flow.Subscription? = null
            fun more() { source?.request(1) }
            override fun getBody(): CompletionStage<Pieces> = CompletableFuture.completedStage(this)
            override fun onSubscribe(s: Flow.Subscription) { source = s; if (wanted) s.request(1) else s.cancel() }
            override fun onNext(piece: List<ByteBuffer>) { if (wanted) came.put(piece) }
            override fun onError(e: Throwable) { if (wanted) came.put(e) }
            override fun onComplete() { if (wanted) came.put(END) }
        }
    }

    companion object {
        /** The fixed address on Spotify's page "Downloads and updates", without a version in it and without signing in. */
        const val ADDRESS = "https://soloist-builds.spotifycdn.com/soloist_release_windows_x86_64.zip"
        private const val HOPS = 4
        private val END = Any()
    }
}
