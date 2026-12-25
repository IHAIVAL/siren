package com.oneuibook.siren.next.desktop

import android.widget.Toast
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.core.ffi.Address
import com.oneuibook.siren.next.core.ffi.Pairing
import com.oneuibook.siren.next.core.ffi.Service
import com.oneuibook.siren.next.core.ffi.SirenLink
import com.oneuibook.siren.next.desktop.link.PcLink
import com.oneuibook.siren.next.link.LinkNames
import com.oneuibook.siren.next.playlist.AppLike
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.state.OutputDevice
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The names on a made-up network of this machine, and the ways between the devices on it, which can be cut. */
private class Wifi {
    private class Named(val port: Int, val of: Names)
    private val named = HashMap<Pair<Service, String>, Named>()
    private val all = CopyOnWriteArrayList<Names>()
    private val open = CopyOnWriteArrayList<AutoCloseable>()
    /** How many ways were made. */
    @Volatile var made = 0
    /** Nobody gets through, though the names are still there. */
    @Volatile var shut = false

    fun announced(what: Service) = synchronized(named) { named.keys.filter { it.first == what }.map { it.second } }

    /** A stretch of the network between who dials and [port]. */
    private fun way(port: Int): Int {
        val s = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).also { open += it }
        thread(isDaemon = true) {
            runCatching {
                val a = s.accept().also { open += it }
                s.close()
                if (shut) { a.close(); return@thread }
                val b = Socket(InetAddress.getLoopbackAddress(), port).also { open += it }
                made++
                for ((x, y) in listOf(a to b, b to a)) thread(isDaemon = true) { runCatching { x.getInputStream().copyTo(y.getOutputStream()) }; runCatching { x.close() }; runCatching { y.close() } }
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
            all.forEach { if (what in it.looking) it.f { found(what, name) } }
        }
        override fun look(what: Service) {
            looking += what
            synchronized(named) { named.keys.filter { it.first == what } }.forEach { (_, n) -> f { found(what, n) } }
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
 * Siren 링크 between whole PC apps over real sockets of this machine: [laptop] as a PC is, without a port of its own;
 * [desk] lets others find it, as every phone and tablet does.
 */
class LinkTest {
    private val dir: File = Files.createTempDirectory("siren").toFile()
    private val wifi = Wifi()
    private lateinit var laptop: PcApp
    private lateinit var desk: PcApp
    private val outputs = CopyOnWriteArrayList<FakeOutput>()
    private val told = CopyOnWriteArrayList<String>()

    @Before fun open() {
        Libraries.find()
        for (n in 1..4) File(dir, "music/가수/앨범/0$n - 노래 $n.wav").apply { parentFile.mkdirs() }.writeBytes(silence(n))
        laptop = pc("laptop") {}
        desk = pc("desk") { it.prefs.edit().putBoolean(PcLink.LISTEN, true).apply() }
        SecureVault.seal = object : SecureVault.Seal { override fun seal(plain: String) = plain; override fun open(sealed: String) = sealed }
        Toast.shown = { told += it }
        ui { for (a in listOf(laptop, desk)) { a.share.install(); a.link.install() } }
    }

    @After fun close() { laptop.close(); desk.close(); wifi.cut(); dir.deleteRecursively() }

    private fun pc(name: String, first: (PcApp) -> Unit): PcApp {
        lateinit var app: PcApp
        ui {
            app = PcApp(File(dir, name), Http { _, _, _, _ -> error("no network") }, net = { main, core -> wifi.Names { f -> main.post { core().f() } } },
                out = SongOut { rate, ahead, place -> FakeOutput(name, rate, ahead).also { outputs += it } })
            first(app)
            app.link.setName(name)
            app.folders.load()
            app.folders.useFolders(listOf(File(dir, "music").path))
        }
        until("the songs of $name") { app.library.songs.size == 4 && app.folders.scan.value.unread == null }
        return app
    }

    /** A song that lasts longer than any test: two minutes and [n] seconds of nothing. */
    private fun silence(n: Int): ByteArray {
        val rate = 22_050
        val size = rate * (120 + n) * 2
        return ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN).put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray())
            .putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(size).array()
    }

    private fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)
    private fun until(what: String, s: Int = 20, there: () -> Boolean) {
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
    private fun heard(app: PcApp): Boolean {
        val out = outputs.filter { it.name == app.dir.name }
        val before = out.sumOf { it.heard() }
        Thread.sleep(300)
        return out.sumOf { it.heard() } > before
    }

    /** [desk] shows a code and [laptop] types it. */
    private fun pair() {
        ui { desk.link.startPairing() }
        val code = (desk.link.core.now().pairing as Pairing.Showing).code
        ui { assertTrue(laptop.link.join(code)) }
        until("in one group") { laptop.link.pairing.value is Pairing.Done && desk.link.pairing.value is Pairing.Done }
        until("in reach of each other") { peer(laptop) != null && peer(desk) != null }
    }

    private fun peer(of: PcApp) = of.link.peers.value.firstOrNull()
    private fun PcApp.playFiles(at: Int = 0) = ui { play.playLocal(library.songs.sortedBy { it.title }, at) }
    private val PcApp.now get() = store.value.track?.title
    private val PcApp.sounds get() = local.owns && store.value.playback.playing

    @Test fun `a code shown on one is typed on the other, and only that one opens a port`() {
        ui { desk.link.startPairing() }
        val code = (desk.link.core.now().pairing as Pairing.Showing).code
        assertEquals(1, wifi.announced(Service.PAIRING).size)
        ui { assertFalse("not six digits", laptop.link.join("12")); laptop.link.join(if (code == "123456") "654321" else "123456") }
        until("a wrong code is refused on both") { laptop.link.pairing.value == Pairing.Failed && desk.link.pairing.value == Pairing.Failed }
        assertFalse(laptop.link.paired())
        pair()
        assertEquals("desk" to "PC", peer(laptop)!!.let { it.name to it.form })
        assertEquals("laptop" to "PC", peer(desk)!!.let { it.name to it.form })
        assertEquals("the laptop is not to be dialled", listOf(desk.link.myId), wifi.announced(Service.SIREN).map { it.substringAfterLast('-') })
        assertTrue("its id is the lowest", laptop.link.myId.startsWith("0000"))
    }

    @Test fun `what plays is handed over, driven from here and taken back`() {
        pair()
        laptop.playFiles()
        until("it plays here") { laptop.sounds }
        ui { laptop.link.hand(peer(laptop)!!) }
        until("it goes on there") { desk.sounds && laptop.link.remote.on }
        assertEquals("노래 1", desk.now)
        until("and is shown here") { laptop.now == "노래 1" && laptop.store.value.output.kind == OutputDevice.Kind.SIREN }
        until("nothing sounds here any more") { !laptop.store.value.playback.playing || !heard(laptop) }
        assertFalse(heard(laptop))
        assertTrue(heard(desk))
        assertEquals("desk", laptop.store.value.output.name)
        assertEquals("its own song, not a server's", desk.library.songs.first { it.title == "노래 1" }.trackId, desk.store.value.track!!.id)
        assertTrue("another Siren takes no volume from here", laptop.loud.level() < 0f)
        ui { laptop.loud.set(0.2f, true); assertEquals(0, laptop.queueLeft()) }

        ui { laptop.toggle() }
        until("paused there") { !desk.store.value.playback.playing && !laptop.store.value.playback.playing }
        ui { laptop.toggle() }
        until("on again") { desk.sounds && laptop.store.value.playback.playing }
        ui { laptop.play.next() }
        until("the next one") { desk.now == "노래 2" && laptop.now == "노래 2" }
        ui { laptop.play.playLocal(laptop.library.songs.sortedBy { it.title }, 3) }
        until("a song picked here plays there") { desk.now == "노래 4" && laptop.now == "노래 4" }
        assertFalse(heard(laptop))

        ui { laptop.toThisPc() }
        until("back here") { laptop.sounds && !laptop.link.remote.on }
        until("and stops there") { !desk.store.value.playback.playing }
        assertEquals("노래 4", laptop.now)
        assertFalse(laptop.store.value.output.remote)
    }

    @Test fun `with nothing here the other's song is only driven, and nothing moves`() {
        pair()
        desk.playFiles(1)
        until("its song is told here") { peer(laptop)?.title == "노래 2" }
        ui { laptop.link.attach(peer(laptop)!!) }
        until("the remote of it") { laptop.link.remote.on && laptop.now == "노래 2" }
        assertTrue(desk.sounds)
        ui { laptop.toggle() }
        until("paused there") { !desk.store.value.playback.playing }
    }

    /** As on the phone (user 12-23 "탭이 안꺼짐?"): a remote whose device went away says so and stays off it until it is picked again. */
    @Test fun `a cut connection is made again, the remote waits to be picked again, and play goes on here when the other stays away`() {
        pair()
        desk.playFiles()
        until("its song is told here") { peer(laptop)?.title == "노래 1" }
        ui { laptop.link.attach(peer(laptop)!!) }
        until("the remote of it") { laptop.link.remote.on && laptop.now == "노래 1" }
        val ways = wifi.made
        wifi.cut()
        until("said as away") { laptop.link.remote.lost && laptop.link.remote.left.value && told.contains(laptop.getString(R.string.link_lost, "desk")) }
        assertFalse("shown as standing still", laptop.store.value.playback.playing)
        until("another way was made", 40) { wifi.made > ways && peer(laptop) != null && peer(desk) != null }
        assertTrue("it never stopped there", desk.sounds && heard(desk))
        ui { laptop.link.attach(peer(laptop)!!) }
        until("its remote again") { laptop.link.remote.on && !laptop.link.remote.lost && laptop.store.value.playback.playing }
        ui { laptop.toggle() }
        until("and driven") { !desk.store.value.playback.playing }

        told.clear()
        wifi.shut = true
        wifi.cut()
        until("away again", 60) { laptop.link.remote.lost && told.contains(laptop.getString(R.string.link_lost, "desk")) }
        ui { laptop.toggle() }
        until("▶ goes on here", 30) { laptop.sounds }
        assertEquals("노래 1", laptop.now)
        assertFalse(laptop.store.value.output.remote)
    }

    @Test fun `two PCs that nobody can dial do not find each other until one lets them`() {
        pair()
        ui { desk.prefs.edit().putBoolean(PcLink.LISTEN, false).apply(); desk.link.again() }
        until("out of reach") { peer(laptop) == null && peer(desk) == null }
        assertEquals(emptyList<String>(), wifi.announced(Service.SIREN))
        ui { laptop.prefs.edit().putBoolean(PcLink.LISTEN, true).apply(); laptop.link.again() }
        until("in reach again, whichever it is") { peer(laptop) != null && peer(desk) != null }
        ui { laptop.link.setOn(false) }
        until("off is off at once") { peer(desk) == null }
        assertTrue(wifi.announced(Service.SIREN).isEmpty())
    }

    @Test fun `a like and a playlist go to the other, a file of one's own by its name`() {
        pair()
        val song = laptop.library.songs.first { it.title == "노래 3" }
        ui { laptop.playlists.create("같이 듣기", null)!!.let { p -> laptop.playlists.addEntries(p.id, listOf(AppLike.entryOf(laptop, song.track())!!)) } }
        fun there() = desk.playlists.list().firstOrNull { it.name == "같이 듣기" }
        until("the playlist came", 40) { there()?.tracks?.size == 1 }
        val e: UnifiedPlaylists.Entry = there()!!.tracks.single()
        assertEquals("노래 3", e.title)
        assertNotNull("and is found among the files here", desk.folders.song("local:" + e.id) ?: desk.library.songs.firstOrNull { it.uri == e.uri })
        assertNull(desk.link.problem.ifEmpty { null })
    }
}
