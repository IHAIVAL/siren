package com.oneuibook.siren.next.browse

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.core.ffi.Added
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.UrlHttp
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.Frames
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmKeep
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * b106, user 12-13 "유튭뮤 검색 결과에도 삼점메뉴 넣기" (a search's rows and a YouTube Music playlist's rows stood without
 * the ⋮ a Spotify song's row has): a YouTube Music song's row has its menu, and the menu holds what such a song can do.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-mdpi")
class YtmSongMenuTest {
    private val played = mutableListOf<String>()
    private val nexted = mutableListOf<String>()
    private val radios = mutableListOf<String>()
    private var takesNext = true
    private val actions = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
        override fun playUris(uris: List<String>, index: Int) {}
        override fun openPlayer() {}
        override fun login() {}
        override fun playYtm(songs: List<YtmItem>, index: Int) { played += songs[index].id }
        override fun enqueue(e: UnifiedPlaylists.Entry, next: Boolean): Added { nexted += (if (next) "" else "+") + e.id; return if (takesNext) Added.YES else Added.NO }
        override fun ytmRadio(song: YtmItem, name: String) { radios += song.id + " / " + name }
    }
    private val song = YtmItem(YtmKind.SONG, "menusong001", "怪獣の花唄", "노래 • Vaundy • strobo • 3:46", "Vaundy", album = "strobo",
        albumId = "MPREb_menu1", artistId = "UCmenu1", durationMs = 226_000, videoType = "MUSIC_VIDEO_TYPE_ATV")

    /** What an earlier test's screen left waiting would keep every later change of a menu off the screen (CI run 191). */
    @Before fun fresh() {
        Frames.fresh(); Frames.pace()
    }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }
    private fun texts(n: SemanticsNode): List<String> = all(n).flatMap { x -> x.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }

    private fun show(content: @Composable () -> Unit): () -> List<SemanticsNode> {
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { CompositionLocalProvider(LocalLook provides Look(dark = false)) { content() } }
        return {
            Frames.run(32)
            val r = root(act.window.decorView)!!
            r.measureAndLayoutForTest()
            all(r.semanticsOwner.unmergedRootSemanticsNode)
        }
    }

    /** What can be pressed, each with the texts in it. */
    private fun pressables(nodes: List<SemanticsNode>) = nodes.filter { it.config.getOrNull(SemanticsActions.OnClick) != null }
    private fun press(n: SemanticsNode) { n.config.getOrNull(SemanticsActions.OnClick)!!.action!!.invoke() }

    @Test fun aYouTubeMusicSongIsOneWhereverItIsListed() {
        assertTrue("a search's row", ItemMenu.isYtmSong(ytmRow(song)))
        assertTrue("a playlist's or an album's row", ItemMenu.isYtmSong(Ytm.item(song)))
        assertTrue("a video's row", ItemMenu.isYtmSong(Ytm.item(song.copy(kind = YtmKind.VIDEO))))
        assertFalse(ItemMenu.isYtmSong(Ytm.item(YtmItem(YtmKind.ALBUM, "MPREb_menu1", "strobo"))))
        assertFalse(ItemMenu.isYtmSong(Items.item(Fixtures.track("t1", "Supernova Love", "IVE"))!!))
    }

    @Test fun aRowHasItsMenuButtonAndItOpensTheSongsMenu() {
        for (row in listOf(ytmRow(song), Ytm.item(song))) {
            val opened = mutableListOf<BrowseItem>()
            val nodes = show {
                CompositionLocalProvider(LocalItemMenu provides { opened += it }) { Column { TrackRow(row, false, {}) } }
            }()
            val can = pressables(nodes)
            assertEquals("${row.type}: the row and its ⋮", 2, can.size)
            // (the ⋮ is the one without the title in it)
            press(can.first { row.title !in texts(it) })
            assertEquals(listOf(row), opened)
        }
    }

    @Test fun theMenuHoldsWhatAYouTubeMusicSongCanDo() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val f = Fixtures("ytm_song_menu")
        f.model.menu.item = ytmRow(song)
        val read = show { Box(Modifier.size(411.dp, 891.dp)) { ItemSheets(f.model, actions) } }
        val rows = pressables(read()).map { texts(it) }.filter { it.size == 1 }.map { it[0] }
        val want = listOfNotNull(ctx.getString(R.string.play), ctx.getString(R.string.play_next), ctx.getString(R.string.add_to_queue),
            ctx.getString(R.string.upl_add_track).takeIf { f.model.playlists != null }, ctx.getString(R.string.go_album), ctx.getString(R.string.go_artist),
            ctx.getString(R.string.radio_song), ctx.getString(R.string.open_in_ytm), ctx.getString(R.string.share))
        assertEquals(want, rows.filter { it in want })
        assertFalse(ctx.getString(R.string.pl_add_track) in rows)
        assertFalse(ctx.getString(R.string.open_in_spotify) in rows)
        assertFalse("signed out: no playlists of the account's", ctx.getString(R.string.ytm_pl_add) in rows)
    }

    /** 3.16.0 (UNIFIED_GAPS_PLAN 1, item 4): signed in, the song goes into one of the account's own playlists, or a new one. */
    @Test fun aSongGoesIntoAPlaylistOfTheAccounts() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val sent = java.util.Collections.synchronizedList(ArrayList<Pair<String, JSONObject>>())
        fun list(id: String, name: String) = """{"musicTwoRowItemRenderer":{"title":{"runs":[{"text":"$name","navigationEndpoint":{"browseEndpoint":{"browseId":"$id"}}}]},"subtitle":{"runs":[{"text":"재생목록 • 나"}]},"navigationEndpoint":{"browseEndpoint":{"browseId":"$id"}}}}"""
        YtmKeep.use(java.io.File(ctx.cacheDir, "menu")); YtmKeep.clear()
        Ytm.http = Http { _, url, _, body ->
            sent += url.substringAfter("/youtubei/v1/").substringBefore('?') to JSONObject(body ?: "{}")
            HttpResponse(200, if ("/browse" in url) """{"contents":{"singleColumnBrowseResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
                {"gridRenderer":{"items":[${list("VLLM", "좋아요 표시한 음악")},${list("VLPLmine", "밤 산책")},${list("VLRDTMAK", "나를 위한 믹스")}]}}]}}}}]}}}"""
                else """{"playlistId":"PLnew","status":"STATUS_SUCCEEDED"}""")
        }
        YtmAuth.init(ctx.getSharedPreferences("menu-ytm", android.content.Context.MODE_PRIVATE))
        check(YtmAuth.save("SAPISID=test/ONLY; HSID=x"))
        try {
            val f = Fixtures("ytm_song_menu_playlist")
            f.model.menu.item = ytmRow(song)
            val read = show { Box(Modifier.size(411.dp, 891.dp)) { ItemSheets(f.model, actions) } }
            press(pressables(read()).first { texts(it) == listOf(ctx.getString(R.string.ytm_pl_add)) })
            fun until(what: String, ok: () -> Boolean) { repeat(100) { read(); if (ok()) return; Thread.sleep(20) }; throw AssertionError("$what: ${read().flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }} $sent") }
            until("the lists") { pressables(read()).any { "밤 산책" in texts(it) } }
            val shown = pressables(read()).flatMap { texts(it) }
            assertFalse("YouTube Music's own lists take no song: $shown", "좋아요 표시한 음악" in shown || "나를 위한 믹스" in shown)
            press(pressables(read()).first { "밤 산책" in texts(it) })
            until("added") { sent.any { it.first == "browse/edit_playlist" } }
            val put = sent.last { it.first == "browse/edit_playlist" }.second
            assertEquals("PLmine", put.getString("playlistId"))
            assertTrue("$put", "menusong001" in put.toString())
            assertTrue("nothing of it goes to Spotify", f.sent.none { "playlists" in it })
        } finally { YtmAuth.signOut(); Ytm.http = UrlHttp; YtmKeep.clear(); YtmLibraryPages.forget() }
    }

    /** 3.16.0: a file's radio is its song's on YouTube Music, and it is shared by a page known already. */
    @Test fun aFileHasItsPairsRadioAndPage() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val file = LocalLibrary.item(LocalSong(4, "content://media/4", "怪獣の花唄", "Vaundy", "strobo", 10, 225_000, 300, 1, 9, "lalbum:10"))
        val known = HashMap<Source, String>()
        var finds = 0
        val there = object : Elsewhere {
            override fun sources(it: BrowseItem) = listOf(Source.SPOTIFY, Source.YTM)
            override fun onPhone(it: BrowseItem) = true
            override fun find(it: BrowseItem, on: Source): String? { finds++; return known[on] ?: "ytm:ENQANfv2ANQ".takeIf { on == Source.YTM } }
            override fun isFound(it: BrowseItem, on: Source) = on in known
            override fun reject(it: BrowseItem, on: Source) {}
        }
        assertEquals(null, ItemMenu.shareable(there, file))
        assertEquals("only looked up, not looked for", 0, finds)
        known[Source.YTM] = "ytm:ENQANfv2ANQ"
        assertEquals("ytm:ENQANfv2ANQ" to Ytm.TYPE_SONG, ItemMenu.shareable(there, file)!!.let { it.uri to it.type })
        known[Source.SPOTIFY] = "spotify:5abc"
        assertEquals("Spotify first, as the app plays", "spotify:track:5abc" to "track", ItemMenu.shareable(there, file)!!.let { it.uri to it.type })
        assertEquals(Ytm.TYPE_SONG, ItemMenu.shareable(null, ytmRow(song))!!.type)
        known.clear()
        val f = Fixtures("file_menu")
        f.model.elsewhere = there
        f.model.menu.item = file
        val read = show { Box(Modifier.size(411.dp, 891.dp)) { ItemSheets(f.model, actions) } }
        val rows = pressables(read()).flatMap { texts(it) }
        assertFalse("no page known: nothing to share: $rows", ctx.getString(R.string.share) in rows)
        press(pressables(read()).first { texts(it) == listOf(ctx.getString(R.string.radio_song)) })
        repeat(100) { read(); if (radios.isEmpty()) Thread.sleep(20) }
        assertEquals(listOf("ENQANfv2ANQ / " + ctx.getString(R.string.ytm_radio_name, "怪獣の花唄")), radios)
    }

    private fun pick(label: Int, f: Fixtures) {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        f.model.menu.item = ytmRow(song)
        val read = show { Box(Modifier.size(411.dp, 891.dp)) { ItemSheets(f.model, actions) } }
        press(pressables(read()).first { texts(it) == listOf(ctx.getString(label)) })
        read()
    }

    @Test fun playNextSaysWhetherTheSongWasPutNext() {
        val f = Fixtures("ytm_song_menu_next")
        pick(R.string.play_next, f)
        assertEquals(listOf("menusong001"), nexted)
        assertEquals(R.string.play_next_added, f.model.menu.notice)
        // (another device plays, which takes no YouTube Music song: the menu says so)
        takesNext = false
        val g = Fixtures("ytm_song_menu_next2")
        pick(R.string.play_next, g)
        assertEquals(R.string.queue_cant, g.model.menu.notice)
        takesNext = true
        val h = Fixtures("ytm_song_menu_next3")
        pick(R.string.add_to_queue, h)
        assertEquals("+menusong001", nexted.last())
        assertEquals(R.string.added_to_queue, h.model.menu.notice)
    }

    @Test fun playAndRadioGoToYouTubeMusicWithTheSong() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        pick(R.string.play, Fixtures("ytm_song_menu_play"))
        assertEquals(listOf("menusong001"), played)
        pick(R.string.radio_song, Fixtures("ytm_song_menu_radio"))
        assertEquals(listOf("menusong001 / " + ctx.getString(R.string.ytm_radio_name, song.title)), radios)
    }

    @Test fun itsAlbumAndArtistOpenTheirYouTubeMusicPages() {
        val f = Fixtures("ytm_song_menu_album")
        pick(R.string.go_album, f)
        val album = (f.model.stack().lastOrNull() as? Route.Detail)?.item
        assertEquals(Ytm.TYPE_ALBUM to "MPREb_menu1", album?.type to album?.id)
        val g = Fixtures("ytm_song_menu_artist")
        pick(R.string.go_artist, g)
        val artist = (g.model.stack().lastOrNull() as? Route.Artist)?.item
        assertEquals(Ytm.TYPE_ARTIST to "UCmenu1", artist?.type to artist?.id)
    }
}
