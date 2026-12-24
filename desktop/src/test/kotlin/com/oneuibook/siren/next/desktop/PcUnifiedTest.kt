package com.oneuibook.siren.next.desktop

import androidx.activity.compose.BackStack
import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.browse.UnifiedLibrary
import com.oneuibook.siren.next.browse.UnifiedPages
import com.oneuibook.siren.next.browse.YtmHome
import com.oneuibook.siren.next.browse.YtmLibraryPages
import com.oneuibook.siren.next.desktop.design.TAG_CARD
import com.oneuibook.siren.next.desktop.design.TAG_TILE
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.shell.PcActions
import com.oneuibook.siren.next.desktop.shell.TAG_ACCOUNT
import com.oneuibook.siren.next.desktop.shell.TAG_SIDE_LIST
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.UrlHttp
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ui.MenuHost
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmKeep
import java.awt.EventQueue
import java.io.File
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every source as one (통합) on the PC: the phone's pages in the PC's window, over the PC's own shared playlists and likes. */
class PcUnifiedTest : PcWindowRig() {
    private fun ui(job: () -> Unit) = EventQueue.invokeAndWait(job)
    private fun feed(name: String) = File("../next/src/test/resources/ytm/$name").readText()

    override val answers: Map<String, String> by lazy {
        fun pic(id: String) = """[{"url":"https://i.scdn.co/image/$id","width":300,"height":300}]"""
        fun album(i: Int, name: String, by: String) = """{"album":{"type":"album","id":"al$i","uri":"spotify:album:al$i","name":"$name","images":${pic("al$i")},"artists":[{"name":"$by","id":"ar$i"}],"total_tracks":5}}"""
        fun artist(i: Int, name: String) = """{"type":"artist","id":"ar$i","uri":"spotify:artist:ar$i","name":"$name","images":${pic("ar$i")}}"""
        super.answers + mapOf(
            "/me/albums?limit=50" to """{"items":[${album(1, "Harbour", "가수 2")},${album(2, "strobo", "Vaundy")}],"next":null}""",
            "/me/following?type=artist&limit=50" to """{"artists":{"items":[${artist(1, "가수 2")},${artist(2, "Vaundy")}],"next":null}}""")
    }

    /** All three sources, two playlists of the app's own, and a like from each source. */
    private fun all() {
        songs()
        signIn()
        Ytm.http = Http { _, _, _, body ->
            when (JSONObject(body ?: "{}").optString("browseId")) {
                "FEmusic_home", "FEmusic_liked_playlists" -> HttpResponse(200, feed("feed_home_signedin.json"))
                "FEmusic_explore" -> HttpResponse(200, feed("feed_explore.json"))
                else -> HttpResponse(404, """{"error":{"code":404}}""")
            }
        }
        YtmKeep.use(File(dir, "rig"))
        ui {
            check(YtmAuth.save("SAPISID=test/ONLY; HSID=x"))
            val pl = app.playlists
            val file = LocalLibrary.item(app.library.songs.first { it.album == "Harbour" })
            val three = listOf(Entry.fromItem(file)!!, Entry(id = "t1", uri = "spotify:track:t1", title = "Supernova Love", artist = "IVE", art = "https://i.scdn.co/image/b0"),
                Entry.fromTrack(Track(TrackId.of(Source.YTM, "dQw4w9WgXcQ"), "Never Gonna Give You Up", "Rick Astley", "Whenever You Need Somebody", 213_000, "https://i.scdn.co/image/yt"))!!)
            pl.addEntries(pl.create("드라이브 믹스", "")!!.id, three)
            pl.create("비 오는 날", "")
            for (e in three) pl.toggleLiked(e)
            app.browse.pickMode(BrowseMode.UNIFIED)
        }
    }

    @After fun signOut() { YtmAuth.signOut(); Ytm.http = UrlHttp; YtmKeep.clear(); YtmLibraryPages.forget(); YtmHome.askAgain() }

    private fun until(what: String, seconds: Int = 10, there: () -> Boolean) {
        val end = System.nanoTime() + seconds * 1_000_000_000L
        while (!there()) { check(System.nanoTime() < end) { "no $what" }; shot("8_waiting", 0.2f) }
    }

    @Test fun `a new install starts as it did, and the account's menu has the four places`() {
        assertEquals(BrowseMode.LOCAL, app.browse.mode)
        assertEquals(BrowseMode.entries.toList(), app.browse.modes)
        shot("8_before", 0.5f)
        press(TAG_ACCOUNT)
        shot("8_account")
        val four = (menus.shown as MenuHost.Pop).entries.filter { it.checkable }
        assertEquals(listOf("통합" to false, "이 PC의 음악" to true, "Spotify" to false, "YouTube Music" to false), four.map { it.title to it.checked })
        press(words = "통합")
        shot("8_account_picked")
        assertEquals(BrowseMode.UNIFIED, app.browse.mode)
    }

