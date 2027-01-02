package com.oneuibook.siren.next.link

import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.core.ffi.About
import com.oneuibook.siren.next.core.ffi.Address
import com.oneuibook.siren.next.core.ffi.Far
import com.oneuibook.siren.next.core.ffi.LinkNote
import com.oneuibook.siren.next.core.ffi.KeptFile
import com.oneuibook.siren.next.core.ffi.LentFile
import com.oneuibook.siren.next.core.ffi.LinkShell
import com.oneuibook.siren.next.core.ffi.Pairing
import com.oneuibook.siren.next.core.ffi.Peer
import com.oneuibook.siren.next.core.ffi.PhoneSong
import com.oneuibook.siren.next.core.ffi.Service
import com.oneuibook.siren.next.core.ffi.SirenLink
import com.oneuibook.siren.next.link.old.LinkCode
import com.oneuibook.siren.next.link.old.LinkCrypto
import com.oneuibook.siren.next.link.old.LinkHub
import com.oneuibook.siren.next.link.old.LinkPair
import com.oneuibook.siren.next.link.old.LinkSession
import com.oneuibook.siren.next.link.old.LinkSong
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.concurrent.thread
import com.oneuibook.siren.next.link.old.Peer as OldPeer

/**
 * One of the user's devices has the link in the core, another is still on a version that had it in Kotlin (link/old): over
 * real sockets of this machine they pair, whichever of them shows the code, and are in reach of each other.
 */
@RunWith(RobolectricTestRunner::class)
class OldAndNewTest {
    private val app = RuntimeEnvironment.getApplication() as SirenApp
    private val work = ConcurrentLinkedQueue<() -> Unit>()
    /** What the link wants to look at later, and when: only [pass] comes to it. */
    private val timers = ConcurrentLinkedQueue<Pair<Long, ULong>>()
    private var ahead = 0L
    private val said = ArrayList<LinkNote>()
    private val open = ArrayList<AutoCloseable>()

    @After fun close() { link.stop(); open.forEach { runCatching { it.close() } } }

    private var secret: ByteArray? = null
    private val announced = HashMap<Service, Pair<String, Int>>()
    /** Where what this device looks for is. */
    private var there = 0
    private val link: SirenLink = SirenLink("newnewnew1", object : LinkShell {
        override fun wall() = System.currentTimeMillis()
        override fun clock() = System.nanoTime() / 1_000_000 + ahead
        override fun later(ms: Long, token: ULong) { timers += clock() + ms to token }
        override fun wake() { work += { link.work() } }
        override fun allowed() = secret != null
        override fun onScreen() = true
        override fun stays() = false
        override fun listens() = true
        override fun about() = About("Z Fold6", "FOLDABLE", "3.11.0", "", "")
        override fun spotifyQuality() = null
        override fun spotifyVolume() = -1
        override fun volume() = -1
        override fun setVolume(pct: Int) {}
        override fun secret() = secret
        override fun keepSecret(secret: ByteArray) { this@OldAndNewTest.secret = secret }
        override fun remembered() = ""
        override fun remember(remote: String) {}
        override fun places() = ""
        override fun keepPlaces(places: String) {}
        override fun announce(what: Service, name: String, port: UShort) { announced[what] = name to port.toInt() }
        override fun look(what: Service) {}
        override fun quiet(what: Service) { announced -= what }
        override fun resolve(what: Service, name: String) = Address(InetAddress.getLoopbackAddress().address, 0u, there.toUShort())
        override fun say(n: LinkNote) { said += n }
        override fun log(line: String) {}
        override fun changed() {}
        override fun file(id: String): PhoneSong? = null
        override fun files() = emptyList<PhoneSong>()
        override fun onYtm(title: String, artist: String, durationMs: Long): PhoneSong? = null
        // (an old Siren has no way for a song's bytes, so nothing of these is asked)
        override fun lend(id: String): LentFile? = null
        override fun lendWords(id: String): String? = null
        override fun lendArt(id: String): ByteArray? = null
        override fun borrowed(song: PhoneSong) = song
        override fun parts(): String? = null
        override fun free() = 0L
        override fun keep(song: KeptFile) = false
        override fun signInsCame(from: Peer, id: String, piece: ByteArray) {}
    }, app.local.brain, app.spotify.player, app.store.core)

