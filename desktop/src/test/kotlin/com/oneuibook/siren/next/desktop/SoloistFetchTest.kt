package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.desktop.MadeUpServer.Companion.file
import com.oneuibook.siren.next.desktop.MadeUpServer.Companion.head
import com.oneuibook.siren.next.desktop.ffi.Signature
import com.oneuibook.siren.next.spotify.soloist.SoloistTrouble
import com.oneuibook.siren.next.spotify.soloist.SoloistTrouble.Kind
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.net.URI
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlin.random.Random

/** Soloist's zip from a server; Spotify's own is never asked by a test. */
class SoloistFetchTest {
    private val dir: File = Files.createTempDirectory("soloist").toFile()
    private val server = MadeUpServer()
    /** (in a folder that is not there yet, as at the first time) */
    private val to = File(dir, "soloist/download.part")
    private val zip = Random(1).nextBytes(700_000)

    @After fun close() { server.close(); dir.deleteRecursively() }

    private fun fetch(most: Long = SoloistZip.MAX_BYTES, quietMs: Long = 10_000, from: URI = server.at("/soloist.zip")) = SoloistFetch(from, most, quietMs).Going().into(to)
    /** (nothing of what did not come whole stays) */
    private fun refused(want: SoloistTrouble, got: SoloistTrouble?) { assertEquals(want, got); assertFalse(to.exists()) }

    @Test fun `it is asked for plainly, with nothing of the user's, and arrives whole`() {
        server.answer = { _, o -> o.file(zip) }
        val said = CopyOnWriteArrayList<Float>()
        assertNull(SoloistFetch(server.at("/soloist.zip")).Going().into(to) { said += it })
        assertArrayEquals(zip, to.readBytes())
        assertEquals(said.sorted(), said); assertEquals(1f, said.last())
        val asked = server.asked.single()
        assertEquals("GET /soloist.zip HTTP/1.1", asked[0])
        val names = asked.drop(1).map { it.substringBefore(':').lowercase() }
        assertTrue("$names", names.all { it in setOf("host", "user-agent", "connection", "content-length") })
        val all = asked.joinToString("\n")
        for (own in listOf(System.getProperty("user.name"), Pc.name, runCatching { InetAddress.getLocalHost().hostName }.getOrDefault("")))
            if (own.length > 3) assertFalse(own, own.lowercase() in all.lowercase())
    }

    @Test fun `it is Spotify's one address, over https, and no other server is gone to`() {
        assertEquals("https://soloist-builds.spotifycdn.com/soloist_release_windows_x86_64.zip", SoloistFetch.ADDRESS)
        val real = SoloistFetch()
        assertTrue(real.trusted(URI("https://soloist-builds.spotifycdn.com/2.2/soloist.zip")))
        for (u in listOf("http://soloist-builds.spotifycdn.com/soloist.zip", "https://spotifycdn.com/soloist.zip", "https://soloist-builds.spotifycdn.com.example.org/soloist.zip",
            "https://a@soloist-builds.spotifycdn.com/x", "https://soloist-builds.spotifycdn.com:8443/x", "https://example.org/soloist-builds.spotifycdn.com", "file:///C:/x.zip")) assertFalse(u, real.trusted(URI(u)))

        // Sent on within the server, and away from it
        server.answer = { path, o -> if (path == "/new.zip") o.file(zip) else o.head(302, "Location: /new.zip", "Content-Length: 0") }
        assertNull(fetch())
        to.delete()
        MadeUpServer { _, o -> o.file(zip) }.use { other ->
            for (away in listOf(other.at("/soloist.zip"), server.at("/new.zip", "localhost"), URI("https://127.0.0.1/new.zip"))) {
                server.answer = { path, o -> if (path == "/new.zip") o.file(zip) else o.head(302, "Location: $away", "Content-Length: 0") }
                refused(SoloistTrouble(Kind.MOVED, 302), fetch())
            }
            assertEquals(0, other.asked.size)
        }
        server.answer = { _, o -> o.head(302, "Location: /soloist.zip", "Content-Length: 0") }
        refused(SoloistTrouble(Kind.MOVED), fetch())
        server.answer = { _, o -> o.head(302, "Content-Length: 0") }
        refused(SoloistTrouble(Kind.MOVED, 302), fetch())
    }

