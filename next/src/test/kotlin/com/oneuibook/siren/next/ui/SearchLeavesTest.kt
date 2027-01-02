package com.oneuibook.siren.next.ui

import android.view.inputmethod.EditorInfo
import androidx.activity.BackEventCompat
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.SearchKind
import com.oneuibook.siren.next.browse.SearchScope
import com.oneuibook.siren.next.browse.SearchState
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * User 2027-01-02 "검색 오케이 누르고 나서, 아티스트로 들어가도 검색바 계속 나오고 키보드도 가끔 호출됨", in the whole app: a page opened
 * from the results has the tabs as any other, going back finds the results as they were, and the field is written in
 * (which is what brings the keyboard) after nothing but a touch on it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1400dp-night-mdpi")
class SearchLeavesTest : TabletRig() {
    private val s get() = m.search
    private fun field() = tagged(Dock.TAG_SEARCH_FIELD).lastOrNull()
    /** The bottom bar's tabs are drawn (its capsule is). */
    private fun tabs(): Boolean { Dock.drawnLens = Float.NaN; look(whole); return !Dock.drawnLens.isNaN() }
    /** [ms] of frames after the one that makes the change, the field never written in on any of them. */
    private fun quiet(what: String, ms: Int = 1200) { frame(2); repeat(ms / 8) { frame(); assertFalse("$what: written in", focused()) }; settle(300); assertFalse(what, focused()) }

