package com.oneuibook.siren.next.desktop

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventType
import com.oneuibook.siren.next.desktop.design.Motion
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.Times
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.shell.TAG_BAR
import com.oneuibook.siren.next.desktop.shell.TAG_PAGE
import com.oneuibook.siren.next.desktop.shell.TAG_SEARCH
import com.oneuibook.siren.next.desktop.shell.TAG_SIDE
import com.oneuibook.siren.next.desktop.shell.TAG_WHOLE
import com.oneuibook.siren.next.desktop.shell.rowKeys
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import java.awt.EventQueue
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What else moves in the window's frame beside its right panel ([PcMotionTest]): the left menu, the queue's rows, the player over all of it. */
class PcFrameMotionTest : PcWindowRig() {
    private fun ui(run: () -> Unit) = EventQueue.invokeAndWait(run)
    private fun page() = find(TAG_PAGE)

    @After fun moves() { Motion.on = true }

    private fun <T> film(ms: Int, look: () -> T): List<T> = List(ms / FRAME) { frame(FRAME); look() }
    private fun List<Float>.falls() = zipWithNext().all { (a, b) -> b <= a }
    private fun List<Float>.rises() = zipWithNext().all { (a, b) -> b >= a }

    @Test fun `the left menu folds and opens in one go, and the page stands where it will all the way`() {
        ui { app.shell.open(null) }; pass(0.5f)
        val open = page()
        assertEquals(Sizes.SIDE.toFloat(), open.left)
        for (fold in listOf(true, false)) {
            ui { app.shell.fold(fold) }
            frame(FRAME)
            assertNotNull(app.shell.pageStep.old); assertNotNull(app.shell.menuStep.old)
            // (what the sheet's left end does not show yet is cut there)
            fun inside() = parts(TAG_PAGE).associate { (says, at) -> says to (at.right to at.top) }
            val inside = inside()
            val field = find(TAG_SEARCH).left
            val way = film(Times.MENU + 4 * FRAME) { inside().let { now -> inside.forEach { (says, at) -> assertEquals(says, at, now[says]) } }; page() to find(TAG_SEARCH).left }
            val lefts = way.map { it.first.left }
            assertTrue("$lefts", if (fold) lefts.falls() else lefts.rises())
            assertTrue("in one go: $lefts", lefts.distinct().size > 6)
            assertTrue("$field, ${way.map { it.second }}", way.map { it.second }.let { if (fold) it.falls() else it.rises() })
            assertEquals(setOf(open.right), way.map { it.first.right }.toSet())
            assertEquals(if (fold) Sizes.SIDE_FOLDED.toFloat() else open.left, lefts.last())
            assertNull(app.shell.pageStep.old); assertNull(app.shell.menuStep.old)
        }
        assertEquals(open, page())
    }

    @Test fun `folded while the panel comes, nothing of the frame is apart`() {
        ui { app.shell.open(null) }; pass(0.5f)
        ui { app.shell.open(PanelTab.NOW) }; film(4 * FRAME) {}
        ui { app.shell.fold(true) }
        film(Times.MENU + 6 * FRAME) { page() }.let { way -> assertTrue("$way", way.map { it.left }.falls() && way.map { it.right }.falls()) }
        assertEquals(Rect(Sizes.SIDE_FOLDED.toFloat(), page().top, 1280f - 2 * Sizes.GAP - app.shell.panelW, page().bottom), page())
    }

    @Test fun `over a narrow window's page the menu slides in from beyond the edge`() {
        ui { scene.close(); scene = window(860, 640) }
        pass(0.5f)
        val whole = page()
        ui { app.shell.drawer = true }
        fun menu() = findAll(TAG_SIDE).map { it.right }.maxOrNull() ?: 0f
        val way = film(Times.PANEL_IN + 4 * FRAME) { assertEquals(whole, page()); menu() }
        // (the icons beside the page are there all the while)
        val comes = way.filter { it > Sizes.SIDE_FOLDED }
        assertTrue("$way", comes.rises() && comes.distinct().size > 4)
        ui { app.shell.drawer = false }
        film(Times.PANEL_OUT + 4 * FRAME) { menu() }.let { back -> assertTrue("$back", back.falls() && back.last() <= Sizes.SIDE_FOLDED) }
    }