    @Test fun `home, the library and explore hold every source's`() {
        all()
        for ((w, h) in listOf(1280 to 720, 1920 to 1000, 860 to 600)) {
            ui { scene.close(); scene = window(w, h); app.browse.select(Tab.HOME) }
            shot("8_home_$w", 3f)
            assertTrue("a home of tiles and shelves", findAll(TAG_TILE).size >= 4)
            ui { app.browse.go(NavTabs.LIBRARY) }
            shot("8_library_$w", 2f)
            assertTrue(findAll(TAG_CARD).size >= 4)
            for ((kind, title) in listOf(UnifiedPages.LIKED to "좋아요 표시한 곡", UnifiedPages.PLAYLISTS to "플레이리스트", UnifiedPages.ALBUMS to "앨범", UnifiedPages.ARTISTS to "아티스트")) {
                ui { app.browse.open(Route.Listing(title, kind)) }
                shot("8_${kind.substringAfter(':')}_$w", 1.5f)
                ui { BackStack.back() }
            }
        }
        // (the album both the folder and Spotify have is one row)
        val albums = app.browse.shown.list(UnifiedLibrary.Kind.ALBUMS).rows!!
        assertEquals(listOf(Source.SPOTIFY, Source.LOCAL), albums.single { it.item.title == "Harbour" }.sources)
        // (six songs liked on Spotify, one of them in the app too, a file and one of YouTube Music's)
        ui { app.browse.open(Route.Listing("좋아요 표시한 곡", UnifiedPages.LIKED)) }
        until("likes") { app.browse.shown.likes!!.size != 3 }
        assertEquals(8, app.browse.shown.likes!!.size)
        ui { BackStack.back() }
        ui { app.browse.go(NavTabs.EXPLORE) }
        shot("8_explore", 3f)
        // (its page has a chip for each source that has it)
        ui { app.browse.openItem(albums.single { it.item.title == "Harbour" }.from(Source.LOCAL).item, null) }
        shot("8_album", 2f)
        ui { app.browse.back(); app.browse.open(Route.Settings("look_home")) }
        shot("8_settings_home", 1f)
    }

    @Test fun `the left menu has every source's lists, and its plus makes a shared playlist`() {
        all()
        until("playlists") { app.browse.shown.list(UnifiedLibrary.Kind.PLAYLISTS).rows.orEmpty().size > 3 }
        shot("8_column", 1f)
        // (the app's own first)
        val first = app.playlists.list().first { !it.liked }
        fun rows() = findAll(TAG_SIDE_LIST)
        rows().first().center.let { click(it.x, it.y) }
        shot("8_shared", 1.5f)
        assertEquals(Route.Shared(first.id), app.browse.stack().single())
        press(words = "새 공용 플레이리스트")
        shot("8_new", 1f)
        assertEquals(1, app.browse.menu.portal.size)
        ui { BackStack.back() }
        shot("8_new_closed", 1f)
        assertTrue(app.browse.menu.portal.isEmpty())
        ui { app.shell.fold(true); app.browse.app.setTheme("dark") }
        shot("8_dark_narrow", 1f)
        ui { app.shell.fold(false) }
        shot("8_dark", 1f)
    }

    @Test fun `the heart likes the song in the app and takes that back, and its menu offers the playlists`() {
        songs()
        val l = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }
        ui { app.play.playLocal(l, 0, l[0].albumKey, "Harbour") }
        shot("8_plus_before", 2f)
        val id = l[0].trackId
        assertFalse(app.playlists.isLiked(id))
        press(words = "좋아요")
        shot("8_liked", 0.5f)
        assertTrue(app.playlists.isLiked(id))
        assertTrue(app.store.value.track!!.appLiked)
        ui { app.shell.open(PanelTab.NOW) }
        shot("8_plus_panel", 1f)
        press(words = "더 보기")
        shot("8_plus_menu", 0.8f)
        press(words = "플레이리스트에 추가")
        shot("8_plus", 1.5f)
        assertNotNull(app.browse.menu.sharing)
        key(androidx.compose.ui.input.key.Key.Escape)
        shot("8_plus_shut", 0.8f)
        press(words = "좋아요 취소")
        shot("8_plus_back", 0.5f)
        assertFalse(app.playlists.isLiked(id))
        assertFalse(app.store.value.track!!.appLiked)
    }

    @Test fun `a shared playlist plays from the song tapped and is there again after a restart`() {
        songs()
        val l = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }
        lateinit var id: String
        ui {
            id = app.playlists.create("내 목록", "")!!.id
            app.playlists.addEntries(id, l.map { Entry.fromItem(LocalLibrary.item(it))!! })
            PcActions(app, {}, {}).playShared(id, 1, false)
        }
        until("song") { app.store.value.track?.id == l[1].trackId }
        assertEquals(l.map { it.trackId.value.removePrefix("local:") }, app.queueEntries().map { it.id })
        // (another start, on what this one left)
        ui { scene.close() }
        app.close()
        ui {
            app = PcApp(File(dir, "app"), Http { _, _, _, _ -> HttpResponse(404, "{}") })
            scene = window(1280, 720)
        }
        assertEquals(5, app.playlists.get(id)!!.tracks.size)
        ui { app.begin(); app.startPlayers() }
        until("queue", 20) { app.store.value.track?.id == l[1].trackId }
        assertFalse(app.store.value.playback.playing)
        assertTrue(app.play.mixed.isActive || app.queueLeft() > 0 || app.store.value.upNext.isNotEmpty())
    }
}
