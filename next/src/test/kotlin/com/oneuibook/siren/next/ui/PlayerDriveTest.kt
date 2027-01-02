package com.oneuibook.siren.next.ui

import androidx.compose.runtime.MonotonicFrameClock
import com.oneuibook.siren.next.state.Panel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2.0.0 b68 item 6, plan S1: the self test's control set ends where the player's own buttons and gestures end, and
 * asks for nothing that is already so.
 */
class PlayerDriveTest {
    /** Every frame a second on: a run is over as soon as it is asked for. */
    private class Clock : MonotonicFrameClock {
        private var t = 0L
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R { t += 1_000_000_000L; return onFrame(t) }
    }

    private fun motion(onePane: Boolean = false) = PlayerMotion(CoroutineScope(Dispatchers.Unconfined + Clock())).also { it.onePane = onePane }

    private fun values(m: PlayerMotion) = listOf(m.open.value, m.expand.value, m.lyrics.value, m.sheet.value, if (m.info) 1f else 0f)

    @Test fun eachWayInEndsWhereTheButtonsEnd() {
        for (onePane in listOf(false, true)) {
            val byHand = motion(onePane); val byTest = motion(onePane)
            val d = PlayerDrive(byTest)
            // the music bar's tap
            byHand.run(byHand.open, 1f); d.open(true)
            assertEquals("open ($onePane)", values(byHand), values(byTest))
            // the lyrics' button
            byHand.toggleLyrics(); d.lyrics(true)
            assertEquals("lyrics ($onePane)", values(byHand), values(byTest))
            byHand.toggleLyrics(); d.lyrics(false)
            assertEquals("lyrics shut ($onePane)", values(byHand), values(byTest))
            // the strip's queue, then the swipe up to the song info, then down
            byHand.toggleSheet(); d.queue(true)
            assertEquals("queue ($onePane)", values(byHand), values(byTest))
            byHand.openInfo(); d.info(true)
            assertEquals("info ($onePane)", values(byHand), values(byTest))
            byHand.run(byHand.sheet, 0f); d.info(false)
            assertEquals("info shut ($onePane)", values(byHand), values(byTest))
            // the handle, both ways
            byHand.run(byHand.expand, 1f); d.expand(true)
            assertEquals("full ($onePane)", values(byHand), values(byTest))
            byHand.run(byHand.expand, 0f); d.expand(false)
            assertEquals("split ($onePane)", values(byHand), values(byTest))
        }
    }

    @Test fun askingForWhatIsAlreadySoChangesNothing() {
        val m = motion(); val d = PlayerDrive(m)
        d.open(true); d.lyrics(true)
        d.lyrics(true)
        assertEquals("a second ask does not shut the lyrics", 1f, m.lyrics.value, 0f)
        d.lyrics(false); d.queue(true); d.queue(true)
        assertEquals("a second ask does not take the queue down", 1f, m.sheet.value, 0f)
        assertFalse(m.info)
        d.queue(false); d.info(false)
        assertEquals(0f, m.sheet.value, 0f)
    }

    @Test fun resetShutsEverythingAndTheStateSaysSo() {
        val m = motion(); val d = PlayerDrive(m)
        d.open(true); d.expand(true); d.info(true)
        val s0 = d.state()
        assertTrue(s0.isOpen && s0.isFull && s0.infoOn && !s0.queueOn)
        assertTrue("at rest", s0.settled)
        d.reset(true)
        val s = d.state()
        assertTrue(s.isOpen)
        assertFalse(s.isFull || s.lyricsOn || s.queueOn || s.infoOn)
        d.reset(false)
        assertFalse(d.state().isOpen)
    }

