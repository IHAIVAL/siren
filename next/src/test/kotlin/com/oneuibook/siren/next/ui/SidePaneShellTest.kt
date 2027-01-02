package com.oneuibook.siren.next.ui

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.Items
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * The panel beside a tablet's page, in the whole app: what plays, and over it its lyrics or the queue, one at a time (user 2026-12-28 11:33 KST
 * "누른 것만 열기"; 2027-01-02 20:46 "가사랑 재생중 추가 클릭으로 켜지는거지"), 15:59 "아니지 이제 플레이어를 펼 필요가 없지..?", 16:00 "거기에 캔버스랑 앨범, 곡정보 볼수 있는 패널을 pc처럼"). In the window of the
 * user's Tab S10+.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1400dp-night-mdpi")
class SidePaneShellTest : TabletRig() {
    private val lyrics = R.string.set_lyrics
    private val queue = R.string.lyrics_queue
    private val side = R.string.a11y_side_panel

    private fun users() { tablet(); resize(1244f, 779f); device("tablet", 1244f, 779f); at(0f); settle(900) }
    private fun bar(): LBox? = boxes(PlayBar.TAG).singleOrNull()
    /** The song's cover on it, which opens the player. */
    private fun cover(): LBox = PlayBar.spot(spec()).art
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
    private fun button(name: Int): LBox =
        box(all(tagged(PlayBar.TAG).single()).first { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(str(name)) == true })
    private fun press(name: Int) = button(name).let { tap(it.cx, it.cy) }
    private fun pane(tag: String): LBox? = boxes(tag).lastOrNull()
    private fun card(): LBox? = pane(SidePane.TAG)
    private fun room() = SidePane.room(spec())

    @Test fun thatAloneOpens() {
        users()
        val wide = pageEnd(); val names = column()!!; val foot = bar()!!
        assertEquals("nothing there", null, card())
        press(lyrics); settle(1500)
        fun standsWith(p: SideTab, tag: String, not: String) {
            assertEquals("the player stays down", 0f, motion.open.value, 0f)
            assertEquals(p, motion.asideOpen)
            assertEquals("the bar is where it was", foot, bar())
            val c = card()!!; val b = SidePane.box(spec())
            assertEquals(b.l, c.l, 1f); assertEquals(b.t, c.t, 1f); assertEquals(b.r, c.r, 1f); assertEquals(b.b, c.b, 1f)
            assertTrue("it ends over the bar", c.b <= foot.t + 0.5f)
            assertTrue("$tag in it", pane(tag)!!.let { it.l >= c.l - 0.5f && it.r <= c.r + 0.5f && it.t >= c.t - 0.5f && it.b <= c.b + 0.5f })
            assertEquals("and not the other", null, pane(not))
            assertEquals("the column keeps its names", names, column()!!, 1f)
            assertEquals("the page ends beside it", w - room(), pageEnd(), 1f)
            // (a third of the window, 412dp with a rail in it, until 12-28)
            assertTrue("the page has room: ${pageEnd() - names}", pageEnd() - names > 540f)
        }
        standsWith(SideTab.LYRICS, SidePane.TAG_LINES, SidePane.TAG_QUEUE)
        press(queue); settle(1500)
        standsWith(SideTab.QUEUE, SidePane.TAG_QUEUE, SidePane.TAG_LINES)
        press(lyrics); settle(1500)
        standsWith(SideTab.LYRICS, SidePane.TAG_LINES, SidePane.TAG_QUEUE)
        press(lyrics); settle(1500)
        standsWith(SideTab.NOW, SidePane.TAG_NOW, SidePane.TAG_LINES)
        cover().let { tap(it.cx, it.cy) }; settle(1500)
        assertEquals(null, motion.asideOpen); assertEquals(null, card())
        assertEquals("the page has the window again", wide, pageEnd(), 1f)
        // (the bar's cover and names: what plays)
        cover().let { tap(it.cx, it.cy) }; settle(1500)
        standsWith(SideTab.NOW, SidePane.TAG_NOW, SidePane.TAG_LINES)
        press(queue); settle(1500)
        cover().let { tap(it.cx, it.cy) }; settle(1500)
        standsWith(SideTab.NOW, SidePane.TAG_NOW, SidePane.TAG_QUEUE)
        done()
    }

