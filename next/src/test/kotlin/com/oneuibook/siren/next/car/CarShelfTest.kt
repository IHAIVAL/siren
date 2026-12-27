package com.oneuibook.siren.next.car

import android.database.MatrixCursor
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.Shelves
import com.oneuibook.siren.next.browse.longPlaylist
import com.oneuibook.siren.next.browse.longSongs
import com.oneuibook.siren.next.local.PhoneLibrary
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.YtmItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.Executor

/** Android Auto: four tabs by kind over the phone's own lists, and a row plays what the same row plays on the phone. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "ko")
class CarShelfTest {
    private val did = ArrayList<String>()
    private val acts = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) { did += "context $contextUri $offsetUri ${fallbackUris.size} $fallbackIndex" }
        override fun playUris(uris: List<String>, index: Int) { did += "uris ${uris.sorted().joinToString(",") { it.substringAfterLast(':') }} $index" }
        override fun playLocal(ids: List<String>, index: Int, sourceKey: String?, sourceTitle: String?, shuffle: Boolean) { did += "local ${ids.size} $index $shuffle" }
        override fun playYtm(songs: List<YtmItem>, index: Int, placeUri: String?, placeTitle: String?) { did += "ytm ${songs.size} $index" }
        override fun playShared(id: String, index: Int, shuffle: Boolean) { did += "shared $index $shuffle" }
        override fun openPlayer() { error("the phone's screen stays as it is") }
        override fun login() { error("the phone's screen stays as it is") }
    }
    private fun made(name: String) = Fixtures(name).also { it.library(); it.model.loadProfile(); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle() }
    private fun car(f: Fixtures, next: CarShelf.Resume? = null) = CarShelf(f.ctx, f.model, Shelves(f.ctx, f.model, acts) { false }, CarSearch(f.model, { it.run() }, { false })) { next }
    private fun songs(f: Fixtures, n: Int) {
        f.model.local = PhoneLibrary(f.ctx, Executor { it.run() }, f.prefs, permitted = { true }, rows = { MatrixCursor(PhoneLibrary.COLUMNS).apply {
            for (i in 1..n) addRow(arrayOf<Any?>(i.toLong(), "곡 $i", "가수", "앨범 ${i % 3}", (i % 3).toLong(), 200_000L, 300L - i, i, "가수"))
        } })
    }
    private fun CarShelf.Page.titles() = rows.map { it.title }
    private fun CarShelf.Page.row(title: String) = rows.first { it.title == title }

    @Test fun fourTabsThatEachOpenAList() {
        val c = car(made("car1"))
        assertEquals(listOf("홈", "좋아요", "플레이리스트", "앨범"), c.tabs().map { it.title })
        assertTrue(c.tabs().all { it.open && it.icon != null }); assertEquals(CarShelf.TABS, c.tabs().map { it.id })
        c.tabs().forEach { assertEquals(it.title, c.row(it.id)!!.title) }
    }

    @Test fun likedSongsPlayAsThePhonesLikedSongs() {
        val f = made("car2"); val c = car(f)
        val l = c.page(CarShelf.TABS[1])
        assertEquals("셔플 재생", l.rows[0].title); assertEquals("6곡", l.rows[0].sub); assertTrue(l.rows.none { it.open })
        assertEquals("spotify:t3", l.rows[3].song)
        c.pick(l.rows[3].id)!!.play(); assertEquals("context spotify:user:me:collection spotify:track:t3 6 2", did.last())
        c.pick(l.rows[0].id)!!.play(); assertEquals("uris t1,t2,t3,t4,t5,t6 0", did.last())
        // the playing song's row, for the car's mark
        assertEquals(l.rows[5].id, c.rowOf("spotify:t5", l.rows[3].id)); assertNull(c.rowOf("spotify:other", l.rows[3].id))
    }

    /** The app's process ended while the car's screen stood: its rows are still what they say. */
    @Test fun aRowPlaysAfterTheAppForgotItsList() {
        val f = made("car3")
        val id = car(f).page(CarShelf.TABS[1]).rows[2].id
        val again = car(f)
        assertFalse(again.has(id)); again.pick(id)!!.play()
        assertEquals("context spotify:user:me:collection spotify:track:t2 6 1", did.last())
        assertNull(again.pick("no id")); assertNull(again.pick(CarShelf.key("play", "no list", "0", "x"))); assertTrue(again.page("no id").rows.isEmpty())
    }

    @Test fun aLongListIsCutAndPlaysWhole() {
        val f = made("car4"); songs(f, 130); val c = car(f)
        val all = c.page(c.page(CarShelf.key("source", Source.LOCAL.prefix)).row("모든 노래").id)
        assertEquals(CarShelf.SHOWN + 1, all.rows.size); assertEquals("130곡", all.rows[0].sub)
        c.pick(all.rows[100].id)!!.play(); assertEquals("local 130 99 false", did.last())
        c.pick(all.rows[0].id)!!.play(); assertEquals("local 130 0 true", did.last())
    }

    @Test fun homeStartsWithWhatWasPlaying() {
        val f = made("car5"); songs(f, 3); val c = car(f, CarShelf.Resume("드라이브", "Lemon", null))
        val h = c.page(CarShelf.HOME_TAB)
        assertEquals("이어서 듣기", h.rows[0].head); assertEquals("드라이브", h.rows[0].title); assertEquals("Lemon부터", h.rows[0].sub); assertEquals(CarShelf.GO_ON, h.rows[0].id); assertFalse(h.rows[0].open)
        assertEquals("다른 소스", h.rows.last().head); assertEquals("내 기기", h.rows.last().title)
        assertTrue(h.rows.filter { it.head == "최근 재생" }.let { l -> l.isNotEmpty() && l.all { it.grid } })
        // titles of a list stand together: the car draws one for each run of the same
        val heads = h.rows.map { it.head }; assertEquals(heads.distinct(), heads.filterIndexed { i, x -> i == 0 || heads[i - 1] != x })
        val own = c.page(h.rows.last().id); assertEquals(listOf("모든 노래", "좋아요", "플레이리스트", "앨범"), own.titles())
        assertEquals("앨범 0", c.page(own.row("앨범").id).rows.map { it.title }.min())
    }

    @Test fun theTabsFollowTheSourceOnThePhone() {
        val f = made("car6"); songs(f, 3); val c = car(f)
        assertTrue(c.page(CarShelf.TABS[2]).titles().contains("드라이브"))
        f.model.pickMode(BrowseMode.LOCAL)
        assertEquals(setOf("앨범 0", "앨범 1", "앨범 2"), c.page(CarShelf.TABS[3]).titles().toSet())
        assertTrue(c.page(CarShelf.HOME_TAB).titles().contains("모든 노래"))
        f.model.pickMode(BrowseMode.UNIFIED)
        val l = c.page(CarShelf.TABS[2]).row("드라이브"); assertTrue(l.sub, l.sub.endsWith("Spotify")); assertTrue(l.grid)
    }

    @Test fun anEmptyListSaysWhy() {
        val f = made("car7"); val c = car(f)
        f.model.pickMode(BrowseMode.YTM)
        val l = c.page(CarShelf.TABS[1]); assertTrue(l.rows.isEmpty()); assertTrue(l.note, l.note.contains("로그인"))
        assertNotNull(c.page(CarShelf.HOME_TAB))
    }

    /** The user, 12-26, "아티스트 둘인데 하나만 뜨넹": a song by two names both here too. */
    @Test fun aSongByTwoNamesBoth() {
        val f = made("car9")
        f.ok("/me/tracks?limit=50", Fixtures.saved(Fixtures.track("t1", "A", "x").put("artists", Fixtures.by("Jeremy Quartus", "n-buna")), Fixtures.track("t2", "B", "y")))
        assertEquals(listOf("Jeremy Quartus, n-buna", "y"), car(f).page(CarShelf.TABS[1]).rows.drop(1).map { it.sub })
    }

    /** Audit BROWSE1-2, in the car: a playlist longer than one page of Spotify's shuffles whole and shows the songs after its first page. */
    @Test fun aLongSpotifyPlaylistShufflesWhole() {
        val f = made("car8"); f.longPlaylist("p1", longSongs("s", 120)); val c = car(f)
        val l = c.page(c.page(CarShelf.TABS[2]).row("드라이브").id)
        assertEquals("곡 1", l.rows[1].title)
        did.clear(); c.pick(l.rows[0].id)!!.play()
        val end = System.nanoTime() + 10_000_000_000
        while (did.isEmpty() && System.nanoTime() < end) { Thread.sleep(10); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle() }
        assertEquals("uris ${(1..120).map { "s-$it" }.sorted().joinToString(",")} 0", did.last())
        c.pick(l.rows[3].id)!!.play(); assertEquals("context spotify:playlist:p1 spotify:track:s-3 ${CarShelf.SHOWN} 2", did.last())
    }
}
