package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.TAG_DESK_HEAD
import com.oneuibook.siren.next.browse.TAG_TABLE_NAMES
import java.awt.EventQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** An album by two, on the PC's page: the head names both and the songs of the two have no artists' column (user 12-26, "아티스트 둘인데 하나만 뜨넹"). */
class PcAlbumArtistsTest : PcWindowRig() {
    private fun by(vararg names: String) = names.joinToString(",", "[", "]") { """{"name":"$it","id":"$it","uri":"spotify:artist:$it"}""" }
    override val answers: Map<String, String> by lazy {
        fun song(n: Int, by: String) = """{"type":"track","id":"s$n","uri":"spotify:track:s$n","name":"Song $n","track_number":$n,"duration_ms":201000,"artists":$by}"""
        fun album(id: String, vararg songs: String) = "/albums/$id" to """{"type":"album","id":"$id","uri":"spotify:album:$id","name":"ポップス","release_date":"2023-11-15","artists":${by("Jeremy Quartus", "n-buna")},
            "tracks":{"items":[${songs.joinToString()}],"total":${songs.size},"next":null}}"""
        super.answers + mapOf(album("two", song(1, by("Jeremy Quartus", "n-buna")), song(2, by("n-buna", "Jeremy Quartus"))),
            album("guest", song(1, by("Jeremy Quartus", "n-buna")), song(2, by("Jeremy Quartus", "n-buna", "Someone"))))
    }

    private fun open(id: String) {
        EventQueue.invokeAndWait { app.browse.open(Route.Detail(BrowseItem("album", id, "spotify:album:$id", "ポップス"))) }
        shot("album_by_$id", 2f)
    }
    private fun inHead(words: String) = find(TAG_DESK_HEAD).let { h -> findAll(words = words).count { h.contains(it.center) } }
    private fun column() = find(TAG_TABLE_NAMES).let { h -> findAll(words = "아티스트").count { h.contains(it.center) } }

    @Test fun `the head names both artists`() {
        signIn()
        open("two")
        assertEquals(1, inHead("Jeremy Quartus, n-buna"))
        assertEquals("the songs are all theirs", 0, column())
        open("guest")
        assertEquals(1, inHead("Jeremy Quartus, n-buna"))
        assertEquals("a guest's song", 1, column())
    }

    /** Which of the two is asked in a menu beside the press; the picked one's page opens. */
    @Test fun `a tap on the two names asks which`() {
        signIn()
        open("two")
        val line = find(TAG_DESK_HEAD).let { h -> findAll(words = "Jeremy Quartus, n-buna").first { h.contains(it.center) } }
        click(line.left + 10f, line.center.y)
        shot("album_by_menu")
        assertNull("not before one is picked", app.browse.stack().lastOrNull() as? Route.Artist)
        val row = find(words = "n-buna")
        assertTrue("beside the press: $row of $line", row.left - line.left < 200f && kotlin.math.abs(row.top - line.bottom) < 200f)
        click(row.center.x, row.center.y)
        shot("album_by_picked", 0.5f)
        assertEquals("n-buna" to "n-buna", (app.browse.stack().lastOrNull() as? Route.Artist)?.item?.let { it.id to it.title })
    }
}
