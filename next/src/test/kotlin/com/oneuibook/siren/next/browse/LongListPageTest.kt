package com.oneuibook.siren.next.browse

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.spotify.HttpResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Audit BROWSE1-2, the page itself: a playlist of 120 songs shows, shuffles and adds all of them, and where its next page
 * does not come it says so with a button, never "50 songs". (Its own JVM, as [ListingRetryTest].)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-mdpi")
class LongListPageTest {
    private val played = ArrayList<List<String>>()
    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }

    @Test fun aLongPlaylistIsWholeOnItsPage() {
        val f = Fixtures("long_page")
        f.ok("/me", """{"id":"me","display_name":"M"}""")
        val p = f.longPlaylist("p", longSongs("s", 120))
        val last = "/playlists/p/items?offset=100&limit=50"
        val there = f.answers[last]!!
        val m = f.model
        m.playlists = UnifiedPlaylists(File(f.ctx.filesDir, "long_page").also { it.deleteRecursively(); it.mkdirs() }, { "Liked" })
        m.select(Tab.LIBRARY)
        m.open(Route.Detail(p))
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val acts = object : BrowseActions {
            override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
            override fun playUris(uris: List<String>, index: Int) { played += uris }
            override fun openPlayer() {}
            override fun login() {}
        }
        // (the page's menu stands over the pages, as in the app)
        act.setContent {
            BrowseHost(m, acts, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp), cover = listOf(0xFFD03A4A.toInt(), 0xFF3050C0.toInt()))
            CompositionLocalProvider(LocalLook provides Look(dark = true)) { ItemSheets(m, acts) }
        }
        fun settle(n: Int = 40) = repeat(n) { Thread.sleep(10); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
        fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
        fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
        fun say(id: Int) = f.ctx.getString(id)
        fun press(n: SemanticsNode?) { var at = n; while (at != null && at.config.getOrNull(SemanticsActions.OnClick) == null) at = at.parent; at!!.config[SemanticsActions.OnClick].action!!.invoke(); settle() }
        fun word(w: String) = nodes().firstOrNull { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == w } || w in n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
        fun tagged(t: String) = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == t }
        /** The list of the songs, moved by [by]. */
        fun move(by: Float) { nodes().first { n -> n.config.getOrNull(SemanticsActions.ScrollBy) != null && n.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null &&
            all(n).any { it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { t -> t.text.startsWith("곡 ") } } }.config[SemanticsActions.ScrollBy].action!!.invoke(0f, by); settle() }
        settle(80)
        assertTrue("open: ${texts()}", "곡 1" in texts())

        // (the third page does not come: nothing is shuffled from 100 of 120, and it is said)
        f.answers[last] = { HttpResponse(500, "{}") }
        press(tagged(TAG_ALBUM_SHUFFLE))
        settle(80)
        assertEquals("nothing is played from a part of the list", emptyList<List<String>>(), played)
        assertEquals(R.string.load_failed, m.menu.notice)
        repeat(6) { move(100_000f) }
        assertTrue("its end says why the list stops: ${texts()}", nodes().any { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_RETRY })
        assertTrue("not a count of a part: ${texts()}", texts().none { it.startsWith("50곡") || it.startsWith("100곡") })
        assertTrue("곡 100" in texts())

        // (the button under them asks again, and the list goes on to its end)
        f.answers[last] = there
        press(nodes().first { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_RETRY }.let { n -> all(n).firstOrNull { it.config.getOrNull(SemanticsActions.OnClick) != null } ?: n })
        settle(80)
        repeat(6) { move(100_000f) }
        assertTrue("the last song: ${texts()}", "곡 120" in texts())
        assertTrue("the count of all: ${texts()}", texts().any { it.startsWith("120곡") })
        val asked = f.sent.filter { it.contains("/playlists/p/items") }.map { it.substringAfter("offset=").substringBefore('&').toInt() }
        assertEquals("the page that came is not asked again: $asked", 1, asked.count { it == 50 })
        assertTrue("the one that did not is, by the button only: $asked", asked.count { it == 100 } in 2..4)

        repeat(3) { move(-100_000f) }
        press(tagged(TAG_ALBUM_SHUFFLE))
        assertEquals("a shuffle of all of them", (1..120).map { "spotify:track:s-$it" }.sorted(), played.last().sorted())
        // (the head's ＋ opens the page's menu)
        press(tagged(TAG_ALBUM_ADD))
        // (the menu's row, by its letters: the head's ＋ has the same name for a screen reader)
        press(nodes().firstOrNull { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == say(R.string.upl_add_all) } })
        assertEquals("all of them go into the shared playlist", (1..120).map { "s-$it" }, m.menu.sharing?.songs?.map { it.id })
    }
}