    /**
     * 2.8.7 (user 12-13 "폴드에서도 가사, 곡정보, 다음재생 누를때 자동확장 이거 옵션으로"): with the setting on, the player
     * beside the pages takes the whole window as its lyrics, queue or song info opens, by a tap or a pull let go on its
     * way up; closing them leaves it wide; with the setting off nothing grows.
     */
    @Test fun thePlayerBesideThePagesGrowsAsAPanelOpensOnlyWhenAskedTo() {
        val ways = listOf<Pair<String, (PlayerMotion) -> Unit>>(
            "lyrics" to { it.toggleLyrics() },
            "queue" to { it.toggleSheet() },
            "queue, the strip beside its text" to { it.sheetUpOrDown() },
            "queue, the lyrics' button" to { it.lyricsQueue() },
            "queue, asked for by the menu" to { it.openQueue() },
            "song info" to { it.openInfo() },
            "pulled up and let go" to { it.drag(it.sheet, 0.6f); it.release(it.sheet, 0f) },
        )
        for (onePane in listOf(false, true)) for ((name, open) in ways) {
            val off = motion(onePane); off.run(off.open, 1f)
            open(off)
            assertEquals("$name ($onePane): the setting off, the split stays", 0f, off.expand.value, 0f)
            val on = motion(onePane); on.growForPanel = true; on.run(on.open, 1f)
            open(on)
            assertEquals("$name ($onePane): the whole window", 1f, on.expand.value, 0f)
            assertTrue("$name ($onePane): and the panel is open", on.lyrics.value == 1f || on.sheet.value == 1f)
        }
        val m = motion(true); m.growForPanel = true; m.run(m.open, 1f)
        m.toggleLyrics(); m.toggleLyrics()
        assertEquals("the lyrics shut", 0f, m.lyrics.value, 0f)
        assertEquals("shutting does not bring the split back", 1f, m.expand.value, 0f)
        m.run(m.expand, 0f)
        m.drag(m.sheet, 0.2f); m.release(m.sheet, 0f)
        assertEquals("a pull let go on its way back down opens nothing", 0f, m.sheet.value, 0f)
        assertEquals("and grows nothing", 0f, m.expand.value, 0f)
        // (12-25: the queue open beside the pages, its list pulled down a little and let go: it was up before)
        m.run(m.sheet, 1f)
        m.drag(m.sheet, -0.2f); m.release(m.sheet, 0f)
        assertEquals("back up", 1f, m.sheet.value, 0f)
        assertEquals("the split stays", 0f, m.expand.value, 0f)
        m.run(m.sheet, 0f)
        m.drag(m.sheet, 0.6f); m.release(m.sheet, 0f)
        assertEquals("pulled up from below it is opened as before", 1f, m.expand.value, 0f)
    }

