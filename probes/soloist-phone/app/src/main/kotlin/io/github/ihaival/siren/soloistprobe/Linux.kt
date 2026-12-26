package io.github.ihaival.siren.soloistprobe

import android.content.Context
import android.net.ConnectivityManager
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.net.Inet4Address
import java.net.Inet6Address
import java.security.KeyStore
import java.util.Base64
import java.util.concurrent.TimeUnit

/** Where things are, and how a Linux program is started in this app (docs/SOLOIST_PHONE_PLAN.md 10.3). */
class Linux(private val app: Context) {
    private val native = File(app.applicationInfo.nativeLibraryDir)
    /** The folder programs are started in: glibc reads the name servers from "r" there (glibc/prepare.py). */
    private val home = File(app.filesDir, "linux")
    private val lib = File(home, "lib")
    private val tmp = File(app.cacheDir, "tmp")
    /** The sound comes through here, from memory to memory: a FIFO holds nothing on the disk. */
    val pipe = File(home, "pipe")
    val check = File(native, "libsoloistcheck.so")
    val soloist = File(app.filesDir, "soloist/soloist")
    val data = File(app.filesDir, "soloist/data")
    val cache = File(app.cacheDir, "soloist")

    /** Glibc's files under the names its loader looks for. Made anew each time: an update of the app moves the originals. */
    fun prepare() {
        lib.deleteRecursively()
        for (d in listOf(lib, tmp, data, cache)) d.mkdirs()
        Os.chmod(data.path, 448) // 0700
        for ((from, to) in NAMES) File(native, from).takeIf { it.exists() }?.let { Os.symlink(it.path, File(lib, to).path) }
        nameServers()
        if (!certificates.exists()) certificates.writeText(systemCertificates())
        if (pipe.exists() && !OsConstants.S_ISFIFO(Os.lstat(pipe.path).st_mode)) pipe.delete()
        if (!pipe.exists()) Os.mkfifo(pipe.path, 384) // 0600
    }

    /** The phone's name servers in the form Linux keeps them. Called again when the network changes. */
    fun nameServers(): Int {
        val net = app.getSystemService(ConnectivityManager::class.java)
        val servers = net.getLinkProperties(net.activeNetwork)?.dnsServers.orEmpty()
            .filterNot { it is Inet6Address && it.isLinkLocalAddress } // (needs an interface name glibc would have to know)
            .sortedBy { it !is Inet4Address }.take(3)
        val f = File(home, "r.new")
        f.writeText(servers.joinToString("") { "nameserver ${it.hostAddress}\n" } + "options timeout:3 attempts:3\n")
        f.renameTo(File(home, "r"))
        return servers.size
    }

    private val certificates get() = File(home, "ca.pem")
    /** The phone's own trusted certificates (not those the user added), in the one file Linux programs read. */
    private fun systemCertificates(): String {
        val store = KeyStore.getInstance("AndroidCAStore").apply { load(null) }
        val to = Base64.getMimeEncoder(64, "\n".toByteArray())
        return store.aliases().asSequence().filter { it.startsWith("system:") }.mapNotNull(store::getCertificate)
            .joinToString("") { "-----BEGIN CERTIFICATE-----\n${to.encodeToString(it.encoded)}\n-----END CERTIFICATE-----\n" }
    }

    enum class How(val word: String) { FILE("file"), MEMORY("memfd"), EITHER("auto") }

