package com.oneuibook.siren.next.desktop

import androidx.activity.compose.BackStack
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import com.oneuibook.siren.next.settings.Fonts
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.TABLE_FROM
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.TAG_CARD
import com.oneuibook.siren.next.desktop.design.TAG_DIALOG
import com.oneuibook.siren.next.desktop.design.TAG_MENU
import com.oneuibook.siren.next.desktop.design.TAG_MENU_ROW
import com.oneuibook.siren.next.desktop.screens.pc.ThisPc
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.shell.PcActions
import com.oneuibook.siren.next.desktop.shell.ShellState
import com.oneuibook.siren.next.desktop.shell.TAG_ACCOUNT
import com.oneuibook.siren.next.desktop.shell.TAG_BAR
import com.oneuibook.siren.next.desktop.shell.TAG_WHOLE_ROW
import com.oneuibook.siren.next.desktop.shell.TAG_DEVICE
import com.oneuibook.siren.next.desktop.shell.TAG_FACE
import com.oneuibook.siren.next.desktop.shell.TAG_LYRICS
import com.oneuibook.siren.next.desktop.shell.TAG_PAGE
import com.oneuibook.siren.next.desktop.shell.TAG_PANEL
import com.oneuibook.siren.next.desktop.shell.TAG_QUEUE
import com.oneuibook.siren.next.desktop.shell.TAG_SEARCH
import com.oneuibook.siren.next.desktop.shell.TAG_SIDE
import com.oneuibook.siren.next.desktop.shell.TAG_TOP
import com.oneuibook.siren.next.desktop.shell.TAG_WHOLE
import com.oneuibook.siren.next.desktop.shell.TAG_WHOLE_CLOSE
import com.oneuibook.siren.next.desktop.shell.WholeSpot
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ui.MenuHost
import java.awt.EventQueue
import java.io.File
import java.util.concurrent.Executors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The window's one frame: its upper row, left menu, page, panel and play bar, and the playing song over the whole of it. */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class PcShellTest : PcWindowRig() {
    private fun harbour() = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }

    private fun play() {
        val l = harbour()
        EventQueue.invokeAndWait { app.play.playLocal(l, 0, l[0].albumKey, "Harbour") }
    }

    private fun there(tag: String) = findAll(tag).isNotEmpty()

    /** Lines of a song's own, a second and a half each. */
    private fun sing() = EventQueue.invokeAndWait {
        val lines = listOf("Every street is a river now", "And we are lanterns drifting down", "Say my name when the signal clears", "I'll be the first one at the door",
            "Hold on, the morning is close", "Open your eyes and let it in", "The city hums, and so do we", "Nothing here is out of tune")
        app.lyrics = LyricsStore(File(dir, "lyrics"), Executors.newSingleThreadExecutor(), { _, _ ->
            Lyrics(lines.mapIndexed { i, t -> Line(i * 1500L, i * 1500L + 1400, t, trans = "모든 거리가 이제 강이 되고") }, true, "test")
        })
    }

    @Test fun `the first start leads to the user's own folders and accounts`() {
        shot("first_start")
        // (in the left menu, which is always there, and on the page, which has nothing else to show)
        val page = find(TAG_PAGE)
        for (what in listOf("폴더", "서버")) {
            assertFalse(page.contains(find(words = "$what 추가").center))
            assertTrue(page.contains(find(words = "음악 $what 추가").center))
        }
        EventQueue.invokeAndWait { app.browse.open(Route.Settings("main")) }
        assertTrue(colours(shot("settings")) > 20)
        assertTrue(app.browse.stack().isNotEmpty())
        EventQueue.invokeAndWait { BackStack.back() }
        assertTrue(app.browse.stack().isEmpty())
        for (p in listOf("account", "guide", "appearance", "playback", "sound", "lyrics", "about")) {
            EventQueue.invokeAndWait { app.browse.open(Route.Settings(p)) }
            assertTrue(p, colours(shot("settings_$p", 0.8f)) > 20)
            EventQueue.invokeAndWait { BackStack.back() }
        }
    }

    @Test fun `a song of the user's plays from this PC's page, and stands in the bar and the panel`() {
        songs()
        shot("home_files")
        press(words = "이 PC의 음악")
        shot("this_pc")
        assertEquals(ThisPc.KIND, (app.browse.stack().single() as Route.Listing).kind)
        assertEquals(3, findAll(TAG_CARD).size)
        press(words = "Harbour")
        shot("album_files")
        assertEquals("Harbour", (app.browse.stack().last() as Route.Detail).item.title)
        find(words = "노래 6").center.let { twice(it.x, it.y) }
        shot("player_files", 2f)
        assertEquals(harbour()[0].trackId, app.store.value.track?.id)
        assertTrue("${parts(TAG_BAR)}", parts(TAG_BAR).any { it.first == "노래 6" })
        assertFalse(there(TAG_PANEL))
        press(words = "오른쪽 패널")
        val b = shot("player_panel", 2f)
        val panel = find(TAG_PANEL)
        // (the cover fills the panel's width)
        assertTrue(colours(b, panel.left.toInt(), panel.right.toInt()) > 200)
        assertTrue(parts(TAG_PANEL).any { it.first == "노래 6" })
        // (user 2027-01-02 "아래 다음 대기도 필요 없고": what comes next is the queue's alone)
        assertFalse(parts(TAG_PANEL).any { it.first == "노래 7" })
        press(words = "오른쪽 패널")
        shot("player_panel_shut")
        assertFalse(there(TAG_PANEL))
    }

    @Test fun `the left menu leads to its places, and back and forward go through them`() {
        songs()
        shot("menu_home")
        press(words = "이 PC의 음악")
        shot("menu_pc")
        val pc = app.browse.stack().toList()
        press(words = "Harbour")
        shot("menu_album")
        val album = app.browse.stack().toList()
        press(words = "탐색")
        shot("menu_explore")
        assertEquals(Tab.EXPLORE, app.browse.tab)
        press(words = "뒤로")
        shot("menu_back", 0.5f)
        assertEquals(album, app.browse.stack().toList())
        press(words = "뒤로")
        shot("menu_back_twice", 0.5f)
        assertEquals(pc, app.browse.stack().toList())
        press(words = "앞으로")
        shot("menu_forward", 0.5f)
        assertEquals(album, app.browse.stack().toList())
        press(words = "앞으로")
        shot("menu_forward_twice", 0.5f)
        assertEquals(Tab.EXPLORE, app.browse.tab)
        press(words = "홈")
        shot("menu_home_again", 0.5f)
        assertEquals(Tab.HOME to emptyList<Route>(), app.browse.tab to app.browse.stack().toList())
    }

    @Test fun `what is written in the upper row is searched for, and left with the menu`() {
        songs()
        shot("search_before", 0.5f)
        press(TAG_SEARCH)
        shot("search_empty", 0.6f)
        assertEquals(Tab.SEARCH, app.browse.tab)
        write("harbour")
        shot("search_typed", 2f)
        assertEquals("harbour", app.browse.search.text)
        key(Key.Enter)
        shot("search_sent", 2f)
        assertEquals("harbour", app.browse.search.committed)
        assertTrue(findAll(words = "노래 6").isNotEmpty())
        press(words = "홈")
        shot("search_left", 0.6f)
        assertEquals(Tab.HOME, app.browse.tab)
        assertFalse(app.desk.typing)
    }

    @Test fun `the user's Spotify playlists stand in the left menu, with a new one a press away`() {
        signIn()
        fun first() = find(TAG_SIDE).let { side -> findAll(words = "드라이브").firstOrNull { side.contains(it.center) } }
        shotUntil("lists_home") { first() != null }
        assertTrue("$asked", "GET /me/playlists?limit=50" in asked)
        val first = first()!!
        click(first.center.x, first.center.y)
        shot("lists_playlist", 2f)
        assertEquals("p1", (app.browse.stack().single() as Route.Detail).item.id)
        press(words = "새 공용 플레이리스트")
        shot("lists_new", 1f)
        assertTrue(there(TAG_DIALOG))
        key(Key.Escape)
        shot("lists_new_closed", 1f)
        assertFalse(there(TAG_DIALOG))
        assertEquals(1, app.browse.stack().size)
    }

    @Test fun `YouTube Music asks for its account in its pages, its library and the settings`() {
        EventQueue.invokeAndWait { app.browse.pickSource(Source.YTM); app.browse.select(Tab.LIBRARY) }
        assertTrue(colours(shot("ytm_library", 2f)) > 20)
        EventQueue.invokeAndWait { app.browse.open(Route.Settings("ytm_account")) }
        assertTrue(colours(shot("ytm_account", 1f)) > 20)
        // (no browser engine here: said, nothing opened)
        EventQueue.invokeAndWait { PcActions(app, {}, {}).signIn(Source.YTM) }
        shot("ytm_sign_in", 1f)
        val t = Track(TrackId.of(Source.YTM, "dQw4w9WgXcQ"), "Never Gonna Give You Up", "Rick Astley", "Whenever You Need Somebody", 213_000, null, artistId = "UCx")
        EventQueue.invokeAndWait { app.store.update { it.copy(track = t, fileQuality = Quality("Opus", 256, 0, 48f)) } }
        shot("ytm_player", 2f)
        assertTrue("${parts(TAG_BAR)}", parts(TAG_BAR).any { it.first.startsWith("Opus") })
    }

    @Test fun `the left menu folds to icons by its button, and opens over the page where the window is narrow`() {
        songs()
        shot("fold_open", 0.6f)
        assertEquals(Sizes.SIDE, ShellState.side(1280f, app.shell.folded))
        press(words = "메뉴")
        shot("fold_folded", 0.8f)
        assertTrue(app.shell.folded)
        assertTrue(ShellState(app.prefs).folded)
        assertTrue("${find(TAG_PAGE)}", find(TAG_PAGE).left < 80f)
        assertTrue(findAll(words = "좋아요 표시한 곡").all { it.width <= 44f })
        press(words = "메뉴")
        shot("fold_again", 0.8f)
        assertFalse(app.shell.folded)
        EventQueue.invokeAndWait { scene.close(); scene = window(960, 700) }
        shot("fold_narrow", 0.8f)
        val page = find(TAG_PAGE)
        assertTrue("$page", page.left < 80f)
        press(words = "메뉴")
        shot("fold_drawer", 0.8f)
        assertTrue(app.shell.drawer)
        assertEquals("the page moved", page, find(TAG_PAGE))
        press(words = "이 PC의 음악")
        shot("fold_drawer_went", 0.8f)
        assertFalse(app.shell.drawer)
        assertEquals(ThisPc.KIND, (app.browse.stack().single() as Route.Listing).kind)
        // (it was over the page: the user's choice for a wide window is as it was)
        assertFalse(app.shell.folded)
    }

    /** Every size of window, light and dark: the parts are in the window, none over another. */
    @Test fun `the frame's parts have their places in every window`() {
        songs(); sing(); play()
        for ((w, h) in listOf(1280 to 640, 1186 to 754, 1920 to 1000, 1100 to 700, 960 to 700, 860 to 600, 720 to 480)) for (open in listOf(null, PanelTab.NOW)) {
            EventQueue.invokeAndWait { scene.close(); app.shell.open(open); app.browse.app.setTheme(if (open == null) "dark" else "light"); scene = window(w, h) }
            val name = "size_${w}x${h}_${open ?: "shut"}"
            assertTrue(name, colours(shot(name, 1.2f)) > 60)
            val window = Rect(0f, 0f, w.toFloat(), h.toFloat())
            val bar = find(TAG_BAR); val page = find(TAG_PAGE); val top = find(TAG_TOP)
            assertEquals("$name: $bar", Rect(0f, h - 104f, w.toFloat(), h.toFloat()), bar)
            assertTrue("$name: $page over $bar", page.bottom <= bar.top && page.top >= top.bottom)
            assertTrue("$name: ${page.width}", page.width >= if (open != null && w >= ShellState.BESIDE) 480f else 600f)
            if (open != null) find(TAG_PANEL).let { p ->
                assertTrue("$name: $p", p.right <= w && p.bottom <= bar.top + 1f && p.width >= Sizes.PANEL_MIN)
                assertEquals("$name: beside", w >= ShellState.BESIDE, p.left >= page.right)
            }
            for (row in listOf(TAG_BAR, TAG_TOP)) {
                val all = parts(row)
                for ((i, a) in all.withIndex()) {
                    assertTrue("$name: $a", a.second.left >= window.left && a.second.right <= window.right)
                    for (b in all.drop(i + 1)) a.second.intersect(b.second).let { x -> assertFalse("$name: $a over $b", x.width > 1f && x.height > 1f) }
                }
            }
        }
    }

    /** The play bar's parts keep apart with the largest letters the settings give, at the widths where it lets things go. */
    @Test fun `large letters do not run into each other on the play bar`() {
        songs(); sing(); play()
        try {
            for (k in listOf(Fonts.SCALE_MAX, Fonts.SCALE_MIN)) for (w in listOf(1920, 1344, 1343, 1300, 1280, 1236, 1235, 1186, 1172, 1171, 1164, 1163, 1100, 1024, 1023, 960, 912, 911, 880, 860, 759, 720)) {
                EventQueue.invokeAndWait { Fonts.setScale(app.prefs, k); scene.close(); scene = window(w, 700) }
                shot("letters_${k}_$w", 1f)
                val all = parts(TAG_BAR)
                for ((i, a) in all.withIndex()) for (b in all.drop(i + 1)) a.second.intersect(b.second).let { x -> assertFalse("$k $w: $a over $b", x.width > 1f && x.height > 1f) }
            }
        } finally { EventQueue.invokeAndWait { Fonts.setScale(app.prefs, 100) } }
    }

    @Test fun `the lyrics and the queue open in the panel, and the same button goes back to what plays`() {
        songs(); sing(); play()
        shot("panel_before", 1f)
        press(words = "가사")
        shot("panel_lyrics", 2f)
        assertEquals(PanelTab.LYRICS, app.shell.panel)
        assertTrue(there(TAG_LYRICS))
        press(words = "대기열")
        shot("panel_queue")
        assertEquals(PanelTab.QUEUE, app.shell.panel)
        assertTrue(there(TAG_QUEUE) && !there(TAG_LYRICS))
        // (kept for the next start)
        assertEquals(PanelTab.QUEUE, ShellState(app.prefs).panel)
        val at = findAll(words = "대기열").first { find(TAG_TOP).contains(it.center) }
        click(at.center.x, at.center.y)
        shot("panel_back", 0.8f)
        assertEquals(PanelTab.NOW, app.shell.panel)
        assertTrue(there(TAG_FACE) && !there(TAG_QUEUE))
        EventQueue.invokeAndWait { app.shell.panel() }
        shot("panel_shut", 0.8f)
        assertNull(app.shell.panel)
        assertFalse(there(TAG_PANEL))
        // (shut from the lyrics or the queue it opens with what plays again, and Back over a narrow page is one step)
        for (t in listOf(PanelTab.LYRICS, PanelTab.QUEUE, PanelTab.INFO)) EventQueue.invokeAndWait {
            app.shell.open(t); app.shell.panel(); assertNull("$t", app.shell.panel)
            app.shell.panel(); assertEquals("$t", PanelTab.NOW, app.shell.panel)
            app.shell.open(t); app.shell.panelBack(); assertEquals("$t", PanelTab.NOW, app.shell.panel)
            app.shell.panelBack(); assertNull("$t", app.shell.panel)
        }
    }

    @Test fun `the whole window has its controls in a row along its foot, nothing over the cover, and ways out`() {
        songs(); sing(); play()
        shot("whole_before", 1f)
        press(words = "창 전체로 보기")
        shot("whole", 2f)
        assertTrue(app.shell.whole)
        val card = find(TAG_WHOLE_ROW)
        // (user 2027-01-02 "대충 앨범 전체가 보이고 크고": all of the cover, and the row under it)
        assertEquals(Rect(0f, 596f, 1280f, 720f), card)
        assertTrue(WholeSpot(1280f, 720f, true).face.let { it.top + it.h } <= card.top - 19f)
        assertFalse("the window's own bar too", there(TAG_BAR))
        assertFalse("the page is still there for the keyboard", there(TAG_PAGE))
        // (the keyboard goes through the row, not through what lies under it: its title, ♡, and ⋯ opens the song's menu)
        repeat(3) { key(Key.Tab) }
        key(Key.Enter)
        shot("whole_keys", 0.6f)
        assertTrue((menus.shown as MenuHost.Pop).anchor.let { card.contains(it.center) })
        key(Key.Escape)
        shot("whole_keys_shut", 0.6f)
        assertTrue(app.shell.whole)
        val lyrics = find(TAG_LYRICS)
        assertTrue("$lyrics over $card", lyrics.bottom <= card.top - 19f && lyrics.left >= WholeSpot(1280f, 720f, true).square.let { it.left + it.w })
        assertTrue("${parts(TAG_WHOLE_ROW)}", parts(TAG_WHOLE_ROW).map { it.first }.containsAll(listOf("노래 6", "재생 위치", "음량", "이 PC")))
        // (the queue in the lyrics' place, then neither: the cover in the middle)
        fun on(name: String) = findAll(words = name).first { find(TAG_WHOLE_ROW).contains(it.center) }.center.let { click(it.x, it.y) }
        on("대기열")
        shot("whole_queue", 1f)
        assertTrue(there(TAG_QUEUE) && !there(TAG_LYRICS))
        on("대기열")
        shot("whole_alone", 1f)
        assertFalse(there(TAG_QUEUE) || there(TAG_LYRICS))
        assertEquals(640f, find(TAG_WHOLE_ROW).center.x, 2f)
        press(TAG_WHOLE_CLOSE)
        shot("whole_left", 1f)
        assertFalse(app.shell.whole || there(TAG_WHOLE))
        assertTrue(there(TAG_BAR))
        press(words = "창 전체로 보기")
        shot("whole_again", 0.6f)
        assertTrue(app.shell.whole)
        key(Key.Escape)
        shot("whole_esc", 1f)
        assertFalse(app.shell.whole || there(TAG_WHOLE))
    }

    @Test fun `one press on the bar's cover opens the panel at once, a double click the whole window`() {
        songs(); play()
        shot("cover_before", 1f)
        val cover = find(TAG_BAR).let { it.left + 38f to it.center.y }
        // (however quick the hand: the check of the app on Windows presses twice within 40 ms)
        twice(cover.first, cover.second)
        shot("cover_twice", 1f)
        assertTrue(app.shell.whole)
        key(Key.Escape)
        shot("cover_left", 1f)
        assertFalse("the panel that was shut stays shut", app.shell.whole || there(TAG_PANEL))
        click(cover.first, cover.second)
        // (asked before any time has gone by)
        assertEquals(PanelTab.NOW, app.shell.panel)
        // (one more a while later is another press)
        shot("cover_once", 1f)
        click(cover.first, cover.second)
        shot("cover_again", 1f)
        assertFalse(app.shell.whole)
    }

    @Test fun `what another device plays is shown with its name, and the list of devices has this PC first`() {
        signIn()
        val item = org.json.JSONObject(answers.getValue("/me/top/tracks?limit=50&time_range=short_term")).getJSONArray("items").getJSONObject(1)
        val player = org.json.JSONObject("""{"device":{"id":"phone1","name":"거실 폰","type":"Smartphone","is_active":true,"is_restricted":false,"volume_percent":50},
            "is_playing":true,"progress_ms":61000,"currently_playing_type":"track","shuffle_state":false,"repeat_state":"off"}""").put("item", item)
        EventQueue.invokeAndWait { app.connect.applyApi(player, android.os.SystemClock.elapsedRealtime()) }
        shot("remote", 2f)
        assertEquals("거실 폰" to true, app.store.value.output.run { name to remote })
        assertTrue("${parts(TAG_BAR)}", parts(TAG_BAR).any { it.first == "거실 폰" })
        press(TAG_DEVICE)
        shotUntil("remote_devices") { findAll(TAG_MENU_ROW).size >= 3 }
        assertTrue("$asked", asked.any { it == "GET /me/player/devices" })
        val rows = findAll(TAG_MENU_ROW)
        assertTrue("$rows", rows.size >= 3)
        assertTrue(rows.first().contains(findAll(words = "이 PC").filter { find(TAG_MENU).contains(it.center) }.minBy { it.top }.center))
    }

    @Test fun `the account's button opens a menu with whose music is shown and the settings`() {
        songs()
        shot("account_before", 0.5f)
        press(TAG_ACCOUNT)
        shot("account", 0.8f)
        assertTrue(there(TAG_MENU))
        press(words = "통합")
        shot("account_picked", 1f)
        assertFalse(there(TAG_MENU))
        assertNull(app.browse.mode.source)
        press(TAG_ACCOUNT)
        shot("account_again", 0.8f)
        find(TAG_MENU).let { menu -> findAll(words = "설정").first { menu.contains(it.center) } }.center.let { click(it.x, it.y) }
        shot("account_settings", 0.8f)
        assertEquals(listOf(Route.Settings("main")), app.browse.stack().toList())
    }

    @Test fun `how loud is set in the bar, by the wheel over it too, and kept`() {
        songs(); play()
        shot("loud_before", 1f)
        val line = find(words = "음량")
        click(line.center.x, line.center.y)
        assertEquals(0.5f, app.loud.own, 0.06f)
        assertEquals(app.loud.own, app.prefs.getFloat("pc_volume", 1f))
        val before = app.loud.own
        mouse(androidx.compose.ui.input.pointer.PointerEventType.Scroll, line.center.x, line.center.y, wheel = -1f)
        assertEquals(before + 0.05f, app.loud.own, 0.02f)
        // (pressed on its picture: silent, and back)
        press(words = "음소거")
        assertEquals(0f, app.loud.own, 0f)
        press(words = "음소거")
        assertEquals(before + 0.05f, app.loud.own, 0.02f)
        shot("loud", 0.5f)
    }

    @Test fun `the song, the page and the panel stay as the window changes its size`() {
        songs(); sing(); play()
        EventQueue.invokeAndWait { app.browse.open(Route.Settings("appearance")); app.shell.open(PanelTab.LYRICS) }
        shot("stay_wide", 1f)
        val page = app.browse.stack().toList()
        for ((w, h) in listOf(960 to 700, 720 to 480, 1920 to 1000)) {
            EventQueue.invokeAndWait { scene.close(); scene = window(w, h) }
            shot("stay_$w", 1f)
            assertEquals(page, app.browse.stack().toList())
            assertEquals(PanelTab.LYRICS, app.shell.panel)
            assertTrue(there(TAG_LYRICS))
            assertEquals(harbour()[0].trackId, app.store.value.track?.id)
        }
        assertNotNull(find(TAG_BAR))
    }

    @Test fun `the left menu and the panel give way to the page`() {
        assertEquals(Sizes.SIDE, ShellState.side(1280f, false))
        assertEquals(Sizes.SIDE_FOLDED, ShellState.side(1280f, true))
        // (the window as it opens first is 1186 dp inside at 125 %)
        assertEquals(Sizes.SIDE, ShellState.side(1100f, false))
        assertEquals(Sizes.SIDE_FOLDED, ShellState.side(1099f, false))
        // (however wide the panel was drawn, the page's songs stand in their table)
        for (w in listOf(1920f, 1186f, 1100f, ShellState.BESIDE)) for (folded in listOf(false, true)) {
            val panel = minOf(Sizes.PANEL_MAX.toFloat(), ShellState.panelMost(w, ShellState.side(w, folded)))
            assertTrue("$w $folded: $panel", panel >= Sizes.PANEL_MIN && ShellState.page(w, ShellState.side(w, folded), panel) >= Sizes.PAGE_MIN && Sizes.PAGE_MIN >= TABLE_FROM)
        }
        assertEquals("a wide window's panel", 640f, ShellState.panelMost(1920f, Sizes.SIDE), 0f)
        // (under it the panel lies over the page, which keeps its width)
        assertEquals(ShellState.page(860f, ShellState.side(860f, false), null), ShellState.page(860f, ShellState.side(860f, false), 320f), 0f)
        assertEquals(320f + Sizes.GAP, ShellState.page(1280f, ShellState.side(1280f, false), null) - ShellState.page(1280f, ShellState.side(1280f, false), 320f), 0f)
        val s = app.shell
        s.widen(100f, true)
        assertEquals(Sizes.PANEL_MIN.toFloat(), s.panelW, 0f)
        s.widen(900f, true)
        assertEquals(Sizes.PANEL_MAX.toFloat(), ShellState(app.prefs).panelW, 0f)
    }
}