    /**
     * The tablet's whole window as the self test has it: what one task on the main thread asks for starts only after it
     * ([rest]), and the screen lets go of the second pane once the first is shut (PlayerScreen's `firstOpen`).
     */
    private class Whole {
        private val waiting = ArrayDeque<Runnable>()
        private val later = object : kotlinx.coroutines.CoroutineDispatcher() {
            override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) { waiting += block }
        }
        val m = PlayerMotion(CoroutineScope(later + Clock()), open = true).also { it.onePane = true; it.panes = true }
        val d = PlayerDrive(m)
        private fun run() { while (waiting.isNotEmpty()) waiting.removeFirst().run() }
        fun rest() {
            run()
            if (m.lyrics.targetValue <= 0.5f && m.sheet.targetValue <= 0.5f) m.dropSecond()
            run()
        }
        fun act(f: PlayerDrive.() -> Unit) { d.f(); rest() }
    }

    /** The tablet's self test, 2027-01-02, "the queue did not come up: open": two asks in one task, which no finger can do. */
    @Test fun onTheWholeTabletTheQueueIsAskedForOnceTheLyricsHaveClosed() {
        val one = Whole()
        one.act { lyrics(true) }
        assertTrue(one.d.state().lyricsOn)
        one.act { lyrics(false); info(false); queue(true) }
        assertFalse("in one task it is the lyrics' second pane, and goes with them", one.d.state().run { lyricsOn || queueOn } || one.m.second != null)
        val two = Whole()
        two.act { lyrics(true) }
        two.act { lyrics(false); info(false) }
        two.act { queue(true) }
        assertTrue(two.d.state().run { queueOn && !lyricsOn && settled })
    }

    /** The self test's own round over the player's real movements there. */
    @Test fun theRoundFindsEveryPanelOnTheWholeTablet() {
        val w = Whole()
        val said = ArrayList<Pair<String, String>>()
        com.oneuibook.siren.next.selftest.Round(object : com.oneuibook.siren.next.selftest.RoundEnv {
            override fun drive() = w.d
            override fun <T> main(f: () -> T): T? = f()
            override fun sleep(ms: Long) = w.rest()
            override fun layout(): String? = null
            override fun shotsLeft() = 0
            override fun shoot(name: String, seams: Boolean) = null
            override fun watch(ms: Long, action: () -> Unit): List<com.oneuibook.siren.next.selftest.Frame> { action(); return emptyList() }
            override fun report(section: String, name: String, status: String, summary: String, detail: String) { said += name to "$status $summary" }
        }).full(song = true)
        for (p in listOf("cover", "lyrics", "queue", "song info")) assertTrue("$p: $said", said.single { it.first == "round · player · $p" }.second.startsWith("PASS"))
        assertFalse(said.toString(), said.any { it.second.startsWith("FAIL") || it.second.startsWith("WARN") })
    }

    /** User 12-23 "뒤로가기하니까 꺼진다": the player that showed a Siren now gone closes by itself, whatever is open in it. */
    @Test fun shutClosesThePlayerFromWhereverItStands() {
        for (onePane in listOf(false, true)) for (full in listOf(false, true)) for (open in listOf<(PlayerDrive) -> Unit>({}, { it.lyrics(true) }, { it.queue(true) }, { it.info(true) })) {
            val m = motion(onePane); val d = PlayerDrive(m)
            d.open(true); d.expand(full); open(d)
            m.shut()
            val s = d.state()
            assertFalse(s.isOpen || s.isFull || s.lyricsOn || s.queueOn || s.infoOn)
        }
    }

    /**
     * User 12-23 on the Tab S10+ ("태블릿에서 자동 전체화면 켜면 한단계씯이 아니라 한번에 전체로 가네", "ㅇㅇㅇ" to 1/3 → 2/3 →
     * the whole window): each opening goes one line of the split further, what is open staying beside what opens; each
     * closing takes its own step back; a finger on the handle in between, and nothing goes back by itself.
     */
    @Test fun onTheTabletEachOpeningGoesOneStepAndClosingTakesItBack() {
        // (the screen's part: the share's line, and what a pane needs to open beside the first)
        class Screen(first: Boolean) {
            private val scope = CoroutineScope(Dispatchers.Unconfined + Clock())
            val m = motion(true)
            var atFirst = first
            init {
                m.growForPanel = true
                m.lines = PlayerMotion.Lines({ atFirst }, { atFirst = false })
                m.run(m.open, 1f)
                settle()
            }
            fun settle() = repeat(4) {
                androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
                m.panes = m.expand.value > 0f
                if (!m.panes) m.dropSecond()
            }
            fun does(what: PlayerMotion.() -> Unit) { m.what(); settle() }
            val full get() = m.expand.value == 1f
        }
        val ways = listOf<Pair<Panel, PlayerMotion.() -> Unit>>(
            Panel.LYRICS to { toggleLyrics() }, Panel.QUEUE to { openQueue() }, Panel.QUEUE to { toggleSheet() },
            Panel.INFO to { openInfo() })
        fun PlayerMotion.shows(p: Panel) = when (p) {
            Panel.LYRICS -> lyrics.value == 1f && second != Panel.LYRICS || second == p
            else -> sheet.value == 1f && info == (p == Panel.INFO) || second == p
        }
        for ((a, openA) in ways) for ((b, openB) in ways) if (a != b) {
            val s = Screen(first = true)
            s.does(openA)
            assertTrue("$a: the second line, not the whole window", !s.atFirst && !s.full && s.m.shows(a) && s.m.openPanels == 1)
            s.does(openB)
            assertTrue("$a, $b: the whole window, both open", s.full && s.m.openPanels == 2 && s.m.shows(a) && s.m.shows(b))
            assertTrue(s.m.backStep()); s.settle()
            assertTrue("$b closed: the split again, $a open", !s.full && s.m.openPanels == 1 && s.m.shows(a))
            assertTrue(s.m.backStep()); s.settle()
            assertTrue("all closed (the first line: the screen)", !s.full && s.m.openPanels == 0)
        }
        for ((a, openA) in ways) {
            val s = Screen(first = false)
            s.does(openA)
            assertTrue("$a at the second line: the whole window", s.full && s.m.shows(a))
            assertTrue(s.m.backStep()); s.settle()
            assertTrue("$a closed: the second line again", !s.full && s.m.openPanels == 0)
            s.does(openA)
            s.m.forgetGrown()
            assertTrue(s.m.backStep()); s.settle()
            assertTrue("$a after a finger moved the handle: it stays", s.full)
        }
        // (the strip beside its text: up with the queue the same way, and with the song info up it still only shuts it)
        Screen(first = true).run {
            does { toggleLyrics() }; does { sheetUpOrDown() }
            assertTrue(full && m.shows(Panel.LYRICS) && m.shows(Panel.QUEUE))
        }
        Screen(first = true).run {
            does { openInfo() }; does { sheetUpOrDown() }
            assertTrue(!full && m.openPanels == 0)
        }
        // (pulled up by hand, the same one step)
        val s = Screen(first = true)
        s.does { drag(sheet, 0.6f); release(sheet, 0f) }
        assertTrue(!s.atFirst && !s.full && s.m.sheet.value == 1f)
    }
}
