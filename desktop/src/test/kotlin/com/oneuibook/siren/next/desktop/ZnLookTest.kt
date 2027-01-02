package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.pointer.PointerEventType
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.desktop.shell.PanelTab
import org.junit.Test

/** Pictures for the design renewal of 01-02. Never commit. */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class ZnLookTest : PcDrawRig() {
    private val list = BrowseItem("playlist", "p1", "spotify:playlist:p1", "드라이브할 때", "맨하탄", "https://i.scdn.co/image/c0", "https://i.scdn.co/image/c0")
    private val album = System.getenv("ZN_PLAY") ?: "LOOM"
    private var tag = System.getenv("ZN_TAG") ?: "now"
    private val want = (System.getenv("ZN_PICS") ?: "").split(',').filter { it.isNotEmpty() }
    private fun shot(name: String, seconds: Float, before: () -> Unit) { if (want.isEmpty() || want.any { name.startsWith(it) }) { before(); pic("${tag}_${name}", seconds) } }

    private fun walk(dark: Boolean) {
        com.oneuibook.siren.next.desktop.frame.Letters.put(false, listOf("Inter", "Noto Sans KR", "Noto Sans JP"))
        if (System.getenv("ZN") == "b") ui { com.oneuibook.siren.next.settings.Ground.set(app.prefs, com.oneuibook.siren.next.settings.Ground.NONE) }
        tag += if (dark) "_d" else "_l"
        ui { app.browse.app.setTheme(if (dark) "dark" else "light") }
        ui { app.browse.select(Tab.HOME); app.shell.open(null) }
        play(album, 1)
        pic("_", 2f)
        shot("1_home", 3f) { ui { app.shell.open(PanelTab.NOW) } }
        shot("2_playlist", 3f) { ui { app.shell.open(PanelTab.NOW); app.browse.show(Tab.HOME, listOf(Route.Detail(list))) } }
        shot("3_lyrics", 3f) { ui { app.browse.show(Tab.HOME, listOf(Route.Detail(list))); app.shell.open(PanelTab.LYRICS) } }
        shot("3q_queue", 3f) { ui { app.browse.show(Tab.HOME, emptyList()); app.shell.open(PanelTab.QUEUE) } }
        shot("4_search", 3f) { ui { app.shell.open(PanelTab.NOW); app.shell.search(); app.browse.select(Tab.SEARCH) }; pic("_", 1f); ui { app.browse.search.submit("vaundy") } }
        shot("5_search_empty", 2f) { ui { app.shell.open(PanelTab.NOW); app.shell.search(); app.browse.select(Tab.SEARCH) } }
        shot("6_settings", 2f) { ui { app.browse.closeSearch(); app.shell.open(null); app.browse.show(Tab.LIBRARY, listOf(Route.Settings("main"))) } }
        shot("6s_sound", 2.5f) { ui { app.browse.closeSearch(); app.shell.open(null); app.browse.show(Tab.LIBRARY, listOf(Route.Settings("sound"))) } }
        shot("7_library", 2.5f) { ui { app.browse.closeSearch(); app.shell.open(PanelTab.NOW); app.browse.show(Tab.LIBRARY, emptyList()) } }
        shot("8_explore", 2.5f) { ui { app.browse.closeSearch(); app.shell.open(PanelTab.NOW); app.browse.show(Tab.EXPLORE, emptyList()) } }
        System.getenv("FS_AT")?.toLongOrNull()?.let { at -> ui { app.play.seek(at) } }
        shot("9_whole", 3f) { ui { app.browse.closeSearch(); app.browse.show(Tab.HOME, emptyList()); app.shell.whole(true) } }
        shot("9x_whole_alone", 2f) { ui { app.browse.closeSearch(); app.browse.show(Tab.HOME, emptyList()); app.shell.whole(true); app.shell.wholeShow(PanelTab.LYRICS) } }
        ui { app.shell.wholeShow(PanelTab.LYRICS) }
        ui { app.shell.whole(false) }
        shot("f_folded", 3f) { ui { app.browse.closeSearch(); app.browse.show(Tab.HOME, emptyList()); app.shell.open(PanelTab.NOW); app.shell.fold(true) } }
        ui { app.shell.fold(false) }
        shot("a_home_closed", 3f) { ui { app.browse.closeSearch(); app.browse.show(Tab.HOME, emptyList()); app.shell.open(null) } }
        shot("c_home_down", 2f) { ui { app.browse.closeSearch(); app.browse.show(Tab.HOME, emptyList()); app.shell.open(null) }; pic("_", 2f); repeat(7) { mouse(PointerEventType.Scroll, wDp / 2f * dp, hDp / 2f * dp, wheel = 1f); pic("_", 0.1f) } }
        shot("d_home_down2", 2f) { repeat(8) { mouse(PointerEventType.Scroll, wDp / 2f * dp, hDp / 2f * dp, wheel = 1f); pic("_", 0.1f) } }
        shot("b_playlist_closed", 3f) { ui { app.shell.open(null); app.browse.show(Tab.HOME, listOf(Route.Detail(list))) } }
    }

    @Test fun book() { only("book"); tag += "_book"; ready(); win(1186, 754, 1.25f); walk(false) }
    @Test fun bookDark() { only("bookdark"); tag += "_book"; ready(); win(1186, 754, 1.25f); walk(true) }
    @Test fun ally() { only("ally"); tag += "_ally"; ready(); win(1280, 672, 1.5f); walk(false) }
    @Test fun allyDark() { only("allydark"); tag += "_ally"; ready(); win(1280, 672, 1.5f); walk(true) }
    @Test fun tab() { only("tab"); tag += "_tab"; ready(); win(1480, 924, 2f); walk(true) }
    @Test fun big() { only("big"); tag += "_big"; ready(); win(1920, 1032, 1f); walk(true) }
}
