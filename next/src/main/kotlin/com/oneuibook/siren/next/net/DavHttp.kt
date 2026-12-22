package com.oneuibook.siren.next.net

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.Socket
import java.security.MessageDigest
import java.util.Base64

/**
 * The few HTTP/1.1 requests [DavFs] makes, on TLS connections of its own (the platform's client refuses PROPFIND, plan 9).
 * Connections are kept and used again ([IDLE_MAX]); one the server closed meanwhile is made anew.
 *
 * The account goes only to this server: a redirect to another host or port is not followed. It is sent when the server
 * asks for it, as Basic or Digest.
 */
internal class DavHttp(private val host: String, private val port: Int, private val user: String, private val password: String?, private val tls: NetTls) : Closeable {
    private class Conn(val socket: Socket) {
        val input = BufferedInputStream(socket.getInputStream(), 64 * 1024)
        var used = false
    }

    private val idle = ArrayDeque<Conn>()
    @Volatile private var closed = false
    /** How the server wants the account ("Basic", or a Digest challenge's parts), once it has asked. */
    @Volatile private var auth: Map<String, String>? = null
    private var nonceCount = 0

    /** An answer: read [body] and close it; the connection is then used again when the body was read to its end. */
    class Reply(val code: Int, private val headers: Map<String, String>, val body: InputStream, private val done: () -> Unit) : Closeable {
        fun header(name: String): String? = headers[name]
        override fun close() = done()
    }

    fun send(method: String, target: String, headers: List<Pair<String, String>>, content: ByteArray? = null): Reply {
        var at = target
        var hops = 0
        var asked = false
        while (true) {
            val r = once(method, at, headers, content)
            when {
                r.code == 401 && !asked && user.isNotEmpty() -> {
                    asked = true
                    val c = challenge(r.header("www-authenticate").orEmpty())
                    r.close()
                    if (c == null) throw NetError(NetError.SIGN_IN, "no known way to sign in")
                    auth = c
                }
                r.code in REDIRECTS -> {
                    val to = r.header("location")
                    r.close()
                    if (to == null || ++hops > 3) throw IOException("redirected without an end")
                    at = here(to) ?: throw NetError(NetError.OTHER, "redirected to another server")
                }
                else -> return r
            }
        }
    }

    /** [location] as a path of this server; null when it is another's. */
    private fun here(location: String): String? {
        if (location.startsWith("/") && !location.startsWith("//")) return location
        val m = ADDRESS.matchEntire(location) ?: return null
        val p = m.groupValues[2].toIntOrNull() ?: 443
        return if (m.groupValues[1].equals(host, true) && p == port) m.groupValues[3].ifEmpty { "/" } else null
    }

    private fun once(method: String, target: String, headers: List<Pair<String, String>>, content: ByteArray?): Reply {
        while (true) {
            val c = borrow()
            try {
                val b = ByteArrayOutputStream()
                fun line(s: String) { b.write(s.toByteArray(Charsets.UTF_8)); b.write(13); b.write(10) }
                line("$method $target HTTP/1.1")
                line("Host: " + host + if (port == 443) "" else ":$port")
                line("User-Agent: Siren")
                line("Accept-Encoding: identity")
                authorization(method, target)?.let { line("Authorization: $it") }
                for ((k, v) in headers) line("$k: $v")
                if (content != null) line("Content-Length: ${content.size}")
                line("")
                if (content != null) b.write(content)
                c.socket.getOutputStream().apply { write(b.toByteArray()); flush() }
                return answer(c)
            } catch (e: IOException) {
                runCatching { c.socket.close() }
                // (kept too long: the server had closed it)
                if (c.used && e !is NetError) continue
                throw e
            }
        }
    }

    private fun answer(c: Conn): Reply {
        var status: String
        var code: Int
        val h = HashMap<String, String>()
        do {
            status = line(c.input)
            if (!status.startsWith("HTTP/1.")) throw IOException("not an HTTP answer")
            code = status.split(' ').getOrNull(1)?.toIntOrNull() ?: throw IOException("not an HTTP answer")
            h.clear()
            while (true) {
                val l = line(c.input)
                if (l.isEmpty()) break
                if (h.size > 200) throw IOException("too many headers")
                val k = l.substringBefore(':').trim().lowercase()
                val v = l.substringAfter(':', "").trim()
                h[k] = h[k]?.let { "$it, $v" } ?: v
            }
        } while (code in 100..199)
        val length = h["content-length"]?.toLongOrNull()
        val body: Body = when {
            code == 204 || code == 304 -> Sized(c.input, 0)
            h["transfer-encoding"].orEmpty().lowercase().contains("chunked") -> Chunked(c.input)
            length != null -> Sized(c.input, length)
            else -> Rest(c.input)
        }
        val keep = body !is Rest && !h["connection"].orEmpty().lowercase().contains("close") && !status.startsWith("HTTP/1.0")
        return Reply(code, h, body) {
            // (what little is left is read, so the connection can be used again)
            val whole = keep && runCatching { body.finish(32 * 1024) }.getOrDefault(false)
            if (whole) { c.used = true; giveBack(c) } else runCatching { c.socket.close() }
        }
    }

    private fun borrow(): Conn {
        if (closed) throw IOException("closed")
        synchronized(idle) { idle.removeLastOrNull() }?.let { return it }
        val plain = NetTls.connect(host, port)
        return try {
            Conn(tls.wrap(plain))
        } catch (e: IOException) {
            runCatching { plain.close() }
            throw e
        }
    }

    private fun giveBack(c: Conn) {
        val out = synchronized(idle) { if (!closed) idle.addLast(c); if (closed) c else if (idle.size > IDLE_MAX) idle.removeFirst() else null }
        if (out != null) runCatching { out.socket.close() }
    }