    @Test fun `the queue makes room for a song that is carried, and closes up where one is taken out`() {
        songs()
        val l = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }
        ui { app.play.playLocal(l, 0, l[0].albumKey, "Harbour"); app.shell.open(PanelTab.QUEUE) }
        pass(0.5f)
        // (as a list of songs of any source: the app's own queue, which the user may put in another order)
        ui { app.play.mixed.play(app.queueEntries(), PlayContext(ContextKind.PLAYLIST, "Harbour"), 0, false) }
        pass(0.5f)
        assertTrue("${app.queueLeft()}", app.queueLeft() >= 4)
        val rows = List(4) { find("queue_$it").top }
        val t = app.store.value.upNext[1]
        ui { app.queueRemove(1, t) }
        val way = film(Times.TAB + 6 * FRAME) { find("queue_1").top }
        assertTrue("$way", way.falls() && way.distinct().size > 4)
        assertEquals(rows[1], way.last())
        assertEquals(rows[0], find("queue_0").top)
        // (carried from its head to a place further down: the others go up one after another, and the list stays where it is)
        val from = find("queue_0")
        val songs = app.store.value.upNext.map { it.id }
        val down = 2 * Sizes.ROW + 6f
        mouse(PointerEventType.Press, from.center.x, from.center.y, left = true); frame(FRAME)
        var n = 0
        val room = film(12 * FRAME + Times.TAB + 12 * FRAME) { mouse(PointerEventType.Move, from.center.x, from.center.y + down * minOf(++n, 12) / 12, left = true); find("queue_1").top }
        assertTrue("$room", room.falls() && room.distinct().size > 4)
        assertEquals("as it will be, before it is put down", listOf(rows[2], rows[0], rows[1]), List(3) { find("queue_$it").top })
        assertEquals(songs, app.store.value.upNext.map { it.id })
        mouse(PointerEventType.Release, from.center.x, from.center.y + down)
        film(Times.TAB + 6 * FRAME) { List(3) { find("queue_$it").top }.sorted() }.let { put -> assertEquals("put down it moves no more", setOf(rows.take(3)), put.toSet()) }
        assertEquals(songs.drop(1) + songs[0], app.store.value.upNext.map { it.id })
        assertEquals(rows.take(3), List(3) { find("queue_$it").top })
        Motion.on = false
        ui { app.queueRemove(0, app.store.value.upNext[0]) }
        frame(FRAME); frame(FRAME)
        assertEquals(rows[0], find("queue_0").top)
    }

    @Test fun `a row of the queue keeps its name as others go`() {
        fun t(id: String) = Track(TrackId.of(Source.LOCAL, id), id, "", "", 1000)
        val rows = listOf(t("a"), t("b"), t("a"), t("c"))
        val keys = rowKeys(rows)
        assertEquals(4, keys.toSet().size)
        assertEquals(keys.drop(1), rowKeys(rows.drop(1)))
    }

    @Test fun `the player over the whole window comes out of the play bar's cover and goes back into it`() {
        ui { app.shell.open(null); app.store.update { it.copy(track = Track(TrackId.of(Source.LOCAL, "one"), "첫 노래", "가수", "앨범", 200_000)) } }
        pass(1f)
        val bar = find(TAG_BAR)
        val cover = Rect(bar.left + 12f, bar.center.y - 40f, bar.left + 92f, bar.center.y + 40f)
        assertEquals(cover, app.shell.barCover)
        ui { app.shell.whole(true) }
        val way = film(Times.PANEL_IN + 4 * FRAME) { find(TAG_WHOLE) }
        assertTrue("$way", way.all { it.contains(cover.center) } && way.first().width < 400f)
        assertTrue("$way", way.map { it.width }.rises() && way.map { it.width }.distinct().size > 6)
        assertEquals(Rect(0f, 0f, 1280f, 800f).width, way.last().width)
        assertTrue("under it nothing is drawn any more", findAll(TAG_PAGE).isEmpty())
        ui { app.shell.whole(false) }
        val back = film(6 * FRAME) { find(TAG_WHOLE).width }
        assertTrue("$back", back.falls())
        // (asked back in the middle it grows from where it is)
        ui { app.shell.whole(true) }
        val again = film(4 * FRAME) { find(TAG_WHOLE).width }
        assertTrue("${back.last()}, $again", again.rises() && again.first() < back.last() + 200f)
        ui { app.shell.whole(false) }
        film(Times.PANEL_OUT + 4 * FRAME) {}
        assertTrue(findAll(TAG_WHOLE).isEmpty())
        Motion.on = false
        ui { app.shell.whole(true) }; frame(FRAME)
        assertEquals(1280f, find(TAG_WHOLE).width)
        ui { app.shell.whole(false) }; frame(FRAME)
        assertTrue(findAll(TAG_WHOLE).isEmpty())
    }

    @Test fun `with Windows' animations off the menu is folded in the next picture`() {
        ui { app.shell.open(null) }; pass(0.5f)
        Motion.on = false
        frame(FRAME)
        ui { app.shell.fold(true) }; frame(FRAME)
        assertEquals(Sizes.SIDE_FOLDED.toFloat(), page().left)
        assertNull(app.shell.pageStep.old); assertNull(app.shell.menuStep.old)
    }

    private companion object { const val FRAME = 16 }
}
