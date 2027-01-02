package com.oneuibook.siren.next.browse

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.ui.Frames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/**
 * User 12-13 "공용플리 직접 곡추가": in pick mode a song row (Spotify, this phone, a YouTube Music video such as a live
 * upload) wears a check box in place of ⋯ and a tap checks it instead of playing; an album row stays as it is; the
 * pick bar's Add puts the checked ones in; the shared playlist's page has the "곡 추가" row.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SongPickPageTest {
    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
    private fun textsOf(n: SemanticsNode): List<String> = all(n).flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }

    private val spotify = BrowseItem("track", "sp1", "spotify:track:sp1", "Spotify song", "A")
    private val local = BrowseItem(LocalLibrary.TYPE_TRACK, "local:7", "content://media/external/audio/media/7", "Phone song", "B")
    private val video = BrowseItem(YTM_ROW, "abcDEF12345", "ytm:abcDEF12345", "Song (Live)", "C • 1.2M views", artistName = "C")
    private val album = BrowseItem("album", "al1", "spotify:album:al1", "An album", "D")

    @Test fun rowsCheckInsteadOfPlayingAndAddPutsThemIn() {
        val f = Fixtures("song_pick_page")
        val fetch = Images.fetch
        Images.fetch = { Fixtures.fakeImage(it) }
        try { run(f) } finally { Images.fetch = fetch }
    }

    private fun run(f: Fixtures) {
        val m = f.model
        val pls = UnifiedPlaylists(File(f.ctx.filesDir, "song_pick_page").also { it.deleteRecursively(); it.mkdirs() }, { "Liked" })
        m.playlists = pls
        val p = pls.create("Road trip", "")!!
        m.pickSongsFor(p)
        val pick = m.songPick!!
        val played = ArrayList<String>()
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        fun show() = act.setContent {
            CompositionLocalProvider(LocalSongPick provides pick) {
                Column {
                    listOf(spotify, local, video, album).forEach { r -> TrackRow(r, false, { played += r.uri }) }
                    PickBar(pick, null, null, Modifier, onAdd = { m.finishPick() }, onCancel = { m.closeSearch() })
                }
            }
        }
        show()
        fun nodes(): List<SemanticsNode> {
            repeat(20) { Thread.sleep(10); ShadowLooper.idleMainLooper(30, java.util.concurrent.TimeUnit.MILLISECONDS) }
            val r = root(act.window.decorView)!!
            r.measureAndLayoutForTest()
            return all(r.semanticsOwner.unmergedRootSemanticsNode)
        }
        fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
        fun tagged(t: String) = nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == t }
        fun tap(n: SemanticsNode) { n.config[SemanticsActions.OnClick].action!!.invoke(); nodes() }
        fun row(title: String) = nodes().filter { it.config.getOrNull(SemanticsActions.OnClick) != null && title in textsOf(it) }.minByOrNull { all(it).size }!!

        assertEquals("a box on each song row, none on the album's", 3, tagged(SongPick.TAG_BOX).size)
        assertTrue("the bar names the playlist: ${texts()}", f.ctx.getString(R.string.upl_pick_title, "Road trip") in texts())
        assertTrue(f.ctx.getString(R.string.upl_pick_hint) in texts())

        tap(row("Song (Live)"))
        tap(row("Phone song"))
        assertTrue("a tap checks, never plays", played.isEmpty())
        assertEquals(2, pick.count)
        // (the bar's count, in an activity of its own: this one's later frames may not come under Robolectric)
        val bar = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        bar.setContent { PickBar(pick, null, null, Modifier, onAdd = {}, onCancel = {}) }
        repeat(20) { Thread.sleep(10); ShadowLooper.idleMainLooper(30, java.util.concurrent.TimeUnit.MILLISECONDS) }
        val barTexts = root(bar.window.decorView)!!.also { it.measureAndLayoutForTest() }.semanticsOwner.unmergedRootSemanticsNode.let { textsOf(it) }
        assertTrue("the count: $barTexts", f.ctx.getString(R.string.upl_pick_count, 2) in barTexts)

        tap(row("An album"))
        assertEquals("the album row still opens what it opens", listOf(album.uri), played)

        tap(tagged(SongPick.TAG_ADD).first())
        assertEquals(listOf(video.uri, local.uri), pls.get(p.id)!!.tracks.map { it.uri })
        assertFalse("the pick ends", m.songPick != null)
    }

    /** Audit 12-25 BROWSE2-2: the row under the page's ⋮ deleted the playlist at once, the likes too, and on every linked device. */
    @Test fun aSharedPlaylistIsDeletedOnlyAfterAYes() {
        Frames.pace()
        val f = Fixtures("shared_delete")
        val m = f.model
        val pls = UnifiedPlaylists(File(f.ctx.filesDir, "shared_delete").also { it.deleteRecursively(); it.mkdirs() }, { "Liked" })
        m.playlists = pls
        val song = UnifiedPlaylists.Entry(id = "s1", uri = "spotify:track:s1", title = "Song", artist = "A")
        val mix = pls.create("Mix", "")!!
        pls.addEntries(mix.id, listOf(song))
        pls.liked(true)
        pls.addEntries(UnifiedPlaylists.LIKED_ID, listOf(song))
        for (id in listOf(mix.id, UnifiedPlaylists.LIKED_ID)) {
            Frames.fresh()
            m.select(Tab.SHARED)
            m.open(Route.Shared(id))
            val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
            act.setContent {
                CompositionLocalProvider(LocalLook provides Look(dark = false)) {
                    SharedDetailPage(m, object : BrowseActions {
                        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
                        override fun playUris(uris: List<String>, index: Int) {}
                        override fun openPlayer() {}
                        override fun login() {}
                    }, id, androidx.compose.foundation.layout.PaddingValues())
                    m.menu.portal.values.toList().forEach { it() }
                }
            }
            fun nodes(): List<SemanticsNode> {
                Frames.work(4); Frames.run(1200)
                val r = root(act.window.decorView)!!
                r.measureAndLayoutForTest()
                return all(r.semanticsOwner.unmergedRootSemanticsNode)
            }
            fun tap(what: String, find: (SemanticsNode) -> Boolean) {
                val n = nodes().filter { it.config.getOrNull(SemanticsActions.OnClick) != null && find(it) }.minByOrNull { all(it).size } ?: throw AssertionError("no $what in ${nodes().flatMap(::textsOf).distinct()}")
                n.config[SemanticsActions.OnClick].action!!.invoke()
                nodes()
            }
            fun delete() {
                tap("menu") { it.config[SemanticsActions.OnClick].label == f.ctx.getString(R.string.a11y_more) }
                tap("delete") { f.ctx.getString(R.string.upl_delete) in textsOf(it) }
            }
            delete()
            assertEquals("still there", listOf("Song"), pls.get(id)?.tracks?.map { it.title })
            val ask = m.menu.asking!!
            assertTrue(ask.subtitle, ask.subtitle.startsWith(f.ctx.getString(R.string.n_tracks, 1)))
            m.menu.answer(false)
            assertEquals(listOf("Song"), pls.get(id)?.tracks?.map { it.title })
            assertEquals(Route.Shared(id), m.stack().last())
            delete()
            m.menu.answer(true)
            assertEquals(null, pls.get(id))
            assertTrue("the page is left", m.stack().isEmpty())
            act.finish()
        }
    }

    @Test fun theSharedPlaylistPageOpensSearchToPick() {
        val f = Fixtures("song_pick_shared")
        val m = f.model
        val pls = UnifiedPlaylists(File(f.ctx.filesDir, "song_pick_shared").also { it.deleteRecursively(); it.mkdirs() }, { "Liked" })
        m.playlists = pls
        val p = pls.create("Mix", "")!!
        m.select(Tab.SHARED)
        m.open(Route.Shared(p.id))
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            CompositionLocalProvider(LocalLook provides Look(dark = false)) {
                SharedDetailPage(m, object : BrowseActions {
                    override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
                    override fun playUris(uris: List<String>, index: Int) {}
                    override fun openPlayer() {}
                    override fun login() {}
                }, p.id, androidx.compose.foundation.layout.PaddingValues())
            }
        }
        repeat(20) { Thread.sleep(10); ShadowLooper.idleMainLooper(30, java.util.concurrent.TimeUnit.MILLISECONDS) }
        val r = root(act.window.decorView)!!
        r.measureAndLayoutForTest()
        val add = all(r.semanticsOwner.unmergedRootSemanticsNode).first { it.config.getOrNull(SemanticsProperties.TestTag) == SharedPages.TAG_ADD_SONGS }
        assertTrue(f.ctx.getString(R.string.upl_pick_open) in textsOf(add))
        add.config[SemanticsActions.OnClick].action!!.invoke()
        assertEquals("search opens at once", Tab.SEARCH, m.tab)
        assertEquals(p.id, m.songPick?.playlistId)
    }
}
