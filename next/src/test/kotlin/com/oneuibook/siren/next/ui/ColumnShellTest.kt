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
 * + 곡 표"): with its names while the player is down or in its own place, icons beside a wider one; and nowhere else.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1400dp-night-mdpi")
class ColumnShellTest : TabletRig() {
    @Test fun itStandsWhereThePagesHaveTheRoom() {
        tablet()
        val named = LibraryColumn.NAMED_W - 6f; val rail = LibraryColumn.RAIL_W - 6f
        at(0f); assertEquals("with its names, the player down", named, column()!!, 1f)
        val pageDown = pageEnd()
        at(1f); assertEquals("and beside the player alone", named, column()!!, 1f)
        val beside = pageEnd()
        assertEquals("the page ends at the window's side", w, pageDown, 1f)
        assertEquals("and at the player's", (w - SplitShare.BAND) * (1f - lines()[0]), beside, 1f)
        // (the handle takes it along towards the rail and back: with the player all the way, never by itself)
        val out = ArrayList<Pair<Float, Float>>(); val back = ArrayList<Pair<Float, Float>>(); val from = pane(); val to = w - (w - SplitShare.BAND) * lines()[1]
        handle(0.6f, { out += pane() to column()!! }) { back += pane() to column()!! }
        assertEquals("its names again beside the player in its place", named, column()!!, 1f)
        assertTrue("one way: $out", out.zipWithNext().all { (a, b) -> b.second <= a.second + 0.5f } && out.count { it.second > rail + 2f && it.second < named - 2f } >= 15)
        assertTrue("and back: $back", back.zipWithNext().all { (a, b) -> b.second >= a.second - 0.5f } && back.count { it.second > rail + 2f && it.second < named - 2f } >= 15)
        // (the touch is seen a frame later)
        for ((edge, at) in out + back) assertEquals("the player from $edge on: $out $back", rail + (named - rail) * ((edge - to) / (from - to)).coerceIn(0f, 1f), at, 12f)
        motion.run(motion.lyrics, 1f); settle(1600)
        assertEquals("the lyrics have widened the player", lines()[1], share(), 0.001f)
        assertEquals("a rail beside it", rail, column()!!, 1f)
        motion.run(motion.lyrics, 0f); settle(1600)
        assertEquals(named, column()!!, 1f)
        motion.run(motion.lyrics, 1f); settle(1600)
        assertEquals(rail, column()!!, 1f)
        // (down it has its names again, and goes there and back with the player)
        val down = ArrayList<Float>()
        motion.run(motion.open, 0f); repeat(120) { frame(); down += column()!! }; settle(600)
        assertEquals("the player down", named, column()!!, 1f)
        assertTrue("one way: $down", down.zipWithNext().all { (a, b) -> b >= a - 0.5f && b - a < 60f })
        motion.run(motion.open, 1f); settle(1400)
        assertEquals("with the lyrics as they were", rail, column()!!, 1f)
        handle(lines()[0]); assertEquals("its names again", named, column()!!, 1f)
        done()
    }

