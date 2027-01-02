package com.oneuibook.siren.next.browse

import androidx.compose.ui.semantics.SemanticsActions
import com.oneuibook.siren.next.browse.SpotifyListFake.Companion.keeps
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.ui.Frames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The user's spec of 01-02, 11.3 and 11.4: songs of the user's own playlist on Spotify put in another place and taken out on
 * its page, as in a Siren playlist ([SongEditPageTest]), Spotify told of it in few requests, changes made elsewhere meanwhile
 * kept, and what can't be saved said. Pictures: SPOTIFY_EDIT_SHOTS.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-mdpi")
class SongEditSpotifyPageTest : SongEditRig("SPOTIFY_EDIT_SHOTS", "spotify_edit") {
    private lateinit var list: SpotifyListFake
    /** The page's own, while it is edited and after. */
    private val own get() = m.spotifyEdits.of(URI, null)!!
    override fun order() = own.songs.map { it.item.title.removePrefix("곡 ").toInt() }

    private fun open(name: String, songs: List<Int>, owner: String = "me") {
        f = Fixtures(name)
        list = SpotifyListFake("p9", songs, owner)
        f.keeps(list)
        m.select(Tab.LIBRARY)
        m.open(Route.Detail(BrowseItem("playlist", "p9", URI, "드라이브", "Me", "https://i.scdn.co/image/p9")))
        show()
        list.reads = 0
    }
    private fun says() = f.ctx.getString(m.menu.notice!!)
    private fun done() = tap(said("완료"))
    private fun saved() = until("it is saved: ${list.changes} ${m.menu.notice?.let(f.ctx::getString)}") { !own.waits }.also { settle() }

    @Test fun whatIsTakenOutIsAskedFirstAndSentOnce() {
        open("sp_out", (1..8).toList())
        edit()
        assertTrue(picked().isEmpty())
        tap(row(2)); tap(row(5)); tap(row(7))
        assertTrue("nothing plays", played.isEmpty())
        shot("picked")
        tap(one(SongEdit.TAG_OUT))
        assertTrue("where they go out of is said: ${texts()}", "Spotify에서 3곡을 뺄까요?" in texts() && "Spotify 플레이리스트 ‘드라이브’에서 빠져요" in texts())
        shot("ask")
        tap(said("취소"))
        assertEquals((1..8).toList(), order())
        tap(one(SongEdit.TAG_OUT)); tap(said("Spotify 플레이리스트에서 삭제"))
        assertEquals(listOf(1, 3, 4, 6, 8), order())
        // (another one, in the same editing)
        tap(row(8)); tap(one(SongEdit.TAG_OUT)); tap(said("Spotify 플레이리스트에서 삭제"))
        assertTrue("Spotify is not told of each: ${list.changes}", list.changes.isEmpty())
        done(); saved()
        assertEquals(listOf("DELETE [s2, s5, s7, s8]"), list.changes)
        assertEquals(listOf(1, 3, 4, 6), list.songs)
        assertEquals("Spotify에 저장했어요", says())
        assertNull(m.songEdit)
        assertTrue("the page has it: ${texts()}", title(2) == null && title(3) != null)
        // (opened again: as it is there)
        m.back(); settle()
        m.open(Route.Detail(own.item)); settle()
        until("the songs") { title(1) != null }
        assertTrue("${texts()}", listOf(2, 5, 7, 8).all { title(it) == null } && title(6) != null)
        tap(row(4))
        assertEquals("a tap plays again, the song at its place now", listOf(2), played)
    }

    @Test fun drawnByTheHandleTheyGoThereOnSpotifyToo() {
        open("sp_move", (1..9).toList())
        edit(first = 5)
        assertEquals(listOf(5), picked())
        toTop()
        drop(carry(1, over(4)))
        assertEquals("one that is not picked goes alone", listOf(2, 3, 4, 1, 5, 6, 7, 8, 9), order())
        tap(row(6))
        drop(carry(5, over(2)))
        assertEquals("the picked go together", listOf(5, 6, 2, 3, 4, 1, 7, 8, 9), order())
        assertTrue(list.changes.isEmpty())
        // (Back is the end of it too)
        act!!.onBackPressedDispatcher.onBackPressed(); saved()
        assertEquals(order(), list.songs)
        assertEquals("one request each", 2, list.changes.size)
        assertTrue("${list.changes}", list.changes.all { it.startsWith("PUT") })
        assertEquals("the version before the editing, and before the change", 2, list.reads)
    }

