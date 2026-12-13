package com.oneuibook.siren.next.settings

import android.content.Context
import com.oneuibook.siren.next.SecureVault
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

/** N10: settings backup (old SettingsBackup): no sign-ins or keys in or out, a merge on the way back, the lyrics folder only. */
@RunWith(RobolectricTestRunner::class)
class BackupTest {
    private val ctx = RuntimeEnvironment.getApplication()
    private fun prefs(n: String) = ctx.getSharedPreferences(n, Context.MODE_PRIVATE).also { it.edit().clear().commit() }
    private val dir = File(ctx.cacheDir, "backup_lyrics").apply { deleteRecursively(); mkdirs() }
    private val sha = "0123456789abcdef0123456789abcdef01234567"

    @Test fun signInsAndKeysNeverGoInAFile() {
        val p = prefs("bk1")
        SecureVault.put(p, "refresh_token", "RT")
        SecureVault.put(p, "lastfm_session", "SK")
        p.edit().putString("client_id", "abc").putString("theme", "dark").putBoolean("home_recap", false).putInt("n", 3)
            .putFloat("lyrics_scale", 1.25f).putStringSet("tags", setOf("b", "a")).putString("my_api_key", "x").putString("weird", "enc:v1:zzz")
            .putString("scrobble_pending", "[]").commit()
        val j = SettingsBackup(p, null).export().getJSONObject("prefs")
        assertEquals(setOf("theme", "home_recap", "n", "lyrics_scale", "tags"), j.keys().asSequence().toSet())
        assertFalse(j.toString().contains("RT") || j.toString().contains("abc"))
    }

    @Test fun aBackupComesBackAsAMergeWithoutSecrets() {
        val a = prefs("bk2")
        a.edit().putString("theme", "light").putBoolean("home_recap", false).putFloat("lyrics_scale", 1.1f).putStringSet("tags", setOf("x")).commit()
        val out = ByteArrayOutputStream()
        assertEquals(0, SettingsBackup(a, null).writeTo(out, withLyrics = false))
        val b = prefs("bk3")
        b.edit().putString("other", "kept").commit()
        // (a file someone edited: a token in it must not come in)
        val f = JSONObject(out.toString()).apply { getJSONObject("prefs").put("refresh_token", JSONObject().put("t", "s").put("v", "STOLEN")) }
        val got = SettingsBackup(b, null).readFrom(ByteArrayInputStream(f.toString().toByteArray()))!!
        assertEquals(4, got.settings)
        assertEquals("light", b.getString("theme", null)); assertFalse(b.getBoolean("home_recap", true))
        assertEquals(1.1f, b.getFloat("lyrics_scale", 0f), 0.001f); assertEquals(setOf("x"), b.getStringSet("tags", null))
        assertEquals("kept", b.getString("other", null))
        assertFalse(b.contains("refresh_token"))
    }

    @Test fun lyricsGoAlongAndOnlyIntoTheLyricsFolder() {
        File(dir, "$sha.json").writeText("""{"lines":[]}""")
        File(dir, "notes.txt").writeText("no")
        val p = prefs("bk4")
        val out = ByteArrayOutputStream()
        assertEquals(1, SettingsBackup(p, dir).writeTo(out, withLyrics = true))
        val j = JSONObject(out.toString())
        assertEquals(setOf("cache/lyrics/$sha.json"), j.getJSONObject("lyrics").keys().asSequence().toSet())
        dir.deleteRecursively()
        j.getJSONObject("lyrics").put("cache/lyrics/../../evil.json", "{}").put("files/x.json", "{}")
            .put("cache/lyrics/" + "f".repeat(40) + ".json", "not json")
        val got = SettingsBackup(p, dir).readFrom(ByteArrayInputStream(j.toString().toByteArray()))!!
        assertEquals(1, got.songs)
        assertEquals(listOf("$sha.json"), dir.list()!!.toList())
        assertFalse(File(ctx.cacheDir, "evil.json").exists())
    }

    /** P4 (old SHARED): the songs' own-script titles go along, merged into the phone's on the way back, no song counted. */
    @Test fun sharedLyricsFilesGoAlongAndAreMerged() {
        val files = File(ctx.cacheDir, "backup_files").apply { deleteRecursively(); mkdirs() }
        val titles = File(files, com.oneuibook.siren.next.lyrics.LyricsTitle.FILE)
        titles.writeText("""{"a":["イバラ","NetEase"],"b":["","1"]}""")
        File(files, "other.json").writeText("{}")
        val p = prefs("bk6")
        val out = ByteArrayOutputStream()
        assertEquals(0, SettingsBackup(p, dir, files).writeTo(out, withLyrics = true))
        val j = JSONObject(out.toString())
        assertEquals(setOf("files/lyrics_titles.json"), j.getJSONObject("lyrics").keys().asSequence().toSet())
        titles.writeText("""{"b":["唱","Genius"],"c":["夜","QQ Music"]}""")
        j.getJSONObject("lyrics").put("files/other.json", """{"x":1}""")
        val got = SettingsBackup(p, dir, files).readFrom(ByteArrayInputStream(j.toString().toByteArray()))!!
        assertEquals(0, got.songs)
        val merged = JSONObject(titles.readText())
        assertEquals(setOf("a", "b", "c"), merged.keys().asSequence().toSet())
        assertEquals("the backup wins on the same key", "", merged.getJSONArray("b").getString(0))
        assertEquals("{}", File(files, "other.json").readText())
        files.deleteRecursively()
    }

    @Test fun otherFilesAreNotBackups() {
        val b = SettingsBackup(prefs("bk5"), dir)
        assertNull(b.readFrom(ByteArrayInputStream("""{"format":"other","prefs":{}}""".toByteArray())))
        assertNull(b.readFrom(ByteArrayInputStream("not json".toByteArray())))
        assertTrue(SettingsBackup.allowed("theme", "dark")); assertFalse(SettingsBackup.allowed("deepl_key", "x"))
    }
}