    private fun open(name: String, w0: Float, h0: Float) {
        boot(w0, h0); device(name, maxOf(w0, h0), minOf(w0, h0))
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }
        fun page(l: List<JSONObject>) = JSONObject(Fixtures.page(*l.toTypedArray()))
        f.ok(SearchState.PATH + SpotifyBrowse.enc("night"), JSONObject()
            .put("tracks", page((1..8).map { Fixtures.track("s$it", "Night Song $it", "Band") }))
            .put("albums", page((1..8).map { Fixtures.album("b$it", "Night Album $it", "Band") }))
            .put("artists", page((1..8).map { Fixtures.artist("n$it", "Night Artist $it") })).toString())
        m.select(Tab.HOME); settle(900); at(0f)
        Frames.front(act.window.decorView)
    }

    /** Search opened by a touch, "night" typed and sent with the keyboard's own key. */
    private fun search() {
        if (hasColumn()) tapOn((tagged(TAG_COLUMN_FIND).ifEmpty { tagged(TAG_COLUMN_SEARCH) }).first())
        else { val g = bar(); tabAt(g, m.nav.places.value.size, m.nav.places.value.size + 1).let { (x, y) -> tap(x, y) } }
        settle(700)
        assertEquals(Tab.SEARCH, m.tab); assertTrue("a touch on it writes in it", focused())
        enter()
    }
    private fun enter() {
        field()!!.config.getOrNull(SemanticsActions.SetText)!!.action!!.invoke(AnnotatedString("night")); settle(300)
        (root(act.window.decorView) as android.view.View).onCreateInputConnection(EditorInfo())!!.performEditorAction(EditorInfo.IME_ACTION_SEARCH)
        settle(1500)
        assertEquals("night", s.committed); assertFalse("sent, the field is left", focused())
    }

    /** No field over a page opened from the results, or the column's own and that not written in. */
    private fun away(what: String, tabs: Boolean = !hasColumn()) {
        assertTrue("$what: a page is open", m.stack().isNotEmpty())
        val col = tagged(TAG_COLUMN_SEARCH).singleOrNull()?.let(::box)
        if (col == null || column()!! < 100f) assertNull("$what: the search field is still there", field())
        else assertTrue("$what: in the column", box(field()!!).let { it.cy in col.t..col.b })
        if (tabs) assertTrue("$what: the tabs are back", tabs())
        assertFalse(what, focused())
    }
    private fun results(what: String, kind: SearchKind? = null) {
        assertTrue(what, (m.tab == Tab.SEARCH && m.stack().isEmpty())); assertEquals(what, "night" to "night", s.text to s.committed); assertEquals(what, kind, s.kind)
        assertTrue("$what: the field is back", field() != null); assertFalse(what, focused())
    }
    private fun swipe(go: Boolean) {
        val d = act.onBackPressedDispatcher
        fun at(p: Float) = BackEventCompat(10f, 300f * dd, p, BackEventCompat.EDGE_LEFT)
        d.dispatchOnBackStarted(at(0f)); frame(2)
        for (i in 1..20) { d.dispatchOnBackProgressed(at(i / 20f)); frame(); assertFalse("under the finger", focused()) }
        if (go) d.onBackPressed() else d.dispatchOnBackCancelled()
    }

    /** The way the user told, with what each way back could bring. */
    private fun walk(what: String) {
        search()
        m.search.kind = SearchKind.ARTISTS; settle(700)
        val (x, y) = textAt("Night Artist 1") ?: error("$what: no artist: ${allTexts()}")
        tap(x, y); quiet("$what, the artist")
        assertTrue("$what: ${m.stack()}", m.stack().single() is Route.Artist); away("$what, the artist")
        m.open(Route.Detail(BrowseItem("album", "b1", "spotify:album:b1", "Night Album 1"))); quiet("$what, an album of theirs"); away("$what, an album of theirs")
        act.onBackPressedDispatcher.onBackPressed(); quiet("$what, back at the artist"); away("$what, back at the artist")
        swipe(go = false); quiet("$what, a Back taken back"); away("$what, a Back taken back")
        swipe(go = true); quiet("$what, back"); results("$what, back", SearchKind.ARTISTS)
        // another tab and back: the results, and no keyboard over them
        m.select(Tab.HOME); settle(600); m.select(Tab.SEARCH); quiet("$what, from another tab"); results("$what, from another tab", SearchKind.ARTISTS)
        // a touch on the field is what writes in it
        tapOn(field()!!); assertTrue("$what, touched", focused())
        enter()
    }

    @Test fun onAPhone() {
        open("phone", 411f, 891f)
        walk("phone")
        // the place in the list
        s.kind = null; settle(900)
        drag(200f, 700f, 200f, 350f); settle(900)
        val (x, y) = nodes().filter { n -> words(n).any { it.startsWith("Night A") } && n.children.isEmpty() }.map { box(it) to words(it).first() }.first { it.first.cy in 250f..650f && it.first.cx < 300f }
            .also { place = it.second }.first.let { it.cx to it.cy }
        tap(x, y); settle(900); away("from a shelf", tabs = false) // (the list was scrolled: the bar is folded, as on a page opened from any other)
        act.onBackPressedDispatcher.onBackPressed(); quiet("back at the shelf")
        assertEquals("where the list was", y, textAt(place)!!.second, 1f)
        // a song played from there, the player opened over the results and shut
        m.search.kind = SearchKind.SONGS; settle(700)
        textAt("Night Song 1")!!.let { tap(it.first, it.second) }; quiet("a song played"); results("a song played", SearchKind.SONGS)
        motion.run(motion.open, 1f); settle(1500); motion.run(motion.open, 0f); quiet("the player shut"); results("the player shut", SearchKind.SONGS)
        // (and typed in before the player came: it is not typed in by itself either)
        tapOn(field()!!); assertTrue(focused())
        motion.run(motion.open, 1f); settle(1500); motion.run(motion.open, 0f); quiet("the player shut over a field typed in")
        // on its side and back: neither over the results nor over a page of theirs
        tapOn(field()!!); enter()
        resize(891f, 411f); quiet("turned"); results("turned", SearchKind.SONGS)
        m.open(artist()); quiet("turned, the artist"); away("turned, the artist")
        resize(411f, 891f); quiet("turned back"); away("turned back", tabs = false)
        drag(200f, 400f, 200f, 600f); assertTrue("unfolded by a scroll up, as anywhere", tabs())
        // the search tab again goes back to the results
        tabAt(bar(), m.nav.places.value.size, m.nav.places.value.size + 1).let { (a, b) -> tap(a, b) }; quiet("the tab"); results("the tab", SearchKind.SONGS)
    }
    private var place = ""
    private fun artist() = Route.Artist(BrowseItem("artist", "n1", "spotify:artist:n1", "Night Artist 1"))

    /** Wherever is searched. */
    @Test fun everySource() {
        open("phone", 411f, 891f)
        search()
        for (scope in SearchScope.entries) {
            s.pick(scope); settle(700)
            tapOn(field()!!); assertTrue("$scope", focused()); enter()
            m.open(artist()); quiet("$scope"); away("$scope")
            act.onBackPressedDispatcher.onBackPressed(); quiet("$scope, back"); results("$scope, back"); assertEquals(scope, s.scope(m.mode))
        }
        // songs picked for a shared playlist: an empty search of its own, written in at once, also from a page of the results
        m.open(artist()); settle(900)
        m.pickSongsFor(UnifiedPlaylists.Playlist("upl1", "Drive")); settle(900)
        assertTrue("to be typed in", (m.tab == Tab.SEARCH && m.stack().isEmpty()) && focused() && s.text.isEmpty())
        m.open(artist()); quiet("a page while picking"); away("a page while picking"); assertTrue("still picking", m.songPick != null)
    }

    @Test fun onAPhoneOnItsSide() { open("phone", 891f, 411f); walk("phone on its side") }

    @Test fun onAnUnfoldedFold() {
        open("fold_ultra", 750f, 872f)
        walk("unfolded")
        m.open(artist()); settle(900); at(1f)
        away("beside the player")
        act.onBackPressedDispatcher.onBackPressed(); quiet("beside the player, back"); results("beside the player, back", SearchKind.ARTISTS)
        // folded and unfolded over the results, and over a letter being typed the field goes on
        resize(391f, 960f); quiet("folded"); at(0f); results("folded", SearchKind.ARTISTS)
        resize(872f, 750f); quiet("unfolded on its side"); results("unfolded on its side", SearchKind.ARTISTS)
    }

    /** The column's own field stays, and is not written in; by its rail the field at the page's foot goes as the bar's does. */
    @Test fun onATabletOnItsSide() {
        open("tablet", 1400f, 876f)
        assertTrue(hasColumn())
        walk("the column")
        m.open(artist()); settle(900)
        tapOn(field()!!); settle(600)
        assertTrue("touched over a page, the results are back and it is written in", (m.tab == Tab.SEARCH && m.stack().isEmpty()) && focused())
        enter()
        tapOn(tagged(TAG_COLUMN_FOLD).first()); quiet("the rail"); results("the rail", SearchKind.ARTISTS)
        m.open(artist()); quiet("the rail, the artist"); away("the rail, the artist")
        act.onBackPressedDispatcher.onBackPressed(); quiet("the rail, back"); results("the rail, back", SearchKind.ARTISTS)
        m.select(Tab.HOME); settle(900); s.type("")
        tapOn(tagged(TAG_COLUMN_FIND).single()); settle(700); assertTrue("🔍 writes in it", focused())
        // (upright its field is the bar's: a letter being typed goes on there)
        s.type("ni"); resize(876f, 1400f); assertTrue("typed on in the other window", focused() && !hasColumn())
    }
}
