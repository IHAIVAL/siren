package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.TAG_ALBUM_ROW
import com.oneuibook.siren.next.browse.TAG_SONG_ALBUM
import com.oneuibook.siren.next.browse.TAG_SONG_LENGTH
import com.oneuibook.siren.next.browse.Tab
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The album's name and the length in the song rows beside the tablet's library column (user card 2026-12-27 10:32 KST "곡 표"):
 * the liked songs and a playlist have both where they have the room, an album's page the length alone, and nothing else has any.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1000dp-night-mdpi")
class SongColsShellTest : SidewaysPages() {
    private fun texts(tag: String) = nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
        .map { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString("") { it.text } to placed(n) }
    private fun songs(what: String, album: Boolean, length: Boolean) {
        val a = texts(TAG_SONG_ALBUM); val l = texts(TAG_SONG_LENGTH)
        assertEquals("$what: the album's name $a", album, a.isNotEmpty()); assertEquals("$what: the length $l", length, l.isNotEmpty())
        // (each is a column: under one another in all the rows, whether they are liked or not)
        assertTrue("$what: $a", a.all { it.first.startsWith("Album ") } && a.map { it.second.l }.distinct().size <= 1)
        assertTrue("$what: $l", l.all { it.first == "3:21" } && l.map { it.second.r }.distinct().size <= 1)
    }

    @Test fun whereTheyAre() {
        begin()
        device("tablet", 1400f, 876f); resize(1400f, 876f)
        fun liked() { while (m.stack().isNotEmpty()) m.back(); m.open(Route.Listing("좋아요 표시한 곡", "liked")); settle(2000) }
        at(1f); liked(); songs("liked songs, 583dp", album = true, length = true)
        at(0f); songs("1136dp", album = true, length = true)
        at(1f); motion.run(motion.lyrics, 1f); settle(1600); songs("389dp, the lyrics open", album = false, length = false)
        motion.run(motion.lyrics, 0f); settle(1600)
        // (a window so low that the player's own place is a third of it, and the page beside it has two columns)
        at(0f); device("tablet", 1400f, 780f); resize(1400f, 780f)
        openList(); at(0f); songs("a playlist beside its cover", album = true, length = true)
        // (beside the player its rows are too narrow for the album's name; the length goes there with them, no step at either end)
        fun end() = texts(TAG_SONG_LENGTH).first().second.r
        val way = arrayListOf(end())
        motion.run(motion.open, 1f); repeat(130) { frame(); way += end() }; settle(600); way += end()
        assertTrue("the length on the way: $way", way.zipWithNext().all { (a, b) -> b <= a + 0.6f && a - b < 40f } && way.first() - way.last() > 200f)
        songs("a playlist, 667dp", album = false, length = true)
        at(0f); device("tablet", 1400f, 876f); resize(1400f, 876f)
        at(1f); settle(600); songs("a playlist under its cover, 583dp", album = true, length = true)
        // (the user's own window: beside the player its lists keep the album's name)
        at(0f); device("tablet", 1244.4f, 778.7f); resize(1244.4f, 744.5f)
        at(1f); liked(); songs("liked songs in the Tab S10+'s window, 555dp", album = true, length = true)
        at(0f); device("tablet", 1400f, 876f); resize(1400f, 876f)
        openAlbum(); at(0f)
        assertTrue("an album's songs say how long they are", words("3:21").size > 3 && partIfMade(TAG_ALBUM_ROW) != null); songs("an album", album = false, length = false)
        while (m.stack().isNotEmpty()) m.back(); m.select(Tab.HOME); settle(1500)
        songs("home's cards", album = false, length = false)
        // (as they were on the folds and on the tablet upright)
        resize(876f, 1400f); at(0f); liked(); songs("the tablet upright", album = false, length = false)
        device("fold_ultra", 823f, 707f); resize(823f, 707f); liked(); songs("a fold", album = false, length = false)
        done()
    }
}
