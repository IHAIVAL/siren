package com.oneuibook.siren.next.desktop

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventType
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.desktop.design.Motion
import com.oneuibook.siren.next.desktop.design.TAG_OVER_PLAY
import com.oneuibook.siren.next.desktop.design.Times
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.shell.TAG_TOP
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import java.awt.EventQueue
import kotlin.math.abs
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Color
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** What a button does under the mouse, at a press and as it is switched (docs/DESIGN.md 14), from picture to picture. */
class PcButtonsTest : PcWindowRig() {
    private fun ui(run: () -> Unit) = EventQueue.invokeAndWait(run)
    private val song = Track(TrackId.of(Source.LOCAL, "one"), "첫 노래", "가수", "앨범", 200_000)

    @Before fun plays() {
        ui { app.store.update { it.copy(track = song, playback = it.playback.copy(playing = false)) } }
        pass(1f)
    }

    @After fun moves() { Motion.on = true }

    /** The pictures of the next [ms], each as what [look] sees in it. */
    private fun <T> film(ms: Int, look: (Bitmap) -> T): List<T> = List(ms / FRAME) { picture(FRAME).let { p -> look(p).also { p.close() } } }

    private fun Bitmap.part(r: Rect): List<Int> = (r.top.toInt() until r.bottom.toInt()).flatMap { y -> (r.left.toInt() until r.right.toInt()).map { x -> getColor(x, y) } }
    private fun far(a: Int, b: Int) = maxOf(abs(Color.getR(a) - Color.getR(b)), abs(Color.getG(a) - Color.getG(b)), abs(Color.getB(a) - Color.getB(b)))
    private fun far(a: List<Int>, b: List<Int>) = a.zip(b).maxOf { (x, y) -> far(x, y) }
    private fun settled(r: Rect) = film(400) { it.part(r) }.last()
    /** How far each of [l] is from the first look of a thing, [from]: 0 it is that. */
    private fun List<List<Int>>.ways(from: List<Int>) = map { p -> p.zip(from).sumOf { (x, y) -> far(x, y) } }
    /** (but for a shade here and there that is rounded the other way) */
    private fun List<Int>.rises() = max().let { most -> zipWithNext().all { (a, b) -> b >= a - most / 200 - 1 } }
    private fun List<Int>.falls() = asReversed().rises()

    @Test fun `a button held down is lit stronger and drawn smaller, and is as it was when it is let go`() {
        val at = find("pc_play")
        val rest = settled(at)
        mouse(PointerEventType.Move, at.center.x, at.center.y)
        val under = settled(at)
        assertTrue(far(rest, under) > 5)
        // (the light under the mouse is as wide as it: drawn at 96 %, its edge comes in by less than a pixel at each side; the glyph is as dark as what is around it)
        val w = at.width.toInt()
        fun ends(p: List<Int>) = p.drop(w / 2 * w).take(w).let { row -> (row.take(4) + row.takeLast(4)).sumOf { 1.0 - minOf(1.0, far(it, row[6]) / far(p[0], row[6]).toDouble()) } }
        mouse(PointerEventType.Press, at.center.x, at.center.y, left = true)
        val down = film(Times.PRESS_IN + 3 * FRAME) { it.part(at) }
        assertTrue("${down.ways(under)}", down.ways(under).rises() && down.ways(under).distinct().size >= 3)
        val held = settled(at)
        assertEquals(held, down.last())
        assertEquals(w * 0.04, ends(under) - ends(held), 0.3)
        assertEquals("laid out anew", at, find("pc_play"))
        // (drawn away from it no click comes of it, and it says so at once)
        mouse(PointerEventType.Move, at.center.x, at.top - 60f, left = true)
        val back = film(Times.PRESS_OUT + 4 * FRAME) { it.part(at) }
        assertTrue("${back.ways(rest)}", back.ways(rest).falls() && back.ways(rest).distinct().size >= 5)
        assertEquals(rest, back.last())
        mouse(PointerEventType.Release, at.center.x, at.top - 60f, left = true)
        assertEquals(rest, settled(at))
    }

    @Test fun `a press as short as a click's is seen`() {
        val at = findAll(words = "대기열").first { find(TAG_TOP).contains(it.center) }
        mouse(PointerEventType.Move, at.center.x, at.center.y)
        settled(at)
        mouse(PointerEventType.Press, at.center.x, at.center.y, left = true)
        mouse(PointerEventType.Release, at.center.x, at.center.y, left = true)
        // (its corner: what it opens changes its glyph's colour)
        val corner = Rect(at.left + 4f, at.center.y - 2f, at.left + 6f, at.center.y + 2f)
        val from = picture(1).let { p -> p.part(corner).also { p.close() } }
        val way = film(Times.PRESS_IN + Times.PRESS_OUT + 5 * FRAME) { it.part(corner) }.ways(from)
        assertTrue("$way", way.max() > 0 && way.last() == 0)
    }