    /**
     * (user 2027-01-02 20:45 KST "전개 버튼 누르면 기본 패널인채 열리고", 20:46 "가사랑 재생중 추가 클릭으로 켜지는거지", "패널 끄면 같이 꺼지고") The panel's button
     * opens it at the cover and shuts it, whatever lies over that; the other two are on or off over the cover, each alone, and open it
     * where it is shut. Each says whether it is on.
     */
    @Test fun theThreeButtons() {
        users()
        fun on(name: Int) = all(tagged(PlayBar.TAG).single()).first { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(str(name)) == true }.config.getOrNull(SemanticsProperties.Selected)
        var n = 0
        for ((name, opens) in listOf(side to SideTab.NOW, lyrics to SideTab.LYRICS, lyrics to SideTab.NOW, queue to SideTab.QUEUE, lyrics to SideTab.LYRICS, side to null,
            side to SideTab.NOW, queue to SideTab.QUEUE, queue to SideTab.NOW, side to null, queue to SideTab.QUEUE, side to null, lyrics to SideTab.LYRICS, lyrics to SideTab.NOW, side to null)) {
            press(name); settle(1200); val what = "press ${++n}, ${str(name)}"
            assertEquals(what, opens, motion.asideOpen)
            val there = listOf(SidePane.TAG_NOW, SidePane.TAG_LINES, SidePane.TAG_QUEUE).filter { pane(it) != null }
            assertEquals(what, when (opens) { null -> emptyList(); SideTab.NOW -> listOf(SidePane.TAG_NOW); SideTab.LYRICS -> listOf(SidePane.TAG_LINES); SideTab.QUEUE -> listOf(SidePane.TAG_QUEUE) }, there)
            assertEquals("$what: what is lit", listOf(opens != null, opens == SideTab.LYRICS, opens == SideTab.QUEUE), listOf(on(side), on(lyrics), on(queue)))
            assertEquals(what, opens != null, card() != null)
        }
        done()
    }

    /** Back takes away what lies over the cover, then closes the panel, before the pages go back. */
    @Test fun backShutsIt() {
        users()
        m.open(Route.Listing("좋아요 표시한 곡", "liked")); settle(1500)
        press(queue); settle(1500)
        back(); settle(1500)
        assertEquals("the queue first", SideTab.NOW, motion.asideOpen); assertTrue(pane(SidePane.TAG_NOW) != null); assertEquals(null, pane(SidePane.TAG_QUEUE))
        back(); settle(1500)
        assertEquals(null, motion.asideOpen); assertEquals(null, card())
        assertEquals("the page stays", 1, m.stack().size)
        back(); settle(1200)
        assertEquals("then the page", 0, m.stack().size)
        done()
    }

    /** In and out it goes one way at the player's pace, the page beside it goes with it, and the bar and the column stand still. */
    @Test fun itComesAndGoesInOneMovement() {
        users()
        val names = column()!!; val foot = bar()!!; val wide = pageEnd()
        for (opens in listOf(true, false)) {
            val b = button(if (opens) lyrics else side); down(b.cx to b.cy); frame(2); up()
            val at = ArrayList<Float>(); val ends = ArrayList<Float>()
            repeat(60) {
                frame()
                at += card()?.l ?: (w + 6f); ends += pageEnd()
                assertEquals("the column", names, column()!!, 0.5f); assertEquals("the bar", foot, bar())
                assertEquals("the player", 0f, motion.open.value, 0f)
            }
            settle(600)
            assertTrue("one way: $at", at.zipWithNext().all { (x, y) -> if (opens) y <= x + 0.5f else y >= x - 0.5f })
            assertTrue("seen on its way: $at", at.count { it > SidePane.box(spec()).l + 8f && it < w - 8f } >= 4)
            // (user 12-29 "커버 열때 메인화면이 유동적으로 움직이지 않는점": until then it was laid out once and faded over)
            assertTrue("the page goes along, one way: $ends", ends.zipWithNext().all { (x, y) -> if (opens) y <= x + 1f else y >= x - 1f })
            assertTrue("on its way for some frames: $ends", ends.map { Math.round(it) }.distinct().size >= 6)
            assertEquals(if (opens) w - room() else wide, pageEnd(), 1f)
        }
        done()
    }

