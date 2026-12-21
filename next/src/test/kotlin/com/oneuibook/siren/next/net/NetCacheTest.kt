package com.oneuibook.siren.next.net

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.concurrent.Executor

/** The play cache (plan 6, NS3): whole songs, a limit, the oldest out first, a copy that breaks goes on later. */
@RunWith(RobolectricTestRunner::class)
class NetCacheTest {
    @get:Rule val tmp = TemporaryFolder()
    private val fs = FakeFs()
    private var limit = 10_000_000L
    private var time = 1_000_000_000L
    private var free = Long.MAX_VALUE
    /** Run by hand, as the copying thread would. */
    private val jobs = ArrayDeque<Runnable>()
    private lateinit var dir: File
    private lateinit var c: NetCache

    @Before fun setUp() { dir = File(tmp.root, "netcache"); c = cache() }

    private fun cache() = NetCache(dir, { limit }, Executor { jobs.addLast(it) }, { time }, { free }, {})
    private fun run() { while (jobs.isNotEmpty()) jobs.removeFirst().run() }
    private fun bytes(n: Int, seed: Int) = ByteArray(n) { (it * 7 + seed).toByte() }

    private fun song(key: String, size: Int = 700_000, modified: Long = 5): NetCache.Want {
        fs.put("$key.flac", bytes(size, key.hashCode()), modified)
        return NetCache.Want("0a1b2c3d.$key", NetFile(key, "$key.flac", size.toLong(), modified, 0)) { fs }
    }
    private fun has(w: NetCache.Want) = c.has(w.net, w.file) && c.whole(w.net, w.file) != null

    @Test fun thePlayingSongAndTheNextAreKeptWhole() {
        val a = song("a"); val b = song("b")
        c.want(listOf(a, b)); run()
        assertTrue(has(a)); assertTrue(has(b))
        // (read with the server gone)
        fs.down = true
        assertArrayEquals(fs.files["a.flac"]!!.bytes, c.read(a.net, a.file, 0, 700_000))
        val d = c.open(a.net, a.file)!!
        val buf = ByteArray(50)
        assertEquals(700_000L, d.size); assertEquals(50, d.readAt(600_000, buf, 0, 50))
        assertArrayEquals(fs.files["a.flac"]!!.bytes.copyOfRange(600_000, 600_050), buf)
        assertEquals(-1, d.readAt(700_000, buf, 0, 50)); d.close()
        assertEquals(1_400_000L, c.used())
    }

    @Test fun theSongsNotHeardForLongestGoFirst() {
        limit = 1_500_000
        val l = listOf("a", "b", "c").map { song(it) }
        c.want(listOf(l[0])); run(); time += 10_000
        c.want(listOf(l[1])); run(); time += 10_000
        // (a is heard again: b is the older one now)
        c.open(l[0].net, l[0].file)!!.close(); time += 10_000
        c.want(listOf(l[2])); run()
        assertTrue(has(l[0])); assertFalse(has(l[1])); assertTrue(has(l[2]))
    }

    @Test fun offKeepsNothingAndASmallerLimitTakesEffectAtOnce() {
        val a = song("a"); val b = song("b")
        c.want(listOf(a)); run(); time += 10_000
        c.want(listOf(b)); run()
        limit = 800_000; c.limitChanged(); run()
        assertFalse(has(a)); assertTrue(has(b))
        limit = 0; c.limitChanged(); run()
        assertEquals(0L, c.used())
        c.want(listOf(a)); run()
        assertFalse(has(a))
    }

    @Test fun aCopyThatBreaksGoesOnWhereItStopped() {
        val a = song("a", 2_000_000)
        val part = NetCache.Want(a.net, a.file) { object : NetFs by fs {
            override fun read(path: String, pos: Long, buf: ByteArray, off: Int, len: Int): Int {
                if (pos >= 1_000_000) throw NetError(NetError.UNREACHABLE, "gone")
                return fs.read(path, pos, buf, off, len)
            }
        } }
        c.want(listOf(part)); run()
        assertFalse(has(a))
        // (what came can be played; what didn't is asked of the server)
        assertArrayEquals(fs.files["a.flac"]!!.bytes.copyOfRange(0, 1000), c.read(a.net, a.file, 0, 1000))
        assertNull(c.read(a.net, a.file, 1_900_000, 1000))
        val before = fs.reads
        c.want(listOf(a)); run()
        assertTrue(has(a))
        assertEquals("only the rest is read", 2, fs.reads - before)
        assertArrayEquals(fs.files["a.flac"]!!.bytes, c.read(a.net, a.file, 0, 2_000_000))
    }

    @Test fun aSongSkippedIsNotCopied() {
        val a = song("a"); val b = song("b")
        c.want(listOf(a)); c.want(listOf(b)); run()
        assertFalse(has(a)); assertTrue(has(b))
        assertEquals(listOf(c.whole(b.net, b.file)!!.name), dir.list()!!.toList())
    }

    @Test fun aSongChangedOnTheServerIsCopiedAgain() {
        val old = song("a"); c.want(listOf(old)); run()
        val new = song("a", 600_000, modified = 9)
        assertFalse(has(new))
        c.want(listOf(new)); run()
        assertTrue(has(new)); assertEquals(1, dir.list()!!.size)
    }

    @Test fun aFullPhoneIsLeftAlone() {
        free = 100_000_000
        val a = song("a"); c.want(listOf(a)); run()
        assertFalse(has(a))
    }

    @Test fun aServerTakenAwayTakesItsSongs() {
        val a = song("a"); c.want(listOf(a)); run()
        c.clear("ffffffff"); run(); assertTrue(has(a))
        c.clear("0a1b2c3d"); run(); assertFalse(has(a)); assertEquals(0L, c.used())
    }

    @Test fun theNextStartKnowsWhatIsKept() {
        val a = song("a"); c.want(listOf(a)); run()
        File(dir, "0a1b2c3d.b-5-9.part").writeText("half")
        c = cache()
        assertFalse(c.has(a.net, a.file))
        c.tidy(); run()
        assertTrue(has(a)); assertEquals(1, dir.list()!!.size)
    }

    @Test fun thePlayerReadsOnFromTheCopyWhenTheServerGoes() {
        val a = song("a", 1_000_000)
        c.want(listOf(a)); run()
        fs.down = true
        var lost = 0
        val r = NetRange(fs, "a.flac", 1_000_000, Executor { it.run() }, chunk = 100_000, aheadCount = 0, kept = { f, n -> c.read(a.net, a.file, f, n) }, lost = { lost++ }, pause = {})
        val b = ByteArray(100)
        assertEquals(100, r.read(500_000, b, 0, 100)); assertEquals(0, lost)
        val none = NetRange(fs, "a.flac", 1_000_000, Executor { it.run() }, chunk = 100_000, aheadCount = 0, lost = { lost++ }, pause = {})
        assertNotNull(runCatching { none.read(0, b, 0, 100) }.exceptionOrNull()); assertEquals(1, lost)
    }
}
