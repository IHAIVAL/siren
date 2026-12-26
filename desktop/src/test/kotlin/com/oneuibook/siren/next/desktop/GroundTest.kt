package com.oneuibook.siren.next.desktop

import android.content.FilePreferences
import com.oneuibook.siren.next.settings.Ground
import com.oneuibook.siren.next.settings.LookKeys
import com.oneuibook.siren.next.settings.LookShare
import com.oneuibook.siren.next.settings.SettingsBackup
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What lies behind the pages ([Ground]): what it was before there was a choice stays, on either kind of device, and in a backup. */
class GroundTest {
    private val was = Ground.atFirst
    @After fun back() { Ground.atFirst = was; Ground.load(FilePreferences(null)) }

    private fun prefs(old: Boolean? = null) = FilePreferences(null).also { p -> if (old != null) p.edit().putBoolean(Ground.OLD, old).apply() }
    private fun backup(vararg of: Pair<String, Any>) = JSONObject().put("format", SettingsBackup.FORMAT).put("version", 1).put("prefs", JSONObject().apply {
        for ((k, v) in of) put(k, JSONObject().put("t", when (v) { is Boolean -> "b"; is Int -> "i"; else -> "s" }).put("v", v))
    })

    @Test fun `nobody's pages change with the update, and nothing is written for whoever picked nothing`() {
        for (kind in listOf(Ground.COLOUR, Ground.PICTURE)) for (old in listOf(null, true, false)) {
            Ground.atFirst = kind
            val p = prefs(old)
            Ground.load(p)
            assertEquals("$kind $old", if (old == false) Ground.NONE else kind, Ground.now)
            assertEquals("$kind $old", Ground.FULL, Ground.strength)
            assertEquals("$kind $old", if (old == false) mapOf(Ground.PREF to "none") else emptyMap<String, Any?>(), p.all)
            // (and it is done once: what is picked then is not undone)
            Ground.set(p, Ground.PICTURE)
            Ground.load(p)
            assertEquals(Ground.PICTURE, Ground.now)
        }
    }

    @Test fun `a word it does not know is as if none were picked, and a strength out of its bounds is within them`() {
        val p = prefs()
        p.edit().putString(Ground.PREF, "stars").putInt(Ground.STRENGTH, 400).apply()
        Ground.load(p)
        assertEquals(Ground.atFirst to 100, Ground.now to Ground.strength)
    }

    @Test fun `a backup made before, on the phone or the PC, brings what was seen there on this kind of device`() {
        for (kind in listOf(Ground.COLOUR, Ground.PICTURE)) for (old in listOf(true, false)) for (picked in listOf(null, Ground.NONE, Ground.PICTURE)) {
            Ground.atFirst = kind
            val p = prefs()
            if (picked != null) Ground.set(p, picked)
            assertEquals(1, SettingsBackup(p, null).import(backup(Ground.OLD to old)))
            assertFalse(p.contains(Ground.OLD))
            Ground.load(p)
            assertEquals("$kind $old $picked", if (old) kind else Ground.NONE, Ground.now)
        }
    }

    @Test fun `a backup carries what was picked and its strength to the other kind of device`() {
        Ground.atFirst = Ground.COLOUR
        val from = prefs()
        Ground.set(from, Ground.PICTURE); Ground.setStrength(from, 30)
        val file = SettingsBackup(from, null).export()
        Ground.atFirst = Ground.PICTURE
        val to = prefs(false)
        SettingsBackup(to, null).import(file)
        Ground.load(to)
        assertEquals(Ground.PICTURE to 30, Ground.now to Ground.strength)
        // (one of a device where nothing was picked changes nothing)
        assertEquals(0, SettingsBackup(to, null).import(SettingsBackup(prefs(), null).export()))
        Ground.load(to)
        assertEquals(Ground.PICTURE to 30, Ground.now to Ground.strength)
    }

    @Test fun `the old switch's new name is no change of the user's for the other devices`() {
        val p = prefs(false)
        p.edit().putBoolean(LookShare.PREF, true).apply()
        val told = ArrayList<String>()
        val looks = LookShare(p) {}.also { it.told = { k, _ -> told += k } }
        Ground.load(p)
        assertEquals(Ground.NONE, Ground.now)
        assertTrue("$told", told.isEmpty() && looks.of(Ground.PREF) == null)
        Ground.set(p, Ground.COLOUR)
        assertEquals("colour", looks.of(Ground.PREF)!!.second)
        assertFalse(Ground.OLD in LookKeys.ALL)
    }
}
