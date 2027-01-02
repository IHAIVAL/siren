package com.oneuibook.siren.next.local

import android.content.Context
import android.database.MatrixCursor
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.concurrent.Executor

/** 내 기기 음악's library: the old LocalMusic rules for reading, grouping, sorting and searching the songs. */
@RunWith(RobolectricTestRunner::class)
class LocalLibraryTest {
    private val app = RuntimeEnvironment.getApplication() as Context
    private val prefs = app.getSharedPreferences("local_lib_test", Context.MODE_PRIVATE)

    private fun rows(vararg r: Array<Any?>) = MatrixCursor(PhoneLibrary.COLUMNS).apply { r.forEach { addRow(it) } }

    // id, title, artist, album, album id, duration, added, track (disc × 1000 + track), album artist
    private fun library() = rows(
        arrayOf(1L, "Bravo", "Zed", "Best (Disc 1)", 10L, 200_000L, 300L, 2, "Zed"),
        arrayOf(2L, "Alpha", "Zed", "Best (Disc 1)", 10L, 100_000L, 300L, 1, "Zed"),
        arrayOf(3L, "Charlie", "Zed", "Best (Disc 2)", 11L, 150_000L, 200L, 1, "Zed"),
        arrayOf(4L, "Solo", "<unknown>", "Other", 12L, 90_000L, 100L, null, null),
    )

    @Test fun discMarkers() {
        assertEquals("Best" to 2, LocalLibrary.splitDisc("Best (Disc 2)"))
        assertEquals("Best" to 1, LocalLibrary.splitDisc("Best - CD1"))
        assertEquals("앨범" to 2, LocalLibrary.splitDisc("앨범 디스크 2"))
        assertEquals("Best" to 3, LocalLibrary.splitDisc("Best [Disc III]"))
        assertNull(LocalLibrary.splitDisc("Best"))
        assertNull(LocalLibrary.splitDisc("Disc 1"))   // nothing left of the name
    }

    @Test fun discsOfAnAlbumShareOneKeyWhenMerging() {
        val merged = PhoneLibrary.read(library(), "Unknown", merge = true)
        assertEquals(merged[0].albumKey, merged[2].albumKey)
        assertTrue(merged[0].albumKey.startsWith("lalbumx:"))
        assertEquals("Best", merged[0].albumGroup)
        assertEquals(1, merged[0].disc); assertEquals(2, merged[2].disc)
        assertEquals("lalbum:12", merged[3].albumKey)
        val apart = PhoneLibrary.read(library(), "Unknown", merge = false)
        assertEquals("lalbum:10", apart[0].albumKey); assertEquals("lalbum:11", apart[2].albumKey)
    }

    @Test fun rowsBecomeSongs() {
        val l = PhoneLibrary.read(library(), "Unknown", merge = true)
        assertEquals("local:1", l[0].trackId.value)
        assertEquals(2, l[0].trackNo)
        assertEquals("Unknown", l[3].artist)   // MediaStore's "<unknown>"
        assertEquals(0, l[3].trackNo)
        assertTrue(l[0].uri.endsWith("/1"))
    }

    @Test fun trackNumberCarriesTheDisc() {
        val l = PhoneLibrary.read(rows(arrayOf(9L, "T", "A", "Al", 5L, 1L, 1L, 2007, null)), "?", merge = true)
        assertEquals(2, l[0].disc); assertEquals(7, l[0].trackNo)
    }

    @Test fun oneArtKeyPerAlbumFromItsFirstSong() {
        val l = PhoneLibrary.withArt(PhoneLibrary.read(library(), "?", merge = true))
        // (the album's representative: disc 1, track 1 = song 2, whose MediaStore album is 10)
        assertTrue(l[0].art.startsWith("content://media/external/audio/albums/10#song="))
        assertTrue(l[0].art.endsWith("/2"))
        assertEquals(l[0].art, l[2].art)
        val own = PhoneLibrary.withArt(l) { if (it == l[3].albumKey) "file:///covers/12.jpg?v=1" else null }
        assertEquals("file:///covers/12.jpg?v=1", own[3].art)
    }

