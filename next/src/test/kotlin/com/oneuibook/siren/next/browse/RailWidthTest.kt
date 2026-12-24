package com.oneuibook.siren.next.browse

import android.os.SystemClock
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.ui.Frames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * 2.8.x, Cider fold (user 12-13, from the user's Cider recording; 12-13 device recording: cards overlapping and doubled
 * in a fast fling): the folding rails laid out on a real Compose screen and driven by touches: full-size cards, the
 * ones at the right edge folded narrower at full height, the gap kept in every frame of a slow drag, a fast drag and the
 * fling after it (no card ever over another), widths following the finger frame by frame, the row's height still, and
 * a tap on a card (a folded one too) opens that card. Both cards the folding rails use: Spotify home's [CoverCard] and
 * the device's albums' [SquareCard]. With the system's animations off the row stays flat.
 */
/** The moving rail on a real Compose screen and the checks every frame of it must pass (used by the tests below). */
internal class RailRig(/** The unified home's cards: of all three sources, each with its source's mark ([MarkedCard]). */ private val marked: Boolean = false,
                       /** The artist page's ([ReleaseCard], title and year under the cover), at that page's own gap. */ private val releases: Boolean = false) {

    val cardDp = 150f
    val d = 2f // xhdpi
    val full = cardDp * d
    private val gapDp = if (releases) 10 else 8
    val gap = (gapDp + 4) * d // (Rail adds 4 dp to the gap it is given)

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    /** The node's whole box, not cut by the row's edges (boundsInRoot is). */
    private fun SemanticsNode.box() = Rect(positionInRoot, androidx.compose.ui.geometry.Size(size.width.toFloat(), size.height.toFloat()))

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }

    class Screen(val act: ComponentActivity, val rootT: RootForTest, val opened: MutableList<String>)

    private fun show(local: Boolean): Screen {
        val items = (1..30).map { i ->
            if (local || marked && i % 3 == 0) BrowseItem(LocalLibrary.TYPE_ALBUM, "a$i", "local:album:a$i", "Album $i", "Artist $i")
            else if (marked && i % 3 == 1) BrowseItem(com.oneuibook.siren.next.ytm.Ytm.TYPE_ALBUM, "a$i", "ytm:a$i", "Album $i", "Artist $i")
            else BrowseItem("album", "a$i", "spotify:album:a$i", "Album $i", "Artist $i", releaseDate = "2024-05-01")
        }
        assertTrue(RailWidth.holdsCovers(items))
        val opened = ArrayList<String>()
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            Column(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().testTag("rail")) {
                    Rail(items, cardDp.dp, gapDp, key = { it.uri }, scaled = true) { _, it ->
                        if (releases) ReleaseCard(it, cardDp.dp) { opened += it.uri } else if (marked) MarkedCard(it, cardDp.dp) { opened += it.uri } else if (local) SquareCard(it, cardDp.dp) { opened += it.uri } else CoverCard(it, cardDp.dp) { opened += it.uri }
                    }
                }
            }
        }
        Frames.run(200)
        return Screen(act, root(act.window.decorView)!!, opened)
    }

    /** The cards on screen by title, with their covers' boxes; and the row's box. */
    private fun Screen.cards(local: Boolean): Pair<Map<String, Rect>, Rect> {
        Frames.run(0)
        rootT.measureAndLayoutForTest()
        // (only cards the list places: one it has let go of, kept for reuse, is not drawn)
        val nodes = all(rootT.semanticsOwner.unmergedRootSemanticsNode).filter { it.layoutInfo.isPlaced }
        val rail = nodes.first { it.config.getOrNull(SemanticsProperties.TestTag) == "rail" }.boundsInRoot
        val m = HashMap<String, Rect>()
        if (local || releases) {
            // the device's albums, an artist's releases: the card is the clickable column, its title text the first line under the cover
            for (n in nodes) {
                val text = n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text ?: continue
                if (!text.startsWith("Album ")) continue
                val card = generateSequence(n.parent) { it.parent }.first { it.config.contains(androidx.compose.ui.semantics.SemanticsActions.OnClick) }
                m[text] = card.box()
            }
        } else for (n in nodes) {
            val cd = n.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull() ?: continue
            if (cd.startsWith("Album ")) m[cd.substringBefore(',')] = n.box()
        }
        if (marked) checkMarks(m.filterValues { it.right > rail.left && it.left < rail.right }, nodes.filter { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_CARD_MARK }.map { it.box() })
        return m.filterValues { it.right > rail.left && it.left < rail.right } to rail
    }

    /**
     * Every card wears its mark, round as ever, at its own right corner however narrow it is now; on one too narrow for
     * that the mark stays by the left edge and is cut where the card ends.
     */
    private fun checkMarks(cards: Map<String, Rect>, marks: List<Rect>) {
        val side = 20f * d; val inset = 7f * d
        for ((k, c) in cards) {
            val its = marks.minByOrNull { abs(it.left - maxOf(c.right - inset - side, c.left + inset)) } ?: throw AssertionError("no marks")
            assertEquals("$k ($c): its mark's left edge", maxOf(c.right - inset - side, c.left + inset), its.left, 1.5f)
            assertEquals("$k: its mark's top", c.top + inset, its.top, 1.5f)
            assertEquals("$k: as wide as ever", side, its.width, 0.5f)
            assertEquals("$k: as tall as ever", side, its.height, 0.5f)
        }
    }

    /**
     * What every frame must show: widths in range, the gap kept between every two neighbours (so none overlaps another),
     * full width left of the fold and only narrower to the right, every card at the same height, the row's height.
     */
    private fun checkFrame(cards: Map<String, Rect>, rail: Rect, railH: Float, where: String) {
        val row = cards.values.sortedBy { it.left }
        assertTrue("$where: cards on screen ${row.size}", row.size >= 2)
        for (r in row) assertTrue("$where: width ${r.width} in 1..${full + 1}", r.width >= 1f && r.width <= full + 1.5f)
        for (i in 0 until row.size - 1) {
            assertEquals("$where: gap (no overlap) between ${row[i]} and ${row[i + 1]}", gap, row[i + 1].left - row[i].right, 1.5f)
            assertTrue("$where: narrower or the same to the right", row[i + 1].width <= row[i].width + 1.5f)
        }
        val foldAt = rail.right - RailWidth.START * full
        for (r in row) if (r.left < foldAt - 1f) assertEquals("$where: full width left of the fold ($r)", full, r.width, 1.5f)
        for (r in row) assertEquals("$where: every card at the same height", row[0].height, r.height, 1.5f)
        assertEquals("$where: the row keeps its height", railH, rail.height, 0.5f)
    }

    private var ox = 0f
    private var oy = 0f
    private fun ev(action: Int, down: Long, x: Float, y: Float): MotionEvent =
        MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x + ox, y + oy, 0).also { it.source = android.view.InputDevice.SOURCE_TOUCHSCREEN }

    /** The window's view that takes touches, with the compose root's place in it (root coordinates + [ox], [oy]). */
    private fun Screen.finger(): View {
        val cv = rootT as View
        val at = IntArray(2)
        cv.getLocationInWindow(at)
        ox = at[0].toFloat(); oy = at[1].toFloat()
        return act.window.decorView
    }

    fun driveDragAndFling(local: Boolean) {
        val s = show(local)
        val v = s.finger()
        val (start, rail) = s.cards(local)
        val railH = rail.height
        checkFrame(start, rail, railH, "at rest")
        // at the start the first card keeps to the page margin
        assertEquals(PAGE_MARGIN * d, start.getValue("Album 1").left, 1.5f)
        if (!local && !releases) for (r in start.values) assertEquals("covers keep their full height", full, r.height, 1.5f)

        // a slow drag, finger moving 12 px a frame: each card's width moves a little each frame, never jumps
        val y = rail.center.y
        val t = SystemClock.uptimeMillis()
        var x = 700f
        v.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN, t, x, y))
        var last = start
        var changed = 0
        for (step in 1..60) {
            Frames.run(16)
            x -= 12f
            v.dispatchTouchEvent(ev(MotionEvent.ACTION_MOVE, t, x, y))
            val (now, r) = s.cards(local)
            checkFrame(now, r, railH, "drag step $step")
            for ((k, b) in now) {
                val a = last[k] ?: continue
                val dw = b.width - a.width
                assertTrue("drag step $step: $k width step $dw", abs(dw) <= 12f)
                assertTrue("drag step $step: $k moves with the finger (${b.left - a.left})", b.left - a.left <= 0.5f && b.left - a.left > -30f)
                if (abs(dw) >= 0.5f) changed++
            }
            last = now
        }
        assertTrue("widths changed while dragging ($changed)", changed > 30)
        // the fling: fast moves (the 12-13 device recording: 100+ px a frame) and a lift, every frame checked; the cards
        // keep moving and changing width after the finger is gone
        repeat(4) {
            Frames.run(8); x -= 110f; v.dispatchTouchEvent(ev(MotionEvent.ACTION_MOVE, t, x, y))
            val (now, r) = s.cards(local)
            checkFrame(now, r, railH, "fast drag $it")
        }
        v.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, t, x, y))
        var flingFrames = 0
        var flingChanged = 0
        last = s.cards(local).first
        for (f in 1..40) {
            Frames.run(16)
            val (now, r) = s.cards(local)
            checkFrame(now, r, railH, "fling frame $f")
            if (now.keys.any { k -> last[k]?.let { a -> abs(now.getValue(k).left - a.left) > 0.5f } == true }) flingFrames++
            for ((k, b) in now) { val a = last[k] ?: continue; if (abs(b.width - a.width) >= 0.5f) flingChanged++ }
            last = now
        }
        assertTrue("the list kept moving after the lift ($flingFrames frames)", flingFrames >= 5)
        assertTrue("widths changed during the fling ($flingChanged)", flingChanged >= 5)

        // settled: a tap on the middle card and on a narrowed side card opens each
        Frames.run(1500)
        val (rest, r) = s.cards(local)
        checkFrame(rest, r, railH, "settled")
        val mid = (r.left + r.right) / 2f
        val middle = rest.entries.minBy { abs(it.value.center.x - mid) }
        val side = rest.entries.filter { it.value.left >= r.left && it.value.right <= r.right }.minBy { it.value.width }
        assertTrue("a side card is narrower (${side.value.width} < ${middle.value.width})", side.value.width < middle.value.width - 4f)
        for (e in listOf(middle, side)) {
            val before = s.opened.size
            val tt = SystemClock.uptimeMillis()
            v.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN, tt, e.value.center.x, e.value.center.y))
            Frames.run(48)
            v.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, tt, e.value.center.x, e.value.center.y))
            Frames.run(100)
            assertEquals("a tap on ${e.key} opens it once", before + 1, s.opened.size)
            assertTrue("…and opens ${e.key}: ${s.opened.last()}", s.opened.last().endsWith(":" + e.key.removePrefix("Album ").let { "a$it" }))
        }
    }

    fun wideAtRest(cardsAtLeast: Int) {
        val s = show(false)
        val (a, r) = s.cards(false)
        checkFrame(a, r, r.height, "wide at rest")
        assertTrue("more cards on the wide screen (${a.size})", a.size >= cardsAtLeast)
        // the card at the rail's right edge folded narrower, the others full
        val edge = a.values.maxBy { it.right }
        assertTrue("the edge card folded (${edge.width} vs $full)", edge.width < 0.8f * full)
        assertEquals("the first card full", full, a.values.minBy { it.left }.width, 1.5f)
    }

    fun flatWithAnimationsOff() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        try {
            val s = show(false)
            val (cards, _) = s.cards(false)
            assertTrue(cards.isNotEmpty())
            for ((k, r) in cards) assertEquals("$k at its own size", full, r.width, 1f)
        } finally {
            Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }
    }

    fun phoneAtRest(local: Boolean) {
        val s = show(local)
        val (cards, rail) = s.cards(local)
        checkFrame(cards, rail, rail.height, "at rest")
        assertEquals("the first card on the page margin", PAGE_MARGIN * d, cards.getValue("Album 1").left, 1.5f)
        if (!local && !releases) for (r in cards.values) assertEquals("covers keep their full height", full, r.height, 1.5f)
        val edge = cards.values.maxBy { it.right }
        assertTrue("the card at the right edge folded narrower (${edge.width})", edge.width < 0.8f * full)
    }
}

