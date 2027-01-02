package com.oneuibook.siren.next.spotify.soloist

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.os.Looper
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.local.PipeVoice
import com.oneuibook.siren.next.local.SongOut
import com.oneuibook.siren.next.local.SongVoiceTest
import com.oneuibook.siren.next.local.SongVoiceTest.Companion.heard
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.playback.EventLogs
import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.Step
import com.oneuibook.siren.next.spotify.soloist.SoloistTrouble.Kind
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyStore
import java.security.KeyStoreException
import java.security.MessageDigest
import java.security.cert.Certificate
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.zip.GZIPOutputStream
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlin.concurrent.thread

/**
 * The phone's Soloist (PhoneSoloist.kt) under the shared rules, with real processes, the real pipe and a real socket. In
 * Soloist's place stands a shell script that writes what Soloist writes; its socket is this test's ([Control]).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [SongVoiceTest.Track::class])
class PhoneSoloistTest {
    @get:Rule val folder = TemporaryFolder()
    private val app = (RuntimeEnvironment.getApplication() as SirenApp).also {
        it.noSession = true
        it.lyrics = LyricsStore(File(it.cacheDir, "soloist_lyrics").apply { mkdirs() }, Executors.newSingleThreadExecutor(), { _, _ -> null })
    }
    private val window = Window()
    private fun wait(what: String, f: () -> Boolean) = window.wait(what) { shadowOf(Looper.getMainLooper()).idle(); f() }

    private val computer = object : LinuxRuntime.Phone {
        val own: List<Certificate> = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(null as KeyStore?) }
            .trustManagers.filterIsInstance<X509TrustManager>().first().acceptedIssuers.take(1)
        var refuses = false
        override fun roots() = if (refuses) throw KeyStoreException("no store") else own
        override fun makePipe(at: File) = sh("mkfifo", "-m", "600", at.path)
        override fun signal(pid: Int, signal: Int) = sh("kill", "-$signal", "$pid")
        fun sh(vararg c: String) { ProcessBuilder(*c).start().waitFor() }
    }

    /** What the script is told, and what it was asked. */
    private lateinit var d: File
    private lateinit var linux: LinuxRuntime
    private lateinit var host: PhoneSoloist
    private lateinit var control: Control
    private var gives: () -> ByteArray = { tar("one") }
    private var asked = 0
    private val announced = CopyOnWriteArrayList<String>()
    private var there = 0
    private lateinit var soloist: SpotifySoloist
    private val told = CopyOnWriteArrayList<String>()
    @Volatile private var listed = listOf(Device("web", NAME, "Computer"), Device("sol_1", NAME, "Speaker"))

    private fun calls() = File(d, "calls").takeIf { it.exists() }?.readLines().orEmpty()
    private fun plays() = calls().filter { " -w " in it }
    private fun put(name: String, text: String) = File(d, name).writeText(text)

    @Before fun aPhoneWithTheRuntime() {
        assumeTrue("pipes, links and processes as Linux has them", System.getProperty("os.name") == "Linux")
        d = folder.newFolder("told")
        val native = folder.newFolder("lib")
        for (n in LinuxRuntime.NAMES.map { it.first }.distinct() + listOf("libsoloistguard.so", "libsoloistcheck.so")) File(native, n).writeText(n)
        val connectivity = app.getSystemService(ConnectivityManager::class.java)
        shadowOf(connectivity).setLinkProperties(connectivity.activeNetwork, LinkProperties().apply { setDnsServers(listOf(InetAddress.getByName("192.168.0.1"))) })
        linux = LinuxRuntime(app, "soloist", native, 35, computer)
        control = Control()
        put("version", "soloist 2.1.1.8 (built 2099-12-23)\n"); put("code", "0"); put("key.code", "0"); put("port", "${control.port}")
        File(native, "libsoloistrun.so").run {
            writeText("""
                #!/bin/sh
                D="$d"
                DATA="${linux.data}"
                echo "$*" >> "${'$'}D/calls"
                case "$1" in
                --version) echo "${'$'}SLR_PROG" >> "${'$'}D/looked"; /bin/cat "${'$'}D/version"; exit $(/bin/cat "${'$'}D/code");;
                setup-api-key) K=$(/bin/cat); echo "${'$'}K" > "${'$'}DATA/store"; echo "stored the key ${'$'}K"; echo "again ${'$'}K" >&2; exit $(/bin/cat "${'$'}D/key.code");;
                esac
                echo "$$" > "${'$'}DATA/soloist.pid"
                echo "INFO Secret Song by Secret Artist, spotify:track:secret, account secretuser"
                echo "INFO started ZeroConf service on port 4711 path /zc"
                trap 'echo ended >> "${'$'}D/calls"; exit 143' TERM
                case "$*" in *--pair*) while [ ! -f "${'$'}D/paired" ]; do /bin/sleep 0.02; done; exit 0;; esac
                /bin/cat "${'$'}D/port" > "${'$'}DATA/ws.port"
                if [ -f "${'$'}D/sound" ]; then /bin/cat "${'$'}D/sound" > "${'$'}SLR_PULSE_FIFO" 2>/dev/null & fi
                while [ ! -f "${'$'}D/die" ]; do /bin/sleep 0.02; done
                C=$(/bin/cat "${'$'}D/die"); /bin/rm "${'$'}D/die"; exit ${'$'}C
            """.trimIndent().replace("\"$1\"", "\"${'$'}1\""))
            setExecutable(true)
        }
        PipeVoice.make = { check(ProcessBuilder("mkfifo", it.path).start().waitFor() == 0) }
        synchronized(heard) { heard.clear() }
        SongOut.prefer(null)
        ShadowLog.clear()
        host = PhoneSoloist(app, { NAME }, linux, PhoneFetch { val b = gives(); asked++; PhoneFetch.Answer(200, null, b.size.toLong(), b.inputStream()) }) { p ->
            announced += "${p.name} ${p.port} ${p.path}"; there++
            assertEquals("never twice", 1, there)
            AutoCloseable { there-- }
        }
        soloist = SpotifySoloist(host, { listed }, { true }, window.later, SoloistTimes(login = 60, again = listOf(20, 30), looks = listOf(10, 10), looksLater = 30, answer = 200))
        soloist.listener = object : SpotifySoloist.Listener {
            override fun onState(state: SdkState) { told += "${state.trackId} ${if (state.paused) "stands" else "plays"}" }
        }
    }

    @After fun end() {
        if (!::soloist.isInitialized) return
        soloist.close()
        control.close()
        wait("all its programs' ends") { ProcessHandle.current().descendants().noneMatch { p -> p.info().arguments().map { a -> a.any { "libsoloistrun" in it } }.orElse(false) } }
        PipeVoice.setLevel(1f)
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** Soloist's socket: one server for all its runs, which knows whether an account is there. */
    private class Control : AutoCloseable {
        private val server = ServerSocket(0, 5, InetAddress.getLoopbackAddress())
        val port = server.localPort
        @Volatile var account = true
        val commands = CopyOnWriteArrayList<String>()
        @Volatile private var to: Socket? = null
        val talks get() = to != null
        init { thread(isDaemon = true) { runCatching { while (true) { val c = server.accept(); thread(isDaemon = true) { runCatching { c.use(::talk) } } } } } }

        private fun talk(c: Socket) {
            val i = DataInputStream(c.getInputStream())
            val head = StringBuilder()
            while (!head.endsWith("\r\n\r\n")) head.append(i.readByte().toInt().toChar())
            val key = head.lines().first { it.startsWith("Sec-WebSocket-Key: ") }.removePrefix("Sec-WebSocket-Key: ")
            val a = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray()))
            c.getOutputStream().write("HTTP/1.1 101 Switching Protocols\r\nSec-WebSocket-Accept: $a\r\n\r\n".toByteArray())
            to = c
            signed(account)
            while (true) {
                i.readByte()
                val n = (i.readByte().toInt() and 127).let { if (it == 126) i.readUnsignedShort() else it }
                val m = ByteArray(4).also(i::readFully)
                val text = String(ByteArray(n).also(i::readFully).mapIndexed { k, b -> (b.toInt() xor m[k % 4].toInt()).toByte() }.toByteArray())
                commands += JSONObject(text).optString("command")
            }
        }
        fun says(text: String) {
            val b = text.toByteArray()
            synchronized(this) { to!!.getOutputStream().write((if (b.size < 126) byteArrayOf(0x81.toByte(), b.size.toByte()) else byteArrayOf(0x81.toByte(), 126, (b.size shr 8).toByte(), b.size.toByte())) + b) }
        }
        fun signed(on: Boolean) { account = on; says("""{"type":"auth_state","logged_in":$on,"is_active":false}""") }
        fun plays(song: String, volume: Int = 100, status: String = "playing") = says("""{"type":"playback_state","status":"$status","volume":$volume,"audio_quality":{"tier":"lossless","source_bit_depth":24},""" +
            """"item":{"uri":"spotify:track:$song","decorations":{"identity":{"name":"Secret Song $song"},"playback":{"duration_ms":210000}}},"position":{"position_ms":1000,"speed":1.0},"is_active":true}""")
        override fun close() { server.close(); runCatching { to?.close() } }
    }

    private fun tar(program: String, name: String = "soloist-2.1/soloist"): ByteArray {
        val h = ByteArray(512)
        fun put(at: Int, s: String) = s.toByteArray().copyInto(h, at)
        val b = program.toByteArray()
        put(0, name); put(100, "0000755\u0000"); put(124, "%011o\u0000".format(b.size)); put(156, "0"); put(257, "ustar\u000000"); put(148, "        ")
        put(148, "%06o\u0000 ".format(h.sumOf { it.toInt() and 255 }))
        return ByteArrayOutputStream().also { z -> GZIPOutputStream(z).use { it.write(h + b + ByteArray(1024 + (512 - b.size % 512) % 512)) } }.toByteArray()
    }

    /** What the sound stand-in writes for [frames] of a sound whose sample n is n. */
    private fun sound(frames: Int, rate: Int = SongVoiceTest.RATE, format: Int = 5) {
        fun say(kind: Int, a: Int = 0, b: Int = 0, more: ByteArray = ByteArray(0)) =
            ByteBuffer.allocate(16 + more.size).order(ByteOrder.LITTLE_ENDIAN).putInt(0x31524C53).putInt(kind or (1 shl 16)).putInt(a).putInt(b).put(more).array()
        File(d, "sound").outputStream().use { o ->
            o.write(say(1, rate, format shl 8 or 2))
            (0 until frames).chunked(1024).forEach { p -> o.write(say(2, p.size * 8, more = ByteBuffer.allocate(p.size * 8).order(ByteOrder.LITTLE_ENDIAN).also { b -> p.forEach { n -> b.putFloat(level(n)).putFloat(-level(n)) } }.array())) }
            o.write(say(5))
        }
    }
    private fun level(n: Int) = (n % 30_000 + 1) / 32768f
    /** The left channel of what reached the output, without the silence around it. */
    private fun out() = synchronized(heard) { heard.filterIndexed { i, _ -> i % 2 == 0 } }.filter { it != 0f }

    private fun setUp() {
        gives = { tar("one") }
        assertNull(host.fetch().run {})
        assertNull(host.takeFetched())
        assertTrue(host.swap())
        assertNull(host.saveKey(KEY.toByteArray()))
    }
    private fun step(s: Step) = wait("$s, at ${soloist.step} ${soloist.trouble}") { soloist.step == s && soloist.job == null }
    private fun begin() { setUp(); soloist.load(true) {}; step(Step.READY) }

    // ---- the file

    @Test fun `what was fetched is looked at beside the one that is there, and takes its place only when told to`() {
        assertFalse(host.hasProgram)
        setUp()
        assertEquals("one", linux.soloist.readText())
        assertEquals("the file just fetched was asked, not the one in use", listOf(linux.fetched.path), File(d, "looked").readLines())
        assertFalse("nobody writes to it", linux.soloist.canWrite() && System.getProperty("user.name") != "root")

        gives = { tar("two") }
        assertNull(host.fetch().run {}); assertNull(host.takeFetched())
        assertTrue(host.hasNew)
        assertEquals("the one in use stands", "one", linux.soloist.readText())
        assertTrue(host.swap())
        assertEquals(listOf("two", false), listOf(linux.soloist.readText(), host.hasNew))

        fun refused(b: ByteArray, version: String = "soloist 2.1.1.8 (built 2099-12-23)\n", code: Int = 0): SoloistTrouble? {
            gives = { b }; put("version", version); put("code", "$code")
            assertNull(host.fetch().run {})
            return host.takeFetched()
        }
        assertEquals(SoloistTrouble(Kind.NOT_SOLOIST), refused("no archive".toByteArray()))
        assertEquals(SoloistTrouble(Kind.NOT_SOLOIST), refused(tar("x", "tool")))
        assertEquals("another program", SoloistTrouble(Kind.NOT_SOLOIST), refused(tar("x"), version = "hello\n"))
        assertEquals("its 90 days are over", SoloistTrouble(Kind.OLD), refused(tar("x"), code = 10))
        assertEquals(SoloistTrouble(Kind.ENDED, 126), refused(tar("x"), code = 126))
        assertEquals("nothing of these is left", listOf("two", false), listOf(linux.soloist.readText(), host.hasNew))
        assertEquals(emptyList<String>(), linux.soloist.parentFile!!.parentFile!!.list().orEmpty().filter { "part" in it || "new" in it })
        assertTrue("fetched only when told to", asked == 7)
    }

    // ---- the key, and what Soloist writes

    @Test fun `where Android refuses what goes around the program, it is said, and nothing waits for ever`() {
        computer.refuses = true
        soloist.load(true) {}
        soloist.fetch()
        wait("the refusal") { soloist.job == null && soloist.refused != null }
        assertEquals(SoloistTrouble.Kind.BLOCKED, soloist.refused!!.second.kind)
        assertFalse(host.hasProgram || host.hasNew)
        computer.refuses = false
        soloist.fetch()
        wait("it, tried again") { soloist.job == null && soloist.hasFile }
        assertNull(soloist.refused)
    }

    @Test fun `the key goes into its own store by its input, and nowhere else, nor does what it writes`() {
        assertFalse(host.hasKey)
        put("key.code", "0")
        begin()
        assertTrue(host.hasKey)
        control.plays("secret")
        wait("the song") { told.lastOrNull() == "secret plays" }
        assertTrue("never as an argument", calls().none { KEY in it })
        assertEquals("setup-api-key --data-dir ${linux.data}", calls().first { "key" in it })
        val logs = ShadowLog.getLogs().map { "${it.msg} ${it.throwable}" } + EventLogs.connect.lines() + EventLogs.output.lines() + host.report()
        for (never in listOf(KEY, "Secret", "secret", "4711", "/zc", "${control.port}")) assertEquals(never, emptyList<String>(), logs.filter { never in it })
        val kept = (app.filesDir.walk() + app.cacheDir.walk() + File(app.dataDir, "shared_prefs").walk()).filter { it.isFile && KEY in it.readText(Charsets.ISO_8859_1) }.toList()
        assertEquals("Soloist's own store alone", listOf(File(linux.data, "store")), kept)

        put("key.code", "2")
        soloist.turn(false)
        assertEquals("a key that Spotify does not know", SoloistTrouble(Kind.KEY, 2), host.saveKey("other".toByteArray()))
        wait("its end") { "ended" in calls() }
        assertTrue(host.erase())
        assertFalse("all of it is gone", linux.data.exists() || host.hasProgram || host.hasKey)
    }

    // ---- running

    @Test fun `it starts as the plan says, and its sound reaches the output as it came`() {
        sound(8_000)
        begin()
        assertEquals("-n $NAME -D ${linux.data} -C ${linux.cache} -z 300 -w 127.0.0.1:0 -i 100 --volume-passthrough --volume-normalization off -v", plays().single())
        assertEquals("sol_1", soloist.deviceId)
        control.plays("a")
        wait("the song") { told.lastOrNull() == "a plays" }
        wait("all of its sound") { out().size >= 8_000 }
        assertEquals("sample for sample", List(8_000, ::level), out())
        assertTrue(host.report(), "44100 Hz" in host.report() && "errors: none" in host.report())
        soloist.seek(9_000)
        wait("the command") { "seek" in control.commands }
        control.says("""{"type":"error","message":"command requires authentication"}""")
        wait("it in the report") { "errors: 1, last: needs an account after seek, signed in" in host.report() }

        val voice = PipeVoice.now!!
        soloist.close()
        wait("its end") { calls().last() == "ended" }
        wait("the voice's too") { voice.came() == null }
    }

    @Test fun `Spotify evens out the loudness only when it is asked to, and it is told so either way`() {
        begin()
        assertFalse("as it was already", soloist.even(false))
        control.plays("a")
        wait("the song") { told.lastOrNull() == "a plays" }
        assertTrue(soloist.even(true))
        wait("another one") { plays().size == 2 }
        step(Step.READY)
        assertEquals("nothing else is another", plays()[0].replace("--volume-normalization off", "--volume-normalization normal"), plays()[1])
        assertTrue(soloist.even(false))
        wait("the third") { plays().size == 3 }
        step(Step.READY)
        assertEquals("Soloist keeps the last word: off is said too", plays()[0], plays()[2])
        assertEquals("no fault", 0, soloist.restarts)
    }

    @Test fun `Spotify's volume bar is a factor by the law of Siren's own, and a start again keeps it`() {
        assertEquals(listOf(1f, 1f, 0.25f, 0f), listOf(-1, 100, 50, 0).map(PhoneSoloist::factor))
        begin()
        val first = PipeVoice.now!!
        assertEquals("nothing is known yet", 1f, first.volume)
        control.plays("a", volume = 100)
        wait("the song") { told.isNotEmpty() }
        assertEquals("as it came", 1f, first.volume)
        control.says("""{"type":"volume_changed","volume":50}""")
        wait("it") { first.volume == 0.25f }
        control.says("""{"type":"volume_changed","volume":0}""")
        wait("silence that still plays") { first.volume == 0f }
        control.says("""{"type":"volume_changed","volume":30}""")
        wait("it again") { first.volume == 0.3f * 0.3f }
        assertTrue("it is never told how loud to be", "set_volume" !in control.commands)

        put("die", "1")
        wait("another one") { plays().size == 2 }
        assertTrue(plays().last(), " -i 30 " in plays().last())
        wait("its voice") { PipeVoice.now !== first }
        assertEquals("as loud as before, from the first sample on", 0.3f * 0.3f, PipeVoice.now!!.volume)
        step(Step.READY)
    }

    @Test fun `it dies, comes again, and is given up in the end`() {
        begin()
        put("die", "1")
        wait("another one") { plays().size == 2 }
        step(Step.READY)
        assertEquals(1, soloist.restarts)
        put("die", "10")
        step(Step.FAILED)
        assertEquals("its 90 days are over: no other start would do better", listOf(SoloistTrouble(Kind.OLD, 10), 2), listOf(soloist.trouble, plays().size))
    }

    @Test fun `a sound that Siren does not take ends it, and it is not begun over and over`() {
        begin()
        sound(100, rate = 1_000)
        put("die", "1")
        step(Step.FAILED)
        assertEquals(Kind.BLOCKED, soloist.trouble!!.kind)
        val n = plays().size
        assertTrue("$n", n <= 3)
        File(d, "sound").delete()
        soloist.tryAgain()
        step(Step.READY)
    }

    // ---- the account

    @Test fun `without an account it is announced under its name, and no longer once it has one`() {
        control.account = false
        setUp()
        soloist.load(true) {}
        step(Step.PAIRING)
        wait("the announcement") { there == 1 }
        assertEquals("$NAME 4711 /zc", announced.single())
        control.signed(true)
        step(Step.READY)
        assertEquals(0, there)
        assertNull("one that has none is not made to forget it", PhoneSoloist(app, { NAME }, linux).pair())
        soloist.turn(false)
        wait("its end") { calls().last() == "ended" }
        assertEquals("once in all", 1, announced.size)
    }

    @Test fun `another account is a wait of its own, announced until it is over`() {
        begin()
        assertEquals(0, there)
        control.account = true
        soloist.pair()
        wait("the wait") { calls().any { "--pair" in it } && there == 1 }
        assertEquals("-n $NAME -D ${linux.data} -v --pair", calls().last { "--pair" in it })
        assertTrue("the other one was ended first", calls().indexOf("ended") in 0 until calls().indexOfFirst { "--pair" in it })
        put("paired", "")
        wait("a player with the new account") { plays().size == 2 }
        step(Step.READY)
        assertEquals(0, there)
        assertNotNull("nothing in its folder was touched", File(linux.data, "store").takeIf { it.exists() })
    }

    private companion object {
        const val NAME = "Siren (Galaxy Z Fold6)"
        const val KEY = "k3y-0f-the-us3r"
    }
}
