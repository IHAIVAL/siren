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
 * the handle now: with it still nothing moves, with it moving nothing moves further than it does. 12-27 (card "1:1 자리 추가"):
 * the player alone goes between 1/3 and 1/2, with the lyrics or the queue between 1/3 and 2/3; a tap at 1/2 widens it too.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h876dp-night-320dpi")
class CiderMotionSplitTest : SmallMotionRig() {
    private class Seen(val what: String, val boxes: Map<String, LBox>, val picture: Look?, /** The strip's strength, and the pane's edge in that same layout. */ val strip: Float, val edge: Float) { val pane get() = boxes.getValue("pane") }
    private val seen = ArrayList<Seen>()

    /** On the lyrics page the small cover is drawn by one copy at rest and another on the way: there the pictures are compared. */
    private var pictures = false

    private fun look(what: String) {
        val text = SelfTest.playerNow!!.invoke()
        val now = lay()
        seen += Seen(what, Regex("(?m)^(pane|cover|plateau|strip): (-?[\\d.]+),(-?[\\d.]+),(-?[\\d.]+),(-?[\\d.]+)").findAll(text)
            .associate { m -> m.groupValues[1] to m.groupValues.drop(2).map { it.toFloat() }.let { (l, t, r, b) -> LBox(l, t, r, b) } }, if (pictures && what == "after") look(LBox(w / 3f, 0f, w, h)) else null, now.stripAlpha, now.pane.l)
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
    private fun lines() = SplitShare.lines(kind(), w)
    private val span get() = w - SplitShare.BAND

    /** The handle taken where it rests and drawn to line [to], held, let go; every frame of it looked at. [flick]: let go on the way, moving. */
    private fun across(to: Int, flick: Boolean = false) {
        seen.clear()
        look("rest")
        val go = -(lines()[to] - share()) * span
        down(lay().band!!.cx to h / 2f)
        watch("grabbed", 10)
        if (flick) move(go * 0.45f, 0f, 12) { look("dragged") }
        else { move(go, 0f, 60) { look("dragged") }; watch("held", 12) }
        up(); look("let go")
        watch("after", 60)
        assertEquals("on its line: ${share()}", lines()[to], share(), 1e-3f)
    }

    private fun follows(what: String) {
        // (each part's whole way sideways or up and down, and the pane's own: a part may have a little further to go. On either
        // side of 1/2 by itself: with a panel open the player goes over to its other form between there and 1/3 alone, 12-27)
        val parts = seen.last().boxes.keys
        val half = w - span * lines()[1]
        val sides = seen.groupBy { it.pane.l > half }
        for (part in parts) {
            val far = sides.mapValues { (_, on) ->
                val from = on.first()
                on.maxOf { s -> s.boxes[part]?.let { apart(it, from.boxes[part] ?: it) } ?: 0f } / on.maxOf { abs(it.pane.l - from.pane.l) }.coerceAtLeast(1f)
            }
            for ((a, b) in seen.zipWithNext()) {
                if (pictures && part == "cover") continue
                val x = a.boxes[part]; val y = b.boxes[part]
                // (12-27, "가사 화면에서만 빼라는거야": the one-column lyrics page has no strip; it comes and goes with the
                // handle, faintly at first, never at once)
                if (part == "strip") {
                    assertTrue("$what, ${b.what}: the strip's strength ${a.strip} to ${b.strip}, the handle ${abs(a.edge - b.edge)}",
                        abs(a.strip - b.strip) <= abs(a.edge - b.edge) / 150f + 0.01f)
                    if (pictures && (x == null || y == null)) continue
                }
                assertTrue("$what: $part is there in every frame (${b.what})", x != null && y != null)
                val handle = abs(a.pane.l - b.pane.l)
                val pace = maxOf(1f, far.getValue(a.pane.l > half), far.getValue(b.pane.l > half))
                val most = if (handle < 0.15f) 1f else handle * pace + 2f
                assertTrue("$what, ${b.what}: $part goes ${apart(x!!, y!!)}dp in a frame, the handle $handle (its pace $pace): $x to $y", apart(x, y) <= most)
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
        aPlayerAloneLeavesTwoThirds()
        aPanelOpenedWidensItWithNoJump()
    }

    private fun theCoverPageGoesWithTheHandle() {
        across(1); follows("to a half")
        assertEquals(Classic.Form.V4, lay().form.kind)
        assertEquals("the cover centred", lay().pane.cx, lay().cover.cx, 0.5f)
        across(0); follows("back to a third")
        across(1, flick = true); follows("flicked to a half")
        across(0, flick = true); follows("flicked back")
    }

    private fun theLyricsPageGoesWithTheHandle() {
        across(1)
        at(1f, lyrics = 1f); settle(1500)
        assertEquals("with the lyrics there: two thirds", lines()[2], share(), 1e-3f)
        pictures = true
        across(0); follows("the lyrics, to a third"); rests("the lyrics, to a third")
        across(2); follows("the lyrics, to two thirds"); rests("the lyrics, to two thirds")
        pictures = false
        assertTrue("cover | lyrics", lay().cover.r <= lay().pane.cx + 0.5f && lay().lyrics.l >= lay().pane.cx - 0.5f)
    }

    private fun theQueueGoesWithTheHandle() {
        at(1f, sheet = 1f); settle(1500)
        across(0); follows("the queue, to a third")
        across(2); follows("the queue, to two thirds")
    }

    /** The queue closed where a finger had put the player at 2/3 (12-27): alone it goes to 1/2, gliding, and is remembered there. */
    private fun aPlayerAloneLeavesTwoThirds() {
        seen.clear(); look("rest")
        act.onBackPressedDispatcher.onBackPressed(); watch("closing", 110)
        assertEquals(0f, motion.sheet.value, 0f)
        assertEquals("a half", lines()[1], share(), 1e-3f)
        small("the queue closing at two thirds")
    }

    /**
     * The lyrics or the queue opened widen the player to 2/3, by a tap at 1/3 (b68 item 27: the form went over in the first frame
     * of it) and at 1/2 (12-27), and closed again it goes back to where it was.
     */
    private fun aPanelOpenedWidensItWithNoJump() {
        for ((line, name) in listOf(1 to "a half", 0 to "a third")) {
            if (share() != lines()[line]) across(line)
            for (what in listOf("lyrics", "queue")) {
                // (at a third the queue comes up over the player and stays there: a tap on the lyrics alone widens it)
                if (what == "queue" && line == 0) continue
                seen.clear(); look("rest")
                val pv = lay().preview
                if (what == "lyrics") press(pv.cx to pv.cy) else motion.toggleSheet()
                look("tapped"); watch("opening", 110)
                assertEquals("$name: two thirds with the $what", lines()[2], share(), 1e-3f)
                assertEquals(1f, if (what == "lyrics") motion.lyrics.value else motion.sheet.value, 0f)
                small("$name: the $what opening")
                seen.clear(); look("rest")
                act.onBackPressedDispatcher.onBackPressed(); watch("closing", 110)
                assertEquals("$name again", lines()[line], share(), 1e-3f)
                assertEquals(0f, motion.lyrics.value + motion.sheet.value, 0f)
                small("$name: the $what closing")
            }
        }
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
