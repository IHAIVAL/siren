package com.oneuibook.siren.next.desktop

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventType
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.TAG_TABLE_ROW
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.TAG_MENU
import com.oneuibook.siren.next.desktop.screens.settings.KEYS
import com.oneuibook.siren.next.desktop.screens.settings.TAG_KEY_ROW
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.shell.ShellState
import com.oneuibook.siren.next.desktop.shell.TAG_ACCOUNT
import com.oneuibook.siren.next.desktop.shell.TAG_BAR
import com.oneuibook.siren.next.desktop.shell.TAG_EDGE
import com.oneuibook.siren.next.desktop.shell.TAG_PAGE
import com.oneuibook.siren.next.desktop.shell.TAG_PANEL
import com.oneuibook.siren.next.desktop.shell.TAG_PLAYS
import com.oneuibook.siren.next.desktop.shell.TAG_SEARCH
import com.oneuibook.siren.next.desktop.shell.TAG_SIDE_LIST
import com.oneuibook.siren.next.desktop.shell.TAG_WHOLE
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import java.awt.EventQueue
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** W1 (docs/PROGRESS.md): what the mouse and the keyboard do in the window. */
@OptIn(InternalComposeUiApi::class)
class PcMouseKeysTest : PcWindowRig() {
    private fun harbour() = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }
    private fun play(at: Int = 0) { val l = harbour(); EventQueue.invokeAndWait { app.play.playLocal(l, at, l[0].albumKey, "Harbour") }; pass(0.5f) }
    private fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)
    private fun tip(): String? = findTip().firstOrNull()?.first
    private fun findTip() = parts(PcDesk.TAG_TIP)
    private fun seek(): Rect = find(words = "재생 위치")
    private fun menuOpen() = findAll(TAG_MENU).isNotEmpty()

    /** A song of three minutes and a half that stands. */
    private fun still() = ui {
        val t = Track(TrackId.of(Source.LOCAL, "none"), "서 있는 노래", "가수", "앨범", 210_000, null)
        app.store.update { it.copy(track = t, playback = it.playback.copy(playing = false), upNext = listOf(t.copy(id = TrackId.of(Source.LOCAL, "other"), title = "그다음 노래", artist = "다음 가수"))) }
    }

    @Test fun `the time under the mouse stands over the song's bar, at once, and goes with it`() {
        still(); pass(0.5f)
        val bar = seek()
        for (k in listOf(0.25f, 0.5f, 0.9f)) {
            // (the line's round ends are half its eight dp)
            val x = bar.left + 4f + (bar.width - 8f) * k
            mouse(PointerEventType.Move, x, bar.center.y)
            pass(0.1f)
            val (says, at) = parts(PcDesk.TAG_TIP).single()
            val ms = says.split(":").let { (m, s) -> (m.toInt() * 60 + s.toInt()) * 1000 }
            assertEquals("$k: $says", 210_000 * k, ms.toFloat(), 1_500f)
            assertEquals("$k: $at", x, at.center.x, 2f)
            assertTrue("$at over $bar", at.bottom < bar.center.y - 4f && at.bottom > bar.center.y - 24f)
        }
        shot("tip_time", 0.2f)
        mouse(PointerEventType.Move, bar.center.x, bar.top - 60f)
        pass(0.4f)
        assertEquals(emptyList<Any>(), findTip())
        // (the volume says none)
        find(words = "음량").center.let { mouse(PointerEventType.Move, it.x, it.y) }
        pass(0.2f)
        assertEquals(emptyList<Any>(), findTip())
    }

    @Test fun `the time goes with the mouse as it draws along the bar, out of it too, and leaves with the button`() {
        still(); pass(0.5f)
        val bar = seek()
        mouse(PointerEventType.Move, bar.left + 20f, bar.center.y)
        mouse(PointerEventType.Press, bar.left + 20f, bar.center.y, left = true)
        mouse(PointerEventType.Move, bar.center.x, bar.center.y - 80f, left = true)
        pass(0.1f)
        assertEquals("1:45", tip())
        mouse(PointerEventType.Release, bar.center.x, bar.center.y - 80f, left = true)
        pass(0.4f)
        assertNull(tip())
    }

    @Test fun `the button to the next song shows which it is, and says its name alone where nothing is known`() {
        still(); pass(0.5f)
        val next = find(words = "다음 곡으로").center
        mouse(PointerEventType.Move, next.x, next.y)
        pass(0.9f)
        Thread.sleep(300); pass(0.3f)
        assertEquals(listOf("다음 곡", "그다음 노래", "다음 가수"), findTip().map { it.first })
        shot("tip_next", 0.2f)
        mouse(PointerEventType.Move, 600f, 300f); pass(0.3f)
        ui { app.store.update { it.copy(upNext = emptyList()) } }
        mouse(PointerEventType.Move, next.x, next.y)
        pass(0.9f); Thread.sleep(300); pass(0.3f)
        assertEquals(listOf("다음 곡으로"), findAllTexts())
    }
    private fun findAllTexts() = findAll(PcDesk.TAG_TIP, "다음 곡으로").map { "다음 곡으로" }

    @Test fun `the button to the song before shows it where this PC has the list`() {
        songs(); play(2)
        val s = app.shortcuts.player!!
        ui { assertEquals("노래 7", s.songBefore()?.title); assertEquals("노래 9", s.nextSong()?.title) }
        play(0)
        ui { assertNull(s.songBefore()) }
    }

    @Test fun `the left menu marks the playlist that plays, with its names and as icons`() {
        signIn()
        shotUntil("plays_lists") { findAll(TAG_SIDE_LIST).size > 3 }
        assertEquals(emptyList<Rect>(), findAll(TAG_PLAYS))
        still()
        ui { app.store.update { it.copy(context = PlayContext(ContextKind.PLAYLIST, "Workout", uri = "spotify:playlist:p2")) } }
        shot("plays_named", 0.5f)
        val row = findAll(TAG_SIDE_LIST)[1]
        assertTrue("$row", row.contains(findAll(TAG_PLAYS).single().center))
        ui { app.shell.fold(true) }
        shot("plays_folded", 0.5f)
        assertTrue(findAll(TAG_SIDE_LIST)[1].contains(findAll(TAG_PLAYS).single().center))
    }

    @Test fun `the panel is drawn as wide as leaves the page its table, and a double click makes it as it was`() {
        ui { app.shell.open(PanelTab.QUEUE) }
        pass(0.6f)
        val edge = find(TAG_EDGE).center
        draw(edge.x, 300f, 300f, finger = false, x1 = 100f)
        pass(0.3f)
        assertEquals(ShellState.panelMost(1280f, Sizes.SIDE), find(TAG_PANEL).width, 1f)
        assertTrue("${find(TAG_PAGE)}", find(TAG_PAGE).width >= Sizes.PAGE_MIN)
        val kept = app.shell.panelW
        // (a smaller window makes it narrower, and it is as wide again after)
        EventQueue.invokeAndWait { scene.close(); scene = window(1100, 700) }
        pass(0.6f)
        assertTrue(find(TAG_PANEL).width < kept)
        assertEquals(kept, app.shell.panelW, 0f)
        find(TAG_EDGE).center.let { twice(it.x, it.y) }
        pass(0.3f)
        assertEquals(Sizes.PANEL_MIN.toFloat(), find(TAG_PANEL).width, 1f)
    }

    /** Every key of the list is really taken, and what it does is seen. */
    @Test fun `each key in the list is taken by the window`() {
        songs(); play(1)
        val keys = app.shortcuts
        ui { app.browse.openItem(com.oneuibook.siren.next.local.LocalLibrary.groupItem(harbour()[0].albumKey, harbour(), true), null) }
        shotUntil("keys_page") { findAll(TAG_TABLE_ROW).size == 5 }
        var filled = 0
        ui { keys.fill = { filled++ } }
        // (what a list has is taken once a song of it is picked)
        assertTrue(key(Key.DirectionDown))
        for (s in keys.all) for (c in s.keys) {
            // (an album's songs are not taken out of it; 미리듣기 has its own test, PreviewTest)
            if (s.group == Shortcut.Group.LIST && c.key == Key.Delete || s.group == Shortcut.Group.PREVIEW) continue
            ui { keys.left() }
            assertTrue("${if (c.shown) c.words else c.key}", key(c.key, ctrl = c.ctrl, alt = c.alt, shift = c.shift == true))
            pass(0.1f)
            // (back to the page for the next)
            ui { app.shell.leave(); app.browse.show(Tab.HOME, listOf(Route.Detail(com.oneuibook.siren.next.local.LocalLibrary.groupItem(harbour()[0].albumKey, harbour(), true)))) }
            pass(0.3f)
        }
        assertEquals(1, filled)
        // (and none stands twice in it)
        val all = keys.all.flatMap { s -> s.keys.map { Triple(it.key, it.ctrl to it.alt, it.shift == true) to (s.group == Shortcut.Group.PREVIEW) } }
        assertEquals(all.size, all.toSet().size)
    }

    @Test fun `letters open the lyrics and the queue, and mute`() {
        still(); pass(0.3f)
        assertTrue(key(Key.L)); assertEquals(PanelTab.LYRICS, app.shell.panel)
        assertTrue(key(Key.L)); assertEquals(PanelTab.NOW, app.shell.panel)
        assertTrue(key(Key.Q)); assertEquals(PanelTab.QUEUE, app.shell.panel)
        val loud = app.loud.level()
        assertTrue(loud > 0f)
        assertTrue(key(Key.M)); assertEquals(0f, app.loud.level(), 0.001f)
        assertTrue(key(Key.M)); assertEquals(loud, app.loud.level(), 0.001f)
    }

    @Test fun `shuffle and repeat are said`() {
        songs(); play()
        val was = app.store.value.shuffle
        assertTrue(key(Key.S, ctrl = true)); pass(0.2f)
        assertEquals(!was, app.store.value.shuffle)
        assertEquals("셔플 켬", app.said)
        val repeat = app.store.value.repeat
        assertTrue(key(Key.R, ctrl = true)); pass(0.2f)
        assertFalse(repeat == app.store.value.repeat)
    }

    @Test fun `Shift with an arrow goes five seconds, held it adds up`() {
        still(); pass(0.3f)
        ui { app.store.update { it.copy(playback = it.playback.copy(positionMs = 60_000)) } }
        val asked = ArrayList<Long>()
        ui { app.shortcuts.player!!.told = { asked += it } }
        // (held: the way adds up, the player hears of it a few times)
        repeat(6) { key(Key.DirectionRight, shift = true, up = false) }
        Thread.sleep(700); pass(0.3f)
        assertEquals(65_000L, asked.first())
        assertEquals(90_000L, asked.last())
        assertTrue("$asked", asked.size <= 3)
    }

    @Test fun `no letter does anything while a text is written, nor under a menu`() {
        still(); pass(0.3f)
        find(TAG_SEARCH).center.let { click(it.x, it.y) }
        pass(0.4f)
        assertTrue(app.desk.typing)
        val loud = app.loud.level()
        for (k in listOf(Key.L, Key.Q, Key.M)) assertFalse("$k", rest(k))
        for (k in listOf(Key.S, Key.R, Key.J, Key.Equals)) assertFalse("$k", rest(k, ctrl = true))
        assertNull(app.shell.panel)
        assertEquals(loud, app.loud.level(), 0f)
        assertEquals(Zoom.USUAL, app.zoom.now)
        key(Key.Escape); pass(0.3f)
        find(TAG_ACCOUNT).center.let { click(it.x, it.y) }
        pass(0.4f)
        assertTrue(menuOpen())
        for (k in listOf(Key.L, Key.Q, Key.M)) assertFalse("$k", rest(k))
        assertNull(app.shell.panel)
    }
    private fun rest(k: Key, ctrl: Boolean = false): Boolean {
        var taken = false
        ui { taken = app.shortcuts.rest(androidx.compose.ui.input.key.KeyEvent(k, androidx.compose.ui.input.key.KeyEventType.KeyDown, isCtrlPressed = ctrl)); app.shortcuts.left() }
        return taken
    }

    @Test fun `Ctrl+J opens the page of what plays, with the song's row picked`() {
        songs(); play(3)
        assertTrue(key(Key.J, ctrl = true))
        shotUntil("now_page") { !app.desk.toNow && findAll(TAG_TABLE_ROW).isNotEmpty() && app.browse.stack().isNotEmpty() && picked().isNotEmpty() }
        assertEquals("Harbour", (app.browse.stack().last() as Route.Detail).item.title)
        assertTrue("${picked()}", picked().single().contains(findAll(words = "노래 9").first { find(TAG_PAGE).contains(it.center) }.center))
        // (again, there already: no second page)
        val stack = app.browse.stack().toList()
        assertTrue(key(Key.J, ctrl = true)); pass(0.4f)
        assertEquals(stack, app.browse.stack().toList())
    }
    private fun picked() = findAll(TAG_TABLE_ROW) { it.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Selected) { false } }

    @Test fun `the middle button puts a song at the end of the queue, and says so`() {
        songs(); play()
        ui { app.browse.openItem(com.oneuibook.siren.next.local.LocalLibrary.groupItem(harbour()[0].albumKey, harbour(), true), null) }
        shotUntil("middle_page") { findAll(TAG_TABLE_ROW).size == 5 }
        val before = app.store.value.upNext.size
        val row = findAll(TAG_TABLE_ROW)[1].center
        for (w in listOf(PointerEventType.Move, PointerEventType.Press, PointerEventType.Release)) mouse(w, row.x, row.y, middle = true)
        shotUntil("middle_put") { app.store.value.upNext.size > before }
        assertEquals("${app.store.value.upNext.map { it.title }}", 2, app.store.value.upNext.count { it.title == "노래 7" })
        assertEquals(R.string.added_to_queue, app.browse.menu.notice)
        assertFalse(menuOpen())
    }

    @Test fun `the wheel over the play bar is the volume, but not while a page is still being turned`() {
        still(); pass(0.3f)
        ui { app.loud.set(0.5f, true) }
        val bar = find(TAG_BAR)
        val x = bar.left + bar.width * 0.3f
        pass(0.5f)
        mouse(PointerEventType.Move, x, bar.center.y)
        mouse(PointerEventType.Scroll, x, bar.center.y, wheel = -1f)
        assertEquals(0.55f, app.loud.level(), 0.001f)
        pass(0.1f)
        assertEquals("음량 55%", app.said)
        mouse(PointerEventType.Scroll, x, bar.center.y, wheel = 1f)
        mouse(PointerEventType.Scroll, x, bar.center.y, wheel = 1f)
        assertEquals(0.45f, app.loud.level(), 0.001f)
        // (the page is turned, and the pointer comes over the bar with the wheel still going)
        val page = find(TAG_PAGE).center
        mouse(PointerEventType.Move, page.x, page.y)
        mouse(PointerEventType.Scroll, page.x, page.y, wheel = 1f)
        mouse(PointerEventType.Move, x, bar.center.y)
        repeat(6) { mouse(PointerEventType.Scroll, x, bar.center.y, wheel = 1f); pass(0.2f) }
        assertEquals(0.45f, app.loud.level(), 0.001f)
        pass(0.6f)
        mouse(PointerEventType.Scroll, x, bar.center.y, wheel = 1f)
        assertEquals(0.40f, app.loud.level(), 0.001f)
    }

    @Test fun `the song's name in the bar opens its album`() {
        songs(); play()
        find(TAG_BAR).let { b -> findAll(words = "노래 6").first { b.contains(it.center) } }.center.let { click(it.x, it.y) }
        pass(0.4f)
        assertEquals("Harbour", (app.browse.stack().last() as Route.Detail).item.title)
    }

    @Test fun `everything grows and shrinks between 80 and 150, is kept on this PC, and the window's least with it`() {
        pass(0.4f)
        val before = find(TAG_BAR)
        assertTrue(key(Key.Equals, ctrl = true))
        assertEquals(110, app.zoom.now)
        pass(0.1f)
        assertEquals("화면 크기 110%", app.said)
        pass(0.4f)
        assertEquals(before.height * 1.1f, find(TAG_BAR).height, 1.5f)
        repeat(9) { ui { app.zoom.step(1) } }
        assertEquals(Zoom.MOST, app.zoom.now)
        repeat(12) { ui { app.zoom.step(-1) } }
        assertEquals(Zoom.LEAST, app.zoom.now)
        assertEquals(Zoom.LEAST, Zoom(app.settings).now)
        assertTrue(key(Key.Zero, ctrl = true))
        assertEquals(Zoom.USUAL, app.zoom.now)
        // (Ctrl with the wheel, wherever it is; no page turns with it)
        find(TAG_PAGE).center.let { mouse(PointerEventType.Move, it.x, it.y); mouse(PointerEventType.Scroll, it.x, it.y, wheel = -1f, ctrl = true) }
        assertEquals(110, app.zoom.now)
        // (as wide inside at every size)
        for (z in Zoom.LEAST..Zoom.MOST step Zoom.STEP) smallest(z).let { assertTrue("$z: $it", it.width * 100f / z >= 719.5f && it.height * 100f / z >= 479.5f) }
        // (what the user's other devices and a backup take from the settings has nothing of it)
        assertFalse(File(dir, "app").walk().filter { it.isFile && it.name != "settings" }.any { f -> runCatching { "window_zoom" in f.readText() }.getOrDefault(false) })
    }

    @Test fun `the smallest window holds its parts at the largest and the smallest size`() {
        still()
        for (z in listOf(Zoom.LEAST, Zoom.MOST)) {
            ui { app.zoom.put(z) }
            val s = smallest(z)
            EventQueue.invokeAndWait { scene.close(); scene = window(s.width, s.height) }
            shot("zoom_$z", 0.6f)
            val bar = find(TAG_BAR)
            assertTrue("$z: $bar", bar.right <= s.width && bar.bottom <= s.height)
            val all = parts(TAG_BAR)
            for ((i, a) in all.withIndex()) for (b in all.drop(i + 1)) a.second.intersect(b.second).let { x -> assertFalse("$z: $a over $b", x.width > 1f && x.height > 1f) }
        }
    }

    @Test fun `what stands in the window has its places at once as everything grows and shrinks`() {
        still(); pass(0.4f)
        for (z in listOf(80, 150, 100)) {
            ui { app.zoom.put(z) }
            pass(0.5f)
            val k = z / 100f
            for (whole in listOf(false, true)) {
                ui { app.shell.whole(whole) }
                pass(0.5f)
                if (whole) { assertEquals("$z", 1280f, find(TAG_WHOLE).width, 1f); continue }
                assertEquals("$z", 1280f - Sizes.GAP * k, find(TAG_PAGE).right, 1.5f)
                assertEquals("$z", ShellState.side(1280f / k, false) * k, find(TAG_PAGE).left, 1.5f)
                assertEquals("$z", 1280f, find(TAG_BAR).right, 1.5f)
            }
            ui { app.shell.whole(false) }; pass(0.4f)
        }
    }

    @Test fun `the settings have the page of the keys, found by what they do`() {
        ui { app.browse.open(Route.Settings(KEYS)) }
        shot("keys", 0.6f)
        assertTrue(findAll(TAG_KEY_ROW).size > 8)
    }
}
