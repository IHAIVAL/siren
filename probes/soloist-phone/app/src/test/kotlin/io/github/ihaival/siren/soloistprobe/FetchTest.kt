package io.github.ihaival.siren.soloistprobe

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URL

class FetchTest {
    @get:Rule val folder = TemporaryFolder()
    private val asked = mutableListOf<String>()
    private fun fetch(vararg answers: Answer): Fetch {
        val left = answers.toMutableList()
        return Fetch { u: URL -> asked += u.toString(); left.removeAt(0) }
    }
    private fun ok(b: ByteArray, length: Long = b.size.toLong()) = Answer(200, null, length, b.inputStream())
    private fun moved(to: String) = Answer(302, to, 0, InputStream.nullInputStream())
    private val to get() = File(folder.root, "a/soloist.tar.gz")

    @Test fun onlyTheOneAddress() {
        val got = fetch(ok("abc".toByteArray())).get(to)
        assertEquals(listOf("https://soloist-builds.spotifycdn.com/soloist_release_arm64.tar.gz"), asked)
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", got.sha256)
        assertEquals(3, got.bytes)
        assertArrayEquals("abc".toByteArray(), to.readBytes())
    }

    @Test fun movesOnTheSameHostOnly() {
        fetch(moved("/x/soloist_2.tar.gz"), ok(ByteArray(5))).get(to)
        assertEquals("https://soloist-builds.spotifycdn.com/x/soloist_2.tar.gz", asked.last())
        for (bad in listOf("https://example.com/s.tar.gz", "http://soloist-builds.spotifycdn.com/s.tar.gz", "https://soloist-builds.spotifycdn.com.example.com/s",
            "https://soloist-builds.spotifycdn.com:8443/s", "https://a@soloist-builds.spotifycdn.com/s", "//example.com/s", "file:///etc/hosts")) {
            asked.clear()
            to.delete()
            assertThrows(bad, IOException::class.java) { fetch(moved(bad), ok(ByteArray(5))).get(to) }
            assertEquals(bad, 1, asked.size)
            assertFalse(to.exists())
        }
        assertThrows(IOException::class.java) { fetch(moved("/1"), moved("/2"), moved("/3"), moved("/4"), ok(ByteArray(1))).get(to) }
    }

    @Test fun halfAFileIsNoFile() {
        assertThrows(IOException::class.java) { fetch(ok(ByteArray(10), length = 20)).get(to) }
        assertThrows(IOException::class.java) { fetch(Answer(404, null, 3, ByteArray(3).inputStream())).get(to) }
        assertThrows(IOException::class.java) { fetch(ok(ByteArray(1), length = Fetch.MOST + 1)).get(to) }
        val endless = object : InputStream() {
            override fun read() = 0
            override fun read(b: ByteArray, off: Int, len: Int) = len
        }
        assertThrows(IOException::class.java) { fetch(Answer(200, null, -1, endless)).get(to) }
        assertFalse(to.exists())
        assertTrue(to.parentFile!!.list()!!.isEmpty())
    }
}
