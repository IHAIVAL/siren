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
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.spotify.SpotifyOpenMap
import com.oneuibook.siren.next.state.Source
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Search speed plan (user 12-22 "검색 ui 일신 및 반응성 개선"): facts about today's search page read off the page itself,
 * for docs/SEARCH_REDESIGN_PLAN.md. It asserts nothing: it writes what it saw to build/outputs/ui-screens/search_probe.txt.
 * (Its own JVM: a page's own loading runs only in the first activity a JVM shows under Robolectric.)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-night-xxhdpi")
class SearchSpeedProbeTest {
    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }

    @Test fun probe() {
        val out = StringBuilder()
        fun say(s: String) { out.append(s).append('\n'); println("PROBE $s") }
        val f = Fixtures("search_probe")
        val m = f.model
        val answer = SpotifyOpenMap.search(JSONObject(javaClass.classLoader!!.getResource("spotify-open/searchDesktop.json").readText()),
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
        fun texts() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode).flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
        fun searches() = f.sent.filter { it.startsWith("GET /search?type=track,artist,album") }
        fun genreAsks() = f.sent.count { it.startsWith("GET /search?type=track&limit=10") }
        val songs = (0 until 8).map { answer.getJSONObject("tracks").getJSONArray("items").getJSONObject(it).getString("name") }
        fun songRows() = texts().count { it in songs }

        // 1. the empty page: how many Spotify searches its genre tiles send
        settle()
        say("1. empty page, Spotify scope, signed in, nothing kept: genre tile searches sent = ${genreAsks()}")

        // 2. a slow typist: a pause after every letter
        val before = searches().size
        // (a LaunchedEffect's delay runs on the real clock here: the pauses are real)
        for (q in terms.take(6)) { m.search.type(q); repeat(12) { Thread.sleep(50); step(50) } }
        settle()
        say("2. \"Vaundy\" typed with a 600 ms pause after each of 6 letters: preview searches sent = ${searches().size - before} " + searches().drop(before).map { it.substringAfter("q=") })

        // 3. Enter: is the preview's answer used again, and what shows in the first frames
        val n3 = searches().size
        m.search.submit("Vaundy")
        step(); val f1 = songRows(); val g1 = "장르" in texts().joinToString() || texts().any { it.contains("genre", true) || it.contains("Browse", true) }
        step(); val f2 = songRows()
        settle()
        say("3. Enter after the preview answered: new searches = ${searches().size - n3}; song rows in frame 1 = $f1 (browse page flashed: $g1), frame 2 = $f2, settled = ${songRows()}")

        // 4. the term edited after the results: what stays on the page
        val n4 = searches().size
        m.search.type("Vaundy s")
        step(); val e1 = songRows()
        repeat(6) { Thread.sleep(50); step(50) }; val e300 = songRows()
        settle()
        say("4. one more letter typed over the results: song rows after 1 frame = $e1, after ~300 ms = $e300, settled = ${songRows()}; searches sent = ${searches().size - n4}")

        // 5. Enter straight after typing (before the 400 ms pause ends), a term never asked: first frames
        m.search.type("")
        settle()
        val n5 = searches().size
        val g5 = genreAsks()
        m.search.type("Vaun")
        step()
        m.search.submit("Vaun")
        step(); val t5 = texts()
        val flash = t5.any { it == f.ctx.getString(com.oneuibook.siren.next.R.string.browse_genres) }
        settle()
        say("5. Enter 16 ms after typing a new term: the empty page's genre grid drawn in the first frame = $flash; searches for the term = ${searches().size - n5}; genre searches started again = ${genreAsks() - g5}")

        // 6. this device's songs: the filter runs in the composition, on the main thread, at every key
        for (n in listOf(2_000, 10_000, 30_000)) {
            val lib = (0 until n).map { i -> song(i) }
            repeat(3) { LocalLibrary.search(lib, "vaundy") }
            val t0 = System.nanoTime()
            repeat(20) { LocalLibrary.search(lib, "vaund") }
            say("6. LocalLibrary.search over $n songs: ${"%.2f".format((System.nanoTime() - t0) / 20 / 1e6)} ms a key on this machine's JVM (a phone is several times slower)")
        }
        File(File("build/outputs/ui-screens").apply { mkdirs() }, "search_probe.txt").writeText(out.toString())
    }

    private fun song(i: Int): LocalSong = LocalSong(i.toLong(), "content://media/$i", "노래 제목 Song Title $i", "Artist 아티스트 ${i % 400}", "Album 앨범 ${i % 900}", (i % 900).toLong(), 200_000L, i.toLong(), 1, 1, "lalbum:${i % 900}")
}
