package com.oneuibook.siren.next.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Elsewhere
import com.oneuibook.siren.next.browse.ItemMenu
import com.oneuibook.siren.next.browse.MyMotionAsk
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.SharePick
import com.oneuibook.siren.next.browse.ShareLines
import com.oneuibook.siren.next.browse.TAG_SHEET_HEAD
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.state.Source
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

/** Back closes every bottom sheet as a tap beside it does, and takes nothing under it along. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class SmallMotionBackTest : SmallMotionRig() {
    private fun head(): Float? = nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_SHEET_HEAD }?.let { (it.positionInRoot.y + it.size.height / 2f) / dd }
    /** Where the sheet's head is on each frame until it is gone. */
    private fun way(close: () -> Unit): List<Float> { close(); val all = ArrayList<Float>(); while (all.size < 60) { frame(); all += head() ?: break }; return all }

    @Test fun everySheet() {
        start()
        at(0f); app.browse.select(Tab.HOME); settle(900)
        val m = app.browse; val menu = m.menu
        val song = BrowseItem("track", "s1", "spotify:track:s1", "Supernova Love", subtitle = "IVE", albumUri = "spotify:album:a1", artistUri = "spotify:artist:r1")
        val t = app.store.value.track!!
        m.elsewhere = object : Elsewhere {
            override fun sources(it: BrowseItem) = listOf(Source.YTM)
            override fun onPhone(it: BrowseItem) = false
            override fun find(it: BrowseItem, on: Source): String? = null
            override fun isFound(it: BrowseItem, on: Source) = false
            override fun reject(it: BrowseItem, on: Source) {}
        }
        m.open(Route.Shared(null)); settle(900)
        val depth = m.stack().size
        val answers = ArrayList<Boolean>()
        val sheets = listOf<Pair<String, () -> Unit>>(
            "a song's menu" to { menu.open(song) },
            "from another source" to { menu.elsewhere = song },
            "to a playlist" to { menu.picking = song },
            "to a shared playlist" to { menu.sharing = SharePick(listOf(song), "Supernova Love", null) },
            "the queue as a playlist" to { menu.savingQueue = "Queue" to listOf("spotify:track:s1") },
            "a stand-in" to { menu.ask(ItemMenu.Ask("Title", "Artist", null, "Yes", "No") { answers += it }) },
            "a page's own" to { press(textAt(str(R.string.upl_create))!!) },
            "lyrics link" to { app.linking = t },
            "lyrics info" to { app.lyricsInfo = t },
            "lyrics edit" to { app.editing = t },
            "lyrics to share" to { app.sharing = ShareLines(t, List(12) { i -> "Line $i of the song" }, 3) },
            "my moving cover" to { app.myMotionAsk = MyMotionAsk(t, t.artist, t.album, t.artUrl) },
        )
        val wrong = ArrayList<String>()
        for ((name, open) in sheets) {
            assertNull(name, head())
            open(); settle(900); assertNotNull(name, head())
            val tap = way { press(195f to 40f) }
            settle(300)
            open(); settle(900); assertNotNull("$name: again", head())
            val back = way { act.onBackPressedDispatcher.onBackPressed() }
            val pages = m.stack().size
            settle(300)
            // (the tap's list begins at its up, a frame or so later in its own first step)
            val same = abs(tap.size - back.size) <= 1 && tap.zip(back).all { (a, b) -> abs(a - b) < 1f }
            if (!same) wrong += "$name: Back ${back.map { it.toInt() }}, a tap beside it ${tap.map { it.toInt() }}"
            if (pages != depth || m.stack().size != depth) wrong += "$name: Back took a page along"
            while (m.stack().size < depth) { m.open(Route.Shared(null)); settle(900) }
            if (head() != null) { wrong += "$name: still there"; press(195f to 40f); settle(500) }
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
        assertEquals("the question is answered no", listOf(false, false), answers)
        // a button's popover and the player's ⋮ sheet, over the player with that page under it
        at(1f); settle(600)
        for ((name, open) in listOf<Pair<String, () -> Unit>>("the output's" to { press(lay().strip.let { it.r - 28f to it.cy }) }, "⋮" to { press(lay().more.let { it.cx to it.cy }) })) {
            open(); settle(700)
            assertTrue("$name opens", (textAt(str(R.string.open_spotify_app)) ?: head()) != null)
            back()
            assertTrue("$name closes", textAt(str(R.string.open_spotify_app)) == null && head() == null)
            assertEquals("$name: the player and the page stay", 1f to depth, motion.open.value to m.stack().size)
        }
        at(0f); settle(600)
        // twice in a row: the second one does not go through the sheet on its way out
        menu.open(song); settle(900)
        act.onBackPressedDispatcher.onBackPressed(); frame(6); act.onBackPressedDispatcher.onBackPressed(); settle(500)
        assertNull(head()); assertEquals(depth, m.stack().size)
        // and the next one is the page's
        back(); assertEquals(depth - 1, m.stack().size)
    }
}
