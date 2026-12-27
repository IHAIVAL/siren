package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.desktop.ffi.Signature
import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.spotify.soloist.SoloistTimes
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.util.concurrent.Callable
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** A Soloist of the user's in [dir] that is none: [FakeSoloist] in the program's place, and nothing of Windows'. */
open class SoloistStage(val dir: File) {
    init { Libraries.find() }

    val root = File(dir, "soloist")
    /** Which Soloist it is from its next start on ([FakeSoloist]). */
    @Volatile var mode = ""
    val held = AtomicInteger()
    val levels = CopyOnWriteArrayList<Float>()
    @Volatile var signature = Signature(0u, "Spotify AB")
    /** The names of those that have none all the same. */
    val unsigned = CopyOnWriteArrayList<String>()
    /** What became of a file before it was used, in turn. */
    val looks = CopyOnWriteArrayList<String>()
    /** In the place of Spotify's server, which no test asks: nobody is there. */
    open val fetch = SoloistFetch(URI("http://127.0.0.1:1/soloist.zip"))
    val windows = object : SoloistWindows {
        // (on Windows by Windows itself)
        override fun hold(pid: Long): AutoCloseable {
            val real = if (Pc.windows) SoloistWindows.Real.hold(pid) else null
            held.incrementAndGet()
            return AutoCloseable { real?.close(); held.decrementAndGet() }
        }
        override fun signature(f: File) = (if (f.name in unsigned) Signature(0x800B0100u, null) else signature).also { looks += "signature of ${f.name}" }
        override fun mark(f: File, address: String) { looks += "${f.name} from $address" }
        override fun volume(pids: List<Long>) = object : SoloistWindows.Volume {
            override fun set(level: Float) { levels += level }
            override fun watch(on: Boolean) {}
            override fun close() {}
        }
    }

    /** The fake as a program of its own, by this test's Java. */
    open fun program(): List<String> {
        fun of(c: Class<*>) = File(c.protectionDomain.codeSource.location.toURI()).path
        // (Java tells of these where they are set, and that is no line of the fake's)
        val quiet = if (Pc.windows) emptyList() else listOf("env", "-u", "JAVA_TOOL_OPTIONS", "-u", "_JAVA_OPTIONS")
        return quiet + listOf(File(System.getProperty("java.home"), "bin/java").path, "-Xshare:auto", "-XX:TieredStopAtLevel=1", "-Dmode=$mode", "-cp",
            of(FakeSoloist::class.java) + File.pathSeparator + of(Unit::class.java), FakeSoloist::class.java.name)
    }

    val files by lazy { SoloistFiles(root, windows, fetch = fetch) { exe -> looks += "${exe.name} runs"; program() } }

    /** As a user has it who went through the page once. */
    fun given(session: Boolean = true) {
        for ((f, text) in listOf("bin/soloist.exe" to "x", "data/store" to FakeSoloist.KEY) + if (session) listOf("data/session" to "x") else emptyList()) File(root, f).apply { parentFile.mkdirs() }.writeText(text)
    }

    fun zip(vararg files: String = arrayOf("soloist.exe")): File = File(dir, "soloist ${files.size}.zip").also { f ->
        ZipOutputStream(f.outputStream()).use { z -> for (n in files) { z.putNextEntry(ZipEntry(n)); z.write(ByteArray(4)); z.closeEntry() } }
    }

    /** Spotify's program with [beside] it: a name, and what the file begins with. */
    fun zipWith(vararg beside: Pair<String, String>): File = File(dir, "soloist with ${beside.size}.zip").also { f ->
        ZipOutputStream(f.outputStream()).use { z -> for ((n, text) in listOf("soloist/soloist.exe" to "MZ…") + beside) { z.putNextEntry(ZipEntry(n)); z.write(text.toByteArray()); z.closeEntry() } }
    }

    // ---- what Soloist says and was told

