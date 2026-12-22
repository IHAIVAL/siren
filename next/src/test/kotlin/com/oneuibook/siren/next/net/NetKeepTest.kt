package com.oneuibook.siren.next.net

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.concurrent.Executor

/** "기기에 저장" (plan 6): what is wanted, copied, waited for and taken away. */
@RunWith(RobolectricTestRunner::class)
class NetKeepTest {
    private val dir = File.createTempFile("keep", "").also { it.delete() }
    @After fun away() { dir.deleteRecursively() }

    private val fs = FakeFs()
    private var there = true
    private var free = Long.MAX_VALUE
    private val saved = ArrayList<String>()
    private fun keep(io: Executor = Executor { it.run() }) = NetKeep(dir, io, { if (there) fs else null }, onSaved = { n, _ -> saved += n }, free = { free }, pause = {})
    private fun song(i: Int, size: Int = 1_300_000, modified: Long = 5): Pair<String, NetFile> {
        val bytes = ByteArray(size) { (it * (i + 3)).toByte() }
        fs.put("M/$i.flac", bytes, modified)
        return "0a1b2c3d.%016x".format(i) to NetFile("%016x".format(i), "M/$i.flac", size.toLong(), modified, 1)
    }

    @Test fun songsAreCopiedInOrderAndFoundAgain() {
        val l = (1..3).map(::song)
        val k = keep(); k.add(l)
        assertEquals(l.map { it.first }, saved)
        assertEquals(NetKeep.State(3, 3), k.state.value)
        for ((n, f) in l) assertArrayEquals(fs.files.getValue(f.path).bytes, k.file(n)!!.readBytes())
        val again = keep()
        assertEquals(NetKeep.State(3, 3), again.state.value)
        assertEquals(l[1].second, again.entry(l[1].first))
        again.remove(listOf(l[0].first))
        assertNull(again.file(l[0].first)); assertEquals(2, dir.listFiles()!!.count { "-" in it.name })
        again.clear("deadbeef"); assertTrue(again.has(l[1].first))
        again.clear("0a1b2c3d"); assertFalse(again.has(l[1].first)); assertEquals(listOf("list.json"), dir.list()!!.toList())
    }

    /** The server goes in the middle of a song: what came stays, and it goes on from there. */
    @Test fun aCopyGoesOnWhereItStopped() {
        val (n, f) = song(1)
        val lost = object : NetFs by fs {
            override fun read(path: String, pos: Long, buf: ByteArray, off: Int, len: Int): Int { if (pos > 0) throw NetError(NetError.UNREACHABLE, "gone"); return fs.read(path, pos, buf, off, len) }
        }
        val k = NetKeep(dir, { it.run() }, { lost }, free = { free }, pause = {})
        k.add(listOf(n to f))
        assertEquals(NetKeep.State(1, 0, false, NetKeep.Stuck.AWAY), k.state.value)
        val part = dir.listFiles()!!.single { it.name.endsWith(".part") }
        assertEquals(512 * 1024L, part.length())
        val from = ArrayList<Long>()
        val back = object : NetFs by fs { override fun read(path: String, pos: Long, buf: ByteArray, off: Int, len: Int): Int { from += pos; return fs.read(path, pos, buf, off, len) } }
        val k2 = NetKeep(dir, { it.run() }, { back }, free = { free }, pause = {})
        k2.go()
        assertEquals(512 * 1024L, from.first())
        assertArrayEquals(fs.files.getValue(f.path).bytes, k2.file(n)!!.readBytes())
    }

    @Test fun aFullPhoneAndAServerThatIsAwayAreSaid() {
        val l = (1..2).map(::song)
        there = false
        val k = keep(); k.add(l)
        assertEquals(NetKeep.State(2, 0, false, NetKeep.Stuck.AWAY), k.state.value)
        there = true; free = 1000
        k.go()
        assertEquals(NetKeep.Stuck.FULL, k.state.value.stuck)
        free = Long.MAX_VALUE
        k.go()
        assertEquals(NetKeep.State(2, 2), k.state.value)
    }

    /** Changed on the server: the old copy plays until the new one is here. */
    @Test fun aChangedSongIsFetchedAgain() {
        val (n, f) = song(1)
        val k = keep(); k.add(listOf(n to f))
        there = false
        val (_, f2) = song(1, 900_000, modified = 9)
        k.scanned("0a1b2c3d", NetIndex(listOf(f2.copy(title = "New"))))
        assertEquals(f.size, k.file(n)!!.length()); assertTrue(k.has(n))
        there = true; k.go()
        assertEquals(f2.size, k.file(n)!!.length()); assertEquals("New", k.entry(n)!!.title)
        assertEquals(1, dir.listFiles()!!.count { "-" in it.name })
    }

    @Test fun aSongTheServerDroppedStaysOnlyWhenItIsHere() {
        val (a, fa) = song(1); val (b, fb) = song(2)
        fs.files.remove(fb.path)
        val k = keep(); k.add(listOf(a to fa, b to fb))
        assertEquals(NetKeep.State(2, 1), k.state.value.copy(stuck = null))
        k.scanned("0a1b2c3d", NetIndex())
        assertTrue(k.wanted(a)); assertFalse(k.wanted(b))
        assertEquals(listOf(fa), k.gone("0a1b2c3d", NetIndex()))
        assertEquals(NetKeep.State(1, 1), k.state.value)
    }

    @Test fun theListOfAServerRemembersTheWordsBesideASong() {
        val i = NetIndex(listOf(song(1).second.copy(lrc = "M/1.lrc", title = "T", tagged = true)))
        val f = File(dir, "index.json")
        NetIndex.save(f, i)
        assertEquals(i.files, NetIndex.load(f).files)
    }
}
