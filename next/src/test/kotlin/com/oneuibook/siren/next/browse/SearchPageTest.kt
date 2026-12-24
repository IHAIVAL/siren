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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.PhoneLibrary
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.state.Source
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

/**
 * 2.5.0 roadmap P1 (search sources): the search page's chips pick where it looks, apart from the browse source; "all"
 * asks each source on its own, so one that fails says so in its place while the others' results show, and a result
 * plays with its own source. (Its own JVM with the behaviour test: a page's own loading runs only in the first
 * activity a JVM shows under Robolectric.)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-night-xxhdpi")
class SearchPageTest {
    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }
    private fun textsOf(n: SemanticsNode): List<String> = all(n).flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }

    private fun library(f: Fixtures): LocalLibrary {
        // id, title, artist, album, album id, duration, added, track, album artist
        val rows = { MatrixCursor(PhoneLibrary.COLUMNS).apply {
            addRow(arrayOf<Any?>(1L, "踊り子", "Vaundy", "strobo", 10L, 200_000L, 300L, 1, "Vaundy"))
            addRow(arrayOf<Any?>(2L, "東京フラッシュ", "Vaundy", "strobo", 10L, 200_000L, 300L, 2, "Vaundy"))
            addRow(arrayOf<Any?>(3L, "Solo", "Other", "Other", 12L, 90_000L, 100L, 1, null))
        } }
        return PhoneLibrary(f.ctx, Executor { it.run() }, f.prefs, rows = rows, permitted = { true }).also { it.load(); f.model.local = it }
    }

    @Test fun chipsPickWhereSearchLooksAndAllKeepsWhatAnsweredWhenOneFails() {
        val f = Fixtures("search_sources")
        library(f)
        val m = f.model
        // (Spotify fails for this term with a server error. Not a 404:
        // SpotifyApi keeps a refused (403/404) browse path from being asked again for a week, so the later answer
        // below would never be asked for; integration 12-11, the test's first CI run)
        f.answers[SearchState.PATH + SpotifyBrowse.enc("Vaundy")] =
            { com.oneuibook.siren.next.spotify.HttpResponse(500, """{"error":{"status":500,"message":"server error"}}""") }
        val played = ArrayList<String>()
        m.pickSource(Source.SPOTIFY)
        m.search.pick(SearchScope.ALL)
        m.search.submit("Vaundy")
        m.select(Tab.SEARCH)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { BrowseHost(m, object : BrowseActions {
            override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
            override fun playUris(uris: List<String>, index: Int) { played += uris[index] }
            override fun playLocal(ids: List<String>, index: Int, sourceKey: String?, sourceTitle: String?, shuffle: Boolean) { played += ids[index] }
            override fun openPlayer() {}
            override fun login() {}
        }, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp), cover = listOf(0xFFD03A4A.toInt(), 0xFF3050C0.toInt())) }
        fun settle() = repeat(80) { Thread.sleep(15); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
        fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
        fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
        /** The smallest clickable thing showing [t]. */
        fun tap(t: String) {
            val n = nodes().filter { it.config.getOrNull(SemanticsActions.OnClick) != null && t in textsOf(it) }.minByOrNull { all(it).size }
            n!!.config[SemanticsActions.OnClick].action!!.invoke()
            settle()
        }
        settle()
        val failed = f.ctx.getString(R.string.search_source_failed, "Spotify")
        /** Another place to look, from the chip's menu. */
        fun look(at: Int, to: Int) { tap(f.ctx.getString(at)); tap(f.ctx.getString(to)) }
        fun marks() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
        assertTrue("this device's songs found: ${texts()}", "踊り子" in texts() && "東京フラッシュ" in texts())
        assertFalse("not the songs that don't match", "Solo" in texts())
        assertTrue("Spotify says it failed, under the others' rows: ${texts()}", texts().indexOfFirst { it.startsWith(failed) } > texts().indexOf("東京フラッシュ"))
        assertTrue("each row wears its source's mark: ${marks()}", f.ctx.getString(R.string.source_local) in marks())
        // (a device song plays as a device song: its own source)
        tap("東京フラッシュ")
        assertEquals(listOf("local:2"), played)

        // Spotify answers now; Spotify alone: its song, no device songs (the browse source stays as it was)
        f.ok(SearchState.PATH + SpotifyBrowse.enc("Vaundy"), JSONObject().put("tracks", JSONObject().put("items", JSONArray().put(Fixtures.track("t1", "怪獣の花唄", "Vaundy")))).toString())
        look(R.string.search_all, R.string.nav_source_spotify)
        assertEquals(SearchScope.SPOTIFY, m.search.picked)
        assertEquals(Source.SPOTIFY, m.source)
        assertTrue("Spotify's song: ${texts()}", "怪獣の花唄" in texts())
        assertFalse("no device songs", "踊り子" in texts())
        tap("怪獣の花唄")
        assertEquals("a Spotify song plays with Spotify", "spotify:track:t1", played.last())

        // the device alone, while the browse source is Spotify
        look(R.string.nav_source_spotify, R.string.source_local)
        assertTrue("踊り子" in texts())
        assertFalse("怪獣の花唄" in texts())
        assertEquals(Source.SPOTIFY, m.source)
    }

    @Test fun thePickedChipIsKeptAndUntilOneIsPickedSearchFollowsTheBrowseSource() {
        val f = Fixtures("search_scope_kept")
        val m = f.model
        assertNull(m.search.picked)
        m.pickSource(Source.LOCAL)
        assertEquals("as 2.5.0: the browse source's", SearchScope.LOCAL, m.search.scope(m.source))
        m.search.pick(SearchScope.YTM)
        assertEquals(SearchScope.YTM, m.search.scope(Source.LOCAL))
        assertEquals("kept across starts", SearchScope.YTM, SearchState(f.prefs).picked)
        m.pickSource(Source.SPOTIFY)
        assertEquals("the browse source changes nothing once picked", SearchScope.YTM, m.search.scope(m.source))
    }
}
