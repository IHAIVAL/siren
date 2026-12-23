package com.oneuibook.siren.next

import android.content.FilePreferences
import android.content.res.Resources
import android.net.Uri
import android.text.Html
import androidx.activity.compose.BackStack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/** The PC's classes under Android's names answer as Android's do, for what the shared screens ask of them. */
class StandInsTest {
    private val dir = kotlin.io.path.createTempDirectory("stand-ins").toFile()

    @Test fun settingsComeBackFromTheirFileWithTheirKinds() {
        val f = File(dir, "a.json")
        val heard = ArrayList<String?>()
        val p = FilePreferences(f)
        p.registerOnSharedPreferenceChangeListener { _, k -> heard += k }
        assertTrue(p.edit().putString("s", "가사 \"1\"").putInt("i", 3).putLong("l", 3L).putFloat("f", 0.1f).putBoolean("b", true)
            .putStringSet("set", setOf("a", "b")).putString("gone", "x").commit())
        assertTrue(p.edit().remove("gone").putInt("i", 3).commit())
        val q = FilePreferences(f)
        assertEquals(mapOf("s" to "가사 \"1\"", "i" to 3, "l" to 3L, "f" to 0.1f, "b" to true, "set" to setOf("a", "b")), q.all)
        assertEquals("d", q.getString("gone", "d"))
        // told once for each value that changed, and not for one set to what it was
        assertEquals(listOf("b", "f", "gone", "i", "l", "s", "set") + "gone", heard.take(7).sortedBy { it } + heard.drop(7))
    }

    @Test fun aBrokenSettingsFileStartsEmpty() {
        val f = File(dir, "b.json").apply { writeText("{\"s\":[\"str") }
        assertTrue(FilePreferences(f).all.isEmpty())
    }

    @Test fun aSettingWaitsForAFileThatIsInUse() {
        // (a folder with something in it can not be replaced, as a file that is open can not on Windows)
        val f = File(dir, "d.json")
        val inUse = File(f, "x").apply { mkdirs() }
        val p = FilePreferences(f)
        p.edit().putString("s", "kept").apply()
        Thread.sleep(150)
        inUse.delete(); f.delete()
        assertTrue(p.edit().commit())
        assertEquals("kept", FilePreferences(f).getString("s", null))
    }

    @Test fun aSecretIsNeverWrittenWithoutASeal() {
        val was = SecureVault.seal
        try {
            val f = File(dir, "c.json")
            val p = FilePreferences(f)
            SecureVault.seal = null
            assertFalse(SecureVault.put(p, "token", "very-secret"))
            assertNull(SecureVault.get(p, "token"))
            SecureVault.seal = object : SecureVault.Seal {
                override fun seal(plain: String) = plain.reversed()
                override fun open(sealed: String) = sealed.reversed()
            }
            assertTrue(SecureVault.put(p, "token", "very-secret"))
            assertEquals("very-secret", SecureVault.get(p, "token"))
            p.edit().putString("open", "plain").commit()
            assertNull("a value that is not sealed is not taken for a secret", SecureVault.get(p, "open"))
            assertFalse(f.readText().contains("very-secret"))
            SecureVault.seal = null
            assertFalse(SecureVault.put(p, "token", "new-secret"))
            assertFalse(SecureVault.has(p, "token"))
        } finally { SecureVault.seal = was }
    }

    @Test fun textsFollowTheLanguage() {
        val was = Locale.getDefault()
        try {
            Locale.setDefault(Locale.ENGLISH); assertEquals("Home", Resources().getString(R.string.tab_home))
            Locale.setDefault(Locale.KOREA); assertEquals("홈", Resources().getString(R.string.tab_home))
            Locale.setDefault(Locale.FRANCE); assertEquals("Home", Resources().getString(R.string.tab_home))
        } finally { Locale.setDefault(was) }
    }

    @Test fun addressesAreReadAsOnAndroid() {
        val u = Uri.parse("https://open.spotify.com/track/4a?si=x%20y&k=1+2")
        assertEquals("open.spotify.com", u.host)
        assertEquals("4a", u.lastPathSegment)
        assertEquals("x y", u.getQueryParameter("si"))
        assertEquals("1 2", u.getQueryParameter("k"))
        assertNull(u.getQueryParameter("none"))
        assertEquals("%EA%B0%80%20a%2Fb", Uri.encode("가 a/b"))
    }

    @Test fun htmlWordsArePlain() =
        assertEquals("Rock & Roll \"é\"", Html.fromHtml("Rock &amp; <b>Roll</b> &quot;&#233;&quot;", 0).toString().trim())

    @Test fun backWithNothingOpenIsLeftToTheWindow() = assertFalse(BackStack.back())
}
