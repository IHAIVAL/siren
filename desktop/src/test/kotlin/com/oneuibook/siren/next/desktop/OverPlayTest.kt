package com.oneuibook.siren.next.desktop

import android.widget.Toast
import androidx.compose.ui.geometry.Rect
import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.SearchState
import com.oneuibook.siren.next.browse.TAG_TABLE_PLAY
import com.oneuibook.siren.next.browse.TAG_TABLE_ROW
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.browse.UnifiedLibrary
import com.oneuibook.siren.next.browse.YtmHome
import com.oneuibook.siren.next.browse.YtmLibraryPages
import com.oneuibook.siren.next.core.CoreNet
import com.oneuibook.siren.next.core.ffi.NetAnswer
import com.oneuibook.siren.next.desktop.design.TAG_CARD
import com.oneuibook.siren.next.desktop.design.TAG_CARD_PLAY
import com.oneuibook.siren.next.desktop.design.TAG_OVER_PLAY
import com.oneuibook.siren.next.desktop.design.TAG_TILE
import com.oneuibook.siren.next.desktop.screens.home.TAG_HOME_SONG
import com.oneuibook.siren.next.desktop.screens.search.TAG_SEARCH_ROW
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.UrlHttp
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmKeep
import com.oneuibook.siren.next.ytm.YtmStream
import java.awt.EventQueue
import java.awt.event.MouseEvent
import java.io.File
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The ▶ that comes over a cover or a row with the mouse plays when it is pressed (user 12-26: "PC판에 팝업으로 나오는 재생버튼은 싹 다
 * 구라네, 안눌림"): on every page that has one, of every source, and whichever way the window hands the press on ([Touch]).
 */
class OverPlayTest : PcWindowRig() {
    /** [drags]: "마우스로 끌어서 스크롤" is on, and the mouse's press goes on as a finger's. [held]: how long the button is down. */
    private enum class Way(val drags: Boolean, val finger: Boolean, val held: Float) {
        MOUSE(false, false, 0.15f), MOUSE_THAT_DRAGS(true, false, 0.1f), MOUSE_THAT_DRAGS_SLOWLY(true, false, 0.35f), FINGER(false, true, 0.2f)
    }

    private fun ui(job: () -> Unit) = EventQueue.invokeAndWait(job)
    private fun feed(name: String) = File("../next/src/test/resources/ytm/$name").readText()
    override val soloist by lazy { SoloistStage(File(dir, "app")) }
    private val id = "0123456789abcdef-89abcdef_01234567"
    private val play = "PUT /me/player/play?device_id=$id"

    override val answers: Map<String, String> by lazy {
        val all = super.answers
        fun list(path: String) = JSONObject(all.getValue(path)).getJSONArray("items")
        val songs = list("/me/top/tracks?limit=50&time_range=short_term")
        val albums = (0 until songs.length()).map { songs.getJSONObject(it).getJSONObject("album") }
        all + mapOf("/me/player/devices" to """{"devices":[{"id":"$id","name":"${Pc.connectName}","type":"Speaker","is_active":false,"is_restricted":false}]}""",
            "/me/player/play?device_id=$id" to "{}",
            "/me/albums?limit=50" to """{"items":[${albums.joinToString { """{"added_at":"2026-01-01T00:00:00Z","album":$it}""" }}],"next":null,"total":6}""",
            SearchState.PATH + "vaundy" to """{"tracks":{"items":$songs},"albums":{"items":$albums},"artists":{"items":[]},"playlists":{"items":${list("/me/playlists?limit=50")}}}""")
    }

    /** All three sources; Spotify plays in Soloist, and YouTube refuses its songs. */
    private fun ready() {
        songs()
        signIn()
        soloist.given()
        Ytm.http = Http { _, _, _, body ->
            when (JSONObject(body ?: "{}").optString("browseId")) {
                "FEmusic_home", "FEmusic_liked_playlists" -> HttpResponse(200, feed("feed_home_signedin.json"))
                else -> HttpResponse(404, """{"error":{"code":404}}""")
            }
        }
        YtmStream.startOver(CoreNet.madeUp { NetAnswer(200, emptyList(), """{"playabilityStatus":{"status":"UNPLAYABLE","reason":""}}""".toByteArray()) }, beside = false, premium = false)
        YtmKeep.use(File(dir, "rig"))
        ui {
            check(YtmAuth.save("SAPISID=test/ONLY; HSID=x"))
            val pl = app.playlists
            pl.addEntries(pl.create("드라이브 믹스", "")!!.id, app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }.map { Entry.fromItem(LocalLibrary.item(it))!! })
            pl.create("빈 목록", "")
            app.device.begin(true)
            // (as when the app begins)
            Toast.shown = { app.browse.menu.say(it) }
            scene.close()
            scene = window(1600, HIGH)
            app.browse.pickMode(BrowseMode.UNIFIED)
        }
        until("Soloist") { app.soloist.ready }
    }

    @After fun signOut() { YtmAuth.signOut(); Ytm.http = UrlHttp; YtmKeep.clear(); YtmLibraryPages.forget(); YtmHome.askAgain(); YtmStream.startOver(); Toast.shown = {} }

    private fun until(what: String, there: () -> Boolean) {
        val end = System.nanoTime() + 20_000_000_000
        while (!there()) { check(System.nanoTime() < end) { "no $what" }; pass(0.1f) }
    }

    private val title get() = app.store.value.track?.title
    private fun spotify() = play in asked

    /** Where what is marked [tag] and says [name] stands, all of it in the window. */
    private fun place(tag: String, name: String): Rect {
        fun there(): Rect? { val says = findAll(words = name); return findAll(tag).firstOrNull { r -> r.bottom < HIGH - 110 && says.any { r.contains(it.center) } } }
        val end = System.nanoTime() + 20_000_000_000
        while (true) {
            there()?.let { return it }
            if (System.nanoTime() > end) { shot("over_missing", 0.1f); throw AssertionError("no $name in $tag, only ${parts(tag).map { it.first }}") }
            pass(0.1f)
        }
    }

    /** The same once it has stood there for a second: a page that still gets its rows would move under the pointer. */
    private fun still(tag: String, name: String): Rect {
        var at = place(tag, name)
        while (true) { pass(1f); val now = place(tag, name); if (now == at) return at; at = now }
    }

    /**
     * The mouse comes over what is marked [tag] and says [name], and the [button] that comes there is pressed in every [Way]; [played]: the right thing plays.
     * [fresh] comes before each press; [again]: the button is still there for a second one.
     */
    private fun plays(tag: String, name: String, button: String, again: Boolean = true, fresh: () -> Unit = { app.forgetSaid(); app.store.update { PlayerState() } }, played: () -> Boolean) {
        if (!again) ui(fresh)
        still(tag, name)
        val page = app.browse.stack()
        for (way in Way.entries) {
            val what = "$name in $tag, $way"
            ui { app.prefs.edit().putBoolean(Touch.AS_FINGER, way.drags).apply() }
            if (!again) { ui(fresh); pass(0.5f) }
            val at = place(tag, name)
            java(MouseEvent.MOUSE_MOVED, at.left - 4f, at.top - 4f)
            pass(0.2f)
            java(MouseEvent.MOUSE_MOVED, at.left + 12f, at.center.y)
            pass(0.2f)
            val to = findAll(button).singleOrNull()?.takeIf { at.contains(it.center) } ?: throw AssertionError("$what: no button comes with the mouse")
            java(MouseEvent.MOUSE_MOVED, to.center.x, to.center.y)
            pass(0.1f)
            // (pressed again without a move of the mouse: it is still there)
            repeat(if (way.finger || !again) 1 else 2) { time ->
                ui { asked.clear(); if (again) fresh() }
                java(MouseEvent.MOUSE_PRESSED, to.center.x, to.center.y, way.finger)
                pass(way.held)
                assertEquals("$what: the button goes from under the press", 1, findAll(button).size)
                java(MouseEvent.MOUSE_RELEASED, to.center.x, to.center.y, way.finger)
                val end = System.nanoTime() + 5_000_000_000
                do pass(0.1f) while (!played() && System.nanoTime() < end)
                assertTrue("$what, press ${time + 1}: it plays $title, asked $asked", played())
                assertEquals("$what: the press went through to what lies under it", page, app.browse.stack())
            }
        }
        ui { app.prefs.edit().putBoolean(Touch.AS_FINGER, false).apply() }
        java(MouseEvent.MOUSE_MOVED, 2f, HIGH - 5f)
    }

    @Test fun `on the home, in the library and on this PC's page it plays`() {
        ready()
        plays(TAG_TILE, "밤양갱", TAG_OVER_PLAY) { spotify() }
        plays(TAG_CARD, "Workout", TAG_CARD_PLAY) { spotify() }
        plays(TAG_CARD, "드라이브 믹스", TAG_CARD_PLAY) { title == "노래 6" }
        plays(TAG_HOME_SONG, "밤양갱", TAG_OVER_PLAY) { spotify() }
        plays(TAG_HOME_SONG, "Supernova", TAG_OVER_PLAY) { title == "Supernova" }
        shot("over_home", 0.2f)
        ui { app.browse.go(NavTabs.LIBRARY) }
        plays(TAG_CARD, "Workout", TAG_CARD_PLAY) { spotify() }
        plays(TAG_CARD, "드라이브 믹스", TAG_CARD_PLAY) { title == "노래 6" }
        // (nothing is in it: that is said)
        plays(TAG_CARD, "빈 목록", TAG_CARD_PLAY) { app.said == EMPTY && findAll(words = EMPTY).isNotEmpty() }
        // (and seen, on a page as white as its box: the shadow begins right under it)
        val said = shot("over_empty", 0.3f)
        val words = findAll(words = EMPTY).first()
        fun grey(y: Int) = said.getColor(words.center.x.toInt(), y) and 0xFF
        val end = words.bottom.toInt() + 11
        assertTrue("${(end - 3..end + 5).map(::grey)}", grey(end - 1) > 0xFA && (end..end + 5).all { grey(it) < 0xE6 })
        ui { app.browse.pickMode(BrowseMode.LOCAL); app.browse.select(Tab.HOME) }
        plays(TAG_CARD, "새벽 산책", TAG_CARD_PLAY) { title == "노래 1" }
    }

    @Test fun `in a search, a song table and the queue it plays`() {
        ready()
        ui { app.browse.search.submit("vaundy"); app.browse.select(Tab.SEARCH) }
        plays(TAG_CARD, "Workout", TAG_CARD_PLAY) { spotify() }
        plays(TAG_SEARCH_ROW, "밤양갱", TAG_OVER_PLAY) { spotify() }
        shot("over_search", 0.2f)
        until("the playlists") { app.browse.shown.list(UnifiedLibrary.Kind.PLAYLISTS).rows.orEmpty().any { it.item.uri == "spotify:playlist:p1" } }
        ui { app.browse.openItem(app.browse.shown.list(UnifiedLibrary.Kind.PLAYLISTS).rows!!.first { it.item.uri == "spotify:playlist:p1" }.item, null) }
        plays(TAG_TABLE_ROW, "アイドル", TAG_TABLE_PLAY) { spotify() }
        val l = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo }
        ui { app.shell.open(PanelTab.QUEUE) }
        // (a song that plays leaves the queue, so it is made anew for each press)
        plays("queue_1", "노래 8", TAG_OVER_PLAY, again = false, fresh = { app.play.playLocal(l, 0, l[0].albumKey, "Harbour") }) { title == "노래 8" }
        shot("over_queue", 0.2f)
    }

    @Test fun `a finger alone brings no button, and what else comes with the mouse stays under a press too`() {
        ready()
        val at = still(TAG_CARD, "드라이브 믹스")
        java(MouseEvent.MOUSE_PRESSED, at.center.x, at.center.y, finger = true)
        pass(0.2f)
        assertTrue(findAll(TAG_CARD_PLAY).isEmpty())
        java(MouseEvent.MOUSE_RELEASED, at.center.x, at.center.y, finger = true)
        until("its page") { app.browse.stack().size == 1 }
        ui { app.browse.back(); app.prefs.edit().putBoolean(Touch.AS_FINGER, true).apply() }
        // (⋯ at the end of a song's row)
        val row = still(TAG_HOME_SONG, "밤양갱")
        java(MouseEvent.MOUSE_MOVED, row.center.x, row.center.y)
        pass(0.2f)
        val more = findAll(words = "더 보기").single { row.contains(it.center) }.center
        java(MouseEvent.MOUSE_MOVED, more.x, more.y)
        pass(0.1f)
        java(MouseEvent.MOUSE_PRESSED, more.x, more.y)
        pass(0.2f)
        java(MouseEvent.MOUSE_RELEASED, more.x, more.y)
        until("the row's menu") { app.browse.menu.item?.title == "밤양갱" }
    }

    private companion object {
        const val EMPTY = "아직 곡이 없는 플레이리스트예요. 곡을 먼저 추가해 주세요."
        /** The window's height: room for the home's playlists also under a shelf of mixes, which comes when other tests have played songs. */
        const val HIGH = 2200
    }
}
