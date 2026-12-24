package com.oneuibook.siren.next.browse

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
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.spotify.SpotifyOpenMap
import com.oneuibook.siren.next.spotify.WebAnswers
import com.oneuibook.siren.next.state.Source
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/**
 * What the search page must keep doing (docs/SEARCH_REDESIGN_PLAN.md "첫 빌드 지시: S0 + S1"; the plan's probe, its
 * numbers now assertions). (Its own JVM with the behaviour test: a page's own loading runs only in the first activity a
 * JVM shows under Robolectric, so the steps are one test.)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-night-xxhdpi")
class SearchSpeedTest {
    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }

    @Test fun theSearchPageAnswersAtOnceAndAsksLittle() {
        val f = Fixtures("search_speed")
        val m = f.model
        val answer = WebAnswers.search(JSONObject(javaClass.classLoader!!.getResource("spotify-open/searchDesktop.json").readText()),
            setOf("track", "artist", "album", "playlist", "show", "episode", "audiobook"), 8, 0)
        val terms = listOf("V", "Va", "Vau", "Vaun", "Vaund", "Vaundy", "Vaundy s")
        for (q in terms) f.ok(SearchState.PATH + SpotifyBrowse.enc(q), answer.toString())
        val one = JSONObject().put("tracks", JSONObject().put("items", JSONArray().put(answer.getJSONObject("tracks").getJSONArray("items").getJSONObject(0)))).toString()
        ExploreRows.GENRE_QUERY.forEach { q -> f.ok("/search?type=track&limit=10&q=" + SpotifyBrowse.enc(q), one) }
        m.pickSource(Source.SPOTIFY)
        m.search.pick(SearchScope.SPOTIFY)
        m.select(Tab.SEARCH)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { BrowseHost(m, object : BrowseActions {
            override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
            override fun playUris(uris: List<String>, index: Int) {}
            override fun playLocal(ids: List<String>, index: Int, sourceKey: String?, sourceTitle: String?, shuffle: Boolean) {}
            override fun openPlayer() {}
            override fun login() {}
        }, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp)) }
        fun step(ms: Long = 16) { ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
        fun settle() = repeat(80) { Thread.sleep(15); step(50) }
        fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
        fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
        fun searches() = f.sent.filter { it.startsWith("GET /search?type=track,artist,album") }
        val songs = (0 until 8).map { answer.getJSONObject("tracks").getJSONArray("items").getJSONObject(it).getString("name") }
        fun songRows() = texts().count { it in songs }

        // the empty page asks Spotify nothing (R7: its genre tiles were 11 searches), and shows the genres
        settle()
        assertEquals("searches an empty page sends", emptyList<String>(), f.sent.filter { "/search" in it })
        assertTrue("the genres: ${texts()}", nodes().any { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_GENRES })
        assertTrue("its first genre: ${texts()}", f.ctx.resources.getStringArray(R.array.genres)[1] in texts())

        // a slow typist, a pause after every letter (R3): was a search for each of the five terms from two letters on
        // (a LaunchedEffect's delay runs on the real clock here: the pauses are real)
        for (q in terms.take(6)) { m.search.type(q); repeat(14) { Thread.sleep(50); step(50) }; if (q.length > 2) assertTrue("rows for \"$q\": ${texts()}", songRows() > 0) }
        assertTrue("searches while \"Vaundy\" was typed: ${searches()}", searches().size in 1..4)
        assertEquals("the letters whose rows were kept were not asked", listOf("Va"), searches().map { it.substringAfter("q=") })

        // a search sent, then one more letter typed over its results (R1): they stay, faint, until the new letters'
        // preview is there; the page is never without song rows, not even for a frame
        m.search.type("Vaundy")
        settle()
        m.search.submit("Vaundy")
        settle()
        assertTrue("the results: ${texts()}", songRows() > 0)
        val asked = searches().size
        m.search.type("Vaundy s")
        val seen = ArrayList<Int>()
        repeat(60) { step(); seen += songRows(); Thread.sleep(15) }
        settle()
        assertTrue("song rows in each frame after the letter: $seen", seen.all { it > 0 })
        assertTrue("then the new letters' preview: ${songRows()}", songRows() in 1..4)
        // (S2: the typed term is in the field, not on the page again once there are suggestions; what the page shows is its answer)
        assertEquals("the page's answer is the typed term's", "Vaundy s", m.search.answers.of(Source.SPOTIFY).value?.found?.q)
        assertEquals("one search for the new term", asked + 1, searches().size)

        // the field emptied: the empty page again, at once
        m.search.type("")
        step(); step()
        assertEquals("song rows on the empty page", 0, songRows())
    }
}
