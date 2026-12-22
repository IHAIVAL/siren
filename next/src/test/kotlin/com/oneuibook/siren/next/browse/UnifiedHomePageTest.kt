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
    @After fun close() { act?.finish(); rig?.close() }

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
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
    private fun nodes() = root(act!!.window.decorView)!!.let { it.measureAndLayoutForTest(); all(it.semanticsOwner.unmergedRootSemanticsNode) }
    private fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
    private fun tagged(tag: String) = nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
    private fun said(n: SemanticsNode) = all(n).flatMap { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
    private fun tap(text: String) = nodes().filter { n -> n.config.getOrNull(SemanticsActions.OnClick) != null &&
        all(n).any { x -> x.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } || text in x.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() } }
        .minBy { all(it).size }.config[SemanticsActions.OnClick].action!!.invoke()

    private fun show(m: BrowseModel) {
        act?.finish()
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

    private val six = listOf("1  최근 재생", "2  최근·많이 들은 곡", "3  플레이리스트", "4  빠른 선곡", "5  오늘의 추천", "6  최근 추가한 음악")
    /** The home's row titles, "n  name" (최근 재생's number stands apart from its name). */
    private fun titles(): List<String> {
        val t = texts()
        return t.mapIndexedNotNull { i, s -> if (Regex("\\d+  ").matches(s)) s + t[i + 1] else s.takeIf { Regex("\\d+  .+").matches(it) } }
    }

    @Test fun theShortHomeHasSixRowsAndAsksSpotifySevenTimesAtMost() {
        val r = UnifiedHomeRig("uhp_six").also { rig = it }
        val m = r.m
        m.notePlaying("ytm:MPREb_WHIP", "Whiplash", "https://i/whip.jpg")
        m.notePlaying("lalbum:11", "밤양갱", null)
        show(m)
        until("the six rows") { titles() == six }
        // (three cards are in view: the app's own two, which wear no mark, and Spotify's first)
        until("the cards' marks") { tagged(TAG_CARD_MARK).map { said(it).single() } == listOf("Spotify") }
        println("spotify, first open: ${r.f.sent}")
        assertTrue("seven at most: ${r.f.sent}", r.f.sent.size <= 7)
        assertEquals("the home feed once, the playlists once", listOf("FEmusic_home", "FEmusic_liked_playlists"), r.asked.filter { it.isNotEmpty() }.sorted())
        assertEquals("eight tiles at most", true, tagged(TAG_RECENT).size in 3..RECENT_HOME)
        assertTrue("공용" in texts() || nodes().any { n -> said(n).any { it.endsWith(", 공용") } })
        shot("phone")
        val sent = r.f.sent.size
        show(m)
        until("the rows again") { titles() == six }
        assertEquals("opened again: nothing asked", sent, r.f.sent.size)
        assertEquals(2, r.asked.count { it.isNotEmpty() })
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
        until("the phone's row") { "4  최근 추가한 음악" in titles() }
        assertFalse(texts().any { it.contains("빠른 선곡") || it.contains("오늘의 추천") })
        assertEquals("no tile that can't be opened", 1, tagged(TAG_RECENT).size)
        assertTrue("Spotify is not asked", r.f.sent.isEmpty())
        assertTrue("nor YouTube Music", r.asked.isEmpty())
    }

    @Test fun nothingSignedInAsksToConnect() {
        val r = UnifiedHomeRig("uhp_none", ytm = false, device = false, spotify = false).also { rig = it }
        show(r.m)
        until("the card") { act!!.getString(com.oneuibook.siren.next.R.string.connect_spotify) in texts() }
    }

    @Config(sdk = [35], qualifiers = "ko-w411dp-h9000dp-night-mdpi")
    @Test fun everyRowCanBeSwitchedOn() {
        val r = UnifiedHomeRig("uhp_all").also { rig = it }
        UnifiedRow.entries.forEach { r.m.unifiedHome.set(it, true) }
        r.m.playlists!!.toggleLiked(UnifiedPlaylists.Entry(id = "t2", uri = "spotify:track:t2", title = "밤양갱", artist = "비비"))
        show(r.m)
        until("the last rows") { titles().any { it.endsWith("내 기기 앨범") } && titles().any { it.endsWith("추천 앨범") } }
        val names = titles().map { it.substringAfter("  ") }
        for (n in listOf("회원님을 위한 최신 음악", "좋아요 표시한 곡", "저장한 앨범", "나만의 믹스")) assertTrue("$n in $names", n in names)
        assertEquals("the quick picks stay one row", 1, names.count { it == "빠른 선곡" })
        assertEquals("numbered without a gap in what is asked for", names.size, names.distinct().size)
        shot("all")
    }

    @Test fun exploreShowsOneSourceAtATimeAndKeepsTheLastOne() {
        val r = UnifiedHomeRig("uhp_explore").also { rig = it }
        val m = r.m
        m.select(Tab.EXPLORE)
        show(m)
        until("Spotify's shelves") { "1  최근 들은 곡" in texts() }
        assertEquals(listOf("Spotify", "YouTube Music", "내 기기"), all(tagged(UnifiedExplore.TAG_SOURCES).single()).flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }.take(3))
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
        until("the rows") { "홈의 나머지 줄" in texts() }
        shot("settings")
        // (the order holds the six that show)
        assertEquals("on and in the order", 2, texts().count { it == "빠른 선곡" })
        assertEquals("off: only its switch", 1, texts().count { it == "내 기기 앨범" })
        m.pickSource(Source.SPOTIFY)
        show(m)
        until("Spotify's rows") { "홈의 나머지 줄" !in texts() && "오늘의 추천" in texts() }
    }

    /** A phone's half page beside the player: the chips and the picture-only button fit. */
    @Config(sdk = [35], qualifiers = "ko-w347dp-h823dp-night-mdpi")
    @Test fun theNarrowPagesFit() {
        val r = UnifiedHomeRig("uhp_half").also { rig = it }
        r.m.select(Tab.EXPLORE)
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act!!.setContent { CompositionLocalProvider(LocalPageW provides 347f) { BrowseHost(r.m, actions, Modifier.fillMaxSize(), PaddingValues(bottom = 80.dp)) } }
        settle()
        until("the button") { tagged(UnifiedExplore.TAG_AGAIN).size == 1 }
        assertFalse("no words on it", "새로 추천" in texts())
        assertTrue("all three chips are inside", nodes().filter { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "내 기기" } }.all { it.boundsInRoot.right < 347f - 46f })
        shot("half_explore")
        r.m.select(Tab.HOME)
        settle()
        shot("half")
    }
}
