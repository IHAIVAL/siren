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
 * Stands in for Soloist where there is none: the documented arguments, key store, runtime files and WebSocket messages, made
 * up from Spotify's documentation. It tells as much as it can of what must not get into the report. A program of its own
 * (Java's own library and Kotlin's only).
 */
object FakeSoloist {
    const val KEY = "SIRENTEST-notAKey_7f3kQ9"
    const val ACCOUNT = "vic.kim.fan"
    const val MAIL = "vic.kim.fan@example.com"
    const val SONG = "spotify:track:2JRo0gjbX4GrCqBYdRohoo"
    const val NAME = "My Very Own Song"
    const val HOME = "C:\\Users\\vickim\\AppData"

    @JvmStatic fun main(args: Array<String>) {
        val mode = System.getProperty("mode").orEmpty()
        fun arg(name: String) = args.toList().zipWithNext().firstOrNull { it.first == name }?.second
        when {
            "--version" in args -> println("soloist 2.1.0.17 (build 2026-12-01T10:20:30Z, 1a2b3c4d)\nplatform windows, architecture x86_64\nfrom $HOME\\Local")
            "--help" in args -> println("Usage: soloist -n <NAME> [OPTIONS]\n  -D, --data-dir  [default: $HOME\\Local\\soloist\\data]\n  -w, --ws ADDR:PORT  such as 127.0.0.1:9090")
            args.firstOrNull() == "setup-api-key" -> {
                val key = readln()
                File(arg("--data-dir")!!, "store").writeText("\u0000\u0001api=$key\u0000")
                println("saved $key")
            }
            mode == "old" -> { println("the key $KEY of $MAIL is fine, the build is not"); exitProcess(10) }
            else -> Daemon(File(arg("--data-dir")!!), arg("-n")!!, "--verbose" in args, "--exclusive" in args, "--volume-passthrough" in args).run(arg("--ws")!!)
        }
    }

    private class Daemon(val data: File, val name: String, val verbose: Boolean, val exclusive: Boolean, val pass: Boolean) {
        private val outs = ArrayList<OutputStream>()
        private var volume = 100
        private var signedIn = File(data, "session").exists()
        private var status = "playing"

        fun run(ws: String) {
            check(ws == "127.0.0.1:0" && !File(data, "store").readText().contains("--"))
            val server = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
            File(data, "ws.port").writeText("${server.localPort}\n")
            say("starting $name with key $KEY on 127.0.0.1:${server.localPort} from $HOME")
            thread(isDaemon = true) {
                Thread.sleep(700)
                signedIn = true
                File(data, "session").writeText(ACCOUNT)
                say("logged in as $ACCOUNT <$MAIL>")
                say("decoder: codec=FLAC sample_rate=44100 bits=24 bitrate=1411000 for $SONG '$NAME'")
                say("output ${if (exclusive) "exclusive " else ""}f32 ${if (exclusive) 44100 else 48000} Hz 2 channels")
                all(auth())
                all(state())
                if (pass) for (v in listOf(90, 70, 70, 50)) { Thread.sleep(150); volume = v; all("""{"type":"volume_changed","volume":$v}""") }
            }
            // (Siren had the song played through Spotify's Web API: it plays to its end and stops)
            thread(isDaemon = true) {
                val asked = File(data, "asked")
                while (true) { Thread.sleep(50); if (asked.delete()) { status = "playing"; all(state()); Thread.sleep(1200); status = "idle"; all(state()) } }
            }
            while (true) { val s = server.accept(); thread(isDaemon = true) { runCatching { serve(s) } } }
        }

        private fun say(line: String) { if (verbose) println(line) }
        private fun auth() = """{"type":"auth_state","logged_in":$signedIn,"is_active":true,"device_name":"$name"}"""
        private fun state() = """{"type":"playback_state","status":"$status","audio_quality":{"tier":"lossless","source_bit_depth":24},"item":{"uri":"$SONG","entity_type":"track",
            "decorations":{"identity":{"name":"$NAME"},"playback":{"duration_ms":210000,"content_ratings":[]}}},"context":{"uri":"spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"},
            "position":{"position_ms":45000,"timestamp_ms":1747654321000,"speed":1.0},"volume":$volume,"is_active":true}"""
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
            synchronized(outs) { frame(to, auth()); if (signedIn) frame(to, state()); outs += to }
            while (true) {
                val head = from.read(); val second = from.read()
                if (head < 0 || second < 0 || head and 15 == 8) return
                val len = (second and 127).let { if (it == 126) from.readUnsignedShort() else it }
                val mask = ByteArray(4).also(from::readFully)
                val text = ByteArray(len).also(from::readFully).also { b -> for (i in b.indices) b[i] = (b[i].toInt() xor mask[i % 4].toInt()).toByte() }.toString(Charsets.UTF_8)
                when {
                    "\"get_state\"" in text -> synchronized(outs) { frame(to, state()) }
                    "\"set_volume\"" in text -> {
                        // (sixteen steps, as its users say)
                        val v = Regex("\"volume\":(\\d+)").find(text)!!.groupValues[1].toInt().let { Math.round(it / 100f * 16) * 100 / 16 }
                        if (v != volume) { volume = v; all("""{"type":"volume_changed","volume":$v}""") }
                    }
                }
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
