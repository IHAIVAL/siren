package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventType
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.SearchKind
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.desktop.screens.library.newPlaylist
import com.oneuibook.siren.next.desktop.screens.pc.ThisPc
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.shell.TAG_ACCOUNT
import com.oneuibook.siren.next.desktop.shell.TAG_DEVICE
import com.oneuibook.siren.next.desktop.shell.TAG_PAGE
import org.junit.Test

/** The app as it is: every screen in the windows the user has it in ([PcDrawRig]). */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class PcAuditTest : PcDrawRig() {
    private val list = BrowseItem("playlist", "p1", "spotify:playlist:p1", "드라이브할 때", "맨하탄", "https://i.scdn.co/image/c0", "https://i.scdn.co/image/c0")

    private fun over(x: Float, y: Float) = mouse(PointerEventType.Move, x * dp, y * dp)
    private fun wheel(notches: Int, x: Float = wDp / 2f, y: Float = hDp / 2f) = repeat(notches) { mouse(PointerEventType.Scroll, x * dp, y * dp, wheel = 1f); pic("_", 0.1f) }

    /** Every screen, one after the other, in the window that is open. */
    private fun walk(tag: String, dark: Boolean = false) {
        ui { app.browse.app.setTheme(if (dark) "dark" else "light") }
        val p = "${tag}_"
        ui { app.browse.select(Tab.HOME); app.shell.open(null) }
        pic(p + "01_home_idle", 3f)
        play()
        ui { app.shell.open(PanelTab.NOW) }
        pic(p + "02_home_playing", 3f)
        ui { app.browse.show(Tab.HOME, listOf(Route.Detail(list))) }
        pic(p + "03_playlist", 3f)
        find(TAG_PAGE).let { mouse(PointerEventType.Move, it.center.x, it.bottom - 90 * dp) }
        pic(p + "04_row", 0.6f)
        find(TAG_PAGE).let { click(it.center.x, it.bottom - 90 * dp, right = true) }
        pic(p + "05_menu", 0.8f)
        key(Key.Escape)
        wheel(6)
        ui { app.shell.open(PanelTab.LYRICS) }
        pic(p + "06_scrolled_lyrics", 3f)
        ui { app.shell.open(PanelTab.QUEUE) }
        pic(p + "07_queue", 2f)
        ui { app.shell.open(PanelTab.INFO) }
        pic(p + "08_info", 2f)
        ui { app.shell.open(PanelTab.NOW); app.browse.show(Tab.LIBRARY, listOf(ThisPc.route(app))) }
        pic(p + "09_this_pc", 2.5f)
        ui { app.browse.show(Tab.LIBRARY, emptyList()) }
        pic(p + "10_library", 2.5f)
        ui { app.browse.show(Tab.EXPLORE, emptyList()) }
        pic(p + "11_explore", 2.5f)
        ui { app.shell.search(); app.browse.select(Tab.SEARCH) }
        pic(p + "12_search_empty", 2f)
        ui { app.browse.search.type("va") }
        pic(p + "13_search", 3f)
        ui { app.browse.search.submit("vaundy") }
        pic(p + "13b_sent", 3f)
        ui { app.browse.search.kind = SearchKind.SONGS }
        pic(p + "13c_songs", 2f)
        ui { app.browse.search.kind = SearchKind.ALBUMS }
        pic(p + "13d_albums", 2f)
        ui { app.browse.closeSearch(); app.browse.show(Tab.LIBRARY, listOf(Route.Settings("main"))) }
        pic(p + "14_settings", 1.5f)
        ui { app.browse.show(Tab.HOME, emptyList()); app.shell.whole(true) }
        pic(p + "15_whole", 3f)
        ui { app.shell.wholeShow(PanelTab.QUEUE) }
        pic(p + "16_whole_queue", 1.5f)
        ui { app.shell.wholeShow(PanelTab.QUEUE) }
        pic(p + "17_whole_alone", 1.5f)
        ui { app.shell.wholeShow(PanelTab.LYRICS); app.shell.whole(false) }
        pic(p + "18_back", 1f)
        press(TAG_DEVICE)
        pic(p + "19_device", 1f)
        key(Key.Escape)
        pic(p + "_", 0.4f)
        press(TAG_ACCOUNT)
        pic(p + "20_account", 1f)
        key(Key.Escape)
        ui { newPlaylist(app) }
        pic(p + "21_dialog", 1f)
        key(Key.Escape)
    }

    /** The handheld: 1920×1080 at 150 %, and the notebook the user's picture came from: 1483×942 at 125 %. */
    @Test fun ally() { only("ally"); ready(); win(1280, 672, 1.5f); walk("ally") }
    @Test fun allyDark() { only("allydark"); ready(); win(1280, 672, 1.5f); walk("allydark", dark = true) }
    @Test fun book() { only("book"); ready(); win(1186, 754, 1.25f); walk("book") }
    @Test fun bookDark() { only("bookdark"); ready(); win(1186, 754, 1.25f); walk("bookdark", dark = true) }
    /** A 2560×1440 monitor at 100 %, the window whole. */
    @Test fun big() { only("big"); ready(); win(2560, 1360, 1f); walk("big") }
    /** Half of a screen, and the smallest window. */
    @Test fun half() { only("half"); ready(); win(960, 700, 1.25f); walk("half") }
    @Test fun small() { only("small"); ready(); win(720, 480, 1.25f); walk("small") }
}
