package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.PlateauRows
import com.oneuibook.siren.next.state.Panel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * What plays along the foot of a tablet on its side while the player is down, in the whole app (user card 2026-12-27 10:32 KST
 * "② 열 + 재생 막대 + 곡 표"): the plateau's one row, as wide as the window, in place of the music's bar.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1400dp-night-mdpi")
class PlayBarShellTest : TabletRig() {
    private fun bar(): LBox? = boxes(PlayBar.TAG).singleOrNull()
    /** The column fills the window's left side, from its very top to its foot (12-28; a card that ended over the row before). */
    private fun fills(what: String) = box(tagged(TAG_COLUMN).last()).let { assertTrue("$what: the column $it", it.l == 0f && it.t == 0f && abs(it.b - h) < 0.6f) }
    private fun button(name: Int): LBox = bar()!!.let { b ->
        fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
        all(tagged(PlayBar.TAG).single()).first { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(str(name)) == true }.let(::box).also { assertTrue("$it in $b", it.l >= b.l && it.r <= b.r && it.t >= b.t && it.b <= b.b) }
    }
    private fun press(name: Int) = button(name).let { tap(it.cx, it.cy) }

    @Test fun itStandsAlongTheFootWhileThePlayerIsDown() {
        tablet(); at(0f); look(whole)
        val b = bar()!!
        assertEquals("as wide as the window", LBox(10f, h - 10f - PlateauRows.LINE_H, w - 10f, h - 10f), b)
        fills("behind it")
        for (n in listOf(R.string.a11y_shuffle, R.string.a11y_previous, R.string.a11y_play, R.string.a11y_next, R.string.a11y_repeat, R.string.set_lyrics, R.string.lyrics_queue, R.string.a11y_more))
            button(n).let { assertTrue("a finger has room on it: $it", it.w >= 48f && it.h >= 48f) }
        at(1f); look(whole)
        assertEquals("not beside the player", null, bar())
        fills("beside the player")
        // (nothing plays: there is none)
        at(0f); app.store.update { it.copy(track = null) }; settle(900)
        assertEquals(null, bar()); fills("with nothing playing")
        done()
    }

    /** Neither another window nor the PC's: the music's bar is there, by the tabs. */
    @Test fun nowhereElse() {
        boot(1400f, 876f)
        for ((name, long, short) in listOf(Triple("tablet", 1400f, 876f), Triple("tablet_small", 1199f, 750f), Triple("fold_ultra", 823f, 707f), Triple("wide_fold", 932f, 704f), Triple("phone", 891f, 411f))) {
            device(name, long, short)
            for ((a, b) in listOf(long to short, short to long)) {
                resize(a, b); at(0f); Dock.drawn = null; look(whole)
                val has = name == "tablet" && a > b
                assertEquals("$name $a × $b: the row", has, bar() != null)
                assertEquals("$name $a × $b: the music's bar", !has, Dock.drawn?.mini != null)
            }
        }
        done()
    }

    /** Its names and its body open the player beside the pages; it goes out as that comes, and the column stays as high as it is. */
    @Test fun aTapOpensThePlayer() {
        tablet()
        // (its cover, its names, and where it has nothing: over the quality)
        for ((x, up) in listOf(40f to 0f, 180f to 0f, w - 260f to 30f)) {
            at(0f)
            down(x to bar()!!.cy - up); frame(2); up()
            repeat(120) { frame(); fills("on the way") }
            settle(600)
            assertEquals("at $x it opens the player", 1f, motion.open.value, 0.001f)
            assertEquals("beside the pages", 0f, motion.expand.value, 0.001f)
        }
        motion.run(motion.open, 0f)
        repeat(120) { frame(); fills("on the way back") }; settle(600)
        assertTrue("and back", bar() != null)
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

    /** The lyrics' button and the queue's open that alone beside the pages, and leave the player down (12-28; what they open: [SidePaneShellTest]). */
    @Test fun itsLyricsAndQueueLeaveThePlayerDown() {
        tablet()
        for ((name, panel) in listOf(R.string.set_lyrics to Panel.LYRICS, R.string.lyrics_queue to Panel.QUEUE)) {
            at(0f); press(name); settle(1200)
            assertEquals("the player stays down", 0f, motion.open.value, 0f)
            assertEquals(panel, motion.asideOpen); assertTrue("the row stays", bar() != null)
            press(name); settle(1200); assertEquals(null, motion.asideOpen)
        }
        done()
    }

    /**
     * Under the names every figure of the sound, on a remote too, whose device is named by its icon at the right (user 12-28 "flac 옆에 24bit
     * 44.1이런거까지 나오게", "ㅇㅇ" for the tablet): a long name is cut, not the figures.
     */
    @Test fun itsQualityIsWholeUnderTheNames() {
        tablet(); at(0f)
        fun inside(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::inside)
        fun parts() = inside(tagged(PlayBar.TAG).single())
        val track = app.store.value.track!!
        for ((from, name) in listOf(1244f to "로갈리", 1244f to "표승원의 아주 긴 이름을 가진 갤럭시 Z 폴드 울트라", 1400f to "로갈리")) {
            device("tablet", from, 779f); resize(from, 779f); at(0f)
            app.store.update { it.copy(output = com.oneuibook.siren.next.state.OutputDevice("s1", name, com.oneuibook.siren.next.state.OutputDevice.Kind.SIREN, "PHONE"),
                fileQuality = com.oneuibook.siren.next.state.Quality("FLAC", 0, 24, 44.1f), bpm = null) }
            settle(900)
            val q = parts().single { it.config.getOrNull(QualitySteps) != null }
            assertEquals("$from: the figures alone", "FLAC 24bit/44.1kHz", q.config[QualitySteps].first())
            fun text(t: String) = parts().last { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == t } == true }.let(::box)
            val at = box(q); val title = text(track.title); val artist = text(track.artist); val device = text(name)
            assertEquals("under the names", title.l, at.l, 0.5f); assertTrue("$at under $artist under $title", artist.cy > title.cy + 10f && at.cy > artist.cy + 10f && at.b <= bar()!!.b)
            // (its two marks, 11.5sp letters)
            val wide = android.graphics.Paint().apply { textSize = 11.5f }.measureText("FLAC 24bit/44.1kHz") + 2 * (QualityLogo.size(11.5f) + QualityLogo.GAP)
            assertTrue("$from: whole, $wide in $at", at.w >= wide)
            assertTrue("$from: the name at the right: $device", device.l > button(R.string.lyrics_queue).r && device.r <= bar()!!.r && device.w > 30f)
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
