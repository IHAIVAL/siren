package com.oneuibook.siren.next.desktop

import androidx.activity.compose.BackStack
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventType
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import org.junit.Test

/** The app as it is: every screen in the windows the user has it in ([PcDrawRig]). */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class PcAuditTest : PcDrawRig() {
    /** Every screen, one after the other, in the window that is open. */
    private fun walk(tag: String, layout: Int = 2, dark: Boolean = false) {
        ui { app.layout.choose(layout); app.browse.app.setTheme(if (dark) "dark" else "light") }
        val p = "${tag}_"
        // nothing plays yet
        ui { app.browse.select(Tab.HOME) }
        pic(p + "01_home_idle", 3f)
        play()
        pic(p + "02_home_playing", 3f)
        ui { app.browse.go(NavTabs.EXPLORE) }
        pic(p + "03_explore", 2.5f)
        ui { app.browse.select(Tab.LIBRARY) }
        pic(p + "04_library", 2f)
        ui { app.browse.select(Tab.HOME); app.browse.open(Route.Detail(BrowseItem("playlist", "p1", "spotify:playlist:p1", "드라이브할 때", "맨하탄", "https://i.scdn.co/image/c0", "https://i.scdn.co/image/c0"))) }
        pic(p + "05_playlist", 3f)
        ui { app.browse.back(); app.browse.open(Route.Listing("좋아요 표시한 곡", "liked")) }
        pic(p + "06_liked", 2.5f)
        ui { app.browse.back(); app.layout.search(app.browse); app.browse.search.type("va") }
        pic(p + "07_search", 3f)
        ui { app.browse.closeSearch(); app.browse.select(Tab.HOME); app.browse.open(Route.Settings("main")) }
        pic(p + "08_settings", 1.5f)
        ui { app.browse.open(Route.Settings("appearance")) }
        pic(p + "09_settings_look", 1.5f)
        ui { app.browse.back(); app.browse.open(Route.Settings("playback")) }
        pic(p + "10_settings_playback", 1.5f)
        ui { app.browse.back(); app.browse.back(); app.browse.accountOpen = true }
        pic(p + "11_account", 1.5f)
        ui { app.browse.accountOpen = false; motion.toggleLyrics() }
        pic(p + "12_lyrics", 3f)
        ui { motion.toggleLyrics() }
        pic(p + "12b_lyrics_closed", 1.2f)
        ui { motion.openQueue() }
        pic(p + "13_queue", 2f)
        ui { androidx.activity.compose.BackStack.back() }
        pic(p + "13b", 1f)
        ui { motion.openInfo() }
        pic(p + "14_info", 2f)
        ui { androidx.activity.compose.BackStack.back() }
        pic(p + "14b", 1f)
        if (layout != 3) {
            ui { motion.run(motion.expand, 1f) }
            pic(p + "15_player_whole", 2.5f)
            ui { motion.toggleLyrics() }
            pic(p + "16_player_whole_lyrics", 3f)
            ui { motion.toggleLyrics(); motion.run(motion.expand, 0f) }
            pic(p + "16b", 1.5f)
        }
        // a row's ⋮
        val song = app.library.songs.first { it.album == "strobo" }
        ui { app.browse.menu.item = BrowseItem("track", song.trackId.value, song.uri, song.title, song.artist, null, null) }
        pic(p + "17_row_menu", 1.5f)
        ui { app.browse.menu.item = null }
        pic(p + "17b", 0.8f)
    }

    /** Under the mouse (docs/PC_REBUILD_PLAN.md R1), at places of the window in dp. */
    private fun hands(tag: String, dark: Boolean) {
        ui { app.layout.choose(2); app.browse.app.setTheme(if (dark) "dark" else "light") }
        fun over(x: Float, y: Float) = mouse(PointerEventType.Move, x * dp, y * dp)
        fun press(x: Float, y: Float, right: Boolean = false) = click(x * dp, y * dp, right)
        val p = "${tag}_r1_"
        play()
        pic(p + "0_home", 3f)
        over(420f, 330f)
        pic(p + "1_home_card", 0.6f)
        over(458f, 38f)
        pic(p + "2_tip", 1.2f)
        ui { app.browse.open(Route.Detail(BrowseItem("playlist", "p1", "spotify:playlist:p1", "드라이브할 때", "맨하탄", "https://i.scdn.co/image/c0", "https://i.scdn.co/image/c0"))) }
        pic(p + "3_playlist", 3f)
        over(560f, 575f)
        pic(p + "4_row", 1f)
        press(560f, 575f, right = true)
        pic(p + "5_menu", 0.8f)
        over(620f, 480f)
        pic(p + "6_menu_row", 0.6f)
        key(Key.Escape)
        pic(p + "6b", 0.6f)
        over(1160f, 590f)
        pic(p + "7_player_button", 0.6f)
        press(1244f, 32f)
        pic(p + "8_player_menu", 0.8f)
        key(Key.Escape)
        pic(p + "8b", 0.6f)
        ui { motion.openQueue() }
        over(1000f, 420f)
        pic(p + "9_queue", 2f)
        ui { BackStack.back() }
        pic(p + "9b", 1f)
        over(1000f, 300f)
        ui { motion.openInfo() }
        pic(p + "10_info", 2f)
        ui { BackStack.back() }
        repeat(12) { key(Key.Tab) }
        pic(p + "11_tab", 1f)
    }

    /** The song tables and their heads (R2), light or dark. */
    private fun tables(tag: String, dark: Boolean = false, layout: Int = 2) {
        ui { app.layout.choose(layout); app.browse.app.setTheme(if (dark) "dark" else "light") }
        val p = "${tag}_r2_"
        fun wheel(notches: Int) = repeat(notches) { mouse(PointerEventType.Scroll, 500f * dp, 500f * dp, wheel = 1f); pic(p + "_", 0.1f) }
        play()
        ui { app.browse.select(Tab.HOME); app.browse.open(Route.Detail(BrowseItem("playlist", "p1", "spotify:playlist:p1", "드라이브할 때", "맨하탄", "https://i.scdn.co/image/c0", "https://i.scdn.co/image/c0"))) }
        pic(p + "1_playlist", 3f)
        click(500f * dp, 350f * dp)
        click(500f * dp, 442f * dp, shift = true)
        mouse(PointerEventType.Move, 500f * dp, 535f * dp)
        pic(p + "2_picked", 0.6f)
        wheel(1)
        pic(p + "3_folding", 0.6f)
        wheel(6)
        pic(p + "4_scrolled", 0.8f)
        key(Key.F, ctrl = true)
        pic(p + "5_find", 0.6f)
        ui { app.browse.back(); app.browse.open(Route.Detail(BrowseItem("album", "b3", "spotify:album:b3", "replica", "Vaundy", "https://i.scdn.co/image/c3", "https://i.scdn.co/image/c3", artistName = "Vaundy"))) }
        pic(p + "6_album", 3f)
        wheel(7)
        pic(p + "7_album_scrolled", 0.8f)
        ui { app.browse.back(); app.browse.open(Route.Listing("좋아요 표시한 곡", "liked")) }
        pic(p + "8_liked", 2.5f)
        val shared = app.playlists.create("같이 듣는 목록", "")!!
        ui { app.playlists.addEntries(shared.id, app.library.songs.take(14).map { com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry.fromItem(com.oneuibook.siren.next.local.LocalLibrary.item(it))!! })
            app.browse.back(); app.browse.open(Route.Shared(shared.id)) }
        pic(p + "9_shared", 2.5f)
        ui { app.browse.back(); app.browse.pickSource(com.oneuibook.siren.next.state.Source.LOCAL); app.browse.select(Tab.SONGS) }
        pic(p + "10_local", 2.5f)
        ui { app.browse.open(Route.Detail(com.oneuibook.siren.next.local.LocalLibrary.groupItem(app.library.songs.first { it.album == "strobo" }.albumKey, app.library.songs.filter { it.album == "strobo" }, true))) }
        pic(p + "11_local_album", 2.5f)
        ui { app.browse.back(); app.browse.open(Route.Detail(com.oneuibook.siren.next.local.LocalLibrary.groupItem(app.library.songs.first { it.artist == "Vaundy" }.artistKey, app.library.songs.filter { it.artist == "Vaundy" }, false))) }
        pic(p + "12_local_artist", 2.5f)
    }

    @Test fun tables() { only("tables"); ready(); win(1280, 640, 1.5f); tables("ally") }
    @Test fun tablesDark() { only("tablesdark"); ready(); win(1280, 640, 1.5f); tables("allydark", dark = true) }
    @Test fun tablesRow() { only("tables3"); ready(); win(1280, 640, 1.5f); tables("ally3", layout = 3) }
    @Test fun tablesTablet() { only("tables1"); ready(); win(1280, 640, 1.5f); tables("ally1", layout = 1) }
    @Test fun tablesMid() { only("tablesmid"); ready(); win(1707, 880, 1.5f); tables("mid") }
    @Test fun tablesBig() { only("tablesbig"); ready(); win(2560, 1360, 1f); tables("big") }

    @Test fun hands() { only("hands"); ready(); win(1280, 640, 1.5f); hands("ally", dark = false) }
    @Test fun handsDark() { only("handsdark"); ready(); win(1280, 640, 1.5f); hands("allydark", dark = true) }

    /** The handheld: 1920×1080 at 150 %, less Windows' taskbar and the window's own title. */
    @Test fun ally() { only("ally"); ready(); win(1280, 640, 1.5f); walk("ally") }
    @Test fun allyDark() { only("allydark"); ready(); win(1280, 640, 1.5f); walk("allydark", dark = true) }
    @Test fun allyRow() { only("ally3"); ready(); win(1280, 640, 1.5f); walk("ally3", layout = 3) }
    @Test fun allyTablet() { only("ally1"); ready(); win(1280, 640, 1.5f); walk("ally1", layout = 1) }
    /** A 2560×1440 monitor at 100 %, the window whole. */
    @Test fun big() { only("big"); ready(); win(2560, 1360, 1f); walk("big") }
    @Test fun bigRow() { only("big3"); ready(); win(2560, 1360, 1f); walk("big3", layout = 3) }
    @Test fun bigDark() { only("bigdark"); ready(); win(2560, 1360, 1f); walk("bigdark", dark = true) }
    /** The same monitor at 150 %. */
    @Test fun mid() { only("mid"); ready(); win(1707, 880, 1.5f); walk("mid") }
    /** Half of it, and a small window. */
    @Test fun half() { only("half"); ready(); win(1280, 1360, 1f); walk("half") }
    @Test fun small() { only("small"); ready(); win(700, 720, 1f); walk("small") }
}
