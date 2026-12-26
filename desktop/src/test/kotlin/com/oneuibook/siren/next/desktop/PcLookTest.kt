package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventType
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.desktop.app.settingsRestored
import com.oneuibook.siren.next.desktop.design.TAG_SWITCH
import com.oneuibook.siren.next.desktop.design.Through
import com.oneuibook.siren.next.desktop.design.WindowGround
import com.oneuibook.siren.next.desktop.screens.settings.Part
import com.oneuibook.siren.next.desktop.screens.settings.found
import com.oneuibook.siren.next.desktop.screens.settings.settingsOf
import com.oneuibook.siren.next.desktop.shell.TAG_BAR
import com.oneuibook.siren.next.settings.AccentFit
import com.oneuibook.siren.next.settings.AppPrefs
import com.oneuibook.siren.next.settings.Ground
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.settings.SettingsBackup
import java.awt.EventQueue
import java.io.File
import kotlin.math.abs
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The phone's look switches in the PC's settings: a press is kept under the phone's key, and the window follows at once. */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class PcLookTest : PcWindowRig() {
    private fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)
    private fun open(page: String) { ui { app.browse.open(Route.Settings(page)) }; shot("look_$page", 0.8f) }
    private fun str(id: Int, vararg a: Any) = app.getString(id, *a)
    private val accent get() = app.painted!!.accent.toArgb()

    private fun until(what: String, there: () -> Boolean) {
        val end = System.nanoTime() + 20_000_000_000
        while (!there()) { check(System.nanoTime() < end) { what }; shot("look_wait", 0.1f) }
    }

    /** The settings' page is turned until [there] stands well inside of it. */
    private fun reach(there: () -> Rect?): Rect {
        repeat(40) {
            // (and at rest there: the page still goes on for a moment after the wheel, away from under the press)
            val at = there()?.takeIf { it.top > 90f && it.bottom < 600f }
            if (at != null) { shot("look_wait", 0.1f); if (there() == at) return at else return@repeat }
            mouse(PointerEventType.Move, 800f, 400f); mouse(PointerEventType.Scroll, 800f, 400f, wheel = 1f)
            shot("look_wait", 0.1f)
        }
        throw AssertionError("not on the page")
    }

    private fun turn(name: Int) { reach { findAll(TAG_SWITCH, str(name)).firstOrNull() }.center.let { click(it.x, it.y) }; shot("look_turned", 0.3f) }

    private fun play() {
        songs()
        val l = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }
        ui { app.play.playLocal(l, 0, l[0].albumKey, "Harbour") }
        until("nothing plays") { app.store.value.track?.title == l[0].title }
    }

    private fun kept(key: String) = app.prefs.getBoolean(key, false) to app.prefs.contains(key)

    @Test fun `a colour of the user's own is drawn along its three lines, and the app has it at once`() {
        open("appearance")
        assertTrue(findAll(words = "R").isEmpty())
        press(words = str(R.string.accent_custom))
        shot("look_custom", 0.4f)
        assertEquals("custom", app.prefs.getString(AppPrefs.ACCENT, ""))
        assertEquals(AppPrefs.ACCENT_RGB_DEFAULT, accent)
        val r = find(words = "R") { it.boundsInWindow.width > 100f }
        click(r.right - 1f, r.center.y)
        shot("look_custom_red", 0.4f)
        assertEquals(0xFFFF7AFF.toInt(), app.prefs.getInt(AppPrefs.ACCENT_RGB, 0))
        assertEquals("the window follows", 0xFFFF7AFF.toInt(), accent)
        val b = find(words = "B") { it.boundsInWindow.width > 100f }
        draw(b.right - 3f, b.center.y, b.center.y, finger = true, x1 = b.left + 1f)
        shot("look_custom_blue", 0.4f)
        assertEquals("the other parts stay as they were set", 0xFFFF7A00.toInt(), accent)
        assertTrue(findAll(words = str(R.string.pc_colour_code, "#FF7A00")).isNotEmpty())
    }

    @Test fun `Windows' colour is there where Windows says one, fitted to the theme, and follows it`() {
        // (a real Windows says one)
        app.askColour = { null }
        ui { app.lookAtColour() }
        open("appearance")
        assertTrue("none is known here", findAll(words = str(R.string.accent_dynamic)).isEmpty())
        app.askColour = { 0x0078D4 }
        ui { app.lookAtColour(); app.browse.app.setTheme("light") }
        shot("look_windows", 0.4f)
        press(words = str(R.string.accent_dynamic))
        shot("look_windows_on", 0.4f)
        assertEquals("dynamic", app.prefs.getString(AppPrefs.ACCENT, ""))
        assertEquals(AccentFit.fit(0xFF0078D4.toInt(), false), accent)
        ui { app.browse.app.setTheme("dark") }
        shot("look_windows_dark", 0.4f)
        assertEquals(AccentFit.fit(0xFF0078D4.toInt(), true), accent)
        app.askColour = { 0xE81123 }
        ui { app.lookAtColour() }
        shot("look_windows_other", 0.4f)
        assertEquals(AccentFit.fit(0xFFE81123.toInt(), true), accent)
        app.askColour = { null }
        ui { app.lookAtColour() }
        shot("look_windows_none", 0.4f)
        assertEquals("without one, Siren's own", AppPrefs.ACCENT_DEFAULT, accent)
    }

    private fun choose(name: Int) { reach { findAll(words = str(name)).firstOrNull() }.center.let { click(it.x, it.y) }; shot("look_chosen", 0.3f) }

    @Test fun `the cover behind the window goes and comes as it is picked`() {
        play()
        open("appearance")
        until("no ground") { app.shell.ground.covered }
        assertFalse("nothing is kept that was not picked", app.prefs.contains(Ground.PREF))
        for ((name, g) in listOf(R.string.ground_none to Ground.NONE, R.string.ground_picture to Ground.PICTURE, R.string.ground_colour to Ground.COLOUR)) {
            choose(name)
            assertEquals(g.key, app.prefs.getString(Ground.PREF, null))
            until("$g") { app.shell.ground.covered == (g == Ground.PICTURE) }
        }
    }

    @Test fun `its strength is seen while it is drawn along, kept at the end, and cannot be set without a ground`() {
        play()
        open("appearance")
        until("no ground") { app.shell.ground.shown != null }
        fun rail() = reach { findAll(words = str(R.string.ground_strength)).firstOrNull { it.height < 30f && it.width in 150f..260f } }
        val full = shot("look_strength_100", 0.3f).getColor(700, 3)
        val r = rail()
        click(r.left + r.width / 2, r.center.y)
        assertEquals(50, Ground.strength)
        assertEquals(50, app.prefs.getInt(Ground.STRENGTH, -1))
        val half = shot("look_strength_50", 0.3f).getColor(700, 3)
        click(r.left + 1f, r.center.y)
        val nothing = shot("look_strength_0", 0.3f).getColor(700, 3)
        val plain = WindowGround.plain(app.painted!!.dark, Through.NOTHING).toArgb()
        for (c in listOf(0, 8, 16)) {
            fun of(v: Int) = v shr c and 255
            assertEquals("nothing of it is left", of(plain), of(nothing))
            assertTrue("%08x %08x %08x".format(full, half, plain), abs(of(half) - (of(full) + of(plain)) / 2f) <= 1.5f)
        }
        choose(R.string.ground_none)
        click(r.right - 1f, r.center.y)
        assertEquals("it cannot be moved now", 0, Ground.strength)
    }

    @Test fun `the bar shows the whole length until the user wants what is left`() {
        play()
        fun ends() = parts(TAG_BAR).map { it.first }.filter { Regex("-?\\d+:\\d\\d").matches(it) }
        open("appearance")
        assertTrue("as it always was on the PC: ${ends()}", Looks.showTotal && ends().none { it.startsWith("-") })
        turn(R.string.show_total)
        assertEquals(false to true, kept(Looks.SHOW_TOTAL))
        assertEquals("${ends()}", 1, ends().count { it.startsWith("-") })
        turn(R.string.show_total)
        assertTrue("${ends()}", ends().size == 2 && ends().none { it.startsWith("-") })
    }

    @Test fun `the other switches turn what the pages and the player read`() {
        open("appearance")
        turn(R.string.motion_over_canvas)
        assertTrue(Looks.motionFirst); assertEquals(true to true, kept(Looks.MOTION_FIRST))
        open("look_home")
        turn(R.string.shelf_titles_below)
        assertFalse(Looks.titlesBelow); assertEquals(false to true, kept(Looks.TITLES_BELOW))
        turn(R.string.artist_apple_look)
        assertFalse(Looks.appleArtist); assertEquals(false to true, kept(Looks.APPLE_ARTIST))
    }

    @Test fun `a phone's backup sets them all, and the settings show it`() {
        play()
        app.askColour = { 0x0078D4 }
        ui { app.lookAtColour(); app.browse.app.setTheme("light") }
        until("no ground") { app.shell.ground.covered }
        val f = File(dir, "phone.json").apply {
            writeText(JSONObject().put("format", SettingsBackup.FORMAT).put("version", 1).put("prefs", JSONObject().apply {
                fun put(k: String, t: String, v: Any) = put(k, JSONObject().put("t", t).put("v", v))
                put(AppPrefs.ACCENT, "s", "dynamic"); put(AppPrefs.ACCENT_RGB, "i", 0xFF102030.toInt())
                put(Looks.SHOW_TOTAL, "b", false); put(Ground.PREF, "s", "none"); put(Ground.STRENGTH, "i", 40); put(Looks.MOTION_FIRST, "b", true)
            }).toString())
        }
        f.inputStream().use { SettingsBackup(app.prefs, File(app.cacheDir, "lyrics"), app.filesDir).readFrom(it) }
        ui { app.settingsRestored(); app.browse.open(Route.Settings("appearance")) }
        shot("look_restored", 0.8f)
        assertEquals("the phone's system colour is Windows' here", AccentFit.fit(0xFF0078D4.toInt(), false), accent)
        assertFalse(Looks.showTotal); assertTrue(Looks.motionFirst); assertEquals(Ground.NONE to 40, Ground.now to Ground.strength)
        until("the cover stays behind the window") { !app.shell.ground.covered }
        ui { app.browse.app.setAccent("custom") }
        shot("look_restored_own", 0.4f)
        assertEquals(0xFF102030.toInt(), accent)
    }

    @Test fun `the search finds them by the phone's words`() {
        val all = settingsOf(app, false)
        for ((name, part) in listOf(R.string.accent_custom to Part.LOOK, R.string.accent_dynamic to Part.LOOK, R.string.ground to Part.LOOK, R.string.ground_strength to Part.LOOK, R.string.show_total to Part.LOOK, R.string.motion_over_canvas to Part.LOOK,
            R.string.shelf_titles_below to Part.HOME, R.string.artist_apple_look to Part.HOME)) assertTrue(str(name), part in found(all, str(name), app::getString))
        for (word in listOf("바탕", "배경", "커버", "유리")) assertTrue(word, found(all, word, app::getString)[Part.LOOK].orEmpty().any { g -> g.all.any { it.name == R.string.ground } })
    }
}
