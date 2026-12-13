package com.oneuibook.siren.next.browse

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind
import com.oneuibook.siren.next.ytm.YtmSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * b106, user 12-13 with a signed-in phone's search page ("검색하면 나오는구만", and since b105 "유튜브 뮤직 검색에 곡은
 * 안나오고 앨범, 아티스트, 플리만 나옴"): YouTube Music had answered with twenty songs (self test 15:50) and the page drew
 * them under the artists', albums' and playlists' rails, off a phone's first screen. The songs come first, as Spotify's
 * results do; a signed-out answer without one song says where to sign in.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-mdpi")
class YtmSearchOrderTest {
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

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }

    /** The page's texts with where each is drawn, top first. */
    private fun page(q: String, answer: YtmSearch): List<Pair<String, Float>> {
        val f = Fixtures("ytm_search_order_$q")
        // (signed out, and the kept answers are a signed-out search's: another test's sign-in does not empty them)
        com.oneuibook.siren.next.ytm.YtmAuth.signOut()
        keptSignedIn = false
        SearchPeek.ytm.put(q, answer)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            CompositionLocalProvider(LocalLook provides Look(dark = false)) {
                Column(Modifier.width(411.dp).verticalScroll(rememberScrollState())) { YtmSearchResults(f.model, actions, q, 30) }
            }
        }
        var texts = emptyList<Pair<String, Float>>()
        // (the page reads its answer off the main thread, then draws)
        for (i in 0 until 40) {
            ShadowLooper.idleMainLooper()
            val r = root(act.window.decorView)!!
            r.measureAndLayoutForTest()
            texts = all(r.semanticsOwner.unmergedRootSemanticsNode).flatMap { n ->
                n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text to n.positionInRoot.y }
            }
            if (texts.any { it.first == f.ctx.getString(R.string.albums) }) break
            Thread.sleep(50)
        }
        return texts.sortedBy { it.second }
    }

    private fun song(i: Int) = YtmItem(YtmKind.SONG, "ordervid$i", "Order Song $i", "Coda • BLOODY STREAM • 4:22", "Coda", durationMs = 262_000)
    private val rails = YtmSearch(
        artists = listOf(YtmItem(YtmKind.ARTIST, "UCorder1", "Coda", "아티스트")),
        albums = listOf(YtmItem(YtmKind.ALBUM, "MPREb_order1", "BLOODY STREAM", "싱글 • Coda • 2013년")),
        playlists = listOf(YtmItem(YtmKind.PLAYLIST, "VLPLorder1", "JoJo's Bizarre Adventure", "재생목록")))

    @Test fun theSongsComeBeforeTheRails() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val texts = page("order with songs", rails.copy(songs = (1..20).map(::song)))
        fun y(s: String) = texts.firstOrNull { it.first == s }?.second ?: error("'$s' is not on the page: ${texts.map { it.first }.take(30)}")
        assertTrue("the songs' heading is above the artists'", y(ctx.getString(R.string.songs)) < y(ctx.getString(R.string.artists)))
        assertTrue("the first song is above the albums' rail", y("Order Song 1") < y(ctx.getString(R.string.albums)))
        assertTrue("every song is above the rails", y("Order Song 20") < y(ctx.getString(R.string.artists)))
        assertTrue("the rails are still there, after", y(ctx.getString(R.string.playlists)) > y("Order Song 20"))
        assertTrue("the first song is on a phone's first screen", y("Order Song 1") < 400f)
    }

    @Test fun aSignedOutAnswerWithoutSongsSaysWhereToSignIn() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        // (no album's page is read here: the albums' songs memo is the page's own, so the answer has no album)
        val texts = page("order without songs", rails.copy(albums = emptyList()))
        assertEquals(1, texts.count { it.first == ctx.getString(R.string.ytm_search_sign_in) })
        assertEquals("no songs' heading over nothing", 0, texts.count { it.first == ctx.getString(R.string.songs) })
        assertTrue(texts.any { it.first == ctx.getString(R.string.artists) })
    }
}
