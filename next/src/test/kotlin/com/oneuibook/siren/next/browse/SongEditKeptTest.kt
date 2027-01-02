package com.oneuibook.siren.next.browse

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
 * Changes to the user's playlist on Spotify that it was not told yet when the app was closed: they go there the next time the
 * app is on the screen, over what was changed there since, and are not lost while there is no connection.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-mdpi")
class SongEditKeptTest : SongEditRig("SPOTIFY_KEPT_SHOTS", "spotify_kept") {
    private lateinit var list: SpotifyListFake
    private val own get() = m.spotifyEdits.of(URI, null)
    override fun order() = own!!.songs.map { it.item.title.removePrefix("곡 ").toInt() }
    private fun says() = m.menu.notice?.let { f.ctx.getString(it, m.menu.noticeArg) }

    /** 2 is taken out and 4 put first, and the app is closed before Spotify hears of it. */
    private fun closedBefore(name: String) {
        f = Fixtures(name)
        list = SpotifyListFake("p9", (1..6).toList())
        f.keeps(list)
        page()
        edit()
        tap(row(2)); tap(one(SongEdit.TAG_OUT)); tap(said("Spotify 플레이리스트에서 빼기"))
        drop(carry(4, over(1)))
        assertEquals(listOf(4, 1, 3, 5, 6), order())
        assertTrue(list.changes.isEmpty())
        until("it is kept") { f.edits.isFile && "\"want\":[3,0,2,4,5]" in f.edits.readText() }
        act!!.finish()
        f.restart()
        list.reads = 0
    }
    private fun page() { m.select(Tab.LIBRARY); m.open(Route.Detail(BrowseItem("playlist", "p9", URI, "드라이브", "Me", "https://i.scdn.co/image/p9"))); show() }

    @Test fun theyGoToSpotifyTheNextTime() {
        closedBefore("kept_next")
        m.onScreen(true)
        until("Spotify has them: ${list.changes}") { list.songs == listOf(4, 1, 3, 5, 6) && own?.waits == false }
        Frames.work(4)
        assertEquals("‘드라이브’에서 바꾼 것을 이제 Spotify에 저장했어요", says())
        until("nothing is kept any more") { !f.edits.exists() }
        // (and once only)
        val n = list.changes.size
        m.onScreen(false); m.onScreen(true); Frames.work(6)
        f.restart(); m.onScreen(true); Frames.work(6)
        assertEquals(n, list.changes.size)
        assertNull(says())
    }

    @Test fun whatWasChangedThereMeanwhileStays() {
        closedBefore("kept_both")
        list.elsewhere(listOf(1, 2, 3, 5, 6, 4, 7))
        m.onScreen(true)
        until("both are there: ${list.changes}") { list.songs.size == 6 && own?.waits == false }
        assertEquals(listOf(4, 7, 1, 3, 5, 6), list.songs)
        page()
        assertTrue("${texts()}", title(7) != null && title(2) == null)
    }

    /** No connection as the app is opened: nothing is said of it, and nothing lost. */
    @Test fun withoutAConnectionTheyWaitOn() {
        closedBefore("kept_off")
        val there = f.server!!
        f.server = { _, p, _ -> if ("/playlists/p9" in p) HttpResponse(503, "{}") else null }
        m.onScreen(true); Frames.work(10)
        assertNull("nothing is said: ${says()}", says())
        assertTrue(f.edits.isFile)
        f.restart()
        f.server = there
        m.onScreen(true)
        until("Spotify has them") { list.songs == listOf(4, 1, 3, 5, 6) }
    }

    /** The playlist's page edited before the app came to send them: they are in what is edited. */
    @Test fun editingGoesOnFromThem() {
        closedBefore("kept_page")
        page()
        assertTrue("the page shows what Spotify has: ${texts()}", title(2) != null)
        edit()
        assertEquals(listOf(4, 1, 3, 5, 6), order())
        tap(row(6)); tap(one(SongEdit.TAG_OUT)); tap(said("Spotify 플레이리스트에서 빼기"))
        tap(said("완료"))
        until("all of it is saved") { own?.waits == false }
        assertEquals(listOf(4, 1, 3, 5), list.songs)
    }

    @Test fun spotifyRefusesThem() {
        closedBefore("kept_no")
        list.refuse = { HttpResponse(403, """{"error":{"status":403,"message":"no"}}""") }
        m.onScreen(true)
        until("it is said") { says() != null }
        assertEquals("‘드라이브’에서 바꾼 것을 Spotify가 받아 주지 않았어요", says())
        until("not kept on") { !f.edits.exists() }
        assertEquals((1..6).toList(), list.songs)
    }

    /** They are the account's: signed out, they are gone. */
    @Test fun signingOutForgetsThem() {
        closedBefore("kept_out")
        m.logout {}
        until("gone") { !f.edits.exists() }
        m.onScreen(true); Frames.work(6)
        assertFalse(own?.waits == true)
        assertEquals((1..6).toList(), list.songs)
    }

    private companion object { const val URI = "spotify:playlist:p9" }
}