    /** Soloist says [lines], or ends ("exit 1"). */
    fun say(vararg lines: String) {
        val to = File(root, "say")
        val until = System.nanoTime() + 20_000_000_000
        while (to.exists()) { check(System.nanoTime() < until) { "Soloist does not listen" }; Thread.sleep(5) }
        File(root, "say.part").apply { writeText(lines.joinToString("\n") { it.replace("\n", " ") }) }.let { assertTrue(it.renameTo(to)) }
    }
    fun pick() = File(root, "picked").writeText("")

    fun told(): List<String> = File(root, "told").takeIf { it.isFile }?.readLines().orEmpty()
    fun starts() = told().count { it.startsWith("-n") && "--ws" in it }
    fun commands() = told().filter { it.startsWith("{") }.map { JSONObject(it) }.map { o ->
        assertEquals("command", o.getString("type"))
        o.getString("command") + listOf("position_ms", "enabled", "volume").filter(o::has).joinToString("") { " ${o.get(it)}" }
    }

    fun playing(song: String = "a", at: Long = 45_000, status: String = "playing", tier: String = "lossless", bits: String = "24", active: Boolean = true,
                vararg can: String) =
        """{"type":"playback_state","status":"$status","audio_quality":{"tier":"$tier","source_bit_depth":$bits},"item":{"uri":"spotify:track:$song","entity_type":"track",
            "decorations":{"identity":{"name":"Song $song"},"playback":{"duration_ms":210000,"content_ratings":[]}}},"context":{"uri":"spotify:playlist:p"},
            "position":{"position_ms":$at,"timestamp_ms":${System.currentTimeMillis()},"speed":1.0},"volume":100,"is_active":$active${if (can.isEmpty()) "" else can.joinToString(",", ""","available_actions":{""", "}") { """"$it":{}""" }}}"""""
    fun status(word: String) = """{"type":"playback_changed","status":"$word"}"""
}

/** [SpotifySoloist] with [FakeSoloist] in the program's place, and a thread of the test's in the window's. */
abstract class SoloistRig : SoloistStage(Files.createTempDirectory("soloist").toFile()) {
    /** (as Soloist's real one: not letters and digits alone) */
    val id = "0123456789abcdef-89abcdef_01234567"

    private val broke = CopyOnWriteArrayList<Throwable>()
    private val window = Executors.newSingleThreadScheduledExecutor()
    val later: (Long, () -> Unit) -> Unit = { ms, f -> runCatching { window.schedule({ runCatching(f).onFailure { broke += it } }, ms, TimeUnit.MILLISECONDS) } }
    fun <T> onWindow(f: () -> T): T = window.submit(Callable(f)).get(20, TimeUnit.SECONDS)

    @Volatile var signed = true
    /** What Spotify lists for the account; null: it does not answer. */
    @Volatile var listed: List<Device>? = listOf(Device("phone", "거실 폰", "Smartphone"), Device(id, Pc.connectName, "Speaker"))
    val kept = object : SpotifySoloist.Kept { @Volatile override var id = "" }
    open val times = SoloistTimes(login = 150, again = listOf(50, 80, 110), looks = listOf(20, 20, 20), looksLater = 60, answer = 300)
    val soloist: PcSoloist by lazy {
        PcSoloist(files, { listed ?: throw java.io.IOException("no network") }, { signed }, later, times, kept, File(dir, "soloist-probe"))
    }

    @After fun end() {
        onWindow { soloist.close() }
        wait("the programs' end") { held.get() == 0 }
        window.shutdownNow()
        dir.deleteRecursively()
        assertEquals(emptyList<Throwable>(), broke)
    }

    fun wait(what: String, ms: Long = 20_000, f: () -> Boolean) {
        val until = System.nanoTime() + ms * 1_000_000
        while (!onWindow(f)) { if (System.nanoTime() > until) fail("still waiting for $what: ${soloist.step} ${soloist.trouble}"); Thread.sleep(5) }
    }
    fun step(s: SpotifySoloist.Step) = wait("$s") { soloist.step == s && soloist.job == null }
}