    fun reset() {
        val l = synchronized(idle) { idle.toList().also { idle.clear() } }
        l.forEach { runCatching { it.socket.close() } }
    }

    override fun close() { closed = true; reset() }

    private fun authorization(method: String, target: String): String? {
        val a = auth ?: return null
        val pw = password.orEmpty()
        if (a["scheme"] == "basic") return "Basic " + Base64.getEncoder().encodeToString("$user:$pw".toByteArray(Charsets.UTF_8))
        val alg = a["algorithm"] ?: "MD5"
        val name = if (alg.uppercase().startsWith("SHA-256")) "SHA-256" else "MD5"
        fun h(s: String) = MessageDigest.getInstance(name).digest(s.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        val realm = a["realm"].orEmpty(); val nonce = a["nonce"].orEmpty()
        val cnonce = java.util.UUID.randomUUID().toString().replace("-", "")
        val nc = "%08x".format(synchronized(this) { ++nonceCount })
        val ha1 = h("$user:$realm:$pw").let { if (alg.lowercase().endsWith("-sess")) h("$it:$nonce:$cnonce") else it }
        val ha2 = h("$method:$target")
        val qop = a["qop"]?.split(',')?.map { it.trim() }?.firstOrNull { it.equals("auth", true) }
        val response = if (qop != null) h("$ha1:$nonce:$nc:$cnonce:$qop:$ha2") else h("$ha1:$nonce:$ha2")
        return buildString {
            append("Digest username=\"").append(quote(user)).append("\", realm=\"").append(quote(realm)).append("\", nonce=\"").append(nonce)
                .append("\", uri=\"").append(target).append("\", response=\"").append(response).append('"')
            if (a["algorithm"] != null) append(", algorithm=").append(alg)
            a["opaque"]?.let { append(", opaque=\"").append(it).append('"') }
            if (qop != null) append(", qop=").append(qop).append(", nc=").append(nc).append(", cnonce=\"").append(cnonce).append('"')
        }
    }

    private abstract class Body : InputStream() {
        private val one = ByteArray(1)
        override fun read(): Int = if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xFF
        /** Reads up to [most] bytes that are left; true when that was all. */
        fun finish(most: Int): Boolean {
            val b = ByteArray(8192); var n = 0
            while (n <= most) { val g = read(b, 0, b.size); if (g < 0) return true; n += g }
            return false
        }
    }

    private class Rest(private val i: InputStream) : Body() {
        override fun read(b: ByteArray, off: Int, len: Int) = i.read(b, off, len)
    }

    private class Sized(private val i: InputStream, private var left: Long) : Body() {
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (left <= 0) return -1
            if (len == 0) return 0
            val n = i.read(b, off, minOf(len.toLong(), left).toInt())
            if (n < 0) throw EOFException("the answer broke off")
            left -= n
            return n
        }
    }

    private class Chunked(private val i: InputStream) : Body() {
        private var left = 0L
        private var first = true
        private var end = false
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (end) return -1
            if (len == 0) return 0
            if (left == 0L) {
                if (!first) line(i)
                first = false
                left = line(i).substringBefore(';').trim().toLongOrNull(16) ?: throw IOException("broken answer")
                if (left == 0L) { while (line(i).isNotEmpty()) { /* trailers */ }; end = true; return -1 }
            }
            val n = i.read(b, off, minOf(len.toLong(), left).toInt())
            if (n < 0) throw EOFException("the answer broke off")
            left -= n
            return n
        }
    }

    companion object {
        /** Connections kept for the next request (the player's three readers and a scan). */
        const val IDLE_MAX = 4
        private val REDIRECTS = setOf(301, 302, 303, 307, 308)
        private val ADDRESS = Regex("https://([^/:?#@]+|\\[[^\\]]+\\])(?::(\\d+))?(/[^#]*)?", RegexOption.IGNORE_CASE)

        private fun line(i: InputStream): String {
            val b = ByteArrayOutputStream()
            while (true) {
                val c = i.read()
                if (c < 0) throw EOFException("the connection was closed")
                if (c == 10) break
                if (b.size() > 64 * 1024) throw IOException("line too long")
                b.write(c)
            }
            return b.toString("UTF-8").trimEnd('\r')
        }

        private fun quote(s: String) = s.replace("\\", "\\\\").replace("\"", "\\\"")

        /** The way to sign in picked from a WWW-Authenticate header: Digest (one this can do) before Basic. */
        internal fun challenge(header: String): Map<String, String>? {
            val starts = SCHEME.findAll(header).toList()
            val all = starts.mapIndexed { i, m ->
                val part = header.substring(m.range.last + 1, starts.getOrNull(i + 1)?.range?.first ?: header.length)
                PARAM.findAll(part).associate { it.groupValues[1].lowercase() to it.groupValues[2].ifEmpty { it.groupValues[3] }.replace("\\\"", "\"") } +
                    ("scheme" to m.groupValues[1].lowercase())
            }
            return all.firstOrNull { it["scheme"] == "digest" && (it["algorithm"] ?: "MD5").uppercase().removeSuffix("-SESS") in setOf("MD5", "SHA-256") &&
                (it["qop"] == null || it["qop"]!!.split(',').any { q -> q.trim().equals("auth", true) }) }
                ?: all.firstOrNull { it["scheme"] == "basic" }
        }

        private val SCHEME = Regex("(?:^|,)\\s*(Basic|Digest|Negotiate|NTLM|Bearer)\\b(?!\\s*=)", RegexOption.IGNORE_CASE)
        private val PARAM = Regex("([A-Za-z0-9_-]+)\\s*=\\s*(?:\"((?:[^\"\\\\]|\\\\.)*)\"|([^\\s,\"]+))")
    }
}
