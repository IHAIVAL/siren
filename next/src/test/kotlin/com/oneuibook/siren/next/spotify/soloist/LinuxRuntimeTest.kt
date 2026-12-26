package com.oneuibook.siren.next.spotify.soloist

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import com.oneuibook.siren.next.settings.Licenses
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import java.io.File
import java.io.RandomAccessFile
import java.net.InetAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.security.KeyStore
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.util.concurrent.TimeUnit
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * The Linux runtime for Soloist (spotify/soloist/LinuxRuntime.kt) on a computer: a shell script stands in the launcher's place, so
 * what is started is a real process and what it sees is what a program would see (no PATH to a computer's programs either). The runtime itself is tested by
 * soloist-runtime/native/test and, inside the app, by CI's emulator (.github/workflows/soloist-runtime.yml).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LinuxRuntimeTest {
    @get:Rule val folder = TemporaryFolder()
    private val app: Context get() = RuntimeEnvironment.getApplication()
    private lateinit var native: File
    private val started = mutableListOf<Process>()

    private val computer = object : LinuxRuntime.Phone {
        val own: List<Certificate> = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(null as KeyStore?) }
            .trustManagers.filterIsInstance<X509TrustManager>().first().acceptedIssuers.take(3)
        override fun roots() = own
        override fun makePipe(at: File) = sh("mkfifo", "-m", "600", at.path)
        override fun signal(pid: Int, signal: Int) = sh("kill", "-$signal", "$pid")
        fun sh(vararg c: String) { ProcessBuilder(*c).start().waitFor() }
    }

    private fun linux(name: String = "soloist", sdk: Int = 35) = LinuxRuntime(app, name, native, sdk, computer)
    private fun launcher(script: String) = File(native, "libsoloistrun.so").run { writeText("#!/bin/sh\n$script\n"); setExecutable(true) }
    private val home get() = File(app.filesDir, "soloist/linux")

    @Before fun aPhoneWithTheRuntime() {
        assumeTrue("pipes, links and processes as Linux has them", System.getProperty("os.name") == "Linux")
        native = folder.newFolder("lib", "arm64")
        for (n in LinuxRuntime.NAMES.map { it.first }.distinct() + listOf("libsoloistguard.so", "libsoloistcheck.so")) File(native, n).writeText(n)
        launcher("exit 0")
        net("192.168.0.1")
    }
    @org.junit.After fun nothingRunsOn() = started.forEach { it.destroyForcibly() }

    private val connectivity get() = app.getSystemService(ConnectivityManager::class.java)
    private fun net(vararg servers: String) = LinkProperties().apply { setDnsServers(servers.map(InetAddress::getByName)) }
        .also { shadowOf(connectivity).setLinkProperties(connectivity.activeNetwork, it) }

    @Test fun itSaysWhyItCannotBeUsed() {
        assertNull(linux().unusable)
        assertEquals("Android 13", LinuxRuntime.Unusable.OLD_ANDROID, linux(sdk = 33).unusable)
        assertNull("Android 14", linux(sdk = 34).unusable)
        File(native, "libsoloistrun.so").delete()
        assertEquals("a build without it", LinuxRuntime.Unusable.NOT_IN_BUILD, linux().unusable)
        assertTrue(runCatching { linux().start(LinuxRuntime.Program.CHECK) }.exceptionOrNull() is IllegalStateException)
    }

    @Test fun whatIsPreparedAroundAProgram() {
        val l = linux()
        l.ahead.parentFile!!.mkdirs()
        l.ahead.writeText("old!")
        val player = RandomAccessFile(l.ahead, "rw")
        l.pipe.writeText("no pipe")
        net("fe80::1", "2001:4860:4860::8888", "192.168.0.1", "8.8.8.8", "1.1.1.1")
        l.prepare()
        for ((from, to) in LinuxRuntime.NAMES) assertEquals(to, File(native, from).toPath(), Files.readSymbolicLink(File(home, "lib/$to").toPath()))
        assertEquals("three at the most, none that needs an interface", "nameserver 192.168.0.1\nnameserver 8.8.8.8\nnameserver 1.1.1.1\noptions timeout:3 attempts:3\n", File(home, "r").readText())
        val pem = CertificateFactory.getInstance("X.509").generateCertificates(File(home, "ca.pem").inputStream())
        assertEquals("the phone's own certificates, as Linux programs read them", computer.own, pem.toList())
        assertTrue("a pipe, not a file", Files.readAttributes(l.pipe.toPath(), java.nio.file.attribute.BasicFileAttributes::class.java).isOther)
        assertEquals("nothing of an earlier player's number", 0L, l.ahead.length())
        player.use { it.write(byteArrayOf(1, 2, 3, 4)) }
        assertEquals("one that goes on playing is still heard", listOf<Byte>(1, 2, 3, 4), l.ahead.readBytes().toList())
        assertEquals("rwx------", java.nio.file.attribute.PosixFilePermissions.toString(Files.getPosixFilePermissions(l.data.toPath())))

        // an update of the app moves its libraries
        val old = native
        native = folder.newFolder("updated").also { old.copyRecursively(it, overwrite = true) }
        linux().prepare()
        assertEquals(File(native, "libglibc_c.so").toPath(), Files.readSymbolicLink(File(home, "lib/libc.so.6").toPath()))
    }

    @Test fun nothingOfTheAppsEnvironmentGoesAlong() {
        launcher("/usr/bin/env; echo \"at $(pwd)\"; echo \"with $*\"")
        val l = linux()
        l.prepare()
        val lines = mutableListOf<String>()
        val ended = LinuxRuntime.finish(l.start(LinuxRuntime.Program.SOLOIST, listOf("--data-dir", "a b")), 10) { lines += it }
        assertTrue("$lines", ended.well)
        val seen = lines.filter { "=" in it }.associate { it.substringBefore('=') to it.substringAfter('=') } - setOf("PWD", "OLDPWD", "SHLVL", "_") // (the shell's own)
        assertEquals("only what is set for it", l.environment(LinuxRuntime.Program.SOLOIST, LinuxRuntime.How.EITHER), seen)
        assertEquals(setOf("PATH", "HOME", "TMPDIR", "TZ", "LANG", "SSL_CERT_FILE", "SLR_PROG", "SLR_LDSO", "SLR_HOW", "SLR_X_LD_LIBRARY_PATH", "SLR_X_LD_PRELOAD",
            "SLR_X_GLIBC_TUNABLES", "SLR_MAP", "SLR_PULSE_FIFO", "SLR_PULSE_AHEAD", "SLR_PULSE_TRACK_MS"), seen.keys)
        assertEquals(File(app.filesDir, "soloist/program/soloist").path, seen["SLR_PROG"])
        assertTrue("every place it is told of is the app's own", seen.filterKeys { it !in setOf("PATH", "TZ", "LANG", "SLR_HOW", "SLR_X_GLIBC_TUNABLES", "SLR_PULSE_TRACK_MS", "SLR_MAP") }
            .values.all { it.startsWith(app.filesDir.path) || it.startsWith(app.cacheDir.path) || it.startsWith(native.path) })
        assertTrue("$lines", "at ${home.canonicalPath}" in lines && "with --data-dir a b" in lines)
    }

    @Test fun theCheckProgramIsOursOutOfTheApk() {
        launcher("/bin/cat \"\$SLR_PROG\"")
        val l = linux()
        l.prepare()
        repeat(2) {
            val lines = mutableListOf<String>()
            LinuxRuntime.finish(l.start(LinuxRuntime.Program.CHECK), 10) { lines += it }
            assertEquals(listOf("libsoloistcheck.so"), lines)
        }
        assertFalse("nobody changes it", "w" in java.nio.file.attribute.PosixFilePermissions.toString(Files.getPosixFilePermissions(File(app.filesDir, "soloist/check").toPath())))
        assertEquals("soloist-builds.spotifycdn.com", l.environment(LinuxRuntime.Program.CHECK, LinuxRuntime.How.FILE)["SLR_CHECK_NAME"])
    }

    @Test fun theNameServersFollowTheNetwork() {
        val l = linux()
        l.prepare()
        val before = shadowOf(connectivity).networkCallbacks.toSet()
        val follows = l.followNetwork()
        val callback = (shadowOf(connectivity).networkCallbacks - before).single()
        callback.onLinkPropertiesChanged(connectivity.activeNetwork!!, net("10.0.0.1"))
        assertEquals("nameserver 10.0.0.1\noptions timeout:3 attempts:3\n", File(home, "r").readText())
        follows.close()
        assertEquals("it follows no longer", before, shadowOf(connectivity).networkCallbacks.toSet())
        l.eraseAll()
        callback.onLinkPropertiesChanged(connectivity.activeNetwork!!, net("10.0.0.2"))
        assertFalse("nothing comes back", home.exists())
    }

    private fun waitFor(what: () -> Boolean) { repeat(200) { if (what()) return; Thread.sleep(25) }; throw AssertionError("nothing came") }

    @Test fun aSoloistFromBeforeIsEnded() {
        launcher("trap 'exit 0' TERM; echo \$\$ > ../data/soloist.pid; while :; do /bin/sleep 0.05; done")
        val l = linux()
        l.prepare()
        assertFalse("none was left", l.endLeftOver())
        val p = l.start(LinuxRuntime.Program.SOLOIST).also { started += it }
        waitFor { File(l.data, "soloist.pid").run { exists() && length() > 0 } }
        File(l.data, "ws.port").writeText("1")
        assertTrue(l.endLeftOver())
        assertTrue("ended", p.waitFor(5, TimeUnit.SECONDS))
        assertEquals("nothing tells of it any more", emptyList<String>(), l.data.list()!!.toList())

        // the number belongs to another program by now
        val other = ProcessBuilder("sh", "-c", "echo $$; exec sleep 30").start().also { started += it }
        File(l.data, "soloist.pid").writeText(other.inputStream.bufferedReader().readLine())
        assertFalse(l.endLeftOver())
        assertTrue("left alone", other.isAlive)
    }

    @Test fun askedToEndItMaySayItsLastWords() {
        launcher("trap 'echo last; exit 3' TERM; echo first; while :; do /bin/sleep 0.05; done")
        val l = linux()
        l.prepare()
        val p = l.start(LinuxRuntime.Program.SOLOIST).also { started += it }
        val lines = p.inputStream.bufferedReader()
        assertEquals("first", lines.readLine())
        l.ask(p)
        assertEquals("last", lines.readLine())
        assertTrue(p.waitFor(5, TimeUnit.SECONDS) && p.exitValue() == 3)
        l.ask(p) // (nobody else is asked in its place)
    }

    @Test fun oneThatWasFetchedIsAskedBesideTheOneInUse() {
        val l = linux()
        val places = LinuxRuntime.Program.entries.associateWith { l.environment(it, LinuxRuntime.How.EITHER)["SLR_PROG"] }
        assertEquals(mapOf(LinuxRuntime.Program.SOLOIST to l.soloist.path, LinuxRuntime.Program.FETCHED to l.fetched.path, LinuxRuntime.Program.CHECK to File(app.filesDir, "soloist/check").path), places)
        assertEquals("what is started is Soloist as Siren fetched it, and Siren's own check: nothing else (CLAUDE.md)", 3, LinuxRuntime.Program.entries.size)
    }

    @Test fun allIsErasedAndNothingElse() {
        val outside = folder.newFolder("outside").also { File(it, "kept").writeText("kept") }
        val l = linux()
        l.prepare()
        Files.createSymbolicLink(File(l.data, "link").toPath(), outside.toPath())
        val other = linux("linux-check").apply { prepare() }
        l.eraseAll()
        assertFalse(File(app.filesDir, "soloist").exists() || File(app.cacheDir, "soloist").exists())
        assertTrue("a link goes, what it leads to stays", File(outside, "kept").exists())
        assertTrue("the app's libraries stay", File(native, "libglibc_c.so").exists())
        assertTrue("another one's stays", other.pipe.exists())
    }

    @Test fun aProgramThatDoesNotEndIsEnded() {
        launcher("read key; echo \"got \${#key}\"; exec /bin/sleep 30")
        val l = linux()
        l.prepare()
        val lines = mutableListOf<String>()
        val p = l.start(LinuxRuntime.Program.SOLOIST)
        val ended = LinuxRuntime.finish(p, 1, "x".repeat(40).toByteArray() + '\n'.code.toByte()) { lines += it }
        assertTrue(ended.late && !ended.well && !p.isAlive)
        assertEquals("what it is given reaches its standard input", listOf("got 40"), lines)
    }

    // ---- the check of Settings > 디버그

    private fun message(kind: Int, a: Int, b: Int, stream: Int = 1) = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).putInt(0x31524C53).putInt(kind or (stream shl 16)).putInt(a).putInt(b).array()

    @Test fun theSoundIsTakenAndOnlyCounted() {
        val l = linux()
        l.prepare()
        fun taken(write: (RandomAccessFile) -> Unit) = RuntimeCheck.Taken(l.pipe).also { t -> RandomAccessFile(l.pipe, "rw").use(write); t.close() }
        val second = ByteArray(8192) { 7 }
        fun play(to: RandomAccessFile, bytes: Int) {
            to.write(message(1, 44100, 5 shl 8 or 2))
            var left = bytes
            while (left > 0) minOf(left, second.size).let { n -> to.write(message(2, n, 0)); to.write(second, 0, n); left -= n }
            to.write(message(5, 0, 0))
        }
        taken { play(it, 352800) }.let { assertTrue("$it", it.well) }
        taken { play(it, 352000) }.let { assertFalse("part of it: $it", it.well) }
        taken { it.write(message(1, 48000, 3 shl 8 or 2)); it.write(message(2, 352800, 0)) }.let { assertFalse("$it", it.well) }
        assertFalse("nothing", taken { }.well)
        assertFalse("out of step", taken { it.write(ByteArray(64)) }.well)
    }

    @Test fun theCheckTellsWhatWorkedAndWhatDidNot() {
        launcher("echo 'slr: program ok'; echo 'check start ok'; echo 'check names errno 22'; echo 'check tone ok'; echo 'check done 1'; exit 1")
        val ways = RuntimeCheck.run(linux("linux-check"))
        assertEquals(listOf(LinuxRuntime.How.FILE, LinuxRuntime.How.MEMORY), ways.map { it.how })
        for (w in ways) {
            assertEquals(listOf("start", "tone"), w.good)
            assertEquals(listOf("names errno 22"), w.bad)
            assertTrue(w.whole && !w.well && w.ended.code == 1)
        }
        assertFalse("nothing of it stays", File(app.filesDir, "linux-check").exists())

        launcher("echo 'x: error while loading shared libraries: /data/app/lib/libc.so.6: no'; exit 127")
        RuntimeCheck.run(linux("linux-check")).first().let { w ->
            assertFalse(w.whole)
            assertEquals("why, without a place", listOf("x: error while loading shared libraries: libc.so.6: no"), w.bad)
        }
    }

    @Test fun whatTheApkSaysOfItIsNamed() {
        val files = Licenses.files(app)
        // (a build without the runtime says nothing of it, one with it all)
        assertArrayEquals(files.filter { it == Licenses.RUNTIME }.flatMap { listOf(it, "LGPL-2.1.txt", "libgcc-libatomic.txt") }.sorted().toTypedArray(),
            files.filter { it in listOf(Licenses.RUNTIME, "LGPL-2.1.txt", "libgcc-libatomic.txt") }.sorted().toTypedArray())
        assertEquals("GNU Lesser General Public License 2.1", Licenses.title(app, "LGPL-2.1.txt"))
    }
}