/**
 * The rail at rest on a phone, a 폴드 울트라 inner screen and a tablet's width, both card kinds, and flat with the
 * system's animations off. (Driving it by touch needs a JVM of its own: [RailWidthDragTest].)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class RailWidthTest {
    @Before fun pace() = Frames.pace()

    @Test fun spotifyHomeCardsAtRest() = RailRig().phoneAtRest(local = false)

    @Test fun localAlbumCardsAtRest() = RailRig().phoneAtRest(local = true)

    @Test fun anArtistsReleasesAtRest() = RailRig(releases = true).phoneAtRest(local = false)

    /** A 폴드 울트라 inner screen's width. */
    @Config(sdk = [35], qualifiers = "w904dp-h1000dp-xhdpi")
    @Test fun foldInnerWidthKeepsTheRules() = RailRig().wideAtRest(5)

    /** A tablet on its side. */
    @Config(sdk = [35], qualifiers = "w1280dp-h800dp-xhdpi")
    @Test fun tabletWidthKeepsTheRules() = RailRig().wideAtRest(7)

    @Test fun withAnimationsOffTheRowStaysFlat() = RailRig().flatWithAnimationsOff()
}

/**
 * Spotify home's album row driven by a finger: a slow drag, a fling, then taps. Runs in a JVM of its own (the
 * behaviour test task): Compose under Robolectric keeps the frame clock of the first activity a JVM shows, and a drag
 * moves nothing after another UI test.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class RailWidthDragTest {
    @Before fun pace() = Frames.pace()

    @Test fun spotifyHomeCardsFoldAtTheEdgeFollowTheFingerAndTheFlingWithoutOverlapAndStillOpen() = RailRig().driveDragAndFling(local = false)
}

/** The device's albums row driven by a finger, as [RailWidthDragTest] (a JVM of its own too). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class RailWidthLocalDragTest {
    @Before fun pace() = Frames.pace()

    @Test fun localAlbumCardsFoldAtTheEdgeFollowTheFingerAndTheFlingWithoutOverlapAndStillOpen() = RailRig().driveDragAndFling(local = true)
}
