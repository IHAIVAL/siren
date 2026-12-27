package com.oneuibook.siren.next.browse

import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.look.Without
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.UrlHttp
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.Frames
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAges
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmFeed
import com.oneuibook.siren.next.ytm.YtmFeeds
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKeep
import com.oneuibook.siren.next.ytm.YtmKind
import com.oneuibook.siren.next.ytm.YtmSession
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * User 12-27 "뮤직 구독 없는 계정" and "그냥 암것도 안됨": home said that YouTube Music had nothing to show yet, and the page
 * of 다시보기 믹스 "아직 아무것도 없어요", whatever the reason was (docs/YTM_NO_MUSIC_PLAN.md NM3, NM4). The answers are written by
 * hand after the shapes of others: that account's own were never seen.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-night-mdpi")
class YtmNothingTest {
    private val f = Fixtures("ytm_nothing")
    private val m = f.model
    private val asked: MutableList<String> = java.util.Collections.synchronizedList(ArrayList())
    /** What YouTube Music answers for a page, and whether it says so to the account. */
    @Volatile private var answer: (String) -> String = { MESSAGE }
    @Volatile private var known = true
    private val signIns = ArrayList<Source>()
    private var later = 0L
    private val clock = YtmAges.clock
    init { Frames.fresh(); Frames.pace(); YtmAges.clear(); YtmAges.clock = { SystemClock.elapsedRealtime() + later } }
    private val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()

    @After fun back() {
        Without.set(Without.REST, false)
        YtmAuth.signOut(); Ytm.http = UrlHttp; YtmKeep.clear(); YtmPages.clear(); YtmAges.clock = clock
    }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
    private fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
    private fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
    private fun settle(times: Int = 3) = repeat(times) { Frames.run(300); Frames.work(4); root(act.window.decorView)?.measureAndLayoutForTest() }
    private fun tap(label: String) {
        var n: SemanticsNode? = nodes().last { it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { t -> t.text == label } }
        while (n != null && n.config.getOrNull(SemanticsActions.OnClick) == null) n = n.parent
        n!!.config[SemanticsActions.OnClick].action!!(); settle()
    }

