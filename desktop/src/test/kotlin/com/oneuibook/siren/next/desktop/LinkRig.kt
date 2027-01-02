package com.oneuibook.siren.next.desktop

import android.widget.Toast
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.core.ffi.Address
import com.oneuibook.siren.next.core.ffi.Pairing
import com.oneuibook.siren.next.core.ffi.Service
import com.oneuibook.siren.next.core.ffi.SirenLink
import com.oneuibook.siren.next.desktop.link.LinkNet
import com.oneuibook.siren.next.desktop.link.PcLink
import com.oneuibook.siren.next.link.LinkNames
import com.oneuibook.siren.next.spotify.Http
import java.awt.EventQueue
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before

/** The names on a made-up network of this machine, and the ways between the devices on it, which can be cut. */
internal class Wifi {
    private class Named(val port: Int, val of: Names)
    private val named = HashMap<Pair<Service, String>, Named>()
    private val all = CopyOnWriteArrayList<Names>()
    private val open = CopyOnWriteArrayList<AutoCloseable>()
    /** How many ways were made. */
    @Volatile var made = 0
    /** Nobody gets through, though the names are still there. */
    @Volatile var shut = false
    /** The names are kept from everybody, as some Wi-Fi does. */
    @Volatile var hides = false

    /** The network as one app has it. */
    val net = LinkNet { main, core -> Names { f -> main.post { core().f() } } }

    fun announced(what: Service) = synchronized(named) { named.keys.filter { it.first == what }.map { it.second } }

    /** A stretch of the network between who dials and [port]. */
    private fun way(port: Int): Int {
        // (as many times as it is dialled: the songs' bytes go on ways beside the talk's)
        val s = ServerSocket(0, 8, InetAddress.getLoopbackAddress()).also { open += it }
        thread(isDaemon = true) {
            runCatching {
                while (true) {
                    val a = s.accept().also { open += it }
                    if (shut) { a.close(); continue }
                    val b = Socket(InetAddress.getLoopbackAddress(), port).also { open += it }
                    made++
                    for ((x, y) in listOf(a to b, b to a)) thread(isDaemon = true) { runCatching { x.getInputStream().copyTo(y.getOutputStream()) }; runCatching { x.close() }; runCatching { y.close() } }
                }
            }
        }
        return s.localPort
    }

    fun cut() { open.forEach { runCatching { it.close() } }; open.clear() }

    inner class Names(private val f: (SirenLink.() -> Unit) -> Unit) : LinkNames {
        val looking = HashSet<Service>()
        init { all += this }
        override fun announce(what: Service, name: String, port: Int) {
            synchronized(named) { named[what to name] = Named(port, this) }
            if (!hides) all.forEach { if (what in it.looking) it.f { found(what, name) } }
        }
        override fun look(what: Service) {
            looking += what
            if (!hides) synchronized(named) { named.keys.filter { it.first == what } }.forEach { (_, n) -> f { found(what, n) } }
        }
        override fun quiet(what: Service) {
            looking -= what
            val gone = synchronized(named) { named.filter { it.key.first == what && it.value.of === this }.keys.also { named -= it } }
            gone.forEach { (_, n) -> all.forEach { if (what in it.looking) it.f { lost(what, n) } } }
        }
        override fun resolve(what: Service, name: String): Address? =
            synchronized(named) { named[what to name] }?.let { Address(InetAddress.getLoopbackAddress().address, 0u, way(it.port).toUShort()) }
    }
}

/**
 * Two whole PC apps with Siren 링크 between them over real sockets of this machine: [laptop] as a PC is, without a port of its
 * own; [desk] lets others find it, as every phone and tablet does.
 */
abstract class TwoSirens {
    protected val dir: File = Files.createTempDirectory("siren").toFile()
    internal val wifi = Wifi()
    protected lateinit var laptop: PcApp
    protected lateinit var desk: PcApp
    internal val outputs = CopyOnWriteArrayList<FakeOutput>()
    protected val told = CopyOnWriteArrayList<String>()

    @Before fun open() {
        Libraries.find()
        write()
        laptop = pc("laptop") {}
        desk = pc("desk") { it.prefs.edit().putBoolean(PcLink.LISTEN, true).apply() }
        SecureVault.seal = object : SecureVault.Seal { override fun seal(plain: String) = plain; override fun open(sealed: String) = sealed }
        Toast.shown = { told += it }
        ui { for (a in listOf(laptop, desk)) { a.share.install(); a.link.install() } }
    }

    /** The user's files: the same four on both. */
    protected open fun write() { for (n in 1..4) File(dir, "music/가수/앨범/0$n - 노래 $n.wav").apply { parentFile.mkdirs() }.writeBytes(silence(n)) }
    /** The folder of [name]'s library, and how many songs are in it. */
    protected open fun music(name: String) = File(dir, "music") to 4

    /** What [name] gets from the internet. */
    protected open fun http(name: String) = Http { _, _, _, _ -> error("no network") }

    @After fun close() { laptop.close(); desk.close(); wifi.cut(); dir.deleteRecursively() }

    private fun pc(name: String, first: (PcApp) -> Unit): PcApp {
        lateinit var app: PcApp
        ui {
            app = PcApp(File(dir, name), http(name), names = wifi.net,
                out = SongOut { rate, ahead, place -> FakeOutput(name, rate, ahead).also { outputs += it } })
            first(app)
            app.link.setName(name)
            app.folders.load()
            app.kept.place = { File(dir, "$name/Music/Siren") }
            app.folders.useFolders(listOf(music(name).first.path))
        }
        until("the songs of $name") { app.library.songs.size == music(name).second && app.folders.scan.value.unread == null }
        return app
    }

    protected fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)
    protected fun until(what: String, s: Int = 20, there: () -> Boolean) {
        val end = System.nanoTime() + s * 1_000_000_000L
        while (true) {
            var ok = false
            ui { ok = there() }
            if (ok) return
            assertTrue(what, System.nanoTime() < end)
            Thread.sleep(20)
        }
    }

    /** Something is heard of [app] (by its folder's name) in the next moment. */
    protected fun heard(app: PcApp): Boolean {
        val out = outputs.filter { it.name == app.dir.name }
        val before = out.sumOf { it.heard() }
        Thread.sleep(300)
        return out.sumOf { it.heard() } > before
    }

    /** [desk] shows a code and [laptop] types it. */
    protected fun pair() {
        ui { desk.link.startPairing() }
        val code = (desk.link.core.now().pairing as Pairing.Showing).code
        ui { assertTrue(laptop.link.join(code)) }
        until("in one group") { laptop.link.pairing.value is Pairing.Done && desk.link.pairing.value is Pairing.Done }
        until("in reach of each other") { peer(laptop) != null && peer(desk) != null }
    }

    protected fun peer(of: PcApp) = of.link.peers.value.firstOrNull()
    protected fun PcApp.playFiles(at: Int = 0) = ui { play.playLocal(library.songs.sortedBy { it.title }, at) }
    protected val PcApp.now get() = store.value.track?.title
    protected val PcApp.sounds get() = local.owns && store.value.playback.playing
}

/** A song that lasts longer than any test: two minutes and [n] seconds of nothing. */
internal fun silence(n: Int): ByteArray {
    val rate = 22_050
    val size = rate * (120 + n) * 2
    return ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN).put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray())
        .putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(size).array()
}
