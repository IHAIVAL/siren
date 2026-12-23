package com.oneuibook.siren.next.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.ItemMenu
import com.oneuibook.siren.next.browse.MyMotionAsk
import com.oneuibook.siren.next.browse.ShareLines
import com.oneuibook.siren.next.browse.SharePick
import com.oneuibook.siren.next.browse.TAG_SHEET_HEAD
import com.oneuibook.siren.next.browse.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * Every sheet the app shell opens over the pages, with the one [com.oneuibook.siren.next.browse.Sheet] under them all
 * (docs/SMALL_MOTION_PLAN.md 3): it comes, a flick on its head puts it away, it comes again, its rows scroll and Back
 * closes it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class SmallMotionSheetsTest : SmallMotionRig() {
    private fun head(): Pair<Float, Float>? = nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_SHEET_HEAD }?.let {
        (it.positionInRoot.x + it.size.width / 2f) / dd to (it.positionInRoot.y + it.size.height / 2f) / dd }
    /** The lines under the sheet's head with their tops, dp. */
    private fun rows(): Map<String, Float> {
        val y = head()!!.second + 30f
        return nodes().mapNotNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text?.let { it to n.positionInRoot.y / dd } }.filter { it.second > y }.toMap()
    }

    @Test fun everySheet() {
        start()
        at(0f); app.browse.select(Tab.HOME); settle(900)
        val menu = app.browse.menu
        val song = BrowseItem("track", "s1", "spotify:track:s1", "Supernova Love", subtitle = "IVE", albumUri = "spotify:album:a1", artistUri = "spotify:artist:r1")
        val t = app.store.value.track!!
        val sheets = listOf<Pair<String, () -> Unit>>(
            "a song's menu" to { menu.open(song) },
            "to a playlist" to { menu.picking = song },
            "to a shared playlist" to { menu.sharing = SharePick(listOf(song), "Supernova Love", null) },
            "the queue as a playlist" to { menu.savingQueue = "Queue" to listOf("spotify:track:s1") },
            "a stand-in" to { menu.ask(ItemMenu.Ask("Title", "Artist", null, "Yes", "No") {}) },
            "lyrics link" to { app.linking = t },
            "lyrics info" to { app.lyricsInfo = t },
            "lyrics edit" to { app.editing = t },
            "lyrics to share" to { app.sharing = ShareLines(t, List(12) { i -> "Line $i of the song" }, 3) },
            "my moving cover" to { app.myMotionAsk = MyMotionAsk(t, t.artist, t.album, t.artUrl) },
        )
        for ((name, open) in sheets) {
            assertNull(name, head())
            open(); settle(900)
            val y = head(); assertNotNull(name, y)
            down(y!!); frame(2); move(0f, 60f, 6); up(); settle(700)
            assertNull("$name: a flick closes it", head())
            open(); settle(900)
            assertEquals("$name: again", y.second, head()!!.second, 0.5f)
            // pulled a little and let go it is back, and takes its rows with it
            down(head()!!); move(0f, 50f, 30); frame(15); up(); settle(700)
            assertEquals("$name: back in its place", y.second, head()!!.second, 0.5f)
            back(); assertNull("$name: Back", head())
        }
        // on its side: the rows are more than the room, and scroll under a head that stays
        resize(960f, 391f)
        var scrolled = 0
        for ((name, open) in sheets) {
            open(); settle(900)
            val y = head(); assertNotNull(name, y)
            val before = rows()
            down(y!!.first to 360f); move(0f, -110f, 14); frame(12); up(); settle(500)
            assertEquals("$name: the head stays", y.second, head()!!.second, 0.5f)
            val after = rows()
            if (before.any { (k, v) -> after[k]?.let { abs(it - v) > 20f } == true || (k !in after) }) scrolled++
            back(); assertNull("$name: Back", head())
        }
        assertTrue("$scrolled of them scrolled", scrolled >= 2)
    }
}