    /** (user 12-29 "크기조절 돌려줘도 되지 않을까?", "핸들은 최대를 50퍼로") Its edge goes with the finger, the pages too, and all it holds has that width from then on. */
    @Test fun theUserMakesItWider() {
        users(); press(queue); settle(1500)
        val first = room(); val names = column()!!
        val gap = card()!!.l - pageEnd()
        fun drag(by: Float) { val g = pane(SidePane.TAG_GRIP)!!; assertEquals("on the gap", card()!!.l - 3f, g.cx, 1.5f); down(g.cx to g.cy); frame(2); move(by, 0f, 24); frame(3) }
        drag(-120f)
        val held = card()!!.l
        assertTrue("it goes along: $held from ${w - first}", held < w - first - 60f); assertEquals("the page with it", held - gap, pageEnd(), 1.5f)
        up(); settle(900)
        assertEquals("where it was let go", held, card()!!.l, 1.5f); assertEquals(w - room(), pageEnd(), 1f); assertEquals("the column", names, column()!!, 1f); assertEquals("the player", 0f, motion.open.value, 0f)
        press(lyrics); settle(1500); assertEquals("the lyrics too", held, card()!!.l, 1.5f)
        press(side); settle(1500); press(lyrics); settle(1500); assertEquals("and the next time", held, card()!!.l, 1.5f)
        drag(-500f); up(); settle(900); assertEquals("half at most", w / 2f, card()!!.l, 6f)
        drag(700f); up(); settle(900); assertEquals("a phone's lyrics at least", 300f, card()!!.w, 1.5f)
        // (near a width that shows a Canvas whole it is that; it was so near the width it had at first until 2027-01-02, [CiderMotionSideGripTest]; the finger goes about 20dp before a drag is one)
        val canvas = card()!!.h * 9f / 16f
        drag(300f - (canvas - 4f) - 16f); up(); settle(900); assertEquals(canvas, card()!!.w, 0.6f); assertTrue("$first", first > room() + 20f)
        done()
    }

    /** Its large cover opens the player over the whole window; Back leads down again, straight, and then shuts the panel. */
    @Test fun thePlayerComesOverTheWholeWindow() {
        users()
        val names = column()!!
        cover().let { tap(it.cx, it.cy) }; settle(1500)
        val face = pane(TAG_SIDE_FACE)!!
        assertTrue("its cover in it: $face", face.l >= card()!!.l && face.r <= card()!!.r && face.w > 200f)
        tap(face.cx, face.cy)
        repeat(60) { frame(); column()?.let { assertEquals("the column stays under it", names, it, 0.5f) }
            // (the page stands under the bar as it did: nothing black comes there on the way)
            if (lay().pane.t > spec().insets.top + 8f) assertEquals("the status bar's icons stay the page's at ${motion.open.value}", null, StatusInk.player) }
        settle(1500)
        assertEquals(1f, motion.open.value, 0.001f); assertEquals("the whole window", 1f, share(), 0f); assertEquals(w, lay().pane.w, 1f)
        back(); settle(1800)
        assertEquals("down at one press", 0f, motion.open.value, 0f)
        assertEquals(SideTab.NOW, motion.asideOpen); assertTrue(card() != null); assertEquals(w - room(), pageEnd(), 1f)
        back(); settle(1500); assertEquals(null, motion.asideOpen); assertEquals(null, card())
        // (pulled up over the lyrics or the queue it has the same open)
        for ((name, tab) in listOf(lyrics to SideTab.LYRICS, queue to SideTab.QUEUE)) {
            press(name); settle(1500)
            motion.run(motion.open, 1f); settle(1800)
            assertEquals("$tab", if (tab == SideTab.LYRICS) 1f else 0f, motion.lyrics.value, 0.001f)
            assertEquals("$tab", if (tab == SideTab.QUEUE) 1f else 0f, motion.sheet.value, 0.001f)
            motion.run(motion.open, 0f); settle(1800)
            assertEquals(tab, motion.asideOpen)
            press(side); settle(1500)
        }
        done()
    }

