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
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmFallback
import org.json.JSONObject
import com.oneuibook.siren.next.ui.Frames
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
 * What the search page says when a source can't be asked, and what stands there before anything is typed
 * (docs/FULL_SPEC_PLAN.md C2); its cards, marks and menu, and a like seen on two pages (C4). Pictures: SEARCH_SHOTS, in build/outputs/ui-screens/search_off_*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h1400dp-night-xhdpi")
class SearchOfflinePageTest {
    private var rig: UnifiedHomeRig? = null
    private var act: ComponentActivity? = null
    private val played = ArrayList<String>()
    @Before fun pace() { Frames.fresh(); Frames.pace(); Images.fetch = Fixtures::fakeImage; Images.dir = null; YtmFallback.forgetLookups(); SearchPeek.ytm.clear() }
    @After fun close() { Online.reset(); gone(); rig?.close(); YtmFallback.forgetLookups(); SearchPeek.ytm.clear() }
    private fun gone() { act?.setContent {}; org.robolectric.shadows.ShadowLooper.idleMainLooper(); act?.finish() }

    private val actions = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) { played += contextUri }
        override fun playUris(uris: List<String>, index: Int) { played += uris[index] }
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
        if (System.getenv("SEARCH_SHOTS") == null) return
        val v = act!!.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        File("build/outputs/ui-screens").apply { mkdirs() }.resolve("search_off_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val path = SearchState.PATH + SpotifyBrowse.enc("Vaundy")
    private val answer = JSONObject().put("tracks", JSONObject(Fixtures.page(Fixtures.track("s1", "Tokyo Flash", "Vaundy"), Fixtures.track("s2", "napori", "Vaundy"))))
        .put("artists", JSONObject(Fixtures.page(Fixtures.artist("v", "Vaundy")))).put("albums", JSONObject(Fixtures.page(Fixtures.album("a1", "replica", "Vaundy")))).toString()
    private fun rig(name: String, ytm: Boolean = false, account: Boolean = false, scope: SearchScope = SearchScope.ALL) =
        UnifiedHomeRig(name, ytm = ytm, account = account).also { rig = it; it.m.pickSource(Source.SPOTIFY); it.m.local?.load(); it.m.search.pick(scope); it.m.select(Tab.SEARCH) }
    private fun asked(r: UnifiedHomeRig) = r.f.sent.count { it == "GET $path" }
    private fun str(id: Int) = rig!!.f.ctx.getString(id)

    @Test fun withoutANetworkItSaysSoShowsTheDevicesSongsAndAsksAgainByItself() {
        val r = rig("so_off")
        Online.ask = { false }
        r.f.answers[path] = { throw java.io.IOException("no network") }
        show(r.m)
        r.m.search.submit("Vaundy")
        until("the line") { str(R.string.search_offline) in texts() }
        assertEquals("once", 1, tagged(TAG_SEARCH_OFFLINE).size)
        assertTrue("no second line for Spotify", tagged(TAG_SEARCH_FAILED).isEmpty())
        assertTrue("the phone's song: ${texts()}", "踊り子" in texts())
        shot("offline")
        val n = asked(r)
        repeat(4) { Frames.run(3_000); Frames.work(2) }
        assertEquals("nothing is asked while there is none", n, asked(r))
        r.f.ok(path, answer); Online.ask = { true }
        repeat(2) { Frames.run(3_000); Frames.work(4) }
        until("Spotify's songs") { "Tokyo Flash" in texts() }
        assertTrue("the line is gone", tagged(TAG_SEARCH_OFFLINE).isEmpty())
        assertEquals("asked once more", n + 1, asked(r))
    }

    @Test fun anAnswerFromBeforeIsShownAndSaysThatItIs() {
        val r = rig("so_kept")
        r.f.ok(path, answer)
        show(r.m)
        r.m.search.submit("Vaundy"); until("the answer") { "Tokyo Flash" in texts() }
        assertFalse(str(R.string.search_kept) in texts())
        fun again(hours: Int) { r.m.search.type(""); settle(); r.m.search.answers.forget(); r.f.clock += hours * 3_600_000L; r.m.search.submit("Vaundy"); settle() }
        r.f.answers[path] = { HttpResponse(500, "{}") }
        again(7)
        until("it says so") { str(R.string.search_kept) in texts() }
        assertTrue("and is there", "Tokyo Flash" in texts())
        shot("kept")
        // (searches are kept 30 days to fall back on, browse.rs keep_ms)
        again(20 * 24)
        until("weeks later too") { str(R.string.search_kept) in texts() && "Tokyo Flash" in texts() }
        r.f.ok(path, answer)
        tap(str(R.string.retry))
        until("asked again, it is an answer of now") { str(R.string.search_kept) !in texts() && "Tokyo Flash" in texts() }
    }

    @Test fun aSongNothingPlaysSaysWhyAndPlaysNothing() {
        val r = rig("so_cant")
        YtmFallback.set(r.f.prefs, false)
        YtmFallback.noteCant("spotify:track:s1")
        r.f.ok(path, answer)
        show(r.m)
        r.m.search.submit("Vaundy"); until("the answer") { "Tokyo Flash" in texts() }
        tap("Tokyo Flash")
        assertEquals(R.string.search_cant_play, r.m.menu.notice)
        assertTrue("$played", played.isEmpty())
        shot("cant")
        tap("napori")
        assertEquals("the others play", listOf("spotify:track:s2"), played)
    }

    @Test fun whatAnAccountAnsweredGoesWithIt() {
        val r = rig("so_account", ytm = true, account = true)
        r.f.ok(path, answer)
        show(r.m)
        r.m.search.submit("Vaundy"); until("the answer") { "Tokyo Flash" in texts() }
        SearchPeek.ytm.put("Vaundy", com.oneuibook.siren.next.ytm.YtmSearch())
        assertTrue(YtmAuth.save("SAPISID=another/ONLY; HSID=y"))
        assertNull("YouTube Music's with the account before", SearchPeek.ytm.get("Vaundy"))
        r.m.logout(actions); settle()
        until("Spotify's rows are off the page") { "Tokyo Flash" !in texts() }
        r.m.search.type(""); r.m.search.submit("Vaundy"); settle()
        assertFalse("nor kept for the next", "Tokyo Flash" in texts())
    }

    @Test fun homesButtonOpensTheSearchPage() {
        val r = rig("so_home")
        r.m.select(Tab.HOME)
        show(r.m)
        shot("home")
        tagged(TAG_HOME_SEARCH).single().config[SemanticsActions.OnClick].action!!.invoke(); settle()
        assertEquals(Tab.SEARCH, r.m.tab)
        assertTrue(r.m.stack().isEmpty())
    }

    @Test fun anEmptyPageHasItsSourcesRowsAndAsksSpotifyNothing() {
        val r = rig("so_empty", ytm = true, scope = SearchScope.YTM)
        r.m.search.submit("one"); r.m.search.type("")
        show(r.m)
        until("moods") { tagged(SearchBegins.TAG + "MOODS").any { it.size.height > 0 } }
        shot("empty_ytm")
        val sent = r.f.sent.size
        r.m.search.pick(SearchScope.LOCAL); settle()
        until("the phone's genres and folders") { texts().any { it.startsWith("J-Pop") } && str(R.string.exp_device_folders) in texts() }
        shot("empty_local")
        assertEquals("${r.f.sent.drop(sent)}", sent, r.f.sent.size)
        tap(str(R.string.search_clear_all))
        assertTrue(r.m.search.history().isEmpty())
    }

    // ---- cards and links (C4)

    private fun search(r: UnifiedHomeRig, vararg t: JSONObject) {
        r.f.ok(path, JSONObject(answer).put("tracks", JSONObject(Fixtures.page(*t))).toString())
        show(r.m)
        r.m.search.submit("Vaundy"); until("the answer") { "replica" in texts() }
    }
    /** The row of the song [title], whole. */
    private fun row(title: String) = with(title) ?: error("no row: $title\n${texts()}")
    private fun isLiked(title: String) = all(row(title)).any { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(str(R.string.a11y_liked)) == true }

    @Test fun anAlbumsCardSaysWhatItIsAndASongItsMarkAndTheMenuFindsTheArtist() {
        val r = rig("so_card")
        search(r, Fixtures.track("s1", "Tokyo Flash", "Vaundy").put("explicit", true), Fixtures.track("s2", "napori", "Ado"))
        assertTrue("${texts()}", "Vaundy · 앨범 · 2023" in texts())
        assertEquals("the one song that is", 1, tagged(TAG_EXPLICIT).size)
        assertTrue(all(row("Tokyo Flash")).any { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_EXPLICIT })
        shot("cards")
        hold("napori")
        shot("menu")
        tap(str(R.string.search_this_artist))
        assertEquals("Ado", r.m.search.committed)
        assertEquals(Tab.SEARCH, r.m.tab)
    }

    @Test fun oddNamesKeepTheirRows() {
        val r = rig("so_odd")
        val five = Fixtures.track("s5", "five of them", "x").put("artists", Fixtures.by("YOASOBI", "Ado", "Vaundy", "Eve", "imase"))
        val long = "아주 긴 제목 ".repeat(40).trim()
        search(r, Fixtures.track("s1", "plain", "Vaundy"), Fixtures.track("s2", long, "Vaundy"), five, Fixtures.track("s4", "no artist", "").put("artists", org.json.JSONArray()))
        r.m.search.kind = SearchKind.SONGS; settle()
        val h = row("plain").size.height
        for (t in listOf(long, "five of them", "no artist")) assertEquals("as high as any other: ${t.take(20)}", h, row(t).size.height)
        assertTrue("all five are named: ${texts()}", texts().any { "YOASOBI, Ado, Vaundy, Eve, imase" in it })
        shot("odd")
    }

    @Test fun aLikeOnOnePageIsThereOnTheOther() {
        val r = rig("so_like")
        r.f.answers["PUT /me/library?uris=" + SpotifyBrowse.enc("spotify:track:z9")] = { HttpResponse(200, "{}") }
        r.f.answers["DELETE /me/library?uris=" + SpotifyBrowse.enc("spotify:track:z9")] = { HttpResponse(200, "{}") }
        val song = Fixtures.track("z9", "Seen Twice", "Vaundy")
        for (k in r.f.answers.keys.filter { it.startsWith("/me/top/tracks") }) r.f.ok(k, Fixtures.page(song))
        search(r, song)
        until("not liked") { !isLiked("Seen Twice") }
        r.m.liked.set("z9", true)
        until("liked in the search") { isLiked("Seen Twice") }
        r.m.select(Tab.HOME); settle()
        until("and at the head of home's liked songs") { "Seen Twice" in texts() }
        r.m.liked.set("z9", false)
        until("not on home any more") { "Seen Twice" !in texts() }
        r.m.select(Tab.SEARCH); settle()
        until("nor in the search") { with("Seen Twice") != null && !isLiked("Seen Twice") }
    }
}