    /** Songs there twice, one Spotify describes no more and a file of the user's: a place is counted with all of them. */
    @Test fun placesAreCountedWithWhatTheListDoesNotShow() {
        open("sp_odd", listOf(1, 0, 2, 3, -50, 2, 4))
        edit()
        assertEquals(listOf(1, 2, 3, 50, 2, 4), order())
        drop(carry(4, over(1)))
        assertEquals(listOf(4, 1, 2, 3, 50, 2), order())
        tap(row(50)); tap(one(SongEdit.TAG_OUT))
        assertEquals("내 파일은 Spotify 앱에서만 뺄 수 있어요", says())
        assertNull("nothing to ask", m.menu.asking)
        tap(row(2)); tap(one(SongEdit.TAG_OUT))
        assertTrue("${texts()}", "Spotify에서 이 곡을 뺄까요?" in texts() && texts().any { "여러 번 들어 있는 곡은 모두 빠져요" in it && "내 파일은" in it })
        shot("twins")
        tap(said("Spotify 플레이리스트에서 삭제"))
        assertEquals(listOf(4, 1, 3, 50), order())
        done(); saved()
        assertEquals(listOf(4, 1, 0, 3, -50), list.songs)
        assertEquals(2, list.changes.size)
    }

    /** All of a long list is read before it is edited, its later pages too. */
    @Test fun aLongListIsEditedWhole() {
        open("sp_long", (1..230).toList())
        edit()
        assertEquals(230, order().size)
        tap(row(1)); hold(one(SongEdit.TAG_DOWN))
        assertEquals(1, order().last())
        toTop(); tap(one(SongEdit.TAG_ALL)); tap(row(2))
        assertEquals(229, picked().size)
        tap(one(SongEdit.TAG_OUT)); tap(said("Spotify 플레이리스트에서 삭제"))
        done(); saved()
        assertEquals("a hundred at a time: ${list.changes}", 3, list.changes.count { it.startsWith("DELETE") })
        assertEquals(order(), list.songs)
    }

    @Test fun whatChangedElsewhereMeanwhileIsKept() {
        open("sp_both", (1..7).toList())
        edit()
        tap(row(2)); tap(one(SongEdit.TAG_OUT)); tap(said("Spotify 플레이리스트에서 삭제"))
        drop(carry(4, over(1)))
        assertEquals(listOf(4, 1, 3, 5, 6, 7), order())
        // (in Spotify's own app: one more at the end, and the 6th out)
        list.elsewhere(listOf(1, 2, 3, 4, 5, 7, 8))
        done(); saved()
        assertEquals(listOf(4, 1, 3, 5, 7, 8), list.songs)
        assertEquals(list.songs, order())
        assertEquals("다른 곳에서 바뀐 것과 합쳐서 Spotify에 저장했어요", says())
        assertTrue("the page shows both", title(8) != null && title(6) == null && title(2) == null)
    }

    /** Spotify can't be reached: the page keeps what the user did, says that it is not saved, and sends it when it is asked to. */
    @Test fun whatCantBeSavedStaysAndIsSentAgain() {
        open("sp_fail", (1..6).toList())
        edit()
        tap(row(3)); tap(one(SongEdit.TAG_OUT)); tap(said("Spotify 플레이리스트에서 삭제"))
        list.refuse = { HttpResponse(503, "{}") }
        done()
        until("it failed") { own.failed }; settle()
        assertEquals("Spotify에 저장하지 못해서 여기에만 남아 있어요", says())
        assertEquals(listOf(1, 2, 4, 5, 6), order())
        assertEquals((1..6).toList(), list.songs)
        shot("failed")
        // (gone from the page and back: still there)
        m.back(); settle(); m.open(Route.Detail(own.item)); settle()
        assertNull("the user's own list", title(3))
        list.refuse = null
        tap(one(SpotifyEdit.TAG_AGAIN)); saved()
        assertEquals(listOf(1, 2, 4, 5, 6), list.songs)
        assertEquals("Spotify에 저장했어요", says())
        assertTrue(tagged(SpotifyEdit.TAG_AGAIN).isEmpty())
    }

