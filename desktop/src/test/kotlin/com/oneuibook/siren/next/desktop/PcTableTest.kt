package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventType
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.SpotifyEdit
import com.oneuibook.siren.next.browse.SpotifyListFake
import com.oneuibook.siren.next.browse.TAG_DESK_MORE
import com.oneuibook.siren.next.browse.TAG_DESK_STRIP
import com.oneuibook.siren.next.browse.TAG_PLAYING_BARS
import com.oneuibook.siren.next.browse.TAG_TABLE_NAMES
import com.oneuibook.siren.next.browse.TAG_TABLE_PINNED
import com.oneuibook.siren.next.browse.TAG_TABLE_PLAY
import com.oneuibook.siren.next.browse.TAG_TABLE_ROW
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.core.CoreNet
import com.oneuibook.siren.next.core.ffi.NetAnswer
import com.oneuibook.siren.next.core.ffi.writeTestWav
import com.oneuibook.siren.next.desktop.screens.search.TAG_SEARCH_KIND
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.UrlHttp
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.MenuHost
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmStream
import org.jetbrains.skia.Bitmap
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.EventQueue
import java.io.File
import java.text.Collator

/** The song table and its page's head in the PC's window, under the mouse, the keyboard and a finger (docs/PC_REBUILD_PLAN.md R2). */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class PcTableTest : PcWindowRig() {
    private fun ui(job: () -> Unit) = EventQueue.invokeAndWait(job)

    /** Every song of the folders, by its title: its column's name is pressed once. */
    private fun byTitle(): List<String> {
        songs()
        ui { app.browse.select(Tab.SONGS) }
        shot("t_own")
        title()
        shot("t_by_title", 0.5f)
        return app.library.songs.map { it.title }.sortedWith(Collator.getInstance())
    }

    /** One of the user's own playlists: 노래 6 to 노래 10. */
    private fun shared(more: Int = 0): String {
        songs()
        lateinit var id: String
        ui {
            id = app.playlists.create("같이 듣는 목록", "")!!.id
            val l = app.library.songs.filter { it.album == "Harbour" }.sortedBy { it.trackNo } + app.library.songs.filter { it.album != "Harbour" }.sortedBy { it.title }.take(more)
            app.playlists.addEntries(id, l.map { Entry.fromItem(LocalLibrary.item(it))!! })
            app.browse.open(Route.Shared(id))
        }
        shot("t_shared")
        return id
    }
    private fun titles(id: String) = app.playlists.get(id)!!.tracks.map { it.title.removePrefix("노래 ").toInt() }
    private val playing get() = app.store.value.track?.title
    private fun plays(title: String) { shot("t_plays", 0.4f); assertEquals(title, playing) }

    private fun reddish(b: Bitmap, x: Int, y: Int) = b.getColor(x, y).let { (it shr 16 and 255) - (it shr 8 and 255) > 12 }
    /** The rows, 0 the first, that are drawn as picked. */
    private fun lit(b: Bitmap, rows: Int = 9) = (0 until rows).filter { reddish(b, 480, row(it).toInt()) }

    @Test fun `a click picks a song and a second plays it, and a finger's tap plays it at once`() {
        val l = byTitle()
        click(700f, row(2))
        assertEquals(listOf(2), lit(shot("t_picked", 0.4f)))
        assertNull(playing)
        click(700f, row(2))
        plays(l[2])
        // (what goes on is what the table shows)
        assertEquals(l.drop(2), app.queueEntries().map { it.title })
        tap(500f, row(4))
        plays(l[4])
        // (▶ in the number's place under the mouse)
        mouse(PointerEventType.Move, 500f, row(1))
        shot("t_hover", 0.4f)
        press(TAG_TABLE_PLAY)
        plays(l[1])
    }

    @Test fun `the columns' names put the songs in order, and the choice stays`() {
        val l = byTitle()
        assertEquals("title", app.browse.prefs.getString("lsort_list", null))
        title()
        shot("t_title_down", 0.5f)
        twice(700f, row(0))
        plays(l.last())
        assertEquals(l.reversed(), app.queueEntries().map { it.title })
    }

    @Test fun `Ctrl and Shift pick more, and their menu is for all of them`() {
        val l = byTitle()
        click(700f, row(1))
        click(700f, row(3), shift = true)
        assertEquals(listOf(1, 2, 3), lit(shot("t_three", 0.4f)))
        click(700f, row(2), ctrl = true)
        click(700f, row(6), ctrl = true)
        assertEquals(listOf(1, 3, 6), lit(shot("t_some", 0.4f)))
        click(700f, row(3), right = true)
        shot("t_some_menu", 0.8f)
        val pop = menus.shown as MenuHost.Pop
        assertEquals(listOf("재생", "다음에 재생", "재생목록에 추가", "공용 플레이리스트에 추가"), pop.entries.map { it.title })
        ui { pop.entries[0].run() }
        plays(l[1])
        assertEquals(listOf(l[1], l[3], l[6]), app.queueEntries().map { it.title })
        key(Key.Escape)
        shot("t_some_done", 0.6f)
        // (the right button beside them picks the one it is on)
        click(500f, row(5), right = true)
        shot("t_one_menu", 0.6f)
        assertEquals(listOf(5), lit(shot("t_one", 0.4f)).filter { it == 1 || it == 3 || it == 5 || it == 6 })
        assertTrue((menus.shown as MenuHost.Pop).entries.size > 4)
    }

    @Test fun `the keyboard goes through the songs`() {
        val l = byTitle()
        assertTrue(key(Key.DirectionDown))
        assertEquals(listOf(0), lit(shot("t_key_first", 0.4f)))
        key(Key.DirectionDown); key(Key.DirectionDown); key(Key.DirectionUp)
        assertEquals(listOf(1), lit(shot("t_key_second", 0.4f)))
        key(Key.DirectionDown, shift = true); key(Key.DirectionDown, shift = true)
        assertEquals(listOf(1, 2, 3), lit(shot("t_key_shift", 0.4f)))
        assertTrue(key(Key.Enter))
        plays(l[3])
        key(Key.MoveEnd)
        shot("t_key_end", 0.6f)
        key(Key.Enter)
        plays(l.last())
        key(Key.MoveHome)
        shot("t_key_home", 0.6f)
        key(Key.Enter)
        plays(l.first())
        assertTrue(key(Key.A, ctrl = true))
        assertTrue(lit(shot("t_key_all", 0.4f), 5).size >= 4)
        // (a list that nothing can be taken out of)
        assertFalse(key(Key.Delete))
    }

    @Test fun `Ctrl+F finds songs in the list`() {
        val l = byTitle()
        assertTrue(key(Key.F, ctrl = true))
        shot("t_find", 0.4f)
        assertTrue(app.desk.typing)
        write("harbour")
        shot("t_found", 0.6f)
        // (Space is a letter here; ↓ goes on into the songs)
        key(Key.DirectionDown)
        assertEquals(listOf(0), lit(shot("t_found_first", 0.4f), 5))
        assertFalse(app.desk.typing)
        key(Key.Enter)
        val five = l.filter { it.removePrefix("노래 ").toInt() in 6..10 }
        plays(five[0])
        assertEquals(five, app.queueEntries().map { it.title })
        key(Key.F, ctrl = true)
        shot("t_find_again", 0.4f)
        write("zzz")
        shot("t_found_none", 0.6f)
        // (Esc empties it, and then leaves it)
        key(Key.Escape)
        assertTrue(app.desk.typing)
        shot("t_find_empty", 0.4f)
        key(Key.Escape)
        shot("t_find_left", 0.4f)
        assertFalse(app.desk.typing)
        assertEquals(Tab.SONGS, app.browse.tab)
    }

    @Test fun `songs of the user's own playlist are drawn to another place`() {
        val id = shared()
        assertEquals(listOf(6, 7, 8, 9, 10), titles(id))
        // (the first one under the third)
        draw(500f, row(0), row(2) + 14f, finger = false)
        shot("t_moved", 0.5f)
        assertEquals(listOf(7, 8, 6, 9, 10), titles(id))
        assertNull(app.desk.carried)
        // (two together to the top)
        click(500f, row(2)); click(500f, row(4), ctrl = true)
        mouse(PointerEventType.Move, 500f, row(4))
        mouse(PointerEventType.Press, 500f, row(4), left = true)
        for (i in 1..8) { mouse(PointerEventType.Move, 500f, row(4) + (row(0) - 14f - row(4)) * i / 8, left = true); shot("t_carried", 0.05f) }
        shot("t_carried", 0.3f)
        assertEquals(2, app.desk.carried?.count)
        mouse(PointerEventType.Release, 500f, row(0) - 14f, left = true)
        shot("t_moved_two", 0.5f)
        assertEquals(listOf(6, 10, 7, 8, 9), titles(id))
        // (let go where it was, and a finger drawn over them: nothing goes)
        draw(500f, row(1), row(1) + 12f, finger = false)
        draw(500f, row(3), row(1), finger = true)
        shot("t_not_moved", 0.5f)
        assertEquals(listOf(6, 10, 7, 8, 9), titles(id))
        // (in another order there is no place to take them to)
        title()
        shot("t_shared_sorted", 0.4f)
        draw(500f, row(0), row(3), finger = false)
        assertNull(app.desk.carried)
        assertEquals(listOf(6, 10, 7, 8, 9), titles(id))
        assertNull(playing)
    }

    @Test fun `Delete takes songs out of the user's own playlist, and asks where they are several`() {
        val id = shared()
        click(500f, row(1))
        assertTrue(key(Key.Delete))
        shot("t_deleted", 0.5f)
        assertEquals(listOf(6, 8, 9, 10), titles(id))
        click(500f, row(0)); click(500f, row(2), shift = true)
        key(Key.Delete)
        shot("t_delete_asks", 0.8f)
        assertEquals(listOf(6, 8, 9, 10), titles(id))
        assertNotNull(app.browse.menu.asking)
        ui { app.browse.menu.answer(false) }
        shot("t_delete_no", 0.6f)
        assertEquals(listOf(6, 8, 9, 10), titles(id))
        key(Key.Delete)
        shot("t_delete_again", 0.6f)
        ui { app.browse.menu.answer(true) }
        shot("t_delete_yes", 0.6f)
        assertEquals(listOf(10), titles(id))
    }

    /** The user's playlist on Spotify, "곡 1" to "곡 6", or [owner]'s, on its page. */
    private fun onSpotify(owner: String = "me"): SpotifyListFake {
        val list = SpotifyListFake("p9", (1..6).toList(), owner)
        var there = true
        spotifyKeeps = { m, p, b ->
            if (m == "DELETE" && p.startsWith("/me/library?uris=spotify%3Aplaylist%3Ap9")) { there = false; HttpResponse(200, "") }
            else if (p.startsWith("/me/playlists")) HttpResponse(200, JSONObject().put("items", JSONArray(if (there) listOf(list.card) else emptyList<JSONObject>())).put("next", JSONObject.NULL).toString())
            else list.answer(m, p, b)
        }
        signIn()
        ui { app.browse.open(Route.Detail(BrowseItem("playlist", "p9", "spotify:playlist:p9", "드라이브", "Siren", "https://i.scdn.co/image/p9"))) }
        shotUntil("t_spotify") { findAll(TAG_TABLE_ROW).size == 6 }
        return list
    }
    private val edited get() = app.browse.spotifyEdits.of("spotify:playlist:p9", null)
    private fun here() = edited!!.songs.map { it.item.title.removePrefix("곡 ").toInt() }
    /** The rows from the top, as they are drawn. */
    private fun rows() = (1..6).filter { findAll(words = "곡 $it").isNotEmpty() }.sortedBy { n -> find(words = "곡 $n").top }
    private fun said() = app.browse.menu.notice?.let { app.getString(it, app.browse.menu.noticeArg) }

    @Test fun `songs of the user's playlist on Spotify are drawn to another place and taken out, there too`() {
        val list = onSpotify()
        draw(500f, row(0), row(2) + 14f, finger = false)
        shot("t_spotify_moved", 0.5f)
        assertEquals("the page has it at once", listOf(2, 3, 1, 4, 5, 6), rows())
        // (two together to the top)
        click(500f, row(3)); click(500f, row(5), ctrl = true)
        draw(500f, row(5), row(0) - 14f, finger = false)
        shot("t_spotify_moved_two", 0.5f)
        assertEquals(listOf(4, 6, 2, 3, 1, 5), rows())
        assertTrue("Spotify is not told of each: ${list.changes}", list.changes.isEmpty())
        // (Delete asks, as it goes out on Spotify, and names what it goes out of)
        click(500f, row(1)); click(500f, row(3), ctrl = true)
        key(Key.Delete)
        shot("t_spotify_ask", 0.8f)
        find(words = "Spotify에서 2곡을 뺄까요?"); find(words = "Spotify 플레이리스트 ‘드라이브’에서 빠져요")
        ui { app.browse.menu.answer(false) }
        shot("t_spotify_no", 0.5f)
        assertEquals(listOf(4, 6, 2, 3, 1, 5), rows())
        click(500f, row(1), right = true)
        shot("t_spotify_menu", 0.8f)
        assertEquals("Spotify 플레이리스트에서 빼기", (menus.shown as MenuHost.Pop).entries.last().title)
        press(words = "Spotify 플레이리스트에서 빼기")
        shot("t_spotify_ask_again", 0.6f)
        ui { app.browse.menu.answer(true) }
        shotUntil("t_spotify_out") { edited?.waits == false }
        assertEquals(listOf(4, 2, 1, 5), rows())
        assertEquals(listOf(4, 2, 1, 5), list.songs)
        assertEquals("the songs at once, then where they stand", "DELETE [s3, s6]", list.changes.first())
        assertEquals("Spotify에 저장했어요", said())
        // (one alone, from its own menu)
        click(500f, row(0), right = true)
        shot("t_spotify_one_menu", 0.8f)
        press(words = "Spotify 플레이리스트에서 빼기")
        shot("t_spotify_one_ask", 0.5f)
        ui { app.browse.menu.answer(true) }
        shotUntil("t_spotify_one_out") { list.songs.size == 3 }
        assertEquals(listOf(2, 1, 5), list.songs)
        assertNull(playing)
    }

    @Test fun `an order given to a list on Spotify is saved by itself after a rest, and what can't be is kept and sent again`() {
        val list = onSpotify()
        draw(500f, row(0), row(1) + 14f, finger = false)
        val from = System.nanoTime()
        pass(1f)
        assertTrue(list.changes.isEmpty())
        // (the rest is by the clock on the wall)
        while (list.changes.isEmpty() && System.nanoTime() - from < SpotifyEdit.REST_MS * 1_000_000 + 8_000_000_000L) pass(0.5f)
        shotUntil("t_spotify_rested") { said() != null }
        assertEquals("Spotify에 저장했어요", said())
        assertEquals(listOf(2, 1, 3, 4, 5, 6), list.songs)
        list.refuse = { HttpResponse(503, "{}") }
        click(500f, row(5)); key(Key.Delete)
        shot("t_spotify_fail_ask", 0.5f)
        ui { app.browse.menu.answer(true) }
        shotUntil("t_spotify_failed") { findAll(SpotifyEdit.TAG_AGAIN).isNotEmpty() }
        assertEquals(listOf(2, 1, 3, 4, 5), rows())
        assertEquals(6, list.songs.size)
        list.refuse = null
        press(SpotifyEdit.TAG_AGAIN)
        shotUntil("t_spotify_sent") { list.songs.size == 5 && findAll(SpotifyEdit.TAG_AGAIN).isEmpty() }
        assertEquals(listOf(2, 1, 3, 4, 5), list.songs)
    }

    @Test fun `the page's menu deletes the user's playlist on Spotify once it was asked, and another's is only let go`() {
        onSpotify()
        press(TAG_DESK_MORE)
        shotUntil("t_spotify_page_menu") { (menus.shown as? MenuHost.Pop)?.entries?.any { it.title == "Spotify 플레이리스트 삭제" } == true }
        press(words = "Spotify 플레이리스트 삭제")
        shot("t_spotify_delete_ask", 0.8f)
        find(words = "Spotify 플레이리스트를 삭제할까요?")
        assertTrue(asked.none { it.startsWith("DELETE") })
        ui { app.browse.menu.answer(true) }
        shotUntil("t_spotify_deleted") { said() != null }
        assertEquals("Spotify 플레이리스트를 삭제했어요", said())
        assertEquals(listOf("DELETE /me/library?uris=spotify%3Aplaylist%3Ap9"), asked.filter { it.startsWith("DELETE") })
        assertTrue("its page is closed", app.browse.stack().none { it is Route.Detail })
    }

    @Test fun `another's playlist on Spotify is not edited in the table`() {
        val list = onSpotify("someone")
        draw(500f, row(0), row(2) + 14f, finger = false)
        click(500f, row(1)); key(Key.Delete)
        shot("t_spotify_other", 0.5f)
        assertNull(app.browse.menu.asking)
        assertEquals((1..6).toList(), rows())
        press(TAG_DESK_MORE)
        shotUntil("t_spotify_other_menu") { (menus.shown as? MenuHost.Pop)?.entries?.any { it.title == "Spotify 라이브러리에서 빼기" } == true }
        assertTrue((menus.shown as MenuHost.Pop).entries.none { "삭제" in it.title })
        assertTrue(list.changes.isEmpty())
    }

    @Test fun `a finger's hold opens the menu, and drawn away it moves the list`() {
        val id = shared(more = 10)
        ui { app.desk.mouse = false }
        finger(PointerEventType.Press, 500f, row(2))
        // (a hold is half a second of the clock on the wall, not of the scene's: on a quick machine the frames alone are over sooner)
        val from = System.nanoTime()
        do shot("t_held", 0.3f) while (System.nanoTime() - from < 900_000_000L)
        finger(PointerEventType.Release, 500f, row(2))
        shot("t_held_menu", 0.6f)
        assertTrue(menus.shown != null || app.browse.menu.item != null)
        assertNull(playing)
        key(Key.Escape)
        val at = shot("t_held_closed", 0.8f)
        draw(500f, row(6), row(1), finger = true)
        val moved = shot("t_finger_scroll", 0.8f)
        assertTrue((300..1200 step 6).any { x -> at.getColor(x, 400) != moved.getColor(x, 400) })
        assertEquals(15, titles(id).size)
        assertNull(playing)
    }

    @Test fun `the head folds into a thin row and the names stay over the songs`() {
        val l = byTitle()
        mouse(PointerEventType.Move, 700f, 500f)
        repeat(12) { mouse(PointerEventType.Scroll, 700f, 500f, wheel = 1f); shot("t_scrolling", 0.05f) }
        shot("t_folded", 0.8f)
        mouse(PointerEventType.Move, 700f, 600f)
        // (▶ of the thin row, before the title)
        val strip = find(TAG_DESK_STRIP)
        findAll(words = "재생").filter { strip.contains(it.center) }.minBy { it.left }.center.let { click(it.x, it.y) }
        plays(l.first())
        // (its names order the songs as the page's own do)
        val pinned = find(TAG_TABLE_PINNED)
        assertTrue("$pinned under $strip", pinned.top >= strip.bottom - 1f)
        findAll(words = "제목").first { pinned.contains(it.center) }.center.let { click(it.x, it.y) }
        shot("t_folded_sorted", 0.6f)
        twice(500f, row(12))
        shot("t_folded_played", 0.4f)
        assertTrue(l.indexOf(playing) in 1 until l.size)
    }

    @Test fun `the search's songs stand in the table too`() {
        fun feed(name: String) = File("../next/src/test/resources/ytm/$name").readText()
        Ytm.http = Http { _, _, _, body ->
            val ask = JSONObject(body ?: "{}")
            if (!ask.has("query")) HttpResponse(404, """{"error":{"code":404}}""") else HttpResponse(200, feed(if (ask.has("params")) "search_songs.json" else "search_all.json"))
        }
        // (a song's address is asked for past [Ytm.http]: refused here too, or the test would wait for the real YouTube)
        YtmStream.startOver(CoreNet.madeUp { NetAnswer(200, emptyList(), """{"playabilityStatus":{"status":"UNPLAYABLE","reason":""}}""".toByteArray()) }, beside = false, premium = false)
        signIn()
        try {
            ui { check(YtmAuth.save("SAPISID=test/ONLY; HSID=x")); app.browse.pickSource(Source.YTM) }
            shot("t_search_before", 0.5f)
            key(Key.K, ctrl = true)
            shot("t_search", 0.6f)
            write("Vaundy")
            shot("t_search_typed", 1f)
            key(Key.Enter)
            shot("t_search_all", 2f)
            // (the chip of the songs)
            press(TAG_SEARCH_KIND)
            shot("t_search_songs", 2f)
            assertTrue(findAll(TAG_TABLE_NAMES).isNotEmpty())
            val at = row(1)
            click(500f, row(0))
            assertEquals(listOf(0), lit(shot("t_search_picked", 0.4f), 3))
            // (the second press plays it as its row does: here YouTube refuses, which is said under it, and the next song goes down)
            assertEquals(at, row(1), 0f)
            click(500f, row(0))
            val end = System.nanoTime() + 10_000_000_000
            shot("t_search_plays", 0.2f)
            while (row(1) == at && System.nanoTime() < end) shot("t_search_plays", 0.2f)
            assertTrue(row(1) > at + 8f)
        } finally { YtmAuth.signOut(); Ytm.http = UrlHttp; YtmStream.startOver() }
    }

    @Test fun `long titles end before the next column, in any script`() {
        val f = File(dir, "music/긴 이름을 가진 가수와 그 친구들의 합동 공연 실황 녹음 모음집/とても長いアルバムの名前がここに入りますのでよろしくお願いします").apply { mkdirs() }
        for ((i, n) in listOf("아주 긴 제목의 노래가 표의 칸을 넘어가지 않고 끝에서 줄어드는지 보려고 만든 아주아주 긴 제목의 노래",
            "とても長い曲名が表の列をはみ出さずに最後で省略されるかどうかを確かめるために作ったとても長い曲名の歌です",
            "A very long title of a song that must not run over into the next column of the table but end in three dots").withIndex()) writeTestWav(File(f, "0${i + 1} - $n.wav").path)
        songs()
        ui { app.browse.select(Tab.SONGS) }
        shot("t_long")
        title(); title()
        val b = shot("t_long_titles", 0.6f)
        // (between the columns nothing is written: a strip before the albums, one before the days)
        val names = find(TAG_TABLE_NAMES)
        fun name(s: String) = findAll(words = s).first { names.contains(it.center) }
        for (n in 0 until 9) for (x in listOf(name("앨범").left - 6f, name("추가한 날").left - 6f)) for (y in row(n).toInt() - 16..row(n).toInt() + 16) {
            val ground = b.getColor(names.left.toInt() + 3, y)
            assertTrue("$x $y", (0..16 step 8).all { c -> kotlin.math.abs((ground shr c and 255) - (b.getColor(x.toInt(), y) shr c and 255)) <= 6 })
        }
    }

    /** User's PC 12-27: the song played from the phone's file, and its row was grey, without its picture and without the mark. */
    @Test fun `the row of another device's file is drawn as the song that plays while it plays`() {
        songs()
        val cover = app.library.songs.first { it.album == "Harbour" }.art
        ui {
            val id = app.playlists.create("폰의 곡", "")!!.id
            app.playlists.addEntries(id, listOf(Entry.fromItem(LocalLibrary.item(app.library.songs.first()))!!,
                Entry("local", "net.link.0000abcdef.42", "net:link.0000abcdef.42", "폰에만 있는 곡", "가수", dev = "0000abcdef", oid = "42", ouri = "content://media/external/audio/media/42")))
            app.browse.open(Route.Shared(id))
        }
        /** How far the title's letters are from the ground, and how colourful its picture is. */
        fun look(b: Bitmap): Pair<Int, Int> {
            val r = findAll(words = "폰에만 있는 곡").first { it.center.y in row(1) - 20..row(1) + 20 && it.left > 270f }
            fun light(c: Int) = (c shr 16 and 255) + (c shr 8 and 255) + (c and 255)
            val all = (r.left.toInt() until r.right.toInt()).flatMap { x -> (r.top.toInt() until r.bottom.toInt()).map { y -> light(b.getColor(x, y)) } }
            val art = (r.left.toInt() - 38 until r.left.toInt() - 14).flatMap { x -> (row(1).toInt() - 12..row(1).toInt() + 12).map { y -> b.getColor(x, y) } }
            return maxOf(all.max() - light(b.getColor(r.left.toInt() - 2, r.top.toInt())), light(b.getColor(r.left.toInt() - 2, r.top.toInt())) - all.min()) to art.map { c -> listOf(c shr 16 and 255, c shr 8 and 255, c and 255).let { it.max() - it.min() } }.average().toInt()
        }
        val (grey, glyph) = look(shot("t_lent_away"))
        assertTrue(findAll(TAG_PLAYING_BARS).isEmpty())
        ui { app.store.update { it.copy(track = LocalSong.lent("net.link.0000abcdef.42", "폰에만 있는 곡", "가수", "", 60_000, cover)!!.track(), playback = it.playback.copy(playing = true)) } }
        val (lit, picture) = look(shot("t_lent_plays"))
        assertTrue("its row wears the mark", findAll(TAG_PLAYING_BARS).any { it.center.y in row(1) - 5..row(1) + 5 })
        assertTrue("not grey: $grey, then $lit", lit > grey * 5 / 4)
        assertTrue("its picture, not the note: $glyph, then $picture", glyph < 20 && picture > 60)
    }

    private fun finger(what: PointerEventType, x: Float, y: Float) = EventQueue.invokeAndWait {
        scene.sendPointerEvent(what, androidx.compose.ui.geometry.Offset(x, y), type = androidx.compose.ui.input.pointer.PointerType.Touch)
    }

    /** The middle of the [n]-th song's row that is seen, 0 the first. */
    private fun row(n: Int): Float = findAll(TAG_TABLE_ROW).sortedBy { it.top }[n].center.y

    /** The songs by their titles, or the other way round. */
    private fun title() { val names = find(TAG_TABLE_NAMES); findAll(words = "제목").first { names.contains(it.center) }.center.let { click(it.x, it.y) } }
}