    /** The song's info comes over what is open, and Back takes that away first. */
    @Test fun theSongsInfoRisesOverIt() {
        users(); cover().let { tap(it.cx, it.cy) }; settle(1500)
        // (fdc911f5: no ⓘ in its corner any more; the line at its foot, which a screen reader finds by that name, takes a tap too)
        val i = nodes().last { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(str(R.string.side_info)) == true }.let(::box)
        assertTrue("the line at its foot: $i", card()!!.let { c -> i.b >= c.b - 1f && abs(i.cx - c.cx) < 1f && i.w < 100f })
        tap(i.cx, i.cy); settle(1500)
        val info = pane(SidePane.TAG_INFO)!!; val c = card()!!
        assertEquals(c.l, info.l, 1f); assertEquals(c.b, info.b, 1f)
        assertEquals("nothing else under it", null, pane(SidePane.TAG_NOW))
        back(); settle(1200)
        assertEquals(null, pane(SidePane.TAG_INFO)); assertTrue(pane(SidePane.TAG_NOW) != null); assertEquals(SideTab.NOW, motion.asideOpen)
        // (user 12-29: by a pull, with the finger all the way; the player stays down)
        down(c.cx to c.cy); frame(2); move(0f, -c.h * 0.3f, 12); frame(3)
        assertEquals("with the finger", 0.3f, motion.asideInfoUp.value, 0.06f); assertTrue(pane(SidePane.TAG_NOW) != null)
        move(0f, -c.h * 0.15f, 6); move(0f, -8f, 2); frame(3); up(); settle(1200)
        assertEquals(1f, motion.asideInfoUp.value, 0f); assertEquals(null, pane(SidePane.TAG_NOW)); assertEquals(0f, motion.open.value, 0f)
        down(c.l + 60f to c.t + 30f); frame(2); move(0f, c.h * 0.7f, 12); frame(2); up(); settle(1200)
        assertEquals("by its head down again", null, pane(SidePane.TAG_INFO)); assertEquals(SideTab.NOW, motion.asideOpen)
        // (all the way up and all the way down under one finger)
        down(c.cx to c.b - 60f); frame(2); move(0f, -(c.h - 70f), 12); move(0f, c.h - 80f, 12); frame(2); up(); settle(1200)
        assertEquals(0f, motion.asideInfoUp.value, 0f); assertTrue(pane(SidePane.TAG_NOW) != null)
        done()
    }

    /** What plays has all of it: the cover whole and as wide as it, and over and under that its mirror, which meets it at its edge. */
    @Test fun theCoverAndItsMirrorFillIt() {
        users(); cover().let { tap(it.cx, it.cy) }; settle(1500)
        val c = card()!!; val face = pane(TAG_SIDE_FACE)!!
        assertEquals(c.l, face.l, 0.6f); assertEquals(c.t, face.t, 0.6f); assertEquals(c.r, face.r, 0.6f); assertEquals(c.b, face.b, 0.6f)
        val seen = look(whole); val top = c.cy - c.w / 2f; val foot = c.cy + c.w / 2f
        assertTrue("there is room for it: $c", top - c.t > 40f)
        for (x in listOf(0.2f, 0.4f, 0.6f, 0.8f)) for ((at, way) in listOf(top to -1f, foot to 1f)) {
            val px = c.l + c.w * x
            assertTrue("no edge at $x, $at", apart(seen.at(px, at + way * 2.5f), seen.at(px, at - way * 2.5f)) <= 40)
        }
        done()
    }

