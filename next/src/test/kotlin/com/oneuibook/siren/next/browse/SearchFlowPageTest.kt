package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.local.PhoneLibrary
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
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.spotify.SpotifyOpenMap
import com.oneuibook.siren.next.spotify.WebAnswers
import com.oneuibook.siren.next.state.Source
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * The search page from a letter to a result (redesign S2, user 12-22 "검색중에만 한 목록. 완료후에는 큰 카드", card "B · 가로
 * 선반"): what each step shows, how often Spotify is asked, and what Back does. (Its own JVM with the behaviour test: a
 * page's own loading runs only in the first activity a JVM shows under Robolectric, so the steps are one test.)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-night-xxhdpi")
class SearchFlowPageTest {
    private var shown: ActivityController<ComponentActivity>? = null
    @After fun close() { shown?.pause()?.stop()?.destroy() }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }
    private fun textsOf(n: SemanticsNode): List<String> = all(n).flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }

    @Test fun fromTheFirstLetterToTheCardAndBack() {
        val f = Fixtures("search_flow")
        val m = f.model
        val answer = WebAnswers.search(JSONObject(javaClass.classLoader!!.getResource("spotify-open/searchDesktop.json").readText()),
            setOf("track", "artist", "album", "playlist", "show", "episode", "audiobook"), 8, 0)
        for (q in listOf("Vaundy", "aiko")) f.ok(SearchState.PATH + SpotifyBrowse.enc(q), answer.toString())
        val rows = { MatrixCursor(PhoneLibrary.COLUMNS).apply { addRow(arrayOf<Any?>(1L, "Phone Song", "Vaundy", "strobo", 10L, 200_000L, 300L, 1, "Vaundy")) } }
        PhoneLibrary(f.ctx, Executor { it.run() }, f.prefs, rows = rows, permitted = { true }).also { it.load(); m.local = it }
        f.prefs.edit().putString("search_history", "aiko\nKing Gnu").commit()
        val played = ArrayList<String>()
        m.pickSource(Source.SPOTIFY)
        m.search.pick(SearchScope.ALL)
        m.select(Tab.SEARCH)
        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup().also { shown = it }
        val act = c.get()
        act.setContent { BrowseHost(m, object : BrowseActions {
            override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) { played += contextUri }
            override fun playUris(uris: List<String>, index: Int) { played += uris[index] + " of " + uris.size }
            override fun playLocal(ids: List<String>, index: Int, sourceKey: String?, sourceTitle: String?, shuffle: Boolean) { played += ids[index] }
            override fun openPlayer() {}
            override fun login() {}
        }, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp)) }
        fun step(ms: Long = 16) { ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
        fun settle() = repeat(60) { Thread.sleep(15); step(50) }
        fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
        fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
        fun tagged(t: String) = nodes().count { it.config.getOrNull(SemanticsProperties.TestTag) == t }
        fun searches() = f.sent.count { it.startsWith("GET /search?type=track,artist,album") }
        fun str(id: Int, vararg a: Any) = f.ctx.getString(id, *a)
        fun press(n: SemanticsNode?, what: String) { assertTrue("no $what: ${texts()}", n != null); n!!.config[SemanticsActions.OnClick].action!!.invoke(); settle() }
        fun tap(t: String) = press(nodes().filter { it.config.getOrNull(SemanticsActions.OnClick) != null && t in textsOf(it) }.minByOrNull { all(it).size }, t)
        fun tapSaid(t: String) = press(nodes().firstOrNull { it.config.getOrNull(SemanticsActions.OnClick) != null && t in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }, t)
        /** A song's row by its line (an album's card can have the same name). */
        fun tapSong(t: String) = press(nodes().filter { it.config.getOrNull(SemanticsActions.OnClick) != null && textsOf(it).containsAll(listOf(t, str(R.string.search_kind_song) + " · Vaundy")) }.minByOrNull { all(it).size }, t)
        val more = str(R.string.search_all_songs)

        // nothing typed: the recent terms, each with its own ✕, and the genres
        settle()
        assertTrue("${texts()}", "aiko" in texts() && "King Gnu" in texts())
        tapSaid(str(R.string.search_forget, "King Gnu"))
        assertEquals("the one taken off", listOf("aiko"), m.search.history())
        assertTrue("the other stays: ${texts()}", "aiko" in texts() && "King Gnu" !in texts())

        // while typing: one list, no card, no shelf; the device's and Spotify's songs in it
        m.search.type("Vaundy")
        settle()
        assertEquals("one search for the term", 1, searches())
        assertTrue("${texts()}", "Phone Song" in texts() && "odoriko" in texts())
        assertEquals("no card while typing", 0, tagged(TAG_TOP_CARD))
        assertFalse(more in texts())

        // Enter: the card at once, from the same answer, and never a frame without rows
        m.search.submit("Vaundy")
        val seen = ArrayList<Boolean>()
        repeat(20) { step(); seen += "Phone Song" in texts() && "Vaundy" in texts() }
        assertTrue("rows in every frame after Enter: $seen", seen.all { it })
        settle()
        assertEquals("the top result's card", 1, tagged(TAG_TOP_CARD))
        assertTrue("${texts()}", str(R.string.search_top) in texts() && more in texts())
        assertEquals("Spotify not asked again", 1, searches())
        assertFalse("a shelf far below is not made yet (R9): ${texts()}", str(R.string.lib_shows) in texts())

        // the card plays the artist whole
        tap(str(R.string.play))
        assertEquals("spotify:artist:2IUl3m1H1EQ7QfNbNWvgru", played.last())
        // a row plays among its own source's songs, not the four shown
        tapSong("odoriko")
        assertTrue("$played", played.last().startsWith("spotify:track:") && played.last().endsWith(" of " + answer.getJSONObject("tracks").getJSONArray("items").length()))

        // all the songs: the kind's chip is on, from the same answer; Back drops the kind, then the menu, then leaves
        tap(more)
        assertEquals(SearchKind.SONGS, m.search.kind)
        assertEquals("the songs alone", 0, tagged(TAG_TOP_CARD))
        assertEquals("still one search", 1, searches())
        c.get().onBackPressedDispatcher.onBackPressed(); settle()
        assertNull(m.search.kind)
        assertEquals("the card again", 1, tagged(TAG_TOP_CARD))
        tap(str(R.string.search_all))
        assertEquals("the sources' menu", 1, tagged(TAG_SCOPE_MENU))
        c.get().onBackPressedDispatcher.onBackPressed(); settle()
        assertEquals("closed", 0, tagged(TAG_SCOPE_MENU))
        assertEquals("and still on the page", Tab.SEARCH, m.tab)
        c.get().onBackPressedDispatcher.onBackPressed(); settle()
        assertTrue("out of search", m.tab != Tab.SEARCH && m.search.text.isEmpty())

        // songs picked for a shared playlist, from the list shown while typing: the song goes in under its own artist
        // (the row's line says "노래 · Vaundy", and that was once kept as the artist)
        m.pickSongsFor(UnifiedPlaylists.Playlist("upl1", "Drive"))
        m.search.type("Vaundy")
        settle()
        assertEquals("no card for a pick", 0, tagged(TAG_TOP_CARD))
        tapSong("odoriko")
        assertEquals(listOf("odoriko" to "Vaundy"), m.songPick!!.picked.map { it.title to it.artist })
        assertEquals("the same answer again", 1, searches())
    }
}
