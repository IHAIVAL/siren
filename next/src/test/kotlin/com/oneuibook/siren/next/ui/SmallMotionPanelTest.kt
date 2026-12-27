package com.oneuibook.siren.next.ui

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration
import kotlin.math.abs

/**
 * The queue and the song info under a finger, looked at frame by frame (user 12-25 "곡정보, 지금 재생중 위로 추가 전개 필요없을지도...
 * 스크롤이랑 겹쳐..."): a swipe up in the list scrolls it from the first pixel and moves nothing else, a gesture that began further
 * down the list never moves the sheet, and a pull at the list's top takes the sheet down. One test a class: each has a JVM of its own.
 */
abstract class PanelRig : SmallMotionRig() {
    /** One frame: how far up the sheet is, its list's top and how far the list is scrolled (dp). */
    protected class At(val sheet: Float, val top: Float, val scroll: Float) { override fun toString() = "$sheet/${top.toInt()}/${scroll.toInt()}" }

    protected fun window(name: String, ww: Float, hh: Float) {
        boot(ww, hh)
        device(name, maxOf(ww, hh), minOf(ww, hh))
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(FRAME_MS))
        songs(30)
        at(1f); settle(1500)
    }
    protected fun songs(n: Int) {
        app.store.update { it.copy(upNext = (0 until n).map { i -> Track(TrackId("spotify:n$i"), "다음 $i", "가수 $i", durationMs = 180_000L) }, playback = it.playback.copy(playing = false)) }
        settle(1200)
    }

    /** The scrolled list that stands in the panel now. */
    protected fun list(): SemanticsNode {
        val p = lay().sheetPanel
        return nodes().last { n -> n.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null && (n.positionInRoot.x / dd).let { it in p.l - 1f..p.r - 40f } && n.size.width / dd > 100f }
    }
    /** The queue's rows in [list]: how high one is and where the first stands, in sight or not, px down the list; null: the song info. */
    private fun rows(list: SemanticsNode): Pair<Float, Float>? {
        fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
        val there = all(list).filter { it.layoutInfo.isPlaced }.mapNotNull { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().firstNotNullOfOrNull { ROW.matchEntire(it.text) }?.let { it.groupValues[1].toInt() to n.positionInRoot.y - list.positionInRoot.y } }
            .distinctBy { it.first }.sortedBy { it.first }
        if (there.size < 2) return null
        val (i, y) = there.first(); val (j, z) = there.last()
        return ((z - y) / (j - i)).let { it to y - i * it }
    }
    /** Where the queue's first row stands at the list's top, px. */
    private var first = 0f
    /**
     * How far [list] is scrolled, px. (A list that makes only the rows in sight says so itself only as long as its first item is
     * there, under [FAR]; from there on it is read off where the rows are.)
     */
    private fun scrolled(list: SemanticsNode): Float {
        val said = list.config[SemanticsProperties.VerticalScrollAxisRange].value()
        val at = rows(list)?.second ?: return said
        if (said < FAR) { first = at + said; return said }
        return first - at
    }
    /** How far it can be, px. */
    private fun most(list: SemanticsNode): Float {
        val (row, _) = rows(list) ?: return list.config[SemanticsProperties.VerticalScrollAxisRange].maxValue()
        scrolled(list)
        return first + app.store.value.upNext.size * row - list.size.height
    }
    protected fun now(): At = list().let { n -> At(motion.sheet.value, n.positionInRoot.y / dd, scrolled(n) / dd) }
    protected fun watched(frames: Int): List<At> = List(frames) { frame(); now() }
    /** The finger goes [dy] dp further, each step seen as it is drawn. */
    protected fun slowly(dy: Float, steps: Int): List<At> { val out = ArrayList<At>(); move(0f, dy, steps) { frame(); out += now() }; return out }
    protected fun flick(dy: Float, steps: Int): List<At> { val out = ArrayList<At>(); move(0f, dy, steps) { out += now() }; up(); return out + watched(90) }
    protected fun stands(what: String, seen: List<At>, was: At) =
        assertTrue("$what: the sheet stands, it was at ${was.top}: $seen", seen.all { it.sheet == 1f && abs(it.top - was.top) < 0.1f })

    /** A point in the list, [k] of the way down what of it is in the window. */
    protected fun inList(k: Float): Pair<Float, Float> { val n = list(); val t = n.positionInRoot.y / dd; val b = minOf(h, t + n.size.height / dd); return (n.positionInRoot.x + n.size.width / 2f) / dd to t + (b - t) * k }

    /** Up from the very top: it is scrolled as far as the finger goes, from the touch slop on. */
    protected fun upScrollsAtOnce(what: String) {
        val was = now()
        assertEquals("$what at its top", 0f, was.scroll, 0f)
        val most = most(list()) / dd
        assertTrue("$what has more than it shows: $most", most > 250f)
        down(inList(0.8f))
        val seen = slowly(-160f, 32)
        stands("$what, up", seen, was)
        assertTrue("$what goes with the finger from the first pixel: $seen", seen.last().scroll in 135f..161f)
        val first = seen.indexOfFirst { it.scroll > 0f }
        assertTrue("$what, no jump: $seen", seen.drop(first).zipWithNext().all { (a, b) -> b.scroll - a.scroll in 4f..6f })
        frame(12); up(); stands("$what, let go", watched(60), was)
        down(inList(0.8f)); val f = flick(-120f, 6)
        stands("$what, flicked up", f, was)
        assertTrue("$what flings on: ${f.last()}", f.last().scroll > seen.last().scroll + 150f)
    }

    /** From further down the list: flicked or drawn to its top and past it, it is the list's to its end. */
    protected fun aGestureFromBelowStaysTheLists(what: String) {
        val was = now()
        assertTrue("$what is scrolled: $was", was.scroll > 100f)
        repeat(4) { if (now().scroll > 0f) { down(inList(0.15f)); stands("$what, flicked down", flick(inWindow(260f), 6), was) } }
        assertEquals("$what is at its top again", 0f, now().scroll, 0f)
        down(inList(0.7f)); slowly(-60f, 12); frame(12); up(); watched(30)
        val left = now().scroll
        assertTrue("$what a little down: $left", left in 20f..61f)
        down(inList(0.1f))
        val seen = slowly(inWindow(300f), 40)
        assertEquals("$what reached its top on the way", 0f, seen.last().scroll, 0f)
        up(); stands("$what, drawn past its top", seen + watched(60), was)
    }
    /** As far as [dy], still in the window. */
    protected fun inWindow(dy: Float) = minOf(dy, h - finger.second - 12f)

    /** At the top: the sheet comes down under the finger, goes up under it again, and from its rest on the list is scrolled. */
    protected fun thePullAtTheTop(what: String) {
        val was = now(); val travel = lay().sheetTravel
        assertEquals("$what at its top", 0f, was.scroll, 0f)
        down(inList(0.1f))
        val seen = slowly(140f, 28)
        assertTrue("$what comes down under the finger: $seen", seen.last().top - was.top in 115f..141f && seen.all { it.scroll == 0f })
        val first = seen.indexOfFirst { it.top > was.top + 0.1f }
        assertTrue("$what 1:1: $seen", seen.drop(first).zipWithNext().all { (a, b) -> b.top - a.top in 4f..6f })
        val back = slowly(-200f, 40)
        assertTrue("$what up again, one way: $back", back.zipWithNext().all { (a, b) -> b.top <= a.top + 0.05f && b.scroll >= a.scroll })
        assertTrue("$what: first the sheet, then the list: $back", back.all { it.scroll == 0f || it.sheet == 1f } && back.last().sheet == 1f && back.last().scroll in 30f..90f)
        frame(12); up(); stands("$what, back at its rest", watched(60), was)
        repeat(2) { if (now().scroll > 0f) { down(inList(0.15f)); flick(inWindow(200f), 6) } }
        // a short one, let go slowly: back up
        down(inList(0.1f)); val short = slowly(minOf(70f, travel * 0.25f), 14); frame(12); up()
        assertTrue("$what moved: $short", short.last().sheet < 1f)
        val home = watched(90)
        assertTrue("$what goes back one way: $home", home.zipWithNext().all { (a, b) -> b.top <= a.top + 0.05f } && home.last().sheet == 1f)
        // and taken by the system on its way
        down(inList(0.1f)); slowly(minOf(70f, travel * 0.25f), 14); taken(); watched(90)
        assertEquals("$what taken away", 1f, motion.sheet.value, 0f)
    }

    /** A flick down at the top shuts it, one way. */
    protected fun theFlickAtTheTopShuts(what: String) {
        down(inList(0.1f)); val sheets = ArrayList<Float>()
        move(0f, 80f, 5) { sheets += motion.sheet.value }; up()
        repeat(90) { frame(); sheets += motion.sheet.value }
        assertTrue("$what goes down one way: $sheets", sheets.zipWithNext().all { (a, b) -> b <= a + 1e-4f })
        assertEquals("$what is shut", 0f, motion.sheet.value, 0f)
        assertEquals("the player stays open", 1f, motion.open.value, 0f)
    }

    /** A drag anywhere over the list, upwards, with the sheet up: there is nowhere further up. */
    protected fun nowhereFurtherUp(what: String, vararg from: Pair<Float, Float>) {
        val was = now()
        for (p in from) { down(p); val dy = -(p.second - 30f).coerceAtMost(260f); stands("$what, up from $p", slowly(dy, 16) + run { up(); watched(60) }, was) }
    }

    private companion object {
        val ROW = Regex("다음 (\\d+)")
        /** What a lazy list counts for each item it has scrolled past, px. */
        const val FAR = 500f
    }
}

