package com.oneuibook.siren.next.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import com.oneuibook.siren.next.UNFOLD_FULL
import com.oneuibook.siren.next.UNFOLD_PLAYER
import com.oneuibook.siren.next.browse.Composed
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.ci.Conditions
import com.oneuibook.siren.next.layout.LibraryColumn
import com.oneuibook.siren.next.layout.PcView
import com.oneuibook.siren.next.settings.Ground
import com.oneuibook.siren.next.settings.pcView
import org.junit.After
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
 * The whole app as its window becomes another (user 2027-01-02 12:14 KST "화면간에 전환 안끊길수 있나", "걍 모든 전환, 가로 세로 등등"; docs/DESIGN.md §9,
 * "창이 바뀔 때"): what the user saw of the player is there in the first frame of the new window and moves no more, there and back shows what was
 * there, and the page, what it had been pulled to and the search field's words are the same ones.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1400dp-night-mdpi")
class CiderMotionPassageTest : TabletRig() {
    @After fun asItWas() { pcView(m.prefs, null); m.prefs.edit().remove(UNFOLD_PLAYER).apply() }

    private val side = 1400f to 876f
    private fun fold(w0: Float, h0: Float, name: String, column: Boolean = false) {
        becomes(null, w0 to h0); boot(w0, h0); device(name, maxOf(w0, h0), minOf(w0, h0)); Ground.set(m.prefs, Ground.NONE); pcView(m.prefs, if (column) PcView.AUTO else null)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }
        m.select(Tab.HOME); settle(900)
    }
    private fun tabs(): Boolean { Dock.drawnLens = Float.NaN; look(whole); return !Dock.drawnLens.isNaN() }

    private fun standing() = listOf(motion.open, motion.expand, motion.aside, motion.lyrics, motion.sheet)
    private fun where() = "open ${motion.open.value} expand ${motion.expand.value} lyrics ${motion.lyrics.value} sheet ${motion.sheet.value} aside ${motion.aside.value}, ${Conditions.window()}"
    private fun pages(what: String) { assertEquals("$what: the pages, ${where()}", 0f, motion.open.value, 0f); assertTrue("$what: the tabs", tabs()); assertTrue("$what: the music bar", bar(w).mini != null) }
    private fun beside(what: String) { assertTrue("$what: ${where()}", kind().split); assertEquals("$what: ${where()}", 1f, motion.open.value, 0f); assertEquals("$what: ${where()}", 0f, motion.expand.value, 0f) }
    private fun over(what: String) { assertEquals("$what: over the window, ${where()}", 1f, motion.open.value, 0f); if (kind().split) assertEquals("$what: ${where()}", 1f, motion.expand.value, 0f) }
    private fun column(what: String, panel: SideTab?) {
        assertEquals("$what: no player over it, ${where()}", 0f, motion.open.value, 0f); assertTrue("$what: the column", column() != null); assertEquals("$what: the row that plays", 1, boxes(PlayBar.TAG).size); assertFalse("$what: no tabs", tabs())
        assertEquals("$what: the panel, ${where()}", panel, motion.asideOpen); assertEquals(if (panel != null) 1f else 0f, motion.aside.value, 0f)
    }

    /** A frame, laid out as the device lays it out: what the window's size decides is composed there. */
    private fun whole() { frame(); root(act.window.decorView)!!.measureAndLayoutForTest() }
    /** On to the first frame the app has made for a window of [to]. */
    private fun made(to: Pair<Float, Float>) {
        fun there() = Conditions.window().startsWith("window ${Math.round(to.first)} x ${Math.round(to.second)} dp")
        var n = 0; while (!there()) { assertTrue("no window of $to after $n frames: ${Conditions.window()}", n++ < 3); whole() }
    }

    private fun foot() = look(com.oneuibook.siren.next.layout.Box(0f, h - 150f, w, h))
    /** The window's foot in the first frame of the last [turn]. */
    private lateinit var foot: Look

    /** The window becomes [to], on the [screen]: all of it stands in its first frame, and nothing moves after it. */
    private fun turn(to: Pair<Float, Float>, screen: Pair<Float, Float>? = null, pages: Int = 2) {
        val made = Composed.pages; val tab = m.tab; val depth = m.stack().size
        becomes(to, screen); made(to); nodes()
        foot = foot()
        val first = standing().map { it.value }; val what = "${to.first.toInt()} x ${to.second.toInt()}"
        assertTrue("$what: nothing is on its way, ${where()}", standing().none { it.isRunning } && first.all { it == 0f || it == 1f })
        repeat(60) { whole(); assertEquals("$what: moved after ${it + 2} frames, ${where()}", first, standing().map { a -> a.value }) }
        settle(1200); assertEquals("$what: ${where()}", first, standing().map { it.value })
        assertTrue("$what: the pages are made ${Composed.pages - made} times for it", Composed.pages - made <= pages)
        assertEquals(tab, m.tab); assertEquals(depth, m.stack().size)
    }

    // ---- a foldable's inner screen, turned

    @Test fun turnedWithThePagesAndBack() {
        fold(704f, 933f, "wide_fold"); at(0f); pages("upright")
        turn(933f to 704f); beside("sideways"); turn(704f to 933f); pages("upright again")
        turn(933f to 704f); beside("sideways again")
        // (shut there by hand it stays shut, whatever was before; and on its side again a split shows what plays, as ever)
        motion.run(motion.open, 0f); settle(900); turn(704f to 933f); pages("shut by hand"); turn(933f to 704f); assertEquals("as it was left", 0f, motion.open.value, 0f)
        done()
    }

    @Test fun turnedWithThePlayerAndBack() {
        fold(704f, 933f, "wide_fold"); at(1f); over("upright")
        turn(933f to 704f); beside("sideways"); turn(704f to 933f); over("upright again")
        // (its lyrics opened on the way stay open)
        turn(933f to 704f); motion.toggleLyrics(); settle(900); turn(704f to 933f); over("with its lyrics"); assertEquals(1f, motion.lyrics.value, 0f)
        // (over the whole window there too, by hand: it stays)
        turn(933f to 704f); motion.run(motion.expand, 1f); settle(900); turn(704f to 933f); over("from the whole window"); turn(933f to 704f); over("and back")
        done()
    }

    @Test fun turnedWithThePlayerBesideAndBack() {
        fold(933f, 704f, "wide_fold"); at(1f); beside("sideways")
        turn(704f to 933f); pages("upright")
        val off = foot.off(foot()); assertTrue("the music bar is there from the first frame: $off", off < 1f)
        turn(933f to 704f); beside("sideways again")
        done()
    }

    /** With the user's switch on: 폴드 울트라 at the user's display size, a split upright and the column on its side. */
    @Test fun turnedWithTheColumnAndBack() {
        fold(873f, 750f, "fold_ultra", column = true); at(0f); if (motion.asideOpen != null) { motion.shutAside(); settle(1400) }
        column("sideways", null); turn(750f to 873f); beside("upright"); turn(873f to 750f); column("sideways again", null)
        motion.openAside(SideTab.QUEUE); settle(1400)
        turn(750f to 873f); beside("upright, the queue"); assertEquals(1f, motion.sheet.value, 0f); assertFalse(motion.info); turn(873f to 750f); column("the queue again", SideTab.QUEUE)
        // (the lyrics in its place, upright: they are what the panel has then)
        turn(750f to 873f); motion.sheetUpOrDown(); settle(900); motion.toggleLyrics(); settle(900); assertEquals(1f, motion.lyrics.value, 0f); assertEquals(0f, motion.sheet.value, 0f)
        turn(873f to 750f); column("the lyrics", SideTab.LYRICS)
        done()
    }

    // ---- folded and unfolded: the display and the window's size, together or one before the other

    @Test fun foldedInWhateverOrderItArrives() {
        val inner = 823f to 707f; val cover = 369f to 905f
        fold(inner.first, inner.second, "fold_ultra")
        fun pass(to: Pair<Float, Float>, order: Int) {
            when (order) { 0 -> becomes(to, to); 1 -> { becomes(to); whole(); whole(); becomes(null, to) }; else -> { becomes(null, to); whole(); whole(); becomes(to) } }
            // (the display last: the rig gives it from outside the shell, which reads it a frame or two after)
            made(to); if (order == 1) repeat(2) { whole() }; nodes(); val first = standing().map { it.value }; repeat(40) { whole(); assertEquals("order $order: ${where()}", first, standing().map { a -> a.value }) }; settle(900)
        }
        for (order in 0..2) {
            at(1f); pass(cover, order); pages("order $order, out of the split"); pass(inner, order); beside("order $order, unfolded")
            at(1f, expand = 1f); pass(cover, order); over("order $order, out of the whole window"); pass(inner, order); over("order $order, unfolded to it")
            // (opened on the cover screen: as the user's setting says, and folded out of the split the pages, 12-06)
            at(1f); pass(cover, order); motion.run(motion.open, 1f); settle(900); pass(inner, order); beside("order $order, opened outside"); pass(cover, order); pages("order $order, and folded")
            m.prefs.edit().putString(UNFOLD_PLAYER, UNFOLD_FULL).apply()
            motion.run(motion.open, 1f); settle(900); pass(inner, order); over("order $order, the setting's whole window")
            m.prefs.edit().remove(UNFOLD_PLAYER).apply()
        }
        done()
    }

    /**
     * 와이드 폴드, its inner window as wide as a tablet's with the library's column: with the cover screen's sides told a frame before the
     * window's own, or after them, it is never taken for one, and what stood beside the pages is not a panel's (2027-01-02, while this was made: it was, and
     * the panel stayed open for whatever had one next).
     */
    @Test fun aWideFoldIsNoTabletOnTheWay() {
        val inner = 933f to 704f; val cover = 475f to 751f
        fold(inner.first, inner.second, "wide_fold")
        for (order in 1..2) for (to in listOf(cover, inner)) {
            at(1f)
            fun sound() { val at = Conditions.window(); assertTrue("order $order to $to: $at", "tablet" !in at); assertTrue("order $order to $to: a panel, $at", !motion.asideWanted) }
            if (order == 1) becomes(to) else becomes(null, to)
            repeat(3) { whole(); sound() }
            if (order == 1) becomes(null, to) else becomes(to)
            repeat(12) { whole(); sound() }
            settle(600)
            if (to == cover) pages("order $order, folded") else beside("order $order, unfolded")
        }
        done()
    }

    // ---- a tablet's window made another size (split screen, a pop-up), and turned

    @Test fun aTabletsWindowNarrowedAndBack() {
        tablet(); at(0f); settle(900)
        // (the same mode from 840dp on; under it the player stands beside the pages, as on a foldable that size)
        column("whole", null); turn(1100f to 876f); column("narrower", null); turn(side); column("whole again", null)
        turn(800f to 700f); beside("small"); turn(1100f to 876f); column("narrower again", null); turn(800f to 700f); beside("small again"); turn(side); column("whole after it", null)
        turn(876f to 1400f); turn(side); column("turned and back", null)
        motion.run(motion.open, 1f); settle(900); over("the player"); turn(1100f to 876f); over("narrower, the player"); turn(800f to 700f); over("small, the player"); turn(side); over("the player again")
        done()
    }

    @Test fun aTabletsLyricsPanelGoesAlong() {
        tablet(); at(0f); settle(900); motion.openAside(SideTab.LYRICS); settle(1400); column("whole", SideTab.LYRICS)
        // (since the column goes out to its names in a quarter of a second, [ColumnFold], the page is laid out once more as it is there)
        turn(1100f to 876f); column("narrower", SideTab.LYRICS); assertEquals("the column is a rail for it", LibraryColumn.RAIL_W, column()!!, 1f); turn(side, pages = 3); column("whole", SideTab.LYRICS)
        turn(800f to 700f); beside("small"); assertEquals("its lyrics are open in the player", 1f, motion.lyrics.value, 0f)
        turn(side); column("whole again", SideTab.LYRICS)
        turn(876f to 1400f); assertEquals(0f, motion.open.value, 0f); turn(side); column("turned and back", SideTab.LYRICS)
        done()
    }

    /** Drawn along a border the window is one thing. At 840: the column stays at 839, and at 841 the split it has become does. */
    @Test fun alongTheBorderItStays() {
        tablet(); at(0f); settle(900)
        fun kindNow() = Conditions.window().substringAfter("dp, ").substringBefore(',')
        turn(841f to 700f, pages = 2)
        for (w1 in listOf(839f, 841f, 839f, 820f, 841f)) { turn(w1 to 700f, pages = 2); assertEquals("$w1", "tablet_wide", kindNow()); column("$w1", null); assertEquals("the page ends at the window's side", w1, pageEnd(), 1f) }
        turn(810f to 700f); assertEquals("fold_split", kindNow()); beside("810"); assertNull(column())
        for (w1 in listOf(839f, 841f, 860f)) { turn(w1 to 700f, pages = 2); assertEquals("$w1", "fold_split", kindNow()); assertNull("$w1", column()); assertEquals("${where()}", 1f, motion.open.value, 0f); assertTrue(boxes(PlayBar.TAG).isEmpty()) }
        turn(870f to 700f); assertEquals("tablet_wide", kindNow()); column("870", null)
        done()
    }

    /** And at 1200, with what plays beside the page: the column keeps its names at 1199, and is still a rail at 1201 once it has become one. */
    @Test fun alongTheNamesBorderItStays() {
        tablet(); at(0f); settle(900); motion.openAside(SideTab.QUEUE); settle(1400)
        turn(1201f to 876f)
        for (w1 in listOf(1199f, 1201f, 1180f, 1201f)) { turn(w1 to 876f); column("$w1", SideTab.QUEUE); assertEquals("$w1: its names", LibraryColumn.NAMED_W, column()!!, 1f) }
        turn(1170f to 876f); column("1170", SideTab.QUEUE); assertEquals("1170: a rail", LibraryColumn.RAIL_W, column()!!, 1f)
        for (w1 in listOf(1199f, 1201f, 1220f)) { turn(w1 to 876f); column("$w1", SideTab.QUEUE); assertEquals("$w1: a rail", LibraryColumn.RAIL_W, column()!!, 1f) }
        turn(1230f to 876f, pages = 3); column("1230", SideTab.QUEUE); assertEquals("1230: its names", LibraryColumn.NAMED_W, column()!!, 1f)
        done()
    }

    // ---- what the pages had

    /** The first words of the page under its head, and where: how far it is pulled. */
    private fun mark() = nodes().mapNotNull { n -> words(n).firstOrNull()?.takeIf { n.children.isEmpty() && it.length in 2..24 }?.let { it to box(n) } }
        .filter { it.second.t > 140f && it.second.t < h - 160f && it.second.l < w * 0.45f }.minByOrNull { it.second.t }

    @Test fun thePageAndTheFieldAreTheSame() {
        fold(704f, 933f, "wide_fold"); at(0f)
        // (pulled up a little, and there again after)
        down(300f to 700f); frame(2); move(0f, -260f, 20); repeat(10) { frame() }; up(); settle(900)
        val was = mark()!!; turn(933f to 704f); turn(704f to 933f); val now = mark()!!
        assertEquals("pulled as far", was.first, now.first); assertEquals("pulled as far", was.second.t, now.second.t, 1f)
        // (the search field: its words, and the finger's place in it)
        m.select(Tab.SEARCH); settle(900)
        fun field() = nodes().single { it.config.getOrNull(SemanticsProperties.EditableText) != null }
        tapOn(field()); field().config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("blue")); settle(900)
        fun says() = field().config.let { it[SemanticsProperties.EditableText].text to it.getOrNull(SemanticsProperties.Focused) }
        val said = says(); assertEquals("blue", said.first)
        for (to in listOf(933f to 704f, 704f to 933f)) { turn(to, pages = 3); assertEquals("$to", said, says()) }
        done()
    }
}