    /** Whether it is open, and at what, is kept for the next time. */
    @Test fun itIsKept() {
        users(); val kept = app.browse.prefs
        press(queue); settle(1500)
        assertEquals(true, kept.getBoolean("side_panel", false)); assertEquals("QUEUE", kept.getString("side_panel_tab", null))
        press(queue); settle(1500)
        assertEquals(true, kept.getBoolean("side_panel", false)); assertEquals("NOW", kept.getString("side_panel_tab", null))
        press(queue); settle(1500); press(side); settle(1500)
        assertEquals(false, kept.getBoolean("side_panel", true)); assertEquals("shut, the next time is the cover's", "NOW", kept.getString("side_panel_tab", null))
        done()
    }

    /** An album's page: the moment the pane has come, and the moment the player has over it, move nothing on it. */
    @Test fun noPageJumpsAsItLands() {
        users()
        val songs = (1..12).map { Fixtures.track("s$it", "Song number $it", "IVE", "al_t1") }
        val album = Fixtures.album("al_t1", "Second Half", "IVE")
        f.ok("/albums/al_t1", album.put("tracks", org.json.JSONObject(Fixtures.page(*songs.toTypedArray()))).toString())
        m.select(Tab.HOME); m.open(Route.Detail(Items.of(JSONArray().put(album)).first())); settle(2000)
        // (its name: beside the pane the cover is so large that the songs start under the row)
        fun named(): LBox? = nodes().lastOrNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Second Half" } == true }?.let(::box)
        fun lands(what: String, k: () -> Float, end: Float) {
            var last: LBox? = null; var n = 0
            repeat(140) { frame(); val now = named(); val was = last
                if (k() == end && was != null && now != null && n++ in 1..3) assertTrue("$what: $was -> $now", abs(now.l - was.l) < 2f && abs(now.t - was.t) < 2f)
                last = now }
            assertTrue(what, n > 0); settle(600)
        }
        press(lyrics); lands("the panel", { motion.aside.value }, 1f)
        assertTrue("its name is there", named() != null)
        // (under the player standing open the page is not there)
        motion.run(motion.open, 1f); settle(1800)
        motion.run(motion.open, 0f); lands("and down", { motion.open.value }, 0f)
        done()
    }

    /**
     * (26.1229.4, user 12-29: with the panel open an album's page kept the whole window's width, its songs' lengths, ✓ and ⋮
     * under the panel) A page beside it is laid out for what it leaves: at its first width, at half the window, and a page
     * opened while it stands there.
     */
    @Test fun aPageBesideItEndsBesideIt() {
        users()
        // (an album's row has its length as a part of it, not as the column of [SongCols]: looked for by that one's tag this found none at any width and had guarded nothing, 2027-01-02)
        for ((name, page) in songPages()) {
            fun open() { m.select(Tab.HOME); m.open(page); settle(2000) }
            open()
            // (a wide artist's page has its songs in cards that are slid sideways, and on under its edge: seen where it is upright)
            val rows = name != "an artist"
            if (rows) assertTrue("$name: the lengths alone", rowEnds().first.isNotEmpty())
            press(lyrics); settle(1500)
            if (rows) endsBeside("$name at first", true)
            // (half the window, by its grip: rows as narrow as that say no length, so their ⋮ says where they end)
            fun grip(dx: Float) { val g = pane(SidePane.TAG_GRIP)!!; down(g.cx to g.cy); frame(2); move(dx, 0f, 24); frame(3); up(); settle(900) }
            grip(-500f)
            assertEquals("half", w / 2f, card()!!.l, 6f)
            endsBeside("$name at half", false)
            // (a page opened with it there)
            m.back(); settle(1200); open()
            endsBeside("$name opened beside it", false)
            grip(500f); if (rows) endsBeside("$name at its narrowest", true)
            m.back(); settle(900); press(side); settle(1200)
        }
        done()
    }

