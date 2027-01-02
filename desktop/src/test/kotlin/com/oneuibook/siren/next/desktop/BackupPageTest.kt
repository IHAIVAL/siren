package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.RecapStore
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.desktop.app.FileWindows
import com.oneuibook.siren.next.desktop.app.report
import com.oneuibook.siren.next.desktop.app.saveBackup
import com.oneuibook.siren.next.desktop.app.takeBackup
import com.oneuibook.siren.next.desktop.screens.settings.FEEDBACK
import com.oneuibook.siren.next.desktop.screens.settings.NEWS
import com.oneuibook.siren.next.desktop.screens.settings.News
import com.oneuibook.siren.next.desktop.screens.settings.PcFeedback
import com.oneuibook.siren.next.desktop.screens.settings.TAG_SETTINGS
import com.oneuibook.siren.next.local.LocalSound
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.settings.ReleaseNotes
import com.oneuibook.siren.next.settings.SettingsBackup
import com.oneuibook.siren.next.state.Source
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.EventQueue
import java.io.File
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.concurrent.thread

/** The settings' file, Spotify's history files, the news and the page for writing to us (docs/PC_FEATURES_PLAN.md 5.6). */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class BackupPageTest : PcWindowRig() {
    private var picked = emptyList<File>()
    private var saveTo: File? = null
    private val offered = ArrayList<String>()
    private val windows = object : FileWindows {
        override fun open(title: String, kind: String, ends: List<String>, many: Boolean) = picked.also { offered += "open ${ends.joinToString()} $many" }
        override fun save(title: String, name: String, kind: String, end: String) = saveTo.also { offered += "save $name" }
    }

    private fun open(page: String) { EventQueue.invokeAndWait { app.windows = windows; app.browse.open(Route.Settings(page)) }; shot("backup_$page", 0.8f) }
    private fun str(id: Int, vararg a: Any) = app.getString(id, *a)
    private fun waitFor(what: String, done: () -> Boolean) {
        repeat(200) { if (done()) return; Thread.sleep(50) }
        throw AssertionError("$what; said: ${app.said}")
    }
    private fun said(text: String) { waitFor(text) { app.said == text }; app.forgetSaid() }
    /** Presses the button at the right of the row called [row]. */
    private fun button(row: Int, name: Int) {
        val y = find(words = str(row)).center.y
        findAll(words = str(name)).minBy { kotlin.math.abs(it.center.y - y) }.center.let { click(it.x, it.y) }
    }
    private fun file(prefs: Map<String, Pair<String, Any>>) = File(dir, "phone.json").apply {
        writeText(JSONObject().put("format", SettingsBackup.FORMAT).put("version", 1).put("prefs", JSONObject().apply {
            for ((k, v) in prefs) put(k, JSONObject().put("t", v.first).put("v", v.second))
        }).toString())
    }
    private fun inFile(f: File) = JSONObject(f.readText()).getJSONObject("prefs").keys().asSequence().toSet()

    @Test fun `what was saved comes back after it was set otherwise, and nothing of this PC's or secret is in the file`() {
        SecureVault.seal = object : SecureVault.Seal { override fun seal(plain: String) = plain.reversed(); override fun open(sealed: String) = sealed.reversed() }
        app.prefs.edit().putString("theme", "dark").putInt(LocalSound.PREF_XFADE, 7).putString("pc_language", "").putBoolean(PcTray.KEEP, true)
            .putString("link_id", "abc").putString("pc_soloist_id", "SOLOIST").putFloat("pc_volume", 0.3f).putString("client_id", "CLIENT").commit()
        SecureVault.put(app.prefs, "refresh_token", "SECRET"); SecureVault.put(app.prefs, "odd_name", "SECRET")
        val lyric = File(app.cacheDir, "lyrics/" + "a".repeat(40) + ".json").apply { parentFile.mkdirs(); writeText("""{"lyrics":{"lines":[]}}""") }
        saveTo = File(dir, "out.json").apply { writeText("an older one") }
        open("storage")
        // (to the foot, where the backup stands)
        repeat(8) { mouse(androidx.compose.ui.input.pointer.PointerEventType.Move, 800f, 400f); mouse(androidx.compose.ui.input.pointer.PointerEventType.Scroll, 800f, 400f, wheel = 3f); shot("backup_down", 0.1f) }
        shot("backup_rows", 0.7f)
        button(R.string.backup_export, R.string.pc_backup_save)
        said(str(R.string.backup_saved_lyrics, 1))
        assertTrue(offered.single(), Regex("save siren-settings-\\d{8}\\.json").matches(offered.single()))
        val text = saveTo!!.readText()
        for (no in listOf("SECRET", "TERCES", "CLIENT", "SOLOIST", "pc_volume", "pc_music_folders", "link_id", dir.name)) assertFalse(no, no in text)
        assertTrue(inFile(saveTo!!).containsAll(setOf("theme", LocalSound.PREF_XFADE, PcTray.KEEP)))
        assertFalse(File(saveTo!!.path + ".part").exists())

        EventQueue.invokeAndWait { app.browse.app.setTheme("light") }
        app.prefs.edit().putInt(LocalSound.PREF_XFADE, 1).putBoolean(PcTray.KEEP, false).putString("link_id", "mine").commit()
        lyric.delete()
        picked = listOf(saveTo!!)
        shot("backup_again", 0.5f)
        button(R.string.backup_import, R.string.pc_backup_pick)
        waitFor("restored") { app.browse.app.theme.value == "dark" }
        waitFor("told") { app.said?.contains("1") == true }
        assertEquals(7, app.prefs.getInt(LocalSound.PREF_XFADE, 0))
        assertTrue(app.prefs.getBoolean(PcTray.KEEP, false))
        assertEquals("mine", app.prefs.getString("link_id", null))
        assertEquals("the sign-in stays", "SECRET", SecureVault.get(app.prefs, "refresh_token"))
        assertTrue("the lyrics are gone again", lyric.isFile)
        shot("backup_restored", 0.8f)
        assertTrue("the settings are open where they were", findAll(TAG_SETTINGS).isNotEmpty() && findAll(words = str(R.string.pc_storage_again)).isNotEmpty())
    }

    @Test fun `a phone's file brings what the PC has too, at once, and not what is the phone's`() {
        songs()
        val folders = app.prefs.getString(PcLibrary.FOLDERS, null)
        assertNotNull(folders)
        picked = listOf(file(mapOf("theme" to ("s" to "dark"), "accent_color" to ("s" to "teal"), Looks.SHOW_TOTAL to ("b" to true), "source" to ("s" to Source.YTM.prefix), BrowseModel.PREF_UNIFIED to ("b" to true),
            "home_recap" to ("b" to false), "pc_language" to ("s" to "ja"), "lyr_loose" to ("b" to true),
            "link_id" to ("s" to "phone1"), "lq_ids" to ("s" to "1,2"), "nav_tabs" to ("s" to "songs"), "style_card" to ("s" to "x"), "card_mode" to ("s" to "x"), "net_mobile" to ("b" to true), "wired_lossless" to ("b" to true),
            "pc_music_folders" to ("s" to "/elsewhere"), "pc_volume" to ("f" to 0.1), "refresh_token" to ("s" to "STOLEN"), "my_api_key" to ("s" to "STOLEN"), "a" to ("s" to "enc:v1:x"), "b" to ("s" to "pc1:x"))))
        open("storage")
        thread { app.takeBackup() }
        waitFor("restored") { app.browse.app.theme.value == "dark" }
        assertEquals("teal", app.browse.app.accentKey.value)
        assertTrue(Looks.showTotal)
        assertEquals(BrowseMode.UNIFIED, app.browse.mode); assertEquals(Source.YTM, app.browse.source)
        assertEquals(folders, app.prefs.getString(PcLibrary.FOLDERS, null))
        for (no in listOf("lq_ids", "nav_tabs", "style_card", "card_mode", "net_mobile", "wired_lossless", "refresh_token", "my_api_key", "a", "b")) assertFalse(no, app.prefs.contains(no))
        assertFalse(app.prefs.getString("link_id", "") == "phone1"); assertFalse(app.prefs.getFloat("pc_volume", 1f) == 0.1f)
        assertTrue("kept for when the PC has it", app.prefs.getBoolean("lyr_loose", false))
        shot("backup_from_phone", 0.8f)
        assertEquals("ja", Locale.getDefault().language)
        assertTrue("drawn anew in its language", findAll(words = str(R.string.backup_group)).isNotEmpty() || findAll(words = "ストレージ管理").isNotEmpty())
        // and what it would save is what a phone can take
        saveTo = File(dir, "back.json")
        app.saveBackup()
        assertTrue(inFile(saveTo!!).filter { it.startsWith("pc_") }.all { it in setOf("pc_language", "pc_close_to_tray", "pc_update_auto") })
        assertTrue("lyr_loose" in inFile(saveTo!!))
    }

    @Test fun `another file, no file and a place that cannot be written change nothing`() {
        EventQueue.invokeAndWait { app.windows = windows }
        val before = app.prefs.all.toMap()
        picked = listOf(File(dir, "other.json").apply { writeText("""{"format":"other","prefs":{"theme":{"t":"s","v":"dark"}}}""") })
        app.takeBackup()
        said(str(R.string.backup_bad_file))
        picked = emptyList()
        app.takeBackup(); app.saveBackup(); app.saveBackup()
        saveTo = File(dir, "nowhere/x.json")
        app.saveBackup()
        said(str(R.string.action_failed))
        assertEquals(before, app.prefs.all)
    }

    @Test fun `Spotify's files are read, counted and taken out again`() {
        fun play(ts: String, ms: Long, id: String) = """{"ts":"$ts","ms_played":$ms,"master_metadata_track_name":"Song $id","master_metadata_album_artist_name":"IVE","master_metadata_album_album_name":"Album","spotify_track_uri":"spotify:track:$id"}"""
        val zip = File(dir, "my_spotify_data.zip")
        ZipOutputStream(zip.outputStream()).use { z ->
            z.putNextEntry(ZipEntry("Spotify Extended Streaming History/Streaming_History_Audio_2025_0.json"))
            z.write("[${play("2025-03-01T10:00:00Z", 200_000, "a1")},${play("2025-03-02T10:00:00Z", 190_000, "a1")},${play("2025-04-02T11:00:00Z", 5_000, "b2")}]".toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("Read Me First.pdf")); z.write(1); z.closeEntry()
        }
        val library = File(dir, "YourLibrary.json").apply { writeText("""{"tracks":[{"artist":"IVE","uri":"spotify:track:a1"}],"albums":[]}""") }
        picked = listOf(zip, library)
        open("main")
        repeat(3) { mouse(androidx.compose.ui.input.pointer.PointerEventType.Move, 800f, 400f); mouse(androidx.compose.ui.input.pointer.PointerEventType.Scroll, 800f, 400f, wheel = 3f); shot("stats_down", 0.1f) }
        shot("stats_rows", 0.7f)
        button(R.string.stats_import, R.string.pc_backup_pick)
        said(str(R.string.stats_import_done, 2) + "\n" + str(R.string.stats_import_liked, 1))
        assertEquals(listOf("open zip, json true"), offered)
        assertEquals(2, RecapStore.importInfo(app)!!.plays)
        assertTrue("a1" in app.browse.liked.ids.value)
        assertEquals("a1", RecapStore.history(app, "2025").topTracks.first().id.removePrefix("spotify:"))
        mouse(androidx.compose.ui.input.pointer.PointerEventType.Scroll, 800f, 400f, wheel = 3f)
        shot("stats_in", 0.8f)
        assertTrue(findAll(words = str(R.string.stats_import_has, 2, "2025.03 – 2025.04")).isNotEmpty() || findAll(words = str(R.string.stats_import_has, 2, "2025.03 – 2025.03")).isNotEmpty())
        button(R.string.stats_import, R.string.pc_storage_clear)
        waitFor("gone") { RecapStore.importInfo(app) == null }
        picked = listOf(File(dir, "x.json").apply { writeText("{}") })
        shot("stats_out", 0.8f)
        button(R.string.stats_import, R.string.pc_backup_pick)
        said(str(R.string.stats_import_fail))
    }

    @Test fun `the news are the same versions in all languages, newest first, and told of once`() {
        val all = News.LANGUAGES.map { News.versions(News.text(it)) }
        assertEquals(1, all.toSet().size)
        assertTrue(all[0].isNotEmpty())
        // (the middle is a month and a day, up to 1231)
        fun n(v: String) = v.split('.').map { it.toLong() }.let { (a, b, c) -> a * 10_000_000 + b * 1000 + c }
        assertEquals(all[0].sortedByDescending(::n), all[0])
        val counts = News.LANGUAGES.map { l -> ReleaseNotes.parse(News.text(l)).groupingBy { it::class }.eachCount() }
        assertEquals("a language has something less", 1, counts.toSet().size)
        assertEquals(News.text("en"), News.text("fr"))

        app.prefs.edit().remove(News.SEEN).commit()
        assertFalse("not where Siren is new", News.unseen(app.prefs, usedBefore = false, version = all[0][0]))
        app.prefs.edit().putString(News.SEEN, "0.1.0").commit()
        assertTrue(News.unseen(app.prefs, usedBefore = true, version = all[0][0]))
        assertFalse(News.unseen(app.prefs, usedBefore = true, version = all[0][0]))
        assertFalse("a version without news", News.unseen(app.prefs, usedBefore = true, version = "0.0.1"))
        open(NEWS)
        assertTrue(findAll(words = all[0][0]).isNotEmpty())
    }

    @Test fun `what the user writes is copied with how Siren stands, without names and secrets`() {
        open(FEEDBACK)
        press(words = str(R.string.pc_feedback_hint))
        write("셔플이 안 돼요")
        shot("feedback_written", 0.5f)
        assertEquals("셔플이 안 돼요", app.shell.feedback.text.toString())
        val t = PcFeedback.text("  me@example.com, Bearer abcdefghijkl, open.spotify.com/user/someone  ", app.report())
        for (no in listOf("me@example.com", "abcdefghijkl", "someone")) assertFalse(no, no in t)
        assertTrue(t.startsWith("‹email›") && "Siren PC $VERSION" in t)
        assertTrue(PcFeedback.WHERE.startsWith("https://github.com/IHAIVAL/siren/"))
        assertNull(app.browse.stack().lastOrNull()?.takeIf { it != Route.Settings(FEEDBACK) })
    }
}
