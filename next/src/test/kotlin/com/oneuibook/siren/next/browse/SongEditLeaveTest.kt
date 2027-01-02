package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.ui.Frames
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The user's spec of 01-02, 11.4: the user's own playlist on Spotify deleted and somebody else's taken out of their library, two
 * things with words of their own, both asked first ([PlaylistLeave]). Pictures: SPOTIFY_LEAVE_SHOTS.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-mdpi")
class SongEditLeaveTest : SongEditRig("SPOTIFY_LEAVE_SHOTS", "spotify_leave") {
    private lateinit var list: SpotifyListFake
    /** The user's library on Spotify: [list], and one that stays. */
    private var library = emptyList<JSONObject>()
    private var refuse: HttpResponse? = null
    override fun order() = list.songs
    private fun says() = m.menu.notice?.let { f.ctx.getString(it, m.menu.noticeArg) }
    private fun left() = f.sent.filter { it.startsWith("DELETE") }

    private fun open(name: String, owner: String, saved: Boolean = true) {
        f = Fixtures(name)
        list = SpotifyListFake("p9", (1..5).toList(), owner)
        f.keeps(list)
        library = listOfNotNull(list.card.takeIf { saved }, Fixtures.playlist("p1", "남는 목록"))
        f.server = { method, path, body ->
            when {
                path.startsWith("/me/playlists") -> HttpResponse(200, JSONObject().put("items", JSONArray(library)).put("total", library.size).put("next", JSONObject.NULL).toString())
                method == "DELETE" && path.startsWith("/me/library?uris=") -> refuse ?: HttpResponse(200, "").also { library = library.filter { path.substringAfter("=") != "spotify%3Aplaylist%3A" + it.getString("id") } }
                else -> list.answer(method, path, body)
            }
        }
        m.select(Tab.LIBRARY)
        m.open(Route.Listing("플레이리스트", "playlists")); m.open(Route.Detail(BrowseItem("playlist", "p9", URI, "드라이브", owner, "https://i.scdn.co/image/p9")))
        show()
    }
    private fun more() { tap(said("more")); until("the menu") { "공유" in texts() || texts().size > 8 } }
    private fun mine() = f.sent.count { it.startsWith("GET /me/playlists") }

    @Test fun onesOwnIsDeletedOnceItWasAsked() {
        open("leave_own", "me")
        more()
        until("its row: ${texts()}") { "Spotify 플레이리스트 삭제" in texts() }
        assertTrue("not called the other thing", "Spotify 라이브러리에서 빼기" !in texts())
        shot("own_menu")
        tap(said("Spotify 플레이리스트 삭제"))
        assertTrue("what goes, and what stays: ${texts()}", "Spotify 플레이리스트를 삭제할까요?" in texts() && texts().any { "‘드라이브’" in it && "내 라이브러리에서 없어져요" in it && "다른 사람에게는 남아요" in it && "되살릴 수 있어요" in it })
        shot("own_ask")
        tap(said("취소"))
        assertTrue("${left()}", left().isEmpty())
        more(); tap(said("Spotify 플레이리스트 삭제"))
        val n = mine()
        tap(said("Spotify 플레이리스트 삭제"))
        until("it is said") { says() != null }
        assertEquals("Spotify 플레이리스트를 삭제했어요", says())
        assertEquals(listOf("DELETE /me/library?uris=spotify%3Aplaylist%3Ap9"), left())
        settle()
        assertTrue("its page is closed: ${m.stack()}", m.stack().last() is Route.Listing)
        until("the list without it: ${texts()}") { "남는 목록" in texts() && "드라이브" !in texts() }
        assertEquals("the kept list has it, nothing is read again", n, mine())
    }

