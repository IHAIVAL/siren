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
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.state.Source
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLStreamHandler
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

/**
 * b83 round item 2 (search live preview, like Apple Music): while a term is typed, suggestions and the picked scope's
 * top results show before Enter; Spotify is asked once per pause, not for a term typed over, and the search sent with
 * Enter uses that answer again. (Its own JVM with the behaviour test: a page's own loading runs only in the first
 * activity a JVM shows under Robolectric.)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-night-xxhdpi")
class SearchPeekPageTest {
    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
    private fun textsOf(n: SemanticsNode): List<String> = all(n).flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }

    /** What Google's suggest feed answers, by the letters typed; everything else on the network answers 404. */
    private val suggests = java.util.concurrent.ConcurrentHashMap<String, List<String>>()

    // (3.9.0, CI run 174: the feed answers for real there and is blocked in the cloud, so what the page listed for "V"
    // was not the same in both)
    @Before fun fixedNetwork() = URL.setURLStreamHandlerFactory { protocol ->
        if (protocol != "https" && protocol != "http") null
        else object : URLStreamHandler() {
            override fun openConnection(u: URL) = object : HttpURLConnection(u) {
                private val q = URLDecoder.decode(u.query.orEmpty().substringAfterLast("&q=", ""), "UTF-8")
                private val found = suggests[q].takeIf { u.host == "suggestqueries.google.com" }
                override fun connect() {}
                override fun disconnect() {}
                override fun usingProxy() = false
                override fun getResponseCode() = if (found != null) 200 else 404
                override fun getInputStream() = JSONArray().put(q).put(JSONArray(found ?: throw IOException("404"))).toString().byteInputStream()
            }
        }
    }

    @Test fun typingShowsTopResultsAfterAPauseAndEnterUsesTheSameAnswer() {
        val f = Fixtures("search_peek")
        // id, title, artist, album, album id, duration, added, track, album artist
        val rows = { MatrixCursor(LocalLibrary.COLUMNS).apply {
            addRow(arrayOf<Any?>(1L, "踊り子", "Vaundy", "strobo", 10L, 200_000L, 300L, 1, "Vaundy"))
            addRow(arrayOf<Any?>(3L, "Solo", "Other", "Other", 12L, 90_000L, 100L, 1, null))
        } }
        LocalLibrary(f.ctx, Executor { it.run() }, f.prefs, rows = rows, permitted = { true }).also { it.load(); f.model.local = it }
        val m = f.model
        val path = SearchState.PATH + SpotifyBrowse.enc("Vaundy")
        f.ok(path, JSONObject()
            .put("tracks", JSONObject().put("items", JSONArray().put(Fixtures.track("t1", "怪獣の花唄", "Vaundy")).put(Fixtures.track("t2", "踊り子", "Vaundy"))))
            .put("albums", JSONObject().put("items", JSONArray().put(Fixtures.album("a1", "strobo", "Vaundy"))))
            .put("artists", JSONObject().put("items", JSONArray().put(Fixtures.artist("v1", "Vaundy")))).toString())
        val played = ArrayList<String>()
        m.pickSource(Source.SPOTIFY)
        m.search.pick(SearchScope.SPOTIFY)
        m.select(Tab.SEARCH)
        // (typed before the page shows: the empty page's genre tiles are Spotify searches, and a search without a fixture
        // answers 404, which SpotifyApi takes as "every search refused for a week")
        m.search.type("V")
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { BrowseHost(m, object : BrowseActions {
            override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
            override fun playUris(uris: List<String>, index: Int) { played += uris[index] }
            override fun playLocal(ids: List<String>, index: Int, sourceKey: String?, sourceTitle: String?, shuffle: Boolean) { played += ids[index] }
            override fun openPlayer() {}
            override fun login() {}
        }, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp), cover = listOf(0xFFD03A4A.toInt(), 0xFF3050C0.toInt())) }
        fun step() { ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
        fun settle() = repeat(80) { Thread.sleep(15); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
        fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
        fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
        fun searches() = f.sent.filter { it.startsWith("GET /search?type=track,artist,album") }
        fun tap(t: String) {
            val n = nodes().filter { it.config.getOrNull(SemanticsActions.OnClick) != null && t in textsOf(it) }.minByOrNull { all(it).size }
            n!!.config[SemanticsActions.OnClick].action!!.invoke()
            settle()
        }
        fun card() = nodes().count { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_TOP_CARD }
        fun says(n: SemanticsNode, what: String) = all(n).any { what in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
        // the row with [t] that wears [mark]'s source: a suggestion of the same name sits above the rows (a suggestion
        // searches, it doesn't play)
        fun tapOf(mark: String, t: String) {
            val n = nodes().filter { it.config.getOrNull(SemanticsActions.OnClick) != null && t in textsOf(it) && says(it, mark) }.minByOrNull { all(it).size }
            assertTrue("no \"$t\" of $mark on the page: ${texts()}", n != null)
            n!!.config[SemanticsActions.OnClick].action!!.invoke()
            settle()
        }
        settle()

        // one Latin letter, no suggestions: the typed term as a suggestion row, nothing asked
        assertTrue("the typed term is the first suggestion: ${texts()}", "V" in texts())
        assertEquals("one letter is not asked", emptyList<String>(), searches())

        // two suggestions besides the typed term (it is in the field already, S2): those two rows and not the term
        suggests["v"] = listOf("v", "vaundy", "v love me again", "victoria")
        m.search.type("v")
        settle()
        assertTrue("the first two suggestions: ${texts()}", "vaundy" in texts() && "v love me again" in texts() && "victoria" !in texts())
        assertFalse("not the typed term again: ${texts()}", "v" in texts())
        assertEquals("one letter is not asked", emptyList<String>(), searches())

        // a term typed over before the pause is never asked; the one left is asked once, after the pause
        m.search.type("Va")
        step()
        m.search.type("Vaundy")
        step()
        assertEquals("nothing asked before the pause", emptyList<String>(), searches())
        settle()
        assertEquals("one search, for the term left", listOf("GET $path"), searches())
        val t = texts()
        assertTrue("Spotify's top results before Enter: $t", "怪獣の花唄" in t && "strobo" in t)
        val artist = f.ctx.getString(R.string.artist)
        val song = f.ctx.getString(R.string.search_kind_song)
        assertTrue("what each row is: $t", artist in t && "$song · Vaundy" in t && "${f.ctx.getString(R.string.search_kind_album)} · Vaundy" in t)
        assertTrue("the artist named as typed comes first: $t", t.indexOf(artist) < t.indexOf("$song · Vaundy"))
        assertEquals("the card waits for Enter: $t", 0, card())

        // a song of the preview plays with its source, and the term goes to the recent searches
        tap("怪獣の花唄")
        assertEquals(listOf("spotify:track:t1"), played)
        assertEquals("Vaundy", m.search.history().first())

        // Enter: the full results, from the preview's answer (Spotify not asked again)
        m.search.submit("Vaundy")
        settle()
        assertTrue("the full results: ${texts()}", card() == 1 && "怪獣の花唄" in texts())
        assertEquals("the preview's answer is used again", 1, searches().size)

        // all: this device's songs at once, each row with its source's mark (a suggestion has the song's very name)
        suggests["踊"] = listOf("踊り子", "踊り子 vaundy")
        m.search.pick(SearchScope.ALL)
        m.search.type("踊")
        step(); step()
        assertTrue("this device's songs without a wait: ${texts()}", "踊り子" in texts() && nodes().any { "踊り子" in textsOf(it) && says(it, f.ctx.getString(R.string.source_local)) })
        assertFalse("not the songs that don't match", "Solo" in texts())
        settle()
        assertFalse("a source that had no answer says nothing in the preview: ${texts()}", nodes().any { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_SEARCH_FAILED })
        tapOf(f.ctx.getString(R.string.source_local), "踊り子")
        assertEquals("local:1", played.last())
    }
}
