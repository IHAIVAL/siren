package com.oneuibook.siren.next.desktop

import java.io.DataInputStream
import java.io.File
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.Base64
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Stands in for Soloist where there is none: the documented arguments, key store, runtime files, exit codes and WebSocket
 * messages, made up from Spotify's documentation. A program of its own (Java's own library and Kotlin's only). What it was
 * started with and told is in "told" beside its data folder; what the test writes to "say" there it says to all, and "exit N"
 * ends it. It cannot open the output "none". It takes every command, but the next one of a name after "refuse NAME" and all after "mute"; "state …" is what it
 * says when it is asked.
 */
object FakeSoloist {
    const val KEY = "SIRENTEST-notAKey_7f3kQ9"
    const val ACCOUNT = "vic.kim.fan"
    /** An output it cannot open. */
    const val NONE = "none"
    /** What it says of a refusal; not for anybody. */
    const val ERROR = "command dispatch failed for $ACCOUNT"

    @JvmStatic fun main(args: Array<String>) {
        val mode = System.getProperty("mode").orEmpty()
        fun arg(name: String) = args.toList().zipWithNext().firstOrNull { it.first == name }?.second
        if ("--version" in args) return println("soloist ${if (mode == "newer") "2.2.0.1 (build 2026-12-20" else "2.1.0.17 (build 2026-12-01"}T10:20:30Z, 1a2b3c4d)\nplatform windows, architecture x86_64")
        val data = File(arg("--data-dir")!!)
        val told = File(data.parentFile, "told")
        synchronized(this) { told.appendText(args.joinToString(" ").replace(data.parent, "ROOT").replace('\\', '/') + "\n") }
        when {
            args.first() == "setup-api-key" -> {
                val key = readln()
                println("got $key")
                if (mode == "bad key") exitProcess(1)
                File(data, "store").writeText("\u0000\u0001api=$key\u0000")
            }
            "--pair" in args -> {
                while (!File(data.parentFile, "picked").delete()) Thread.sleep(20)
                File(data, "session").writeText(ACCOUNT)
            }
            mode == "old" -> { println("the key $KEY is fine, the build is not"); exitProcess(10) }
            mode == "ends" || arg("--audio-device") == NONE -> exitProcess(1)
            mode == "silent" -> Thread.sleep(60_000)
            else -> Daemon(data, told, arg("-n")!!).run()
        }
    }

    private class Daemon(val data: File, val told: File, val name: String) {
        private val outs = ArrayList<OutputStream>()
        private var signedIn = File(data, "session").exists()
        private val refuses = java.util.concurrent.CopyOnWriteArrayList<String>()
        @Volatile private var mute = false
        @Volatile private var state: String? = null

        fun run() {
            val server = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
            File(data, "ws.port").writeText("${server.localPort}\n")
            println("starting with key $KEY as $ACCOUNT")
            thread(isDaemon = true) { while (true) { val s = server.accept(); thread(isDaemon = true) { runCatching { serve(s) } } } }
            val say = File(data.parentFile, "say")
            val picked = File(data.parentFile, "picked")
            while (true) {
                Thread.sleep(10)
                if (picked.delete()) { signedIn = true; File(data, "session").writeText(ACCOUNT); all(auth()) }
                if (!say.exists()) continue
                val lines = say.readLines()
                say.delete()
                for (l in lines) when (l.substringBefore(' ')) {
                    "exit" -> exitProcess(l.substringAfter(' ').toInt())
                    "refuse" -> refuses += l.substringAfter(' ')
                    "mute" -> mute = true
                    "state" -> state = l.substringAfter(' ')
                    else -> all(l)
                }
            }
        }

        private fun auth() = """{"type":"auth_state","logged_in":$signedIn,"is_active":false,"device_name":"$name"}"""
        private fun all(text: String) = synchronized(outs) { outs.forEach { runCatching { frame(it, text) } } }

        private fun serve(s: Socket) {
            val from = DataInputStream(s.getInputStream()); val to = s.getOutputStream()
            var key = ""
            while (true) {
                val line = StringBuilder()
                while (true) { val c = from.read(); if (c < 0) return; if (c == '\n'.code) break; line.append(c.toChar()) }
                val l = line.toString().trim()
                if (l.isEmpty()) break
                if (l.startsWith("Sec-WebSocket-Key:", true)) key = l.substringAfter(':').trim()
            }
            val accept = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray()))
            to.write("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: $accept\r\n\r\n".toByteArray())
            synchronized(outs) { frame(to, auth()); outs += to }
            while (true) {
                val head = from.read(); val second = from.read()
                if (head < 0 || second < 0 || head and 15 == 8) return
                val len = (second and 127).let { if (it == 126) from.readUnsignedShort() else it }
                val mask = ByteArray(4).also(from::readFully)
                val text = ByteArray(len).also(from::readFully).also { b -> for (i in b.indices) b[i] = (b[i].toInt() xor mask[i % 4].toInt()).toByte() }.toString(Charsets.UTF_8)
                synchronized(FakeSoloist) { told.appendText(text + "\n") }
                val command = text.substringAfter("\"command\":\"").substringBefore('"')
                val answer = when {
                    command == "get_state" -> state
                    mute -> null
                    refuses.remove(command) -> """{"type":"error","message":"$ERROR"}"""
                    else -> """{"type":"command_result","command":"$command"}"""
                }
                if (answer != null) synchronized(outs) { frame(to, answer) }
            }
        }

        private fun frame(o: OutputStream, text: String) {
            val b = text.toByteArray()
            o.write(0x81)
            if (b.size < 126) o.write(b.size) else { o.write(126); o.write(b.size shr 8); o.write(b.size and 255) }
            o.write(b); o.flush()
        }
    }
}
