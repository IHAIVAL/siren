package com.oneuibook.siren.next.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.settings.PcSettings
import com.oneuibook.siren.next.ui.MenuEntry
import kotlinx.coroutines.runBlocking
import org.junit.Test

/**
 * The proposal of 12-24 ("PC판 제대로", docs/PC_REBUILD_PLAN.md) drawn with the app's own parts ([PcDrawRig]): what each screen
 * should become, beside what it is.
 */
@OptIn(ExperimentalComposeUiApi::class)
class PcProposalTest : PcDrawRig() {
    /** Where the mouse's arrow is drawn (dp in the window under its title bar); null: nowhere. */
    private var mouse by mutableStateOf<Offset?>(null)

    /** The app in its window, Windows' title bar over it: white as it is, or in the app's colour (W1). [over] is drawn on the app. */
    private fun framed(w: Int, h: Int, scale: Float, themed: Boolean, dark: Boolean = false, over: @Composable BoxScope.() -> Unit = {}) = win(w, h + TITLE_BAR, scale) {
        val look = Look(dark)
        Column(Modifier.fillMaxSize()) {
            if (themed) WinTitleBar(look.bg, look.text, look.accent) else WinTitleBar(Color.White, Color.Black, look.accent)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                PcShell(app, screen = w.toFloat() to h.toFloat(), given = motion)
                over()
            }
        }
    }

    private fun protoData() = ui {
        val added = listOf("오늘", "어제", "3일 전", "3일 전", "지난주", "12월 9일", "12월 2일", "11월 28일", "11월 11일", "10월 30일")
        val all = albums.flatMapIndexed { i, a -> a.third.take(3).map { t -> Triple(t, a, i) } }.toMutableList()
        all[3] = Triple("カーニバル", albums[3], 3)
        Proto.songs = all.take(16).mapIndexed { k, (t, a, i) -> ProtoSong(t, a.first, a.second, "https://i.scdn.co/image/c$i", added[k % added.size], 181000L + k * 13700, k % 4 != 2) }
        Proto.title = "드라이브할 때"
        Proto.cover = "https://i.scdn.co/image/c0"
        PcSettings.page = { _, page, padding, root -> if (page.startsWith("proto_")) ProtoPage(page, padding) else PcSettingsPage(app, page, padding, root) }
    }

    private val songMenu get() = listOf(MenuEntry("재생", BIcon.PLAY_SMALL), MenuEntry("다음에 재생", BIcon.PLAYLIST_GO), MenuEntry("대기열에 추가", BIcon.QUEUE), MenuEntry("플레이리스트에 추가", BIcon.PLUS),
        MenuEntry("앨범으로 이동", BIcon.ALBUM), MenuEntry("아티스트로 이동", BIcon.ARTIST))

    /**
     * The player's pane at the width the plan gives it (R3: as wide as leaves the cover whole over the plateau, not a third of the
     * window). Until R3 is built this needs SplitShare.snaps to give no lines when the property below is set: the pictures of
     * 12-24 were drawn with that one line changed and not committed. Without it the pane stays a third.
     */
    private fun pane(w: Int, h: Int, on: Boolean) = ui {
        if (on) System.setProperty("siren.draw.freeSplit", "1") else System.clearProperty("siren.draw.freeSplit")
        val e = app.getSharedPreferences("siren", 0).edit()
        // (the key is the window's width in whole dp as the scene has it: 1707 at 150 % is 1706.67)
        for (k in listOf(w, w - 1)) if (on) e.putFloat("split_share_$k", (h - 300f).coerceIn(320f, 480f) / (w - 4f)) else e.remove("split_share_$k")
        e.apply()
    }

    /**
     * The lyrics page's controls gone, as they are 3 s after the last touch while a song plays (PlayerScreen's ControlsClock).
     * Set by hand: the cloud has no sound, so the rig's song never starts, and a song that stands keeps them.
     */
    private fun controlsGone() = ui { runBlocking { motion.controls.snapTo(0f) } }

    /** One window: the pages as they are and as the plan has them. */
    private fun pages(tag: String, w: Int, h: Int, scale: Float, dark: Boolean = false) {
        protoData()
        ui { app.layout.choose(2); app.browse.app.setTheme(if (dark) "dark" else "light"); Proto.touch = false; Proto.hover = -1; Proto.picked = emptySet(); Proto.playing = -1 }
        pane(w, h, false)
        framed(w, h, scale, themed = false, dark = dark)
        play()
        pic("${tag}_home_before", 3f)
        ui { app.browse.select(Tab.HOME); app.browse.open(Route.Detail(BrowseItem("playlist", "p1", "spotify:playlist:p1", "드라이브할 때", "맨하탄", "https://i.scdn.co/image/c0", "https://i.scdn.co/image/c0"))) }
        pic("${tag}_playlist_before", 3f)
        ui { app.browse.back(); app.browse.open(Route.Settings("main")); app.browse.open(Route.Settings("playback")) }
        pic("${tag}_settings_before", 2f)
        ui { app.browse.back(); app.browse.back(); motion.toggleLyrics() }
        pic("${tag}_lyrics_before", 3f)
        ui { motion.toggleLyrics() }
        pic("${tag}_x0", 1.5f)
        // the plan's
        pane(w, h, true)
        val at = Offset(if (w > 1500) 520f else 470f, if (w > 1500) 412f else 332f)
        framed(w, h, scale, themed = true, dark = dark) { if (Proto.hover >= 0) Pointer(at.x, at.y); mouse?.let { Pointer(it.x, it.y) } }
        ui { app.browse.select(Tab.HOME) }
        pic("${tag}_home_after", 3f)
        ui { app.browse.open(Route.Settings("proto_playlist")); Proto.playing = 3 }
        pic("${tag}_playlist_after", 3f)
        ui { Proto.hover = 1 }
        pic("${tag}_playlist_after_mouse", 1f)
        ui { Proto.picked = setOf(1); Proto.menus!!.pop(songMenu, anchor = Rect(Offset(at.x * scale, at.y * scale), Offset(at.x * scale, at.y * scale)), minWDp = 220f) }
        pic("${tag}_playlist_after_menu", 1.5f)
        ui { Proto.menus!!.dismiss(); Proto.hover = -1; Proto.picked = emptySet() }
        pic("${tag}_x1", 0.8f)
        ui { app.browse.back(); app.browse.open(Route.Settings("proto_settings")) }
        pic("${tag}_settings_after", 2f)
        // (the lyrics in the pane are the phone's lyrics page, PlayerLayout.oneColumn: while the song plays the plateau and
        // the buttons' row leave 3 s after the last touch and the lines have the pane to its foot, the buttons staying there)
        ui { app.browse.back(); motion.toggleLyrics() }
        pic("${tag}_x3", 1.5f)
        controlsGone()
        pic("${tag}_lyrics_after", 1.5f)
        // (a touch brings them back, and a song that stands keeps them. R3: the mouse moving in the pane counts as a touch;
        // today only a press does, so one is made on a line: with the controls gone it only brings them back)
        val px = Offset((w - 150f) * scale, (h * 0.37f + TITLE_BAR) * scale)
        ui { scene.sendPointerEvent(PointerEventType.Press, px, type = PointerType.Touch) }
        pic("${tag}_x4", 0.6f)
        ui { scene.sendPointerEvent(PointerEventType.Release, px, type = PointerType.Touch); mouse = Offset(w - 160f, h - 180f) }
        pic("${tag}_lyrics_after_mouse", 1.5f)
        ui { check(motion.controls.value == 1f) { "the lyrics page's controls stand at ${motion.controls.value}" }; mouse = null }
        ui { motion.toggleLyrics() }
        pic("${tag}_x2", 1.5f)
        ui { motion.openQueue() }
        pic("${tag}_queue_after", 2f)
        ui { androidx.activity.compose.BackStack.back() }
        pane(w, h, false)
    }

    @Test fun pagesAlly() { only("pages"); ready(); pages("ally", 1280, 640, 1.5f) }
    @Test fun pagesMid() { only("pagesmid"); ready(); pages("mid", 1707, 880, 1.5f) }
    @Test fun pagesAllyDark() { only("pagesdark"); ready(); pages("allydark", 1280, 640, 1.5f, dark = true) }
}