/** One column: the 폴드 울트라's cover screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class SmallMotionPanelTest : PanelRig() {
    @Test fun theListIsScrolledAndTheSheetHasOneRest() {
        window("fold_ultra_cover", 391f, 960f)
        fun strip() = lay().strip
        // one long swipe up on the strip: the queue, to its one rest
        down(strip().cx to strip().cy); move(0f, -880f, 40); up(); settle(700)
        assertEquals(1f, motion.sheet.value, 0f); assertFalse(motion.info)
        val picture = placeOf(TAG_PREVIEW)
        nowhereFurtherUp("the queue", strip().cx to strip().t + 14f, lay().plateau.cx to lay().plateau.t + 10f, 195f to strip().t - 8f)
        upScrollsAtOnce("the queue"); aGestureFromBelowStaysTheLists("the queue"); thePullAtTheTop("the queue")
        assertEquals("the player over it has not moved", picture.toString(), placeOf(TAG_PREVIEW).toString())
        theFlickAtTheTopShuts("the queue")
        // a tap on the head: up, and down again at once; Back: one
        press(strip().cx to strip().t + 5f); settle(700); assertEquals("a tap", 1f, motion.sheet.value, 0f)
        press(strip().cx to strip().t + 5f); settle(700); assertEquals("one tap", 0f, motion.sheet.value, 0f)
        press(strip().cx to strip().t + 5f); settle(700)
        act.onBackPressedDispatcher.onBackPressed(); settle(700)
        assertEquals("one Back", 0f, motion.sheet.value, 0f); assertEquals(1f, motion.open.value, 0f)

        // the song info is the same sheet
        down(lay().plateau.cx to lay().plateau.t + 20f); move(0f, -160f, 10); up(); settle(1500)
        assertTrue(motion.info && motion.sheet.value == 1f)
        upScrollsAtOnce("the song info"); aGestureFromBelowStaysTheLists("the song info"); thePullAtTheTop("the song info")
        theFlickAtTheTopShuts("the song info")

        // a queue too short to scroll: up, nothing; down, the sheet
        songs(2)
        press(strip().cx to strip().t + 5f); settle(700)
        nowhereFurtherUp("a short queue", inList(0.2f), inList(0.8f)); assertFalse(motion.info)
        theFlickAtTheTopShuts("a short queue")
    }
}

/** The app's own queue, whose rows are moved by hand and swept away: a row under the finger takes neither the list nor the sheet along. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class SmallMotionPanelRowsTest : PanelRig() {
    private fun titles() = app.mixed.fullQueue().drop(1).map { it.title }
    /** The queue as it is now, on the screen (the rig's players tell nothing). */
    private fun told() { app.store.update { it.copy(upNext = titles().map { t -> Track(TrackId("local:" + app.mixed.fullQueue().first { e -> e.title == t }.id), t, "가수", durationMs = 180_000L) }) }; settle(1200) }
    private fun rowOf(t: String) = textIn(t, lay().sheetPanel)!!
    @Test fun aRowInTheHandIsAllThatMoves() {
        window("fold_ultra_cover", 391f, 960f)
        app.mixed.play(List(12) { UnifiedPlaylists.Entry.fromTrack(Track(TrackId("local:${1 + it % 5}"), "섞은 $it", "가수", durationMs = 180_000L), "content://media/external/audio/media/${1 + it % 5}")!! }, PlayContext(ContextKind.PLAYLIST, "목록"), 0, false)
        told()
        assertTrue("its own queue: ${app.queueLeft()} ${titles()}", app.queueLeft() >= 10)
        press(lay().strip.cx to lay().strip.t + 5f); settle(900)
        val was = now(); val first = titles()
        assertEquals("at its top", 0f, was.scroll, 0f)
        // by its grip, at once
        val (x, y) = rowOf(first[0])
        down(lay().sheetPanel.r - PANEL_SIDE - 14f - 13f to y)
        stands("a row by its grip", slowly(125f, 25) + run { up(); watched(100) }, was)
        assertEquals("the list is not scrolled", 0f, now().scroll, 0f)
        assertEquals("the row went two down", first[1], titles()[0]); assertEquals(first[0], titles()[2])
        told()
        // held, then drawn down
        val second = titles()
        down(x to rowOf(second[0]).second); repeat(16) { Thread.sleep(50); frame(2) } // (a long press goes by the wall's clock)
        stands("a row held", slowly(60f, 12) + run { up(); watched(100) }, was)
        assertEquals("the row went one down", second[1], titles()[0])
        told()
        assertEquals("the list is not scrolled", 0f, now().scroll, 0f)
        // swept a little to the left and somewhat down
        down(x to rowOf(titles()[1]).second); val sweep = ArrayList<At>()
        move(-60f, 24f, 12) { sweep += now() }; up()
        stands("a row swept", sweep + watched(60), was)
        assertEquals("the list is not scrolled", 0f, now().scroll, 0f)
        theFlickAtTheTopShuts("the queue")
    }
}

