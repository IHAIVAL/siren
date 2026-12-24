package com.oneuibook.siren.next.desktop

import androidx.activity.compose.BackStack
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.layout.PlateauRows
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.state.Panel
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ui.Dock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.EventQueue
import java.io.File
import java.util.concurrent.Executors

/** The window's layouts ([PcWindowRig]). */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class PcShellTest : PcWindowRig() {
    @Test fun `the first start leads to the user's own folders`() {
        assertTrue(colours(shot("first_start")) > 20)
        EventQueue.invokeAndWait { app.browse.open(Route.Settings("main")) }
        assertTrue(colours(shot("settings")) > 20)
        assertTrue(app.browse.stack().isNotEmpty())
        EventQueue.invokeAndWait { BackStack.back() }
        assertTrue(app.browse.stack().isEmpty())
        for (p in listOf("account", "guide", "appearance", "playback", "sound", "lyrics", "about")) {
            EventQueue.invokeAndWait { app.browse.open(Route.Settings(p)) }
            assertTrue(p, colours(shot("settings_$p", 0.8f)) > 20)
            EventQueue.invokeAndWait { BackStack.back() }
        }
    }

    @Test fun `a song of the user's plays beside the pages, with its cover and menus`() {
        songs()
        assertTrue(colours(shot("home_files")) > 100)
        EventQueue.invokeAndWait { app.browse.select(Tab.LIBRARY) }
        shot("library_files")
        EventQueue.invokeAndWait { app.browse.select(Tab.ALBUMS) }
        shot("albums_files")
        val l = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }
        EventQueue.invokeAndWait { app.play.playLocal(l, 0, l[0].albumKey, "Harbour") }
        val b = shot("player_files", 3f)
        assertEquals(l[0].trackId, app.store.value.track?.id)
        // (the cover and its mirror fill the player's third)
        assertTrue("${colours(b, 900)}", colours(b, 900) > 300)
        // (⋮ of the player)
        tap(1244f, 32f)
        shot("player_more")
        EventQueue.invokeAndWait { BackStack.back() }
        shot("player_again")
    }

    @Test fun `layout 2 has the places above and the library at the left, layout 1 the bar below`() {
        songs()
        EventQueue.invokeAndWait { app.layout.choose(2) }
        shot("2_home")
        // (the first album in the library's column, then back and forward in the row)
        tap(140f, 150f)
        shot("2_album")
        val page = app.browse.stack().single()
        EventQueue.invokeAndWait { BackStack.back() }
        assertTrue(app.browse.stack().isEmpty())
        shot("2_back", 1f)
        assertTrue(app.trail.hasForward)
        tap(FORWARD, 38f)
        assertEquals(listOf(page), app.browse.stack().toList())
        // (another place, and back to the page left there, as a browser does)
        shot("2_forward", 0.3f)
        EventQueue.invokeAndWait { app.browse.go(NavTabs.EXPLORE) }
        shot("2_explore")
        tap(BACK, 38f)
        assertEquals(Tab.HOME to listOf(page), app.browse.tab to app.browse.stack().toList())
        shot("2_back_home", 0.3f)
        tap(FORWARD, 38f)
        assertEquals(Tab.EXPLORE, app.browse.tab)
        // (Ctrl+K, and what is typed is searched for)
        EventQueue.invokeAndWait { app.layout.search(app.browse); app.browse.search.type("Harbour") }
        shot("2_search", 2f)
        assertEquals(Tab.SEARCH, app.browse.tab)
        EventQueue.invokeAndWait { app.browse.closeSearch(); app.browse.select(Tab.HOME) }
        val l = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }
        EventQueue.invokeAndWait { app.play.playLocal(l, 0, l[0].albumKey, "Harbour") }
        shot("2_player", 3f)
        EventQueue.invokeAndWait { app.browse.accountOpen = true }
        shot("2_account")
        // (a press on the library beside the open card only closes the card)
        tap(140f, 200f)
        assertTrue(!app.browse.accountOpen)
        assertEquals(listOf(page), app.browse.stack().toList())
        EventQueue.invokeAndWait { app.layout.narrow(true) }
        shot("2_narrow")
        EventQueue.invokeAndWait { app.browse.open(Route.Settings("appearance")) }
        shot("2_settings")
        EventQueue.invokeAndWait { app.layout.narrow(false); app.layout.choose(1) }
        shot("2_to_1")
        val again = PcLayout(app.prefs)
        assertEquals(1 to false, again.kind to again.narrow)
    }

    @Test fun `layout 2 is the first choice, with the user's Spotify library in its column`() {
        assertEquals(2, first)
        EventQueue.invokeAndWait { app.layout.choose(first) }
        signIn()
        shot("3_home", 3f)
        assertTrue("$asked", "GET /me/playlists?limit=50" in asked)
        // (the first playlist, under the liked songs)
        tap(140f, 206f)
        shot("3_playlist", 2f)
        assertEquals("p1", (app.browse.stack().single() as Route.Detail).item.id)
        // (＋: a new one, by its name)
        tap(196f, 38f)
        shot("3_new", 1f)
        EventQueue.invokeAndWait { BackStack.back() }
        shot("3_new_closed", 1f)
        assertEquals(1, app.browse.stack().size)
        val t = Track(TrackId.of(Source.SPOTIFY, "t1"), "Supernova Love", "IVE", "I've IVE", 201_000, "https://i.scdn.co/image/b1")
        EventQueue.invokeAndWait { app.store.update { it.copy(track = t) } }
        shot("3_player", 3f)
        // (lyrics open: the pages are a third, the library its covers and the search field its glass)
        EventQueue.invokeAndWait { motion.run(motion.lyrics, 1f) }
        shot("3_lyrics", 2f)
        tap(PcLayout.COVERS + 4 + 8 + 88 + 4 + 104 + 22, 38f)
        shot("3_lyrics_search", 1f)
        assertEquals(Tab.SEARCH, app.browse.tab)
    }

    @Test fun `YouTube Music asks for its account in its pages, its library and the settings`() {
        EventQueue.invokeAndWait { app.layout.choose(2); app.browse.pickSource(Source.YTM); app.browse.select(Tab.LIBRARY) }
        assertTrue(colours(shot("5_ytm_library", 2f)) > 20)
        EventQueue.invokeAndWait { app.browse.open(Route.Settings("ytm_account")) }
        assertTrue(colours(shot("5_ytm_account", 1f)) > 20)
        // (no browser engine here: said, nothing opened)
        EventQueue.invokeAndWait { PcActions(app, {}, {}).signIn(Source.YTM) }
        shot("5_ytm_sign_in", 1f)
        val t = Track(TrackId.of(Source.YTM, "dQw4w9WgXcQ"), "Never Gonna Give You Up", "Rick Astley", "Whenever You Need Somebody", 213_000, null, artistId = "UCx")
        EventQueue.invokeAndWait { app.store.update { it.copy(track = t, fileQuality = Quality("Opus", 256, 0, 48f)) } }
        shot("5_ytm_player", 3f)
    }

    @Test fun `layout 2 in other windows and in the dark`() {
        songs()
        val l = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }
        EventQueue.invokeAndWait { app.layout.choose(2); app.browse.app.setTheme("dark"); app.play.playLocal(l, 0, l[0].albumKey, "Harbour") }
        shot("4_dark", 3f)
        for ((w, h) in listOf(1440 to 900, 900 to 700, 700 to 720)) {
            EventQueue.invokeAndWait { scene.close(); scene = window(w, h) }
            assertTrue(colours(shot("4_${w}x$h", 3f)) > 100)
        }
    }

    /** Lines of a song's own, a second and a half each. */
    private fun sing() = EventQueue.invokeAndWait {
        val lines = listOf("Every street is a river now", "And we are lanterns drifting down", "Say my name when the signal clears", "I'll be the first one at the door",
            "Hold on, the morning is close", "Open your eyes and let it in", "The city hums, and so do we", "Nothing here is out of tune")
        app.lyrics = LyricsStore(File(dir, "lyrics"), Executors.newSingleThreadExecutor(), { _, _ ->
            Lyrics(lines.mapIndexed { i, t -> Line(i * 1500L, i * 1500L + 1400, t, trans = "모든 거리가 이제 강이 되고") }, true, "test")
        })
    }

    @Test fun `the player put away leaves its bar beside the library, and a press on it brings it back`() {
        songs()
        EventQueue.invokeAndWait { app.browse.select(Tab.SONGS); app.play.playLocal(app.library.songs, 0) }
        // (a small window, a monitor whose library is open, one too low for a tablet's bar, and layout 1, which has no library)
        for ((w, h, kind) in listOf(Triple(1008, 681, 2), Triple(1920, 1000, 2), Triple(1280, 480, 2), Triple(1280, 720, 1))) {
            val name = "away_${kind}_${w}x$h"
            EventQueue.invokeAndWait { scene.close(); app.layout.choose(kind); scene = window(w, h) }
            shot(name + "_up", 1f)
            // (a window without room for both has it put away already)
            if (motion.open.targetValue > 0f) assertTrue(name, key(Key.Escape))
            shot(name, 1.2f)
            assertEquals(name, 0f, motion.open.value, 0f)
            val left = if (kind == 1) 0f else PcLayout.library(w.toFloat(), w.toFloat(), false)
            val bar = Dock.drawn!!
            val music = bar.mini
            assertTrue("$name: no music bar", music != null)
            assertTrue("$name: $music over ${bar.pill}", music!!.l >= bar.pill.r || music.b <= bar.pill.t)
            assertTrue("$name: $music", music.w > 200f && left + music.r <= w)
            // (the player comes out of it, and goes back into it)
            val from = Dock.spot(WindowSpec(w.toFloat(), h.toFloat(), displayLong = w.toFloat(), displayShort = h.toFloat(), density = 1f, statusBar = false), start = left).bar
            assertEquals(name, left + music.l, from.l, 0.5f); assertEquals(name, left + music.r, from.r, 0.5f); assertEquals(name, music.t, from.t, 0.5f)
            click(left + music.cx, music.cy)
            shot(name + "_again", 1f)
            assertEquals(name, 1f, motion.open.value, 0f)
        }
    }

    @Test fun `layout 3 plays along the foot, with the lyrics and the queue in a panel at the right`() {
        songs()
        sing()
        EventQueue.invokeAndWait { app.layout.choose(3) }
        shot("5_empty")
        val l = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }
        EventQueue.invokeAndWait { app.play.playLocal(l, 0, l[0].albumKey, "Harbour") }
        shot("5_home", 3f)
        // (it plays, and the player stays shut under its row)
        assertEquals(0f, motion.open.value)
        press(PlateauRows.Part.NEXT)
        shot("5_next", 0.5f)
        assertEquals(l[1].trackId, app.store.value.track?.id)
        press(PlateauRows.Part.WORDS)
        shot("5_lyrics", 2.5f)
        assertEquals(Panel.LYRICS, motion.panel())
        press(PlateauRows.Part.QUEUE)
        shot("5_queue")
        assertEquals(Panel.QUEUE, motion.panel())
        EventQueue.invokeAndWait { motion.show(Panel.INFO) }
        shot("5_info")
        // (back closes it before the pages go anywhere)
        val tab = app.browse.tab
        EventQueue.invokeAndWait { BackStack.back(); BackStack.back() }
        shot("5_shut")
        assertEquals(null to tab, motion.panel() to app.browse.tab)
        // (the cover opens the player over the window, with what was open)
        press(PlateauRows.Part.WORDS)
        shot("5_lyrics_again")
        press(PlateauRows.Part.COVER)
        shot("5_opening", 0.12f)
        shot("5_open", 2f)
        assertEquals(1f, motion.open.value)
        EventQueue.invokeAndWait { BackStack.back() }
        shot("5_open_cover")
        assertEquals(1f to 0f, motion.open.value to motion.lyrics.value)
        EventQueue.invokeAndWait { BackStack.back() }
        shot("5_closed")
        assertEquals(0f, motion.open.value)
        // (how loud: tapped in the middle of its line, and kept)
        val v = rowPart(PlateauRows.Part.VOLUME)
        tap(v.first, v.second)
        assertEquals(0.5f, app.volume, 0.02f)
        assertEquals(app.volume, app.prefs.getFloat("pc_volume", 1f))
        shot("5_volume", 0.5f)
    }

    @Test fun `what another device plays is shown with its name, and the list of devices has this PC first`() {
        signIn()
        val item = org.json.JSONObject(answers.getValue("/me/top/tracks?limit=50&time_range=short_term")).getJSONArray("items").getJSONObject(1)
        val player = org.json.JSONObject("""{"device":{"id":"phone1","name":"거실 폰","type":"Smartphone","is_active":true,"is_restricted":false,"volume_percent":50},
            "is_playing":true,"progress_ms":61000,"currently_playing_type":"track","shuffle_state":false,"repeat_state":"off"}""").put("item", item)
        for (layout in 1..3) {
            EventQueue.invokeAndWait { app.layout.choose(layout); app.connect.applyApi(player, android.os.SystemClock.elapsedRealtime()) }
            shot("7_remote_$layout", 2f)
        }
        assertEquals("거실 폰" to true, app.store.value.output.run { name to remote })
        press(PlateauRows.Part.DEVICE)
        shot("7_devices", 1f)
        assertTrue("$asked", asked.any { it == "GET /me/player/devices" })
    }

    @Test fun `the song, the page and the open lyrics stay as the layout is chosen`() {
        songs()
        sing()
        val l = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }
        EventQueue.invokeAndWait { app.layout.choose(2); app.play.playLocal(l, 0, l[0].albumKey, "Harbour"); app.browse.open(Route.Settings("appearance")) }
        shot("6_two", 2f)
        EventQueue.invokeAndWait { motion.toggleLyrics() }
        shot("6_two_lyrics", 2f)
        val page = app.browse.stack().toList()
        EventQueue.invokeAndWait { app.layout.choose(3) }
        shot("6_to_three", 0.04f)
        shot("6_three")
        assertEquals(0f to Panel.LYRICS, motion.open.value to motion.panel())
        EventQueue.invokeAndWait { app.layout.choose(1) }
        shot("6_one")
        assertEquals(listOf(1f, 0f, 1f), listOf(motion.open.value, motion.expand.value, motion.lyrics.value))
        assertEquals(page, app.browse.stack().toList())
        assertEquals(l[0].trackId, app.store.value.track?.id)
        // (the whole window stays the whole window)
        EventQueue.invokeAndWait { motion.run(motion.expand, 1f) }
        shot("6_one_full")
        EventQueue.invokeAndWait { app.layout.choose(3) }
        shot("6_three_full")
        assertEquals(1f, motion.open.value)
    }

    @Test fun `layout 3 in other windows and in the dark`() {
        songs()
        sing()
        val l = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }
        EventQueue.invokeAndWait { app.layout.choose(3); app.browse.app.setTheme("dark"); app.play.playLocal(l, 0, l[0].albumKey, "Harbour") }
        shot("7_dark", 3f)
        EventQueue.invokeAndWait { motion.toggleLyrics() }
        shot("7_dark_lyrics", 2f)
        for ((w, h) in listOf(1440 to 900, 960 to 700, 840 to 600, 700 to 720)) {
            EventQueue.invokeAndWait { scene.close(); scene = window(w, h) }
            assertTrue(colours(shot("7_${w}x$h", 3f)) > 100)
        }
        EventQueue.invokeAndWait { app.browse.app.setTheme("light"); scene.close(); scene = window(960, 700) }
        shot("7_light", 1f)
        EventQueue.invokeAndWait { motion.toggleLyrics() }
        shot("7_light_lyrics", 2f)
    }

    @Test fun `the library gives way to the pages`() {
        assertEquals(PcLayout.LIBRARY, PcLayout.library(1280f, 853f, false))
        assertEquals(PcLayout.COVERS, PcLayout.library(1280f, 853f, true))
        assertEquals(PcLayout.COVERS, PcLayout.library(1000f, 1000f, false))
        // (lyrics open: the pages are a third)
        assertEquals(PcLayout.COVERS, PcLayout.library(1280f, 427f, false))
    }

    private companion object {
        /** The row's first two buttons beside the open library, across. */
        const val BACK = PcLayout.LIBRARY + 4 + 8 + 22
        const val FORWARD = BACK + 44
    }
}
