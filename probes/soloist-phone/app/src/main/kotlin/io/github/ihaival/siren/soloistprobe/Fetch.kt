package io.github.ihaival.siren.soloistprobe

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

/** One answer of a server; the tests have a server of their own. */
class Answer(val code: Int, val moved: String?, val length: Long, val body: InputStream)

/** Gets Soloist from Spotify's own address, and from nowhere else (docs/SOLOIST_PHONE_PLAN.md 8 and 10.2). */
class Fetch(private val ask: (URL) -> Answer = ::askByHttps) {
    class Refused(message: String) : IOException(message)
    class Got(val bytes: Long, val sha256: String)

    fun get(to: File, progress: (Long, Long) -> Unit = { _, _ -> }): Got {
        var url = URL(ADDRESS)
        repeat(4) {
            allow(url)
            val a = ask(url)
            if (a.code in 300..399) {
                a.body.close()
                url = URI(url.toString()).resolve(a.moved ?: throw Refused("옮겨 간 곳이 비어 있음")).toURL()
                return@repeat
            }
            if (a.code != 200) {
                a.body.close()
                throw Refused("서버 응답 ${a.code}")
            }
            return a.body.use { save(it, a.length, to, progress) }
        }
        throw Refused("너무 여러 번 옮겨 감")
    }

    private fun allow(u: URL) {
        if (u.protocol != "https" || u.host != HOST || (u.port != -1 && u.port != 443) || u.userInfo != null)
            throw Refused("Spotify의 정해진 주소가 아닌 곳으로 넘김: 받지 않음")
    }

    private fun save(from: InputStream, length: Long, to: File, progress: (Long, Long) -> Unit): Got {
        if (length > MOST) throw Refused("파일이 너무 큼")
        to.parentFile!!.mkdirs()
        val part = File(to.path + ".part")
        val sha = MessageDigest.getInstance("SHA-256")
        var n = 0L
        try {
            part.outputStream().use { out ->
                val b = ByteArray(65536)
                while (true) {
                    val k = from.read(b)
                    if (k < 0) break
                    n += k
                    if (n > MOST) throw Refused("파일이 너무 큼")
                    sha.update(b, 0, k)
                    out.write(b, 0, k)
                    progress(n, length)
                }
            }
            if (length >= 0 && n != length) throw IOException("끝까지 받지 못함")
            if (!part.renameTo(to)) throw IOException("저장하지 못함")
        } finally {
            part.delete()
        }
        return Got(n, sha.digest().joinToString("") { "%02x".format(it) })
    }

    companion object {
        const val HOST = "soloist-builds.spotifycdn.com"
        const val ADDRESS = "https://$HOST/soloist_release_arm64.tar.gz"
        const val MOST = 300L shl 20

        private fun askByHttps(u: URL): Answer {
            val c = u.openConnection() as HttpsURLConnection
            c.instanceFollowRedirects = false // (each step is looked at first)
            c.connectTimeout = 20_000
            c.readTimeout = 30_000
            c.setRequestProperty("User-Agent", "soloist-probe")
            c.setRequestProperty("Accept-Encoding", "identity")
            val code = c.responseCode
            return Answer(code, c.getHeaderField("Location"), c.contentLengthLong,
                (if (code < HttpURLConnection.HTTP_BAD_REQUEST) c.inputStream else c.errorStream) ?: InputStream.nullInputStream())
        }
    }
}
