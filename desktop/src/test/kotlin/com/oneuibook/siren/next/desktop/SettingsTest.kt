package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.sourceName
import com.oneuibook.siren.next.desktop.design.TAG_SWITCH
import com.oneuibook.siren.next.desktop.screens.settings.LosslessHint
import com.oneuibook.siren.next.desktop.screens.settings.Part
import com.oneuibook.siren.next.desktop.screens.settings.TAG_SETTINGS_PART
import com.oneuibook.siren.next.desktop.screens.settings.found
import com.oneuibook.siren.next.desktop.screens.settings.settingsOf
import com.oneuibook.siren.next.desktop.design.TAG_MENU
import com.oneuibook.siren.next.playback.PlayOrder
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.YtmFallback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.EventQueue

/** The settings in two panes (docs/PC_FOUNDATION_PLAN.md 4.7). */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class SettingsTest : PcWindowRig() {
    private fun open(page: String) = EventQueue.invokeAndWait { app.browse.open(Route.Settings(page)) }

    private fun pick(p: Part) = findAll(TAG_SETTINGS_PART)[p.ordinal].center.let { click(it.x, it.y) }

    @Test fun `every page the shared screens ask for has its part, and every part its settings`() {
        for ((page, part) in listOf("main" to Part.ACCOUNTS, "guide" to Part.ACCOUNTS, "ytm_account" to Part.ACCOUNTS, "net" to Part.FOLDERS, "look_home" to Part.HOME, "soloist" to Part.SOUND, "about" to Part.ABOUT, "never_heard_of" to Part.ACCOUNTS))
            assertEquals(page, part, Part.of(page))
        assertEquals(Part.entries.toSet(), settingsOf(app, false).filterValues { g -> g.any { it.all.isNotEmpty() } }.keys)
    }

    @Test fun `the search looks in names and in what is said of them, over all parts`() {
        val all = settingsOf(app, false)
        fun of(q: String) = found(all, q, app::getString).mapValues { (_, g) -> g.flatMap { it.all.toList() }.map { app.getString(it.name) } }
        assertEquals(mapOf(Part.WINDOW to listOf(app.getString(R.string.pc_close_to_tray))), of(app.getString(R.string.pc_close_to_tray)))
        assertEquals(setOf(Part.WINDOW), of(app.getString(R.string.pc_close_to_tray_note).take(12)).keys)
        // (a part's own name brings all that is in it)
        assertEquals(all.getValue(Part.LYRICS).sumOf { it.all.size }, of(app.getString(Part.LYRICS.title))[Part.LYRICS]!!.size)
        assertEquals(emptyMap<Part, Any>(), of("qwertz"))
    }

    @Test fun `a part is picked at the left, a switch is set, and the search finds it`() {
        open("main")
        shot("set_accounts", 0.8f)
        assertEquals(Part.entries.size, findAll(TAG_SETTINGS_PART).size)
        for (p in Part.entries) { pick(p); assertTrue(p.name, colours(shot("set_${p.name.lowercase()}", 0.7f)) > 15) }
        pick(Part.PLAYBACK)
        shot("set_playback", 0.7f)
        val order = PlayOrder.of(app.browse.prefs)
        press(words = app.getString(R.string.nav_move_down) + ": " + app.getString(sourceName(order[0])))
        shot("set_moved", 0.7f)
        assertEquals(listOf(order[1], order[0]) + order.drop(2), PlayOrder.of(app.browse.prefs))
        find(TAG_SWITCH, app.getString(R.string.fallback_mode)).center.let { click(it.x, it.y) }
        assertFalse(app.browse.prefs.getBoolean(YtmFallback.PREF, true))
        key(Key.Escape)
        shot("set_left", 0.6f)
        assertTrue(app.browse.stack().isEmpty())
    }

    @Test fun `where there is no room for both panes the parts are a menu`() {
        EventQueue.invokeAndWait { scene.close(); scene = window(720, 480) }
        open("appearance")
        shot("set_small", 0.8f)
        assertTrue(findAll(TAG_SETTINGS_PART).isEmpty())
        press(words = app.getString(Part.LOOK.title))
        shot("set_small_menu", 0.8f)
        assertTrue(findAll(TAG_MENU).isNotEmpty())
    }

    @Test fun `the way to lossless is shown again after two songs in a row that came in less, and never once one came`() {
        val h = LosslessHint(app.prefs)
        h.heard("spotify:track:a", null); h.heard("spotify:track:a", false); h.heard("spotify:track:a", false)
        assertFalse("one song only", h.due)
        h.heard("spotify:track:b", false)
        assertTrue(h.due)
        h.heard("spotify:track:c", true)
        assertFalse(h.due)
        LosslessHint(app.prefs).run { heard("spotify:track:a", false); heard("spotify:track:b", false); assertFalse("kept over the app's ends", due) }
    }
}
