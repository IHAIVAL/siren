package com.oneuibook.siren.next.share

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.local.LocalSong
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What is said of the user's own song file beside the pictures to share (docs/SHARE_SOUND_PLAN.md 3). */
class ShareOwnTest {
    private val song = LocalSong(7, "content://media/7", "Paper Moon", "Made Up Band", "Songs", 1, 200_000, 0, 1, 1, "lalbum:1")

    private class Files(var bytes: ByteArray?, var barred: ShareFiles.Barred? = null) : ShareFiles {
        override fun barred(song: LocalSong) = barred
        override fun sound(song: LocalSong): ShareFiles.Sounding = throw IOException("gone")
        override fun bytes(song: LocalSong): SongBytes {
            val b = bytes ?: throw IOException("gone")
            return object : SongBytes {
                override val size = b.size.toLong()
                override fun read(at: Long, n: Int) = b.copyOfRange(at.toInt(), minOf(b.size.toLong(), at + n).toInt())
                override fun close() {}
            }
        }
    }

    @Test fun `a file that can't be read is said for as long as nothing else is asked`() = runBlocking {
        val files = Files(null)
        val own = ShareOwn(song, -1)
        own.look(files)
        assertNull("nobody asked for it", own.noFile)
        own.sent = true
        own.look(files)
        assertFalse("still to be sent", own.sent)
        assertEquals(R.string.share_file_none, own.noFile)
        // (its box went off, and it is looked at again for that)
        own.look(files)
        assertEquals("said for a moment only", R.string.share_file_none, own.noFile)
        // there after all
        files.bytes = "fLaC".toByteArray() + ByteArray(60)
        own.sent = true
        own.look(files)
        assertTrue(own.sent)
        assertNull(own.noFile)
        assertEquals("Made Up Band - Paper Moon.flac" to 64L, own.note!!.name to own.note!!.size)
    }

    @Test fun `a server's song says why it can't be had now`() = runBlocking {
        val files = Files(null, ShareFiles.Barred.WIFI)
        val own = ShareOwn(song, -1)
        own.sent = true
        own.look(files); own.look(files)
        assertFalse(own.sent)
        assertEquals(R.string.share_file_wifi, own.noFile)
        files.barred = ShareFiles.Barred.AWAY
        own.sent = true
        own.look(files)
        assertEquals(R.string.net_away, own.noFile)
    }

    @Test fun `a file of no known kind has no box`() = runBlocking {
        val own = ShareOwn(song, -1)
        own.look(Files(ByteArray(64)))
        assertTrue(own.odd)
        assertNull(own.note)
    }

    @Test fun `only a file this device can read is offered`() {
        fun file(s: LocalSong) = com.oneuibook.siren.next.browse.ShareJob(s.title, s.artist, null, file = s).file
        assertEquals(song, file(song))
        val server = LocalSong(7, "", "Paper Moon", "Made Up Band", "Songs", 1, 200_000, 0, 1, 1, "lalbum:1", net = "s1.k")
        assertEquals(server, file(server))
        assertNull("its file is on the other device", file(LocalSong(7, "", "Paper Moon", "Made Up Band", "Songs", 1, 200_000, 0, 1, 1, "lalbum:1", net = "link.d1.k")))
    }
}
