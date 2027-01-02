package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventType
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.SharePick
import com.oneuibook.siren.next.browse.TAG_TABLE_MORE
import com.oneuibook.siren.next.browse.TAG_TABLE_ROW
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.desktop.design.TAG_CARD
import com.oneuibook.siren.next.desktop.design.TAG_DIALOG
import com.oneuibook.siren.next.desktop.design.TAG_MENU
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.shell.TAG_PAGE
import com.oneuibook.siren.next.desktop.shell.TAG_PANEL
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.ui.MenuHost
import java.awt.EventQueue
import org.jetbrains.skia.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The window under a mouse and a keyboard, and under a finger still (docs/PC_REBUILD_PLAN.md R1). */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class PcDeskTest : PcWindowRig() {
    /** The user's songs in a table over the whole page: the panel is not open. */
    private fun album(): Bitmap {
        songs()
        EventQueue.invokeAndWait { app.browse.select(Tab.SONGS) }
        return shot("desk_songs")
    }

    /** The middle of the [n]-th song's row that is seen, 0 the first. */
    private fun row(n: Int): Float = findAll(TAG_TABLE_ROW).sortedBy { it.top }[n].center.y
    /** The middle of the bar beside the page, over its length. */
    private val barX get() = find(TAG_PAGE).right - 5f

    /** How much of the list's part of the window is the same in both (the ground's own drift, a few steps of 255, aside). */
    private fun alike(a: Bitmap, b: Bitmap, x: IntRange = 300..1240, y: IntRange = 60..620): Double {
        var same = 0; var all = 0
        for (i in x step 4) for (j in y step 4) { all++; if (near(a.getColor(i, j), b.getColor(i, j))) same++ }
        return same.toDouble() / all
    }

    private fun near(a: Int, b: Int) = intArrayOf(0, 8, 16).all { kotlin.math.abs((a shr it and 255) - (b shr it and 255)) <= 4 }

    @Test fun `a finger drags a list, the mouse does not but its wheel moves it`() {
        val at = album()
        val on = row(6)
        draw(700f, on, 200f, finger = false)
        mouse(PointerEventType.Exit, 700f, 200f)
        // (its press picks the row it is on, which is lit)
        val held = shot("desk_mouse_drag")
        assertEquals(on, row(6), 0f)
        for (y in listOf(60..on.toInt() - 24, on.toInt() + 24..620)) assertTrue("the mouse dragged it", alike(at, held, x = 300..1200, y = y) > 0.98)
        mouse(PointerEventType.Move, 700f, 400f)
        repeat(3) { mouse(PointerEventType.Scroll, 700f, 400f, wheel = 1f) }
        mouse(PointerEventType.Exit, 700f, 400f)
        val turned = shot("desk_wheel")
        assertTrue("the wheel did not move it", alike(at, turned) < 0.95)
        draw(700f, 300f, 600f, finger = true)
        assertTrue("the finger did not move it", alike(turned, shot("desk_finger_drag")) < 0.95)
    }

    @Test fun `the bar beside a list is the mouse's, and moves it`() {
        val at = album()
        val x = barX.toInt()
        assertEquals("a finger sees no bar", at.getColor(x, 200), at.getColor(x, 600))
        mouse(PointerEventType.Move, barX, 170f)
        val over = shot("desk_bar", 0.5f)
        assertNotEquals(at.getColor(x, 180), over.getColor(x, 180))
        // (elsewhere than over the page there is none)
        mouse(PointerEventType.Move, 640f, 700f)
        assertTrue(near(at.getColor(x, 180), shot("desk_bar_gone", 0.8f).getColor(x, 180)))
        draw(barX, 180f, 480f, finger = false)
        assertTrue("the bar did not move the list", alike(at, shot("desk_bar_drawn", 0.5f)) < 0.95)
    }

    @Test fun `the mouse takes a rail along, and lets go of it without pressing a card`() {
        signIn()
        shot("desk_rail_home", 3f)
        repeat(6) { mouse(PointerEventType.Scroll, 700f, 300f, wheel = 1f) }
        mouse(PointerEventType.Exit, 700f, 300f)
        fun tops() = findAll(TAG_CARD).map { it.top }.toSortedSet()
        // (a shelf is asked for as it comes near and goes again if there is nothing for it, in the clock's time and not in this scene's: until
        // the cards have stood where they are for a second, on a quick machine too, the page is still being put together)
        var last = tops()
        var same = 0
        val until = System.nanoTime() + 30_000_000_000
        while (same < 10 || last.isEmpty()) {
            check(System.nanoTime() < until) { "home does not come to rest: $last" }
            shot("desk_rail_waits", 0.1f)
            Thread.sleep(80)
            val now = tops()
            if (now == last) same++ else { same = 0; last = now }
        }
        val at = shot("desk_rail", 0.5f)
        val cards = findAll(TAG_CARD).groupBy { it.top }.values.first { it.size > 3 }.sortedBy { it.left }
        val y = cards[0].top + 40f
        val rail = cards[0].top.toInt() + 4..(cards[0].top + 120f).toInt()
        val stood = tops()
        draw(1000f, y, y, finger = false, x1 = 700f)
        mouse(PointerEventType.Exit, 700f, y)
        val drawn = shot("desk_rail_drawn")
        assertTrue("the rail stood", alike(at, drawn, 300..1240, rail) < 0.9)
        // (where the cards stand and not how alike the pictures are: the shelf's ‹ and › change as it goes)
        assertEquals("the page went", stood, tops())
        assertTrue("${app.browse.stack().toList()}", app.browse.stack().isEmpty())
        draw(700f, y, y, finger = false, x1 = 1000f)
        mouse(PointerEventType.Exit, 1000f, y)
        assertTrue("the rail did not come back", alike(at, shot("desk_rail_back"), 300..1240, rail) > 0.95)
        // (a press that stays where it is is the card's)
        cards[1].let { click(it.center.x, y) }
        shot("desk_rail_pressed", 0.6f)
        assertEquals("p2", (app.browse.stack().single() as Route.Detail).item.id)
    }

    @Test fun `the player's buttons are lit, its menu comes out of its button, and its queue has a bar`() {
        album()
        twice(700f, row(1))
        EventQueue.invokeAndWait { app.shell.open(PanelTab.NOW) }
        mouse(PointerEventType.Move, 300f, 700f)
        val at = shot("desk_player", 2f)
        val next = find(words = "다음 곡으로")
        mouse(PointerEventType.Move, next.center.x, next.center.y)
        val lit = shot("desk_player_lit", 0.6f)
        // (above and below its picture, inside its round ground, and not outside at its sides: over it its words come by the real clock, with a shadow)
        val x = next.center.x.toInt()
        for (y in listOf(next.top + 4, next.bottom - 5)) assertFalse("$y", near(at.getColor(x, y.toInt()), lit.getColor(x, y.toInt())))
        val y = next.center.y.toInt()
        for (beside in listOf(next.left - 3, next.right + 2)) assertTrue("$beside", near(at.getColor(beside.toInt(), y), lit.getColor(beside.toInt(), y)))
        val more = find(TAG_PANEL).let { p -> findAll(words = "더 보기").first { p.contains(it.center) } }
        click(more.center.x, more.center.y)
        shot("desk_player_menu", 0.8f)
        val pop = menus.shown as MenuHost.Pop
        assertTrue("${pop.anchor} $more", pop.anchor.overlaps(more))
        key(Key.Escape)
        shot("desk_player_menu_esc", 0.6f)
        assertNull(menus.shown)
        EventQueue.invokeAndWait { app.shell.open(PanelTab.QUEUE) }
        mouse(PointerEventType.Move, 300f, 700f)
        val queue = shot("desk_queue", 2f)
        val panel = find(TAG_PANEL)
        mouse(PointerEventType.Move, panel.center.x, panel.center.y)
        val barred = shot("desk_queue_bar", 0.5f)
        val bar = (panel.right - 5f).toInt()
        assertTrue((panel.top.toInt() + 60 until panel.bottom.toInt() step 4).any { !near(queue.getColor(bar, it), barred.getColor(bar, it)) })
    }

    @Test fun `a row is lit under the mouse and not when it has gone`() {
        val at = album()
        val (one, two) = row(1) to row(2)
        fun Bitmap.at(y: Float) = getColor(640, y.toInt())
        mouse(PointerEventType.Move, 640f, one)
        val lit = shot("desk_lit", 0.5f)
        assertNotEquals(at.at(one), lit.at(one))
        assertEquals(at.at(two), lit.at(two))
        mouse(PointerEventType.Move, 640f, two)
        assertEquals(at.at(one), shot("desk_lit_next", 0.5f).at(one))
        // (a finger lights nothing)
        mouse(PointerEventType.Exit, 640f, two)
        find(words = "오른쪽 패널").center.let { tap(it.x, it.y) }
        shot("desk_finger", 0.5f)
        find(words = "오른쪽 패널").center.let { tap(it.x, it.y) }
        assertEquals(at.at(two), shot("desk_finger_unlit", 0.8f).at(two))
    }

    @Test fun `the right button opens a song's menu beside the mouse`() {
        album()
        val y = row(1)
        click(700f, y, right = true)
        shot("desk_menu")
        val pop = menus.shown as MenuHost.Pop
        assertEquals(700f to y, pop.anchor.left to pop.anchor.top)
        assertTrue("${pop.entries.map { it.title }}", pop.entries.size >= 4)
        assertNull("it played the song", app.store.value.track)
        assertEquals("the phone's sheet is there too", 0, menus.sheets)
        // (the right button beside it closes it, and so does Esc)
        click(330f, 600f, right = true)
        shot("desk_menu_closed", 0.6f)
        assertNull(menus.shown)
        click(700f, y, right = true)
        shot("desk_menu_again", 0.6f)
        key(Key.Escape)
        shot("desk_menu_esc", 0.6f)
        assertNull(menus.shown)
        assertEquals(Tab.SONGS, app.browse.tab)
        // (⋯ and a finger's hold have the same)
        val more = findAll(TAG_TABLE_MORE).minBy { kotlin.math.abs(it.center.y - y) }
        click(more.center.x, y)
        shot("desk_menu_more", 0.6f)
        assertEquals(pop.entries.map { it.title }, (menus.shown as MenuHost.Pop).entries.map { it.title })
        key(Key.Escape)
        shot("desk_menu_more_esc", 0.6f)
        // (opened by the keyboard, it comes out of the button the keyboard is at)
        // (after the page's head, the columns' names and then the songs: the one that has the keyboard has the frame, and the arrows take it along)
        fun framed(b: Bitmap, y: Float) = !near(b.getColor(640, y.toInt() - 19), b.getColor(640, y.toInt() - 13))
        val rows = List(4) { row(it) }
        var tabs = 0
        while (!framed(shot("desk_first_row", 0.1f), rows[0])) { check(tabs++ < 60) { "the songs are not reached by Tab" }; key(Key.Tab) }
        assertFalse(framed(shot("desk_first_row", 0.4f), rows[1]))
        key(Key.DirectionDown); key(Key.DirectionDown)
        shot("desk_third_row", 0.4f).let { assertTrue(framed(it, rows[2])); assertFalse(framed(it, rows[0])) }
        key(Key.Tab)
        while (menus.shown == null) { check(tabs++ < 70) { "no menu by the keyboard" }; key(Key.Tab); if (findAll(TAG_TABLE_MORE).isNotEmpty()) key(Key.Enter); shot("desk_menu_keys", 0.2f) }
        val at = (menus.shown as MenuHost.Pop).anchor
        assertTrue("$at", at.left in more.left - 4f..more.right && at.top == rows[2])
    }

    @Test fun `the smallest window has the same menu, inside it`() {
        songs()
        EventQueue.invokeAndWait { scene.close(); scene = window(720, 480); app.browse.select(Tab.SONGS) }
        shot("desk_narrow")
        click(640f, row(2), right = true)
        shot("desk_narrow_menu")
        assertTrue(menus.shown is MenuHost.Pop)
        assertEquals("the phone's sheet is there too", 0, menus.sheets)
        val card = find(TAG_MENU)
        assertTrue("$card", card.left >= 0f && card.top >= 0f && card.right <= 720f && card.bottom <= 480f)
    }

    @Test fun `a button says what it is once the mouse has rested on it`() {
        album()
        val menu = find(words = "메뉴").center
        val panel = find(words = "오른쪽 패널").center
        mouse(PointerEventType.Move, menu.x, menu.y)
        assertNull(app.desk.tip)
        assertEquals("메뉴", rested("desk_tip"))
        mouse(PointerEventType.Move, panel.x, panel.y)
        assertNull("the last button's words stay", app.desk.tip)
        assertEquals("오른쪽 패널", rested("desk_tip_next"))
        // (pressed, it has been understood)
        mouse(PointerEventType.Press, panel.x, panel.y, left = true)
        assertNull(app.desk.tip)
        assertNull(rested("desk_tip_pressed", 1500))
    }

    /** What a button under the mouse says within [ms]. The mouse rests by the clock on the wall, not the pictures'. */
    private fun rested(name: String, ms: Long = 10_000): String? {
        val until = System.nanoTime() + ms * 1_000_000
        while (app.desk.tip == null && System.nanoTime() < until) shot(name, 0.1f)
        shot(name, 0.3f)
        return app.desk.tip?.text
    }

    @Test fun `Tab goes from button to button, and Enter presses it`() {
        val at = album()
        key(Key.Tab)
        val one = shot("desk_tab", 0.4f)
        assertTrue(alike(at, one, 0..60, 0..44) < 0.99)
        // (on its way through the window it opens nothing)
        repeat(6) { key(Key.Tab) }
        shot("desk_tab7", 0.4f)
        assertEquals(Tab.SONGS, app.browse.tab)
        // (the mouse takes the ring away)
        mouse(PointerEventType.Move, 640f, 90f)
        click(640f, 90f)
        mouse(PointerEventType.Exit, 640f, 90f)
        assertTrue(alike(at, shot("desk_tab_gone", 0.8f), 0..1200, 0..640) > 0.999)
    }

    @Test fun `the keyboard stays in a dialog until it is shut`() {
        album()
        EventQueue.invokeAndWait { app.browse.menu.sharing = SharePick(listOf(app.library.songs.first().let { BrowseItem(LocalLibrary.TYPE_TRACK, "local:${it.id}", "local:${it.id}", it.title) }), "노래", null) }
        val at = shot("desk_dialog", 0.8f)
        val card = find(TAG_DIALOG)
        for (i in 1..6) {
            key(Key.Tab)
            assertEquals("$i: the ring left the dialog", 1.0, alike(at, shot("desk_dialog_tab", 0.2f), 0..card.left.toInt() - 40, 0..719), 0.0)
        }
        // (it is at the row, which it presses)
        assertTrue(findAll(words = "만들기").isEmpty())
        key(Key.Enter)
        shot("desk_dialog_pressed", 0.4f)
        find(words = "만들기")
        key(Key.Escape)
        shot("desk_dialog_shut", 0.6f)
        assertTrue(findAll(TAG_DIALOG).isEmpty())
    }

    @Test fun `the window's keys`() {
        album()
        twice(700f, row(1))
        shot("desk_playing", 2f)
        val song = app.store.value.track
        assertNotNull(song)
        assertTrue(key(Key.DirectionRight, ctrl = true))
        shot("desk_next", 0.5f)
        val next = app.store.value.track
        assertNotEquals(song?.id, next?.id)
        // (the row that was clicked has the keyboard, and would play its song again: Space is the player's all the same.
        // There is no sound here, which the player says each time it is to play)
        app.loud.own = 0.5f
        key(Key.DirectionUp, ctrl = true)
        shot("desk_louder", 0.2f)
        assertEquals("음량 55%", app.said)
        assertTrue(key(Key.Spacebar))
        shot("desk_space", 0.5f)
        assertEquals(next?.id, app.store.value.track?.id)
        assertNotEquals("음량 55%", app.said)

        app.loud.own = 0.5f
        key(Key.DirectionUp, ctrl = true)
        assertEquals(0.55f, app.loud.own, 0.001f)
        // (held down it goes on)
        repeat(3) { key(Key.DirectionDown, ctrl = true, up = false) }
        assertEquals(0.40f, app.loud.own, 0.001f)
        assertEquals(0.40f, app.prefs.getFloat("pc_volume", 1f), 0.001f)
        key(Key.DirectionDown, ctrl = true)

        key(Key.L, ctrl = true)
        assertEquals(PanelTab.LYRICS, app.shell.panel)
        shot("desk_lyrics", 1f)
        key(Key.L, ctrl = true)
        assertEquals(PanelTab.NOW, app.shell.panel)

        key(Key.Comma, ctrl = true)
        key(Key.Comma, ctrl = true)
        assertEquals(listOf(Route.Settings("main")), app.browse.stack().toList())
        shot("desk_settings", 0.5f)
        key(Key.Escape)
        assertTrue(app.browse.stack().isEmpty())
        shot("desk_settings_left", 0.5f)
        key(Key.DirectionRight, alt = true)
        assertEquals(listOf(Route.Settings("main")), app.browse.stack().toList())
        shot("desk_settings_forward", 0.5f)
        key(Key.DirectionLeft, alt = true)
        assertTrue(app.browse.stack().isEmpty())
        shot("desk_settings_back", 0.5f)

        // (while a text is written, its keys are its own)
        key(Key.K, ctrl = true)
        shot("desk_search", 1f)
        assertEquals(Tab.SEARCH, app.browse.tab)
        assertTrue(app.desk.typing)
        val now = app.store.value.playback.playing to app.store.value.track?.id
        key(Key.Spacebar); key(Key.DirectionRight, ctrl = true); key(Key.DirectionUp, ctrl = true)
        shot("desk_search_space", 0.3f)
        assertEquals(now, app.store.value.playback.playing to app.store.value.track?.id)
        assertEquals(0.35f, app.loud.own, 0.001f)
        key(Key.Escape)
        shot("desk_search_left", 0.5f)
        assertNotEquals(Tab.SEARCH, app.browse.tab)
        assertFalse(app.desk.typing)
    }

    @Test fun `F11 fills the screen, and Esc leaves it once nothing else is open`() {
        album()
        var full = false
        app.shortcuts.full = { full }
        app.shortcuts.fill = { full = !full }
        key(Key.F11)
        assertTrue(full)
        click(700f, row(1), right = true)
        shot("desk_full_menu", 0.6f)
        key(Key.Escape)
        shot("desk_full", 0.6f)
        assertNull(menus.shown)
        assertTrue(full)
        key(Key.Escape)
        assertFalse(full)
        assertEquals(Tab.SONGS, app.browse.tab)
        key(Key.F11); key(Key.F11)
        assertFalse(full)
    }

    @Test fun `the title bar has the pages' ground in either theme`() {
        EventQueue.invokeAndWait { app.browse.app.setTheme("light") }
        shot("desk_light", 0.3f)
        assertEquals(false, app.painted?.dark)
        EventQueue.invokeAndWait { app.browse.app.setTheme("dark") }
        shot("desk_dark", 0.6f)
        assertEquals(true, app.painted?.dark)
        assertEquals(0xFF010102.toInt(), app.painted?.bg?.toArgb())
    }
}
