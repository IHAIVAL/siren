package com.oneuibook.siren.next.spotify.soloist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class ControlSocketTest {
    private fun server(rightKey: Boolean = true, talk: (Socket, DataInputStream) -> Unit): Int {
        val s = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        thread(isDaemon = true) {
            s.accept().use { c ->
                val i = DataInputStream(c.getInputStream())
                val head = StringBuilder()
                while (!head.endsWith("\r\n\r\n")) head.append(i.readByte().toInt().toChar())
                val key = head.lines().first { it.startsWith("Sec-WebSocket-Key: ") }.removePrefix("Sec-WebSocket-Key: ")
                val a = if (rightKey) Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray())) else "x"
                c.getOutputStream().write("HTTP/1.1 101 Switching Protocols\r\nSec-WebSocket-Accept: $a\r\n\r\n".toByteArray())
                talk(c, i)
            }
        }
        return s.localPort
    }
    private fun frame(first: Int, body: ByteArray): ByteArray =
        byteArrayOf(first.toByte()) + (if (body.size < 126) byteArrayOf(body.size.toByte()) else byteArrayOf(126, (body.size shr 8).toByte(), body.size.toByte())) + body

    @Test fun readsWholeAndSplitMessagesAndAnswersPings() {
        var pong = ByteArray(0)
        val long = "가".repeat(200)
        val port = server { c, i ->
            val o = c.getOutputStream()
            o.write(frame(0x81, "one".toByteArray()))
            o.write(frame(0x01, "tw".toByteArray()) + frame(0x89, "hey".toByteArray()) + frame(0x80, "o".toByteArray()))
            val h = ByteArray(6).also(i::readFully) // masked, as a client must
            pong = ByteArray(h[1].toInt() and 127).also(i::readFully).mapIndexed { n, b -> (b.toInt() xor h[2 + n % 4].toInt()).toByte() }.toByteArray()
            o.write(frame(0x81, long.toByteArray()) + frame(0x88, ByteArray(0)))
        }
        val said = LinkedBlockingQueue<String>()
        ControlSocket.open(port, said::add, { said += "gone" })!!.use {
            assertEquals(listOf("one", "two", long, "gone"), List(4) { said.poll(5, TimeUnit.SECONDS) })
        }
        assertEquals("hey", String(pong))
    }

    @Test fun commandsAreMaskedJson() {
        var text = ""
        val port = server { c, i ->
            i.readByte()
            val n = i.readByte().toInt() and 127
            val m = ByteArray(4).also(i::readFully)
            text = String(ByteArray(n).also(i::readFully).mapIndexed { k, b -> (b.toInt() xor m[k % 4].toInt()).toByte() }.toByteArray())
            c.getOutputStream().write(frame(0x81, "x".toByteArray()))
        }
        val gone = CountDownLatch(1)
        ControlSocket.open(port, {}, gone::countDown)!!.use { assertTrue(it.send("""{"type":"command","command":"get_state"}""")); assertTrue(gone.await(5, TimeUnit.SECONDS)) }
        assertEquals("""{"type":"command","command":"get_state"}""", text)
    }

    @Test fun refusesOtherPlacesAndOtherServers() {
        // (one that would answer, by an address the network can reach)
        val outside = NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }.firstOrNull { !it.isLoopbackAddress && it is Inet4Address }
        if (outside != null) ServerSocket(0, 1, outside).use { s ->
            assertNull(ControlSocket.open(s.localPort, {}, {}, outside.hostAddress!!))
            s.soTimeout = 200
            assertThrows("it was not even tried", SocketTimeoutException::class.java) { s.accept() }
        }
        assertNull(ControlSocket.open(80, {}, {}, "192.0.2.1"))
        assertNull(ControlSocket.open(server(rightKey = false) { _, _ -> Thread.sleep(200) }, {}, {}))
        assertNull("nobody there", ControlSocket.open(ServerSocket(0).use { it.localPort }, {}, {}))
    }
}
