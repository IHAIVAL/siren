package com.oneuibook.siren.next.browse

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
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
 * results do; a signed-out answer without one song says where to sign in. (Search redesign S2: on the one search page,
 * under the top result's card; the window is tall enough for the whole page to be made.)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h2400dp-mdpi")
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
    private fun page(q: String, answer: YtmSearch, tags: MutableList<Pair<String, Float>>? = null, pick: SongPick? = null, kind: SearchKind? = null, kinds: List<YtmItem> = emptyList(),
                     until: (List<Pair<String, Float>>) -> Boolean): List<Pair<String, Float>> {
        val f = Fixtures("ytm_search_order_$q")
        // (signed out, and the kept answers are a signed-out search's: another test's sign-in does not empty them)
        com.oneuibook.siren.next.ytm.YtmAuth.signOut()
        keptSignedIn = false
        SearchPeek.ytm.put(q, answer)
        // (after the sign-out, which takes what the account's searches gave)
        if (kind != null && kinds.isNotEmpty()) kindRows.put(kind.name + "\n" + q, kinds)
        f.model.search.pick(SearchScope.YTM)
        f.model.search.submit(q)
        f.model.search.kind = kind
        com.oneuibook.siren.next.ui.Frames.pace()
        // (a run an earlier test left asked for: now and then the page's first effect never ran, and no answer was drawn)
        com.oneuibook.siren.next.ui.Frames.fresh()
        val shown = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val act = shown.get()
        act.setContent {
            CompositionLocalProvider(LocalLook provides Look(dark = false), LocalSongPick provides pick) { SearchPage(f.model, actions, PaddingValues()) }
        }
        var texts = emptyList<Pair<String, Float>>()
        try {
            // (the page reads its answer off the main thread, then draws; the list makes its rows as the window is drawn)
            for (i in 0 until 80) {
                com.oneuibook.siren.next.ui.Frames.run(64)
                val r = root(act.window.decorView)!!
                r.measureAndLayoutForTest()
                val nodes = all(r.semanticsOwner.unmergedRootSemanticsNode)
                texts = nodes.flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text to n.positionInRoot.y } }
                tags?.let { t -> t.clear(); t += nodes.mapNotNull { n -> n.config.getOrNull(SemanticsProperties.TestTag)?.let { it to n.positionInRoot.y } } }
                if (until(texts)) break
                Thread.sleep(30)
            }
        } finally { shown.pause().stop().destroy(); ShadowLooper.idleMainLooper(16, java.util.concurrent.TimeUnit.MILLISECONDS) }
        return texts.sortedBy { it.second }
    }

    private fun List<Pair<String, Float>>.y(s: String) = firstOrNull { it.first == s }?.second ?: error("'$s' is not on the page: ${map { it.first }.take(40)}")
    /** A shelf's heading (its name is a chip's too, at the top). */
    private fun List<Pair<String, Float>>.head(s: String) = filter { it.first == s }.maxOf { it.second }

    private fun song(i: Int) = YtmItem(YtmKind.SONG, "ordervid$i", "Order Song $i", "Coda • BLOODY STREAM • 4:22", "Coda", durationMs = 262_000)
    private val rails = YtmSearch(
        artists = listOf(YtmItem(YtmKind.ARTIST, "UCorder1", "Coda", "아티스트")),
        albums = listOf(YtmItem(YtmKind.ALBUM, "MPREb_order1", "BLOODY STREAM", "싱글 • Coda • 2013년")),
        playlists = listOf(YtmItem(YtmKind.PLAYLIST, "VLPLorder1", "JoJo's Bizarre Adventure", "재생목록")))

    @Test fun theSongsComeBeforeTheRails() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val rail = "JoJo's Bizarre Adventure"
        val texts = page("order with songs", rails.copy(songs = (1..20).map(::song))) { t -> t.any { it.first == rail } }
        assertTrue("nothing is named as the term: the first song is the top result", texts.y(ctx.getString(R.string.search_top)) < texts.y("Order Song 1"))
        assertTrue("four more under its card", (2..5).all { texts.y("Order Song 1") < texts.y("Order Song $it") })
        assertEquals("and no fifth", 0, texts.count { it.first == "Order Song 6" })
        val more = texts.y(ctx.getString(R.string.search_all_songs))
        assertTrue("then the line to all of them", texts.y("Order Song 5") < more)
        assertTrue("the shelves after: albums, artists, playlists", more < texts.head(ctx.getString(R.string.albums)) &&
            texts.head(ctx.getString(R.string.albums)) < texts.head(ctx.getString(R.string.artists)) && texts.head(ctx.getString(R.string.artists)) < texts.head(ctx.getString(R.string.playlists)))
        assertTrue("the first song is on a phone's first screen", texts.y("Order Song 1") < 400f)
    }

    @Test fun aSignedOutAnswerWithoutSongsSaysWhereToSignIn() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        // (no album's page is read here: the albums' songs memo is the page's own, so the answer has no album)
        val texts = page("order without songs", rails.copy(albums = emptyList())) { t -> t.any { it.first == ctx.getString(R.string.ytm_search_sign_in) } }
        assertEquals(1, texts.count { it.first == ctx.getString(R.string.ytm_search_sign_in) })
        assertEquals("no line to all the songs over nothing", 0, texts.count { it.first == ctx.getString(R.string.search_all_songs) })
        assertTrue("the artist's shelf", texts.any { it.first == "JoJo's Bizarre Adventure" })
    }

    /**
     * The user's page of 16:21 12-13 ("똑같은 괴꽃 검색시 뜨는 정보 차이"): under one heading 노래 stood a fan's lyric video, a
     * live video, covers, the artist's own video and only then songs. YouTube Music marks each row's kind.
     */
    private val kaiju = listOf(
        YtmItem(YtmKind.SONG, "kaijuvid001", "(ライブ 歌詞付き) 怪獣の花唄／Vaundy", "동영상 • ひとり時間 • 조회수 45만회 • 3:58", "ひとり時間", videoType = "MUSIC_VIDEO_TYPE_UGC"),
        YtmItem(YtmKind.SONG, "kaijuvid002", "怪獣の花唄 (DOME TOUR 2026 \"SILENCE\")", "Vaundy • 조회수 267만회 • 3:49", "Vaundy", videoType = "MUSIC_VIDEO_TYPE_OMV"),
        YtmItem(YtmKind.SONG, "kaijuvid003", "怪獣の花唄 歌ってみたのはメガテラ・ゼロ", "MEGATERA·ZERO • 조회수 2017만회 • 3:46", "MEGATERA·ZERO", videoType = "MUSIC_VIDEO_TYPE_UGC"),
        YtmItem(YtmKind.VIDEO, "kaijuvid004", "怪獣の花唄 - Kaiju no Hanauta", "동영상 • 바운디 • 조회수 2490만회", "바운디", durationMs = 226_000, videoType = "MUSIC_VIDEO_TYPE_OMV"),
        YtmItem(YtmKind.SONG, "kaijusong01", "常熱", "노래 • Vaundy", "Vaundy", videoType = "MUSIC_VIDEO_TYPE_ATV"),
        YtmItem(YtmKind.SONG, "kaijusong02", "怪獣の花唄", "노래 • Vaundy • strobo • 3:46", "Vaundy", album = "strobo", durationMs = 226_000, videoType = "MUSIC_VIDEO_TYPE_ATV"))

    @Test fun songsAndVideosAreToldApartAndTheArtistsOwnVideosComeFirst() {
        assertEquals(listOf("常熱", "怪獣の花唄"), ytmSongs(kaiju).map { it.title })
        assertEquals("the artist's own videos, then the uploads, each as YouTube Music ordered them",
            listOf("kaijuvid002", "kaijuvid004", "kaijuvid001", "kaijuvid003"), ytmVideos(kaiju).map { it.id })
        // (a row YouTube Music gave no kind for is a song still, as before)
        assertEquals(1, ytmSongs(listOf(YtmItem(YtmKind.SONG, "kaijusong03", "plain", "Vaundy"))).size)
    }

    @Test fun aVideoRowSaysWhoPutItUpAndItsLengthAtTheEnd() {
        assertEquals("ひとり時間 • 조회수 45만회", ytmVideoLine(kaiju[0].subtitle, kaiju[0].artist))
        assertEquals("3:58", ytmLength(kaiju[0]))
        assertEquals("Vaundy • 조회수 267만회", ytmVideoLine(kaiju[1].subtitle, kaiju[1].artist))
        assertEquals("바운디 • 조회수 2490만회", ytmVideoLine(kaiju[3].subtitle, kaiju[3].artist))
        assertEquals("the length YouTube Music gave apart from the line", "3:46", ytmLength(kaiju[3]))
        assertEquals("no length known: none is made up", "", ytmLength(kaiju[4]))
        assertEquals("1:02:03", ytmLength(YtmItem(YtmKind.VIDEO, "kaijuvid009", "Live", "", durationMs = 3_723_000)))
        assertEquals("an empty line falls back to the name", "Vaundy", ytmVideoLine("3:49", "Vaundy"))
    }

    private val whole = rails.copy(songs = kaiju.filter { it.kind == YtmKind.SONG }, videos = kaiju.filter { it.kind == YtmKind.VIDEO })

    @Test fun thePageListsSongsThenVideosInTheirOwnRowsThenTheRails() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val tags = mutableListOf<Pair<String, Float>>()
        val texts = page("kaiju all", whole, tags) { t -> t.any { it.first == "JoJo's Bizarre Adventure" } }
        assertTrue("the kinds' chips are at the top, the videos' among them", texts.y(ctx.getString(R.string.ytm_videos)) < texts.y("常熱"))
        val videosAt = texts.head(ctx.getString(R.string.ytm_videos))
        assertTrue("the top song, then the next", texts.y("常熱") < texts.y("怪獣の花唄"))
        assertTrue("the videos come after the songs, under their own heading", texts.y("怪獣の花唄") < videosAt && videosAt < texts.y("怪獣の花唄 - Kaiju no Hanauta"))
        assertTrue("the artist's own video before a fan's upload", texts.y("怪獣の花唄 - Kaiju no Hanauta") < texts.y("(ライブ 歌詞付き) 怪獣の花唄／Vaundy"))
        assertEquals("three videos at most, each in a video's row", 3, tags.count { it.first == TAG_YTM_VIDEO })
        assertTrue("then the line to all of them", texts.y("(ライブ 歌詞付き) 怪獣の花唄／Vaundy") < texts.y(ctx.getString(R.string.search_all_videos)))
        assertTrue("a video's line names the uploader without the kind word", texts.any { it.first == "ひとり時間 • 조회수 45만회" })
        assertTrue("and its length stands by itself", texts.any { it.first == "3:58" })
        assertTrue("the rails come after the videos", texts.y("JoJo's Bizarre Adventure") > texts.y("(ライブ 歌詞付き) 怪獣の花唄／Vaundy"))
    }

    /**
     * Songs picked for a shared playlist (user 12-13 "공용플리 직접 곡추가"): the songs check, and the page's own few videos
     * give way to the checkable list of the term's videos drawn under the results (SearchParts.kt, [PickVideos]).
     */
    @Test fun whileSongsArePickedTheSongsCheckAndTheVideosAreLeftToThePickList() {
        val tags = mutableListOf<Pair<String, Float>>()
        val texts = page("kaiju pick", whole, tags, pick = SongPick("upl1", "Drive", emptySet())) { t -> t.any { it.first == "JoJo's Bizarre Adventure" } }
        assertEquals("no video row of the page's own", 0, tags.count { it.first == TAG_YTM_VIDEO })
        assertEquals("no card: every song is a row to check", 0, tags.count { it.first == TAG_TOP_CARD })
        assertEquals("each song with its check box", 2, tags.count { it.first == SongPick.TAG_BOX })
        assertTrue(texts.any { it.first == "常熱" })
        assertEquals(0, texts.count { it.first == "(ライブ 歌詞付き) 怪獣の花唄／Vaundy" })
    }

    @Test fun aKindListsThatKindAlone() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val q = "kaiju videos"
        // (the Videos filter's own answer for the term, as the catalog would have read it: one more than the whole answer had)
        val filtered = (kaiju.filter { it.isVideo } + YtmItem(YtmKind.VIDEO, "kaijuvid010", "怪獣の花唄 LIVE", "동영상 • Fan • 조회수 1만회 • 4:00", "Fan", videoType = "MUSIC_VIDEO_TYPE_UGC"))
        val tags = mutableListOf<Pair<String, Float>>()
        val texts = page(q, whole, tags, kind = SearchKind.VIDEOS, kinds = filtered) { t -> t.any { it.first == "怪獣の花唄 LIVE" } }
        assertEquals("each video once, the filter's after the whole answer's", 5, tags.count { it.first == TAG_YTM_VIDEO })
        assertTrue(texts.y("怪獣の花唄 - Kaiju no Hanauta") < texts.y("(ライブ 歌詞付き) 怪獣の花唄／Vaundy") && texts.y("(ライブ 歌詞付き) 怪獣の花唄／Vaundy") < texts.y("怪獣の花唄 LIVE"))
        assertEquals("no song among them", 0, texts.count { it.first == "常熱" })
        assertEquals("no rails under a kind's list, only the chip", 1, texts.count { it.first == ctx.getString(R.string.playlists) })
    }
}