    @Test fun somebodyElsesIsOnlyTakenOutOfTheLibrary() {
        open("leave_other", "지민")
        more()
        until("its row: ${texts()}") { "Spotify 라이브러리에서 빼기" in texts() }
        assertTrue("nobody deletes another's: ${texts()}", texts().none { "삭제" in it })
        shot("other_menu")
        tap(said("Spotify 라이브러리에서 빼기"))
        assertTrue("${texts()}", "Spotify 라이브러리에서 뺄까요?" in texts() && texts().any { "‘드라이브’" in it && "만든 사람에게 그대로" in it })
        shot("other_ask")
        tap(said("Spotify 라이브러리에서 빼기"))
        until("it is said") { says() != null }
        assertEquals("Spotify 라이브러리에서 뺐어요", says())
        assertEquals(listOf("DELETE /me/library?uris=spotify%3Aplaylist%3Ap9"), left())
        settle()
        assertTrue("it can still be looked at", (m.stack().last() as Route.Detail).item.uri == URI && title(1) != null)
        // (not in the library any more: there is nothing to take out)
        more(); Frames.work(6); settle()
        assertTrue("${texts()}", "Spotify 라이브러리에서 빼기" !in texts())
    }

    @Test fun whatIsNotInTheLibraryHasNoSuchRow() {
        open("leave_none", "지민", saved = false)
        more(); Frames.work(6); settle()
        assertTrue("${texts()}", texts().none { "Spotify 라이브러리에서 빼기" == it || "Spotify 플레이리스트 삭제" == it })
    }

    /** From a list, as the library column and the PC's cards open the menu: the same row, and the list is without it. */
    @Test fun aListsMenuHasItToo() {
        open("leave_list", "me")
        m.back(); settle()
        until("the list") { "드라이브" in texts() }
        m.menu.open(BrowseItem("playlist", "p9", URI, "드라이브", "me")); settle()
        until("its row: ${texts()}") { "Spotify 플레이리스트 삭제" in texts() }
        tap(said("Spotify 플레이리스트 삭제")); tap(said("Spotify 플레이리스트 삭제"))
        until("gone: ${texts()}") { says() != null && "드라이브" !in texts() && "남는 목록" in texts() }
        assertEquals(1, left().size)
        assertTrue(m.stack().last() is Route.Listing)
    }

    @Test fun whatSpotifyRefusesStays() {
        open("leave_no", "me")
        refuse = HttpResponse(403, """{"error":{"status":403,"message":"Insufficient client scope"}}""")
        more(); until("its row") { "Spotify 플레이리스트 삭제" in texts() }
        tap(said("Spotify 플레이리스트 삭제")); tap(said("Spotify 플레이리스트 삭제"))
        until("it is said") { says() != null }
        assertTrue("${says()}", "다시 로그인" in says()!!)
        assertTrue(m.stack().last() is Route.Detail)
        assertEquals(2, library.size)
    }

    /** Deleted with changes that Spotify was not told yet: nothing is sent to it any more. */
    @Test fun whatWaitedForItIsNotSent() {
        open("leave_waits", "me")
        edit()
        tap(row(2)); tap(one(SongEdit.TAG_OUT)); tap(said("Spotify 플레이리스트에서 빼기"))
        list.refuse = { HttpResponse(503, "{}") }
        tap(said("완료"))
        until("it failed") { m.spotifyEdits.of(URI, null)?.failed == true }; settle()
        list.refuse = null; list.changes.clear()
        until("it is kept") { f.edits.isFile }
        more(); until("its row") { "Spotify 플레이리스트 삭제" in texts() }
        tap(said("Spotify 플레이리스트 삭제")); tap(said("Spotify 플레이리스트 삭제"))
        until("gone") { m.stack().last() is Route.Listing }
        Frames.run(SpotifyEdit.REST_MS * 2); m.onScreen(false); m.onScreen(true); Frames.work(6)
        assertTrue("${list.changes}", list.changes.isEmpty())
        assertNull(m.spotifyEdits.of(URI, null))
        until("not kept") { !f.edits.exists() }
    }

    private companion object { const val URI = "spotify:playlist:p9" }
}
