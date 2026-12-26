package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.browse.UnifiedPages
import com.oneuibook.siren.next.desktop.design.TAG_SWITCH
import com.oneuibook.siren.next.desktop.shell.TAG_PAGE
import com.oneuibook.siren.next.desktop.shell.TAG_SIDE
import com.oneuibook.siren.next.settings.CanvasLook
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.spotify.SpotifySync
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ui.MenuEntry
import com.oneuibook.siren.next.ui.MenuHost
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmFallback
import java.awt.EventQueue
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The seven small gaps between the phone and the PC (docs/PC_FEATURES_PLAN.md G1). */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class GapsTest : PcWindowRig() {
    private fun song(id: String, more: String = "") =
        """{"type":"track","id":"$id","uri":"spotify:track:$id","name":"Song $id","duration_ms":201000$more,"artists":[{"name":"IVE","id":"a1","uri":"spotify:artist:a1"}],"album":{"type":"album","id":"b1","uri":"spotify:album:b1","name":"Album","images":[],"artists":[{"name":"IVE"}]}}"""

    override val answers by lazy {
        val songs = listOf(song("g1", ""","is_playable":true"""), song("g2", ""","is_playable":false""")).joinToString { """{"item":$it,"track":$it}""" }
        mapOf("/me" to """{"id":"me","display_name":"맨하탄","product":"premium","images":[]}""",
            "/me/playlists?limit=50" to """{"items":[{"type":"playlist","id":"p1","uri":"spotify:playlist:p1","name":"드라이브","description":"","images":[],"owner":{"display_name":"맨하탄","id":"me"},"items":{"total":2}}],"next":null}""",
            "/playlists/p1" to """{"type":"playlist","id":"p1","uri":"spotify:playlist:p1","name":"드라이브","description":"","images":[],"owner":{"display_name":"맨하탄","id":"me"},"items":{"total":2,"items":[$songs]}}""",
            "/me/player/recently-played?limit=50" to """{"items":[{"track":${song("r1")}}]}""",
            "/me/shows?limit=50" to """{"items":[{"show":{"type":"show","id":"w1","uri":"spotify:show:w1","name":"새벽 라디오","publisher":"방송국","images":[]}}]}""",
            "/me/episodes?limit=50" to """{"items":[{"episode":{"type":"episode","id":"e1","uri":"spotify:episode:e1","name":"첫 회","duration_ms":100000,"images":[],"show":{"name":"새벽 라디오","uri":"spotify:show:w1"}}}]}""",
            "/me/audiobooks?limit=50" to """{"items":[{"type":"audiobook","id":"k1","uri":"spotify:show:k1","name":"읽는 책","authors":[{"name":"작가"}],"images":[]}]}""")
    }

    @After fun asBefore() { YtmFallback.signedIn = { YtmAuth.signedIn }; YtmFallback.forgetLookups(); if (CanvasLook.offForNow) CanvasLook.toggleForNow(); Looks.setCanvas(app.prefs, CanvasStore.DEFAULT) }

    private fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)
    private fun str(id: Int, vararg a: Any) = app.getString(id, *a)
    private fun waitFor(what: String, done: () -> Boolean) { repeat(200) { if (done()) return; Thread.sleep(50) }; throw AssertionError(what) }
    private fun within(tag: String, words: String) = find(tag).let { at -> findAll(words = words).any { at.contains(it.center) } }

    // ---- 폴백 모드 and the songs of a list

    private fun asked(on: Boolean): List<String> {
        val asked = CopyOnWriteArrayList<String>()
        YtmFallback.forgetLookups()
        YtmFallback.signedIn = { true }
        YtmFallback.finder = { asked += it.uri }
        app.prefs.edit().putBoolean(YtmFallback.PREF, on).commit()
        signIn()
        ui { app.browse.open(Route.Detail(com.oneuibook.siren.next.browse.BrowseItem("playlist", "p1", "spotify:playlist:p1", "드라이브"))) }
        shotUntil("gaps_list") { findAll(words = "Song g2").isNotEmpty() }
        shot("gaps_list", 0.7f)
        assertTrue(findAll(words = "Song g2").isNotEmpty())
        assertTrue("the list's song is known", YtmFallback.unplayable("spotify:track:g2"))
        assertFalse(YtmFallback.unplayable("spotify:track:g1"))
        return asked
    }

    @Test fun `a listed song that Spotify can't play is looked for before its turn`() = assertEquals(listOf("spotify:track:g2"), asked(on = true))

    @Test fun `with 폴백 모드 off nothing is looked for`() = assertEquals(emptyList<String>(), asked(on = false))

    // ---- the settings

    @Test fun `what goes to Spotify is counted, sent by the button, and turned off`() {
        signIn()
        ui { app.sync.liked("spotify:track:g1", true); app.browse.open(Route.Settings("account")) }
        shotUntil("gaps_sync") { findAll(words = str(R.string.sync_waiting, 1)).isNotEmpty() }
        assertTrue(findAll(words = str(R.string.sync_waiting, 1)).isNotEmpty())
        assertTrue("the note counts", findAll(words = str(R.string.sync_note, SpotifySync.THRESHOLD)).isNotEmpty())
        assertFalse("a phone in it", "휴대폰" in str(R.string.sync_note, SpotifySync.THRESHOLD))
        app.forgetSaid()
        // (its row's name, then its button)
        findAll(words = str(R.string.sync_now)).last().center.let { click(it.x, it.y) }
        waitFor("told") { app.said != null }
        assertTrue("$asked", asked.any { "/me/library" in it || "/me/tracks" in it })
        shot("gaps_sync_sent", 1.5f)
        find(TAG_SWITCH, str(R.string.sync_toggle)).center.let { click(it.x, it.y) }
        shot("gaps_sync_off", 0.6f)
        assertFalse(app.sync.enabled())
        assertTrue(findAll(words = str(R.string.sync_now)).isEmpty())
    }

    @Test fun `a song's page from YouTube Music too is turned off and on`() {
        ui { app.browse.open(Route.Settings("general")) }
        shot("gaps_info", 0.8f)
        for (on in listOf(false, true)) {
            find(TAG_SWITCH, str(R.string.info_ytm)).center.let { click(it.x, it.y) }
            shot("gaps_info_$on", 0.4f)
            assertEquals(on, Looks.infoYtm)
            assertEquals(on, app.prefs.getBoolean(Looks.INFO_YTM, true))
        }
    }

    // ---- ⋯

    private fun plays() = ui { app.store.update { it.copy(track = Track(TrackId.of(Source.SPOTIFY, "g1"), "Song g1", "IVE", "Album", 201_000, null), playback = it.playback.copy(playing = true)) } }

    private fun more(): List<MenuEntry> {
        // (over the whole window the panel's own is covered)
        findAll(words = str(R.string.pc_more)).last().center.let { click(it.x, it.y) }
        shot("gaps_more", 0.6f)
        return (menus.shown as MenuHost.Pop).entries
    }
    private fun List<MenuEntry>.of(id: Int) = firstOrNull { it.title == str(id) }

    @Test fun `Canvas is turned off for now and on again, and has no row where it is off`() {
        ui { app.shell.open(com.oneuibook.siren.next.desktop.shell.PanelTab.NOW) }
        plays()
        shot("gaps_panel", 1f)
        assertTrue(more().of(R.string.canvas_off_now) != null)
        press(words = str(R.string.canvas_off_now))
        shot("gaps_canvas_off", 0.6f)
        assertTrue(CanvasLook.offForNow)
        assertTrue("the setting stays", Looks.canvas != CanvasStore.Mode.OFF)
        more()
        press(words = str(R.string.canvas_on_again))
        shot("gaps_canvas_on", 0.6f)
        assertFalse(CanvasLook.offForNow)
        ui { Looks.setCanvas(app.prefs, CanvasStore.Mode.OFF) }
        more().let { assertNull(it.of(R.string.canvas_off_now)); assertNull(it.of(R.string.canvas_on_again)) }
    }

    @Test fun `스탠바이 모드 keeps the screen on over the whole window only, and ends as that is left`() {
        val awake = AtomicInteger()
        app.clipRest.awake = { awake.incrementAndGet() }
        ui { app.shell.open(com.oneuibook.siren.next.desktop.shell.PanelTab.NOW) }
        plays()
        shot("gaps_standby_before", 1f)
        assertNull("in the panel", more().of(R.string.standby_mode))
        ui { menus.dismiss(); app.shell.whole(true) }
        shot("gaps_standby_whole", 1f)
        assertEquals(false, more().of(R.string.standby_mode)!!.checked)
        assertEquals(0, awake.get())
        press(words = str(R.string.standby_mode))
        shot("gaps_standby_on", 2.5f)
        waitFor("kept on") { awake.get() >= 2 }
        assertEquals(true, more().of(R.string.standby_mode)!!.checked)
        // (a window nobody sees lets the screen go)
        app.inSight = { false }
        Thread.sleep(1200)
        awake.set(0)
        Thread.sleep(1500)
        assertEquals(0, awake.get())
        app.inSight = { true }
        for (leave in listOf({ app.shell.whole(false) }, { app.shell.leave() }, { app.shell.search() })) {
            ui { app.shell.whole(true); app.shell.standBy(true) }
            assertTrue(app.shell.standby)
            ui(leave)
            assertFalse(app.shell.standby)
            ui { app.shell.whole(true) }
            assertFalse("it came back by itself", app.shell.standby)
        }
        ui { app.shell.leave(); app.shell.standBy(true) }
        assertFalse(app.shell.standby)
        shot("gaps_standby_left", 1f)
        awake.set(0)
        Thread.sleep(1500)
        assertEquals(0, awake.get())
    }

    // ---- the library, and a sign-in that Spotify ended

    private val four get() = listOf(R.string.lib_recent, R.string.lib_shows, R.string.lib_episodes, R.string.lib_audiobooks).map { str(it) }

    @Test fun `Spotify's other lists open from the library while the account is there`() {
        ui { app.browse.pickSource(Source.SPOTIFY); app.browse.select(Tab.LIBRARY) }
        shot("gaps_library_out", 1f)
        for (n in four) assertFalse(n, within(TAG_PAGE, n))
        signIn()
        for ((name, row) in four.zip(listOf("Song r1", "새벽 라디오", "첫 회", "읽는 책"))) {
            ui { app.browse.select(Tab.LIBRARY); app.browse.show(Tab.LIBRARY, emptyList()) }
            shot("gaps_library", 0.8f)
            press(words = name)
            shotUntil("gaps_library_${four.indexOf(name)}") { within(TAG_PAGE, row) }
            assertTrue("$name: $row", within(TAG_PAGE, row))
        }
        ui { app.browse.pickMode(BrowseMode.UNIFIED); app.browse.show(Tab.LIBRARY, emptyList()) }
        shot("gaps_library_all", 1f)
        press(words = four[0])
        assertEquals(UnifiedPages.RECENT, (app.browse.stack().single() as Route.Listing).kind)
        ui { app.browse.pickMode(BrowseMode.LOCAL); app.browse.show(Tab.LIBRARY, emptyList()) }
        shot("gaps_library_pc", 1f)
        for (n in four) assertFalse(n, within(TAG_PAGE, n))
        // (a narrow page puts them on a second line, all of them whole)
        ui { app.browse.pickMode(BrowseMode.SPOTIFY); app.browse.show(Tab.LIBRARY, emptyList()); scene.close(); scene = window(720, 480) }
        shot("gaps_library_narrow", 1f)
        val page = find(TAG_PAGE)
        for (n in four) assertTrue(n, within(TAG_PAGE, n) && findAll(words = n).all { it.right <= page.right })
    }

    @Test fun `a sign-in that Spotify ended is said in home, the library and the left menu`() {
        val again = str(R.string.connect_again)
        signIn()
        ui { app.browse.select(Tab.HOME) }
        shot("gaps_signed_in", 1f)
        assertTrue(findAll(words = again).isEmpty())
        ui { app.prefs.edit().putString("granted_scope", "x").commit(); SecureVault.put(app.prefs, "refresh_token", ""); app.prefs.edit().remove("refresh_token").commit(); app.browse.refresh++ }
        assertTrue(app.auth.lapsed)
        shot("gaps_lapsed_home", 1f)
        assertTrue("home", within(TAG_PAGE, again))
        assertTrue("the left menu", within(TAG_SIDE, again))
        ui { app.browse.select(Tab.LIBRARY) }
        shot("gaps_lapsed_library", 1f)
        assertTrue("the library", within(TAG_PAGE, again))
        // (with every source's together the others' would stand there without a word)
        songs()
        ui { app.browse.pickMode(BrowseMode.UNIFIED); app.browse.show(Tab.HOME, emptyList()) }
        shot("gaps_lapsed_home_all", 1.5f)
        assertTrue("the unified home", within(TAG_PAGE, again))
        ui { app.browse.show(Tab.LIBRARY, emptyList()) }
        shot("gaps_lapsed_library_all", 1.5f)
        assertTrue("the unified library", within(TAG_PAGE, again))
        // (the user's own signing out is no such thing)
        ui { app.auth.logout(); app.browse.refresh++; app.browse.pickMode(BrowseMode.SPOTIFY); app.browse.show(Tab.HOME, emptyList()) }
        shot("gaps_logged_out", 1f)
        assertTrue(findAll(words = again).isEmpty())
    }
}