    @Test fun albumInTrackOrderAndTheOtherSorts() {
        val l = PhoneLibrary.read(library(), "?", merge = true)
        val album = l.filter { it.albumKey == l[0].albumKey }
        assertEquals(listOf("Alpha", "Bravo", "Charlie"), LocalLibrary.sorted(album, "track").map { it.title })
        assertEquals(listOf("Alpha", "Bravo", "Charlie", "Solo"), LocalLibrary.sorted(l, "title").map { it.title })
        assertEquals(listOf("Solo", "Alpha", "Charlie", "Bravo"), LocalLibrary.sorted(l, "duration").map { it.title })
        assertEquals("Solo", LocalLibrary.sorted(l, "added").last().title)
    }

    @Test fun searchLooksInTitleArtistAndAlbum() {
        val l = PhoneLibrary.read(library(), "?", merge = true)
        assertEquals(listOf("Alpha"), LocalLibrary.search(l, "alp").map { it.title })
        assertEquals(3, LocalLibrary.search(l, "ZED").size)
        assertEquals(listOf("Solo"), LocalLibrary.search(l, "other").map { it.title })
        assertTrue(LocalLibrary.search(l, "nothing").isEmpty())
    }

    @Test fun groupsAsItems() {
        val l = PhoneLibrary.withArt(PhoneLibrary.read(library(), "?", merge = true))
        val albums = LocalLibrary.group(l, true)
        assertEquals(2, albums.size)
        val best = LocalLibrary.groupItem(albums.keys.first(), albums.values.first(), album = true)
        assertEquals(LocalLibrary.TYPE_ALBUM, best.type); assertEquals("Best", best.title); assertEquals(3, best.count)
        val artist = LocalLibrary.group(l, false).entries.first()
        assertEquals(LocalLibrary.TYPE_ARTIST, LocalLibrary.groupItem(artist.key, artist.value, album = false).type)
        val song = LocalLibrary.item(l[0])
        assertEquals(LocalLibrary.TYPE_TRACK, song.type); assertEquals("local:1", song.id)
        assertTrue(LocalLibrary.isLocal(song)); assertTrue(LocalLibrary.isAlbumKey(best.uri))
    }

    @Test fun nothingIsReadWithoutThePermission() {
        var asked = 0
        val lib = PhoneLibrary(app, Executor { it.run() }, prefs, rows = { asked++; library() }, permitted = { false })
        lib.load()
        assertEquals(0, asked)
        assertFalse(lib.state.value.permitted); assertFalse(lib.state.value.loaded)
    }

    @Test fun loadsOnceAndReloadsWhenAsked() {
        var asked = 0
        val lib = PhoneLibrary(app, Executor { it.run() }, prefs, rows = { asked++; library() }, permitted = { true })
        var done = 0
        lib.load { done++ }
        assertTrue(lib.state.value.loaded); assertEquals(4, lib.songs.size); assertEquals(1, done)
        assertTrue(lib.songs.all { it.art.isNotEmpty() })
        lib.reload()
        assertEquals(2, asked)
        assertEquals(3, lib.tracksFor(lib.songs[0].albumKey).size)
        assertEquals(3, lib.tracksFor(lib.songs[0].artistKey).size)
    }

