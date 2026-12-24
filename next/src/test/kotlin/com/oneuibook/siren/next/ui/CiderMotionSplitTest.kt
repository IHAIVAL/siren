package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.Classic
import com.oneuibook.siren.next.layout.SplitShare
import com.oneuibook.siren.next.selftest.SelfTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration
import kotlin.math.abs

/**
 * The tablet's handle between the pages and the player, by a finger, looked at frame by frame (user 12-25, a recording of the
 * Tab S10+ on its side: "태블릿 전환이 이상하넹"; the card's "B 폴드 울트라 세로 모양"). The player's form was held while the
 * finger went and flipped in one frame when it let go (282 to 301dp), the strip went in one on the way. The player goes with
 * the handle now: with it still nothing moves, with it moving nothing moves further than it does.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h876dp-night-320dpi")
class CiderMotionSplitTest : SmallMotionRig() {
    private class Seen(val what: String, val boxes: Map<String, LBox>, val picture: Look?) { val pane get() = boxes.getValue("pane") }
    private val seen = ArrayList<Seen>()

    /** On the lyrics page the small cover is drawn by one copy at rest and another on the way: there the pictures are compared. */
    private var pictures = false

    private fun look(what: String) {
        val text = SelfTest.playerNow!!.invoke()
        seen += Seen(what, Regex("(?m)^(pane|cover|plateau|strip): (-?[\\d.]+),(-?[\\d.]+),(-?[\\d.]+),(-?[\\d.]+)").findAll(text)
            .associate { m -> m.groupValues[1] to m.groupValues.drop(2).map { it.toFloat() }.let { (l, t, r, b) -> LBox(l, t, r, b) } }, if (pictures && what == "after") look(LBox(w / 3f, 0f, w, h)) else null)
    }
    private fun watch(what: String, frames: Int) = repeat(frames) { frame(); look(what) }
    private fun apart(a: LBox, b: LBox) = maxOf(abs(a.l - b.l), abs(a.t - b.t), abs(a.r - b.r), abs(a.b - b.b))

    private fun tablet() {
        boot(1400f, 876f)
        device("tablet", 1400f, 876f)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(FRAME_MS))
        com.oneuibook.siren.next.settings.Looks.setStrip(app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE), com.oneuibook.siren.next.layout.StripShow.AUTO)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }
        at(1f); settle(1500)
        assertEquals("a third at first", lines()[0], share(), 1e-3f)
    }
    private fun lines() = SplitShare.snaps(kind(), w)
    private val span get() = w - SplitShare.BAND

    /** The handle taken and drawn to line [to], held, let go; every frame of it looked at. [flick]: let go on the way, moving. */
    private fun across(to: Int, flick: Boolean = false) {
        seen.clear()
        look("rest")
        val go = -(lines()[to] - lines()[1 - to]) * span
        down(lay().band!!.cx to h / 2f)
        watch("grabbed", 10)
        if (flick) move(go * 0.45f, 0f, 12) { look("dragged") }
        else { move(go, 0f, 60) { look("dragged") }; watch("held", 12) }
        up(); look("let go")
        watch("after", 60)
        assertEquals("on its line: ${share()}", lines()[to], share(), 1e-3f)
    }

    private fun follows(what: String) {
        // (each part's whole way sideways or up and down, and the pane's own: a part may have a little further to go)
        val parts = seen.last().boxes.keys
        val paneWay = seen.maxOf { abs(it.pane.l - seen.first().pane.l) }
        for (part in parts) {
            val way = seen.maxOf { s -> s.boxes[part]?.let { apart(it, seen.first().boxes[part] ?: it) } ?: 0f }
            for ((a, b) in seen.zipWithNext()) {
                if (pictures && part == "cover") continue
                val x = a.boxes[part]; val y = b.boxes[part]
                assertTrue("$what: $part is there in every frame (${b.what})", x != null && y != null)
                val handle = abs(a.pane.l - b.pane.l)
                val most = if (handle < 0.15f) 1f else handle * maxOf(1f, way / paneWay) + 2f
                assertTrue("$what, ${b.what}: $part goes ${apart(x!!, y!!)}dp in a frame, the handle $handle (all of its way $way): $x to $y", apart(x, y) <= most)
            }
        }
    }

    // (one test: a UI test after another in one JVM gets no more frames of its own, next/build.gradle.kts)
    /** The most any square of [CELL] pixels differs between two pictures, 0..255 of its mean: a part a pixel further on is little, one come or gone is much. */
    private fun step(a: Look, b: Look): Float {
        val across = a.b.width / CELL
        val sums = Array(2) { FloatArray(across * (a.b.height / CELL) * 3) }
        val row = IntArray(a.b.width)
        for ((k, p) in listOf(a, b).withIndex()) for (y in 0 until a.b.height / CELL * CELL) {
            p.b.getPixels(row, 0, row.size, 0, y, row.size, 1)
            for (x in 0 until across * CELL) { val c = (y / CELL * across + x / CELL) * 3; for (j in 0..2) sums[k][c + j] += (row[x] shr 8 * j and 255).toFloat() }
        }
        return sums[0].indices.maxOf { abs(sums[0][it] - sums[1][it]) } / (CELL * CELL)
    }
    /** Where the handle has stopped, one frame looks as the one before it: no copy of a part comes or goes with a step. */
    private fun rests(what: String) {
        val off = seen.zipWithNext().mapNotNull { (a, b) -> if (a.picture == null || b.picture == null || abs(a.pane.l - b.pane.l) >= 0.15f) null else step(a.picture, b.picture) }
        assertTrue("$what: looked at ${off.size}", off.size >= 10)
        assertTrue("$what: a step in the picture $off", off.all { it < 25f })
        println("$what: ${off.max()}")
    }

    // (one test: a UI test after another in one JVM gets no more frames of its own, next/build.gradle.kts)
    @Test fun thePlayerGoesWithTheHandle() {
        tablet()
        theCoverPageGoesWithTheHandle()
        theLyricsPageGoesWithTheHandle()
        theQueueGoesWithTheHandle()
        theLyricsTappedAtAThirdWidenItWithNoJump()
    }

    private fun theCoverPageGoesWithTheHandle() {
        across(1); follows("to two thirds")
        assertEquals(Classic.Form.V4, lay().form.kind)
        assertEquals("the cover centred", lay().pane.cx, lay().cover.cx, 0.5f)
        across(0); follows("back to a third")
        across(1, flick = true); follows("flicked to two thirds")
        across(0, flick = true); follows("flicked back")
    }

    private fun theLyricsPageGoesWithTheHandle() {
        across(1)
        at(1f, lyrics = 1f); settle(1500)
        pictures = true
        across(0); follows("the lyrics, to a third"); rests("the lyrics, to a third")
        across(1); follows("the lyrics, to two thirds"); rests("the lyrics, to two thirds")
        pictures = false
        assertTrue("cover | lyrics", lay().cover.r <= lay().pane.cx + 0.5f && lay().lyrics.l >= lay().pane.cx - 0.5f)
    }

    private fun theQueueGoesWithTheHandle() {
        at(1f, sheet = 1f); settle(1500)
        across(0); follows("the queue, to a third")
        across(1); follows("the queue, to two thirds")
        at(1f); settle(1500)
        across(0)
    }

    /** The lyrics opened by a tap at 1/3 widen the player to 2/3 (b68 item 27): the form went over in the first frame of it. */
    private fun theLyricsTappedAtAThirdWidenItWithNoJump() {
        seen.clear(); look("rest")
        val pv = lay().preview
        press(pv.cx to pv.cy); look("tapped"); watch("opening", 110)
        assertEquals("two thirds with the lyrics", lines()[1], share(), 1e-3f)
        assertEquals(1f, motion.lyrics.value, 0f)
        small("the lyrics opening")
        seen.clear(); look("rest")
        act.onBackPressedDispatcher.onBackPressed(); watch("closing", 110)
        assertEquals("a third again", lines()[0], share(), 1e-3f)
        assertEquals(0f, motion.lyrics.value, 0f)
        small("the lyrics closing")
    }
    /** No part goes more than an eighth of its whole way in a frame of 8 ms. */
    private fun small(what: String) {
        for (part in seen.last().boxes.keys) {
            val way = seen.maxOf { s -> s.boxes[part]?.let { apart(it, seen.first().boxes[part] ?: it) } ?: 0f }
            for ((a, b) in seen.zipWithNext()) {
                val x = a.boxes[part] ?: continue; val y = b.boxes[part] ?: continue
                assertTrue("$what, ${b.what}: $part goes ${apart(x, y)}dp of $way in a frame: $x to $y", apart(x, y) <= way / 8f + 1f)
            }
        }
    }

    private companion object { const val CELL = 32 }
}
