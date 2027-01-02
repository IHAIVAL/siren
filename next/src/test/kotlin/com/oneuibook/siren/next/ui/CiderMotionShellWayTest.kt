package com.oneuibook.siren.next.ui

import android.provider.Settings
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.TAG_BAR_WAY
import com.oneuibook.siren.next.browse.Composed
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.ci.Conditions
import com.oneuibook.siren.next.layout.LibraryColumn
import com.oneuibook.siren.next.layout.PlateauRows
import com.oneuibook.siren.next.layout.PcView
import com.oneuibook.siren.next.settings.Ground
import com.oneuibook.siren.next.settings.pcView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The tabs at the foot and the library's column, the one coming in the place of the other ([ShellWay]; user 2027-01-02 "일반모드와 태블릿 모드
 * 자동전환", "걍 모든 전환"): made another size the window goes over from the one to the other in a quarter of a second, each part of it one way and
 * in small steps, and the page with them; at a turn or a fold, which the system shows, it is there in the first frame.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1400dp-night-mdpi")
class CiderMotionShellWayTest : TabletRig() {
    private fun animations(on: Boolean) { Settings.Global.putFloat(org.robolectric.RuntimeEnvironment.getApplication().contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, if (on) 1f else 0f) }
    @After fun asItWas() { pcView(m.prefs, null); animations(true) }

    private val side = 1400f to 876f
    private fun whole() { frame(); root(act.window.decorView)!!.measureAndLayoutForTest() }
    private fun made(to: Pair<Float, Float>) {
        fun there() = Conditions.window().startsWith("window ${Math.round(to.first)} x ${Math.round(to.second)} dp")
        var n = 0; while (!there()) { assertTrue("no window of $to after $n frames: ${Conditions.window()}", n++ < 3); whole() }
    }

    /** What is seen of it: where the column ends, how far down the tabs have gone and how far the row that plays has still to rise, and the page's own left and right ends, dp. */
    private inner class At {
        val column = column()?.coerceAtLeast(0f) ?: 0f
        val tabs: Float? = tagged(TAG_BAR_WAY).lastOrNull()?.let { box(it).t } ?: if (column() == null) 0f else null
        val row: Float? = boxes(PlayBar.TAG).lastOrNull()?.t
        val avatar = pageEnd()
        val title = nodes().first { "홈" in words(it) && it.children.isEmpty() && box(it).t < 80f && box(it).w > 20f }.let { box(it).l }
        override fun toString() = "column $column tabs $tabs row $row title $title avatar $avatar"
    }

    private fun oneWay(what: String, l: List<Float>, step: Float = STEP) {
        val up = l.last() >= l.first()
        for ((a, b) in l.zipWithNext()) { assertTrue("$what steps from $a to $b in $l", kotlin.math.abs(b - a) <= step); assertTrue("$what turns round at $a, $b in $l", if (up) b >= a - 1f else b <= a + 1f) }
    }

    /** The way after [change]: from as it was in the first frame to rest, all of it one way. */
    private fun way(what: String, change: () -> Unit, to: Pair<Float, Float>? = null, pages: Int = 3): List<At> {
        val made = Composed.pages
        change(); if (to != null) made(to) else repeat(2) { whole() }
        val l = arrayListOf(At()); repeat(60) { whole(); l += At() }
        oneWay("$what: the column", l.map { it.column }); oneWay("$what: the title", l.map { it.title }); oneWay("$what: the account button", l.map { it.avatar })
        oneWay("$what: the tabs", l.mapNotNull { it.tabs }); oneWay("$what: the row that plays", l.mapNotNull { it.row })
        for (x in l) assertTrue("$what: neither the column nor the tabs, $x", x.column > 1f || x.tabs != null && x.tabs < 100f)
        assertTrue("$what: the pages are made ${Composed.pages - made} times", Composed.pages - made <= pages)
        assertTrue("$what: is over, ${l.last()}", tagged(TAG_BAR_WAY).isEmpty())
        val end = At(); settle(1200); assertEquals("$what: at rest", end.toString(), At().toString())
        return l
    }

    @Test fun aWindowMadeNarrowerAndWider() {
        tablet()
        val out = way("narrower", { becomes(690f to 876f) }, 690f to 876f)
        assertEquals("the column stands in the first frame", LibraryColumn.NAMED_W, out.first().column, 1f); assertNull("and is gone", column()); assertNotNull("the music bar", bar(w).mini)
        val back = way("wider", { becomes(1100f to 876f) }, 1100f to 876f)
        assertEquals("the tabs stand in the first frame", 0f, back.first().tabs!!, 1f); assertEquals(0f, back.first().column, 1f); assertEquals(LibraryColumn.NAMED_W, back.last().column, 0.5f)
        // (turned round on its way: from where it is)
        becomes(700f to 876f); made(700f to 876f); repeat(16) { whole() }; val mid = At()
        assertTrue("on its way: $mid", mid.column in 20f..LibraryColumn.NAMED_W - 20f)
        val again = way("turned round", { becomes(1100f to 876f) }, 1100f to 876f, pages = 4)
        assertEquals("from where it was", mid.column, again.first().column, STEP)
        done()
    }

    /** With a panel beside the page: its column is a rail under 1200dp, and has its names from there on. */
    @Test fun withAPanel() {
        tablet(); motion.openAside(SideTab.LYRICS); settle(1500)
        fun column(what: String, to: Pair<Float, Float>, end: Float) {
            becomes(to); made(to); val l = arrayListOf(column()!!); repeat(60) { whole(); l += column()!! }
            oneWay(what, l); assertEquals(what, end, l.last(), 0.5f); settle(900); assertEquals(what, end, column()!!, 0.5f); assertEquals(SideTab.LYRICS, motion.asideOpen)
        }
        column("to the rail", 1100f to 876f, LibraryColumn.RAIL_W); column("to its names", side, LibraryColumn.NAMED_W)
        // (out of the column's windows the player has the panel's place at once, and the rest goes)
        becomes(780f to 700f); made(780f to 700f); val l = arrayListOf(At()); repeat(60) { whole(); l += At() }
        oneWay("out, the column", l.map { it.column }); assertEquals(1f, motion.open.value, 0f); assertNull(column())
        done()
    }

