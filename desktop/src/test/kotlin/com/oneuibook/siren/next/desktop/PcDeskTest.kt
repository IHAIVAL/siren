package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventType
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.ui.MenuHost
import org.jetbrains.skia.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.EventQueue

/** The window under a mouse and a keyboard, and under a finger still (docs/PC_REBUILD_PLAN.md R1). */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class PcDeskTest : PcWindowRig() {
    /** The songs of an album, with the player not yet there: the pages are the whole window beside the library. */
    private fun album(): Bitmap {
        songs()
        EventQueue.invokeAndWait { app.layout.choose(2); app.browse.select(Tab.SONGS) }
        return shot("desk_songs")
    }

    /** How much of the list's part of the window is the same in both (the ground's own drift, a few steps of 255, aside). */
    private fun alike(a: Bitmap, b: Bitmap, x: IntRange = 320..1240, y: IntRange = 100..700): Double {
        var same = 0; var all = 0
        for (i in x step 4) for (j in y step 4) { all++; if (near(a.getColor(i, j), b.getColor(i, j))) same++ }
        return same.toDouble() / all
    }

    private fun near(a: Int, b: Int) = intArrayOf(0, 8, 16).all { kotlin.math.abs((a shr it and 255) - (b shr it and 255)) <= 4 }

    @Test fun `a finger drags a list, the mouse does not but its wheel moves it`() {
        val at = album()
        draw(700f, 606f, 300f, finger = false)
        mouse(PointerEventType.Exit, 700f, 300f)
        // (its press picks the row it is on, which is lit from 583 to 629)
        val held = shot("desk_mouse_drag")
        for (y in listOf(100..580, 632..700)) assertTrue("the mouse dragged it", alike(at, held, x = 320..1200, y = y) > 0.98)
        mouse(PointerEventType.Move, 700f, 400f)
        repeat(3) { mouse(PointerEventType.Scroll, 700f, 400f, wheel = 1f) }
        mouse(PointerEventType.Exit, 700f, 400f)
        val turned = shot("desk_wheel")
        assertTrue("the wheel did not move it", alike(at, turned) < 0.95)
        draw(700f, 300f, 640f, finger = true)
        assertTrue("the finger did not move it", alike(turned, shot("desk_finger_drag")) < 0.95)
    }

    @Test fun `the bar beside a list is the mouse's, and moves it`() {
        val at = album()
        assertEquals("a finger sees no bar", at.getColor(1275, 200), at.getColor(1275, 690))
        mouse(PointerEventType.Move, 1270f, 170f)
        val near = shot("desk_bar", 0.5f)
        assertNotEquals(at.getColor(BAR_X, 180), near.getColor(BAR_X, 180))
        draw(BAR_X.toFloat(), 180f, 480f, finger = false)
        assertTrue("the bar did not move the list", alike(at, shot("desk_bar_drawn", 0.5f)) < 0.95)
    }

    @Test fun `the mouse takes a rail along, and lets go of it without pressing a card`() {
        signIn()
        EventQueue.invokeAndWait { app.layout.choose(2) }
        val at = shot("desk_rail", 3f)
        draw(1000f, 705f, 705f, finger = false, x1 = 700f)
        mouse(PointerEventType.Exit, 700f, 705f)
        val drawn = shot("desk_rail_drawn")
        assertTrue("the rail stood", alike(at, drawn, 300..1270, 684..718) < 0.9)
        assertTrue("the page went", alike(at, drawn, 300..1270, 100..660) > 0.98)
        assertTrue("${app.browse.stack().toList()}", app.browse.stack().isEmpty())
        draw(700f, 705f, 705f, finger = false, x1 = 1000f)
        mouse(PointerEventType.Exit, 1000f, 705f)
        assertTrue("the rail did not come back", alike(at, shot("desk_rail_back"), 300..1270, 684..718) > 0.95)
        // (a press that stays where it is is the card's: a song of Spotify's, asked of Spotify)
        assertFalse("$asked", "PUT /me/player/play" in asked)
        click(700f, 705f)
        shot("desk_rail_pressed", 0.6f)
        assertTrue("$asked", "PUT /me/player/play" in asked)
    }

    @Test fun `the player's buttons are lit, its menu comes out of its button, and its queue has a bar`() {
        album()
        twice(700f, ROW)
        mouse(PointerEventType.Move, 700f, 700f)
        val at = shot("desk_player", 2f)
        mouse(PointerEventType.Move, 1170f, 670f)
        val lit = shot("desk_player_lit", 0.6f)
        // (as far below the button as above it: the plateau ends not far under it)
        for (y in listOf(650, 690)) assertFalse("$y", near(at.getColor(1170, y), lit.getColor(1170, y)))
        for (y in listOf(440, 704)) assertTrue("$y", near(at.getColor(1170, y), lit.getColor(1170, y)))
        click(1243f, 32f)
        shot("desk_player_menu", 0.8f)
        val pop = menus.shown as MenuHost.Pop
        assertTrue("${pop.anchor}", pop.anchor.left in 1210f..1270f && pop.anchor.top < 60f)
        key(Key.Escape)
        shot("desk_player_menu_esc", 0.6f)
        assertNull(menus.shown)
        EventQueue.invokeAndWait { motion.openQueue() }
        mouse(PointerEventType.Move, 1000f, 500f)
        shot("desk_queue", 2f)
        mouse(PointerEventType.Move, BAR_X.toFloat(), 500f)
        shot("desk_queue_bar", 0.5f)
    }

    @Test fun `a row is lit under the mouse and not when it has gone`() {
        val at = album()
        mouse(PointerEventType.Move, 700f, ROW)
        val lit = shot("desk_lit", 0.5f)
        assertNotEquals(at.getColor(700, ROW.toInt()), lit.getColor(700, ROW.toInt()))
        assertEquals(at.getColor(700, ROW.toInt() + 46), lit.getColor(700, ROW.toInt() + 46))
        mouse(PointerEventType.Move, 700f, ROW + 46)
        assertEquals(at.getColor(700, ROW.toInt()), shot("desk_lit_next", 0.5f).getColor(700, ROW.toInt()))
        // (a finger lights nothing)
        mouse(PointerEventType.Exit, 700f, ROW + 46)
        tap(1250f, 38f)
        assertEquals(at.getColor(700, ROW.toInt() + 46), shot("desk_finger_unlit", 0.5f).getColor(700, ROW.toInt() + 46))
    }

    @Test fun `the right button opens a song's menu beside the mouse`() {
        album()
        click(700f, ROW, right = true)
        shot("desk_menu")
        val pop = menus.shown as MenuHost.Pop
        assertEquals(700f to ROW, pop.anchor.left to pop.anchor.top)
        assertTrue("${pop.entries.map { it.title }}", pop.entries.size >= 4)
        assertNull("it played the song", app.store.value.track)
        assertEquals("the phone's sheet is there too", 0, menus.sheets)
        // (the right button beside it closes it, and so does Esc)
        click(330f, 700f, right = true)
        shot("desk_menu_closed", 0.6f)
        assertNull(menus.shown)
        click(700f, ROW, right = true)
        shot("desk_menu_again", 0.6f)
        key(Key.Escape)
        shot("desk_menu_esc", 0.6f)
        assertNull(menus.shown)
        assertEquals(Tab.SONGS, app.browse.tab)
        // (⋯ and a finger's hold have the same)
        click(1225f, ROW)
        shot("desk_menu_more", 0.6f)
        assertEquals(pop.entries.map { it.title }, (menus.shown as MenuHost.Pop).entries.map { it.title })
        key(Key.Escape)
        shot("desk_menu_more_esc", 0.6f)
        // (opened by the keyboard, it comes out of the button the keyboard is at)
        // (▶, shuffle, the find field, the four names, and the first song: it has the frame, and the arrows take it along)
        fun framed(b: Bitmap, y: Float) = !near(b.getColor(700, y.toInt() - 22), b.getColor(700, y.toInt() - 16))
        repeat(8) { key(Key.Tab) }
        shot("desk_first_row", 0.4f).let { assertTrue(framed(it, ROW - 46)); assertFalse(framed(it, ROW)) }
        key(Key.DirectionDown); key(Key.DirectionDown)
        shot("desk_third_row", 0.4f).let { assertTrue(framed(it, ROW + 46)); assertFalse(framed(it, ROW - 46)) }
        key(Key.Tab)
        key(Key.Enter)
        shot("desk_menu_keys", 0.6f)
        val at = (menus.shown as MenuHost.Pop).anchor
        assertTrue("$at", at.left in 1210f..1240f && at.top == ROW + 46)
    }

    @Test fun `a narrow window has the phone's sheet`() {
        songs()
        EventQueue.invokeAndWait { scene.close(); scene = window(600, 720); app.browse.select(Tab.SONGS) }
        shot("desk_narrow")
        click(300f, 500f, right = true)
        shot("desk_narrow_menu")
        assertNotNull(app.browse.menu.item)
        assertNull(menus.shown)
    }

    @Test fun `a button says what it is once the mouse has rested on it`() {
        album()
        mouse(PointerEventType.Move, 206f, 38f)
        assertNull(app.desk.tip)
        assertEquals("폴더 추가", rested("desk_tip"))
        mouse(PointerEventType.Move, 249f, 38f)
        assertNull("the last button's words stay", app.desk.tip)
        assertEquals("커버만 보기", rested("desk_tip_next"))
        // (pressed, it has been understood)
        mouse(PointerEventType.Press, 249f, 38f, left = true)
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
        assertTrue(alike(at, one, 0..1270, 0..710) < 1.0)
        repeat(6) { key(Key.Tab) }
        shot("desk_tab7", 0.4f)
        // (the mouse takes the ring away)
        mouse(PointerEventType.Move, 700f, 700f)
        click(700f, 105f)
        assertTrue(alike(at, shot("desk_tab_gone", 0.6f), 0..1200, 0..600) > 0.999)
    }

    @Test fun `the window's keys`() {
        album()
        twice(700f, ROW)
        shot("desk_playing", 2f)
        val song = app.store.value.track
        assertNotNull(song)
        assertTrue(key(Key.DirectionRight, ctrl = true))
        shot("desk_next", 0.5f)
        val next = app.store.value.track
        assertNotEquals(song?.id, next?.id)
        // (the row that was clicked has the keyboard, and would play its song again: Space is the player's all the same.
        // There is no sound here, which the player says each time it is to play)
        app.volume = 0.5f
        key(Key.DirectionUp, ctrl = true)
        shot("desk_louder", 0.2f)
        assertEquals("음량 55%", app.said)
        assertTrue(key(Key.Spacebar))
        shot("desk_space", 0.5f)
        assertEquals(next?.id, app.store.value.track?.id)
        assertNotEquals("음량 55%", app.said)

        app.volume = 0.5f
        key(Key.DirectionUp, ctrl = true)
        assertEquals(0.55f, app.volume, 0.001f)
        // (held down it goes on)
        repeat(3) { key(Key.DirectionDown, ctrl = true, up = false) }
        assertEquals(0.40f, app.volume, 0.001f)
        assertEquals(0.40f, app.prefs.getFloat("pc_volume", 1f), 0.001f)
        key(Key.DirectionDown, ctrl = true)

        key(Key.L, ctrl = true)
        assertEquals(1f, motion.lyrics.targetValue)
        shot("desk_lyrics", 1f)
        key(Key.L, ctrl = true)
        assertEquals(0f, motion.lyrics.targetValue)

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
        assertEquals(0.35f, app.volume, 0.001f)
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
        click(700f, ROW, right = true)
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

    private companion object {
        /** The middle of the second song's row, and of the scroll bar. */
        const val ROW = 330f
        const val BAR_X = 1275
    }
}
