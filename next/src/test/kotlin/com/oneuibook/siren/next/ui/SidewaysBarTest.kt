package com.oneuibook.siren.next.ui

import android.view.WindowInsets
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.TAG_AVATAR
import com.oneuibook.siren.next.browse.TAG_BAR_BACK
import com.oneuibook.siren.next.browse.TAG_FOOT_BACK
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.layout.Box as LBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The whole app on a phone on its side (user card 12-24 23:45 KST "가로 ①+②"): the bar stands at the right (12-25 17:27 KST, was the left), its tabs are
 * tapped, its cover opens the player and is pulled up, ⏯ plays and pauses; the search field has a pill of its own over
 * the keyboard; bar and pages keep clear of the camera's hole; and the bar leaves and comes back without a jump.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w960dp-h960dp-night-xhdpi")
class SidewaysBarTest : SmallMotionRig() {
    private val m get() = app.browse
    private fun geo() = bar(w)
    private fun tabs() = m.nav.places.value.size + 1
    private fun tag(t: String): LBox? = placeOf(t)

    @Test fun theStandingBar() {
        start(); resize(891f, 411f)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }; settle(900)
        theTabs(); theSong(); aSongComesAndGoes(); theSearchField(); theCamerasHole(); theWayOfThePlayer(); turned()
    }

    private fun theTabs() {
        val g = geo()
        assertNotNull("it stands", g.stand)
        look(LBox(0f, 0f, w, h)); assertEquals("drawn there", g.pill, Dock.drawn!!.pill)
        assertEquals("a tab is the picture's", 60f, g.stand!!.cell, 0.01f)
        val second = NavTabs.tabOf(m.nav.places.value[1])
        press(g.pill.cx to g.cellY(1f)); settle(700)
        assertEquals(second, m.tab)
        look(LBox(0f, 0f, w, h)); assertEquals("the capsule is on it", g.cellY(1f), Dock.drawnLens, 0.6f)
        // the capsule goes down and up along the bar, over several frames
        press(g.pill.cx to g.cellY(0f))
        var between = 0; var last = Dock.drawnLens
        repeat(60) { frame(); look(LBox(0f, 0f, w, h)); val y = Dock.drawnLens; if (y < g.cellY(1f) - 2f && y > g.cellY(0f) + 2f) between++; assertTrue("no jump: $y after $last", kotlin.math.abs(y - last) < 30f); last = y }
        assertTrue("seen on its way: $between", between >= 4)
        settle(600); assertEquals(Tab.HOME, m.tab)
        // the pages: their backs under the bar, what is on them beside it
        val back = tag(TAG_BAR_BACK)!!
        assertEquals("the page's back goes on under the bar", 0f, back.l, 0.01f); assertEquals(w, back.r, 0.01f)
        // (the shut player waits under the window)
        val texts = nodes().filter { n -> n.config.getOrNull(SemanticsProperties.Text) != null && n.boundsInRoot.width > 0f && n.boundsInRoot.top < h * dd }.map { it.boundsInRoot }
        assertTrue("nothing of the page under the bar", texts.none { it.right / dd > w - Dock.STAND_ROOM + 0.6f && it.center.x / dd < g.pill.l })
        val picture = tag(TAG_AVATAR)!!
        assertTrue("the account's picture $picture is beside the bar", picture.r <= g.pill.l)
        // what the picture opens is under it, and not under the bar
        press(picture.cx to picture.cy); settle(700)
        assertTrue(m.accountOpen)
        val said = textAt(str(com.oneuibook.siren.next.R.string.tab_settings))!!
        assertTrue("the account's panel $said is beside the bar", said.first < g.pill.l - 40f)
        m.accountOpen = false; settle(400)
        // no strip clears the pages' foot: there is no bar there
        assertNull(tag(TAG_FOOT_BACK))
        // a page scrolled: the bar stays as it is
        down(500f to 300f); move(0f, -150f, 10); up(); settle(600)
        look(LBox(0f, 0f, w, h)); assertEquals(g.pill, Dock.drawn!!.pill)
        down(500f to 150f); move(0f, 200f, 10); up(); settle(600)
    }

    private fun theSong() {
        val g = geo(); val art = Dock.standArt(g.mini!!)
        // ⏯ plays, and opens nothing
        f.sent.clear()
        press(g.pill.cx to Dock.standGlyphY(g.mini!!)); settle(500)
        assertTrue("⏯: ${f.sent}", f.sent.any { "/me/player/p" in it })
        assertEquals(0f, motion.open.value, 0f)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }; settle(300)
        // the cover opens the player
        press(art.cx to art.cy); settle(900)
        assertEquals("a tap on the cover", 1f, motion.open.value, 0.001f)
        at(0f)
        // pulled up it goes with the finger, let go it opens
        down(art.cx to art.cy)
        var last = 0f
        move(0f, -160f, 16) { assertTrue("with the finger", motion.open.value >= last - 1e-3f); last = motion.open.value }
        assertTrue("part of the way: $last", last in 0.1f..0.95f)
        up(); settle(900)
        assertEquals("pulled up", 1f, motion.open.value, 0.001f)
        at(0f)
        // along the bar's cover sideways: nothing (that edge is the system's Back swipe)
        f.sent.clear()
        down(art.cx to art.cy); move(-180f, 0f, 12); up(); settle(700)
        assertEquals(0f, motion.open.value, 0f); assertTrue("${f.sent}", f.sent.none { "/me/player/" in it })
    }

    private fun aSongComesAndGoes() {
        val t = app.store.value.track
        val g = geo()
        app.store.update { it.copy(track = null) }; settle(900)
        look(LBox(0f, 0f, w, h))
        assertEquals("as tall without a song", g.pill, Dock.drawn!!.pill); assertEquals(g.stand, Dock.drawn!!.stand)
        press(g.pill.cx to Dock.standArt(g.mini!!).cy); settle(500)
        assertEquals("nothing to open there", 0f, motion.open.value, 0f)
        app.store.update { it.copy(track = t) }; settle(900)
    }

    private fun theSearchField() {
        val g = geo(); val at = g.stand!!.field
        press(g.pill.cx to g.cellY(tabs() - 1f)); settle(900)
        assertEquals(Tab.SEARCH, m.tab)
        fun field() = tag(Dock.TAG_SEARCH_FIELD)
        val f0 = field()!!
        assertTrue("the field $f0 in its pill $at", f0.l > at.l && f0.r < at.r && f0.t >= at.t && f0.b <= at.b)
        look(LBox(0f, 0f, w, h)); assertEquals("the tabs stay", g.pill, Dock.drawn!!.pill)
        val node = nodes().last { it.config.getOrNull(SemanticsProperties.TestTag) == Dock.TAG_SEARCH_FIELD }
        assertEquals("ready to type in", true, node.config.getOrNull(SemanticsProperties.Focused))
        node.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.SetText)!!.action!!.invoke(androidx.compose.ui.text.AnnotatedString("blue"))
        settle(400); assertEquals("blue", m.search.text)
        // over the keyboard with the page's foot, the bar staying where it is
        assertEquals("the page's foot is cleared at the field", h - at.t, h - tag(TAG_FOOT_BACK)!!.t + com.oneuibook.siren.next.browse.PageFoot.CLEAR_IN, 1.5f)
        insets(ime = 200f); settle(500)
        val up = field()!!
        assertTrue("over the keyboard: $up", up.b <= h - 200f && up.t > 0f)
        look(LBox(0f, 0f, w, h)); assertEquals("the bar stays", g.pill, Dock.drawn!!.pill)
        insets(); settle(500)
        assertEquals("down again", f0.t, field()!!.t, 0.6f)
        // × empties it, × again leaves
        press(at.r - 20f to at.cy); settle(500); assertEquals("", m.search.text); assertEquals(Tab.SEARCH, m.tab)
        press(at.r - 20f to at.cy); settle(900); assertEquals(Tab.HOME, m.tab); assertNull(field())
    }

    private fun theCamerasHole() {
        val before = tag(TAG_AVATAR)!!
        // (the page's own: a tab of the bar says the same word to a screen reader since 27.0102.1)
        fun title() = textIn(str(com.oneuibook.siren.next.R.string.tab_home), LBox(0f, 0f, w / 2f, h))
        val title = title()
        val bar = Dock.drawn!!.pill
        // the top of the phone at the left: the bar has its place, the page starts beside the hole
        insets(hole = 34f); settle(600)
        look(LBox(0f, 0f, w, h))
        assertEquals("the bar as it was", bar, Dock.drawn!!.pill)
        assertEquals("the pages' right edge as it was", before.r, tag(TAG_AVATAR)!!.r, 0.6f)
        assertEquals("the page starts beside the hole", title!!.first + 34f, title()!!.first, 0.6f)
        assertEquals("the page's back under all of it", 0f, tag(TAG_BAR_BACK)!!.l, 0.01f); assertEquals(w, tag(TAG_BAR_BACK)!!.r, 0.01f)
        // the other way round: the bar beside the hole, the page beside the bar
        insets(holeR = 34f); settle(600)
        look(LBox(0f, 0f, w, h))
        assertEquals("the bar beside the hole", w - 42f, Dock.drawn!!.pill.r, 0.6f)
        assertEquals("the pages end with it", before.r - 34f, tag(TAG_AVATAR)!!.r, 0.6f)
        assertEquals("the pages' left edge as it was", title, title())
        val y = Dock.drawn!!.cellY(1f)
        press(w - 74f to y); settle(600); assertEquals("its tabs with it", NavTabs.tabOf(m.nav.places.value[1]), m.tab)
        press(w - 74f to Dock.drawn!!.cellY(0f)); settle(600)
        insets(); settle(600)
        assertEquals(title, title())
    }

    // the player opens over it and closes again: the bar out to the right and back, frame by frame
    private fun theWayOfThePlayer() {
        settle(900)
        val g = geo()
        val strip = LBox(w - 80f, 0f, w, h)
        val whole = LBox(0f, 0f, w, h)
        val rest = look(strip)
        motion.run(motion.open, 1f)
        var last = look(whole); var n = 0; var worst = 0f
        while (motion.open.value < 1f && n < 200) { frame(); val l = look(whole); worst = maxOf(worst, l.off(last)); last = l; n++ }
        assertTrue("opened in $n frames", n in 10..199)
        assertTrue("no frame far from the one before: $worst", worst < 40f)
        settle(900)
        motion.run(motion.open, 0f)
        n = 0; worst = 0f; last = look(whole)
        while (motion.open.value > 0f && n < 200) { frame(); val l = look(whole); worst = maxOf(worst, l.off(last)); last = l; n++ }
        assertTrue("closed in $n frames, worst $worst", n in 10..199 && worst < 40f)
        settle(900)
        assertEquals("the bar as it was", 0f, look(strip).off(rest), 0.5f)
        assertEquals(g.pill, Dock.drawn!!.pill)
    }

    // the device turned upright and back
    private fun turned() {
        resize(411f, 891f)
        look(LBox(0f, 0f, w, h)); assertNull("upright: at the foot", Dock.drawn!!.stand)
        assertTrue(Dock.drawn!!.pill.t > 700f)
        resize(891f, 411f)
        look(LBox(0f, 0f, w, h)); assertNotNull(Dock.drawn!!.stand)
    }

    /** The system's insets: a camera's [hole] at the left or [holeR] at the right, a keyboard [ime] tall (dp). */
    private fun insets(hole: Float = 0f, holeR: Float = 0f, ime: Float = 0f) {
        val v = act.window.decorView
        val b = v.rootWindowInsets?.let { WindowInsets.Builder(it) } ?: WindowInsets.Builder()
        fun px(x: Float) = Math.round(x * dd)
        b.setInsets(WindowInsets.Type.displayCutout(), android.graphics.Insets.of(px(hole), 0, px(holeR), 0))
        b.setInsets(WindowInsets.Type.ime(), android.graphics.Insets.of(0, 0, 0, px(ime))).setVisible(WindowInsets.Type.ime(), ime > 0f)
        v.dispatchApplyWindowInsets(b.build())
        frame(2)
    }
}
