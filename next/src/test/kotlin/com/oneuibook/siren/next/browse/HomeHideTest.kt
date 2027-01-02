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
import com.oneuibook.siren.next.settings.LookKeys
import com.oneuibook.siren.next.settings.SettingsBackup
import com.oneuibook.siren.next.settings.TAG_HIDDEN_ROW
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

/**
 * What the user keeps off home, how many cards a row has, the row that could not be read and a card two rows have
 * (docs/FULL_SPEC_PLAN.md C3). Pictures: HOME_HIDE_SHOTS, in build/outputs/ui-screens/home_hide_*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h2400dp-night-mdpi")
class HomeHideTest {
    private var rig: UnifiedHomeRig? = null
    private var act: ComponentActivity? = null
    @Before fun pace() { Frames.fresh(); Frames.pace(); Images.fetch = Fixtures::fakeImage; Images.dir = null; HomeMeter.clear() }
    @After fun close() { gone(); rig?.close() }
    private fun gone() { act?.setContent {}; org.robolectric.shadows.ShadowLooper.idleMainLooper(); act?.finish() }

    private val actions = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
        override fun playUris(uris: List<String>, index: Int) {}
        override fun openPlayer() {}
        override fun login() {}
    }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }
    private fun nodes() = root(act!!.window.decorView)!!.let { it.measureAndLayoutForTest(); all(it.semanticsOwner.unmergedRootSemanticsNode) }
    private fun textsOf(l: List<SemanticsNode>) = l.flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
    private fun texts() = textsOf(nodes())
    private fun tagged(tag: String) = nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
    /** The smallest thing that can be pressed (or held) with [text] in it. */
    private fun with(text: String, long: Boolean = false) = nodes().filter { n -> n.config.getOrNull(if (long) SemanticsActions.OnLongClick else SemanticsActions.OnClick) != null && text in textsOf(all(n)) }.minByOrNull { all(it).size }
    private fun tap(text: String) { (with(text) ?: error("nothing to press: $text\n${texts()}")).config[SemanticsActions.OnClick].action!!.invoke(); settle() }
    private fun hold(text: String) { (with(text, true) ?: error("nothing to hold: $text\n${texts()}")).config[SemanticsActions.OnLongClick].action!!.invoke(); settle() }

    private fun show(m: BrowseModel) {
        gone()
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act!!.setContent { CompositionLocalProvider(LocalPageW provides 411f) { BrowseHost(m, actions, Modifier.fillMaxSize(), PaddingValues()) } }
        settle()
    }
    private fun settle() { repeat(3) { Frames.run(300); Frames.work(6) } }
    private fun until(what: String, ok: () -> Boolean) {
        repeat(60) { if (ok()) return; Frames.work(2) }
        throw AssertionError("never: $what\n${texts()}")
    }
    private fun shot(name: String) {
        if (System.getenv("HOME_HIDE_SHOTS") == null) return
        val v = act!!.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        File("build/outputs/ui-screens").apply { mkdirs() }.resolve("home_hide_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun spotify(name: String): UnifiedHomeRig = UnifiedHomeRig(name).also { rig = it; it.m.pickSource(Source.SPOTIFY) }

    private fun album(id: String, by: String, uri: String = "") = BrowseItem("album", id, "spotify:album:$id", "Album $id", by, artists = listOf(ByArtist(by, uri)))

    @Test fun anArtistTakesTheirSongsAndAlbumsOfThatSourceAlone() {
        val artist = BrowseItem("artist", "a1", "spotify:artist:a1", "Vaundy")
        val h = HomeHidden.artist(artist)!!
        assertTrue(h.takes(artist))
        assertTrue(h.takes(album("x", "Vaundy", "spotify:artist:a1")))
        assertFalse("another of the same name", h.takes(album("x", "Vaundy", "spotify:artist:a2")))
        assertTrue("where the list has no address, by name", h.takes(album("x", "vaundy")))
        assertFalse("a playlist named after them stays", h.takes(BrowseItem("playlist", "p", "spotify:playlist:p", "This Is Vaundy", "Vaundy")))
        assertFalse("another source's", h.takes(BrowseItem(com.oneuibook.siren.next.ytm.Ytm.TYPE_ARTIST, "UC1", "ytm:UC1", "Vaundy")))
        val card = HomeHidden.card(album("x", "Vaundy"))
        assertTrue(card.takes(album("x", "Vaundy")))
        assertFalse("only the one", card.takes(album("y", "Vaundy")))
    }

    @Test fun whatIsHiddenIsKeptAndInTheBackupButNotAmongTheSharedLooks() {
        val r = spotify("hh_keep")
        r.m.homeHides.add(HomeHidden.card(album("x", "Vaundy")))
        r.m.homeHides.add(HomeHidden.card(album("x", "Vaundy")))
        assertEquals("once", 1, r.m.homeHides.all.size)
        assertEquals("there after a restart", r.m.homeHides.all, HomeHides(r.f.prefs).all)
        assertTrue(SettingsBackup.allowed(HomeHides.PREF, r.f.prefs.getString(HomeHides.PREF, null)))
        assertFalse(HomeHides.PREF in LookKeys.ALL)
    }

    @Test fun aCardHiddenIsGoneAtOnceAndComesBackByTheNotice() {
        val r = spotify("hh_hide")
        show(r.m)
        until("home") { with("Workout", true) != null }
        hold("Workout")
        assertTrue(texts().toString(), "홈에서 숨기기" in texts())
        assertFalse("a playlist is by no artist", "이 아티스트를 홈에서 빼기" in texts())
        tap("홈에서 숨기기")
        assertFalse(texts().toString(), "Workout" in texts())
        assertTrue(texts().toString(), texts().containsAll(listOf("홈에서 숨겼어요", "되돌리기")))
        shot("hidden")
        tap("되돌리기")
        assertTrue("it is there again", "Workout" in texts())
        assertTrue(r.m.homeHides.all.isEmpty())
        Frames.run(3000)
        assertTrue(tagged(TAG_NOTICE_ANSWER).isEmpty())
    }

    @Test fun theSettingsListThemAndGiveThemBack() {
        val r = spotify("hh_list")
        r.m.homeHides.add(HomeHidden.card(BrowseItem("playlist", "p1", "spotify:playlist:p1", "One")))
        r.m.homeHides.add(HomeHidden.artist(BrowseItem("artist", "a1", "spotify:artist:a1", "Vaundy"))!!)
        r.m.select(Tab.SETTINGS); r.m.open(Route.Settings("home_hidden"))
        show(r.m)
        assertEquals(2, tagged(TAG_HIDDEN_ROW).size)
        shot("list")
        tap("되돌리기")
        assertEquals("the one pressed", listOf("One"), r.m.homeHides.all.map { it.title })
        tap("모두 되돌리기")
        assertTrue(r.m.homeHides.all.isEmpty())
        assertTrue("숨긴 것이 없어요" in texts())
    }

    @Test fun aRowThatFailedSaysSoAndTriesAgain() {
        val r = spotify("hh_fail")
        val path = r.f.answers.keys.first { it.startsWith("/me/albums") }
        val good = r.f.answers.getValue(path)
        r.f.answers[path] = { HttpResponse(500, "{}") }
        show(r.m)
        until("the row that failed") { tagged(TAG_HOME_FAILED).isNotEmpty() }
        assertTrue(texts().toString(), "불러오지 못했어요" in texts())
        shot("failed")
        val n = tagged(TAG_HOME_FAILED).size
        r.f.answers[path] = good
        tap("다시 시도")
        until("it is read again") { tagged(TAG_HOME_FAILED).size < n }
    }

    @Test fun aCardOfTwoRowsStandsInTheFirstAlone() {
        val r = spotify("hh_twice")
        r.f.ok("/me/playlists?limit=50", Fixtures.page(Fixtures.playlist("p1", "드라이브"), *(2..5).map { Fixtures.playlist("p$it", "List $it") }.toTypedArray()))
        show(r.m)
        until("home") { with("List 2", true) != null && with("드라이브", true) != null }
        settle()
        assertEquals("the recent row's alone", 1, texts().count { it == "드라이브" })
        assertTrue(HomeMeter.line(), Regex("home twice \\d+/[1-9]\\d*,.*").matches(HomeMeter.line()))
    }

    @Test fun theNumberOfCardsIsTheUsers() {
        val r = spotify("hh_count")
        val p = r.f.prefs
        val row = HomePrefs.key("recent")
        assertEquals("as it always was", HomeCount.NORMAL, HomeCount.of(p, row))
        assertEquals(null, HomeCount.most(p, row))
        HomeCount.set(p, row, HomeCount.FEW)
        assertEquals(4, HomeCount.most(p, row))
        HomeCount.set(p, row, HomeCount.MANY)
        assertEquals(16, HomeCount.of(p, row).cap(RECENT_HOME))
        assertEquals("a row that has all there is offers no more", listOf(HomeCount.FEW, HomeCount.NORMAL), HomeCount.choices(HomePrefs.key("playlists")))
        assertTrue(HomeCount.choices(HomePrefs.key("charts")).isEmpty())
        r.m.select(Tab.SETTINGS); r.m.open(Route.Settings("home_counts"))
        show(r.m)
        tap("최근 재생"); tap("적게")
        assertEquals(HomeCount.FEW, HomeCount.of(p, row))
    }

    @Test fun theBoardMovesARowByItsButtons() {
        val r = spotify("hh_ways")
        r.m.select(Tab.SETTINGS); r.m.open(Route.Settings("look_home"))
        show(r.m)
        fun way(t: String) = nodes().firstOrNull { t in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() && it.config.getOrNull(SemanticsActions.OnClick) != null }
        until("the board") { way("최근 재생 아래로 옮기기") != null }
        settle()
        shot("board")
        assertEquals("the first has no way up", null, way("최근 재생 위로 옮기기"))
        way("최근 재생 아래로 옮기기")!!.config[SemanticsActions.OnClick].action!!.invoke(); settle()
        assertEquals(1, r.m.homePrefs.order().indexOf("recent"))
        way("최근 재생 위로 옮기기")!!.config[SemanticsActions.OnClick].action!!.invoke(); settle()
        assertEquals(HomePrefs.FIRST, r.m.homePrefs.order())
    }

    /** What is hidden on one source's home leaves another's alone; YouTube Music's home not answering is said once. */
    @Test fun theUnifiedHomeSaysOnceThatYoutubeMusicDidNotAnswer() {
        val r = UnifiedHomeRig("hh_uni").also { rig = it }
        val good = com.oneuibook.siren.next.ytm.Ytm.http
        com.oneuibook.siren.next.ytm.Ytm.http = com.oneuibook.siren.next.spotify.Http { method, url, headers, body ->
            if ("FEmusic_home" in body.orEmpty()) HttpResponse(500, "{}") else good.request(method, url, headers, body)
        }
        show(r.m)
        until("it is said") { tagged(TAG_HOME_FAILED).isNotEmpty() }
        settle()
        assertEquals(texts().toString(), 1, tagged(TAG_HOME_FAILED).size)
    }

    @Test fun theRowsPickedForTheUserGoAllAtOnce() {
        val r = spotify("hh_picked")
        r.m.homePrefs.picked = false
        assertFalse(r.m.homePrefs.shows("today"))
        assertTrue("its own switch is as it was", r.m.homePrefs.on("today"))
        assertTrue(r.m.homePrefs.shows("recent") && r.m.homePrefs.shows("playlists") && r.m.homePrefs.shows("liked"))
        val rows = r.m.unifiedHome.rows { true }
        assertFalse(UnifiedRow.LIKELY in rows || UnifiedRow.HEARD in rows)
        assertTrue(UnifiedRow.RECENT in rows && UnifiedRow.PLAYLISTS in rows)
    }

    /** 24.4: what one account's home had is not shown to the next. */
    @Test fun signingOutForgetsWhatSpotifysHomeKept() {
        val r = UnifiedHomeRig("hh_out", account = true).also { rig = it }
        r.m.pickSource(Source.SPOTIFY)
        val path = SPOTIFY_PLAYLISTS
        assertTrue(Items.of(r.m.spotify.page(path)).isNotEmpty())
        assertTrue(r.m.spotify.fromSaved { r.m.spotify.page(path) }.length() > 0)
        r.m.logout(actions)
        until("signed out") { !r.m.loggedIn() }
        Frames.work(6)
        assertTrue("nothing is kept", runCatching { r.m.spotify.fromSaved { r.m.spotify.page(path) } }.getOrNull()?.length() ?: 0 == 0)
    }

    private companion object { const val SPOTIFY_PLAYLISTS = com.oneuibook.siren.next.spotify.SpotifyBrowse.MY_PLAYLISTS }
}