    private fun start(signedIn: Boolean = true) {
        Without.set(Without.REST, true)
        YtmKeep.use(File(f.ctx.cacheDir, "nothing")); YtmKeep.clear()
        Ytm.http = YtmSession({ _, _, _, body ->
            val id = JSONObject(body ?: "{}").optString("browseId"); asked += id
            HttpResponse(200, """{"responseContext":{"serviceTrackingParams":[{"params":[{"key":"logged_in","value":"${if (known) 1 else 0}"}]}]},""" + answer(id).trim().removePrefix("{"))
        }, renew = { null }, over = {})
        YtmAuth.init(f.ctx.getSharedPreferences("nothing-ytm", 0))
        if (signedIn) check(YtmAuth.save("SAPISID=test/ONLY; HSID=x"))
        m.pickSource(Source.YTM); m.select(Tab.HOME)
        act.setContent { BrowseHost(m, object : BrowseActions {
            override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
            override fun playUris(uris: List<String>, index: Int) {}
            override fun openPlayer() {}
            override fun login() {}
            override fun signIn(source: Source) { signIns += source }
        }, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp)) }
        settle()
    }

    private fun says(title: String) = texts().let { t -> assertTrue("$t", title in t); assertFalse("$t", t.any { "아직 아무것도" in it }) }
    private val home = fixture("feed_home_full.json")
    private fun fixture(name: String) = javaClass.classLoader!!.getResourceAsStream("ytm/$name")!!.use { it.readBytes().toString(Charsets.UTF_8) }
    private val mix = Ytm.item(YtmItem(YtmKind.PLAYLIST, "RDTMAK5uy_mix", "다시보기 믹스"))

    // ---- why

    @Test fun aHomeThatIsSentNoMusicSaysSoAndHowOn() {
        start()
        says("YouTube Music이 이 계정에 음악을 보내 주지 않아요")
        assertEquals("home, what fills it, and no more", listOf(YtmFeeds.HOME, YtmFeeds.NEW_RELEASES, YtmFeeds.CHARTS), asked.toList())
        tap("계정 바꾸기")
        assertEquals(Route.Settings("ytm_account"), m.stack().last())
        m.back(); settle()
        answer = { home }
        tap("다시 시도")
        assertTrue("${texts()}", nodes().none { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_YTM_NOTHING } && texts().size > 6)
    }

    /** The same empty answer, but to a stranger: that is what is wrong, and signing in again helps. */
    @Test fun aSignInThatYouTubeNoLongerTakesIsSaidInPlaceOfIt() {
        known = false
        start()
        says("YouTube Music 로그인이 풀렸어요")
        tap("다시 로그인")
        assertEquals(listOf(Source.YTM), signIns)
        m.open(Route.Detail(mix)); settle()
        says("YouTube Music 로그인이 풀렸어요")
        m.select(Tab.LIBRARY); m.open(Route.Listing("앨범", YtmLibraryPages.ALBUMS)); settle()
        says("YouTube Music 로그인이 풀렸어요")
    }

    @Test fun signedOutItOffersToSignIn() {
        start(signedIn = false)
        says("YouTube Music이 음악을 보내 주지 않았어요")
        tap("YouTube Music 로그인")
        assertEquals(listOf(Source.YTM), signIns)
    }

    @Test fun shelvesSirenDoesNotKnowAreNotCalledNoMusic() {
        answer = { """{"contents":{"sectionListRenderer":{"contents":[{"musicMosaicShelfRenderer":{"contents":[{"newCardRenderer":{}}]}}]}}}""" }
        start()
        says("YouTube Music의 답을 Siren이 읽지 못했어요")
        m.select(Tab.EXPLORE); settle()
        says("YouTube Music의 답을 Siren이 읽지 못했어요")
    }

    @Test fun aListWithoutAListCannotBeOpenedAndKeepsItsName() {
        start()
        m.open(Route.Detail(mix)); settle()
        says("이 목록은 지금 계정으로 열 수 없어요")
        assertTrue("다시보기 믹스" in texts())
        // (asked again, it opens)
        answer = { fixture("playlist_songs.json") }
        tap("다시 시도")
        assertFalse("${texts()}", texts().any { "열 수 없어요" in it })
        assertNotNull(YtmPages.kept(mix.uri))
    }

    @Test fun eachListSaysItsOwnReason() {
        val p = YtmPages.Page(mix, emptyList())
        fun of(p: YtmPages.Page, lost: Boolean = false, signedIn: Boolean = true) = YtmNothing.ofList(p, lost, signedIn)
        assertEquals(YtmNothing.CLOSED, of(p))
        assertEquals(YtmNothing.NONE_OUT, of(p, signedIn = false))
        assertEquals(YtmNothing.LOST, of(p, lost = true))
        assertEquals("an empty list of one's own", YtmNothing.EMPTY, of(p.copy(listed = true)))
        assertEquals(YtmNothing.NONE, of(p.copy(listed = true, rowsCame = 3, greyed = 3)))
        assertEquals(YtmNothing.UNREAD, of(p.copy(listed = true, rowsCame = 3)))
    }

    // ---- and never held on to

    @Test fun anEmptyHomeIsNotKeptAndAskedForAgainAfterAMinute() {
        start()
        val key = "home||" + YtmHome.account()
        assertNull("nor written", YtmKeep.saved(key))
        fun again(): Boolean { asked.clear(); m.select(Tab.LIBRARY); settle(); m.select(Tab.HOME); settle(); return YtmFeeds.HOME in asked }
        assertFalse("not each time the page is come back to", again())
        says("YouTube Music이 이 계정에 음악을 보내 주지 않아요")
        later += 61_000
        answer = { home }
        assertTrue(again())
        assertTrue(YtmKeep.saved(key)!!.shelves.isNotEmpty())
        // (and music that is kept is not written over with nothing)
        answer = { MESSAGE }; later += YtmAges.AGAIN_MS + 1
        assertTrue(again())
        says("YouTube Music이 이 계정에 음악을 보내 주지 않아요")
        assertTrue(YtmKeep.saved(key)!!.shelves.isNotEmpty())
    }

    /** One kept by a version before this, or for the unified home, stood for up to a day. */
    @Test fun anEmptyFeedKeptBeforeIsNone() {
        start()
        YtmKeep.put("home||" + YtmHome.account(), YtmFeed())
        answer = { home }
        assertTrue(YtmHome.homeFeedNow()!!.shelves.isNotEmpty())
        assertTrue(YtmKeep.saved("home||" + YtmHome.account())!!.shelves.isNotEmpty())
    }

    @Test fun aStrangersAnswerIsNotKeptAsTheAccounts() {
        known = false; answer = { home }
        start()
        assertTrue("shown all the same: ${texts()}", texts().size > 6)
        assertNull(YtmKeep.saved("home||" + YtmHome.account()))
    }

    @Test fun aPageWithNothingIsAskedForEachTime() {
        start()
        YtmPages.load(mix)
        assertNull(YtmPages.kept(mix.uri))
        assertNull(YtmPages.current(mix.uri))
        answer = { fixture("playlist_songs.json") }
        YtmPages.load(mix)
        assertNotNull(YtmPages.current(mix.uri))
        answer = { MESSAGE }
        assertTrue(YtmPages.load(mix).nothing)
        assertNull("not as it was before either", YtmPages.kept(mix.uri))
    }

    /** One account's pages, name and feeds are gone as another signs in, with or without signing out first. */
    @Test fun nothingOfOneAccountIsShownToTheNext() {
        start()
        for (out in listOf(true, false)) {
            YtmAuth.save("SAPISID=one/$out"); YtmAuth.setProfile("Jiho", "photo")
            answer = { fixture("playlist_songs.json") }
            YtmPages.load(mix); YtmKeep.put("home||in:Jiho", YtmFeed(continuation = "x"))
            if (out) YtmAuth.signOut()
            YtmAuth.save("SAPISID=two/$out")
            assertNull(YtmPages.kept(mix.uri))
            assertEquals(YtmAuth.Account("", ""), YtmAuth.account.value)
            assertNull(YtmKeep.saved("home||in:Jiho"))
        }
    }

    private companion object {
        const val MESSAGE = """{"contents":{"sectionListRenderer":{"contents":[{"itemSectionRenderer":{"contents":[{"messageRenderer":{}}]}}]}}}"""
    }
}
