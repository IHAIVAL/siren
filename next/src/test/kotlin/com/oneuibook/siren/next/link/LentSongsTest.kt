package com.oneuibook.siren.next.link

import com.oneuibook.siren.next.local.LocalSong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.concurrent.Executor

/** The songs of the user's other devices that play here from the files there, over a restart (docs/SIREN_LINK_PLAN.md L4). */
@RunWith(RobolectricTestRunner::class)
class LentSongsTest {
    @get:Rule val tmp = TemporaryFolder()
    private val later = ArrayDeque<Runnable>()
    private val file by lazy { File(tmp.root, LentSongs.FILE) }
    private fun songs() = LentSongs(file, Executor { later += it })
    private fun work() { while (later.isNotEmpty()) later.removeFirst().run() }
    private fun song(n: Int, device: String = "abcdefghij") = LocalSong.lent("net.link.$device.$n", "노래 $n", "가수", "앨범", 200_000L + n, "a$n")!!

    @Test fun `they are known again after a restart, with the name of their device`() {
        songs().run { add(song(1), "내 탭"); add(song(2, "klmnopqrst"), null); assertEquals(2, later.size) }
        work()
        val l = songs()
        val s = l.song(song(1).trackId.value)!!
        assertEquals(listOf("노래 1", "가수", "앨범", 200_001L, "a1", "abcdefghij"), listOf(s.title, s.artist, s.album, s.durationMs, s.art, s.lender))
        assertFalse("no file of this device", s.own)
        assertEquals("내 탭", l.nameOf("abcdefghij"))
        assertNotNull(l.song(song(2, "klmnopqrst").trackId.value))
        assertNull(l.nameOf("klmnopqrst"))
        assertNull("the phone's own song is none", l.song("local:1"))
    }

    @Test fun `the oldest go first, and a song played again is not old`() {
        val l = songs()
        for (n in 1..LentSongs.MOST) l.add(song(n), "내 탭")
        l.add(song(1), "내 탭"); l.add(song(0), "내 탭")
        assertNull(l.song(song(2).trackId.value))
        assertTrue(listOf(0, 1, 3).all { l.song(song(it).trackId.value) != null })
    }

    @Test fun `a file that says nothing is an empty list`() {
        file.writeText("{")
        assertNull(songs().song(song(1).trackId.value))
    }
}
