package com.oneuibook.siren.next.ui

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.TAG_AVATAR
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.LibraryColumn
import com.oneuibook.siren.next.layout.SplitShare
import com.oneuibook.siren.next.settings.Ground
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.PlayContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** A tablet on its side, the whole app in it, and what its tests ask of it. */
abstract class TabletRig : SmallMotionRig() {
    // (each case has the frame clock of its own)
    @Before fun fresh() = Frames.fresh()

    protected val m get() = app.browse
    protected val whole get() = LBox(0f, 0f, w, h)

    protected fun tablet() {
        boot(1400f, 876f); device("tablet", 1400f, 876f)
        // (home's breathing glow and the song's clock stand still for the pictures)
        Ground.set(m.prefs, Ground.NONE)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }
        m.select(Tab.HOME); settle(900)
    }

    protected fun tagged(tag: String): List<SemanticsNode> = nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
    protected fun box(n: SemanticsNode): LBox = n.positionInRoot.let { LBox.ltwh(it.x / dd, it.y / dd, n.size.width / dd, n.size.height / dd) }
    protected fun boxes(tag: String): List<LBox> = tagged(tag).map(::box)
    /** The column's right edge as it stands now, dp; null: there is none. */
    protected fun column(): Float? = tagged(TAG_COLUMN).lastOrNull()?.let { box(it).r }
    /** The player's left edge as it is drawn now. */
    protected fun pane(): Float = com.oneuibook.siren.next.selftest.SelfTest.playerNow!!().lines().first { it.startsWith("pane: ") }.removePrefix("pane: ").substringBefore(',').toFloat()
    /** The account button's: what is at the page's own right end. */
    protected fun pageEnd(): Float = box(tagged(TAG_AVATAR).last()).r
    protected fun on(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Selected) == true
    protected fun words(n: SemanticsNode): List<String> = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.children.flatMap { words(it) }
    protected fun row(tag: String, name: String) = tagged(tag).first { name in words(it) || it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(name) == true }
    protected fun tapOn(n: SemanticsNode) = box(n).let { tap(it.cx, it.cy) }
    /** The pages that have songs, each with its own way of laying them out, over home. */
    protected fun songPages(): List<Pair<String, com.oneuibook.siren.next.browse.Route>> {
        val songs = (1..12).map { com.oneuibook.siren.next.browse.Fixtures.track("s$it", "Song number $it with a long name to read", "IVE", "al_t1") }
        val album = com.oneuibook.siren.next.browse.Fixtures.album("al_t1", "Second Half", "IVE")
        f.ok("/albums/al_t1", album.put("tracks", org.json.JSONObject(com.oneuibook.siren.next.browse.Fixtures.page(*songs.toTypedArray()))).toString())
        val kept = org.json.JSONArray().also { a -> for (t in songs) a.put(org.json.JSONObject().put("added_at", "2026-01-01T00:00:00Z").put("track", t).put("item", t)) }
        for (kind in listOf("items", "tracks")) f.ok("/playlists/p1/$kind?limit=50", org.json.JSONObject().put("items", kept).put("total", songs.size).put("next", org.json.JSONObject.NULL).toString())
        fun item(o: org.json.JSONObject) = com.oneuibook.siren.next.browse.Items.of(org.json.JSONArray().put(o)).first()
        return listOf("an album" to com.oneuibook.siren.next.browse.Route.Detail(item(album)),
            "a playlist" to com.oneuibook.siren.next.browse.Route.Detail(item(com.oneuibook.siren.next.browse.Fixtures.playlist("p1", "드라이브"))),
            "the liked songs" to com.oneuibook.siren.next.browse.Route.Listing("좋아요 표시한 곡", "liked"),
            "an artist" to com.oneuibook.siren.next.browse.Route.Artist(com.oneuibook.siren.next.browse.BrowseItem("artist", "a1", "spotify:artist:a1", "IVE")))
    }
    /** The ends of the page's song rows: their lengths, and their ⋮ (40dp, the only such button there). */
    protected fun rowEnds(): Pair<List<LBox>, List<LBox>> {
        val from = column()!!; val foot = h - PlayBar.room(spec())
        fun on(of: (SemanticsNode) -> Boolean) = nodes().filter(of).map(::box).filter { it.l > from && it.cy < foot && it.w > 0f && it.t > 100f }
        return on { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "3:21" } == true } to on { n -> androidx.compose.ui.semantics.SemanticsActions.OnClick in n.config && box(n).let { abs(it.w - 40f) < 0.6f && abs(it.h - 40f) < 0.6f } }
    }
    /** (user 12-29, 26.1229.4) Nothing of a song's row is under the panel; [length]: the page has the room to say how long its songs are. */
    protected fun endsBeside(what: String, length: Boolean) {
        // (beside it an upright page's cover leaves its songs under the page's foot: pulled up first)
        val edge = SidePane.box(spec()).l; val x = (column()!! + edge) / 2f
        fun pull(dy: Float) { down(x to if (dy < 0f) h * 0.6f else h * 0.2f); frame(2); move(0f, dy, 20); repeat(8) { frame() }; up(); settle(900) }
        pull(-h * 0.45f)
        val (l, more) = rowEnds()
        if (length) assertTrue("$what: the songs' lengths are there", l.isNotEmpty())
        assertTrue("$what: the songs' ⋮ are there", more.isNotEmpty())
        // (and they go all the way to it: the page has the width the panel leaves, no more and no less)
        assertTrue("$what: ${(l + more).maxOf { it.r }} beside $edge", (l + more).maxOf { it.r } in edge - 30f..edge + 0.5f)
        pull(h * 0.55f); pull(h * 0.55f)
    }

    /** Where the button that folds the column, its 🔍 and its places have their icons: the same with its names and as a rail (user 2027-01-02 "메뉴 버튼 위치가 안맞음"). */
    protected fun spots(): List<Pair<Float, Float>> {
        val from = LibraryColumn.RAIL_W / 2f
        fun at(tags: String): List<Pair<Float, Float>> = boxes(tags).map { from to it.cy }.distinct()
        // (each form has its own; what stands in the window is the same height in both)
        return (at(TAG_COLUMN_FOLD) + (at(TAG_COLUMN_SEARCH) + at(TAG_COLUMN_FIND)).distinct() + at(TAG_COLUMN_PLACE)).distinctBy { Math.round(it.second) }
    }
    protected fun stays(what: String, was: List<Pair<Float, Float>>) {
        val now = spots(); assertEquals("$what: $now, was $was", was.size, now.size)
        for ((a, b) in was.zip(now)) assertEquals("$what: $now, was $was", a.second, b.second, 0.6f)
        assertEquals("$what: the button", LibraryColumn.RAIL_W / 2f, box(tagged(TAG_COLUMN_FOLD).single()).cx, 0.6f)
    }
    /** ("시작점이 홈 글자랑 안맞음") Its first row is level with the page's title. */
    protected fun inLine(what: String) {
        val title = nodes().last { n -> words(n).singleOrNull() == str(NavTabs.label(NavTabs.HOME, m.mode)) && n.children.isEmpty() && box(n).let { it.t < 130f && it.h > 24f && it.l > column()!! } }.let(::box)
        assertEquals("$what: level with $title", title.cy, box(tagged(TAG_COLUMN_FOLD).single()).cy, 1f)
    }
    protected fun focused() = tagged(Dock.TAG_SEARCH_FIELD).any { it.config.getOrNull(SemanticsProperties.Focused) == true }

    /** Where the tablet's player stands alone, and with a panel. */
    protected fun lines() = SplitShare.lines(kind(), spec())

    /** A finger takes the handle to where the player has [share] of the window; [each] frame of it, and then of the way it goes on by itself. */
    protected fun handle(share: Float, held: () -> Unit = {}, after: () -> Unit = {}) {
        val from = lay().let { (it.band ?: it.handle)!!.cx } to h / 2f
        down(from); frame(3)
        move(-(share - share()) * (w - SplitShare.BAND), 0f, 30, held)
        repeat(8) { frame(); held() }
        up()
        repeat(80) { frame(); after() }
        settle(600)
    }
}

