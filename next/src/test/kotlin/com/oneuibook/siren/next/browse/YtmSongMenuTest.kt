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
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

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

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
    private fun texts(n: SemanticsNode): List<String> = all(n).flatMap { x -> x.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }

    private fun show(content: @Composable () -> Unit): () -> List<SemanticsNode> {
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { CompositionLocalProvider(LocalLook provides Look(dark = false)) { content() } }
        return {
            ShadowLooper.idleMainLooper()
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
            ctx.getString(R.string.radio_song), ctx.getString(R.string.share))
        assertEquals(want, rows.filter { it in want })
        assertFalse(ctx.getString(R.string.pl_add_track) in rows)
        assertFalse(ctx.getString(R.string.open_in_spotify) in rows)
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