    private fun until(what: String, f: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000
        while (!f()) {
            work.poll()?.invoke() ?: Thread.sleep(5)
            assertTrue(what, System.nanoTime() < end)
        }
    }

    /** So long passes for the link, and nothing comes from the other device meanwhile. */
    private fun pass(ms: Long) {
        val end = System.nanoTime() / 1_000_000 + ahead + ms
        while (true) {
            val (at, token) = timers.filter { it.first <= end }.minByOrNull { it.first } ?: break
            timers.removeIf { it.second == token }
            ahead = maxOf(ahead, at - System.nanoTime() / 1_000_000)
            link.due(token)
            while (true) work.poll()?.invoke() ?: break
        }
    }

    private fun Socket.ends() = also { open += it; it.soTimeout = 10_000 }.let { DataInputStream(it.getInputStream().buffered()) to DataOutputStream(it.getOutputStream().buffered()) }
    private fun server() = ServerSocket(0, 5, InetAddress.getLoopbackAddress()).also { open += it }

    @Test fun anOldDeviceTakesTheCodeShownHere() {
        link.startPairing()
        val shown = link.now().pairing as Pairing.Showing
        val (name, port) = announced.getValue(Service.PAIRING)
        assertEquals("sirenpair-newnewnew1", name)
        var got: ByteArray? = null
        thread { Socket(InetAddress.getLoopbackAddress(), port).ends().let { (i, o) -> got = LinkPair.join(i, o, shown.code) } }
        until("it has the group") { got != null && link.now().pairing is Pairing.Done }
        assertEquals(Pairing.Done(true), link.now().pairing)
        assertEquals(32, got!!.size)
        assertArrayEquals(secret, got)
    }

    @Test fun theCodeOfAnOldDeviceIsTakenHere() {
        val theirs = LinkCode.newSecret()
        val s = server()
        there = s.localPort
        thread { s.accept().ends().let { (i, o) -> LinkPair.host(i, o, "482913", theirs) } }
        assertTrue(link.join("482 913"))
        link.found(Service.PAIRING, "sirenpair-oldoldold1")
        until("in its group") { link.now().pairing is Pairing.Done }
        assertArrayEquals(theirs, secret)
    }

    @Test fun aWrongCodeGivesAnOldDeviceNothing() {
        link.startPairing()
        val code = (link.now().pairing as Pairing.Showing).code
        var failed = false
        thread { Socket(InetAddress.getLoopbackAddress(), announced.getValue(Service.PAIRING).second).ends().let { (i, o) -> failed = runCatching { LinkPair.join(i, o, if (code == "123456") "123457" else "123456") }.isFailure } }
        until("refused on both") { failed && link.now().pairing == Pairing.Failed }
    }

    /** The one with the lower id dials: an old device this one, and this one an old device. A 2.9.0 group's code too. */
    @Test fun theyAreInReachOfEachOther() {
        secret = "23456789ABCDEFGHJKLM".toByteArray()
        link.start()
        val (name, port) = announced.getValue(Service.SIREN)
        assertEquals("siren-" + LinkCode.group("23456789ABCDEFGHJKLM") + "-newnewnew1", name)
        val low = Old("aaaaaaaa1", "S20")
        low.talk(Socket(InetAddress.getLoopbackAddress(), port))
        val high = Old("zzzzzzzz1", "탭 S10+")
        val s = server()
        there = s.localPort
        thread { val c = s.accept(); work += { high.talk(c) } }
        link.found(Service.SIREN, "siren-" + LinkCode.group("23456789ABCDEFGHJKLM") + "-zzzzzzzz1")
        until("both here") { link.now().peers.size == 2 }
        assertEquals(setOf("S20", "탭 S10+"), link.now().peers.map { it.name }.toSet())
        until("this one there") { low.hub.peer("newnewnew1") != null && high.hub.peer("newnewnew1") != null }
        assertEquals(OldPeer("newnewnew1", "Z Fold6", "FOLDABLE", app = "3.11.0"), high.hub.peer("newnewnew1"))
        low.socket.close()
        until("one gone") { link.now().peers.size == 1 }
        assertNull(link.now().peers.firstOrNull { it.id == "aaaaaaaa1" })
    }

