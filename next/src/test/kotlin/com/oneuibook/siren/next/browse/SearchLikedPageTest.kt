package com.oneuibook.siren.next.browse

import android.database.MatrixCursor
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.local.PhoneLibrary
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.Frames
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

/**
 * Liked songs first (user 12-27) on the page itself: they are there while Spotify is still asked, its answer moves none
 * of them and lists none again, Spotify is asked as often as without them, and a file gone from the phone is not shown.
 * (Its own JVM with the behaviour test, one test: [SearchFlowPageTest] says why.)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h2400dp-night-mdpi")
class SearchLikedPageTest {
    private var shown: ActivityController<ComponentActivity>? = null
    @Before fun frames() { Frames.pace(); Frames.fresh() }
    @After fun close() { shown?.pause()?.stop()?.destroy() }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }

    @Test fun likedSongsStandOverTheAnswersAndStay() {
        val f = Fixtures("search_liked")
        val m = f.model
        m.playlists = UnifiedPlaylists(File(f.ctx.cacheDir, "search_liked_pl").apply { deleteRecursively(); mkdirs() }, { "Liked" })
        fun sp(id: String, t: String) = Entry(UnifiedPlaylists.SRC_SPOTIFY, id, "spotify:track:$id", t, "Vaundy", durationMs = 201_000)
        val file = Entry(UnifiedPlaylists.SRC_LOCAL, "9", "content://media/external/audio/media/9", "gone file", "Vaundy", durationMs = 201_000)
        m.playlists!!.importLiked(listOf(sp("s5", "花占い"), file, sp("s9", "liked only"), sp("x", "else").copy(artist = "Another")))
        val rows = { MatrixCursor(PhoneLibrary.COLUMNS) }
        PhoneLibrary(f.ctx, Executor { it.run() }, f.prefs, rows = rows, permitted = { true }).also { it.load(); m.local = it }
        val spotify = JSONObject().put("tracks", JSONObject(Fixtures.page(Fixtures.track("s1", "踊り子", "Vaundy"), Fixtures.track("s2", "Tokyo Flash", "Vaundy"),
            Fixtures.track("s3", "napori", "Vaundy"), Fixtures.track("s4", "不可幸力", "Vaundy"), Fixtures.track("s5", "花占い", "Vaundy"))))
            .put("artists", JSONObject(Fixtures.page(Fixtures.artist("v", "Vaundy")))).put("albums", JSONObject(Fixtures.page(Fixtures.album("a1", "strobo", "Vaundy"))))
        val gate = CountDownLatch(1)
        f.answers[SearchState.PATH + SpotifyBrowse.enc("Vaundy")] = { gate.await(20, TimeUnit.SECONDS); HttpResponse(200, spotify.toString()) }

        m.pickSource(Source.SPOTIFY)
        m.search.pick(SearchScope.ALL)
        m.select(Tab.SEARCH)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().also { shown = it }.get()
        act.setContent { BrowseHost(m, object : BrowseActions {
            override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
            override fun playUris(uris: List<String>, index: Int) {}
            override fun playLocal(ids: List<String>, index: Int, sourceKey: String?, sourceTitle: String?, shuffle: Boolean) {}
            override fun openPlayer() {}
            override fun login() {}
        }, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp)) }
        fun settle(n: Int = 60) = repeat(n) { Thread.sleep(15); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
        fun places() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode).flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text to n.positionInRoot.y } }
        fun y(t: String) = places().filter { it.first == t }.also { assertEquals("\"$t\" once: ${places()}", 1, it.size) }[0].second
        val head = f.ctx.getString(R.string.lib_liked)
        val before = f.sent.size

        m.search.submit("Vaundy")
        settle(30)
        val was = listOf(head, "花占い", "liked only").associateWith(::y)
        assertEquals("the heading, then the newest like", was.values.sorted(), was.values.toList())
        gate.countDown()
        settle()
        assertEquals("Spotify's answer moves none of them", was, was.keys.associateWith(::y))
        assertTrue("the others under them", y("踊り子") > was.getValue("liked only") && y("napori") > was.getValue("liked only"))
        val texts = places().map { it.first }
        assertTrue("nor a file this phone hasn't, nor another artist's like: $texts", "gone file" !in texts && "else" !in texts)
        // (the second is the ✓s' own, sent after any answer of Spotify's with songs since before the liked songs stood here)
        assertEquals("nothing asked for them", listOf("GET " + SearchState.PATH + SpotifyBrowse.enc("Vaundy"), "GET " + com.oneuibook.siren.next.spotify.LikedList.FIRST), f.sent.drop(before))

        // taken back on the page: the row stays where it is
        m.playlists!!.toggleLiked(sp("s9", "liked only"))
        settle(20)
        assertEquals(was, was.keys.associateWith(::y))
    }
}
