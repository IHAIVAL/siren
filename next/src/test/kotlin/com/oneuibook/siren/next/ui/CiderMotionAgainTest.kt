package com.oneuibook.siren.next.ui

import android.content.pm.ActivityInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import com.oneuibook.siren.next.MainActivity
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.settings.Ground
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The system makes the activity anew (another text size, another language; until 2027-01-02 a keyboard too): the player, and what was
 * open in it, stand as they did, in the first frame (user 2027-01-02 "화면간에 전환 안끊길수 있나", docs/DESIGN.md §9 "창이 바뀔 때").
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1400dp-night-mdpi")
class CiderMotionAgainTest : TabletRig() {
    private fun on(w0: Float, h0: Float, name: String) {
        becomes(null, w0 to h0); boot(w0, h0); device(name, maxOf(w0, h0), minOf(w0, h0)); Ground.set(m.prefs, Ground.NONE)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }; m.select(Tab.HOME); settle(900)
    }
    private fun standing() = listOf(motion.open, motion.expand, motion.lyrics, motion.sheet, motion.pane2, motion.asideLayerUp, motion.asideInfoUp)
    private fun whole1() { frame(); root(act.window.decorView)?.measureAndLayoutForTest() }

    /** Made anew, all stands as it did from the first frame on, and goes nowhere after it. */
    private fun anew(what: String) {
        val was = standing().map { it.targetValue }; val ways = motion; val second = motion.second; val info = motion.info; val panel = motion.asideOpen
        again(); var n = 0; while ((ways === motion || root(act.window.decorView) == null) && n++ < 10) whole1(); whole1()
        assertTrue("$what: another one", ways !== motion)
        assertEquals("$what: the first frame", was, standing().map { it.value })
        repeat(30) { whole1(); assertEquals("$what: after ${it + 1}", was, standing().map { a -> a.value }) }; settle(1200)
        assertEquals("$what: at rest", was, standing().map { it.value })
        assertEquals(what, second, motion.second); assertEquals(what, info, motion.info); assertEquals(what, panel, motion.asideOpen)
    }

    @Test fun thePlayerAndItsLyrics() {
        on(369f, 905f, "fold_ultra"); at(0f); anew("the pages")
        motion.run(motion.open, 1f); settle(900); anew("the player")
        motion.toggleLyrics(); settle(900); anew("its lyrics"); motion.toggleLyrics(); settle(900)
        motion.openQueue(); settle(900); anew("the queue"); motion.back(false); settle(900); motion.openInfo(); settle(900); assertTrue(motion.info); anew("the song's info")
        // (and it is closed by Back as it would have been)
        assertTrue(motion.back(false)); settle(900); assertEquals(0f, motion.sheet.value, 0f); assertEquals(1f, motion.open.value, 0f)
        done()
    }

    @Test fun aSplitAndTheWayBackOutOfIt() {
        on(933f, 704f, "wide_fold"); anew("beside the pages")
        motion.run(motion.expand, 1f); settle(900); anew("the whole window"); motion.run(motion.expand, 0f); settle(900)
        // (drawn away by its handle: it stays away)
        motion.run(motion.open, 0f); settle(900); anew("away")
        // (upright with the player over the window, turned, made anew there, and turned back: what was there)
        becomes(704f to 933f); settle(900); motion.run(motion.open, 1f); settle(900); becomes(933f to 704f); settle(900)
        assertEquals(0f, motion.expand.value, 0f); anew("turned"); becomes(704f to 933f); settle(900); assertEquals("as it was upright", 1f, motion.open.value, 0f)
        done()
    }

    @Test fun aTabletsPanelAndTheTwoPanes() {
        tablet(); at(0f); settle(900); motion.openAside(SideTab.LYRICS); settle(1400); motion.showAsideInfo(true); settle(900); anew("the panel, the song's info over it")
        motion.showAsideInfo(false); motion.shutAside(); settle(1400); assertNull(motion.asideOpen); anew("no panel")
        motion.run(motion.open, 1f); settle(1200); motion.toggleLyrics(); settle(900); motion.openQueue(); settle(1200); anew("the player's two panes")
        done()
    }

    @Test fun theSearchFieldsWords() {
        on(704f, 933f, "wide_fold"); at(0f); m.select(Tab.SEARCH); settle(900)
        fun field() = nodes().single { it.config.getOrNull(SemanticsProperties.EditableText) != null }
        tapOn(field()); field().config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("blue")); settle(900)
        anew("the search"); assertEquals(Tab.SEARCH, m.tab); assertEquals("blue", field().config[SemanticsProperties.EditableText].text)
        done()
    }

    /** A keyboard put on or taken off is no reason to make it anew. */
    @Test fun aKeyboardChangesNothing() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val told = app.packageManager.getActivityInfo(android.content.ComponentName(app, MainActivity::class.java), 0).configChanges
        for (c in listOf(ActivityInfo.CONFIG_KEYBOARD, ActivityInfo.CONFIG_KEYBOARD_HIDDEN, ActivityInfo.CONFIG_NAVIGATION, ActivityInfo.CONFIG_ORIENTATION, ActivityInfo.CONFIG_SCREEN_SIZE, ActivityInfo.CONFIG_DENSITY)) assertTrue("$c of $told", told and c != 0)
    }
}