    private fun row() = boxes(PlayBar.TAG).single()
    /** The row's ⏯, its ＋, its volume and its title, as they stand. */
    private inner class Bar {
        private fun inRow(what: (SemanticsNode) -> Boolean) = row().let { b -> nodes().filter(what).map(::box).first { b.contains(it) } }
        private fun button(name: Int) = inRow { n -> n.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(act.getString(name)) == true }
        val play = button(R.string.a11y_play)
        val l = listOf(play.cy, button(R.string.a11y_add).cy, boxes(TAG_VOLUME).single().cy) + inRow { app.store.value.track!!.title in words(it) && it.children.isEmpty() }.let { listOf(it.t, it.l) }
        override fun toString() = l.joinToString()
    }
    /** The window made [to] dp wide: its row is then the one with the short seek bar or not ([wide]), after a way or at once. */
    private fun over(what: String, to: Float, wide: Boolean, glides: Boolean) {
        becomes(to to 876f); made(to to 876f); val l = arrayListOf(Bar()); repeat(60) { whole(); l += Bar() }
        for (i in l[0].l.indices) oneWay("$what, $i", l.map { it.l[i] }, 12f)
        val way = l.indexOfLast { it.toString() != l.last().toString() }
        if (glides) assertTrue("$what: $way frames, $l", way in 8..45) else assertEquals("$what: $l", -1, way)
        settle(600); assertEquals("$what: at rest", l.last().toString(), Bar().toString()); assertEquals("$what: $l", if (wide) PlateauRows.WIDE_KEYS else PlateauRows.LINE_KEYS, l.last().play.cy - row().t, 1f)
    }

    /** The play bar's long seek bar and its short one ([PlateauRows.lineOf]): a window drawn over 1000dp goes from the one to the other in the same quarter of a second, in small steps, and a margin past it. */
    @Test fun thePlayBarOverItsBorder() {
        tablet()
        over("as it stands", 1030f, true, false); over("held", 990f, true, false); over("narrower", 960f, false, true); over("held below", 1010f, false, false); over("wider", 1030f, true, true)
        done()
    }

    /** The user's own switch for it, on an unfolded foldable. */
    @Test fun theSwitch() {
        becomes(null, 933f to 704f); boot(933f, 704f); device("wide_fold", 933f, 704f); Ground.set(m.prefs, Ground.NONE); pcView(m.prefs, null)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }; m.select(Tab.HOME); settle(900); motion.back(true); settle(1200)
        way("on", { pcView(m.prefs, PcView.AUTO) }); assertEquals(LibraryColumn.NAMED_W, column()!!, 0.5f)
        way("off", { pcView(m.prefs, null) }); assertNull(column())
        // (folded with it: the system's own way)
        pcView(m.prefs, PcView.AUTO); settle(1200); assertNotNull(column())
        atOnce("folded", 475f to 751f, 475f to 751f); assertNull(column()); atOnce("unfolded", 933f to 704f, 933f to 704f); assertNotNull(column())
        done()
    }

    /** "PC 보기" on a foldable held upright, where only [PcView.ALWAYS] has it: each choice comes in the same way, and the page stays. */
    @Test fun theThreeChoices() {
        becomes(null, 704f to 933f); boot(704f, 933f); device("wide_fold", 704f, 933f); Ground.set(m.prefs, Ground.NONE); pcView(m.prefs, null)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }; m.select(Tab.HOME); settle(900); motion.back(true); settle(1200); assertNull(column())
        way("always", { pcView(m.prefs, PcView.ALWAYS) }); assertEquals(LibraryColumn.NAMED_W, column()!!, 0.5f); assertTrue("no volume", boxes(TAG_VOLUME).none { row().contains(it) })
        way("auto", { pcView(m.prefs, PcView.AUTO) }); assertNull(column())
        way("always again", { pcView(m.prefs, PcView.ALWAYS) }); way("off", { pcView(m.prefs, PcView.OFF) }); assertNull(column())
        done()
    }

    /** The window [to] is as at rest in its first frame. */
    private fun atOnce(what: String, to: Pair<Float, Float>, screen: Pair<Float, Float>? = null) {
        becomes(to, screen); made(to); val first = At(); assertTrue("$what: $first", tagged(TAG_BAR_WAY).isEmpty())
        repeat(40) { whole(); assertEquals("$what, frame $it", first.toString(), At().toString()) }
    }

    @Test fun aTurnIsTheSystems() {
        tablet(); atOnce("upright", 876f to 1400f); assertNull(column()); atOnce("on its side", side); assertNotNull(column())
        // (the user writing in the search field has the one there at once)
        m.show(Tab.SEARCH, emptyList()); settle(900); becomes(690f to 876f); made(690f to 876f); assertTrue(tagged(TAG_BAR_WAY).isEmpty()); assertNull(column())
        done()
    }

    @Test fun withoutAnimationsItIsACut() {
        animations(false)
        tablet(); atOnce("narrower", 690f to 876f); atOnce("wider", 1100f to 876f); assertNotNull(column())
        over("the play bar, narrower", 960f, false, false); over("and wider", 1100f, true, false)
        done()
    }

    private companion object { const val STEP = 45f }
}