    /** Its lyrics are made before the button is pressed (the letters are pictures other threads make: they came in after it), and are not seen, nor read out. */
    @Test fun itsLyricsAreMadeAhead() {
        users()
        fun held(): Long { repeat(20) { Thread.sleep(20); frame(2) }; return LyricsMemory.held }
        settle(1500); val shut = held()
        assertTrue("made while it is shut: $shut", shut > 0L)
        assertEquals("not seen", null, card()); assertEquals(null, pane(SidePane.TAG_LINES))
        press(lyrics); settle(1500)
        assertTrue(pane(SidePane.TAG_LINES) != null)
        press(side); settle(1500)
        assertEquals(null, card()); assertEquals(null, pane(SidePane.TAG_LINES))
        done()
    }

    /** What is in it does its work there: a song of the user's own queue goes to another place by its grip, and Aa opens its menu. */
    @Test fun itsPartsDoTheirWork() {
        users()
        app.mixed.play(List(8) { UnifiedPlaylists.Entry.fromTrack(Track(TrackId("local:${1 + it % 5}"), "섞은 $it", "가수", durationMs = 180_000L), "content://media/external/audio/media/${1 + it % 5}")!! }, PlayContext(ContextKind.PLAYLIST, "목록"), 0, false)
        fun titles() = app.mixed.fullQueue().drop(1).map { it.title }
        app.store.update { it.copy(upNext = titles().map { t -> Track(TrackId("local:" + app.mixed.fullQueue().first { e -> e.title == t }.id), t, "가수", durationMs = 180_000L) }) }; settle(1200)
        press(queue); settle(1500)
        val first = titles(); val c = card()!!
        fun row(t: String) = nodes().first { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == t } == true }.let(::box)
        val step = row(first[1]).cy - row(first[0]).cy
        down(c.r - PANEL_SIDE - 14f - 13f to row(first[0]).b); frame(2); move(0f, step * 2f, 25); up(); settle(900)
        assertEquals("two down: ${titles()}", first[0], titles()[2])
        assertEquals("nothing else moved", 0f, motion.open.value, 0f); assertEquals(SideTab.QUEUE, motion.asideOpen)
        press(lyrics); settle(1500)
        fun said(t: String) = nodes().lastOrNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith(t) } == true }?.let(::box)
        assertEquals("no menu yet", null, said(str(R.string.lyrics_size)))
        said("Aa")!!.let { assertTrue("$it in ${card()}", it.l > card()!!.l && it.b <= card()!!.b); tap(it.cx, it.cy) }; settle(900)
        assertTrue("Aa's menu", said(str(R.string.lyrics_size)) != null)
        back()
        assertEquals("Back shuts that alone", null, said(str(R.string.lyrics_size))); assertEquals(SideTab.LYRICS, motion.asideOpen)
        done()
    }

    /** With nothing playing it is shut; in a window without the bar it is not there, and Back is the page's. */
    @Test fun nowhereElse() {
        users(); press(lyrics); settle(1500)
        resize(779f, 1244f); settle(1200)
        assertEquals("the tablet upright", null, card())
        resize(1244f, 779f); at(0f); settle(1200)
        assertTrue("on its side again it is there", card() != null)
        app.store.update { it.copy(track = null) }; settle(1500)
        assertEquals(null, motion.asideOpen); assertEquals(null, card())
        done()
    }

}
