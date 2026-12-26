package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.LocalPages
import com.oneuibook.siren.next.browse.UnifiedPages
import com.oneuibook.siren.next.desktop.design.Roll
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.clock
import com.oneuibook.siren.next.desktop.screens.library.Keeps
import com.oneuibook.siren.next.desktop.screens.pc.foldersOf
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The numbers of the PC's own parts (docs/PC_FOUNDATION_PLAN.md 4.4-4.6). */
class PcDesignTest {
    @Test fun `cards fill a shelf's width and are neither huge nor tiny`() {
        for (room in 440..2400) {
            val n = Sizes.cards(room.toFloat())
            val card = Sizes.card(room.toFloat())
            val all = n * card + (n - 1) * Sizes.CARD_GAP
            assertTrue("$room: $n of $card", card in 134f..Sizes.CARD_MAX && all <= room + 0.01f)
            // (the row ends at the page's side, but for the widest cards)
            assertTrue("$room: $all", all >= room - 0.5f || card == Sizes.CARD_MAX)
        }
        assertEquals(5, Sizes.cards(976f))
    }

    @Test fun `a time is written as a song's length is`() {
        assertEquals(listOf("0:00", "0:08", "3:21", "10:05", "1:00:00", "0:00"), listOf(0L, 8_000, 201_200, 604_700, 3_600_000, -5).map(::clock))
    }

    @Test fun `the wheel's way is the same on a fast screen and a slow one, and short`() {
        fun left(frame: Float, ms: Int): Float { var l = 1f; repeat((ms / frame).toInt()) { l -= l * Roll.part(frame) }; return l }
        assertEquals(left(8f, 160), left(16f, 160), 0.001f)
        assertEquals(left(16f, 160), left(32f, 160), 0.001f)
        assertTrue("half of it at once", left(16f, 32) < 0.5f)
        assertTrue("at rest soon", left(16f, 240) < 0.01f)
    }

    @Test fun `what is dropped on the window is its folders`() {
        val dir = Files.createTempDirectory("siren").toFile()
        try {
            val album = File(dir, "album").apply { mkdirs() }
            val other = File(dir, "other").apply { mkdirs() }
            val files = listOf("01.FLAC", "02.mp3", "cover.jpg", "notes.txt").map { File(album, it).apply { writeText("x") } }
            assertEquals(listOf(album.path, other.path), foldersOf(files + other))
            // (a picture or a text by itself is no music)
            assertEquals(emptyList<String>(), foldersOf(files.drop(2)))
        } finally { dir.deleteRecursively() }
    }

    @Test fun `the library's places are the shown music's own`() {
        assertEquals(UnifiedPages.KIND + "albums", Keeps.of(BrowseMode.UNIFIED, Keeps.ALBUMS))
        assertEquals(LocalPages.ALBUMS, Keeps.of(BrowseMode.LOCAL, Keeps.ALBUMS))
        assertEquals(UnifiedPages.LIKED, Keeps.of(BrowseMode.LOCAL, Keeps.LIKED))
        for (mode in BrowseMode.entries) assertEquals("$mode", 4, listOf(Keeps.LIKED, Keeps.PLAYLISTS, Keeps.ALBUMS, Keeps.ARTISTS).map { Keeps.of(mode, it) }.toSet().size)
    }
}
