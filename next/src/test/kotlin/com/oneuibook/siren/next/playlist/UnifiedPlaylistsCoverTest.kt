package com.oneuibook.siren.next.playlist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

/** A shared playlist's chosen cover (b83 item 9): a photo, a song's picture, or the first song's again. */
@RunWith(RobolectricTestRunner::class)
class UnifiedPlaylistsCoverTest {
    private lateinit var dir: File

    private fun sp(id: String, art: String = "https://i.scdn.co/image/$id") =
        UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_SPOTIFY, id, "spotify:track:$id", "T$id", "A", art = art)

    @Before fun setUp() {
        dir = File(RuntimeEnvironment.getApplication().filesDir, "upl_cover").also { it.deleteRecursively(); it.mkdirs() }
    }

    private fun store() = UnifiedPlaylists(dir, { "Liked" })

    private fun photo(s: UnifiedPlaylists, id: String): File = s.coverFile(id).also { it.parentFile!!.mkdirs(); it.writeBytes(byteArrayOf(1, 2, 3)) }

    @Test fun withoutAChoiceTheFirstSongsPictureIsTheCover() {
        val s = store()
        val p = s.create("Mix", "")!!
        s.addEntries(p.id, listOf(sp("1", art = ""), sp("2"), sp("3")))
        assertEquals("https://i.scdn.co/image/2", s.get(p.id)!!.coverArt())
        assertEquals("", s.get(p.id)!!.cover)
    }

    @Test fun aSongsPictureCanBeChosenAndKeptAcrossARestart() {
        val s = store()
        val p = s.create("Mix", "")!!
        s.addEntries(p.id, listOf(sp("1"), sp("2"), sp("1")))
        assertEquals(listOf("https://i.scdn.co/image/1", "https://i.scdn.co/image/2"), s.get(p.id)!!.songCovers())
        assertTrue(s.setCover(p.id, "https://i.scdn.co/image/2"))
        assertEquals("https://i.scdn.co/image/2", store().get(p.id)!!.coverArt())
    }

    @Test fun onlyTheSongsPicturesCanBeChosen() {
        val s = store()
        val p = s.create("Mix", "")!!
        s.addEntries(p.id, listOf(sp("1")))
        assertFalse(s.setCover(p.id, "https://example.com/other.jpg"))
        assertFalse(s.setCover(p.id, "file:///data/somewhere/else.jpg"))
        assertFalse(s.setCover("upl_none", "https://i.scdn.co/image/1"))
        assertEquals("", s.get(p.id)!!.cover)
    }

    @Test fun aPhotoIsTheCoverAndItsKeyChangesWithEachPhoto() {
        val s = store()
        val p = s.create("Mix", "")!!
        s.addEntries(p.id, listOf(sp("1")))
        assertFalse("no file yet", s.coverFromFile(p.id))
        photo(s, p.id)
        assertTrue(s.coverFromFile(p.id, 100))
        val first = s.get(p.id)!!.coverArt()
        assertEquals("file://" + s.coverFile(p.id).absolutePath + "?v=100", first)
        assertTrue(s.coverFromFile(p.id, 200))
        assertNotEquals(first, s.get(p.id)!!.coverArt())
        assertEquals("kept across a restart", s.get(p.id)!!.cover, store().get(p.id)!!.cover)
    }

    @Test fun backToTheAutoCoverDeletesThePhoto() {
        val s = store()
        val p = s.create("Mix", "")!!
        s.addEntries(p.id, listOf(sp("1")))
        photo(s, p.id)
        s.coverFromFile(p.id)
        assertTrue(s.setCover(p.id, ""))
        assertFalse(s.coverFile(p.id).exists())
        assertEquals("https://i.scdn.co/image/1", s.get(p.id)!!.coverArt())
    }

    @Test fun choosingASongsPictureDeletesThePhoto() {
        val s = store()
        val p = s.create("Mix", "")!!
        s.addEntries(p.id, listOf(sp("1")))
        photo(s, p.id)
        s.coverFromFile(p.id)
        s.setCover(p.id, "https://i.scdn.co/image/1")
        assertFalse(s.coverFile(p.id).exists())
    }

    @Test fun deletingThePlaylistDeletesItsPhoto() {
        val s = store()
        val p = s.create("Mix", "")!!
        photo(s, p.id)
        s.coverFromFile(p.id)
        assertTrue(s.delete(p.id))
        assertFalse(s.coverFile(p.id).exists())
    }

    @Test fun aGonePhotoFallsBackToTheFirstSongAfterARestart() {
        val s = store()
        val p = s.create("Mix", "")!!
        s.addEntries(p.id, listOf(sp("1")))
        photo(s, p.id)
        s.coverFromFile(p.id)
        s.coverFile(p.id).delete()
        assertEquals("https://i.scdn.co/image/1", store().get(p.id)!!.coverArt())
    }

    @Test fun aPhoneAlbumsOwnCoverChosenFromTheSongsStays() {
        val s = store()
        val p = s.create("Mix", "")!!
        val key = "file://" + File(dir, "covers/123.jpg").absolutePath + "?v=5"
        s.addEntries(p.id, listOf(UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_LOCAL, "9", "content://media/external/audio/media/9", "F", "B", art = key)))
        assertTrue(s.setCover(p.id, key))
        assertEquals(key, store().get(p.id)!!.coverArt())
    }

    @Test fun anOldFileWithoutACoverReadsAsBefore() {
        File(dir, UnifiedPlaylists.FILE_NAME).writeText("""[{"id":"upl_a","name":"Old","desc":"","tracks":[{"source":"spotify","id":"1","uri":"spotify:track:1","art":"https://x/1"}]}]""")
        val p = store().get("upl_a")!!
        assertEquals("", p.cover)
        assertEquals("https://x/1", p.coverArt())
    }
}
