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
    private fun page(q: String, answer: YtmSearch, tabs: Boolean = false, max: Int = 30, tags: MutableList<Pair<String, Float>>? = null,
                     pick: SongPick? = null): List<Pair<String, Float>> {
        val f = Fixtures("ytm_search_order_$q")
        // (signed out, and the kept answers are a signed-out search's: another test's sign-in does not empty them)
        com.oneuibook.siren.next.ytm.YtmAuth.signOut()
        keptSignedIn = false
        ytmTab.value = YtmTab.ALL
        SearchPeek.ytm.put(q, answer)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            CompositionLocalProvider(LocalLook provides Look(dark = false), LocalSongPick provides pick) {
                Column(Modifier.width(411.dp).verticalScroll(rememberScrollState())) { YtmSearchResults(f.model, actions, q, max, tabs) }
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
            tags?.let { t ->
                t.clear()
                t += all(r.semanticsOwner.unmergedRootSemanticsNode).mapNotNull { n -> n.config.getOrNull(SemanticsProperties.TestTag)?.let { it to n.positionInRoot.y } }
            }
            // (the albums' rail's heading: the whole answer is drawn; with the kinds' picker "앨범" is a tab's name too)
            if (texts.count { it.first == f.ctx.getString(R.string.albums) } > (if (tabs) 1 else 0)) break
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

    @Test fun thePageListsSongsThenVideosInTheirOwnRowsThenTheRails() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val tags = mutableListOf<Pair<String, Float>>()
        val texts = page("kaiju all", rails.copy(songs = kaiju.filter { it.kind == YtmKind.SONG }, videos = kaiju.filter { it.kind == YtmKind.VIDEO }), tabs = true, max = Int.MAX_VALUE, tags = tags)
        fun y(s: String) = texts.firstOrNull { it.first == s }?.second ?: error("'$s' is not on the page: ${texts.map { it.first }.take(40)}")
        assertEquals("the kinds' picker is there", 1, tags.count { it.first == TAG_YTM_TABS })
        assertTrue("the picker is above the songs", tags.first { it.first == TAG_YTM_TABS }.second < y("常熱"))
        val songsAt = texts.filter { it.first == ctx.getString(R.string.songs) }.maxOf { it.second }
        val videosAt = texts.filter { it.first == ctx.getString(R.string.ytm_videos) }.maxOf { it.second }
        assertTrue("songs' heading, then the songs", songsAt < y("常熱") && y("常熱") < y("怪獣の花唄"))
        assertTrue("the videos come after the songs, under their own heading", y("怪獣の花唄") < videosAt && videosAt < y("怪獣の花唄 - Kaiju no Hanauta"))
        assertTrue("the artist's own video before a fan's upload", y("怪獣の花唄 - Kaiju no Hanauta") < y("(ライブ 歌詞付き) 怪獣の花唄／Vaundy"))
        assertEquals("each video in a video's row", 4, tags.count { it.first == TAG_YTM_VIDEO })
        assertTrue("a video's line names the uploader without the kind word", texts.any { it.first == "ひとり時間 • 조회수 45만회" })
        assertTrue("and its length stands by itself", texts.any { it.first == "3:58" })
        assertTrue("the rails come after the videos", y("JoJo's Bizarre Adventure") > y("(ライブ 歌詞付き) 怪獣の花唄／Vaundy"))
    }

    @Test fun amongOtherSourcesThereIsNoPickerAndOnlyAFewOfEach() {
        val tags = mutableListOf<Pair<String, Float>>()
        val texts = page("kaiju few", rails.copy(songs = (1..9).map(::song) + kaiju.filter { it.kind == YtmKind.SONG }, videos = kaiju.filter { it.kind == YtmKind.VIDEO }), tabs = false, max = 5, tags = tags)
        assertEquals(0, tags.count { it.first == TAG_YTM_TABS })
        assertEquals("the search page's five", 5, texts.count { it.first.startsWith("Order Song ") })
        assertEquals("three videos at most", 3, tags.count { it.first == TAG_YTM_VIDEO })
    }

    /**
     * Songs picked for a shared playlist (user 12-13 "공용플리 직접 곡추가"): the songs check, and the page's own few videos
     * give way to the checkable list of the term's videos drawn under the results (Search.kt, [PickVideos]).
     */
    @Test fun whileSongsArePickedTheSongsCheckAndTheVideosAreLeftToThePickList() {
        val tags = mutableListOf<Pair<String, Float>>()
        val texts = page("kaiju pick", rails.copy(songs = kaiju.filter { it.kind == YtmKind.SONG }, videos = kaiju.filter { it.kind == YtmKind.VIDEO }), tabs = true, max = Int.MAX_VALUE,
            tags = tags, pick = SongPick("upl1", "Drive", emptySet()))
        assertEquals("no video row of the page's own", 0, tags.count { it.first == TAG_YTM_VIDEO })
        assertEquals("each song with its check box", 2, tags.count { it.first == SongPick.TAG_BOX })
        assertTrue(texts.any { it.first == "常熱" })
        assertEquals(0, texts.count { it.first == "(ライブ 歌詞付き) 怪獣の花唄／Vaundy" })
    }

    @Test fun aKindsTabListsThatKindAlone() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val q = "kaiju videos"
        val f = Fixtures("ytm_search_order_tab")
        com.oneuibook.siren.next.ytm.YtmAuth.signOut()
        keptSignedIn = false
        // (the Videos filter's own answer for the term, as the catalog would have read it)
        kindRows.put(YtmTab.VIDEOS.name + "\n" + q, kaiju.filter { it.isVideo })
        ytmTab.value = YtmTab.VIDEOS
        val shown = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            val act = shown.get()
            act.setContent {
                CompositionLocalProvider(LocalLook provides Look(dark = false)) {
                    Column(Modifier.width(411.dp).verticalScroll(rememberScrollState())) { YtmSearchResults(f.model, actions, q, Int.MAX_VALUE, tabs = true) }
                }
            }
            var texts = emptyList<String>(); var videos = 0
            for (i in 0 until 40) {
                ShadowLooper.idleMainLooper()
                val r = root(act.window.decorView)!!
                r.measureAndLayoutForTest()
                val nodes = all(r.semanticsOwner.unmergedRootSemanticsNode)
                texts = nodes.flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }
                videos = nodes.count { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_YTM_VIDEO }
                if (videos > 0) break
                Thread.sleep(50)
            }
            assertEquals(4, videos)
            assertTrue(texts.indexOf("怪獣の花唄 - Kaiju no Hanauta") in 0 until texts.indexOf("(ライブ 歌詞付き) 怪獣の花唄／Vaundy"))
            assertEquals("no song among them", 0, texts.count { it == "常熱" })
            assertEquals("no rails under a kind's list", 0, texts.count { it == ctx.getString(R.string.playlists) })
        } finally {
            // (the page is taken down before the kind goes back: left up, it would ask YouTube Music for the whole answer,
            // and a main-thread step still waiting when the test ends stalls every page drawn after it in this JVM)
            shown.pause().stop().destroy()
            ytmTab.value = YtmTab.ALL
            ShadowLooper.idleMainLooper()
        }
    }
}
