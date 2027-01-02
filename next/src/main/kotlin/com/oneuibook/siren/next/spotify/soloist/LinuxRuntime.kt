package com.oneuibook.siren.next.spotify.soloist

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.os.Build
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.io.RandomAccessFile
import java.net.Inet4Address
import java.net.Inet6Address
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.PosixFilePermissions
import java.security.KeyStore
import java.security.cert.Certificate
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Starts a program made for Linux inside this app, without root (soloist-runtime/README.md, docs/SOLOIST_PHONE_SIREN_PLAN.md 6).
 * Only the test builds hold what it takes ([unusable]). It starts Spotify's Soloist and Siren's own small check program and
 * nothing else ([Program]); nothing of the app's environment goes along.
 *
 * Everything lies under [name] in the app's own folders, so that two of these do not touch each other. All of it waits for
 * files and programs: never on the main thread.
 */
class LinuxRuntime(
    private val app: Context,
    name: String = "soloist",
    private val native: File = libraries(app),
    private val sdk: Int = Build.VERSION.SDK_INT,
    private val phone: Phone = Phone.Real,
) {
    /** Why no program can be started here. */
    enum class Unusable {
        /** This build does not hold the runtime: a release build, or one made where it cannot be built. */
        NOT_IN_BUILD,
        /** Below Android 14 the app sandbox does not let glibc start a thread (clone3). */
        OLD_ANDROID,
    }
    val unusable: Unusable? get() = when {
        !File(native, LAUNCHER).isFile -> Unusable.NOT_IN_BUILD
        sdk < Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> Unusable.OLD_ANDROID
        else -> null
    }

    /** The programs that are started this way. There are no others (CLAUDE.md). */
    enum class Program {
        /** Spotify's, as Siren fetched it from Spotify's address into [soloist]. */
        SOLOIST,
        /** The same, fetched just now into [fetched]: only asked for its version, before it takes the other one's place. */
        FETCHED,
        /** Siren's own (soloist-runtime/native/check.c), out of the APK. */
        CHECK,
    }

    /** How the launcher gets the program into memory: straight from its file, by way of a file in memory, or the first that works. */
    enum class How(internal val word: String) { FILE("file"), MEMORY("memfd"), EITHER("auto") }

    private val root = File(app.filesDir, name)
    private val passing = File(app.cacheDir, name)
    /** Where programs are started: glibc reads the name servers from "r" there (soloist-runtime/glibc/prepare.py). */
    private val home = File(root, "linux")
    private val lib = File(home, "lib")
    private val certificates = File(home, "ca.pem")
    private val tmp = File(passing, "tmp")
    /** The check program's copy: like Soloist it is started from the data folder, where Android has other rules than for its own library folder. */
    private val checker = File(root, "check")

    /** Where Soloist belongs, and its own folders: its data (--data-dir) and what it may lose (--cache-dir). */
    val soloist = File(root, "program/soloist")
    /** Where one that was fetched is unpacked and looked at. */
    val fetched = File(root, "program.part/soloist")
    val data = File(root, "data")
    val cache = File(passing, "cache")

    /** The sound comes through here, from memory to memory: a pipe holds nothing on the disk. [prepare] makes it. */
    val pipe = File(home, "pipe")
    /**
     * One little-endian 32-bit number: the microseconds of sound that were taken out of [pipe] and have not reached the ear. Who
     * plays the sound makes the file and writes the number in place, several times a second; until then Soloist is told [TRACK_MS].
     */
    val ahead = File(home, "ahead")

    /** Makes what a program needs around it. Before each start: an update of the app moves the files the links lead to. */
    fun prepare() {
        erase(lib)
        for (d in listOf(lib, tmp, data, cache)) d.mkdirs()
        Files.setPosixFilePermissions(data.toPath(), PosixFilePermissions.fromString("rwx------"))
        for ((from, to) in NAMES) File(native, from).takeIf { it.exists() }?.let { Files.createSymbolicLink(File(lib, to).toPath(), it.toPath()) }
        val net = app.getSystemService(ConnectivityManager::class.java)
        nameServers(net.getLinkProperties(net.activeNetwork))
        put(certificates, phone.roots().joinToString("") { "-----BEGIN CERTIFICATE-----\n${LINES.encodeToString(it.encoded)}\n-----END CERTIFICATE-----\n" })
        if (!isPipe(pipe)) { erase(pipe); phone.makePipe(pipe) }
        // (what an earlier player said; emptied in place, for one that still holds it open)
        if (ahead.exists()) RandomAccessFile(ahead, "rw").use { it.setLength(0) }
    }

    /** The phone's name servers, in the form Linux keeps them; a program that runs reads them again. */
    private fun nameServers(net: LinkProperties?) {
        val servers = net?.dnsServers.orEmpty()
            .filterNot { it is Inet6Address && it.isLinkLocalAddress } // (needs an interface name that glibc would have to know)
            .sortedBy { it !is Inet4Address }.take(3)
        put(File(home, "r"), servers.joinToString("") { "nameserver ${it.hostAddress}\n" } + "options timeout:3 attempts:3\n")
    }

    /** Keeps the name servers right while a program runs and the phone changes its network, until it is closed. */
    fun followNetwork(): AutoCloseable {
        val net = app.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            // (the folder may be gone: [eraseAll])
            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) { runCatching { nameServers(linkProperties) } }
        }
        net.registerDefaultNetworkCallback(callback)
        return AutoCloseable { runCatching { net.unregisterNetworkCallback(callback) } }
    }

    /** [program] with [args], after [prepare]. What it writes, to either output, is the process' one output. */
    fun start(program: Program, args: List<String> = emptyList(), how: How = How.EITHER): Process {
        check(unusable == null) { "the Linux runtime: $unusable" }
        if (program == Program.CHECK) { checker.delete(); File(native, "libsoloistcheck.so").copyTo(checker).setReadOnly() }
        return ProcessBuilder(listOf(File(native, LAUNCHER).path) + args).directory(home).redirectErrorStream(true)
            .apply { environment().run { clear(); putAll(environment(program, how)) } }.start()
    }

    /** All that a program finds in its environment. SLR_…: for the launcher, the guard and the sound stand-in. */
    internal fun environment(program: Program, how: How): Map<String, String> = mapOf(
        "PATH" to "/system/bin", "HOME" to home.path, "TMPDIR" to tmp.path, "TZ" to "UTC0", "LANG" to "C.UTF-8", "SSL_CERT_FILE" to certificates.path,
        "SLR_PROG" to when (program) { Program.SOLOIST -> soloist; Program.FETCHED -> fetched; Program.CHECK -> checker }.path, "SLR_LDSO" to File(native, "libglibc_ld.so").path, "SLR_HOW" to how.word,
        "SLR_X_LD_LIBRARY_PATH" to lib.path, "SLR_X_LD_PRELOAD" to File(native, "libsoloistguard.so").path,
        "SLR_X_GLIBC_TUNABLES" to "glibc.pthread.rseq=0",
        "SLR_MAP" to "/etc/resolv.conf=${home.path}/r;/etc/ssl/certs/ca-certificates.crt=${certificates.path}",
        "SLR_PULSE_FIFO" to pipe.path, "SLR_PULSE_AHEAD" to ahead.path, "SLR_PULSE_TRACK_MS" to TRACK_MS.toString(),
    ) + if (program == Program.CHECK) mapOf("SLR_CHECK_DIR" to tmp.path, "SLR_CHECK_NAME" to CHECKED_NAME) else emptyMap()

    /** Asks [p], which was started here, to end; what it still writes meanwhile can be read (Java's own way shuts that at once). */
    fun ask(p: Process) {
        if (!p.isAlive) return
        val pid = PID.find(p.toString())?.groupValues?.get(1)?.toInt()
        if (pid == null || runCatching { phone.signal(pid, OsConstants.SIGTERM) }.isFailure) p.destroy()
    }

    /** Ends a Soloist that is still there from before (the app was killed, not switched off). True: there was one. */
    fun endLeftOver(): Boolean {
        val pid = runCatching { File(data, "soloist.pid").readText().trim().toInt() }.getOrNull() ?: return false
        // (the number may be another program's by now)
        fun there() = runCatching { File("/proc/$pid/cmdline").readText() }.getOrNull()?.contains(LAUNCHER) == true
        val was = there()
        for (signal in listOf(OsConstants.SIGTERM, OsConstants.SIGKILL)) if (there()) {
            runCatching { phone.signal(pid, signal) }
            repeat(30) { if (there()) Thread.sleep(100) }
        }
        for (n in listOf("soloist.pid", "ws.port", "ws.addr")) File(data, n).delete()
        return was
    }

    /** Soloist, its key and its session, and all that was made here. */
    fun eraseAll() { erase(root); erase(passing) }

    private fun put(f: File, text: String) {
        val new = File(f.path + ".new")
        new.writeText(text)
        Files.move(new.toPath(), f.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
    }

    /** How a program ended: with its own [code] (128 + the number, where a signal ended it), or it was [late] and was ended. */
    class Ended(val code: Int, val late: Boolean) { val well get() = code == 0 && !late }

    /** What of this is the phone's own; a computer's in tests. */
    interface Phone {
        /** The certificates the phone trusts by itself, without those that its user added. */
        fun roots(): List<Certificate>
        fun makePipe(at: File)
        fun signal(pid: Int, signal: Int)

        object Real : Phone {
            override fun roots(): List<Certificate> {
                val store = KeyStore.getInstance("AndroidCAStore").apply { load(null) }
                return store.aliases().asSequence().filter { it.startsWith("system:") }.mapNotNull(store::getCertificate).toList()
            }
            override fun makePipe(at: File) = Os.mkfifo(at.path, OsConstants.S_IRUSR or OsConstants.S_IWUSR)
            override fun signal(pid: Int, signal: Int) = Os.kill(pid, signal)
        }
    }

    companion object {
        private const val LAUNCHER = "libsoloistrun.so"
        /** Where Android unpacked the APK's programs (tests: a folder of theirs). */
        internal var libraries: (Context) -> File = { File(it.applicationInfo.nativeLibraryDir.orEmpty()) }
        /** The sound that waits in the phone's output, as long as nobody says better in [ahead]. */
        private const val TRACK_MS = 200
        /** A name for the check program to look up: the one Soloist is fetched from. Nothing is fetched by it. */
        private const val CHECKED_NAME = "soloist-builds.spotifycdn.com"
        private val PID = Regex("\\bpid=(\\d+)")
        private val LINES = Base64.getMimeEncoder(64, "\n".toByteArray())

        /** What the APK holds, under names Android unpacks, and what glibc's loader looks for (its own name: ARM's and the emulator's). */
        internal val NAMES = listOf(
            "libglibc_ld.so" to "ld-linux-aarch64.so.1", "libglibc_ld.so" to "ld-linux-x86-64.so.2",
            "libglibc_c.so" to "libc.so.6", "libglibc_m.so" to "libm.so.6", "libglibc_pthread.so" to "libpthread.so.0",
            "libglibc_dl.so" to "libdl.so.2", "libglibc_rt.so" to "librt.so.1", "libglibc_gcc_s.so" to "libgcc_s.so.1",
            "libglibc_atomic.so" to "libatomic.so.1", "libsoloistpulse.so" to "libpulse.so.0",
        )

        /** Lets [p] run to its end, for [seconds] at the most, and gives each line it writes to [line]. [input] is all it can read. */
        fun finish(p: Process, seconds: Long, input: ByteArray? = null, line: (String) -> Unit): Ended {
            val reader = thread(name = "linux-lines") { runCatching { p.inputStream.bufferedReader().forEachLine(line) } }
            runCatching { p.outputStream.use { if (input != null) it.write(input) } }
            val done = p.waitFor(seconds, TimeUnit.SECONDS)
            if (!done) p.destroyForcibly().waitFor()
            reader.join(2000)
            return Ended(p.exitValue(), !done)
        }

        private fun isPipe(f: File) = runCatching { Files.readAttributes(f.toPath(), BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS).isOther }.getOrDefault(false)

        /** [f] and all in it. A link goes, what it leads to stays. */
        private fun erase(f: File) {
            if (!Files.exists(f.toPath(), LinkOption.NOFOLLOW_LINKS)) return
            Files.walk(f.toPath()).use { all -> all.sorted(Comparator.reverseOrder()).forEach { runCatching { Files.delete(it) } } }
        }
    }
}
