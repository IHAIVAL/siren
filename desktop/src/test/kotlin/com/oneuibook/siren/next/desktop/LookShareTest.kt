package com.oneuibook.siren.next.desktop

import android.content.FilePreferences
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.browse.HomePrefs
import com.oneuibook.siren.next.browse.UnifiedHome
import com.oneuibook.siren.next.browse.UnifiedRow
import com.oneuibook.siren.next.layout.StripShow
import com.oneuibook.siren.next.look.CoverLook
import com.oneuibook.siren.next.settings.AppPrefs
import com.oneuibook.siren.next.settings.Fonts
import com.oneuibook.siren.next.settings.Ground
import com.oneuibook.siren.next.settings.LookKeys
import com.oneuibook.siren.next.settings.LookShare
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.settings.SettingsBackup
import com.oneuibook.siren.next.ui.ArtChange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What one device keeps of how it looks, for the others ([LookShare]); what they do with it is the core's (siren-link/tests/share.rs). */
class LookShareTest {
    private inner class Device {
        val prefs = FilePreferences(null)
        var now = 1_800_000_000_000L
        val came = ArrayList<String>()
        val told = ArrayList<Pair<List<String>, Boolean>>()
        val looks = LookShare(prefs, { now }) { came += it }.also { it.told = { k, ask -> told += k to ask } }
    }

    /** All [of] has goes to [to], as over the link. */
    private fun give(of: Device, to: Device) = of.looks.keys().forEach { k -> of.looks.of(k)!!.let { (at, v) -> assertTrue("$k = $v", to.looks.put(k, v, at)) } }

    @Test fun `off at first, nothing is told and nothing taken`() {
        val d = Device()
        AppPrefs(d.prefs).setTheme("dark")
        assertFalse(d.looks.on)
        assertTrue(d.told.isEmpty() && d.looks.keys().isEmpty() && d.looks.of(AppPrefs.THEME) == null)
        assertFalse(d.looks.put(AppPrefs.THEME, "light", d.now + 5))
        assertEquals("dark", d.prefs.getString(AppPrefs.THEME, null))
        // (when it was set is known all the same)
        d.looks.setOn(true)
        assertEquals(d.now to "dark", d.looks.of(AppPrefs.THEME))
        assertEquals(listOf(listOf(AppPrefs.THEME) to true), d.told)
    }

    @Test fun `every value a setting can have gets across as it is`() {
        val a = Device(); val b = Device()
        a.looks.setOn(true); b.looks.setOn(true)
        val app = AppPrefs(a.prefs)
        val home = HomePrefs(a.prefs)
        app.setRgb(0xFF7AFF)
        for (k in LookKeys.ALL) if (k.value == LookKeys.Kind.SWITCH) a.prefs.edit().putBoolean(k.key, false).apply()
        home.setOrder(HomePrefs.FIRST.reversed())
        // (what was set before all of home's rows could be moved goes with it)
        a.prefs.edit().putString(HomePrefs.OLD_ORDER, HomePrefs.USER_ROWS.reversed().joinToString(",")).apply()
        a.prefs.edit().putString(UnifiedHome.ORDER, UnifiedRow.entries.reversed().joinToString(",") { it.id }).apply()
        val each: List<() -> Unit> = AppPrefs.THEMES.map { { app.setTheme(it) } } + AppPrefs.KEYS.map { { app.setAccent(it) } } +
            StripShow.entries.map { { Looks.setStrip(a.prefs, it) } } + CoverLook.entries.map { { Looks.setCoverLook(a.prefs, it) } } + CanvasStore.Mode.entries.map { { Looks.setCanvas(a.prefs, it) } } +
            ArtChange.AUTO.map { { Looks.setArtChange(a.prefs, false, it) } } + ArtChange.BUTTON.map { { Looks.setArtChange(a.prefs, true, it) } } +
            Ground.entries.map { { Ground.set(a.prefs, it) } } + { Ground.setStrength(a.prefs, 40) } + { Looks.setArtChangePool(a.prefs, ArtChange.Style.ZOOM, false) } +
            Fonts.Weight.entries.map { { Fonts.setWeight(a.prefs, it) } } + Fonts.Caption.entries.map { { Fonts.setCaption(a.prefs, it) } }
        for (set in each) { set(); give(a, b) }
        assertEquals("all of them are set by now", LookKeys.ALL.keys, a.looks.keys().toSet())
        for (k in LookKeys.ALL.keys) assertEquals(k, a.prefs.all[k], b.prefs.all[k])
        // what came is not said back as the user's own
        assertTrue(b.told.none { !it.second })
        Fonts.setWeight(a.prefs, Fonts.Weight.BOLD); Fonts.setCaption(a.prefs, Fonts.Caption.NORMAL)
    }

