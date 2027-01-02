package com.oneuibook.siren.next.desktop

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventType
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Keeps
import com.oneuibook.siren.next.browse.KeptItem
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.listed
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.screens.library.route
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.shell.ShellState
import com.oneuibook.siren.next.desktop.shell.TAG_MENU_EDGE
import com.oneuibook.siren.next.desktop.shell.TAG_PAGE
import com.oneuibook.siren.next.desktop.shell.TAG_PANEL
import com.oneuibook.siren.next.desktop.shell.TAG_PLAYS
import com.oneuibook.siren.next.desktop.shell.TAG_SIDE
import com.oneuibook.siren.next.desktop.shell.TAG_SIDE_FIND
import com.oneuibook.siren.next.desktop.shell.TAG_SIDE_LIKED
import com.oneuibook.siren.next.desktop.shell.TAG_SIDE_LIST
import java.awt.EventQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** W2 (docs/PROGRESS.md): the user's library as a column in the left menu. */
class PcColumnTest : PcWindowRig() {
    private fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)
    private fun rows() = findAll(TAG_SIDE_LIST)
    /** What a row says, its name first. */
    private fun says(i: Int) = rows()[i].let { r -> parts(TAG_SIDE).filter { r.contains(it.second.center) && it.first.isNotEmpty() }.sortedBy { it.second.top }.map { it.first }.distinct() }
    private fun harbour() = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }
    private fun inSide(words: String) = find(TAG_SIDE).let { s -> findAll(words = words).first { s.contains(it.center) } }.center.let { click(it.x, it.y); pass(0.4f) }

    @Test fun `each kind of the user's lists stands in the column with a cover and two lines`() {
        songs()
        ui { app.browse.pickMode(com.oneuibook.siren.next.browse.BrowseMode.LOCAL) }
        pass(0.5f)
        inSide("앨범")
        shotUntil("column_albums") { rows().isNotEmpty() }
        assertEquals(Sizes.KEEP.toFloat(), rows()[0].height, 0.5f)
        val harbour = rows().indices.first { says(it).first() == "Harbour" }
        assertEquals("앨범 · " + harbour()[0].artist, says(harbour)[1])
        assertEquals("the liked songs are the playlists' first", 0, findAll(TAG_SIDE_LIKED).size)
        // (what plays, and the page that is open)
        ui { app.play.playLocal(harbour(), 0, harbour()[0].albumKey, "Harbour") }
        shot("column_plays", 0.8f)
        assertTrue(rows()[harbour].contains(findAll(TAG_PLAYS).single().center))
        rows()[harbour].center.let { click(it.x, it.y) }
        shot("column_open", 0.8f)
        assertEquals("Harbour", (app.browse.stack().last() as Route.Detail).item.title)
        inSide("아티스트")
        shotUntil("column_artists") { rows().isNotEmpty() && says(0).getOrNull(1) == "아티스트" }
        // (the one that was picked is there at the next start)
        assertEquals(Keeps.ARTISTS, ShellState(app.prefs).keeps)
        // (the head leads to the whole page of it)
        inSide("보관함")
        assertEquals(Keeps.route(app, Keeps.ARTISTS).kind, (app.browse.stack().single() as Route.Listing).kind)
    }

    @Test fun `Spotify's playlists say whose they are, with the liked songs first`() {
        signIn()
        shotUntil("column_lists") { rows().size > 3 }
        val liked = find(TAG_SIDE_LIKED)
        assertEquals(rows()[0].top, liked.bottom, 1f)
        assertTrue("${says(0)}", says(0)[1].startsWith("플레이리스트"))
        liked.center.let { click(it.x, it.y) }
        pass(0.5f)
        assertEquals(Keeps.route(app, Keeps.LIKED).kind, (app.browse.stack().single() as Route.Listing).kind)
    }

    @Test fun `one is found by its name among those that are read, and nothing more is asked for`() {
        signIn()
        shotUntil("find_lists") { rows().size > 3 }
        val all = rows().size
        val before = asked.count { "/me/playlists" in it }
        press(words = "보관함에서 찾기")
        pass(0.3f)
        assertTrue(app.desk.typing)
        write("work")
        shot("find_some", 0.6f)
        assertEquals(1, rows().size)
        assertTrue(says(0)[0].contains("work", true))
        assertEquals(before, asked.count { "/me/playlists" in it })
        write("zzz")
        pass(0.3f)
        assertEquals(0, rows().size)
        key(Key.Escape)
        pass(0.3f)
        assertEquals(all, rows().size)
        assertEquals(0, findAll(TAG_SIDE_FIND).size)
        assertTrue(app.browse.stack().isEmpty())
    }

    @Test fun `the lists stand by name and in one line when the user wants them to`() {
        fun k(t: String) = KeptItem(BrowseItem("playlist", t, "x:$t", t))
        val l = listOf(k("나무"), k("Beta"), k("alpha"), k("가을"))
        assertEquals(listOf("나무", "Beta", "alpha", "가을"), listed(l, "", false).map { it.item.title })
        assertEquals(listOf("alpha", "Beta"), listed(l, "", true).map { it.item.title }.filter { it[0] < 'z' })
        assertEquals(listOf("가을", "나무"), listed(l, "", true).map { it.item.title }.filter { it[0] > 'z' })
        assertEquals(listOf("Beta", "alpha"), listed(l, " A", false).map { it.item.title })
        signIn()
        shotUntil("line_lists") { rows().size > 3 }
        press(words = "정렬과 보기")
        shot("line_menu", 0.5f)
        press(words = "한 줄")
        shot("line_one", 0.6f)
        assertEquals(Sizes.ITEM.toFloat(), rows()[0].height, 0.5f)
        press(words = "정렬과 보기"); pass(0.4f)
        press(words = "이름순"); pass(0.5f)
        // (the last one is half under the edge)
        val names = rows().indices.mapNotNull { says(it).firstOrNull() }
        assertTrue("$names", names.size > 3)
        val col = java.text.Collator.getInstance()
        assertEquals(names.sortedWith(col), names)
        assertTrue(ShellState(app.prefs).run { byName && oneLine })
    }

    private fun drawEdge(to: Float) {
        val e = find(TAG_MENU_EDGE).center
        draw(e.x, 300f, 300f, finger = false, x1 = to)
        pass(0.3f)
    }

    @Test fun `the column is drawn wider and narrower, folded and open again, and leaves the page its room`() {
        shot("width", 0.4f)
        assertEquals(Sizes.SIDE, app.shell.side(1280f))
        fun left() = find(TAG_PAGE).left
        assertEquals(Sizes.SIDE.toFloat(), left(), 1f)
        drawEdge(330f)
        assertEquals(330f, left(), 8f)
        drawEdge(700f)
        assertEquals(Sizes.SIDE_MAX.toFloat(), left(), 1f)
        assertEquals(Sizes.SIDE_MAX.toFloat(), ShellState(app.prefs).menuW, 0f)
        // (too narrow for names: icons, and out of them again)
        drawEdge(120f)
        assertTrue(app.shell.folded)
        assertEquals(Sizes.SIDE_FOLDED.toFloat(), left(), 1f)
        drawEdge(300f)
        assertFalse(app.shell.folded)
        assertEquals(300f, left(), 8f)
        find(TAG_MENU_EDGE).center.let { twice(it.x, it.y) }
        pass(0.3f)
        assertEquals(Sizes.SIDE.toFloat(), left(), 1f)
        // (as wide as it goes with the panel as wide as it goes: the panel gives way first, then the menu)
        ui { app.shell.drawMenu(360f, true); app.shell.widen(640f, true); app.shell.open(PanelTab.QUEUE) }
        for (w in listOf(1280, 1186, 1100)) {
            ui { scene.close(); scene = window(w, 700) }
            pass(0.6f)
            assertTrue("$w ${find(TAG_PAGE)}", find(TAG_PAGE).width >= Sizes.PAGE_MIN)
            assertTrue("$w ${find(TAG_PANEL)}", find(TAG_PANEL).let { it.width >= Sizes.PANEL_MIN && it.left >= find(TAG_PAGE).right })
        }
        assertEquals(360f, app.shell.menuW, 0f)
        ui { app.shell.open(null) }
        pass(0.4f)
        assertEquals(360f, left(), 1f)
    }

    @Test fun `in a narrow window the same column comes over the page`() {
        songs()
        ui { scene.close(); scene = window(960, 700) }
        pass(0.5f)
        press(words = "메뉴")
        shot("column_drawer", 0.6f)
        assertEquals(Sizes.KEEP.toFloat(), find(TAG_SIDE_LIKED).height, 0.5f)
        mouse(PointerEventType.Move, 800f, 300f)
        press(words = "보관함에서 찾기"); pass(0.3f)
        // (Esc ends the finding first, then the menu)
        key(Key.Escape); pass(0.3f)
        assertTrue(app.shell.drawer)
        key(Key.Escape); pass(0.3f)
        assertFalse(app.shell.drawer)
    }
}
