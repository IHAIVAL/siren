package com.oneuibook.siren.next.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.browse.Grow
import com.oneuibook.siren.next.browse.TAG_BAR_BACK
import com.oneuibook.siren.next.layout.Box as LBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * docs/ALBUM_STUTTER_PLAN.md S5 (the user's recording 12-24: at the end of every closing a strip of the page hung under the
 * tile for 0.15–0.25 s): at the tile's end of the way only the tile's picture is left of the page, and home's own letters
 * show under it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class CiderMotionStripTest : SmallMotionRig() {
    private val wide = 390.8f
    private val window = LBox(0f, 0f, wide, 960f)
    private val m get() = app.browse
    private fun pages(): List<LBox> = nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_BAR_BACK }.map { n -> n.boundsInRoot.let { LBox(it.left / dd, it.top / dd, it.right / dd, it.bottom / dd) } }
    private fun moving(): LBox? = pages().firstOrNull { abs(it.w - wide) > 0.01f || abs(it.l) > 0.01f }
    private fun tile(): LBox = nodes().first { n -> n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { ", " in it } &&
        n.boundsInRoot.let { it.width / dd in 120f..260f && it.left >= 0f && it.right / dd <= wide && it.top / dd > 200f && it.bottom / dd < 780f } }
        .boundsInRoot.let { LBox(it.left / dd, it.top / dd, it.right / dd, it.bottom / dd) }

    @Test fun nothingOfThePageHangsUnderTheTile() {
        start(); settle(1500)
        // (home's slowly breathing glow, the clip, the wave and the clock stand still for the pictures)
        m.prefs.edit().putBoolean(com.oneuibook.siren.next.browse.AlbumWash.PREF, false).commit()
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }; settle(900)
        val before = look(window)
        val from = tile()
        fun q(p: LBox) = (p.r - from.r) / (wide - from.r)
        /** The px of home, outside the tile's picture as it is drawn now and the tile's own place, which is empty meanwhile, that are not as they were. */
        fun left(p: LBox): Int {
            var n = 0
            look(window).each { x, y, c -> if ((x < p.l - 1f || x > p.r + 1f || y < p.t - 1f || y > p.t + p.w + 1f) &&
                (x < from.l - 1f || x > from.r + 1f || y < from.t - 1f || y > from.b + 1f) && SmallMotionRig.apart(c, before.at(x, y)) > 6) n++ }
            return n
        }
        var seen = 0; var n = 0
        press(from.cx to from.cy)
        while (moving() == null) { frame(); assertTrue("it never starts", n++ < 40) }
        while (true) {
            val p = moving() ?: break
            if (q(p) < Grow.PAGE_FROM) { seen++; assertEquals("out, at ${q(p)}: of the page, under its picture", 0, left(p)) }
            frame(); assertTrue(n++ < 160)
        }
        assertTrue("$seen frames out", seen >= 2)
        settle(900)
        act.onBackPressedDispatcher.onBackPressed()
        seen = 0; n = 0
        while (moving() == null) { frame(); assertTrue("it never starts", n++ < 40) }
        while (true) {
            val p = moving() ?: break
            if (q(p) < Grow.PAGE_FROM) { seen++; assertEquals("back, at ${q(p)}: of the page, under its picture", 0, left(p)) }
            frame(); assertTrue(n++ < 160)
        }
        // (a quarter of a second of it, on which the strip hung there)
        assertTrue("$seen frames back", seen >= 20)
        settle(900)
        assertEquals("the window as before", 0f, look(window).off(before), 0.02f)
    }
}