    /** [program] through the launcher. Nothing of the app's own environment goes along. */
    fun start(program: File, args: List<String>, how: How = How.EITHER, more: Map<String, String> = emptyMap()): Process =
        ProcessBuilder(listOf(File(native, "libsoloistrun.so").path) + args).directory(home).redirectErrorStream(true).apply {
            environment().clear()
            environment() += mapOf(
                "PATH" to "/system/bin", "HOME" to home.path, "TMPDIR" to tmp.path, "TZ" to "UTC0", "LANG" to "C.UTF-8",
                "SSL_CERT_FILE" to certificates.path,
                "SLR_PROG" to program.path, "SLR_LDSO" to File(native, "libglibc_ld.so").path, "SLR_HOW" to how.word,
                "SLR_X_LD_LIBRARY_PATH" to lib.path, "SLR_X_LD_PRELOAD" to File(native, "libsoloistguard.so").path,
                "SLR_X_GLIBC_TUNABLES" to "glibc.pthread.rseq=0",
                "SLR_MAP" to "/etc/resolv.conf=${home.path}/r;/etc/ssl/certs/ca-certificates.crt=${certificates.path}",
                "SLR_PULSE_FIFO" to pipe.path, "SLR_PULSE_TRACK_MS" to Sound.BUFFER_MS.toString(),
            ) + more
        }.start()

    /** A Soloist that is still there from before (the app was killed, not switched off). */
    fun endLeftOver(): Boolean {
        val f = File(data, "soloist.pid")
        val pid = runCatching { f.readText().trim().toInt() }.getOrNull() ?: return false
        val ours = runCatching { File("/proc/$pid/cmdline").readText() }.getOrNull()?.contains("libsoloistrun.so") == true
        if (ours) for (signal in listOf(OsConstants.SIGTERM, OsConstants.SIGKILL)) {
            quietly { Os.kill(pid, signal) }
            repeat(30) { if (File("/proc/$pid").exists()) Thread.sleep(100) }
        }
        for (n in listOf("soloist.pid", "ws.port", "ws.addr")) File(data, n).delete()
        return ours
    }

    fun eraseAll() {
        File(app.filesDir, "soloist").deleteRecursively()
        cache.deleteRecursively()
        tmp.deleteRecursively()
    }

    companion object {
        val NAMES = mapOf(
            "libglibc_ld.so" to if (android.os.Process.is64Bit() && android.os.Build.SUPPORTED_ABIS[0] == "x86_64") "ld-linux-x86-64.so.2" else "ld-linux-aarch64.so.1",
            "libglibc_c.so" to "libc.so.6", "libglibc_m.so" to "libm.so.6", "libglibc_pthread.so" to "libpthread.so.0",
            "libglibc_dl.so" to "libdl.so.2", "libglibc_rt.so" to "librt.so.1", "libglibc_gcc_s.so" to "libgcc_s.so.1",
            "libglibc_atomic.so" to "libatomic.so.1", "libsoloistpulse.so" to "libpulse.so.0",
        )
    }
}

/** How a program ended: its own code, or the signal that ended it (Java gives 128 + signal). */
class Ended(val code: Int, val timedOut: Boolean = false) {
    val ok get() = code == 0 && !timedOut
    override fun toString() = when {
        timedOut -> "시간 초과로 끝냄"
        code > 128 -> "신호 ${code - 128}로 죽음${SIGNALS[code - 128]?.let { " ($it)" } ?: ""}"
        else -> "종료 코드 $code"
    }
    companion object { val SIGNALS = mapOf(6 to "ABRT", 7 to "BUS", 9 to "KILL", 11 to "SEGV", 13 to "PIPE", 15 to "TERM", 31 to "SYS") }
}

/** For what may fail without anyone minding: closing, telling, asking to end. */
inline fun quietly(f: () -> Unit) { try { f() } catch (_: Exception) {} }

/** Lets [this] run to its end, giving each line it writes to [line]. [input] goes to its standard input, which is then closed. */
fun Process.finish(seconds: Long, input: ByteArray? = null, line: (String) -> Unit): Ended {
    val reader = Thread { quietly { inputStream.bufferedReader().forEachLine(line) } }.apply { start() }
    quietly { outputStream.use { if (input != null) it.write(input) } }
    val done = waitFor(seconds, TimeUnit.SECONDS)
    if (!done) destroyForcibly().waitFor()
    reader.join(2000)
    return Ended(exitValue(), !done)
}