    /** The answer to a change was lost, not the change: it is not made twice. */
    @Test fun aChangeWhoseAnswerIsLostIsNotMadeTwice() {
        open("sp_lost", (1..6).toList())
        edit()
        drop(carry(1, over(4)))
        list.refuse = { HttpResponse(502, "{}") }; list.lost = true
        done()
        until("it failed") { own.failed }
        val n = list.changes.size
        list.refuse = null; list.lost = false
        tap(one(SpotifyEdit.TAG_AGAIN)); saved()
        assertEquals(listOf(2, 3, 4, 1, 5, 6), list.songs)
        assertEquals("it was there already", n, list.changes.size)
        assertEquals("Spotify에 저장했어요", says())
    }

    /** Spotify won't have it: the page is as the playlist is, and why is said. */
    @Test fun whatSpotifyRefusesIsTakenBack() {
        open("sp_no", (1..5).toList())
        edit()
        tap(row(3)); tap(one(SongEdit.TAG_OUT)); tap(said("Spotify 플레이리스트에서 삭제"))
        assertNull(title(3))
        list.refuse = { HttpResponse(403, """{"error":{"status":403,"message":"Insufficient client scope"}}""") }
        done()
        until("it is back") { title(3) != null }
        assertEquals((1..5).toList(), order())
        assertTrue("the sign-in lacks it: ${says()}", "다시 로그인" in says())
        assertTrue(tagged(SpotifyEdit.TAG_AGAIN).isEmpty())
    }

    /** One song, from its own menu: asked too, as it goes out on Spotify. */
    @Test fun aSongsOwnMenuTakesItOut() {
        open("sp_menu", (1..5).toList())
        hold(row(4))
        assertTrue("its usual menu with it: ${texts()}", "여러 곡 선택" in texts() && texts().size > 8)
        tap(said("Spotify 플레이리스트에서 삭제"))
        assertTrue("${texts()}", "Spotify에서 이 곡을 뺄까요?" in texts())
        assertTrue(list.changes.isEmpty())
        tap(said("Spotify 플레이리스트에서 삭제")); saved()
        assertEquals(listOf(1, 2, 3, 5), list.songs)
        assertNull(m.songEdit)
    }

    /** What waits goes when the user rests, and when the app leaves the screen. */
    @Test fun itIsSentWhenTheUserRestsOrLeavesTheApp() {
        open("sp_rest", (1..6).toList())
        edit()
        tap(row(1)); tap(one(SongEdit.TAG_DOWN))
        assertTrue(list.changes.isEmpty())
        Frames.run(SpotifyEdit.REST_MS); saved()
        assertEquals(listOf(2, 1, 3, 4, 5, 6), list.songs)
        assertTrue("the editing goes on", m.songEdit != null && picked() == listOf(1))
        tap(one(SongEdit.TAG_DOWN))
        m.onScreen(false); saved()
        assertEquals(listOf(2, 3, 1, 4, 5, 6), list.songs)
        assertEquals(2, list.changes.size)
        done()
        assertEquals("Spotify에 저장했어요", says())
        assertEquals("nothing more to send", 2, list.changes.size)
    }

    /** Another's playlist has none of it. */
    @Test fun anothersPlaylistCantBeEdited() {
        f = Fixtures("sp_other")
        list = SpotifyListFake("p9", (1..4).toList(), owner = "someone")
        f.keeps(list)
        val o = f.spotify.get("/playlists/p9")
        assertFalse(DetailLoad.playlist(f.spotify, BrowseItem("playlist", "p9", URI, "드라이브")).mine)
        assertTrue(o.has("snapshot_id"))
    }

    private companion object { const val URI = "spotify:playlist:p9" }
}