    /**
     * The song of an old device, out of reach for a while, was gone on with here. Back and still playing it, it is told "yield", a
     * button it does not know: it hears it, does nothing of it, and the two go on talking.
     */
    @Test fun anOldDeviceHearsAButtonItDoesNotKnowAndStaysInReach() {
        secret = "23456789ABCDEFGHJKLM".toByteArray()
        link.start()
        val port = announced.getValue(Service.SIREN).second
        fun there() = Old("aaaaaaaa1", "S20", title = "Idol").also { it.talk(Socket(InetAddress.getLoopbackAddress(), port)) }
        val away = there()
        until("in reach") { link.now().peers.size == 1 }
        link.attach(link.now().peers.single())
        until("watched") { away.heard.contains("watch true") }
        away.hub.state("newnewnew1", LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("ytm", "abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)),
            positionMs = 30_000, playing = true, atMs = System.currentTimeMillis()))
        until("shown") { app.store.value.track?.title == "Idol" }
        away.socket.close()
        until("lost") { link.now().lost }
        link.far(Far.Toggle)
        until("it goes on here") { app.local.owns }
        app.store.update { it.copy(playback = it.playback.copy(playing = true)) }

        val back = there()
        until("told") { back.heard.isNotEmpty() }
        assertEquals(listOf("cmd yield"), back.heard)
        link.attach(link.now().peers.single())
        until("still talking") { back.heard.last() == "watch true" }
        assertEquals(listOf("cmd yield", "watch true"), back.heard)
        link.endRemote(false)
    }

    /** It can't say that the song handed over did not start there: this device stays its remote, as ever. */
    @Test fun anOlderReceiverIsTrustedAsBefore() {
        secret = "23456789ABCDEFGHJKLM".toByteArray()
        link.start()
        val old = Old("aaaaaaaa1", "S20").also { it.talk(Socket(InetAddress.getLoopbackAddress(), announced.getValue(Service.SIREN).second)) }
        until("in reach") { link.now().peers.size == 1 }
        val e = UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_YTM, "abcdefghijk", "ytm:abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)
        assertTrue(app.mixed.restore("1\np1\n0\n0\n0\nytm:abcdefghijk", UnifiedPlaylists.Playlist("p1", "괴꽃", tracks = listOf(e))))
        link.hand(link.now().peers.single())
        until("it has the song") { link.isRemote() }
        assertEquals(listOf("take Idol"), old.heard)
        pass(40_000)
        assertTrue("it has no song to show, and it does not say why", old.hub.me.title.isEmpty() && link.isRemote())
        assertTrue("nothing plays here, and nothing is said", !app.mixed.isActive && said.isEmpty())
        link.endRemote(false)
    }

    private inner class Old(id: String, name: String, title: String = "") : LinkHub.Listener {
        val heard = ArrayList<String>()
        override fun onWatch(from: OldPeer, on: Boolean) { heard += "watch $on" }
        override fun onHandOver(from: OldPeer, s: LinkSession, back: Boolean, hid: String, watch: Boolean) { heard += "take ${s.current.title}"; hub.got(from.id, hid) }
        override fun onCmd(from: OldPeer, cmd: String, arg: Long) { heard += "cmd $cmd" }
        val hub = LinkHub(id, LinkCrypto(LinkCode.key("23456789ABCDEFGHJKLM"), LinkCode.group("23456789ABCDEFGHJKLM")), System::currentTimeMillis)
            .also { it.me = OldPeer(id, name, "PHONE", title = title, playing = title.isNotEmpty()); it.listener = this }
        lateinit var socket: Socket

        fun talk(s: Socket) {
            socket = s
            val (i, o) = s.ends()
            val way = object : LinkHub.Conn {
                override fun send(frame: ByteArray) { runCatching { o.writeInt(frame.size); o.write(frame); o.flush() } }
                override fun close() { s.close() }
            }
            hub.opened(way)
            thread { runCatching { while (true) { val b = ByteArray(i.readInt()); i.readFully(b); work += { hub.received(way, b) } } } }
        }
    }
}
