package com.oneuibook.siren.next.desktop

import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URI
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** A web server of the test's on this computer, that says what it is told to, word for word, and hangs up. */
class MadeUpServer(@Volatile var answer: (path: String, to: OutputStream) -> Unit = { _, _ -> }) : AutoCloseable {
    private val door = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    /** Each request as it came, all its lines. */
    val asked = CopyOnWriteArrayList<List<String>>()
    fun at(path: String, host: String = "127.0.0.1") = URI("http://$host:${door.localPort}$path")

    init {
        thread(isDaemon = true, name = "made-up-server") {
            while (true) {
                val s = try { door.accept() } catch (_: IOException) { break }
                thread(isDaemon = true) {
                    try {
                        s.use {
                            val head = generateSequence(s.getInputStream().bufferedReader()::readLine).takeWhile(String::isNotEmpty).toList()
                            if (head.isEmpty()) return@use
                            asked += head
                            answer(head[0].split(' ')[1], s.getOutputStream())
                            s.getOutputStream().flush()
                        }
                    } catch (_: IOException) {}
                }
            }
        }
    }

    override fun close() = door.close()

    companion object {
        fun OutputStream.head(code: Int, vararg lines: String) = write(("HTTP/1.1 $code x\r\nConnection: close\r\n" + lines.joinToString("") { "$it\r\n" } + "\r\n").toByteArray())
        fun OutputStream.file(b: ByteArray) { head(200, "Content-Length: ${b.size}", "Content-Type: application/zip"); write(b) }
    }
}
