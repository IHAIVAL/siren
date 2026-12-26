package com.oneuibook.siren.next.desktop

import android.content.FilePreferences
import android.content.Context
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.net.SmbFs
import com.oneuibook.siren.next.net.NetDevice
import com.oneuibook.siren.next.net.NetError
import com.oneuibook.siren.next.net.NetMusic
import com.oneuibook.siren.next.net.NetServer
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** The PC's side of the music servers against real server programs (.github/net-lab), when NET_LAB names the folder `up.sh` was given; left out everywhere else. */
@RunWith(Parameterized::class)
class ServersLabTest(private val name: String, private val s: NetServer) {
    private val lab = File(System.getenv("NET_LAB") ?: "/nowhere")
    private val dir = Files.createTempDirectory("siren").toFile()
    private val sealed = SecureVault.seal

    @Before fun only() {
        assumeTrue(File(lab, "music").isDirectory)
        Libraries.find()
        SecureVault.seal = object : SecureVault.Seal { override fun seal(plain: String) = plain; override fun open(sealed: String) = sealed }
    }
    @After fun clear() { SecureVault.seal = sealed; dir.deleteRecursively() }

    @Test fun `it is added, its songs have their tags and pictures, and one sounds`() {
        val prefs = FilePreferences(File(dir, "prefs"))
        val library = PcLibrary(File(dir, "library"), prefs) { "?" }
        val net = NetMusic(object : Context(dir) {}, prefs, library, scanIo = Executor { it.run() })
        val first = net.failure(s, PW)
        val at = if (first == null) s else { assertEquals(NetError.CERT, first.kind); s.copy(pin = first.cert!!) }
        assertEquals(NetError.SIGN_IN, net.check(at, "wrong"))
        assertNull(net.failure(at, PW))
        assertTrue(net.save(at, PW))
        try {
            assertNull(net.status.value.getValue(s.id).error)
            val songs = library.songs
            assertTrue("${songs.size}", songs.size > 100 && songs.all { it.server != null })
            val iu = songs.filter { it.artist == "아이유" }
            assertTrue("${songs.map { it.artist }.toSet()}", iu.isNotEmpty() && iu.all { it.durationMs > 0 })
            assertNotNull(iu.firstNotNullOfOrNull { net.words(it.server!!) })
            assertNotNull(songs.filter { "Flat" !in it.album }.firstNotNullOfOrNull { t -> net.probe(t.server!!)?.use(NetDevice::picture) })
            assertNotNull(net.probe(iu[0].server!!)?.use(NetDevice::quality))
            val out = java.util.concurrent.CopyOnWriteArrayList<FakeOutput>()
            val voices = PcVoices(SongOut { rate, ahead, _ -> FakeOutput("out", rate, ahead).also { out += it } })
            val ready = CountDownLatch(1)
            var lost = false
            val v = voices.server(net.stream(iu[0].server!!))
            v.prepare(0, true, { v.start(); ready.countDown() }, {}, { lost = true; ready.countDown() })
            assertTrue(ready.await(20, TimeUnit.SECONDS) && !lost)
            val until = System.nanoTime() + 10_000_000_000
            while (out.none { o -> o.sounded.any { it != 0f } } && System.nanoTime() < until) Thread.sleep(50)
            assertTrue(out.any { o -> o.sounded.any { it != 0f } })
            voices.close()
        } finally { net.remove(s.id); library.close() }
    }

    companion object {
        private const val PW = "siren-pass"
        private fun server(kind: String, port: Int, share: String = "", plain: Boolean = false) = NetServer("0a1b2c3d", kind, "lab", "127.0.0.1", port, share, listOf(""), "siren", plain = plain)

        @JvmStatic @Parameterized.Parameters(name = "{0}")
        fun servers(): List<Array<Any>> = listOf(
            arrayOf("samba", server(NetServer.SMB, 4445, "music")),
            arrayOf("samba-sealed", server(NetServer.SMB, 4445, "sealed")),
            arrayOf("apache", server(NetServer.DAV, 8443, "dav")),
            arrayOf("nginx", server(NetServer.DAV, 8444)),
            arrayOf("vsftpd-plain", server(NetServer.FTP, 2121, plain = true)),
            arrayOf("vsftpd-tls", server(NetServer.FTP, 2122)),
            arrayOf("proftpd-tls", server(NetServer.FTP, 2123))).filter { SmbFs.HERE || (it[1] as NetServer).kind != NetServer.SMB }
    }
}
