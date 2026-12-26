package com.oneuibook.siren.next.desktop

import android.widget.Toast
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.TAG_TABLE_ROW
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.desktop.ffi.FrameListener
import com.oneuibook.siren.next.desktop.ffi.FramePlace
import com.oneuibook.siren.next.desktop.ffi.FramePlaces
import com.oneuibook.siren.next.desktop.frame.LocalWindowFrame
import com.oneuibook.siren.next.desktop.frame.WindowFrame
import com.oneuibook.siren.next.desktop.frame.WindowTop
import com.oneuibook.siren.next.desktop.shell.MiniForm
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.shell.PcShell
import com.oneuibook.siren.next.desktop.shell.TAG_BAR
import com.oneuibook.siren.next.desktop.shell.TAG_LYRICS
import com.oneuibook.siren.next.desktop.shell.TAG_MINI
import com.oneuibook.siren.next.desktop.shell.TAG_MINI_BUTTON
import com.oneuibook.siren.next.desktop.shell.TAG_MINI_COVER
import com.oneuibook.siren.next.desktop.shell.TAG_PAGE
import com.oneuibook.siren.next.desktop.shell.TAG_WHOLE
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.settings.Fonts
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ui.MenuEntry
import com.oneuibook.siren.next.ui.MenuHost
import java.awt.EventQueue
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The window made small (docs/DESIGN.md 14): its three forms, and the large one as it was. The scene is made small and large as the window is. */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class MiniWindowTest : PcWindowRig() {
    private class Told : WindowFrame.Os {
        var listener: FrameListener? = null
        var last = FramePlaces(0, emptyList(), null, null, null)
        override fun take(window: Long, listener: FrameListener) { this.listener = listener }
        override fun places(all: FramePlaces) { last = all }
        override fun dark(window: Long, dark: Boolean) {}
        override fun panes(window: Long) {}
        override fun small(window: Long, small: Boolean) {}
    }

    private val os = Told()
    private val frame = WindowFrame(os).apply { take(7) }
    private var mini = 320 to 320

    private fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)
    private fun size(w: Int, h: Int) { scene.constraints = Constraints(maxWidth = w, maxHeight = h) }

    /** The window as Main has it. */
    private fun start() = ui {
        scene.close()
        scene = ImageComposeScene(1280, 720, Density(1f), coroutineContext = Dispatchers.Main) {
            CompositionLocalProvider(LocalWindowFrame provides frame) {
                PcShell(app, menus = remember { MenuHost().also { menus = it } }, top = { WindowTop(frame, filled = false, covers = false, leave = {}, mini = app.shell.mini) {} })
            }
        }
        app.shell.small = { on -> frame.small(7, on); if (on) size(mini.first, mini.second) else size(1280, 720) }
        frame.twice = { app.shell.mini(false) }
    }

    private fun enter(w: Int, h: Int) { mini = w to h; ui { if (app.shell.mini) size(w, h) else app.shell.mini(true) }; pass(0.4f) }

    private fun harbour() = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }
    private fun album() = LocalLibrary.groupItem(harbour()[0].albumKey, harbour(), true)
    private fun play(at: Int = 1) { val l = harbour(); ui { app.play.playLocal(l, at, l[0].albumKey, "Harbour") }; pass(0.3f) }

    private fun still(title: String = "서 있는 노래") = ui {
        val t = Track(TrackId.of(Source.LOCAL, "none"), title, "가수", "앨범", 210_000, null)
        app.store.update { it.copy(track = t, playback = it.playback.copy(playing = false), upNext = listOf(t.copy(id = TrackId.of(Source.LOCAL, "other"), title = "그다음 노래"))) }
    }

    private fun sing(synced: Boolean = true) = ui {
        val lines = List(10) { "Every street is a river now, number $it" }
        app.lyrics = LyricsStore(File(dir, "lyrics$synced"), Executors.newSingleThreadExecutor(), { _, _ -> Lyrics(lines.mapIndexed { i, t -> Line(if (synced) i * 1500L else 0L, if (synced) i * 1500L + 1400 else 0L, t, trans = "모든 거리가 이제 강이 되고") }, synced, "test") })
    }

    private fun there(tag: String) = findAll(tag).isNotEmpty()

    @Test fun `its form follows its size`() {
        for ((w, h, form) in listOf(Triple(460, 96, MiniForm.BAR), Triple(280, 123, MiniForm.BAR), Triple(280, 124, MiniForm.SQUARE), Triple(320, 320, MiniForm.SQUARE), Triple(500, 200, MiniForm.SQUARE),
            Triple(320, 399, MiniForm.SQUARE), Triple(320, 400, MiniForm.TALL), Triple(320, 470, MiniForm.TALL), Triple(1200, 110, MiniForm.BAR))) assertEquals("$w $h", form, MiniForm.of(w.toFloat(), h.toFloat()))
    }

    /** Everything a hand needs is there without a mouse over it, in the window, apart from each other, and does not move the window. */
    @Test fun `every form has its buttons, apart from each other, at every size of the letters`() {
        start(); sing(); still("아주 길어서 한 줄에 다 들어가지 않는 노래의 제목이에요")
        try {
            for (k in listOf(100, Fonts.SCALE_MAX)) for ((w, h) in listOf(320 to 320, 280 to 280, 280 to 130, 500 to 200, 640 to 560, 320 to 470, 280 to 350, 460 to 96, 460 to 123, 380 to 96, 379 to 96, 280 to 96, 1100 to 110)) {
                ui { Fonts.setScale(app.prefs, k) }
                enter(w, h)
                val name = "mini_${w}x${h}_$k"
                shot(name, 0.5f).close()
                val all = parts(TAG_MINI)
                val says = all.map { it.first }
                val form = MiniForm.of(w.toFloat(), h.toFloat())
                val buttons = listOf("이전 곡", "재생", "다음 곡으로", "큰 창으로", "닫기") + (if (form != MiniForm.BAR || w >= 380) listOf("좋아요") else emptyList())
                assertTrue("$name: $says", says.containsAll(buttons))
                assertEquals("$name: ♡", form != MiniForm.BAR || w >= 380, "좋아요" in says)
                assertEquals("$name: the song's line", minOf(w, h) >= 150 || form == MiniForm.BAR, "재생 위치" in says)
                assertFalse("$name: shuffle has no room", says.any { it == "셔플" })
                assertEquals("$name: words", form == MiniForm.TALL, there(TAG_LYRICS))
                val window = Rect(0f, 0f, w.toFloat(), h.toFloat())
                val held = all.filter { it.first in buttons || it.first == "재생 위치" || it.first.startsWith("아주") || it.first == "가수" }
                for ((i, a) in held.withIndex()) {
                    val r = a.second
                    assertTrue("$name: $a", r.left >= -0.5f && r.top >= -0.5f && r.right <= window.right + 0.5f && r.bottom <= window.bottom + 0.5f)
                    if (a.first in buttons) assertTrue("$name: $a is large enough for a finger", minOf(r.width, r.height) >= 28f)
                    for (b in held.drop(i + 1)) a.second.intersect(b.second).let { x -> assertFalse("$name: $a over $b", x.width > 1f && x.height > 1f) }
                }
                // (Windows moves the window by all of it but these)
                val told = os.last
                assertEquals(Int.MAX_VALUE, told.height)
                assertNull(told.close); assertNull(told.fill); assertNull(told.minimize)
                for (b in held.filter { it.first in buttons || it.first == "재생 위치" }) assertTrue("$name: $b among ${told.kept}", told.kept.any { it.has(b.second) })
                assertTrue("$name: ${told.kept}", told.kept.all { it.right <= w + 1 && it.bottom <= h + 1 })
                val c = find(TAG_MINI_COVER)
                assertEquals("$name: $c is whole", c.width, c.height, 1f)
                if (form == MiniForm.SQUARE) assertEquals(minOf(w, h).toFloat(), c.width, 1f)
                if (form == MiniForm.TALL) assertEquals(w.toFloat(), c.width, 1f)
            }
        } finally { ui { Fonts.setScale(app.prefs, 100) } }
    }

    private fun FramePlace.has(r: Rect) = r.center.let { it.x >= left && it.x <= right && it.y >= top && it.y <= bottom }

    @Test fun `it grows and shrinks with everything`() {
        start(); still()
        for (z in listOf(Zoom.LEAST, Zoom.MOST)) {
            ui { app.zoom.put(z) }
            enter(280 * z / 100, 96 * z / 100)
            val all = parts(TAG_MINI)
            assertTrue("$z: $all", all.map { it.first }.containsAll(listOf("이전 곡", "재생", "다음 곡으로", "큰 창으로", "닫기")) && all.none { it.first == "좋아요" })
            for (a in all) assertTrue("$z: $a", a.second.right <= 280 * z / 100 + 1f && a.second.bottom <= 96 * z / 100 + 1f)
            enter(320 * z / 100, 320 * z / 100)
            assertEquals(320f * z / 100, find(TAG_MINI_COVER).width, 1.5f)
        }
        ui { app.zoom.put(100) }
    }

    @Test fun `the page, where it was scrolled to, the menu and the panel are as they were after it`() {
        songs(); start(); play()
        ui { app.browse.show(Tab.HOME, listOf(Route.Detail(album()))); app.shell.open(PanelTab.QUEUE) }
        shotUntil("mini_page") { findAll(TAG_TABLE_ROW).size == 5 }
        find(TAG_PAGE).center.let { mouse(PointerEventType.Move, it.x, it.y); mouse(PointerEventType.Scroll, it.x, it.y, wheel = 1f) }
        pass(1f)
        val page = find(TAG_PAGE)
        val rows = findAll(TAG_TABLE_ROW)
        val kept = os.last
        val stack = app.browse.stack()
        press(TAG_MINI_BUTTON)
        pass(0.5f)
        assertTrue(app.shell.mini)
        assertTrue(there(TAG_MINI))
        for (t in listOf(TAG_PAGE, TAG_BAR, TAG_TABLE_ROW)) assertFalse("$t is still there for the keyboard", there(t))
        // (its size is drawn at meanwhile)
        for ((w, h) in listOf(460 to 96, 320 to 470, 300 to 300)) enter(w, h)
        press(words = "큰 창으로")
        pass(0.5f)
        assertFalse(app.shell.mini || there(TAG_MINI))
        assertEquals(page, find(TAG_PAGE))
        assertEquals(rows, findAll(TAG_TABLE_ROW))
        assertEquals(stack, app.browse.stack())
        assertEquals(PanelTab.QUEUE, app.shell.panel)
        assertEquals("nothing of the small one is left of what windows was told", kept.kept.toSet(), os.last.kept.toSet())
        assertEquals(kept.height, os.last.height)
    }

    @Test fun `its key, two presses on its face and the player over the whole window lead in and out`() {
        songs(); start(); play()
        assertTrue(key(Key.M, ctrl = true, shift = true)); pass(0.4f)
        assertTrue(app.shell.mini)
        assertTrue("M by itself is the sound's", app.loud.level() > 0f)
        assertTrue(key(Key.M, ctrl = true, shift = true)); pass(0.4f)
        assertFalse(app.shell.mini)
        enter(320, 320)
        twice(160f, 120f); pass(0.4f)
        assertFalse("two presses on the cover", app.shell.mini)
        enter(320, 320)
        os.listener!!.twice(); EventQueue.invokeAndWait {}
        assertFalse("the same, heard by windows", app.shell.mini)
        // (the player over the whole window is there again after it)
        ui { app.shell.whole(true) }; pass(0.6f)
        enter(320, 320)
        assertFalse(there(TAG_WHOLE))
        ui { app.shell.mini(false) }; pass(0.6f)
        assertTrue(app.shell.whole && there(TAG_WHOLE))
    }

    /** [what] is play or pause. (There is no sound here, which the player says each time it is to play.) */
    private fun toggles(what: () -> Unit) {
        val song = app.store.value.track?.id
        assertTrue(key(Key.DirectionUp, ctrl = true)); pass(0.1f)
        val loud = app.said
        assertTrue("$loud", loud!!.startsWith("음량"))
        what(); pass(0.4f)
        assertNotEquals(loud, app.said)
        assertEquals(song, app.store.value.track?.id)
    }

    @Test fun `quick presses on a button are for the button`() {
        songs(); start(); play(0); enter(320, 320)
        val next = find(words = "다음 곡으로").center
        twice(next.x, next.y); pass(0.4f)
        assertTrue(app.shell.mini)
        assertEquals("노래 8", app.store.value.track?.title)
        // (by a finger too)
        val play = find("pc_play").center
        toggles { tap(play.x, play.y) }
        assertTrue(app.shell.mini)
        var shut = 0
        ui { app.shell.shut = { shut++ } }
        press(words = "닫기")
        assertEquals("as the large window's", 1, shut)
    }

    @Test fun `keys for the song stay, those that need room make it large first, and those about the large window do nothing`() {
        songs(); start(); play()
        ui { app.browse.show(Tab.HOME, listOf(Route.Detail(album()))) }; pass(0.5f)
        var filled = 0
        ui { app.shortcuts.fill = { filled++ } }
        enter(320, 320)
        toggles { assertTrue(key(Key.Spacebar)) }
        assertTrue(key(Key.DirectionRight, ctrl = true)); pass(0.2f)
        assertEquals("노래 8", app.store.value.track?.title)
        val stack = app.browse.stack()
        for (k in listOf(Key.F11, Key.Escape)) key(k)
        key(Key.DirectionLeft, alt = true)
        pass(0.2f)
        assertEquals(0, filled)
        assertEquals("nothing went back unseen", stack, app.browse.stack())
        assertTrue(app.shell.mini)
        assertTrue(key(Key.L)); pass(0.4f)
        assertFalse(app.shell.mini)
        assertEquals(PanelTab.LYRICS, app.shell.panel)
        // (open already in the large one, they are what the key leads to, not away from)
        enter(320, 320)
        key(Key.L)
        assertEquals(PanelTab.LYRICS, app.shell.panel)
        for ((k, what) in listOf<Pair<Key, () -> Boolean>>(Key.K to { app.shell.searchAsked > 0 }, Key.Comma to { app.browse.stack().last() is Route.Settings })) {
            enter(320, 320)
            assertTrue(key(k, ctrl = true)); pass(0.3f)
            assertTrue("$k", !app.shell.mini && what())
        }
    }

    @Test fun `what asks something is asked in the large window`() {
        start(); still(); enter(320, 320)
        ui { menus.pop(listOf(MenuEntry("하나") {})) }
        pass(0.4f)
        assertFalse(app.shell.mini)
        assertTrue("it is still there", menus.open)
    }

    @Test fun `what a key did is said in it, whole`() {
        start(); still()
        Toast.shown = { app.browse.menu.say(it) }
        try {
            for ((w, h) in listOf(320 to 320, 460 to 96, 280 to 96, 320 to 470)) {
                enter(w, h)
                assertTrue(key(Key.DirectionUp, ctrl = true))
                shot("mini_said_${w}x$h", 0.4f).close()
                val said = find(words = app.said!!)
                assertTrue("$w $h: $said", said.left >= 0f && said.top >= 0f && said.right <= w && said.bottom <= h)
                pass(2.6f)
            }
        } finally { Toast.shown = {} }
    }

    @Test fun `without a song, and without timed words, it says so little`() {
        start(); enter(320, 320)
        assertTrue(parts(TAG_MINI).map { it.first }.let { "재생 중인 곡이 없어요" in it && "좋아요" !in it })
        enter(460, 96)
        assertTrue(parts(TAG_MINI).map { it.first }.let { "재생 중인 곡이 없어요" in it && "좋아요" !in it })
        sing(synced = false); still(); enter(320, 470)
        shot("mini_untimed", 0.6f).close()
        assertFalse(there(TAG_LYRICS))
        assertTrue("앨범" in parts(TAG_MINI).map { it.first })
    }
}
