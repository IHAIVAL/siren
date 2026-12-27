package com.oneuibook.siren.next.spotify.soloist

import com.oneuibook.siren.next.spotify.soloist.SoloistTrouble.Kind
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * Soloist from Spotify's own address to this phone, and from nowhere else ([ADDRESS]), in an ordinary request with nothing of
 * the account, the key or the phone in it. Only because the user presses the button for it, each time
 * (docs/SOLOIST_PHONE_SIREN_PLAN.md 7.1). What came is not opened here: [Unpack] does.
 */
class PhoneFetch(private val ask: (URL) -> Answer = ::byHttps) {
    /** One answer of the server's; closing it ends the way to it, from any thread. */
    class Answer(val code: Int, val moved: String?, val length: Long, val body: InputStream, private val end: () -> Unit = {}) : Closeable {
        override fun close() { runCatching(end); runCatching(body::close) }
    }

    /** The file on its way, once. */
    inner class Going {
        @Volatile private var stopped = false
        @Volatile private var answer: Answer? = null

        /** The user does not want it any more: [into] is over in a moment, and nothing of it is left. */
        fun stop() { stopped = true; answer?.close() }

        /** Waits until all of it is in [file]; [said]: the part that is there, 0–1. Null: it is. Else nothing is left there. */
        fun into(file: File, said: (Float) -> Unit = {}): SoloistTrouble? {
            val wrong = get(file, said)
            if (wrong != null) file.delete()
            return wrong
        }

        private fun get(file: File, said: (Float) -> Unit): SoloistTrouble? {
            var url = URL(ADDRESS)
            repeat(HOPS) {
                val a = try { ask(url) } catch (_: IOException) { return SoloistTrouble(Kind.NO_ANSWER) }
                a.use {
                    answer = a
                    if (stopped) return SoloistTrouble(Kind.HALF)
                    when (a.code) {
                        200 -> return keep(a, file, said)
                        301, 302, 303, 307, 308 -> {
                            val next = a.moved?.let { runCatching { URI(url.toString()).resolve(it).toURL() }.getOrNull() }
                            if (next == null || !allowed(next)) return SoloistTrouble(Kind.MOVED, a.code)
                            url = next
                        }
                        404, 410 -> return SoloistTrouble(Kind.MOVED, a.code)
                        else -> return SoloistTrouble(Kind.NO_ANSWER, a.code)
                    }
                }
            }
            return SoloistTrouble(Kind.MOVED)
        }

        private fun keep(a: Answer, file: File, said: (Float) -> Unit): SoloistTrouble? {
            if (a.length > MOST) return SoloistTrouble(Kind.NOT_SOLOIST)
            var got = 0L
            try {
                val folder = file.absoluteFile.parentFile!!.apply { mkdirs() }
                // (it is there twice for a while: what came, and what is unpacked from it)
                if (folder.usableSpace < a.length * 3) return SoloistTrouble(Kind.NO_ROOM)
                file.outputStream().use { out ->
                    val b = ByteArray(1 shl 16)
                    while (true) {
                        val n = try { a.body.read(b) } catch (_: IOException) { return SoloistTrouble(Kind.HALF) }
                        if (stopped) return SoloistTrouble(Kind.HALF)
                        if (n < 0) break
                        got += n
                        if (got > MOST) return SoloistTrouble(Kind.NOT_SOLOIST)
                        out.write(b, 0, n)
                        if (a.length > 0) said((got.toFloat() / a.length).coerceAtMost(1f))
                    }
                }
            } catch (_: IOException) { return SoloistTrouble(Kind.NO_ROOM) }
            return if (a.length >= 0 && got != a.length) SoloistTrouble(Kind.HALF) else null
        }
    }

    companion object {
        private const val HOST = "soloist-builds.spotifycdn.com"
        /** The fixed address on Spotify's page "Downloads and updates", without a version in it and without signing in. */
        const val ADDRESS = "https://$HOST/soloist_release_arm64.tar.gz"
        const val MOST = 300L shl 20
        private const val HOPS = 4
        private const val QUIET_MS = 30_000

        /** Only that server, over https. */
        private fun allowed(u: URL) = u.protocol == "https" && u.host == HOST && (u.port == -1 || u.port == 443) && u.userInfo == null

        private fun byHttps(u: URL): Answer {
            val c = u.openConnection() as HttpsURLConnection
            c.instanceFollowRedirects = false // (each step is looked at first)
            c.connectTimeout = QUIET_MS
            c.readTimeout = QUIET_MS
            // (else Android says what phone this is)
            c.setRequestProperty("User-Agent", "Siren")
            c.setRequestProperty("Accept-Encoding", "identity")
            val code = c.responseCode
            val body = if (code < HttpURLConnection.HTTP_BAD_REQUEST) c.inputStream else c.errorStream
            return Answer(code, c.getHeaderField("Location"), c.contentLengthLong, body ?: ByteArray(0).inputStream(), c::disconnect)
        }
    }
}
