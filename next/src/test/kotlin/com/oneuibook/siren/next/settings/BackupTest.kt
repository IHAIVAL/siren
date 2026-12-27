package com.oneuibook.siren.next.settings

import android.content.Context
import android.content.SharedPreferences
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.browse.GenreCovers
import com.oneuibook.siren.next.keep.ArtistAhead
import com.oneuibook.siren.next.link.Link
import com.oneuibook.siren.next.playlist.LikesIn
import com.oneuibook.siren.next.playlist.MixedQueue
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.pregen.Pregen
import com.oneuibook.siren.next.spotify.LikeQueue
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmLikes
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

    @Test fun whatLiesBehindThePagesComesAlong() {
        val a = prefs("bk_ground")
        Ground.set(a, Ground.NONE); Ground.setStrength(a, 40)
        val b = prefs("bk_ground2")
        SettingsBackup(b, null).import(SettingsBackup(a, null).export())
        Ground.load(b)
        assertEquals(Ground.NONE to 40, Ground.now to Ground.strength)
        // (one made before 3.20.0: the wash was on or off, and the phone's own colours are what "on" is here)
        for ((old, now) in listOf(true to Ground.COLOUR, false to Ground.NONE)) {
            val file = JSONObject().put("format", SettingsBackup.FORMAT).put("prefs", JSONObject().put(Ground.OLD, JSONObject().put("t", "b").put("v", old)))
            assertEquals(1, SettingsBackup(b, null).import(file))
            Ground.load(b)
            assertEquals("$old", now, Ground.now)
            assertFalse(b.contains(Ground.OLD))
        }
        Ground.load(prefs("bk_ground3"))
    }

    /** What a device keeps of its own among the settings, as 3.17.1 wrote it into a backup. */
    private val own: Map<String, Any> = mapOf(
        Link.PREF_ID to "aaaaaaaaaaaa", Link.PREF_NAME to "Phone",
        "lq_ids" to "1,2", "lq_orig" to "", "lq_index" to 1, "lq_pos" to 4_000L, "lq_active" to true, "lq_src" to "lalbum:7", "lq_src_title" to "Album",
        "lq_shuffle" to false, "lq_ytm" to "[]",
        MixedQueue.PREF_SAVED to "{}", "home_seen" to "[]", "home_heard_app" to "[]", "home_heard_all" to "[]",
        LikeQueue.PREF to "[]", YtmLikes.PREF to "{}", "liked_known" to "{}", UnifiedPlaylists.PREF_LIKES_TAKEN to true, LikesIn.PREF_YTM_AT to 5L,
        YtmAuth.PREF_NAME to "Me", YtmAuth.PREF_PHOTO to "https://x/y.jpg", "asked_streaming" to true, GenreCovers.PREF to "{}",
        "api_day" to "2026-12-24", "api_day_all" to 100, "api_day_browse" to 50, "api_day_kinds" to "{}", "api_day_quota" to "x", "api_refused" to "{}",
        "rate_cooldown_until" to 9L, "rate_kind_until" to "{}", "open_hash_getAlbum" to "f".repeat(64), "open_vars_getAlbum" to "{}",
        "update_last" to 1L, "pregen_last" to 2L, "selftest_last" to "12-24", "browse_reset" to 15, ArtistAhead.RELEASES_RESET to 1,
        Tour.PREF_SEEN to true, News.PREF_SEEN to "3.15.0", "output_nearby_denied" to true,
    )

    private fun put(p: SharedPreferences, all: Map<String, Any>) = p.edit().apply {
        for ((k, v) in all) when (v) {
            is Boolean -> putBoolean(k, v); is Int -> putInt(k, v); is Long -> putLong(k, v); else -> putString(k, v as String)
        }
    }.commit()

    /** 12-25: the file had the device's id in Siren 링크 with it, and the device that read it was no longer listed by the first. */
    @Test fun whatIsThisDevicesOwnNeverGoesInAFile() {
        val p = prefs("bk7")
        put(p, own)
        // (choices with names like those)
        val chosen = mapOf(Link.PREF_ON to true, "spotify_open_fallback" to false, "spotify_sync" to false, Pregen.PREF_ON to true, Updater.PREF_AUTO to false,
            "home_order" to "a,b", "home_order_all" to "b,a", "home_recap" to false, "lyr_off_abc" to 300L, "net_servers" to "[]", "net_servers_at" to "{}", "search_history" to "yoasobi")
        put(p, chosen)
        assertEquals(chosen.keys, SettingsBackup(p, null).export().getJSONObject("prefs").keys().asSequence().toSet())
    }

    @Test fun aFileWithAnotherDevicesOwnLeavesThisOnesAlone() {
        val file = JSONObject().put("format", SettingsBackup.FORMAT).put("version", 1).put("prefs", JSONObject().apply {
            for ((k, v) in own + ("theme" to "light")) {
                put(k, JSONObject().put("t", when (v) { is Boolean -> "b"; is Int -> "i"; is Long -> "l"; else -> "s" }).put("v", v))
            }
        })
        val p = prefs("bk8")
        put(p, mapOf(Link.PREF_ID to "bbbbbbbbbbbb", "lq_ids" to "9", "theme" to "dark"))
        assertEquals(1, SettingsBackup(p, null).readFrom(ByteArrayInputStream(file.toString().toByteArray()))!!.settings)
        assertEquals(mapOf(Link.PREF_ID to "bbbbbbbbbbbb", "lq_ids" to "9", "theme" to "light"), p.all)
    }

    /** 12-25: the PC writes the same file; what is only a PC's does not come onto the phone, nor its sealed secrets. */
    @Test fun aPcsFileBringsWhatThePhoneHasToo() {
        fun s(v: String) = JSONObject().put("t", "s").put("v", v)
        val file = JSONObject().put("format", SettingsBackup.FORMAT).put("version", 1).put("prefs", JSONObject()
            .put("theme", s("light")).put("home_recap", JSONObject().put("t", "b").put("v", false))
            .put("pc_language", s("ja")).put("pc_music_folders", s("C:\\Music")).put("weird", s("pc1:AQAAANCMnd8")))
        val p = prefs("bk9")
        assertEquals(2, SettingsBackup(p, null).readFrom(ByteArrayInputStream(file.toString().toByteArray()))!!.settings)
        assertEquals(mapOf("theme" to "light", "home_recap" to false), p.all)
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
