package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.Frames
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.roundToInt

/**
 * The unified home and explore as pages (UNIFIED_MODE_PLAN U5): the rows in order with their marks, what Spotify is asked
 * for, the signed-out sources, explore's chips, and the settings' switches. UNIFIED_HOME_SHOTS set: also pictures, in
 * build/outputs/ui-screens/unified_home_*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h2400dp-night-mdpi")
class UnifiedHomePageTest {
    private var rig: UnifiedHomeRig? = null
    private var act: ComponentActivity? = null
    @Before fun pace() { Frames.fresh(); Frames.pace(); Images.fetch = Fixtures::fakeImage; Images.dir = null }
    @After fun close() { gone(); rig?.close(); RecapStore.now = System::currentTimeMillis }

    /** The page let go: one only finished would ask again with the next test's rig. */
    private fun gone() { act?.setContent {}; org.robolectric.shadows.ShadowLooper.idleMainLooper(); act?.finish() }

    private val played = ArrayList<String>()
    private val actions = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
        override fun playUris(uris: List<String>, index: Int) {}
        override fun playSongs(songs: List<UnifiedPlaylists.Entry>, index: Int, uri: String, title: String, shuffle: Boolean) { played += "$uri ${songs[index].uri} of ${songs.size}" }
        override fun openPlayer() {}
        override fun login() {}
    }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    // (nothing beneath a page that lies under another one: it stays made, but nobody can read or touch it, docs/ALBUM_STUTTER_PLAN.md S3)
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }
    private fun nodes() = root(act!!.window.decorView)!!.let { it.measureAndLayoutForTest(); all(it.semanticsOwner.unmergedRootSemanticsNode) }
    private fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
    private fun tagged(tag: String) = nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
    private fun said(n: SemanticsNode) = all(n).flatMap { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
    private fun tap(text: String) = nodes().filter { n -> n.config.getOrNull(SemanticsActions.OnClick) != null &&
        all(n).any { x -> x.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } || text in x.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() } }
        .minBy { all(it).size }.config[SemanticsActions.OnClick].action!!.invoke()

    private fun show(m: BrowseModel) {
        gone()
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act!!.setContent { CompositionLocalProvider(LocalPageW provides 411f) { BrowseHost(m, actions, Modifier.fillMaxSize(), PaddingValues(bottom = 80.dp)) } }
        settle()
    }
    private fun settle() { repeat(3) { Frames.run(300); Frames.work(6) } }
    private fun until(what: String, ok: () -> Boolean) {
        repeat(60) { if (ok()) return; Frames.work(2) }
        throw AssertionError("never: $what\n${texts()}")
    }
    private fun shot(name: String) {
        if (System.getenv("UNIFIED_HOME_SHOTS") == null) return
        val v = act!!.window.decorView
        repeat(3) { Frames.run(400); v.draw(Canvas(Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888))); Frames.work(10) }
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        File("build/outputs/ui-screens").apply { mkdirs() }.resolve("unified_home_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val thirteen = listOf("1  최근 재생", "2  나를 위한 믹스", "3  다시 듣기 믹스", "4  기분에 맞춰", "5  최근·많이 들은 곡", "6  빠른 선곡", "7  추천 플레이리스트", "8  플레이리스트",
        "9  새로 나온 음악", "10  오늘의 추천", "11  좋아할 만한 아티스트", "12  차트", "13  최근 추가한 음악")

    /** A year of listening on three sources: old favourites, this month's, and a few songs of one artist at night. */
    private fun listened(r: UnifiedHomeRig) {
        val now = java.util.Calendar.getInstance().apply { set(2026, 11, 23, 21, 0, 0) }.timeInMillis
        RecapStore.now = { now }
        val day = 24L * 3600_000
        fun play(id: String, title: String, artist: String, times: Int, daysAgo: Int, hours: Int = 0) = repeat(times) {
            RecapStore.record(r.f.ctx, com.oneuibook.siren.next.state.Track(com.oneuibook.siren.next.state.TrackId(id), title, artist, "Album $title", 200_000, "https://i.scdn.co/image/$title".takeIf { !id.startsWith("local") }), now - daysAgo * day + hours * 3600_000L)
        }
        for (i in 1..7) play("spotify:old$i", "Old $i", "Artist $i", 6, 200 + i)
        for (i in 1..9) play(if (i % 2 == 0) "ytm:VAUNDY0000$i" else "spotify:va$i", "Vaundy $i", "Vaundy", 10 - i, 5)
        for (i in 1..6) play("spotify:nt$i", "Night $i", "Other $i", 2, 3, hours = 4)
        play("local:1", "踊り子", "Vaundy", 12, 2)
    }
    /** The home's row titles, "n  name" (최근 재생's number stands apart from its name). */
    private fun titles(): List<String> {
        val t = texts()
        return t.mapIndexedNotNull { i, s -> if (Regex("\\d+  ").matches(s)) s + t[i + 1] else s.takeIf { Regex("\\d+  .+").matches(it) } }
    }

    @Config(sdk = [35], qualifiers = "ko-w411dp-h4400dp-night-mdpi")
    @Test fun theHomeHasThirteenRowsAndAsksSpotifySevenTimesAtMost() {
        val r = UnifiedHomeRig("uhp_thirteen").also { rig = it }
        val m = r.m
        listened(r)
        m.notePlaying("ytm:MPREb_WHIP", "Whiplash", "https://i/whip.jpg")
        m.notePlaying("lalbum:11", "밤양갱", null)
        show(m)
        until("the thirteen rows") { titles() == thirteen }
        // (the app's own mixes and playlists wear no mark)
        until("the cards' marks") { tagged(TAG_CARD_MARK).map { said(it).single() }.toSet() == setOf("Spotify", "YouTube Music") }
        // (YouTube Music's own, then the app's)
        assertTrue(texts().toString(), "많이 들은 곡 믹스" in texts() && "Siren · 최근 3개월" in texts() && texts().indexOf("믹스 1") in 0 until texts().indexOf("많이 들은 곡 믹스"))
        assertTrue("moods, without the podcasts", "휴식" in texts() && "팟캐스트" !in texts())
        println("spotify, first open: ${r.f.sent}")
        assertTrue("seven at most: ${r.f.sent}", r.f.sent.size <= 7)
        // (the rows stand before the last of them is asked for)
        until("YouTube Music's four") { r.asked.filter { it.isNotEmpty() }.toSet().size >= 4 }
        assertEquals("each of YouTube Music's once", listOf("FEmusic_explore", "FEmusic_home", "FEmusic_liked_albums", "FEmusic_liked_playlists"), r.asked.filter { it.isNotEmpty() }.sorted())
        assertEquals("eight tiles at most", true, tagged(TAG_RECENT).size in 3..RECENT_HOME)
        assertTrue("공용" in texts() || nodes().any { n -> said(n).any { it.endsWith(", 공용") } })
        shot("phone")
        val sent = r.f.sent.size
        show(m)
        until("the rows again") { titles() == thirteen }
        settle()
        assertEquals("opened again: nothing asked", sent, r.f.sent.size)
        assertEquals(4, r.asked.count { it.isNotEmpty() })
        println("spotify, first, both opens: ${r.f.sent.size} ${r.f.sent}")
    }

    @Test fun aSongOfTheHeardRowPlaysTheRowFromThere() {
        val r = UnifiedHomeRig("uhp_play").also { rig = it }
        show(r.m)
        // (a song no other row has)
        until("the songs") { "アイドル" in texts() }
        tap("アイドル")
        assertEquals(1, played.size)
        assertTrue(played[0], played[0].startsWith("siren:heard spotify:track:t3 of "))
    }

    @Test fun signedOutSourcesTakeTheirRowsAlongAndTheNumbersCloseUp() {
        val r = UnifiedHomeRig("uhp_out", ytm = false, spotify = false).also { rig = it }
        r.m.notePlaying("spotify:album:b1", "I've IVE", "x")
        r.m.notePlaying("lalbum:10", "strobo", null)
        show(r.m)
        until("the phone's row") { titles().any { it.endsWith("  최근 추가한 음악") } }
        assertEquals(listOf("최근 재생", "차트", "최근 추가한 음악"), titles().map { it.substringAfter("  ") }.filter { it != "플레이리스트" && it != "최근·많이 들은 곡" && it != "오늘의 추천" })
        assertFalse(texts().any { it.contains("빠른 선곡") || it.contains("기분에 맞춰") || it.contains("새로 나온") })
        assertEquals("no tile that can't be opened", 1, tagged(TAG_RECENT).size)
        assertTrue("Spotify is not asked", r.f.sent.isEmpty())
        assertTrue("nor YouTube Music", r.asked.isEmpty())
    }

    /** Each of the new rows alone on the home. */
    @Test fun noneOfTheNewRowsAsksSpotifysDeveloperApi() {
        for (row in listOf(UnifiedRow.MIXES, UnifiedRow.AGAIN, UnifiedRow.MOODS, UnifiedRow.LISTS, UnifiedRow.NEW_MUSIC, UnifiedRow.LIKELY, UnifiedRow.RANKINGS)) {
            act?.finish(); rig?.close()
            val r = UnifiedHomeRig("uhp_" + row.id).also { rig = it }
            listened(r)
            UnifiedRow.entries.forEach { r.m.unifiedHome.set(it, it == row) }
            show(r.m)
            until(row.name) { titles().size == 1 }
            settle()
            assertEquals(row.name, emptyList<String>(), r.f.sent.filter { it != "GET /me" })
        }
    }

    /**
     * The web player's home, as the core reads it out: two lists made for the user, one that plays again what was played, one
     * of Spotify's editors'; [page]: also its page made for the user, without it that one can't be learned.
     */
    private class WebHome(private val slowMs: Long = 0, private val page: Boolean = false) : com.oneuibook.siren.next.spotify.WebCatalog {
        val asked = java.util.Collections.synchronizedList(ArrayList<String>())
        private val daily = (1..6).map { list("37i9dQZF1E35$it", "Daily Mix $it", "Vaundy, yama") }
        private val again = listOf(list("37i9dQZF1Epa", "On Repeat", "Songs you love"), list("37i9dQZF1Epb", "Repeat Rewind", "Past favourites"))
        private fun answer(made: List<String>, again: List<String>, lists: List<String>) = org.json.JSONObject("""{"made":{"items":$made},"again":{"items":$again},"lists":{"items":$lists}}""")
        private fun list(id: String, name: String, line: String) = """{"type":"playlist","id":"$id","uri":"spotify:playlist:$id","name":"$name","description":"$line","images":[{"url":"https://i.scdn.co/image/$id","width":300,"height":300}],"owner":{"id":"spotify","display_name":"Spotify"}}"""
        override fun handles(path: String) = path == SpotifyHome.PATH || path == SpotifyHome.MADE
        override fun usable() = true
        override fun ask(path: String, quick: Boolean): org.json.JSONObject? {
            asked += path; if (slowMs > 0) Thread.sleep(slowMs)
            return when {
                path == SpotifyHome.PATH -> answer(listOf(list("37i9dQZF1EQj", "J-Pop 믹스", "Ado"), daily[2], list("37i9dQZEVXcb", "Discover Weekly", "New")), again.take(1), listOf(list("37i9dQZF1DXc", "J-Pop Now", "The editors")))
                page -> answer(daily, again, emptyList())
                else -> null
            }
        }
        override fun radio(seedUri: String): String? = null
    }

    /** The titles of what stands in the row [title], in its order. */
    private fun inRow(title: String): List<String> = texts().let { t ->
        val at = t.indexOfFirst { Regex("\\d+  " + Regex.escape(title)).matches(it) }
        if (at < 0) emptyList() else t.drop(at + 1).takeWhile { !Regex("\\d+  .+").matches(it) }
    }
    private fun only(m: BrowseModel, vararg rows: UnifiedRow) = UnifiedRow.entries.forEach { m.unifiedHome.set(it, it in rows) }

    /** UNIFIED_GAPS_PLAN UG3, HOME_MIXES_PLAN: what the services made in one row, the app's own and On Repeat in the next; gone with the answer. */
    @Test fun whatSpotifyMadeForTheUserStandsInTheRowsOnlyWhenItAnswers() {
        val three = listOf("1  나를 위한 믹스", "2  다시 듣기 믹스", "3  추천 플레이리스트")
        val r = UnifiedHomeRig("uhp_web").also { rig = it }
        listened(r)
        only(r.m, UnifiedRow.MIXES, UnifiedRow.AGAIN, UnifiedRow.LISTS)
        show(r.m)
        until("the rows without it") { titles() == three && "믹스 1" in inRow("나를 위한 믹스") && "많이 들은 곡 믹스" in inRow("다시 듣기 믹스") }
        assertFalse(texts().any { "Daily Mix" in it || "J-Pop Now" in it || "On Repeat" in it })
        rig?.close()

        val r2 = UnifiedHomeRig("uhp_web2").also { rig = it }
        listened(r2)
        only(r2.m, UnifiedRow.MIXES, UnifiedRow.AGAIN, UnifiedRow.LISTS)
        val web = WebHome()
        r2.f.spotify.web = web
        show(r2.m)
        until("Spotify's too") { "Daily Mix 3" in texts() && "J-Pop Now" in texts() }
        assertEquals(three, titles())
        val made = inRow("나를 위한 믹스"); val again = inRow("다시 듣기 믹스")
        assertTrue("Spotify's and YouTube Music's in turn: $made", made.indexOf("J-Pop 믹스") in 0 until made.indexOf("믹스 1") && made.indexOf("믹스 1") < made.indexOf("Daily Mix 3"))
        assertTrue("the app's first: $again", again.indexOf("많이 들은 곡 믹스") in 0 until again.indexOf("On Repeat"))
        assertTrue("each in its own row", "On Repeat" !in made && made.none { it.startsWith("Siren · ") })
        assertTrue(tagged(TAG_CARD_MARK).map { said(it).single() }.containsAll(listOf("Spotify", "YouTube Music")))
        until("the page made for the user, tried") { SpotifyHome.MADE in web.asked }
        show(r2.m)
        until("again") { "Daily Mix 3" in texts() }
        settle()
        assertEquals("asked of the web player once", 1, web.asked.count { it == SpotifyHome.PATH })
        assertEquals("nothing of the developer API", emptyList<String>(), r2.f.sent.filter { it != "GET /me" })
        tap("Daily Mix 3")
        assertEquals("spotify:playlist:37i9dQZF1E353", (r2.m.stack().last() as Route.Detail).item.uri)
    }

    /** User 12-25 "스포티파이 공앱은 데일리 믹스랑 다시 듣기 믹스앙 그런것도 있는데": on their home only J-Pop 믹스 and one Daily Mix had come. */
    @Test fun theDailyMixesStandFirstFromOneOn() {
        val r = UnifiedHomeRig("uhp_daily", ytm = false).also { rig = it }
        listened(r)
        only(r.m, UnifiedRow.MIXES, UnifiedRow.AGAIN)
        val web = WebHome(page = true)
        r.f.spotify.web = web
        show(r.m)
        until("the six") { inRow("나를 위한 믹스").filter { it.startsWith("Daily") }.let { it.size > 1 && it == (1..it.size).map { n -> "Daily Mix $n" } } }
        val all = r.m.unifiedHome.picks.spotifyHome()
        assertEquals((1..6).map { "Daily Mix $it" } + listOf("J-Pop 믹스", "Discover Weekly"), all.made.map { it.title })
        assertEquals("each once", listOf("On Repeat", "Repeat Rewind"), all.again.map { it.title })
        settle()
        assertEquals("each asked once, the home first", listOf(SpotifyHome.PATH, SpotifyHome.MADE), web.asked.toList())
        assertEquals("nothing of the developer API", emptyList<String>(), r.f.sent.filter { it != "GET /me" })
    }

    /** Without a service's there is no row of them, and the app's own keep theirs. */
    @Test fun theAppsOwnMixesStandAloneWithoutTheServices() {
        val r = UnifiedHomeRig("uhp_alone", ytm = false).also { rig = it }
        listened(r)
        only(r.m, UnifiedRow.MIXES, UnifiedRow.AGAIN)
        show(r.m)
        until("one row") { titles() == listOf("1  다시 듣기 믹스") && "많이 들은 곡 믹스" in texts() }
        assertTrue("no mark on them", tagged(TAG_CARD_MARK).isEmpty())
    }

    /** User 12-25, card "믹스 두 줄": Spotify's own home has the two rows too, of Spotify alone, so without marks. */
    @Test fun spotifysOwnHomeHasTheTwoRowsOfMixes() {
        val r = UnifiedHomeRig("uhp_sp_mixes").also { rig = it }
        listened(r)
        r.m.pickSource(Source.SPOTIFY)
        show(r.m)
        until("under 최근 재생, the app's own alone without the web player") { titles().take(2) == listOf("1  최근 재생", "2  다시 듣기 믹스") && "많이 들은 곡 믹스" in texts() }
        rig?.close()

        val r2 = UnifiedHomeRig("uhp_sp_mixes2").also { rig = it }
        listened(r2)
        r2.m.pickSource(Source.SPOTIFY)
        HomePrefs.ROWS.forEach { r2.m.homePrefs.set(it, it == "made" || it == "again") }
        r2.f.spotify.web = WebHome(page = true)
        show(r2.m)
        until("both") { titles() == listOf("1  나를 위한 믹스", "2  다시 듣기 믹스") && "Daily Mix 1" in inRow("나를 위한 믹스") && "On Repeat" in inRow("다시 듣기 믹스") }
        assertTrue("the app's own first", inRow("다시 듣기 믹스").first() == "많이 들은 곡 믹스")
        assertFalse("nothing of YouTube Music's", "믹스 1" in texts())
        assertTrue("no marks", tagged(TAG_CARD_MARK).isEmpty())
        assertEquals("nothing of the developer API", emptyList<String>(), r2.f.sent.filter { it != "GET /me" })
        shot("spotify_mixes")
        tap("많이 들은 곡 믹스")
        assertTrue(played.toString(), Regex("siren:mix:often spotify:track:\\S+ of \\d+").matches(played.single()))
        // (switched off in the settings, it goes)
        r2.m.homePrefs.set("again", false)
        show(r2.m)
        until("one") { titles() == listOf("1  나를 위한 믹스") }
    }

    /** The row is read again when the user's name comes, often while the first answer is on its way. */
    @Test fun theWebPlayersHomeIsAskedOnceForTwoWhoReadItTogether() {
        val r = UnifiedHomeRig("uhp_web_two").also { rig = it }
        val web = WebHome(slowMs = 300)
        r.f.spotify.web = web
        val got = java.util.concurrent.ConcurrentLinkedQueue<Int>()
        List(2) { Thread { got += r.m.unifiedHome.picks.spotifyHome(SpotifyHome.PATH).made.size }.apply { start() } }.forEach { it.join(10_000) }
        assertEquals("both have it", listOf(3, 3), got.toList())
        assertEquals("asked of the web player once", 1, web.asked.count { it == SpotifyHome.PATH })
    }

    @Test fun aMixOfTheAppsPlaysAndAMoodAndAChartOpen() {
        val r = UnifiedHomeRig("uhp_open").also { rig = it }
        listened(r)
        for (row in UnifiedRow.entries) r.m.unifiedHome.set(row, row in setOf(UnifiedRow.AGAIN, UnifiedRow.MOODS, UnifiedRow.RANKINGS))
        show(r.m)
        until("the rows") { titles() == listOf("1  다시 듣기 믹스", "2  기분에 맞춰", "3  차트") && "많이 들은 곡 믹스" in texts() }
        shot("open")
        tap("많이 들은 곡 믹스")
        assertTrue(played.toString(), Regex("siren:mix:often \\S+ of \\d+").matches(played.single()))
        assertEquals("no page opened", 0, r.m.stack().size)
        tap("휴식")
        assertEquals(Route.Listing("휴식", "ytmfeed:FEmusic_home|P_RELAX"), r.m.stack().last())
        r.m.back()
        settle()
        tap("한국\n인기곡")
        assertEquals(Route.Listing("한국 인기곡", "ytmfeed:FEmusic_charts|KR"), r.m.stack().last())
        until("its page") { r.asked.last() == "FEmusic_charts" }
        r.m.back()
        settle()
        tap("내 차트\n이번 달")
        until("the recap of every source") { "모든 소스 리캡" in texts() && "전체" in texts() }
        assertTrue("Spotify's songs and YouTube Music's are both in it", texts().containsAll(listOf("Vaundy 1", "Vaundy 2", "踊り子")))
        assertTrue("no request for it", r.f.sent.none { "top" in it })
    }

    @Test fun nothingSignedInAsksToConnect() {
        val r = UnifiedHomeRig("uhp_none", ytm = false, device = false, spotify = false).also { rig = it }
        show(r.m)
        until("the card") { act!!.getString(com.oneuibook.siren.next.R.string.connect_spotify) in texts() }
    }

    /**
     * Code audit 12-25 B: Spotify ends the sign-in (after 180 days, or the user took the app's access away) while a page is
     * open. The page says so by itself with the way back in, also where another source fills it; signing out does not.
     */
    @Test fun aSignInSpotifyEndedAsksToConnectOnEveryHomeAndLibrary() {
        val r = UnifiedHomeRig("uhp_lapse", account = true).also { rig = it }
        fun str(id: Int) = act!!.getString(id)
        val connect = com.oneuibook.siren.next.R.string.connect_spotify
        val again = com.oneuibook.siren.next.R.string.connect_again
        val first = listOf(com.oneuibook.siren.next.R.string.connect_message, com.oneuibook.siren.next.R.string.lib_signin)
        fun end() {
            r.f.token = { HttpResponse(400, """{"error":"invalid_grant","error_description":"Refresh token expired"}""") }
            r.f.auth.expire()
            // (any request of the app's, off the screen's thread)
            Thread { runCatching { r.f.api.call("GET", "/me/player") } }.apply { start(); join() }
        }
        fun back() { r.f.token = { HttpResponse(200, """{"access_token":"AT","refresh_token":"RT","expires_in":3600,"scope":"streaming"}""") }; r.f.signIn(); r.m.refresh++ }
        fun places() = listOf(BrowseMode.UNIFIED to Tab.HOME, BrowseMode.UNIFIED to Tab.LIBRARY, BrowseMode.SPOTIFY to Tab.HOME, BrowseMode.SPOTIFY to Tab.LIBRARY, BrowseMode.SPOTIFY to Tab.EXPLORE)
        for ((mode, tab) in places()) {
            r.m.pickMode(mode); r.m.select(tab)
            show(r.m)
            assertFalse("$mode $tab signed in", str(connect) in texts())
            end()
            until("$mode $tab: the card") { str(connect) in texts() }
            assertTrue("$mode $tab: it says why", str(again) in texts())
            assertTrue("$mode $tab: not the words for a first time", first.none { str(it) in texts() })
            assertEquals("nobody's name and picture", null, r.m.profile.value)
            back()
            until("$mode $tab: the card gone") { str(connect) !in texts() }
        }
        r.m.pickMode(BrowseMode.UNIFIED); r.m.select(Tab.HOME)
        show(r.m)
        r.m.logout(actions)
        settle()
        assertFalse("signed out by the user: the other sources' home, as before", str(connect) in texts())
        for ((tab, words) in listOf(Tab.HOME to first[0], Tab.LIBRARY to first[1], Tab.EXPLORE to first[0])) {
            r.m.pickMode(BrowseMode.SPOTIFY); r.m.select(tab)
            show(r.m)
            until("$tab: the card of a first time") { str(words) in texts() }
            assertFalse("$tab: nothing about an ended sign-in", str(again) in texts())
        }
    }

    @Config(sdk = [35], qualifiers = "ko-w411dp-h9000dp-night-mdpi")
    @Test fun everyRowCanBeSwitchedOn() {
        val r = UnifiedHomeRig("uhp_all").also { rig = it }
        UnifiedRow.entries.forEach { r.m.unifiedHome.set(it, true) }
        r.m.playlists!!.toggleLiked(UnifiedPlaylists.Entry(id = "t2", uri = "spotify:track:t2", title = "밤양갱", artist = "비비"))
        show(r.m)
        until("the last rows") { titles().any { it.endsWith("내 기기 앨범") } && titles().any { it.endsWith("추천 앨범") } }
        val names = titles().map { it.substringAfter("  ") }
        for (n in listOf("회원님을 위한 최신 음악", "좋아요 표시한 곡", "저장한 앨범", "나를 위한 믹스")) assertTrue("$n in $names", n in names)
        assertTrue("what the rows above show is not there again: $names", names.none { it == "나만의 믹스" || it == "연말연시" || it == "비슷한 아티스트" })
        assertEquals("the quick picks stay one row", 1, names.count { it == "빠른 선곡" })
        assertEquals("numbered without a gap in what is asked for", names.size, names.distinct().size)
        shot("all")
    }

    /** A row that goes sideways: how far (px), and its cards on the screen as they stand (left edge, width); songs and words are none. */
    private class Sideways(val goes: Float, val cards: List<Pair<Float, Float>>)
    private fun sideways(): Map<String, Sideways> {
        val all = nodes().filter { it.layoutInfo.isPlaced }
        val heads = all.mapNotNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text?.takeIf { Regex("\\d+  .+").matches(it) }?.let { it.substringAfter("  ") to n.positionInRoot.y } }
        val rails = all.filter { it.config.getOrNull(SemanticsProperties.HorizontalScrollAxisRange) != null }
        return heads.mapIndexedNotNull { i, (title, y) ->
            val rail = rails.firstOrNull { it.positionInRoot.y > y && it.positionInRoot.y < (heads.getOrNull(i + 1)?.second ?: Float.MAX_VALUE) } ?: return@mapIndexedNotNull null
            title to Sideways(rail.config[SemanticsProperties.HorizontalScrollAxisRange].maxValue(), all(rail).filter { it.layoutInfo.isPlaced && it.config.getOrNull(SemanticsActions.OnClick) != null && it.size.height >= 100 }
                .map { it.positionInRoot.x to it.size.width.toFloat() }.filter { it.first < 411f }.sortedBy { it.first })
        }.toMap()
    }
    /** Whether the row's cards stand as a folding rail's do ([RailGeometry]); false: every one is as wide as the first. */
    private fun folds(title: String, r: Sideways): Boolean {
        val full = r.cards.first().second
        if (r.cards.all { it.second == full }) return false
        val end = maxOf(4, PAGE_MARGIN - 12)
        val g = RailGeometry(((r.goes + 411 - PAGE_MARGIN - end + 12) / (full + 12)).roundToInt(), full.toInt(), 12, PAGE_MARGIN, end, 411)
        assertEquals("$title: as Cider's", g.layout(0f).map { it.left.toFloat() to it.width.toFloat() }, r.cards)
        return true
    }

    /** User 12-24 "앨범 스크롤할때 늘어나는 그게 없음": the unified home's rows of covers, of any source, fold at the right edge as Spotify's home's do. */
    @Config(sdk = [35], qualifiers = "ko-w411dp-h9000dp-night-mdpi")
    @Test fun everyRowOfCoversFoldsAtItsRightEdge() {
        val r = UnifiedHomeRig("uhp_folds").also { rig = it }
        listened(r)
        UnifiedRow.entries.forEach { r.m.unifiedHome.set(it, true) }
        // (YouTube Music's mixes alone here are too few to go sideways)
        r.f.spotify.web = WebHome(page = true)
        show(r.m)
        until("the last rows") { titles().any { it.endsWith("내 기기 앨범") } && titles().any { it.endsWith("추천 앨범") } && "Daily Mix 1" in texts() }
        settle()
        val rows = sideways().filterValues { it.goes > 0f && it.cards.isNotEmpty() }
        val (fold, flat) = rows.entries.partition { folds(it.key, it.value) }.let { (a, b) -> a.map { it.key } to b.map { it.key } }
        println("fold: $fold\nflat: $flat")
        // (round pictures, songs, words and the charts' tiles stay as they are)
        val still = listOf("기분에 맞춰", "최근·많이 들은 곡", "빠른 선곡", "좋아할 만한 아티스트", "차트", "좋아요 표시한 곡", "자주 듣는 아티스트", "나의 차트")
        assertEquals("rows of covers that do not fold", emptyList<String>(), flat - still.toSet())
        assertEquals("rows that should not", emptyList<String>(), fold.filter { it in still })
        for (n in listOf("나를 위한 믹스", "다시 듣기 믹스", "추천 플레이리스트", "플레이리스트", "새로 나온 음악", "오늘의 추천", "최근 추가한 음악", "내 기기 앨범")) assertTrue("$n in $fold", n in fold)
        // (without the row its lists are in, YouTube Music's own shelf of them shows)
        r.m.unifiedHome.set(UnifiedRow.LISTS, false)
        show(r.m)
        until("its shelf") { sideways()["연말연시"]?.cards?.isNotEmpty() == true }
        assertTrue(folds("연말연시", sideways().getValue("연말연시")))
        // YouTube Music's own home shows the same shelf, folding too (user 12-25 02:45 KST "ㅇㅇ", asked about that home and the artist page)
        r.m.pickSource(Source.YTM)
        show(r.m)
        until("YouTube Music's own") { sideways()["연말연시"]?.cards?.isNotEmpty() == true }
        settle()
        val (own, ownFlat) = sideways().filterValues { it.goes > 0f && it.cards.isNotEmpty() }.entries.partition { folds(it.key, it.value) }.let { (a, b) -> a.map { it.key } to b.map { it.key } }
        assertEquals(listOf("연말연시"), own)
        assertEquals("round pictures stay as they are", listOf("비슷한 아티스트"), ownFlat)
    }

    /** One of the app's own mixes narrowed at the edge shows the middle of its picture, as a cover does: its three covers as large and as they lay. */
    @Test fun aMixNarrowedAtTheEdgeIsCutNotSqueezed() {
        val r = UnifiedHomeRig("uhp_mix_cut").also { rig = it }
        fun mix(k: MixKind) = SirenMix(k, "", (1..3).map { LibraryRow(listOf(BrowseItem("track", "${k.id}$it", "spotify:track:${k.id}$it", "Song $it", image = "https://i.scdn.co/image/${k.id}$it"))) })
        val (a, b, c, d) = MixKind.entries.map(::mix)
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act!!.setContent { androidx.compose.foundation.layout.Column {
            // (the same mix third, at the edge, and first)
            for (own in listOf(listOf(a, b, c, d), listOf(c, a, b, d))) MixesRow(r.m, actions, com.oneuibook.siren.next.R.string.home_mixes, 1, own, emptyList(), 150.dp)
        } }
        val name = act!!.getString(com.oneuibook.siren.next.R.string.mix_missed)
        val v = act!!.window.decorView
        fun picture() = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        repeat(3) { settle(); picture() }
        val (cut, whole) = nodes().filter { n -> n.layoutInfo.isPlaced && n.config.getOrNull(SemanticsActions.OnClick) != null && said(n).any { it.startsWith(name) } }.sortedBy { it.positionInRoot.y }
        assertEquals(150, whole.size.width)
        assertTrue("narrowed: ${cut.size}", cut.size.width in 40..90 && cut.size.height == 150)
        val p = picture()
        var off = 0; var n = 0; val seen = HashSet<Int>()
        // (above the words; the edges have their own rim and corners)
        for (y in 6 until 80) for (dx in -(cut.size.width / 2 - 4)..(cut.size.width / 2 - 4)) {
            fun at(x: androidx.compose.ui.semantics.SemanticsNode) = p.getPixel((x.positionInWindow.x + x.size.width / 2f + dx).toInt(), (x.positionInWindow.y + y).toInt())
            val i = at(cut); val j = at(whole)
            seen += j; n++
            if ((0..2).any { k -> kotlin.math.abs((i shr 8 * k and 255) - (j shr 8 * k and 255)) > 24 }) off++
        }
        assertTrue("there is a picture (${seen.size} colours)", seen.size > 20)
        assertTrue("$off of $n px are not the whole one's middle", off < n / 20)
    }

    /** Explore's new music is the same row as home's. */
    @Test fun exploresNewMusicFoldsAsHomesDoes() {
        val r = UnifiedHomeRig("uhp_explore_folds").also { rig = it }
        r.m.select(Tab.EXPLORE)
        show(r.m)
        until("its rows") { "4  새로 나온 음악" in titles() }
        settle()
        val rows = sideways()
        assertTrue("new music", folds("새로 나온 음악", rows.getValue("새로 나온 음악")))
        assertFalse("the charts' tiles", folds("차트", rows.getValue("차트")))
    }

    @Test fun exploreShowsOneSourceAtATimeAndKeepsTheLastOne() {
        val r = UnifiedHomeRig("uhp_explore").also { rig = it }
        val m = r.m
        m.select(Tab.EXPLORE)
        show(m)
        until("every source's") { "1  분위기 및 상황" in texts() }
        assertEquals(listOf("전체", "Spotify", "YouTube Music", "내 기기"), all(tagged(UnifiedExplore.TAG_SOURCES).single()).flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }.take(4))
        tap("Spotify")
        until("Spotify's shelves") { "1  최근 들은 곡" in texts() }
        settle()
        assertTrue("새로 추천" in texts())
        shot("explore")
        val sent = r.f.sent.size
        tap("YouTube Music")
        until("YouTube Music's") { r.asked.contains("FEmusic_explore") && "1  최근 들은 곡" !in texts() }
        settle()
        assertTrue("it has nothing to draw again", tagged(UnifiedExplore.TAG_AGAIN).isEmpty())
        assertEquals("Spotify is not asked for it", sent, r.f.sent.size)
        tap("내 기기")
        until("the phone's songs") { "踊り子" in texts() }
        shot("explore_device")
        assertEquals(Source.LOCAL, UnifiedExplore.source(m))
        show(m)
        until("the phone's again") { "踊り子" in texts() }
    }

    @Test fun exploresFirstChipHasEverySourceAndAsksSpotifyNothing() {
        val r = UnifiedHomeRig("uhp_whole").also { rig = it }
        val m = r.m
        m.select(Tab.EXPLORE)
        show(m)
        val six = listOf("1  분위기 및 상황", "2  장르", "3  차트", "4  새로 나온 음악", "5  내 기기의 장르", "6  내 기기의 폴더")
        until("its rows") { titles() == six }
        for (t in listOf("집중", "운동", "K-Pop", "J-Pop\n2곡", "R&B\n1곡", "Vaundy")) assertTrue("$t in ${texts()}", t in texts())
        assertTrue("nothing here to draw again", tagged(UnifiedExplore.TAG_AGAIN).isEmpty())
        val asked = { r.asked.filter { it.isNotEmpty() }.sorted() }
        assertEquals("the moods and the new music, once", listOf("FEmusic_explore", "FEmusic_moods_and_genres"), asked())
        assertEquals("Spotify: ${r.f.sent}", 0, r.f.sent.size)
        shot("explore_all")
        show(m)
        until("its rows again") { titles() == six }
        settle()
        assertEquals("reopened: nothing", 2, asked().size)
        assertEquals(0, r.f.sent.size)
        // a genre's songs, then a folder's
        tap("J-Pop\n2곡")
        until("the genre's songs") { "踊り子" in texts() && "Solo" in texts() }
        assertFalse("not another genre's", "밤양갱" in texts())
        m.back()
        until("explore") { titles() == six }
        tap("Vaundy")
        until("the folder's song") { "踊り子" in texts() }
        assertFalse("not another folder's", "Solo" in texts())
        // a mood opens what YouTube Music has for it
        m.back()
        until("explore") { titles() == six }
        tap("집중")
        assertTrue((m.stack(Tab.EXPLORE).last() as Route.Listing).let { it.title == "집중" && it.kind.startsWith("ytmfeed:") })
    }

    @Test fun exploreWithoutYouTubeMusicsAnswerShowsTheRest() {
        val r = UnifiedHomeRig("uhp_whole_off", ytm = false).also { rig = it }
        com.oneuibook.siren.next.ytm.Ytm.http = com.oneuibook.siren.next.spotify.Http { _, _, _, _ -> com.oneuibook.siren.next.spotify.HttpResponse(503, "") }
        r.m.select(Tab.EXPLORE)
        show(r.m)
        until("the rows that do not need it") { titles() == listOf("1  차트", "2  내 기기의 장르", "3  내 기기의 폴더") }
    }

    /** 12-24: YouTube Music's home came without music and what fills it not at all: "could not load, try again", also over an empty page kept before. */
    @Test fun youTubeMusicsHomeThatCouldNotBeFilledOffersToTryAgain() {
        val r = UnifiedHomeRig("uhp_ytm_thin").also { rig = it }
        var up = false
        com.oneuibook.siren.next.ytm.Ytm.http = com.oneuibook.siren.next.spotify.Http { _, _, _, body ->
            val home = org.json.JSONObject(body ?: "{}").optString("browseId") == "FEmusic_home"
            val file = if (up) "feed_home_full.json" else "feed_home_signedout.json"
            if (home) com.oneuibook.siren.next.spotify.HttpResponse(200, javaClass.classLoader!!.getResourceAsStream("ytm/$file")!!.use { it.readBytes().toString(Charsets.UTF_8) })
            else com.oneuibook.siren.next.spotify.HttpResponse(503, "")
        }
        com.oneuibook.siren.next.ytm.YtmKeep.put("home||" + YtmHome.account(), com.oneuibook.siren.next.ytm.YtmFeed())
        r.m.pickSource(Source.YTM)
        show(r.m)
        until("it says that it could not load") { texts().any { it.startsWith("불러오지 못했어요") } }
        assertFalse(texts().any { it.contains("보여 줄 음악이 없어요") })
        assertTrue("nor why there would be none", tagged(TAG_YTM_NOTHING).isEmpty())
        up = true
        tap("다시 시도")
        until("its rows") { titles().size >= 3 }
        assertFalse(texts().any { it.startsWith("불러오지 못했어요") })
    }

    @Test fun eachSourcesOwnPagesAreAsTheyWere() {
        val r = UnifiedHomeRig("uhp_own").also { rig = it }
        val m = r.m
        m.pickSource(Source.SPOTIFY)
        show(m)
        until("Spotify's home") { titles().any { it.endsWith("나의 차트") } || titles().size > 6 }
        assertTrue("no marks", tagged(TAG_CARD_MARK).isEmpty())
        assertFalse(texts().any { it.contains("빠른 선곡") })
        m.select(Tab.EXPLORE)
        settle()
        assertTrue(tagged(UnifiedExplore.TAG_SOURCES).isEmpty())
    }

    @Test fun theSettingsShowTheUnifiedHomesRowsWhileItIsOn() {
        val r = UnifiedHomeRig("uhp_set").also { rig = it }
        val m = r.m
        m.select(Tab.SETTINGS)
        m.open(Route.Settings("look_home"))
        show(m)
        // (one card a row; its eye says which)
        fun eyes() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
        until("the rows") { "홈의 나머지 줄 보이기" in eyes() }
        shot("settings")
        assertEquals("on: its eye hides it", 1, eyes().count { it == "빠른 선곡 숨기기" })
        assertEquals("off: its eye shows it", 1, eyes().count { it == "내 기기 앨범 보이기" })
        m.pickSource(Source.SPOTIFY)
        show(m)
        until("Spotify's rows") { "홈의 나머지 줄 보이기" !in eyes() && "오늘의 추천 숨기기" in eyes() }
    }

    /** A phone's half page beside the player: the chips and the picture-only button fit. */
    @Config(sdk = [35], qualifiers = "ko-w347dp-h823dp-night-mdpi")
    @Test fun theNarrowPagesFit() {
        val r = UnifiedHomeRig("uhp_half").also { rig = it }
        r.m.select(Tab.EXPLORE)
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act!!.setContent { CompositionLocalProvider(LocalPageW provides 347f) { BrowseHost(r.m, actions, Modifier.fillMaxSize(), PaddingValues(bottom = 80.dp)) } }
        settle()
        until("the chips") { tagged(UnifiedExplore.TAG_SOURCES).size == 1 }
        tap("Spotify")
        until("the button") { tagged(UnifiedExplore.TAG_AGAIN).size == 1 }
        assertFalse("no words on it", "새로 추천" in texts())
        // (clipped at the row's end: as wide as it is itself when all of it shows)
        fun whole(chip: String) = nodes().filter { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == chip } }.all { it.boundsInRoot.width >= it.size.width - 1f && it.boundsInRoot.right < 347f }
        assertTrue("the chips before the last are inside", whole("전체") && whole("Spotify") && whole("YouTube Music"))
        assertTrue("and stop at the button", nodes().filter { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "내 기기" } }.all { it.boundsInRoot.right < 347f - 46f })
        shot("half_explore")
        tap("내 기기")
        until("the phone's songs") { "踊り子" in texts() }
        settle()
        shot("half_explore_device")
        assertTrue("the last one moves in when it is picked", whole("내 기기"))
        r.m.select(Tab.HOME)
        settle()
        shot("half")
    }
}
