package com.oneuibook.siren.next.net

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.util.concurrent.Executor

/** A server file read in ranges for the player (plan 6). */
class NetRangeTest {
    private val now = Executor { it.run() }
    private val data = ByteArray(10_000) { (it * 7 % 256).toByte() }
    private val fs = FakeFs().apply { put("a.flac", data) }

    private fun range(chunk: Int = 1024, budget: Long = Long.MAX_VALUE) =
        NetRange(fs, "a.flac", data.size.toLong(), now, chunk = chunk, aheadCount = 2, keep = 4, budget = budget, pause = {})

    private fun readAll(r: NetRange, step: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        var pos = 0L
        val buf = ByteArray(step)
        while (true) {
            val n = r.read(pos, buf, 0, step)
            if (n < 0) break
            out.write(buf, 0, n); pos += n
        }
        return out.toByteArray()
    }

    @Test fun readsTheWholeFileInAnySteps() {
        assertArrayEquals(data, readAll(range(), 333))
        assertArrayEquals(data, readAll(range(chunk = 4096), 5000))
    }

    @Test fun seeksAndEnd() {
        val r = range()
        val b = ByteArray(10)
        assertEquals(10, r.read(5000, b, 0, 10))
        assertArrayEquals(data.copyOfRange(5000, 5010), b)
        assertEquals(-1, r.read(10_000, b, 0, 10))
        assertEquals(4, r.read(9996, b, 0, 10))
        assertEquals(0, r.read(0, b, 0, 0))
    }

    @Test fun aDroppedConnectionIsTriedAgain() {
        fs.failReads = 2
        assertArrayEquals(data, readAll(range(), 1000))
    }

    @Test fun aServerThatStaysDownFailsTheRead() {
        fs.down = true
        try { range().read(0, ByteArray(10), 0, 10); fail() } catch (_: IOException) {}
    }

    @Test fun aFileThatShrankIsNotTakenForTheSong() {
        val r = NetRange(fs, "a.flac", 20_000, now, chunk = 4096, aheadCount = 0, pause = {})
        r.read(0, ByteArray(10), 0, 10)
        try { r.read(8192, ByteArray(10), 0, 10); fail() } catch (e: IOException) { assertEquals(true, e.message?.startsWith("the file changed")) }
    }

    @Test fun tagReadingStopsAtItsBudget() {
        val r = range(chunk = 1024, budget = 3000)
        r.read(0, ByteArray(10), 0, 10); r.read(1024, ByteArray(10), 0, 10)
        try { r.read(5000, ByteArray(10), 0, 10); fail() } catch (e: IOException) { assertEquals("over the read budget", e.message) }
    }

    @Test fun closedReadsFail() {
        val r = range()
        r.close()
        try { r.read(0, ByteArray(10), 0, 10); fail() } catch (_: IOException) {}
    }

    /** FTP ([NetFs.inOrder]): ranges are asked for one after another, and after a jump those of the old place are let go. */
    @Test fun anInOrderServerIsNotAskedForWhatTheReaderLeft() {
        val asked = ArrayList<Long>()
        val slow = object : NetFs by fs {
            override val inOrder get() = true
            override fun read(path: String, pos: Long, buf: ByteArray, off: Int, len: Int): Int { synchronized(asked) { asked += pos }; Thread.sleep(20); return fs.read(path, pos, buf, off, len) }
        }
        var closed = 0
        val one = java.util.concurrent.Executors.newSingleThreadExecutor()
        val r = NetRange(slow, "a.flac", data.size.toLong(), one, chunk = 1000, aheadCount = 4, keep = 8, pause = {}, done = { closed++; one.shutdownNow() })
        val b = ByteArray(10)
        r.read(0, b, 0, 10); r.read(9000, b, 0, 10)
        assertArrayEquals(data.copyOfRange(9000, 9010), b)
        assertEquals(asked.toString(), true, asked.size <= 3)
        // (back again: what was let go is asked for anew)
        r.read(2000, b, 0, 10)
        assertArrayEquals(data.copyOfRange(2000, 2010), b)
        r.close(); r.close()
        assertEquals(1, closed)
    }
}
