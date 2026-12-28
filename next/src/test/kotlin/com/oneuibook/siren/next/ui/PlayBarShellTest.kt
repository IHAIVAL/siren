package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.LibraryColumn
import com.oneuibook.siren.next.layout.PlateauRows
import com.oneuibook.siren.next.state.Panel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What plays along the foot of a tablet on its side while the player is down, in the whole app (user card 2026-12-27 10:32 KST
 * "② 열 + 재생 막대 + 곡 표"): the plateau's one row, as wide as the window, in place of the music's bar.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1400dp-night-mdpi")
class PlayBarShellTest : TabletRig() {
    private fun bar(): LBox? = boxes(PlayBar.TAG).singleOrNull()
    /** The column's foot as it is seen, its shape cut over the row, dp. */
    private fun columnFoot(): Float = tagged(TAG_COLUMN).last().let { box(it).b - it.config[ColumnFoot]() }
    private fun button(name: Int): LBox = bar()!!.let { b ->
        fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
        all(tagged(PlayBar.TAG).single()).first { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(str(name)) == true }.let(::box).also { assertTrue("$it in $b", it.l >= b.l && it.r <= b.r && it.t >= b.t && it.b <= b.b) }
    }
    private fun press(name: Int) = button(name).let { tap(it.cx, it.cy) }

    @Test fun itStandsAlongTheFootWhileThePlayerIsDown() {
        tablet(); at(0f); look(whole)
        val b = bar()!!
        assertEquals("as wide as the window", LBox(10f, h - 10f - PlateauRows.LINE_H, w - 10f, h - 10f), b)
        assertEquals("the column ends over it", b.t - 10f, columnFoot(), 0.5f)
        for (n in listOf(R.string.a11y_shuffle, R.string.a11y_previous, R.string.a11y_play, R.string.a11y_next, R.string.a11y_repeat, R.string.set_lyrics, R.string.lyrics_queue, R.string.a11y_more))
            button(n).let { assertTrue("a finger has room on it: $it", it.w >= 44f && it.h >= 44f) }
        at(1f); look(whole)
        assertEquals("not beside the player", null, bar())
        assertEquals("the column goes to the foot there", h - 10f, columnFoot(), 0.5f)
        // (nothing plays: there is none, and the column has the foot)
        at(0f); app.store.update { it.copy(track = null) }; settle(900)
        assertEquals(null, bar()); assertEquals(h - 10f, columnFoot(), 0.5f)
        done()
    }

    /** The tablet's and the unfolded foldable's window on its side alone: in the others the music's bar is there, by the tabs. */
    @Test fun nowhereElse() {
        boot(1400f, 876f)
        for ((name, long, short) in listOf(Triple("tablet", 1400f, 876f), Triple("tablet_small", 1199f, 750f), Triple("fold_ultra", 823f, 707f), Triple("wide_fold", 932f, 704f), Triple("phone", 891f, 411f))) {
            device(name, long, short)
            for ((a, b) in listOf(long to short, short to long)) {
                resize(a, b); at(0f); Dock.drawn = null; look(whole)
                val has = name in listOf("tablet", "wide_fold") && a > b
                assertEquals("$name $a × $b: the row", has, bar() != null)
                assertEquals("$name $a × $b: the music's bar", !has, Dock.drawn?.mini != null)
            }
        }
        done()
    }

    /** Its names and its body open the player beside the pages; it goes out as that comes, and the column goes down with it. */
    @Test fun aTapOpensThePlayer() {
        tablet()
        // (its cover, its names, and where it has nothing: over the quality)
        for ((x, up) in listOf(40f to 0f, 180f to 0f, w - 260f to 30f)) {
            at(0f)
            val foot = arrayListOf(columnFoot())
            down(x to bar()!!.cy - up); frame(2); up()
            repeat(120) { frame(); foot += columnFoot() }
            settle(600)
            assertEquals("at $x it opens the player", 1f, motion.open.value, 0.001f)
            assertEquals("beside the pages", 0f, motion.expand.value, 0.001f)
            assertTrue("the column's foot goes one way: $foot", foot.zipWithNext().all { (a, b) -> b >= a - 0.5f && b - a < 30f } && foot.last() - foot.first() > 80f)
        }
        motion.run(motion.open, 0f)
        val back = arrayListOf(columnFoot()); repeat(120) { frame(); back += columnFoot() }; settle(600)
        assertTrue("and back: $back", back.zipWithNext().all { (a, b) -> b <= a + 0.5f && a - b < 30f } && bar() != null)
        done()
    }

