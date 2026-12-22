package com.oneuibook.siren.next.net

import android.database.MatrixCursor
import com.oneuibook.siren.next.local.PhoneLibrary
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.Future

/**
 * The servers against real server software (.github/net-lab: Samba, Apache, nginx, WsgiDAV, vsftpd, ProFTPD, Pure-FTPd, an
 * FTP server without UTF-8), when NET_LAB names the folder `up.sh` was given; left out everywhere else. SMB's reader is the
 * app's and is tried here; the core's own readers are in core/siren-sources/tests/lab.rs. Every server is then used the way
 * the app does it.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
class NetLabTest(private val name: String, private val s: NetServer) {
    private val lab = File(System.getenv("NET_LAB") ?: "/nowhere")
    private val music = File(lab, "music")
    private val pin by lazy {
        val c = File(lab, "cert/cert.pem").inputStream().use { CertificateFactory.getInstance("X.509").generateCertificate(it) }
        MessageDigest.getInstance("SHA-256").digest(c.encoded).joinToString("") { "%02x".format(it) }
    }
    private val secure = s.kind == NetServer.DAV || s.kind == NetServer.FTP && !s.plain
    private val opened = ArrayList<NetFs>()

    private fun open(x: NetServer = s, pw: String? = PW): NetFs {
        assumeTrue(s.kind == NetServer.SMB)
        return SmbFs(x.host, x.port, x.share, x.user, x.domain, pw).also { opened += it }
    }

    @Before fun only() = assumeTrue(music.isDirectory)
    @org.junit.After fun shut() = opened.forEach { it.close() }

    /** What this server can name: the two old ones know one language each. */
    private fun mine(rel: String) = when (name) {
        "old-cp949" -> !rel.startsWith("ヨルシカ") && NetText.shown(rel) == rel && !rel.startsWith("?")
        "old-sjis" -> rel.all { it.code < 0x80 } && !rel.startsWith("?") || rel.startsWith("ヨルシカ")
        // (Windows has no such names: Samba shows short ones in their place)
        "samba", "samba-sealed" -> !rel.startsWith("Odd")
        else -> true
    } && !rel.startsWith("Big") && !rel.startsWith("Flat")

    private fun kind(f: () -> Unit): String? = try { f(); null } catch (e: NetError) { e.kind }

    @Test fun signingIn() {
        assertEquals(NetError.SIGN_IN, kind { open(pw = "wrong").list("") })
        assertEquals(NetError.UNREACHABLE, kind { open(s.copy(port = 1)).list("") })
        assertEquals(NetError.NO_FOLDER, kind { open().list("no such folder") })
        assertNull(open().stat("Long/no such song.flac"))
    }

    @Test fun everyFileIsFoundAsItIs() {
        val fs = open()
        fun walk(dir: String): List<NetEntry> = fs.list(dir).filter { mine(it.path) && '~' !in it.path.replace("[]~", "") }.flatMap { if (it.dir) listOf(it) + walk(it.path) else listOf(it) }
        val got = walk("")
        val want = music.walkTopDown().onEnter { it == music || mine(it.relativeTo(music).path) }.filter { it != music }.associateBy { it.relativeTo(music).path }.filterKeys(::mine)
        assertEquals(want.keys.sorted(), got.map { it.path }.sorted())
        for (e in got) {
            val f = want.getValue(e.path)
            assertEquals(e.path, f.isDirectory, e.dir)
            if (!f.isDirectory) {
                assertEquals(e.path, f.length(), e.size)
                // (a LIST has the day only)
                assertTrue("${e.path} ${e.modified} ${f.lastModified()}", kotlin.math.abs(e.modified - f.lastModified()) < 2 * 86_400_000L && e.modified > 0)
            }
        }
        assertEquals(got, walk(""))
    }

    @Test fun bytesAreTheFiles() {
        val fs = open()
        for (f in music.walkTopDown().filter { it.isFile && mine(it.relativeTo(music).path) && it.length() < 3_000_000 }) {
            val p = f.relativeTo(music).path
            val b = ByteArray(f.length().toInt())
            var at = 0
            while (at < b.size) at += fs.read(p, at.toLong(), b, at, b.size - at)
            assertArrayEquals(p, f.readBytes(), b)
            assertEquals(-1, fs.read(p, f.length(), ByteArray(10), 0, 10))
        }
    }

    @Test fun seeksAndReadersAtOnce() {
        val f = File(music, LONG)
        val fs = open()
        val pool = Executors.newFixedThreadPool(3)
        val start = System.nanoTime()
        val seeks = ArrayList<Long>()
        fun reader(seed: Int, n: Int) = pool.submit<Unit> {
            RandomAccessFile(f, "r").use { raf ->
                val rnd = java.util.Random(seed.toLong())
                repeat(n) {
                    var pos = (rnd.nextDouble() * (f.length() - 3_000_000)).toLong()
                    val t = System.nanoTime()
                    repeat(4) { k ->
                        val b = ByteArray(200_000); var got = 0
                        while (got < b.size) { val g = fs.read(LONG, pos + got, b, got, b.size - got); assertTrue(g > 0); got += g }
                        if (k == 0) synchronized(seeks) { seeks += (System.nanoTime() - t) / 1_000_000 }
                        val w = ByteArray(b.size); raf.seek(pos); raf.readFully(w)
                        assertArrayEquals(w, b)
                        pos += b.size
                    }
                }
            }
        }
        listOf<Future<Unit>>(reader(1, 12), reader(2, 12), reader(3, 12)).forEach { it.get() }
        pool.shutdown()
        val t = System.nanoTime()
        var pos = 0L; val b = ByteArray(512 * 1024)
        while (true) { val n = fs.read(LONG, pos, b, 0, b.size); if (n < 0) break; pos += n }
        assertEquals(f.length(), pos)
        println("NETLAB $name seek median ${seeks.sorted()[seeks.size / 2]} ms, max ${seeks.max()} ms; whole ${f.length() / 1_000_000} MB in ${(System.nanoTime() - t) / 1_000_000} ms; all ${(System.nanoTime() - start) / 1_000_000} ms")
    }

    /** Added, scanned, found again by a second scan, and its songs' bytes read as the player reads them. */
    @Test fun theAppFindsAndReadsItsSongs() {
        val app = RuntimeEnvironment.getApplication()
        val prefs = app.getSharedPreferences("net_lab", 0).also { it.edit().clear().commit() }
        val now = Executor { it.run() }
        val lib = PhoneLibrary(app, now, prefs, rows = { MatrixCursor(PhoneLibrary.COLUMNS) }, permitted = { true }).also { it.load() }
        val net = NetMusic(app, prefs, lib, tags = { _, _ -> NetTags() }, scanIo = now)
        val at = s.copy(pin = if (secure) pin else "")
        if (secure) net.failure(s, PW).let { assertEquals(NetError.CERT, it?.kind); assertEquals(pin, it?.cert) }
        assertEquals(NetError.SIGN_IN, net.check(at, "wrong"))
        assertNull(net.failure(at, PW))
        val t = System.nanoTime()
        assertTrue(net.save(at, PW))
        val ms = (System.nanoTime() - t) / 1_000_000
        try {
            assertNull(net.status.value.getValue(s.id).error)
            fun songs() = lib.songs.filter { it.net != null }.associate { it.net!! to it.title }
            val first = songs()
            val files = music.walkTopDown().filter { it.isFile && it.extension in AUDIO }.map { it.relativeTo(music).path }.toList()
            // (the two old servers know one language each, and Samba shows other names for Windows' forbidden ones: all songs are there all the same)
            if (!name.startsWith("old")) assertEquals(files.size, first.size) else assertTrue("${first.size}", first.size > 10)
            net.scan(s.id)
            assertEquals(first, songs())
            // (as after a new start: an old server's names not listed yet)
            val again = NetMusic(app, prefs, lib, scanIo = now, clock = { System.currentTimeMillis() }).also { it.start() }
            var read = 0
            for (f in files.filter { mine(it) }.map { File(music, it) }.filter { it.length() < 3_000_000 }) {
                val want = f.readBytes()
                val song = first.keys.filter { again.size(it) == want.size.toLong() }.map { n ->
                    again.dataSource(n)!!.use { d ->
                        val b = ByteArray(want.size); var got = 0
                        while (got < b.size) { val n1 = d.readAt(got.toLong(), b, got, minOf(100_000, b.size - got)); assertTrue(n1 > 0); got += n1 }
                        assertEquals(-1, d.readAt(b.size.toLong(), ByteArray(1), 0, 1))
                        b
                    }
                }
                assertTrue(f.path, song.any { it.contentEquals(want) })
                read++
            }
            assertTrue("$read", read > 0)
            val long = first.keys.maxBy { again.size(it) }
            RandomAccessFile(File(music, LONG), "r").use { raf ->
                val w = ByteArray(5000).also { raf.seek(raf.length() / 2); raf.readFully(it) }
                assertArrayEquals(w, again.part(long, raf.length() / 2, w.size))
            }
            println("NETLAB $name added ${first.size} songs in $ms ms, read $read whole; ${again.selfTest().single().summary}")
        } finally { net.remove(s.id) }
    }

    @Test fun aConnectionCutOffIsMadeAgain() {
        val fs = open()
        val b = ByteArray(300_000)
        assertTrue(fs.read(LONG, 0, b, 0, b.size) > 0)
        fs.reset()
        val w = ByteArray(1000).also { a -> RandomAccessFile(File(music, LONG), "r").use { it.seek(300_000); it.readFully(a) } }
        val got = ByteArray(1000); var n = 0
        while (n < 1000) n += fs.read(LONG, 300_000L + n, got, n, 1000 - n)
        assertArrayEquals(w, got)
    }

    companion object {
        const val PW = "siren-pass"
        val AUDIO = setOf("mp3", "flac", "m4a", "mp4", "aac", "ogg", "oga", "opus", "wav", "aif", "aiff", "mka", "ape", "wv", "3gp")
        const val LONG = "Long/Long/01 - Long.flac"
        private fun server(kind: String, port: Int, share: String = "", plain: Boolean = false) =
            NetServer("0a1b2c3d", kind, "lab", "127.0.0.1", port, share, listOf(""), "siren", plain = plain)

        val SERVERS = listOf(
            "samba" to server(NetServer.SMB, 4445, "music"),
            "samba-sealed" to server(NetServer.SMB, 4445, "sealed"),
            "apache" to server(NetServer.DAV, 8443, "dav"),
            "apache-digest" to server(NetServer.DAV, 8443, "digest"),
            "nginx" to server(NetServer.DAV, 8444),
            "wsgidav" to server(NetServer.DAV, 8445),
            "vsftpd-plain" to server(NetServer.FTP, 2121, plain = true),
            "vsftpd-tls" to server(NetServer.FTP, 2122),
            "vsftpd-implicit" to server(NetServer.FTP, 990),
            "proftpd-tls" to server(NetServer.FTP, 2123),
            "proftpd-plain" to server(NetServer.FTP, 2123, plain = true),
            "pureftpd-tls" to server(NetServer.FTP, 2124),
            "old-cp949" to server(NetServer.FTP, 2125, plain = true),
            "old-sjis" to server(NetServer.FTP, 2126, plain = true),
        )

        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun servers(): List<Array<Any>> = SERVERS.filter { System.getenv("NET_LAB_ONLY")?.let { o -> it.first.startsWith(o) } ?: true }.map { arrayOf(it.first, it.second) }
    }
}
