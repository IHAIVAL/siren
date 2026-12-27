package com.oneuibook.siren.next.spotify.soloist

import com.oneuibook.siren.next.spotify.soloist.PhoneFetch.Answer
import com.oneuibook.siren.next.spotify.soloist.SoloistTrouble.Kind
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URL
import java.util.concurrent.CountDownLatch

class PhoneFetchTest {
    @get:Rule val folder = TemporaryFolder()
    private val asked = mutableListOf<String>()
    private fun fetch(vararg answers: Answer): PhoneFetch.Going {
        val left = answers.toMutableList()
        return PhoneFetch { u: URL -> asked += u.toString(); left.removeAt(0) }.Going()
    }
    private fun ok(b: ByteArray, length: Long = b.size.toLong()) = Answer(200, null, length, b.inputStream())
    private fun moved(to: String?) = Answer(302, to, 0, InputStream.nullInputStream())
    private val to get() = File(folder.root, "a/soloist.tar.gz")

    @Test fun onlyTheOneAddress() {
        val said = mutableListOf<Float>()
        assertNull(fetch(ok("abc".toByteArray())).into(to, said::add))
        assertEquals(listOf("https://soloist-builds.spotifycdn.com/soloist_release_arm64.tar.gz"), asked)
        assertArrayEquals("abc".toByteArray(), to.readBytes())
        assertEquals(1f, said.last())
    }

    @Test fun movesOnTheSameHostOnly() {
        assertNull(fetch(moved("/x/soloist_2.tar.gz"), ok(ByteArray(5))).into(to))
        assertEquals("https://soloist-builds.spotifycdn.com/x/soloist_2.tar.gz", asked.last())
        for (bad in listOf("https://example.com/s.tar.gz", "http://soloist-builds.spotifycdn.com/s.tar.gz", "https://soloist-builds.spotifycdn.com.example.com/s",
            "https://soloist-builds.spotifycdn.com:8443/s", "https://a@soloist-builds.spotifycdn.com/s", "//example.com/s", "file:///etc/hosts", null)) {
            asked.clear()
            to.delete()
            assertEquals(bad, SoloistTrouble(Kind.MOVED, 302), fetch(moved(bad), ok(ByteArray(5))).into(to))
            assertEquals(bad, 1, asked.size)
            assertFalse(to.exists())
        }
        assertEquals(SoloistTrouble(Kind.MOVED), fetch(moved("/1"), moved("/2"), moved("/3"), moved("/4"), ok(ByteArray(1))).into(to))
    }

    @Test fun halfAFileIsNoFile() {
        assertEquals(SoloistTrouble(Kind.HALF), fetch(ok(ByteArray(10), length = 20)).into(to))
        assertEquals(SoloistTrouble(Kind.MOVED, 404), fetch(Answer(404, null, 3, ByteArray(3).inputStream())).into(to))
        assertEquals(SoloistTrouble(Kind.NO_ANSWER, 503), fetch(Answer(503, null, 0, InputStream.nullInputStream())).into(to))
        assertEquals(SoloistTrouble(Kind.NO_ANSWER), PhoneFetch { throw IOException("no network") }.Going().into(to))
        assertEquals(SoloistTrouble(Kind.NOT_SOLOIST), fetch(ok(ByteArray(1), length = PhoneFetch.MOST + 1)).into(to))
        val endless = object : InputStream() {
            override fun read() = 0
            override fun read(b: ByteArray, off: Int, len: Int) = len
        }
        assertEquals(SoloistTrouble(Kind.NOT_SOLOIST), fetch(Answer(200, null, -1, endless)).into(to))
        val breaks = object : InputStream() { override fun read(): Int = throw IOException("reset") }
        assertEquals(SoloistTrouble(Kind.HALF), fetch(Answer(200, null, 9, breaks)).into(to))
        assertFalse(to.exists())
        assertTrue(to.parentFile!!.list()!!.isEmpty())
    }

    @Test fun stoppedByTheUser() {
        val waits = CountDownLatch(1)
        val ended = CountDownLatch(1)
        val slow = object : InputStream() {
            override fun read(): Int { waits.countDown(); ended.await(); throw IOException("closed") }
        }
        val going = fetch(Answer(200, null, 9, slow, ended::countDown))
        Thread { waits.await(); going.stop() }.start()
        assertEquals(SoloistTrouble(Kind.HALF), going.into(to))
        assertFalse(to.exists())
        assertEquals(SoloistTrouble(Kind.HALF), fetch(ok(ByteArray(5))).also { it.stop() }.into(to))
    }
}