    /** Its cover is the player's own, the one the user may have put in the place of the song's, not the list's picture of it. */
    @Test fun itsCoverIsThePlayers() {
        tablet(); at(0f)
        val art = PlayBar.spot(spec()).art
        val own = Bitmap.createScaledBitmap(app.art.ready.value.getValue(app.store.value.track!!.id).cover, art.w.toInt(), art.h.toInt(), true)
        val seen = look(art)
        var far = 0f; var n = 0
        for (y in 8 until own.height - 8 step 4) for (x in 8 until own.width - 8 step 4) { far += apart(own.getPixel(x, y), seen.at(art.l + x + 0.5f, art.t + y + 0.5f)) / 3f; n++ }
        assertTrue("$far over $n points", far / n < 14f)
        done()
    }

    @Test fun itsButtonsDoTheirWorkThere() {
        tablet(); at(0f)
        val shuffle = app.store.value.shuffle
        press(R.string.a11y_shuffle); assertEquals(!shuffle, app.store.value.shuffle)
        val repeat = app.store.value.repeat
        press(R.string.a11y_repeat); assertTrue(app.store.value.repeat != repeat)
        assertEquals("the player stays down", 0f, motion.open.value, 0f)
        done()
    }

    /** The lyrics' button and the queue's open the player with them: both half and half with it (12-27). */
    @Test fun itOpensWithTheLyricsOrTheQueue() {
        tablet()
        for ((name, panel) in listOf(R.string.set_lyrics to Panel.LYRICS, R.string.lyrics_queue to Panel.QUEUE, R.string.set_lyrics to Panel.LYRICS)) {
            at(0f); press(name); settle(1800)
            assertEquals("open", 1f, motion.open.value, 0.001f)
            assertEquals("$panel", panel == Panel.LYRICS, motion.lyrics.value > 0.99f); assertEquals("$panel", panel == Panel.QUEUE, motion.sheet.value > 0.99f)
            assertEquals("$panel", lines()[1], share(), 0.001f); assertEquals(0f, motion.expand.value, 0f)
        }
        done()
    }

    /** With the lyrics or the queue it is one movement: the pane is as wide as they ask from the first frame, and the column goes with the player. */
    @Test fun itOpensWithTheLyricsInOneWay() {
        tablet()
        for ((name, shut) in listOf<Pair<Int, () -> Unit>>(R.string.set_lyrics to { motion.toggleLyrics() }, R.string.lyrics_queue to { motion.toggleSheet() })) {
            val line = str(name)
            at(0f); assertEquals("alone at", lines()[0], share(), 0.001f)
            val seen = arrayListOf(motion.open.value to column()!!)
            val b = button(name); tap(b.cx, b.cy)
            repeat(120) {
                seen += motion.open.value to column()!!
                if (motion.open.value > 0f) assertEquals("$line, open ${motion.open.value}: the pane", lines()[1], share(), 0.001f)
                frame()
            }
            settle(600)
            assertEquals(1f, motion.open.value, 0.001f); assertEquals(1f, motion.lyrics.value + motion.sheet.value, 0.001f); assertEquals(lines()[1], share(), 0.001f)
            // (its names go as the player comes, by that alone)
            val named = LibraryColumn.NAMED_W - 6f; val rail = LibraryColumn.RAIL_W - 6f
            for ((open, at) in seen) assertEquals("$line, open $open: the column", named + (rail - named) * open.coerceIn(0f, 1f), at, 12f)
            shut(); settle(1600)
            assertEquals("back alone", lines()[0], share(), 0.001f)
        }
        done()
    }

    /** A finger's way up takes the player along, and lets it go where it was going. */
    @Test fun itIsPulledUp() {
        tablet(); at(0f)
        val b = bar()!!
        down(200f to b.cy); frame(2)
        val seen = ArrayList<Float>()
        move(0f, -400f, 30) { seen += motion.at(motion.open) }
        assertTrue("with the finger: $seen", seen.zipWithNext().all { (x, y) -> y >= x } && seen.last() in 0.4f..0.6f)
        up(); settle(1200)
        assertEquals(1f, motion.open.value, 0.001f)
        // (a little way, and it goes back)
        at(0f); down(200f to b.cy); frame(2); move(0f, -40f, 20); repeat(12) { frame() }; up(); settle(1200)
        assertEquals(0f, motion.open.value, 0.001f); assertTrue(bar() != null)
        done()
    }
}