/**
 * The library's column at the left of a tablet on its side, in the whole app (user card 2026-12-27 10:32 KST "② 열 + 재생 막대
 * + 곡 표"): with its names, whatever plays beside the page; the player comes over it; and nowhere else.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1400dp-night-mdpi")
class ColumnShellTest : TabletRig() {
    /** With its names, the panel beside the page open or not, in the smallest window that has it too; the player comes over it and leaves it as it is. */
    @Test fun itStandsWhereThePagesHaveTheRoom() {
        tablet()
        for ((a, b) in listOf(1400f to 876f, 1200f to 800f)) {
            device("tablet", a, b); resize(a, b); at(0f)
            val named = LibraryColumn.NAMED_W
            assertEquals("with its names", named, column()!!, 1f); assertEquals("the page ends at the window's side", w, pageEnd(), 1f)
            motion.openAside(SideTab.LYRICS)
            repeat(80) { frame(); assertEquals("as the panel comes", named, column()!!, 0.5f) }; settle(600)
            assertTrue("the page has room beside the panel: ${pageEnd() - named}", pageEnd() - named >= 500f)
            motion.run(motion.open, 1f)
            repeat(80) { frame(); column()?.let { assertEquals("under the player", named, it, 0.5f) } }; settle(600)
            assertEquals("over the whole window", 1f, share(), 0f)
            motion.run(motion.open, 0f); settle(1400); assertEquals(named, column()!!, 1f)
            motion.shutAside(); settle(1000)
        }
        done()
    }

    /** The upright tablet, a window under 1200dp, the folds and the phones have the tabs at the foot, as ever. */
    @Test fun nowhereElse() {
        boot(1400f, 876f)
        m.select(Tab.HOME)
        for ((name, long, short) in listOf(Triple("tablet", 1400f, 876f), Triple("tablet_small", 1199f, 750f), Triple("fold_ultra", 823f, 707f), Triple("wide_fold", 932f, 704f), Triple("phone", 891f, 411f))) {
            device(name, long, short)
            for ((a, b) in listOf(long to short, short to long)) {
                resize(a, b)
                val has = name == "tablet" && a > b
                for (open in listOf(0f, 1f)) {
                    at(open); Dock.drawnLens = Float.NaN; look(whole)
                    if (open == 1f && !kind().split) continue
                    assertEquals("$name $a × $b, open $open: the column", has, column() != null)
                    assertEquals("$name $a × $b, open $open: the tabs", !has, !Dock.drawnLens.isNaN())
                }
            }
        }
        done()
    }

    @Test fun itsRowsOpenTheirPages() {
        tablet(); at(0f)
        val home = str(NavTabs.label(NavTabs.HOME, m.mode)); val explore = str(R.string.tab_explore)
        assertEquals("the places of the bar, in their order, without the library", m.nav.places.value.filter { it != NavTabs.LIBRARY }.map { str(NavTabs.label(it, m.mode)) }, tagged(TAG_COLUMN_PLACE).map { words(it).single() })
        assertTrue("home is where the user is", on(row(TAG_COLUMN_PLACE, home)))
        tapOn(row(TAG_COLUMN_PLACE, explore))
        assertEquals(Tab.EXPLORE, m.tab); assertTrue(on(row(TAG_COLUMN_PLACE, explore))); assertFalse(on(row(TAG_COLUMN_PLACE, home)))
        // (the liked songs first, then the lists as the library has them)
        val lists = tagged(TAG_COLUMN_LIST)
        assertEquals(listOf("드라이브", "Workout", "Chill"), lists.map { words(it).first() })
        assertTrue("the liked songs over them", box(tagged(TAG_COLUMN_LIKED).single()).b <= box(lists.first()).t + 0.5f)
        for (n in lists + tagged(TAG_COLUMN_LIKED) + tagged(TAG_COLUMN_PLACE)) assertTrue("a finger has room on it: ${box(n)}", box(n).h >= 48f)
        tapOn(row(TAG_COLUMN_LIST, "Workout"))
        assertEquals(Tab.LIBRARY, m.tab); assertEquals("spotify:playlist:p2", (m.stack().single() as Route.Detail).item.uri)
        assertTrue("the row of the page that is open", on(row(TAG_COLUMN_LIST, "Workout")))
        assertTrue("and none of the places", tagged(TAG_COLUMN_PLACE).none(::on))
        tapOn(tagged(TAG_COLUMN_LIKED).single())
        assertEquals("liked", (m.stack().single() as Route.Listing).kind); assertTrue(on(tagged(TAG_COLUMN_LIKED).single()))
        // (a list's menu by a long press; the page stays)
        val at = box(row(TAG_COLUMN_LIST, "Chill"))
        down(at.cx to at.cy); repeat(16) { Thread.sleep(50); frame(2) } // (a long press goes by the wall's clock)
        assertEquals("its menu", "Chill", m.menu.item?.title)
        up(); settle(300); m.menu.close(); settle(500)
        // (the albums: no liked songs; the choice is kept)
        val albums = textIn(str(R.string.lib_albums), LBox(0f, 0f, LibraryColumn.NAMED_W, h))!!
        tap(albums.first, albums.second); settle(900)
        assertEquals(listOf("I've IVE", "THE BOOK"), tagged(TAG_COLUMN_LIST).map { words(it).first() })
        assertTrue(tagged(TAG_COLUMN_LIKED).isEmpty())
        tapOn(row(TAG_COLUMN_LIST, "THE BOOK")); assertEquals("spotify:album:b2", (m.stack().single() as Route.Detail).item.uri)
        done()
    }

    /** What plays from one of them is marked there, as bars beside its name. */
    @Test fun whatPlaysIsMarked() {
        tablet(); at(0f)
        assertTrue(tagged(TAG_COLUMN_PLAYS).isEmpty())
        fun from(uri: String) = app.store.update { it.copy(context = PlayContext(ContextKind.PLAYLIST, "x", uri = uri)) }
        from("spotify:playlist:p2"); settle(600)
        assertTrue("on its row", box(tagged(TAG_COLUMN_PLAYS).single()).let { b -> box(row(TAG_COLUMN_LIST, "Workout")).let { b.t >= it.t && b.b <= it.b } })
        from("spotify:user:me:collection"); settle(600)
        assertTrue("the liked songs", box(tagged(TAG_COLUMN_PLAYS).single()).let { b -> box(tagged(TAG_COLUMN_LIKED).single()).let { b.t >= it.t && b.b <= it.b } })
        done()
    }

    /** The search field at the column's top opens the search page, and is what is written in there. */
    @Test fun theFieldGoesWithTheColumn() {
        tablet(); at(0f)
        val top = box(tagged(TAG_COLUMN_SEARCH).single())
        tap(top.cx, top.cy)
        assertEquals("a tap on the field", Tab.SEARCH, m.tab); assertTrue("it is written in", focused())
        val field = tagged(Dock.TAG_SEARCH_FIELD).single()
        assertTrue("in its place ${box(field)} in $top", box(field).let { it.l >= top.l && it.r <= top.r && abs(it.cy - top.cy) <= 1f })
        tapOn(row(TAG_COLUMN_PLACE, str(NavTabs.label(NavTabs.HOME, m.mode))))
        assertEquals(Tab.HOME, m.tab); assertFalse("left, it is not written in", focused())
        done()
    }
}