    @Test fun `what is no such setting, or nothing it can be, is not taken`() {
        val d = Device().also { it.looks.setOn(true) }
        for ((k, v) in listOf("client_id" to "abc", "link_on" to "true", "nav_tabs" to "home", Ground.OLD to "false", Ground.STRENGTH to "much", LookShare.PREF to "false", Looks.WAVE to "maybe", AppPrefs.ACCENT_RGB to "red", AppPrefs.THEME to "enc:AbC="))
            assertFalse("$k = $v", d.looks.put(k, v, d.now))
        assertTrue(d.came.isEmpty() && d.looks.keys().isEmpty() && d.prefs.all.keys == setOf(LookShare.PREF, LookShare.TIMES))
    }

    @Test fun `a setting put back to what it was at first is put back there too`() {
        val a = Device(); val b = Device()
        a.looks.setOn(true); b.looks.setOn(true)
        a.prefs.edit().putString(UnifiedHome.ORDER, "liked,recent").apply()
        give(a, b)
        a.now += 1000
        a.prefs.edit().remove(UnifiedHome.ORDER).apply()
        assertEquals(a.now to null, a.looks.of(UnifiedHome.ORDER))
        give(a, b)
        assertFalse(b.prefs.contains(UnifiedHome.ORDER))
        assertEquals(listOf(UnifiedHome.ORDER, UnifiedHome.ORDER), b.came)
    }

    @Test fun `a look set here after one from a clock that runs ahead is the last`() {
        val a = Device(); val b = Device().also { it.now += 86_400_000 }
        a.looks.setOn(true); b.looks.setOn(true)
        AppPrefs(b.prefs).setTheme("dark")
        give(b, a)
        a.now += 1000
        AppPrefs(a.prefs).setTheme("light")
        val (mine, theirs) = a.looks.of(AppPrefs.THEME)!! to b.looks.of(AppPrefs.THEME)!!
        assertTrue("$mine $theirs", mine.first > theirs.first && mine.second == "light")
    }

    @Test fun `of what was set before anyone wrote down when, the device switched on first has the say, and any change since has more`() {
        fun before(theme: String) = FilePreferences(null).also { AppPrefs(it).setTheme(theme) }
        val (p, q) = before("dark") to before("light")
        val first = LookShare(p, { 1_800_000_000_000 }) {}.also { it.setOn(true) }
        val second = LookShare(q, { 1_800_000_060_000 }) {}.also { it.setOn(true) }
        val (one, two) = first.of(AppPrefs.THEME)!! to second.of(AppPrefs.THEME)!!
        assertTrue("$one $two", one.first > two.first && two.first > 0 && one.first < 1_700_000_000_000)
        // kept over a start
        assertEquals(one, LookShare(p) {}.of(AppPrefs.THEME))
    }

    @Test fun `neither the switch nor the times are in a backup`() {
        val d = Device().also { it.looks.setOn(true); AppPrefs(it.prefs).setTheme("dark") }
        val kept = SettingsBackup(d.prefs, null).export().getJSONObject("prefs")
        assertTrue(kept.has(AppPrefs.THEME))
        assertFalse(kept.has(LookShare.PREF) || kept.has(LookShare.TIMES))
        assertNull(kept.opt("look_times"))
    }
}
