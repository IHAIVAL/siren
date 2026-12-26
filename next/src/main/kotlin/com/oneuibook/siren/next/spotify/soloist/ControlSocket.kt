package com.oneuibook.siren.next.spotify.soloist

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import kotlin.concurrent.thread

/**
 * Soloist's WebSocket on this very phone (RFC 6455). Soloist offers no encryption there, so this goes to an address inside the
 * phone and nowhere else; the app's ban on clear text stays as it is (docs/SOLOIST_PHONE_SIREN_PLAN.md 7.1).
 */
class ControlSocket private constructor(port: Int, host: String, private val said: (String) -> Unit, private val gone: () -> Unit) : SoloistHost.Socket {
    private val socket = Socket()
    private val from: DataInputStream
    private val random = SecureRandom()

    init {
        val a = InetAddress.getByName(host)
        if (!a.isLoopbackAddress) throw IOException("not this phone")
        try {
            socket.connect(InetSocketAddress(a, port), CONNECT_MS)
            socket.soTimeout = ANSWER_MS
            from = DataInputStream(socket.getInputStream().buffered())
            val key = Base64.getEncoder().encodeToString(ByteArray(16).also(random::nextBytes))
            socket.getOutputStream().write(("GET / HTTP/1.1\r\nHost: 127.0.0.1:$port\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n" +
                "Sec-WebSocket-Key: $key\r\nSec-WebSocket-Version: 13\r\n\r\n").toByteArray())
            val head = head()
            val right = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray()))
            val accept = head.drop(1).firstOrNull { it.startsWith("sec-websocket-accept:", ignoreCase = true) }?.substringAfter(':')?.trim()
            if (!head[0].startsWith("HTTP/1.1 101") || accept != right) throw IOException("no WebSocket there")
            socket.soTimeout = 0
        } catch (e: IOException) {
            socket.close()
            throw e
        }
        thread(name = "siren-soloist-hears", isDaemon = true) {
            try { while (true) { val text = read() ?: break; runCatching { said(text) } } } catch (_: IOException) {}
            gone()
        }
    }

    private fun head(): List<String> {
        val b = StringBuilder()
        while (!b.endsWith("\r\n\r\n")) {
            if (b.length > MOST_HEAD) throw IOException("no WebSocket there")
            b.append(from.readByte().toInt().toChar())
        }
        return b.trim().lines()
    }

    /** The next text message; null when the other side has closed. */
    private fun read(): String? {
        val whole = ByteArrayOutputStream()
        while (true) {
            val b0 = from.read()
            if (b0 < 0) return null
            val b1 = from.readUnsignedByte()
            val n = when (val k = b1 and 127) { 126 -> from.readUnsignedShort().toLong(); 127 -> from.readLong(); else -> k.toLong() }
            if (n < 0 || whole.size() + n > MOST) throw IOException("message too long")
            val mask = if (b1 and 128 != 0) ByteArray(4).also(from::readFully) else null
            val p = ByteArray(n.toInt()).also(from::readFully)
            if (mask != null) for (i in p.indices) p[i] = (p[i].toInt() xor mask[i and 3].toInt()).toByte()
            when (b0 and 15) {
                0, 1, 2 -> {
                    whole.write(p)
                    if (b0 and 128 != 0) return String(whole.toByteArray(), Charsets.UTF_8)
                }
                8 -> return null
                9 -> frame(10, p)
            }
        }
    }

    override fun send(text: String): Boolean = try { frame(1, text.toByteArray()); true } catch (_: IOException) { false }

    @Synchronized private fun frame(kind: Int, p: ByteArray) {
        val out = ByteArrayOutputStream()
        out.write(128 or kind)
        if (p.size < 126) out.write(128 or p.size) else { out.write(128 or 126); out.write(p.size shr 8); out.write(p.size and 255) }
        val mask = ByteArray(4).also(random::nextBytes)
        out.write(mask)
        for (i in p.indices) out.write(p[i].toInt() xor mask[i and 3].toInt())
        socket.getOutputStream().write(out.toByteArray())
    }

    override fun close() { runCatching(socket::close) }

    companion object {
        private const val CONNECT_MS = 3000
        private const val ANSWER_MS = 5000
        private const val MOST_HEAD = 8192
        private const val MOST = 8 shl 20

        /** null: nobody answers there (yet). [said] gets each message, [gone] is called when no more can come; both on a thread of the socket's. */
        fun open(port: Int, said: (String) -> Unit, gone: () -> Unit, host: String = "127.0.0.1"): ControlSocket? =
            try { ControlSocket(port, host, said, gone) } catch (_: IOException) { null }
    }
}
