package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.pointer.PointerEventType
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.art.MotionStore
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.core.ffi.writeTestWav
import com.oneuibook.siren.next.desktop.app.report
import com.oneuibook.siren.next.desktop.design.TAG_SWITCH
import com.oneuibook.siren.next.desktop.screens.settings.LICENSE
import com.oneuibook.siren.next.desktop.screens.settings.Part
import com.oneuibook.siren.next.desktop.screens.settings.Setting
import com.oneuibook.siren.next.desktop.screens.settings.TAG_SETTINGS
import com.oneuibook.siren.next.desktop.screens.settings.caches
import com.oneuibook.siren.next.desktop.screens.settings.settingsOf
import com.oneuibook.siren.next.local.LocalSound
import com.oneuibook.siren.next.scrobble.Scrobbler
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.EventQueue
import java.io.File
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

/** What the settings over the phone's engines do on the PC, not only that their rows are there (docs/PC_FEATURES_PLAN.md 5.2). */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class SettingsWorkTest : PcWindowRig() {
    /** What the services were sent: where, and what. */
    private val sent = CopyOnWriteArrayList<Pair<String, String>>()
    override val scrobbles = Http { _, url, _, body ->
        sent += url to body.orEmpty()
        when {
            url.endsWith("validate-token") -> HttpResponse(200, """{"valid":true,"user_name":"나"}""")
            url.endsWith("submit-listens") -> HttpResponse(200, """{"status":"ok"}""")
            "auth.getMobileSession" in body.orEmpty() -> if ("wrong" in body!!) HttpResponse(403, """{"error":4,"message":"Authentication Failed"}""") else HttpResponse(200, """{"session":{"name":"fm","key":"SESSIONKEY"}}""")
            else -> HttpResponse(200, "{}")
        }
    }
    /** A Siren handed out with its licences beside it. */
    override val home by lazy {
        val here = File(dir, "Siren")
        File(here, "licenses").mkdirs()
        File(here, "licenses/GPL-3.0.txt").writeText((1..700).joinToString("\n") { "gpl line $it" })
        File(here, "licenses/NOTICES.txt").writeText("notices")
        File(here, "licenses/Siren-MIT.txt").writeText("mit")
        PcPlace(here, File(dir, "programs"), object : PcMenu { override fun put(app: File, version: String, uninstall: File, bytes: Long) {}; override fun drop() {} })
    }

    private fun open(page: String) = EventQueue.invokeAndWait { app.browse.open(Route.Settings(page)) }
    private fun str(id: Int) = app.getString(id)
    private fun sealed() { SecureVault.seal = object : SecureVault.Seal { override fun seal(plain: String) = plain.reversed(); override fun open(sealed: String) = sealed.reversed() } }
    private fun waitFor(what: String, seconds: Int = 10, done: () -> Boolean) {
        repeat(seconds * 20) { if (done()) return; Thread.sleep(50) }
        throw AssertionError(what)
    }

    /** To the foot of the settings' right side. */
    private fun down() {
        repeat(8) { mouse(PointerEventType.Move, 800f, 400f); mouse(PointerEventType.Scroll, 800f, 400f, wheel = 3f); shot("set_down", 0.1f) }
        shot("set_down", 0.7f)
    }

    /** What is typed goes into the field called [name]. */
    private fun type(name: Int, text: String) { press(words = str(name)); write(text); shot("set_typed", 0.1f) }

    @Test fun `ListenBrainz is connected from its form, and a song heard through reaches it though nothing changes in between`() {
        sealed()
        open("scrobble")
        shot("set_scrobble", 0.7f)
        down()
        // (Last.fm's row stands first)
        findAll(words = str(R.string.connect))[1].center.let { click(it.x, it.y) }
        shot("set_scrobble_form", 0.5f)
        type(R.string.lb_token, "SECRETTOKEN")
        findAll(words = str(R.string.connect)).last().center.let { click(it.x, it.y) }
        waitFor("connected") { app.browse.scrobbler.listenBrainzOn() }
        shot("set_scrobble_on", 0.7f)
        assertTrue(findAll(words = app.getString(R.string.scrobble_connected, "나")).isNotEmpty())
        assertFalse("the token lies open in the settings", app.prefs.all.values.any { "SECRETTOKEN" in "$it" })
        assertFalse("the token is in the report", "SECRETTOKEN" in app.report())
        assertTrue("listenbrainz on" in app.report())

        sent.clear()
        EventQueue.invokeAndWait {
            app.store.update { it.copy(track = Track(TrackId.of(Source.YTM, "abcdefghijk"), "끝까지 듣는 곡", "가수", "앨범", 32_000), playback = it.playback.copy(playing = true)) }
        }
        waitFor("now playing") { sent.any { "playing_now" in it.second } }
        waitFor("the listen, after half of the song", 25) { sent.any { "\"single\"" in it.second && "끝까지 듣는 곡" in it.second } }
        // (its answer comes a moment after it was sent, 12-25 on CI's Windows)
        waitFor("nothing left to send") { app.browse.scrobbler.pendingCount() == 0 }

        press(words = str(R.string.scrobble_disconnect))
        assertFalse(app.browse.scrobbler.listenBrainzOn())
    }

    @Test fun `Last_fm says why it refuses, and keeps no password`() {
        sealed()
        open("scrobble")
        shot("set_scrobble", 0.7f)
        down()
        findAll(words = str(R.string.connect)).first().center.let { click(it.x, it.y) }
        shot("set_lastfm_form", 0.5f)
        down()
        type(R.string.api_key, "KEY1"); type(R.string.api_secret, "SHARED1"); type(R.string.username, "me"); type(R.string.password, "wrong")
        fun go() = findAll(words = str(R.string.connect)).first().center.let { click(it.x, it.y) }
        go()
        waitFor("told") { app.said != null }
        shot("set_lastfm_refused", 0.5f)
        assertFalse(app.browse.scrobbler.lastfmOn())
        assertFalse("kept after a refusal", SecureVault.has(app.prefs, Scrobbler.K_LF_KEY))
        EventQueue.invokeAndWait { app.browse.scrobbler.connectLastfm("KEY1", "SHARED1", "me", "hunter2") {} }
        waitFor("connected") { app.browse.scrobbler.lastfmOn() }
        assertTrue(sent.all { it.first.startsWith("https://ws.audioscrobbler.com/") })
        for (secret in listOf("KEY1", "SHARED1", "SESSIONKEY", "hunter2")) assertFalse(secret, app.prefs.all.values.any { secret in "$it" } || secret in app.report())
        assertFalse("the password is kept", app.prefs.all.values.any { "hunter2".reversed() in "$it" })
    }

    @Test fun `the balance goes from left to right in twenty steps and is kept`() {
        val row = settingsOf(app, false).getValue(Part.SOUND).flatMap { it.all.toList() }.filterIsInstance<Setting.Amount>().single { it.name == R.string.bpa_balance }
        assertEquals("the middle", row.steps / 2, row.now())
        for ((at, value) in listOf(0 to -100, 5 to -50, 10 to 0, 11 to 10, 20 to 100)) {
            EventQueue.invokeAndWait { row.put(at) }
            assertEquals(value, LocalSound.balance(app.prefs))
            assertEquals(at, row.now())
        }
        open("sound")
        shot("set_balance", 0.7f)
        assertTrue(findAll(words = "R 100%").isNotEmpty())
    }

    @Test fun `an album's discs are one, and each its own when that is turned off`() {
        for (d in 1..2) File(dir, "music/가수 9/상자 Disc $d").apply { mkdirs() }.let { writeTestWav(File(it, "01 - 디스크 $d.wav").path) }
        app.folders.useFolders(listOf(File(dir, "music").path))
        fun box() = app.folders.state.value.songs.filter { it.title.startsWith("디스크") }
        waitFor("the songs") { box().size == 2 && app.folders.scan.value.unread == null }
        assertEquals("one album", 1, box().map { it.albumGroup ?: it.albumKey }.distinct().size)
        open("net")
        shot("set_folders", 0.7f)
        fun turn() = find(TAG_SWITCH, str(R.string.merge_discs)).center.let { click(it.x, it.y) }
        turn()
        waitFor("two albums") { box().map { it.albumGroup ?: it.albumKey }.distinct().size == 2 }
        shot("set_folders_split", 0.5f)
        turn()
        waitFor("one again") { box().map { it.albumGroup ?: it.albumKey }.distinct().size == 1 }
    }

    @Test fun `another language is spoken at once, stays, and Windows' own comes back`() {
        open("general")
        shot("set_language", 0.7f)
        fun pick(now: String, to: String) {
            press(words = now)
            shot("set_language_menu", 0.6f)
            press(words = to)
            shot("set_language_picked", 0.8f)
        }
        assertTrue(findAll(words = "언어").isNotEmpty())
        pick(str(R.string.lang_system), "日本語")
        // (the same part of the settings, and what is around it)
        assertTrue(findAll(words = "言語").isNotEmpty())
        assertTrue(findAll(words = "언어").isEmpty())
        assertEquals("KR", Locale.getDefault().country)
        assertTrue("language: ja" in app.report())
        shot("set_language_ja", 0.7f)

        // the next start speaks it from its first word
        EventQueue.invokeAndWait { app.close() }
        Locale.setDefault(Locale.KOREA)
        EventQueue.invokeAndWait { app = made(); scene.close(); scene = window(1280, 720) }
        open("general")
        shot("set_language_again", 0.8f)
        assertTrue(findAll(words = "言語").isNotEmpty())
        pick("日本語", str(R.string.lang_system))
        assertTrue(findAll(words = "언어").isNotEmpty())
        assertEquals(Locale.KOREA, Locale.getDefault())
    }

    @Test fun `the licences beside the app are listed and read`() {
        open("licenses")
        shot("set_licenses", 0.8f)
        down()
        assertTrue(findAll(TAG_SETTINGS).isNotEmpty())
        assertTrue(findAll(words = "GNU General Public License 3.0").isNotEmpty())
        // (the button in its row)
        val y = find(words = "GNU General Public License 3.0").center.y
        findAll(words = str(R.string.pc_set_open)).minBy { kotlin.math.abs(it.center.y - y) }.center.let { click(it.x, it.y) }
        assertEquals(Route.Settings(LICENSE + "GPL-3.0.txt"), app.browse.stack().last())
        shotUntil("set_license_text") { findAll(which = { true }, words = (1..30).joinToString("\n") { "gpl line $it" }).isNotEmpty() }
        // (nothing outside that folder)
        EventQueue.invokeAndWait { app.browse.back(); app.browse.open(Route.Settings("$LICENSE../../app/settings")) }
        shot("set_license_none", 0.5f)
    }

    @Test fun `what is kept is counted and cleared, and nothing else goes`() {
        fun put(path: String, kb: Int) = File(app.cacheDir, path).apply { parentFile.mkdirs(); writeBytes(ByteArray(kb * 1024)) }
        val pictures = listOf(put("browse_img/a", 600), put("covers/b", 1000))
        val lyrics = put("lyrics/c.json", 30)
        val moving = put("${MotionStore.DIR}/e.mp4", 40)
        val canvas = put("${CanvasStore.DIR}/f.mp4", 50)
        val other = listOf(put("browse/d", 5), File(app.filesDir, "liked_kept").apply { parentFile.mkdirs(); writeText("x") })
        open("storage")
        shot("set_storage", 1f)
        val (all, words, _) = caches(app)
        assertTrue("${all.bytes()}", all.bytes() >= 1600 * 1024)
        assertTrue(findAll(words = str(R.string.image_cache)).isNotEmpty())
        findAll(words = str(R.string.pc_storage_clear)).first().center.let { click(it.x, it.y) }
        waitFor("the pictures gone") { pictures.none { it.exists() } }
        assertTrue(lyrics.exists())
        shot("set_storage_cleared", 0.8f)
        assertEquals(str(R.string.cleared), app.said)
        findAll(words = str(R.string.pc_storage_clear))[1].center.let { click(it.x, it.y) }
        waitFor("the lyrics gone") { !lyrics.exists() }
        assertEquals(0L, words.bytes())
        assertTrue(moving.exists() && canvas.exists())
        // (the rows of the songs made ready ahead stand above: these two are down the page)
        for (i in 1..20) if (findAll(words = str(R.string.pc_storage_clear)).last().center.y > 560f) { mouse(PointerEventType.Scroll, 700f, 400f, wheel = 1f); shot("set_storage_down", 0.3f) }
        findAll(words = str(R.string.pc_storage_clear)).let { it[it.size - 2] }.center.let { click(it.x, it.y) }
        waitFor("the Canvases gone") { !canvas.exists() }
        assertTrue(moving.exists())
        shot("set_storage_canvas", 0.3f)
        findAll(words = str(R.string.pc_storage_clear)).last().center.let { click(it.x, it.y) }
        waitFor("the moving covers gone") { !moving.exists() }
        assertTrue(other.all { it.exists() })
        assertNull(findAll(words = "…").firstOrNull())
    }
}