    @Test fun `a server without the file, or none at all`() {
        for ((code, kind) in listOf(404 to Kind.MOVED, 403 to Kind.NO_ANSWER, 503 to Kind.NO_ANSWER)) {
            server.answer = { _, o -> o.head(code, "Content-Length: 5"); o.write("sorry".toByteArray()) }
            refused(SoloistTrouble(kind, code), fetch())
        }
        server.answer = { _, _ -> Thread.sleep(5_000) }
        refused(SoloistTrouble(Kind.NO_ANSWER), fetch(quietMs = 300))
        val gone = server.at("/soloist.zip")
        server.close()
        refused(SoloistTrouble(Kind.NO_ANSWER), fetch(from = gone))
    }

    @Test fun `more than Soloist can be is cut off, whether the server says so or not`() {
        server.answer = { _, o -> o.head(200, "Content-Length: 700000"); Thread.sleep(5_000) }
        refused(SoloistTrouble(Kind.NOT_SOLOIST), fetch(most = 699_999))
        assertFalse(to.parentFile.exists())
        server.answer = { _, o -> o.head(200); while (true) o.write(zip) }
        refused(SoloistTrouble(Kind.NOT_SOLOIST), fetch(most = 5_000_000))
    }

    @Test fun `half a file is none`() {
        server.answer = { _, o -> o.head(200, "Content-Length: ${zip.size}"); o.write(zip, 0, 300_000) }
        refused(SoloistTrouble(Kind.HALF), fetch())
        server.answer = { _, o -> o.head(200, "Transfer-Encoding: chunked"); o.write("1000\r\n".toByteArray()); o.write(zip, 0, 100) }
        refused(SoloistTrouble(Kind.HALF), fetch())
        // (it stands still)
        server.answer = { _, o -> o.head(200, "Content-Length: ${zip.size}"); o.write(zip, 0, 300_000); o.flush(); Thread.sleep(20_000) }
        refused(SoloistTrouble(Kind.HALF), fetch(quietMs = 300))
        // (the disk does not take it: a file stands where the folder should be)
        server.answer = { _, o -> o.file(zip) }
        to.parentFile.deleteRecursively(); to.parentFile.writeText("")
        refused(SoloistTrouble(Kind.NO_ROOM), fetch())
    }

    @Test fun `Windows is told that it is from the internet, the program too`() {
        assumeTrue(Pc.windows)
        val zip = SoloistStage(dir).zip()
        SoloistWindows.Real.mark(zip, SoloistFetch.ADDRESS)
        val note = "[ZoneTransfer]\r\nZoneId=3\r\nHostUrl=${SoloistFetch.ADDRESS}\r\n"
        assertEquals(note, File(zip.path + SoloistFiles.MARK).readText())
        var onProgram: String? = null
        val windows = object : SoloistWindows by SoloistWindows.Real {
            override fun signature(f: File) = Signature(0x800B0100u, null).also { onProgram = File(f.path + SoloistFiles.MARK).readText() }
        }
        assertEquals(Kind.NOT_SPOTIFYS, SoloistFiles(File(dir, "root"), windows).take(zip)?.kind)
        assertEquals(note, onProgram)
    }

    @Test fun `the user who stops it is not kept waiting`() {
        for (begun in listOf(true, false)) {
            server.asked.clear()
            server.answer = { _, o -> if (begun) { o.head(200, "Content-Length: ${zip.size}"); o.write(zip, 0, 300_000); o.flush() }; Thread.sleep(20_000) }
            val going = SoloistFetch(server.at("/soloist.zip")).Going()
            var got: SoloistTrouble? = null
            val t = thread { got = going.into(to) }
            while (if (begun) to.length() < 300_000 else server.asked.isEmpty()) Thread.sleep(5)
            going.stop()
            t.join(3_000)
            assertFalse(t.isAlive || got == null || to.exists())
        }
        val never = SoloistFetch(server.at("/soloist.zip")).Going().apply { stop() }
        assertFalse(never.into(to) == null || to.exists())
    }
}
