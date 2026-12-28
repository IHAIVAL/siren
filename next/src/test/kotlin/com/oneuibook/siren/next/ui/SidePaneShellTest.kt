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
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.Panel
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
 * What the lyrics' and the queue's buttons of a tablet's play bar open, in the whole app: that alone, at the pages' right (user
 * 2026-12-28 11:29 KST "두개가 동시에 열리는데 이거이제그만해야하지 않나", 11:33 "누른 것만 열기"). In the window of the user's Tab S10+.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1400dp-night-mdpi")
class SidePaneShellTest : TabletRig() {
    private val lyrics = R.string.set_lyrics
    private val queue = R.string.lyrics_queue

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
        fun standsWith(p: Panel, tag: String, not: String) {
            assertEquals("the player stays down", 0f, motion.open.value, 0f)
            assertEquals(p, motion.asideOpen)
            assertEquals("the bar is where it was", foot, bar())
            val c = card()!!; val b = SidePane.box(spec())
            assertEquals(b.l, c.l, 1f); assertEquals(b.t, c.t, 1f); assertEquals(b.r, c.r, 1f); assertEquals(b.b, c.b, 1f)
            assertTrue("it ends over the bar", c.b < foot.t)
            assertTrue("$tag in it", pane(tag)!!.let { it.l >= c.l - 0.5f && it.r <= c.r + 0.5f && it.t >= c.t - 0.5f && it.b <= c.b + 0.5f })
            assertEquals("and not the other", null, pane(not))
            assertEquals("the column keeps its names", names, column()!!, 1f)
            assertEquals("the page ends beside it", w - room(), pageEnd(), 1f)
            // (a third of the window, 412dp with a rail in it, until 12-28)
            assertTrue("the page has room: ${pageEnd() - names}", pageEnd() - names > 540f)
        }
        standsWith(Panel.LYRICS, SidePane.TAG_LINES, SidePane.TAG_QUEUE)
        press(queue); settle(1500)
        standsWith(Panel.QUEUE, SidePane.TAG_QUEUE, SidePane.TAG_LINES)
        press(lyrics); settle(1500)
        standsWith(Panel.LYRICS, SidePane.TAG_LINES, SidePane.TAG_QUEUE)
        press(lyrics); settle(1500)
        assertEquals("its button again shuts it", null, motion.asideOpen); assertEquals(null, card())
        assertEquals("the page has the window again", wide, pageEnd(), 1f)
        done()
    }

    /** Back closes it, before the pages go back. */
    @Test fun backShutsIt() {
        users()
        m.open(Route.Listing("좋아요 표시한 곡", "liked")); settle(1500)
        press(queue); settle(1500)
        back(); settle(1500)
        assertEquals(null, motion.asideOpen); assertEquals(null, card())
        assertEquals("the page stays", 1, m.stack().size)
        back(); settle(1200)
        assertEquals("then the page", 0, m.stack().size)
        done()
    }

    /** In and out it goes one way at the player's pace, the page beside it is laid out once, and the bar and the column stand still. */
    @Test fun itComesAndGoesInOneMovement() {
        users()
        val names = column()!!; val foot = bar()!!; val wide = pageEnd()
        for (opens in listOf(true, false)) {
            val b = button(lyrics); down(b.cx to b.cy); frame(2); up()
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
            val laid = ends.map { Math.round(it) }.distinct()
            assertTrue("the page is laid out once: $laid", laid.size <= 2 && abs(laid.last() - if (opens) w - room() else wide) <= 1f)
        }
        done()
    }

    /** The bar opens the player over it with the same panel in the same place; down again it is there still; shut in the player it is gone. */
    @Test fun thePlayerComesUpOverIt() {
        users()
        for (full in listOf(false, true)) {
            Looks.set(app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE), Looks.PANEL_EXPAND, full); settle(300)
            press(lyrics); settle(1500)
            val stood = pane(SidePane.TAG_LINES)!!
            cover().let { tap(it.cx, it.cy) }; settle(1800)
            assertEquals("open", 1f, motion.open.value, 0.001f); assertEquals("beside the pages", 0f, motion.expand.value, 0.001f)
            assertEquals("the lyrics in it", 1f, motion.lyrics.value, 0.001f)
            assertEquals("half and half", lines()[1], share(), 0.001f)
            assertEquals("not seen under it", null, card())
            val there = pane(TAG_PAGE)!!
            assertEquals("the lines where they were", (stood.l + stood.r) / 2f, (there.l + there.r) / 2f, 12f)
            // (another one opened in the player is the one beside the pages after it)
            motion.openQueue(); settle(1500)
            motion.run(motion.expand, 0f); motion.dropSecond(); settle(900)
            val last = if (motion.sheet.value > 0.5f) Panel.QUEUE else Panel.LYRICS
            motion.run(motion.open, 0f); settle(1800)
            assertEquals("the player down", last, motion.asideOpen); assertTrue(card() != null)
            assertEquals(w - room(), pageEnd(), 1f)
            // (shut there, it is not in the player that comes next)
            press(if (last == Panel.QUEUE) queue else lyrics); settle(1500)
            assertEquals(null, motion.asideOpen)
            cover().let { tap(it.cx, it.cy) }; settle(1800)
            assertEquals("the player alone", 0f, motion.lyrics.value + motion.sheet.value, 0f); assertEquals(lines()[0], share(), 0.001f)
            // (and shut in the player, it is not there after it)
            motion.run(motion.open, 0f); settle(1500)
            press(queue); settle(1500); cover().let { tap(it.cx, it.cy) }; settle(1800)
            back(); settle(1500); assertEquals(0f, motion.sheet.value, 0f); assertEquals(1f, motion.open.value, 0f)
            back(); settle(1800); assertEquals(0f, motion.open.value, 0f)
            assertEquals(null, motion.asideOpen); assertEquals(null, card()); assertEquals(w, pageEnd(), 1f)
        }
        done()
    }

    /** On the way up the page and what is beside it go one way, and the player's pane is as wide as the lyrics ask from the start. */
    @Test fun thePlayersWayOverIt() {
        users(); press(lyrics); settle(1500)
        val named = column()!!
        cover().let { down(it.cx to it.cy) }; frame(2); up()
        val seen = ArrayList<Float>()
        repeat(120) { frame(); seen += column()!!; if (motion.open.value > 0f) assertEquals("open ${motion.open.value}", lines()[1], share(), 0.001f) }
        settle(600)
        assertTrue("one way from $named: $seen", seen.first() >= named - 12f && seen.zipWithNext().all { (a, b) -> b <= a + 0.5f && a - b < 60f })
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
        press(lyrics)
        settle(1500); assertTrue("its name is there", named() != null)
        cover().let { down(it.cx to it.cy) }; frame(2); up(); lands("the player over it", { motion.open.value }, 1f)
        motion.run(motion.open, 0f); lands("and down", { motion.open.value }, 0f)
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
        press(lyrics); settle(1500)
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
        assertEquals("nothing else moved", 0f, motion.open.value, 0f); assertEquals(Panel.QUEUE, motion.asideOpen)
        press(lyrics); settle(1500)
        fun said(t: String) = nodes().lastOrNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith(t) } == true }?.let(::box)
        assertEquals("no menu yet", null, said(str(R.string.lyrics_size)))
        said("Aa")!!.let { assertTrue("$it in ${card()}", it.l > card()!!.l && it.t < card()!!.t + 60f); tap(it.cx, it.cy) }; settle(900)
        assertTrue("Aa's menu", said(str(R.string.lyrics_size)) != null)
        back()
        assertEquals("Back shuts that alone", null, said(str(R.string.lyrics_size))); assertEquals(Panel.LYRICS, motion.asideOpen)
        done()
    }

    /** With nothing playing it is shut; in a window without the bar it is not there, and Back is the page's. */
    @Test fun nowhereElse() {
        users(); press(lyrics); settle(1500)
        resize(779f, 1244f); settle(1200)
        assertEquals("the tablet upright", null, card()); assertEquals(false, motion.asideFirst)
        resize(1244f, 779f); at(0f); settle(1200)
        assertTrue("on its side again it is there", card() != null)
        app.store.update { it.copy(track = null) }; settle(1500)
        assertEquals(null, motion.asideOpen); assertEquals(null, card())
        done()
    }

}
