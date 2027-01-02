package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.LibraryColumn
import com.oneuibook.siren.next.layout.PlateauRows
import androidx.compose.ui.graphics.toArgb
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
     * As it is drawn (user 2027-01-02 "소리랑 기간이랑 끝나는 지점이 안맞는게 별로네", "위에 버튼들이랑 바랑 정렬 맞나?"): the cover with the same room on three sides; title,
     * artist and quality from one left edge, round the cover's middle; the five and the group at the right on one line; under it the seek bar round ⏯'s middle with a time at each end, and the volume,
     * from ＋'s edge to the speaker under the output, on one line and as thick ("너무 길어지나 이거", "사이즈랑 여백 좀 맞춰보고").
     */
    @Test fun itsPartsStandInLine() {
        tablet(); at(0f)
        for ((window, tall) in listOf(1400f to 876f, 1244f to 779f)) { device("tablet", window, tall); resize(window, tall); at(0f); barInLine() }
        done()
    }

    /** Neither another window nor the PC's: the music's bar is there, by the tabs. */
    @Test fun nowhereElse() {
        boot(1400f, 876f)
        for ((name, long, short) in listOf(Triple("tablet", 1400f, 876f), Triple("tablet_small", 1199f, 750f), Triple("fold_ultra", 823f, 707f), Triple("wide_fold", 932f, 704f), Triple("phone", 891f, 411f))) {
            device(name, long, short)
            for ((a, b) in listOf(long to short, short to long)) {
                resize(a, b); at(0f); Dock.drawn = null; look(whole)
                // (a window under 1200dp too, since 2027-01-02: [WindowKind.fresh])
                val has = name.startsWith("tablet") && a > b
                assertEquals("$name $a × $b: the row", has, bar() != null)
                assertEquals("$name $a × $b: the music's bar", !has, Dock.drawn?.mini != null)
            }
        }
        done()
    }

    /** The panel's own button, the PC's (user 2027-01-02 17:42 KST "그 PC에서 쓰는 분할버튼이면 충분한거 아닌가"): shut, it opens at the cover; open, it shuts, whatever it holds. */
    @Test fun thePanelsButton() {
        tablet(); at(0f)
        com.oneuibook.siren.next.settings.pcView(m.prefs, com.oneuibook.siren.next.layout.PcView.ALWAYS)
        for ((window, tall) in listOf(1400f to 876f, 960f to 700f, 760f to 700f)) {
            device("tablet", window, tall); resize(window, tall); at(0f)
            for (had in SideTab.entries) {
                fun press() { button(R.string.a11y_side_panel).let { tap(it.cx, it.cy) }; settle(900) }
                motion.openAside(had); settle(900); assertEquals("$window: open at $had", had, motion.asideOpen)
                press(); assertEquals("$window: shut from $had", null, motion.asideOpen)
                press(); assertEquals("$window: the cover after $had", SideTab.NOW, motion.asideOpen)
                press(); assertEquals("$window: and shut", null, motion.asideOpen)
                assertEquals("$window: the player stays down", 0f, motion.open.value, 0f)
            }
        }
        com.oneuibook.siren.next.settings.pcView(m.prefs, null)
        done()
    }

    /** Its cover and its body, beside the names too, open what plays beside the page, and shut it again; the player stays down, and the row and the column where they are. (The names: [SongPagesShellTest].) */
    @Test fun aTapOpensWhatPlays() {
        tablet(); at(0f); val stood = bar()
        // (its cover, and where it has nothing: after the title's letters, and the end of their room, before the five buttons)
        val art = PlayBar.spot(spec()).art
        // (on the names' height: the middle of the cover is the quality's line since that fills the row, a button of its own)
        val names = PlayBar.box(spec()).t + com.oneuibook.siren.next.layout.PlateauRows.let { it.LINE_ROW + if (PlayBar.form(spec()).line == PlateauRows.Line.SHORT) it.WIDE_DOWN else 0f } - 10f
        val letters = android.graphics.Paint().apply { textSize = PlateauRows.LINE_TITLE; typeface = android.graphics.Typeface.DEFAULT_BOLD }.measureText(app.store.value.track!!.title)
        for (x in listOf(art.cx, art.r + PlateauRows.LINE_COVER_GAP + letters + 20f, button(R.string.a11y_shuffle).l - 20f)) for (open in listOf(true, false)) {
            down(x to names); frame(2); up()
            repeat(60) { frame(); fills("on the way"); assertEquals(stood, bar()) }
            settle(600)
            assertEquals("at $x, open $open", if (open) SideTab.NOW else null, motion.asideOpen)
            assertEquals("the player stays down", 0f, motion.open.value, 0f)
        }
        done()
    }

    /** A finger that slides along it has pressed nothing, neither on the title's letters nor beside them. */
    @Test fun aSlideAlongItIsNoTap() {
        tablet(); at(0f)
        val art = PlayBar.spot(spec()).art; val left = art.r + PlateauRows.LINE_COVER_GAP
        val names = PlayBar.box(spec()).t + PlateauRows.LINE_ROW + (if (PlayBar.form(spec()).line == PlateauRows.Line.SHORT) PlateauRows.WIDE_DOWN else 0f) - 10f
        val end = button(R.string.a11y_shuffle).l - 20f
        for ((from, to) in listOf(left + 4f to left + 44f, end to end - 60f, end to left + 4f)) {
            drag(from, names, to, names, steps = 8); settle(900)
            assertEquals("$from to $to", null, motion.asideOpen)
            assertEquals("no page", emptyList<Any>(), m.stack().toList())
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
        assertTrue("$b under ${button(R.string.a11y_add)}", b.l >= button(R.string.a11y_add).l && b.t >= button(R.string.set_lyrics).b - 0.6f && b.b <= bar()!!.b + 0.6f)
        fun level() = com.oneuibook.siren.next.playback.PlayerVolume.level(app, app.store.value.output, -1)
        for (k in listOf(0.2f, 0.8f)) {
            tap(b.l + (b.w - PlateauRows.LINE_SPEAKER / 2f - PlateauRows.volumeReach(PlayBar.form(spec()))) * k, b.cy); settle(600)
            assertEquals("a tap at $k of $b", k, level(), 0.08f)
        }
        assertEquals("the player stays down", 0f, motion.open.value, 0f)
        app.store.update { it.copy(output = com.oneuibook.siren.next.state.OutputDevice("s1", "로갈리", com.oneuibook.siren.next.state.OutputDevice.Kind.SIREN, "PC")) }; settle(900)
        tap(b.l + 4f, b.cy); settle(600)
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
            press(name); settle(1200); assertEquals("back at the cover", SideTab.NOW, motion.asideOpen)
            press(R.string.a11y_side_panel); settle(1200); assertEquals(null, motion.asideOpen)
        }
        done()
    }

    /**
     * Every figure of the sound under the artist (user 12-28 "flac 옆에 24bit 44.1이런거까지 나오게"), and right after it the device that plays when that is another one
     * (2027-01-02 "원격 재생할때 디바이스 이름 어디 나옴?", "ㅇㅇ" to the picture): a long name is cut before the five buttons, not the figures; once, and only then.
     */
    @Test fun theDeviceThatPlaysIsNamedByTheQuality() {
        tablet(); at(0f)
        fun inside(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::inside)
        fun parts() = inside(tagged(PlayBar.TAG).single())
        val long = "표승원의 아주 긴 이름을 가진 갤럭시 Z 폴드 울트라"
        for ((from, name) in listOf(1244f to "로갈리", 1244f to long, 1400f to "로갈리")) {
            device("tablet", from, 779f); resize(from, 779f); at(0f)
            val flac = com.oneuibook.siren.next.state.Quality("FLAC", 0, 24, 44.1f)
            app.store.update { it.copy(output = com.oneuibook.siren.next.state.OutputDevice("s1", name, com.oneuibook.siren.next.state.OutputDevice.Kind.SIREN, "PHONE"), fileQuality = flac, bpm = 124f) }
            settle(900)
            val q = parts().single { it.config.getOrNull(QualitySteps) != null }
            assertEquals("$from: the figures alone", listOf("FLAC 24bit/44.1kHz"), q.config[QualitySteps])
            val at = box(q); val artist = text(app.store.value.track!!.artist); val title = text(app.store.value.track!!.title); val said = text(name); val first = button(R.string.a11y_shuffle)
            assertTrue("$at under $artist under $title", artist.cy > title.cy + 10f && at.cy > artist.cy + 10f && abs(at.l - title.l) < 0.6f)
            val wide = android.graphics.Paint().apply { textSize = PlateauRows.LINE_QUALITY_SP }.measureText("FLAC 24bit/44.1kHz") + QualityLogo.size(PlateauRows.LINE_QUALITY_SP) + QualityLogo.GAP
            assertTrue("$from: after the figures, before the buttons: $said", said.l >= at.l + wide + 10f && said.l <= at.l + wide + 45f && said.r <= first.l + 0.6f && said.w > 30f && abs(said.cy - at.cy) < 1.5f)
            assertEquals("$from: once", 1, parts().count { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { name in it.text } == true })
            // (it opens the outputs, and never the player)
            val room = boxes(TAG_AWAY).single(); assertTrue("a finger has room on it: $room", room.h >= 32f)
            tap(said.l + 10f, said.cy); settle(900); assertEquals("the player stays down", 0f, motion.open.value, 0f); assertEquals("nor does the panel open", null, motion.asideOpen)
            assertTrue("the outputs are open", nodes().any { str(R.string.output_find_bt) in words(it) || str(R.string.output_no_devices) in words(it) }); tap(w * 0.5f, 60f); settle(900)
            // (nothing to say of the sound: it begins where the line does, after the service's mark if there is one)
            app.store.update { it.copy(fileQuality = null, output = com.oneuibook.siren.next.state.OutputDevice.THIS_PHONE) }; settle(900)
            assertTrue("this device needs no name", boxes(TAG_AWAY).isEmpty())
        }
        done()
    }

    /** The accent is read on a light and a dark ground, whatever colour it is. */
    @Test fun theNamesInkIsRead() {
        for (c in listOf(0xFFFFFFFF, 0xFF000000, 0xFFFF6D1F, 0xFFFFE94A, 0xFF1A2BD8, 0xFF9AE6B4)) for ((dark, ground) in listOf(true to 0xFF3C3C40, false to 0xFFD6D2DC)) {
            val ink = AwayName.ink(androidx.compose.ui.graphics.Color(c), dark)
            assertTrue("$c on $ground: $ink", com.oneuibook.siren.next.look.Backdrops.contrast(ink.toArgb(), ground.toInt()) >= 4.5)
        }
    }

    /** The water in the seek bar (user's pick "1번 좋고"): it never leaves the bar, goes up and down as it plays, and lies full when it rests. */
    @Test fun theWaterStaysInTheBar() {
        for (now in 0L..3000L step 50) for (x in 0..300) assertTrue(ThickBar.edge(x.toFloat(), now, 1f) in 1f..PlateauRows.LINE_THICK / 2f)
        assertTrue((0..144).map { ThickBar.edge(it.toFloat(), 0L, 1f) }.let { it.max() - it.min() } > 3.5f)
        assertTrue("it moves", abs(ThickBar.edge(10f, 0L, 1f) - ThickBar.edge(10f, 600L, 1f)) > 0.5f)
        assertEquals("paused", 0f, ThickBar.edge(10f, 600L, 0f), 0f)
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