    /** The search set 01-02: "밤편지 아이유" and "밤 양갱" found nothing, and "Lemon" put a newer Lemon Tree first. */
    @Test fun aSongIsFoundHoweverItsNameIsTyped() {
        fun song(title: String, artist: String, album: String = "LP") = LocalSong(title.hashCode().toLong(), title, title, artist, album, 1, 200_000, 5, 0, 1, "lalbum:1")
        // (the newest first)
        val l = listOf(song("Lemon Tree", "Fool's Garden"), song("Heart", "B", "Lemonade"), song("밤양갱", "비비"), song("밤편지", "아이유"), song("Lemon", "米津玄師"), song("Hotel (Live)", "Eagles"), song("I AM", "IVE"))
        fun find(q: String) = LocalLibrary.search(l, q).map { it.title }
        for (q in listOf("밤편지 아이유", "아이유 밤편지", "밤 편지", "밤 편지 아이유")) assertEquals(q, listOf("밤편지"), find(q))
        assertEquals(listOf("밤양갱"), find("밤 양갱"))
        assertEquals("the title itself, its start, then an album just as typed", listOf("Lemon", "Lemon Tree", "Heart"), find("lemon"))
        assertEquals("a name before letters inside a word", listOf("I AM", "Hotel (Live)"), find("ive"))
        assertEquals("inside a word, as before", listOf("Heart"), find("art"))
        assertTrue("every word is needed", find("밤편지 비비").isEmpty())
    }

    /** Search speed plan R10: a search waits on its own thread, and only for a caller that still wants it. */
    @Test fun onlyTheLatestTermIsLookedFor() {
        val queue = ArrayDeque<Runnable>()
        val lib = PhoneLibrary(app, Executor { it.run() }, prefs, rows = { library() }, permitted = { true }, finder = { queue += it })
        lib.load()
        val l = lib.songs
        val here = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined)
        val got = ArrayList<String>()
        fun ask(q: String) = here.launch { lib.find(l, q).also { got += q } }
        val typed = l[0].title.lowercase()
        val older = ask(typed.take(1))
        older.cancel()
        ask(typed)
        assertEquals("not on the caller's thread", emptyList<String>(), got)
        while (queue.isNotEmpty()) queue.removeFirst().run()
        assertEquals(listOf(typed), got)
        assertEquals(null, lib.found(l, typed.take(1)))
        assertEquals(LocalLibrary.search(l, typed).map(LocalLibrary::item), lib.found(l, typed))
        ask(typed)
        assertTrue("found before: at once, not looked for again", queue.isEmpty() && got.size == 2)
    }

    /** Plan Q7: a song that is on the phone and on a music server is one row in the lists of every song; its album there stays whole. */
    @Test fun aSongOnBothIsShownOnce() {
        fun song(title: String, ms: Long, net: String? = null, artist: String = "A") = LocalSong(if (net == null) title.hashCode().toLong() else 0, title, title, artist, "LP", 1, ms, 5, 0, 1, if (net == null) "lalbum:1" else "lalbumn:s:1", net = net)
        val phone = listOf(song("One", 200_000), song("Short", 60_000), song("NoLength", 0))
        val l = LocalLibrary.both(phone, listOf(song("one ", 201_500, "s.1"), song("Short", 90_000, "s.2"), song("NoLength", 0, "s.3"), song("One", 200_000, "s.4", artist = "B")))
        assertEquals(listOf("s.1"), l.filter { it.twin }.map { it.net })
        assertEquals(6, LocalLibrary.shown(l).size)
        assertEquals(3, LocalLibrary.shown(l, LocalLibrary.SHOW_PHONE).size)
        assertEquals(4, LocalLibrary.shown(l, LocalLibrary.SHOW_NET).size)
        assertEquals(2, LocalLibrary.search(l, "one").size)
        assertEquals(4, com.oneuibook.siren.next.browse.LocalPages.groups(l, true).single { it.uri == "lalbumn:s:1" }.count)
        // (the phone's file is deleted: the server's one shows)
        assertTrue(LocalLibrary.both(emptyList(), l.filter { it.net != null }.map { it.copy(twin = false) }).none { it.twin })
        val only = LocalLibrary.both(phone, listOf(song("One", 200_000, "s.1")))
        assertTrue(com.oneuibook.siren.next.browse.LocalPages.groups(only, true).none { it.uri == "lalbumn:s:1" })
        assertEquals(1, com.oneuibook.siren.next.browse.LocalPages.groups(only, true, LocalLibrary.SHOW_NET).size)
    }
}
