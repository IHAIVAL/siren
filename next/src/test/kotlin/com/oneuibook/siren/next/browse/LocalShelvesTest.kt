package com.oneuibook.siren.next.browse

import android.content.Context
import android.database.MatrixCursor
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.local.PhoneLibrary
import com.oneuibook.siren.next.local.SongShelf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The phone's songs by genre and by folder (3.16.0, UNIFIED_GAPS_PLAN 3.3). */
@RunWith(RobolectricTestRunner::class)
class LocalShelvesTest {
    private val ctx = RuntimeEnvironment.getApplication()
    private var reads = 0
    private var last = 4L

    private fun lib(): PhoneLibrary {
        val rows = { MatrixCursor(PhoneLibrary.COLUMNS).apply {
            for (i in 1L..last) addRow(arrayOf<Any?>(i, "Song $i", "Artist $i", "Album $i", 10L + i, 200_000L, 100L + i, 1, "Artist $i"))
        } }
        val shelves = { reads++; MatrixCursor(arrayOf("_id", "genre", "relative_path")).apply {
            addRow(arrayOf<Any?>(1L, "J-Pop", "Music/Vaundy/"))
            addRow(arrayOf<Any?>(2L, "J-POP ", "Music/"))
            addRow(arrayOf<Any?>(3L, "Rock", "Download/Vaundy/"))
            addRow(arrayOf<Any?>(4L, "<unknown>", null))
        } }
        return PhoneLibrary(ctx, { it.run() }, ctx.getSharedPreferences("shelves", Context.MODE_PRIVATE), rows = rows, permitted = { true }, shelfRows = shelves).also { it.load() }
    }
    private fun ids(l: List<LocalSong>) = l.map { it.trackId.value }

    @Test fun aGenreWrittenTwoWaysIsOneAndTheBiggestIsFirst() {
        val l = lib()
        val songs = l.state.value.songs
        val g = LocalShelves.genres(songs, l.shelves())
        assertEquals("songs that tell none are left out", listOf(2, 1), g.map { it.songs.size })
        assertEquals("j-pop", g[0].name.lowercase())
        assertEquals("Rock", g[1].name)
        assertEquals("its list holds the same songs", ids(g[0].songs).toSet(), ids(LocalShelves.songs(songs, l.shelves(), g[0].kind)).toSet())
        assertEquals(listOf("local:3"), ids(LocalShelves.songs(songs, l.shelves(), g[1].kind)))
    }

    @Test fun twoFoldersOfOneNameAreTwo() {
        val l = lib()
        val songs = l.state.value.songs
        val f = LocalShelves.folders(songs, l.shelves())
        assertEquals(setOf("Music/Vaundy", "Download/Vaundy", "Music"), f.map { it.path }.toSet())
        assertEquals(listOf("Music", "Vaundy", "Vaundy"), f.map { it.name })
        assertEquals("only those in it, not in one inside it", listOf("local:2"), ids(LocalShelves.songs(songs, l.shelves(), f.first { it.path == "Music" }.kind)))
    }

    @Test fun theyAreReadOnceUntilTheSongsChange() {
        val l = lib()
        assertNull("not read before a page asks", l.shelvesNow())
        assertEquals(0, reads)
        val by = l.shelves()
        assertEquals(SongShelf("J-Pop", "Music/Vaundy"), by["local:1"])
        assertEquals("what the phone calls unknown is nothing", SongShelf("", ""), by["local:4"])
        assertSame(by, l.shelves())
        assertEquals(1, reads)
        last = 3
        l.load()
        assertNull(l.shelvesNow())
        l.shelves()
        assertEquals(2, reads)
    }
}