/** Two columns: the 폴드 울트라's inner screen on its side, the whole window the player's. The panel is no sheet there. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w872dp-h750dp-land-night-400dpi")
class SmallMotionPanelSideTest : PanelRig() {
    @Test fun besideTheCoverOnlyTheListMoves() {
        window("fold_ultra_inner", 872f, 750f)
        at(1f, expand = 1f); settle(700)
        assertTrue("two columns: ${lay().sheetTravel}", lay().sheetTravel <= 1f)
        for ((what, open) in listOf<Pair<String, () -> Unit>>("the queue" to { motion.toggleSheet() }, "the song info" to { motion.openInfo() })) {
            open(); settle(1500)
            val info = motion.info; val was = now()
            upScrollsAtOnce(what); aGestureFromBelowStaysTheLists(what)
            down(inList(0.1f)); stands("$what, pulled at its top", slowly(300f, 30) + run { up(); watched(60) }, was)
            assertTrue("the same panel, the player open", motion.info == info && motion.open.value == 1f && motion.expand.value == 1f)
            act.onBackPressedDispatcher.onBackPressed(); settle(900)
            assertEquals("one Back", 0f, motion.sheet.value, 0f)
        }
        // beside the pages (one column), brought back there with the queue open while an opening takes the whole window: a pull
        // let go again is no opening
        at(1f); settle(900)
        Looks.set(app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE), Looks.PANEL_EXPAND, true)
        settle(300)
        motion.toggleSheet(); settle(1500)
        assertTrue("it opened in the whole window", motion.expand.value == 1f && motion.sheet.value == 1f)
        at(1f, sheet = 1f); settle(900)
        assertTrue("beside the pages: ${kind()} ${lay().sheetTravel}", lay().sheetTravel > 1f)
        thePullAtTheTop("the queue in the split")
        down(lay().strip.cx to lay().strip.t + 14f); slowly(60f, 12); frame(12); up(); watched(90)
        assertTrue("its head pulled a little: ${motion.sheet.value}", motion.sheet.value == 1f)
        assertEquals("the split stays", 0f, motion.expand.value, 0f)
        theFlickAtTheTopShuts("the queue in the split")
        Looks.set(app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE), Looks.PANEL_EXPAND, false)
        at(1f, expand = 1f); settle(900)
        // a queue too short to scroll: a swipe in it is still not the player's (which has the song info on a swipe up)
        songs(2)
        motion.toggleSheet(); settle(900)
        val was = now()
        for (k in listOf(0.2f, 0.8f)) { down(inList(k)); stands("a short queue", slowly(-140f, 14) + run { up(); watched(60) }, was); assertFalse("it stays the queue ($k)", motion.info) }
    }
}

/** The tablet's split: a panel beside the player at 2/3, and over it with the handle put back to its own place (12-27); and the player's whole window with two panes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h876dp-night-320dpi")
class SmallMotionPanelSplitTest : PanelRig() {
    @Test fun besideThePagesAsOnThePhone() {
        window("tablet", 1400f, 876f)
        assertEquals(WindowKind.TABLET_SPLIT, kind())
        val (own, two) = com.oneuibook.siren.next.layout.SplitShare.lines(kind(), spec())
        assertEquals("the player alone", own, share(), 1e-3f)
        for ((what, open) in listOf<Pair<String, () -> Unit>>("the queue" to { motion.toggleSheet() }, "the song info" to { motion.openInfo() })) {
            open(); settle(1500)
            assertEquals("$what: beside the player", two, share(), 1e-3f)
            upScrollsAtOnce("$what, beside the player"); aGestureFromBelowStaysTheLists("$what, beside the player")
            down(lay().band!!.cx to h / 2f); frame(4); move((two - own) * (w - com.oneuibook.siren.next.layout.SplitShare.BAND), 0f, 40); frame(12); up(); settle(1500)
            assertEquals("$what: over the player", own, share(), 1e-3f)
            assertTrue("$what: one column in the pane: ${lay().sheetTravel}", lay().sheetTravel > 1f && motion.sheet.value == 1f)
            upScrollsAtOnce(what); aGestureFromBelowStaysTheLists(what); thePullAtTheTop(what)
            assertEquals("the split stays", 0f, motion.expand.value, 0f)
            theFlickAtTheTopShuts(what)
        }
        // the whole window, the song info a second pane beside the queue: each list its own, and neither pane moves
        at(1f, expand = 1f); settle(900)
        motion.toggleSheet(); settle(900); motion.openInfo(); settle(1500)
        assertTrue("two panes: ${motion.second}", motion.second != null && motion.pane2.value == 1f)
        val was = now()
        upScrollsAtOnce("the queue, a pane"); aGestureFromBelowStaysTheLists("the queue, a pane")
        val p2 = lay().pane2
        for (dy in listOf(-300f, 300f, 300f)) {
            down(p2.cx to if (dy < 0) p2.b - 60f else p2.t + 120f)
            stands("beside the second pane", slowly(dy, 20) + run { up(); watched(60) }, was)
            assertTrue("the second pane stays", motion.pane2.value == 1f && motion.open.value == 1f && motion.expand.value == 1f)
        }
    }
}
