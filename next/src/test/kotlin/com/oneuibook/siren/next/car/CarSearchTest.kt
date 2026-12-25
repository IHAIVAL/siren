package com.oneuibook.siren.next.car

import android.database.MatrixCursor
import android.os.Bundle
import android.provider.MediaStore
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.SearchKind
import com.oneuibook.siren.next.browse.SearchState
import com.oneuibook.siren.next.browse.Shelves
import com.oneuibook.siren.next.browse.ytmFor
import com.oneuibook.siren.next.local.PhoneLibrary
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.ytm.YtmCatalog
import com.oneuibook.siren.next.ytm.YtmItem
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.Executor

/** The car's search and "OO 틀어 줘" (docs/ANDROID_AUTO_PLAN.md 7.1): the phone's own results, one search for the words, and the reason when nothing plays. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "ko")
class CarSearchTest {
    private val did = ArrayList<String>()
    private val acts = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) { did += "context $contextUri $offsetUri" }
        override fun playUris(uris: List<String>, index: Int) { did += "uris ${uris.joinToString(",") { it.substringAfterLast(':') }} $index" }
        override fun playLocal(ids: List<String>, index: Int, sourceKey: String?, sourceTitle: String?, shuffle: Boolean) { did += "local ${ids.joinToString(",")} $index" }
        override fun playYtm(songs: List<YtmItem>, index: Int, placeUri: String?, placeTitle: String?) { did += "ytm ${songs.joinToString(",") { it.id }} $index" }
        override fun openPlayer() { error("the phone's screen stays as it is") }
        override fun login() { error("the phone's screen stays as it is") }
    }
    private val own = ytmFor
    @After fun back() { ytmFor = own }

    private var now = 0L
    private var ytmIn = false
    private val gone = HashSet<String>()
    private fun made(name: String) = Fixtures(name).also { it.library(); it.model.loadProfile(); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle() }
    private fun car(f: Fixtures, m: BrowseModel = f.model) = CarShelf(f.ctx, m, Shelves(f.ctx, m, acts) { ytmIn }, CarSearch(m, { Thread(it).start() }, { ytmIn }) { now }, away = { it.id in gone })
    /** Signed in to nothing. */
    private fun out(f: Fixtures) = BrowseModel(f.spotify, f.prefs, { false }, f.now)
    private fun local(f: Fixtures, vararg titles: String, m: BrowseModel = f.model) {
        m.local = PhoneLibrary(f.ctx, Executor { it.run() }, f.prefs, permitted = { true }, rows = { MatrixCursor(PhoneLibrary.COLUMNS).apply {
            titles.forEachIndexed { i, t -> addRow(arrayOf<Any?>(i + 1L, t, "Vaundy", "앨범", 1L, 200_000L, 300L - i, i, "Vaundy")) }
        } })
    }
    private val answer = JSONObject().put("tracks", JSONObject(Fixtures.page(Fixtures.track("s1", "踊り子", "Vaundy"), Fixtures.track("s2", "Tokyo Flash", "Vaundy"), Fixtures.track("s3", "napori", "Vaundy"))))
        .put("artists", JSONObject(Fixtures.page(Fixtures.artist("a1", "Vaundy")))).put("albums", JSONObject(Fixtures.page(Fixtures.album("al_t1", "strobo", "Vaundy"))))
        .put("playlists", JSONObject(Fixtures.page(Fixtures.playlist("x1", "Vaundy 모음"), Fixtures.playlist("p1", "드라이브", "Else"))))
        .put("shows", JSONObject(Fixtures.page(JSONObject().put("type", "show").put("id", "w1").put("uri", "spotify:show:w1").put("name", "Vaundy 라디오").put("images", Fixtures.img("w1")))))
    private fun path(q: String) = SearchState.PATH + SpotifyBrowse.enc(q)
    private fun Fixtures.searches() = sent.count { it.startsWith("GET /search") }
    private fun CarShelf.why(w: Said) = runCatching { said(w) }.exceptionOrNull().let { (it as? CarShelf.NoPlay)?.why ?: "$it" }

    @Test fun theResultsAreThePhonesAndPlayAsThere() {
        val f = made("cs1"); f.ok(path("Vaundy"), answer.toString()); val c = car(f)
        val l = c.found(" Vaundy ").rows
        val heads = l.map { it.head }.distinct()
        assertEquals(listOf("상위 결과", "노래", "앨범", "아티스트", "플레이리스트").filter { it in heads }, heads)
        assertEquals("the artist named so leads", "Vaundy", l[0].title); assertTrue(l[0].open)
        assertEquals("and stands once", 1, l.count { it.title == "Vaundy" })
        assertTrue("the car plays no podcasts", l.none { it.title.contains("라디오") })
        assertTrue(l.filter { it.head == "노래" }.let { s -> s.size == 3 && s.none { it.open } })
        c.pick(l.first { it.title == "Tokyo Flash" }.id)!!.play(); assertEquals("uris s1,s2,s3 1", did.last())
        // an album opens as a place, and plays there as on its page
        val album = c.page(l.first { it.title == "strobo" }.id); assertEquals("Supernova Love", album.rows[1].title)
        c.pick(album.rows[1].id)!!.play(); assertEquals("context spotify:album:al_t1 spotify:track:t1", did.last())
        assertEquals("its rows were found by one search", 1, f.searches())
    }

    /** The app's process ended while the car's screen stood. */
    @Test fun aResultPlaysAfterTheAppForgotIt() {
        val f = made("cs2"); f.ok(path("Vaundy"), answer.toString())
        val id = car(f).found("Vaundy").rows.first { it.title == "napori" }.id
        car(f).pick(id)!!.play(); assertEquals("uris s1,s2,s3 2", did.last())
    }

    @Test fun theSameWordsAreLookedForOnce() {
        val f = made("cs3"); f.ok(path("Vaundy"), answer.toString()); val c = car(f)
        val both = (1..2).map { Thread { c.found("Vaundy") }.apply { start() } }; both.forEach { it.join() }
        c.said(Said("Vaundy")); assertEquals(1, f.searches())
        now += 6 * 60_000L; f.spotify.erase("/search"); c.found("Vaundy"); assertEquals(2, f.searches())
    }

    @Test fun oneSourceThatFailsHoldsUpNoneOfTheOthers() {
        val f = made("cs4"); local(f, "踊り子", "東京フラッシュ"); val c = car(f)
        for (q in listOf("踊り子", "napori")) f.answers[path(q)] = { HttpResponse(500, "{}") }
        val l = c.found("踊り子"); assertEquals(listOf("踊り子"), l.rows.map { it.title }); assertEquals("", l.note)
        c.pick(l.rows[0].id)!!.play(); assertTrue(did.last(), did.last().startsWith("local "))
        // nothing anywhere, and one failed: that is what is said, not "not found"
        val none = c.found("napori"); assertTrue(none.rows.isEmpty()); assertEquals(f.ctx.getString(R.string.load_failed), none.note)
        assertEquals(f.ctx.getString(R.string.load_failed), c.why(Said("napori")))
        f.ok(path("napori"), "{}"); now += 60_000; f.clock += 60_000
        assertEquals(f.ctx.getString(R.string.car_not_found, "napori"), c.found("napori").note)
    }

    @Test fun withNowhereToLookItSaysSo() {
        val f = made("cs5"); val c = car(f, out(f))
        assertEquals(f.ctx.getString(R.string.search_no_source), c.found("Vaundy").note); assertEquals(f.ctx.getString(R.string.search_no_source), c.why(Said("Vaundy")))
        assertEquals(0, f.searches())
    }

    @Test fun whatWasSaidPlaysByItsKind() {
        val f = made("cs6"); f.ok(path("Vaundy"), answer.toString()); val c = car(f)
        for (q in listOf("napori Vaundy", "strobo Vaundy", "드라이브", "Vaundy 모음")) f.ok(path(q), answer.toString())
        c.said(Said("napori Vaundy", SearchKind.SONGS, "napori")).play(); assertEquals("uris s1,s2,s3 2", did.last())
        c.said(Said("strobo Vaundy", SearchKind.ALBUMS, "Strobo")).play(); assertEquals("context spotify:album:al_t1 spotify:track:t1", did.last())
        // the user's own playlist, without a search
        f.ok("/playlists/p1/items?limit=50", Fixtures.saved(Fixtures.track("d1", "Lemon", "米津玄師"), key = "item"))
        val n = f.searches()
        c.said(Said("드라이브", SearchKind.PLAYLISTS, "드라이브")).let { assertEquals(n, f.searches()); it.play() }
        assertTrue(did.last(), did.last().startsWith("context spotify:playlist:p1 "))
        // an artist: their first song
        c.said(Said("Vaundy", SearchKind.ARTISTS, "Vaundy")).play(); assertTrue(did.last(), did.last().startsWith("context spotify:artist:a1 "))
        // no kind: the search's own top result
        c.said(Said("Vaundy")).play(); assertTrue(did.last(), did.last().startsWith("context spotify:artist:a1 "))
    }

    /** A place that can't be read is passed over for the next result. */
    @Test fun whatCannotBeOpenedIsPassedOver() {
        val f = made("cs7"); f.ok(path("Vaundy 모음"), answer.toString()); val c = car(f)
        c.said(Said("Vaundy 모음", SearchKind.PLAYLISTS, "Vaundy 모음")).play()
        assertEquals("neither playlist has an answer: the first song", "uris s1,s2,s3 0", did.last())
    }

    /** Plan 4: in the car the user's music server at home is not there. */
    @Test fun aServersSongThatCannotPlayIsNotOffered() {
        val f = made("cs8"); val m = out(f); local(f, "踊り子", "踊り子 (Live)", m = m); val c = car(f, m)
        val all = c.found("踊り子").rows; assertEquals(2, all.size)
        gone += "local:1"
        val l = c.found("踊り子").rows; assertEquals(listOf("踊り子 (Live)"), l.map { it.title })
        c.said(Said("踊り子")).play(); assertTrue(did.last(), did.last().endsWith(" 1"))
        val songs = c.page(Shelves.key(Shelves.SONGS, "local").let { CarShelf.key("open", it, "모든 노래") })
        assertEquals(listOf("踊り子 (Live)"), songs.rows.map { it.title })
        c.pick(songs.rows[0].id)!!.play(); assertEquals("the song picked, not the one in its place", "local local:1,local:2 1", did.last())
        gone += "local:2"
        assertEquals(f.ctx.getString(R.string.net_away), c.page(Shelves.key(Shelves.SONGS, "local").let { CarShelf.key("open", it, "모든 노래") }).note)
    }

    @Test fun youTubeMusicIsAskedOnlySignedIn() {
        val f = made("cs9"); val m = out(f); local(f, "없음", m = m); var asked = 0
        ytmFor = { _ -> YtmCatalog(Http { _, _, _, _ -> asked++; HttpResponse(200, """{"contents":[{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"ytsong00001"},"flexColumns":[
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"怪獣の花唄","navigationEndpoint":{"watchEndpoint":{"videoId":"ytsong00001","watchEndpointMusicSupportedConfigs":{"watchEndpointMusicConfig":{"musicVideoType":"MUSIC_VIDEO_TYPE_ATV"}}}}}]}}},
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"노래"},{"text":" • "},{"text":"Vaundy"},{"text":" • "},{"text":"3:21"}]}}}]}}]}""") }, "ko", "KR") }
        assertTrue(car(f, m).found("怪獣の花唄").rows.isEmpty()); assertEquals(0, asked)
        ytmIn = true
        val c = car(f, m); val l = c.found("怪獣の花唄").rows
        assertEquals("怪獣の花唄", l[0].title); assertTrue(asked > 0)
        c.pick(l[0].id)!!.play(); assertEquals("ytm ytsong00001 0", did.last())
    }

    @Suppress("DEPRECATION")
    @Test fun whatTheCarHeard() {
        fun of(vararg x: Pair<String, String>) = Said.of("the words", Bundle().apply { x.forEach { putString(it.first, it.second) } }).let { Triple(it.words, it.kind, it.name) }
        assertEquals(Triple("the words", null, ""), of()); assertNull(Said.of(" 아무거나 ", null).kind); assertEquals("아무거나", Said.of(" 아무거나 ", null).words)
        assertEquals(Triple("Lemon 요네즈 켄시", SearchKind.SONGS, "Lemon"), of(MediaStore.EXTRA_MEDIA_TITLE to "Lemon", MediaStore.EXTRA_MEDIA_ARTIST to "요네즈 켄시", MediaStore.EXTRA_MEDIA_ALBUM to "STRAY SHEEP"))
        assertEquals(Triple("STRAY SHEEP 요네즈 켄시", SearchKind.ALBUMS, "STRAY SHEEP"), of(MediaStore.EXTRA_MEDIA_ALBUM to "STRAY SHEEP", MediaStore.EXTRA_MEDIA_ARTIST to "요네즈 켄시"))
        assertEquals(Triple("요네즈 켄시", SearchKind.ARTISTS, "요네즈 켄시"), of(MediaStore.EXTRA_MEDIA_ARTIST to "요네즈 켄시"))
        assertEquals(Triple("드라이브", SearchKind.PLAYLISTS, "드라이브"), of(MediaStore.EXTRA_MEDIA_PLAYLIST to "드라이브"))
    }
}