    /** The upright tablet, a window under 1200dp and the phones have the tabs at the foot, as ever; so has an unfolded foldable beside its player ([CiderMotionFoldColumnTest]). */
    @Test fun nowhereElse() {
        boot(1400f, 876f)
        m.select(Tab.HOME)
        for ((name, long, short) in listOf(Triple("tablet", 1400f, 876f), Triple("tablet_small", 1199f, 750f), Triple("fold_ultra", 823f, 707f), Triple("wide_fold", 932f, 704f), Triple("phone", 891f, 411f))) {
            device(name, long, short)
            for ((a, b) in listOf(long to short, short to long)) {
                resize(a, b)
                for (open in listOf(0f, 1f)) {
                    val has = name == "tablet" && a > b || name == "wide_fold" && a > b && open == 0f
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

    /** What plays from one of them is marked there, as bars beside its name and as a ring round its cover on the rail. */
    @Test fun whatPlaysIsMarked() {
        tablet(); at(0f)
        assertTrue(tagged(TAG_COLUMN_PLAYS).isEmpty())
        fun from(uri: String) = app.store.update { it.copy(context = PlayContext(ContextKind.PLAYLIST, "x", uri = uri)) }
        from("spotify:playlist:p2"); settle(600)
        assertTrue("on its row", box(tagged(TAG_COLUMN_PLAYS).single()).let { b -> box(row(TAG_COLUMN_LIST, "Workout")).let { b.t >= it.t && b.b <= it.b } })
        at(1f, lyrics = 1f); settle(1500)
        assertTrue("on its cover", box(tagged(TAG_COLUMN_PLAYS).single()).let { b -> box(row(TAG_COLUMN_LIST, "Workout")).let { b.t >= it.t && b.b <= it.b } })
        from("spotify:user:me:collection"); settle(600)
        assertTrue("the liked songs", box(tagged(TAG_COLUMN_PLAYS).single()).let { b -> box(tagged(TAG_COLUMN_LIKED).single()).let { b.t >= it.t && b.b <= it.b } })
        done()
    }

    /** The search field at the column's top opens the search page; by the rail it is a pill at the page's foot, 🔍 opens it. */
    @Test fun theFieldGoesWithTheColumn() {
        tablet(); at(0f)
        val top = box(tagged(TAG_COLUMN_SEARCH).single())
        tap(top.cx, top.cy)
        assertEquals("a tap on the field", Tab.SEARCH, m.tab); assertTrue("it is written in", focused())
        val field = tagged(Dock.TAG_SEARCH_FIELD).single()
        assertTrue("in its place ${box(field)} in $top", box(field).let { it.l >= top.l && it.r <= top.r && abs(it.cy - top.cy) <= 1f })
        tapOn(row(TAG_COLUMN_PLACE, str(NavTabs.label(NavTabs.HOME, m.mode))))
        assertEquals(Tab.HOME, m.tab); assertFalse("left, it is not written in", focused())
        // (by the rail)
        at(1f, lyrics = 1f); settle(1500)
        assertTrue("no field at its top", tagged(TAG_COLUMN_SEARCH).isEmpty() && tagged(Dock.TAG_SEARCH_FIELD).isEmpty())
        tapOn(tagged(TAG_COLUMN_FIND).single())
        assertEquals(Tab.SEARCH, m.tab)
        val pages = (w - SplitShare.BAND) * (1f - share())
        val low = box(tagged(Dock.TAG_SEARCH_FIELD).single())
        assertTrue("one field, at the page's foot $low", low.t > h - 90f && low.b < h && low.l > LibraryColumn.RAIL_W && low.r < pages)
        tapOn(tagged(TAG_COLUMN_FIND).single()); assertTrue("🔍 again: to write", focused())
        // (the player goes down as it is written in: the field is the column's again, and written in)
        motion.run(motion.open, 0f); settle(1500)
        assertTrue("at the top, still written in", focused() && box(tagged(Dock.TAG_SEARCH_FIELD).single()).b < top.b + 1f)
        done()
    }

    /**
     * A panel that takes the pane along (docs/DESIGN.md §9, [PagesStep]): the pages are laid out for the end of the way in its first
     * frames, under a picture of what they were, and the column with them in the same one. By a glide of its own it was there twice.
     */
    @Test fun onAPanelsWayItIsThereWithThePages() {
        tablet(); at(1f)
        val named = LibraryColumn.NAMED_W - 6f; val rail = LibraryColumn.RAIL_W - 6f
        fun step(what: String, from: Float, to: Float, start: () -> Unit) {
            look(whole) // (drawn, as a window that is looked at is: the picture is of that)
            val seen = arrayListOf(column()!! to pageEnd()); start()
            repeat(80) { frame(); look(LBox(0f, 0f, 20f, 20f)); seen += column()!! to pageEnd() }
            settle(600)
            assertEquals(what, from, seen.first().first, 1f); assertEquals(what, to, column()!!, 1f)
            assertTrue("$what: at one end or the other $seen", seen.all { (c, _) -> abs(c - from) <= 1f || abs(c - to) <= 1f })
            val turns = seen.zipWithNext().withIndex().filter { (_, p) -> abs(p.first.first - p.second.first) > 1f }.map { it.index }
            val laid = seen.zipWithNext().withIndex().filter { (_, p) -> abs(p.first.second - p.second.second) > 1f }.map { it.index }
            assertEquals("$what: once $turns", 1, turns.size)
            // (the account's button takes its place a frame after the page has: past the edge the pages are seen to)
            assertTrue("$what: in the frame the page is another, $turns in $laid ${seen.map { it.second }}", laid.first() == turns.single() && laid.last() <= laid.first() + 1)
            assertTrue("$what: as it sets out $turns", turns.single() <= 4)
        }
        step("the lyrics", named, rail) { motion.toggleLyrics() }
        assertEquals(lines()[1], share(), 0.001f)
        step("shut", rail, named) { motion.toggleLyrics() }
        assertEquals(lines()[0], share(), 0.001f)
        // (turned round: it stays as the pages are laid out until what they were is there again)
        look(whole); val seen = ArrayList<Float>()
        motion.toggleLyrics(); repeat(14) { frame(); look(LBox(0f, 0f, 20f, 20f)); seen += column()!! }
        assertTrue("on its way ${motion.lyrics.value}", motion.lyrics.value in 0.1f..0.95f)
        motion.toggleLyrics(); repeat(80) { frame(); look(LBox(0f, 0f, 20f, 20f)); seen += column()!! }
        settle(600)
        assertEquals("there and back in two $seen", 2, seen.zipWithNext().count { (a, b) -> abs(a - b) > 1f } + if (abs(seen.first() - named) > 1f) 1 else 0)
        assertTrue("$seen", seen.all { abs(it - named) <= 1f || abs(it - rail) <= 1f })
        assertEquals(named, column()!!, 1f); assertEquals(lines()[0], share(), 0.001f)
        // (and the handle after it takes it along again)
        val held = ArrayList<Float>(); handle(0.5f) { held += column()!! }
        assertTrue("a glide: $held", held.count { it > rail + 2f && it < named - 2f } >= 5)
        done()
    }

    /** The player's way: the page is laid out once at its end, and nothing at its left end jumps on the way. */
    @Test fun thePageGoesWithTheColumn() {
        tablet()
        // (a window whose player leaves the column no room for its names, 1200 × 800: it goes to the rail with the player alone)
        device("tablet_small", 1200f, 800f); resize(1200f, 800f)
        at(1f); assertFalse("a rail beside the player", LibraryColumn.named(SplitShare.pageWidths(kind(), spec())[0])); at(0f)
        fun title() = box(nodes().last { n -> words(n).firstOrNull() == str(NavTabs.label(NavTabs.HOME, m.mode)) && box(n).l > column()!! + 12f && n.config.getOrNull(SemanticsProperties.Text) != null }).l
        val gap = title() - column()!!
        for (to in listOf(1f, 0f)) {
            motion.run(motion.open, to)
            repeat(130) { frame(); look(LBox(0f, 0f, 20f, 20f)); assertEquals("open ${motion.open.value}: the page is beside the column", gap, title() - column()!!, 1.5f) }
            settle(500)
        }
        done()
    }
}