    @Test fun `a row's play button comes softly, and pressing it does not press the row`() {
        songs()
        val l = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }
        ui { app.play.playLocal(l, 0, l[0].albumKey, "Harbour"); app.shell.open(PanelTab.QUEUE) }
        pass(1f)
        val row = find("queue_2")
        // (a place of its cover's that the glyph does not reach, and one of the row with nothing on it)
        val cover = Rect(row.left + 8f, row.center.y - 13f, row.left + 11f, row.center.y - 10f)
        val empty = Rect(row.right - 90f, row.top + 3f, row.right - 84f, row.top + 6f)
        val rest = settled(cover)
        mouse(PointerEventType.Move, row.center.x, row.center.y)
        val comes = film(Times.HOVER + 5 * FRAME) { it.part(cover) }.ways(rest)
        assertTrue("$comes", comes.rises() && comes.distinct().size >= 4)
        val play = find(TAG_OVER_PLAY)
        assertTrue(row.contains(play.center))
        mouse(PointerEventType.Move, play.center.x, play.center.y)
        val lit = settled(empty)
        mouse(PointerEventType.Press, play.center.x, play.center.y, left = true)
        assertEquals(lit, settled(empty))
        mouse(PointerEventType.Move, row.center.x, row.bottom + 200f, left = true)
        mouse(PointerEventType.Release, row.center.x, row.bottom + 200f, left = true)
        settled(empty)
        assertTrue(findAll(TAG_OVER_PLAY).none { row.contains(it.center) })
        // the row itself, pressed beside it
        mouse(PointerEventType.Move, row.center.x, row.center.y); settled(empty)
        mouse(PointerEventType.Press, row.center.x, row.center.y, left = true)
        assertTrue(far(lit, settled(empty)) > 3)
        assertEquals("a row keeps its size", row, find("queue_2"))
        mouse(PointerEventType.Release, row.center.x, row.center.y, left = true)
        assertEquals(lit, settled(empty))
    }

    @Test fun `play turns into pause as one shape and back`() {
        val at = find("pc_play").deflate(8f)
        val play = settled(at)
        fun set(on: Boolean) = ui { app.store.update { it.copy(playback = it.playback.copy(playing = on)) } }
        set(true)
        val way = film(260) { it.part(at) }.ways(play)
        assertTrue("$way", way.distinct().size >= 6)
        val pause = settled(at)
        set(false); frame(FRAME); frame(FRAME)
        val back = film(260) { it.part(at) }
        assertFalse(back.first() == play || back.first() == pause)
        assertEquals(play, settled(at))
    }

    @Test fun `the heart fills as its song is liked, and another song's is there at once`() {
        val name = app.getString(R.string.pc_like)
        val at = findAll(words = name).first { it.top > 600f }
        val empty = settled(at)
        fun like(t: Track) = ui { app.store.update { it.copy(track = t) } }
        like(song.copy(liked = true))
        val way = film(Times.LIKE + 5 * FRAME) { it.part(at) }.ways(empty)
        assertTrue("$way", way.distinct().size >= 5)
        val full = settled(at)
        assertTrue(far(empty, full) > 40)
        like(song.copy(id = TrackId.of(Source.LOCAL, "two")))
        frame(FRAME)
        assertEquals(setOf(empty), film(6 * FRAME) { it.part(at) }.toSet())
    }

    @Test fun `with Windows' animations off a button is there in the next picture`() {
        val at = find("pc_play")
        Motion.on = false
        pass(0.2f)
        val rest = settled(at)
        fun once(what: String, act: () -> Unit): List<Int> {
            act()
            frame(FRAME); frame(FRAME)
            return film(8 * FRAME) { it.part(at) }.toSet().also { assertEquals(what, 1, it.size) }.first()
        }
        val under = once("over") { mouse(PointerEventType.Move, at.center.x, at.center.y) }
        val held = once("held") { mouse(PointerEventType.Press, at.center.x, at.center.y, left = true) }
        assertTrue(far(rest, under) > 5 && far(under, held) > 5)
        assertEquals(rest, once("left") { mouse(PointerEventType.Move, at.center.x, at.top - 60f, left = true) })
        mouse(PointerEventType.Release, at.center.x, at.top - 60f, left = true)
        once("plays") { ui { app.store.update { it.copy(playback = it.playback.copy(playing = true)) } } }
    }

    @Test fun `the keyboard's ring comes and goes softly, and a press of the mouse takes it away`() {
        val at = find("pc_play").inflate(1f)
        val rest = settled(at)
        fun there() = far(rest, settled(at)) > 40
        var tabs = 0
        while (!there()) { check(tabs++ < 60) { "not reached by Tab" }; key(Key.Tab) }
        val ringed = settled(at)
        key(Key.Tab)
        val goes = film(Times.HOVER + 5 * FRAME) { it.part(at) }.ways(rest)
        assertTrue("$goes", goes.falls() && goes.distinct().size >= 4)
        key(Key.Tab, shift = true)
        assertEquals(ringed, settled(at))
        mouse(PointerEventType.Move, 640f, 300f)
        mouse(PointerEventType.Press, 640f, 300f, left = true); mouse(PointerEventType.Release, 640f, 300f, left = true)
        assertEquals(rest, settled(at))
    }

    private companion object { const val FRAME = 16 }
}
