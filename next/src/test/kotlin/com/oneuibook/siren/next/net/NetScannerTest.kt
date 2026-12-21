package com.oneuibook.siren.next.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** The two-step scan (plan 5.1): listing, tags, what a second scan keeps, moved and renamed files. */
class NetScannerTest {
    private var now = 1_000_000L
    private val tagged = ArrayList<String>()

    private fun tags(e: NetEntry): NetTags? {
        tagged += e.path
        val n = e.name.substringBeforeLast('.')
        return NetTags(title = "T:$n", artist = "Artist", album = "Album", durationMs = e.size * 10)
    }

    private fun scanner(fs: NetFs, roots: List<String> = listOf("Music")) = NetScanner(fs, roots, ::tags) { now }

    private fun server() = FakeFs().apply {
        put("Music/Artist/Album/01 - One.flac", ByteArray(100))
        put("Music/Artist/Album/02 - Two.flac", ByteArray(200))
        put("Music/Artist/Album/cover.jpg", ByteArray(10))
        put("Music/Artist/Album/notes.txt", ByteArray(5))
        put("Music/.hidden/x.mp3", ByteArray(5))
        put("Music/@eaDir/y.mp3", ByteArray(5))
        put("Other/z.mp3", ByteArray(5))
    }

    @Test fun listingFindsMusicAndCoversOnlyUnderTheRoots() {
        val i = scanner(server()).list(NetIndex())
        assertEquals(listOf("Music/Artist/Album/01 - One.flac", "Music/Artist/Album/02 - Two.flac"), i.files.map { it.path }.sorted())
        assertEquals("Music/Artist/Album/cover.jpg", i.covers["Music/Artist/Album"])
        assertTrue(i.files.none { it.tagged })
        assertEquals(now, i.scanned)
        assertEquals(now / 1000, i.files[0].added)
    }

    @Test fun tagsFillIn() {
        val sc = scanner(server())
        val i = sc.tag(sc.list(NetIndex()))
        assertTrue(i.files.all { it.tagged })
        assertEquals(setOf("T:01 - One", "T:02 - Two"), i.files.map { it.title }.toSet())
        assertEquals(2, tagged.size)
    }

    @Test fun aSecondScanReadsOnlyNewAndChangedFiles() {
        val fs = server()
        val first = scanner(fs).let { it.tag(it.list(NetIndex())) }
        tagged.clear()
        now += 60_000
        fs.put("Music/Artist/Album/03 - Three.flac", ByteArray(300))
        fs.put("Music/Artist/Album/02 - Two.flac", ByteArray(250), modified = 2000)
        val second = scanner(fs).let { it.tag(it.list(first)) }
        assertEquals(setOf("Music/Artist/Album/02 - Two.flac", "Music/Artist/Album/03 - Three.flac"), tagged.toSet())
        val two = second.files.first { it.path.endsWith("02 - Two.flac") }
        assertEquals(first.files.first { it.path.endsWith("02 - Two.flac") }.key, two.key)   // changed, same song
        assertEquals(250L, two.size)
        // (first seen: kept from the first scan)
        assertEquals(first.files.first { it.path.endsWith("One.flac") }.added, second.files.first { it.path.endsWith("One.flac") }.added)
    }

    @Test fun aMovedFileKeepsItsKey() {
        val fs = server()
        val first = scanner(fs).let { it.tag(it.list(NetIndex())) }
        val key = first.files.first { it.path.endsWith("One.flac") }.key
        fs.files["Music/Sorted/Album/01 - One.flac"] = fs.files.remove("Music/Artist/Album/01 - One.flac")!!
        tagged.clear()
        val second = scanner(fs).let { it.tag(it.list(first)) }
        val one = second.files.single { it.path.endsWith("One.flac") }
        assertEquals("Music/Sorted/Album/01 - One.flac", one.path)
        assertEquals(key, one.key)
        assertTrue(one.tagged)
        assertTrue(tagged.isEmpty())   // its tags came with it
    }

    @Test fun aRenamedFileKeepsItsKeyOnceItsTagsMatch() {
        val fs = FakeFs().apply { put("Music/a.flac", ByteArray(100)) }
        val sc1 = NetScanner(fs, listOf("Music"), { NetTags("Song", "Artist", "Album", durationMs = 1000) }) { now }
        val first = sc1.tag(sc1.list(NetIndex()))
        fs.files["Music/b.flac"] = fs.files.remove("Music/a.flac")!!
        val sc2 = NetScanner(fs, listOf("Music"), { NetTags("Song", "Artist", "Album", durationMs = 1000) }) { now }
        val listed = sc2.list(first)
        assertNotEquals(first.files[0].key, listed.files[0].key)   // another name: not known yet
        val second = sc2.tag(listed)
        assertEquals(first.files[0].key, second.files[0].key)
        assertEquals("Music/b.flac", second.files[0].path)
    }

    @Test fun twoNewFilesNeverShareAKey() {
        val fs = FakeFs().apply { put("Music/a.flac"); put("Music/b.flac") }
        val i = scanner(fs).list(NetIndex())
        assertEquals(2, i.files.map { it.key }.toSet().size)
    }

    @Test fun aRootThatCannotBeReadFailsTheScan() {
        val fs = server().apply { down = true }
        try { scanner(fs).list(NetIndex()); fail() } catch (e: NetError) { assertEquals(NetError.UNREACHABLE, e.kind) }
    }

    @Test fun aSubFolderThatCannotBeReadIsPassedOver() {
        val fs = server().apply { unreadable += "Music/Artist" }
        val i = scanner(fs).list(NetIndex())
        assertTrue(i.files.isEmpty())
    }

    @Test fun rootsInsideRootsAreWalkedOnce() {
        val i = scanner(server(), listOf("Music", "Music/Artist")).list(NetIndex())
        assertEquals(2, i.files.size)
    }

    @Test fun aStoppedScanHandsBackWhatItHas() {
        val sc = scanner(server())
        val listed = sc.list(NetIndex())
        var n = 0
        val i = sc.tag(listed, cancel = { n++ >= 1 })
        assertEquals(1, i.files.count { it.tagged })
        assertFalse(i.files.all { it.tagged })
    }

    @Test fun progressComesInBatches() {
        val fs = FakeFs()
        repeat(60) { fs.put("Music/%02d - S.mp3".format(it)) }
        val sc = scanner(fs)
        val seen = ArrayList<Int>()
        sc.tag(sc.list(NetIndex()), batch = 25) { seen += it.files.count { f -> f.tagged } }
        assertEquals(listOf(25, 50), seen)
    }
}
