package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventType
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.shell.TAG_BAR
import com.oneuibook.siren.next.desktop.shell.TAG_WHOLE_ROW
import com.oneuibook.siren.next.desktop.shell.TAG_DEVICE
import com.oneuibook.siren.next.desktop.shell.TAG_MINI_BUTTON
import com.oneuibook.siren.next.desktop.shell.TAG_PANEL
import com.oneuibook.siren.next.desktop.shell.TAG_TOP
import com.oneuibook.siren.next.settings.Fonts
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.EventQueue

/** Where the play bar's parts stand (user 12-28 "왜 가운데로 버튼이 갔냐고", "flac 옆에 24bit 44.1이런거까지 나오게", "cider 참고할것", "난 재생바가 아래인게 더 좋아"). */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class PlayBarTest : PcWindowRig() {
    private val lossless = Quality("FLAC", 0, 24, 44.1f)
    private val phone = OutputDevice("b", "승원의 Z Fold6", OutputDevice.Kind.SIREN)

    private fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)
    private fun size(w: Int, h: Int = 700) = ui { scene.close(); scene = window(w, h) }
    private fun plays(q: Quality?, out: OutputDevice, title: String = "まぶた", id: String = "x") = ui {
        Quality.ofSpotify = { q }
        app.store.update { it.copy(track = Track(TrackId.of(Source.SPOTIFY, id), title, "Vaundy", "replica", 257_000), fileQuality = q, output = out) }
    }
    private fun inBar(name: Int): Rect = findAll(words = app.getString(name)).first { find(TAG_BAR).contains(it.center) }
    private fun apart(what: String) {
        val all = parts(TAG_BAR)
        for ((i, a) in all.withIndex()) for (b in all.drop(i + 1)) a.second.intersect(b.second).let { x -> assertFalse("$what: $a over $b", x.width > 1f && x.height > 1f) }
    }

    @Test fun `the figures are whole in every window, whatever device plays, and nothing lies over another`() {
        for (out in listOf(phone, OutputDevice.THIS_PHONE, phone.copy(name = "승원의 갤럭시 북4 프로 360 (거실)"))) {
            plays(lossless, out)
            for (w in listOf(1920, 1536, 1280, 1186, 1024, 1023, 960, 853, 760, 759, 720)) {
                size(w)
                shot("bar_${out.name.length}_$w", 0.6f)
                val what = "$w ${out.name}"
                val said = parts(TAG_BAR).first { it.first.startsWith("FLAC") }
                assertEquals(what, "FLAC 24bit/44.1kHz", said.first)
                apart(what)
                // (under its song's name, left of everything in the middle)
                assertTrue(what, said.second.top >= parts(TAG_BAR).first { it.first == "Vaundy" }.second.bottom - 1f)
                val seek = inBar(R.string.pc_seek); val play = inBar(R.string.play)
                assertTrue("$what: ${said.second} $seek", said.second.right < seek.left)
                // (the buttons over the time, both in the window's middle; where it plays, how loud and the two windows at the right)
                assertTrue("$what: $seek $play", play.bottom <= seek.top + 1f)
                assertEquals(what, w / 2f, play.center.x, 1f)
                assertTrue(what, find(TAG_DEVICE).left > inBar(R.string.pc_repeat).right - 1f)
                assertTrue(what, inBar(R.string.pc_volume).left > find(TAG_DEVICE).right && find(TAG_MINI_BUTTON).right <= inBar(R.string.pc_whole).left + 1f)
                assertTrue(what, find(TAG_BAR).let { b -> parts(TAG_BAR).all { it.second.top >= b.top && it.second.bottom <= b.bottom } })
            }
        }
    }

    @Test fun `in the notebook's window the time's line is no shorter than it was before the small window's button`() {
        plays(lossless, phone)
        size(1186, 754)
        shot("bar_notebook", 1f)
        // (the line alone was 210 then, and 146 after it)
        assertTrue("${inBar(R.string.pc_seek)}", inBar(R.string.pc_seek).width >= 260f)
        plays(lossless, OutputDevice.THIS_PHONE)
        shot("bar_notebook_here", 1f)
        assertTrue("${inBar(R.string.pc_seek)}", inBar(R.string.pc_seek).width >= 320f)
    }

    @Test fun `on a handheld the time's line is long, and the device its picture alone, which says its name and opens the list`() {
        for (out in listOf(phone, OutputDevice.THIS_PHONE, phone.copy(name = "승원의 갤럭시 북4 프로 360 (거실)"))) for (title in listOf("まぶた", "아주 긴 제목의 노래 ".repeat(8))) {
            plays(lossless, out, title)
            size(853, 480)
            shot("bar_ally_${out.name.length}_${title.length}", 0.6f)
            // (173 before 12-28 with the times' end under the device's button, and 100 for a moment that day)
            assertTrue("${out.name} $title: ${inBar(R.string.pc_seek)}", inBar(R.string.pc_seek).width >= 250f)
            assertTrue(parts(TAG_BAR).any { it.first == "FLAC 24bit/44.1kHz" })
            apart("${out.name} $title")
            assertTrue("${find(TAG_DEVICE)}", find(TAG_DEVICE).width < 60f)
        }
        plays(lossless, phone)
        shot("bar_ally", 0.4f)
        val at = find(TAG_DEVICE)
        assertTrue(findAll(words = phone.name).any { at.contains(it.center) })
        mouse(PointerEventType.Move, at.center.x, at.center.y)
        shot("bar_ally_tip", 2f)
        assertTrue("its name over it", findAll(words = phone.name).any { it.bottom <= at.top })
        click(at.center.x, at.center.y)
        shot("bar_ally_menu", 0.6f)
        assertTrue(menus.open)
        ui { menus.dismiss() }
        // (in the notebook's window it is written out)
        size(1186, 754)
        shot("bar_ally_not", 0.6f)
        assertTrue("${find(TAG_DEVICE)}", find(TAG_DEVICE).width > 120f)
    }

    @Test fun `with the largest letters too`() {
        try {
            for (w in listOf(1920, 1186, 853, 720)) {
                ui { Fonts.setScale(app.prefs, Fonts.SCALE_MAX) }
                plays(lossless, phone, "아주 긴 제목의 노래 ".repeat(8))
                size(w)
                shot("bar_letters_$w", 0.6f)
                assertTrue("$w: ${parts(TAG_BAR)}", parts(TAG_BAR).any { it.first == "FLAC 24bit/44.1kHz" })
                apart("$w")
                find(TAG_BAR).let { b -> for (x in parts(TAG_BAR)) assertTrue("$w: $x", x.second.top >= b.top && x.second.bottom <= b.bottom) }
            }
        } finally { ui { Fonts.setScale(app.prefs, 100) } }
    }

    @Test fun `the row over the whole window has the figures too, whatever device plays`() {
        for (out in listOf(phone, OutputDevice.THIS_PHONE, phone.copy(name = "승원의 갤럭시 북4 프로 360 (거실)"))) {
            plays(lossless, out)
            ui { app.shell.whole(true) }
            for ((w, h) in listOf(1920 to 1028, 1536 to 816, 1280 to 720, 1186 to 754, 1024 to 640, 853 to 480, 720 to 480)) {
                size(w, h)
                shot("card_${out.name.length}_$w", 0.8f)
                val what = "$w ${out.name}"
                val card = find(TAG_WHOLE_ROW); val all = parts(TAG_WHOLE_ROW)
                val said = all.filter { "FLAC" in it.first }
                assertEquals(what, listOf("FLAC 24bit/44.1kHz"), said.map { it.first })
                assertTrue("$what: $all", all.all { it.second.left >= card.left && it.second.right <= card.right && it.second.top >= card.top && it.second.bottom <= card.bottom })
                for ((i, a) in all.withIndex()) for (b in all.drop(i + 1)) a.second.intersect(b.second).let { x -> assertFalse("$what: $a over $b", x.width > 1f && x.height > 1f) }
            }
            ui { app.shell.whole(false) }
        }
    }

    @Test fun `the title stays where it is while the next song's quality is on its way, and has the middle where none is known`() {
        plays(lossless, phone)
        shot("bar_known", 0.6f)
        fun title(t: String) = parts(TAG_BAR).first { it.first == t }.second.top
        val at = title("まぶた")
        plays(null, phone, "踊り子", "y")
        shot("bar_waits", 0.3f)
        assertEquals(at, title("踊り子"), 0.5f)
        assertTrue(parts(TAG_BAR).none { "FLAC" in it.first })
        Thread.sleep(4200)
        shot("bar_none", 0.5f)
        assertTrue("${title("踊り子")} $at", title("踊り子") > at + 4f)
    }

    @Test fun `the lyrics and the queue are at the window's upper right, in every window`() {
        plays(lossless, phone)
        for (w in listOf(1920, 1186, 853, 720)) {
            ui { app.shell.open(null) }
            size(w)
            shot("bar_tabs_$w", 0.5f)
            val top = find(TAG_TOP)
            for ((name, tab) in listOf(R.string.set_lyrics to PanelTab.LYRICS, R.string.pc_queue to PanelTab.QUEUE)) {
                fun button() = findAll(words = app.getString(name)).filter { top.contains(it.center) }.also { assertEquals("$w $name", 1, it.size) }.single()
                assertTrue("$w: ${button()}", button().left > w * 0.6f)
                assertTrue(findAll(words = app.getString(name)).none { find(TAG_BAR).contains(it.center) })
                button().center.let { click(it.x, it.y) }
                shot("bar_tabs_${w}_$tab", 0.5f)
                assertEquals(tab, app.shell.panel)
                assertTrue(findAll(TAG_PANEL).isNotEmpty())
                button().center.let { click(it.x, it.y) }
                shot("bar_tabs_$w", 0.5f)
                assertEquals(PanelTab.NOW, app.shell.panel)
            }
        }
    }
}
