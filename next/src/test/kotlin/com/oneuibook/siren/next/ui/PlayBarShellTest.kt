package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.LibraryColumn
import com.oneuibook.siren.next.layout.PlateauRows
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
    private fun text(t: String): LBox { fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
        return all(tagged(PlayBar.TAG).single()).last { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == t } == true }.let(::box) }
    private fun press(name: Int) = button(name).let { tap(it.cx, it.cy) }

    @Test fun itStandsAlongTheFootWhileThePlayerIsDown() {
        tablet(); at(0f); look(whole)
        val b = bar()!!
        assertEquals("as wide as the window, at its foot", LBox(PlayBar.SIDE, h - PlayBar.room(spec()), w - PlayBar.SIDE, h - PlayBar.foot(spec())), b)
        assertTrue("a finger has room on it: $b", b.h >= 48f)
        fills("behind it")
        for (n in listOf(R.string.a11y_shuffle, R.string.a11y_previous, R.string.a11y_play, R.string.a11y_next, R.string.a11y_repeat, R.string.set_lyrics, R.string.lyrics_queue, R.string.a11y_more))
            button(n).let { assertTrue("a finger has room on it: $it", it.w >= 48f && it.h >= 48f) }
        at(1f); look(whole)
        assertEquals("not under the player", null, bar())
        // (nothing plays: there is none)
        at(0f); app.store.update { it.copy(track = null) }; settle(900)
        assertEquals(null, bar()); fills("with nothing playing")
        done()
    }

    /**
     * It has a place of its own (12-28 "아래 재생바도 플로팅이 아니라 분리하고"): the ground from the window's one side to the other, the page
     * ending over it, nothing of the page behind it, and no finger beside its buttons reaching the page.
     */
    @Test fun thePageEndsOverIt() {
        tablet(); at(0f)
        val strip = h - PlayBar.room(spec())
        val a = look(whole)
        // (scrolled, everything in the page's card is another; the ground and the row are not)
        down(w * 0.6f to h * 0.6f); move(0f, -160f, 10); up(); settle(1200)
        val b = look(whole)
        var off = 0; var n = 0; var y = strip + 2f
        while (y < h) { var x = 1f; while (x < w) { n++; if (apart(a.at(x, y), b.at(x, y)) > 9 && x !in w * 0.3f..w * 0.7f) off++; x += 3f }; y += 3f }
        assertTrue("$off of $n places on the ground are another", off <= n / 400)
        // (left of the page, over it and under it the one ground: no step at the column's end)
        for (x in listOf(LibraryColumn.NAMED_W - 2f, LibraryColumn.NAMED_W + 30f)) assertTrue("the ground at $x", apart(a.at(x, h - 1.5f), a.at(x + 3f, h - 1.5f)) <= 6)
        val inPage = (0 until 40).sumOf { i -> (0 until 40).count { k -> val px = w * 0.3f + i * 20f; val py = 60f + k * (strip - 70f) / 40f; apart(a.at(px, py), b.at(px, py)) > 9 } }
        assertTrue("the page has gone on: $inPage", inPage > 60)
        tap(w - 3f, h - PlayBar.room(spec()) / 2f); settle(900)
        assertTrue("no tile is behind it", m.stack().isEmpty() && motion.open.value == 0f)
        done()
    }

    /**
     * (user 2027-01-02 "정렬 맞추고 ㅇㅇ") As it is drawn: the cover at the window's left end with the same room on three sides, title, artist and the seek bar
     * from one left edge, ⋮'s dots, the times and the seek bar to one right edge, and the three rows level with those at the right.
     */
    @Test fun itsPartsStandInLine() {
        tablet(); at(0f)
        for ((window, tall) in listOf(1400f to 876f, 1244f to 779f)) {
            device("tablet", window, tall); resize(window, tall); at(0f)
            val pic = look(whole); val row = bar()!!; val art = PlayBar.spot(spec()).art; val track = app.store.value.track!!
            assertEquals("the cover at the left end", art.t - row.t, art.l, 0.6f); assertEquals(art.t - row.t, row.b - art.b, 0.6f)
            val title = text(track.title); val artist = text(track.artist)
            assertEquals("one left edge", title.l, artist.l, 0.6f)
            // (what is drawn there, against the ground beside it)
            fun ink(x0: Float, x1: Float, y0: Float, y1: Float): List<Float> = buildList { var x = x0; while (x < x1) { var y = y0; var on = false
                while (y < y1) { if (apart(pic.at(x, y), pic.at(x, y0 - 1f)) > 60) on = true; y += 1f }; if (on) add(x); x += 1f } }
            val more = button(R.string.a11y_more); val y = row.t + com.oneuibook.siren.next.layout.PlateauRows.LINE_BAR
            val dots = ink(more.l, more.r, more.cy - 12f, more.cy + 12f).last()
            val times = ink(more.l, more.r + 4f, artist.cy - 7f, artist.cy + 7f).last()
            val line = ink(more.l, more.r + 4f, y - 4f, y + 4f).last()
            val from = ink(art.r + 4f, title.l + 30f, y - 4f, y + 4f).first()
            assertEquals("⋮'s dots $dots and the times $times", dots, times, 2f); assertEquals("and the seek bar $line", dots, line, 2f)
            assertEquals("the seek bar begins under the title", title.l, from, 2f)
            for (n in listOf(R.string.a11y_shuffle, R.string.a11y_previous, R.string.a11y_play, R.string.a11y_next, R.string.a11y_repeat))
                button(n).let { assertEquals("on the middle of the names", (title.cy + artist.cy) / 2f, it.cy, 1f); assertTrue("$it after $title", it.l >= title.r && it.r <= more.l) }
            assertEquals("＋ ⋮ by the lyrics", button(R.string.set_lyrics).cy, more.cy, 0.6f)
            assertEquals("the seek bar by the volume's", boxes(TAG_VOLUME).single().cy, y, 0.6f)
        }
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

    /** Its cover, its names and its body open what plays beside the page, and shut it again; the player stays down, and the row and the column where they are. */
    @Test fun aTapOpensWhatPlays() {
        tablet(); at(0f); val stood = bar()
        // (its cover, its names, and where it has nothing: the end of those, before the five buttons)
        val art = PlayBar.spot(spec()).art
        // (on the names' height: the middle of the cover is the quality's line since that fills the row, a button of its own)
        val names = PlayBar.box(spec()).t + com.oneuibook.siren.next.layout.PlateauRows.LINE_ROW - 10f
        for (x in listOf(art.cx, art.r + 40f, button(R.string.a11y_shuffle).l - 20f)) for (open in listOf(true, false)) {
            down(x to names); frame(2); up()
            repeat(60) { frame(); fills("on the way"); assertEquals(stood, bar()) }
            settle(600)
            assertEquals("at $x, open $open", if (open) SideTab.NOW else null, motion.asideOpen)
            assertEquals("the player stays down", 0f, motion.open.value, 0f)
        }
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

    /** The volume at its right is the player's: what the tablet's own is, or nothing on another Siren (user 12-28 "볼륨바를 오른쪽"). */
    @Test fun itsVolumeIsTheTablets() {
        tablet(); at(0f)
        app.getSystemService(android.media.AudioManager::class.java).let { it.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, it.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC) / 2, 0) }
        // (the row reads the level a few times a second)
        app.store.update { it.copy(output = com.oneuibook.siren.next.state.OutputDevice.THIS_PHONE) }; settle(1500)
        val b = boxes(TAG_VOLUME).single()
        assertTrue("$b under ${button(R.string.set_lyrics)}", b.l >= button(R.string.set_lyrics).l && b.t >= button(R.string.set_lyrics).b - 0.6f && b.b <= bar()!!.b + 0.6f)
        fun level() = com.oneuibook.siren.next.playback.PlayerVolume.level(app, app.store.value.output, -1)
        for (k in listOf(0.2f, 0.8f)) {
            tap(b.l + VOLUME_LINE_IN + (b.w - VOLUME_LINE_IN - VOLUME_LINE_END) * k, b.cy); settle(600)
            assertEquals("a tap at $k of $b", k, level(), 0.08f)
        }
        assertEquals("the player stays down", 0f, motion.open.value, 0f)
        app.store.update { it.copy(output = com.oneuibook.siren.next.state.OutputDevice("s1", "로갈리", com.oneuibook.siren.next.state.OutputDevice.Kind.SIREN, "PC")) }; settle(900)
        tap(b.l + VOLUME_LINE_IN + 4f, b.cy); settle(600)
        app.store.update { it.copy(output = com.oneuibook.siren.next.state.OutputDevice.THIS_PHONE) }
        assertEquals("another Siren's is not ours to set", 0.8f, level(), 0.08f)
        assertEquals("nor does a tap there open the player", 0f, motion.open.value, 0f)
        done()
    }

    /** The lyrics' button and the queue's open that alone beside the pages, and leave the player down (12-28; what they open: [SidePaneShellTest]). */
    @Test fun itsLyricsAndQueueLeaveThePlayerDown() {
        tablet()
        for ((name, panel) in listOf(R.string.set_lyrics to SideTab.LYRICS, R.string.lyrics_queue to SideTab.QUEUE)) {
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
    @Test fun itsQualityIsWholeOverTheVolume() {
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
            val at = box(q); val title = text(track.title); val artist = text(track.artist); val device = text(name)
            val volume = boxes(TAG_VOLUME).single()
            assertTrue("$at by $artist, under $title, over $volume", at.l > artist.r && artist.cy > title.cy + 10f && abs(at.cy - artist.cy) < 1.5f && at.cy < volume.cy - 15f && at.r <= volume.r)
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
        val art = PlayBar.spot(spec()).art
        down(art.cx to art.cy); frame(2)
        val seen = ArrayList<Float>()
        move(0f, -400f, 30) { seen += motion.at(motion.open) }
        assertTrue("with the finger: $seen", seen.zipWithNext().all { (x, y) -> y >= x } && seen.last() in 0.4f..0.6f)
        up(); settle(1200)
        assertEquals(1f, motion.open.value, 0.001f); assertEquals("over the whole window", 1f, share(), 0f)
        // (a little way, and it goes back)
        at(0f); down(art.cx to art.cy); frame(2); move(0f, -40f, 20); repeat(12) { frame() }; up(); settle(1200)
        assertEquals(0f, motion.open.value, 0.001f); assertTrue(bar() != null)
        done()
    }
}
