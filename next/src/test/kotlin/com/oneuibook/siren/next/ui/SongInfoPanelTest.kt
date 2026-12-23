package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.browse.LocalBrowseActions
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.ytm.YtmItem
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The song info on screen: its cards in their order, and what a tap on them does. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h3200dp-night-mdpi")
class SongInfoPanelTest {
    private lateinit var rig: SongInfoRig
    private lateinit var act: ComponentActivity
    private var left = 0
    private val played = ArrayList<String>()

    private val actions = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) { played += contextUri }
        override fun playUris(uris: List<String>, index: Int) { played += uris[index] }
        override fun playSongs(songs: List<Entry>, index: Int, uri: String, title: String, shuffle: Boolean) { played += "songs ${songs[index].uri} of ${songs.size}" }
        override fun ytmRadio(song: YtmItem, name: String) { played += "radio ${song.id}" }
        override fun openPlayer() {}
        override fun login() {}
    }

    @Before fun up() { Frames.pace(); Frames.fresh(); Images.fetch = Fixtures::fakeImage; rig = SongInfoRig("panel") }

    @After fun down() { act.finish(); rig.close() }

    private fun show(t: Track) {
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            CompositionLocalProvider(LocalBrowseActions provides actions) {
                SongInfo(Modifier.fillMaxSize().background(Color(0xFF39465A)), rig.app, t) { left++ }
            }
        }
        until { str(R.string.np_info_similar) in texts() || str(R.string.np_info_file) in texts() && Source.YTM !in rig.usable }
        settle()
    }

    private fun settle() = repeat(12) { Frames.run(60); Frames.work(5) }
    private fun until(ms: Long = 20_000, done: () -> Boolean) { val end = System.currentTimeMillis() + ms; while (!done() && System.currentTimeMillis() < end) { Frames.run(60); Frames.work(5) }; assertTrue(texts().toString(), done()) }
    private fun root(v: View): RootForTest? = if (v is RootForTest) v else (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { root(g.getChildAt(it)) } }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
    private fun nodes() = root(act.window.decorView)?.let { all(it.semanticsOwner.unmergedRootSemanticsNode) }.orEmpty()
    private fun text(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
    private fun texts() = nodes().mapNotNull { text(it) }
    private fun str(id: Int, vararg a: Any) = rig.app.getString(id, *a)

    /** A tap on the [nth] place [words] are at: on the nearest thing around them that takes one. */
    private fun tap(words: String, nth: Int = 0) {
        var n: SemanticsNode? = nodes().filter { text(it) == words }.getOrNull(nth) ?: error("$words is not in ${texts()}")
        while (n != null && n.config.getOrNull(SemanticsActions.OnClick) == null) n = n.parent
        act.runOnUiThread { n!!.config[SemanticsActions.OnClick].action!!.invoke() }
        settle()
    }

    /** INFO_SHOTS=1: the panel as a picture. */
    private fun shot(name: String) {
        if (System.getenv("INFO_SHOTS") == null) return
        val v = act.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        File("build/outputs/ui-screens").apply { mkdirs() }.resolve("info_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun heads(vararg id: Int) = id.map { str(it) }.let { l -> texts().filter { it in l }.distinct() to l }

    @Test fun aYouTubeMusicSong() {
        show(SongInfoRig.YTM)
        shot("ytm")
        val (now, want) = heads(R.string.np_info_artist, R.string.np_info_song_credits, R.string.np_info_album, R.string.np_info_details, R.string.np_info_places,
            R.string.np_info_similar, R.string.np_info_alike, R.string.np_info_picks)
        assertEquals(want, now)
        assertTrue(str(R.string.np_info_failed) !in texts())
        // (a long text opens on a tap)
        tap(str(R.string.np_more))
        assertTrue(str(R.string.np_less) in texts())
        // (similar songs play from the one tapped, the rest after it)
        val first = SongInfoLoad(rig.app, rig.app, SongInfoRig.YTM).let { l -> kotlinx.coroutines.runBlocking { l.run() }; l.cards(l.parts.value).similar }
        tap(first[1].title)
        assertEquals("songs ${first[1].uri} of ${first.size}", played.last())
        tap(str(R.string.np_radio))
        assertEquals("radio ${SongInfoRig.SONG}", played.last())
        // (looked for on Spotify only now)
        assertTrue(Source.SPOTIFY !in rig.looked)
        rig.same["ytm:" + SongInfoRig.SONG to Source.SPOTIFY] = "spotify:t9"
        tap(str(R.string.np_place_find))
        assertTrue(Source.SPOTIFY in rig.looked)
        tap(str(R.string.np_place_play))
        assertEquals("spotify:track:t9", played.last())
        assertEquals("the player stays", 0, left)
        // (an artist leads out to the page)
        tap("Iyowa")
        assertEquals(1, left)
        assertEquals("UC8_Ag6BVp43Vmrx6eillK9g", (rig.m.stack().last() as Route.Artist).item.id)
    }

    @Test fun aWrongSongTakesWhatItToldWithIt() {
        rig.same["local:4" to Source.YTM] = "ytm:" + SongInfoRig.SONG
        show(SongInfoRig.FILE)
        shot("file")
        assertTrue(str(R.string.np_info_file) in texts() && str(R.string.np_from_tags_ytm) in texts())
        tap(str(R.string.np_place_same))
        val x = rig.m.menu.elsewhere!!
        // (the sheet's "이 곡이 아니에요", then closed)
        rig.m.elsewhere!!.reject(x, Source.YTM)
        rig.m.menu.elsewhere = null
        until { str(R.string.np_from_tags) in texts() }
        settle()
        assertTrue(texts().toString(), str(R.string.np_info_similar) !in texts() && str(R.string.np_info_file) in texts())
    }

    @Test fun aSpotifySong() {
        rig.same["spotify:t1" to Source.YTM] = "ytm:" + SongInfoRig.SONG
        show(SongInfoRig.SPOTIFY)
        shot("spotify")
        val (now, want) = heads(R.string.np_info_artist, R.string.np_info_song_credits, R.string.np_info_album, R.string.np_info_details, R.string.np_info_places,
            R.string.np_info_rank, R.string.np_info_similar, R.string.np_info_alike, R.string.np_info_lists)
        assertEquals(want, now)
        assertTrue(str(R.string.follow) in texts() || str(R.string.following) in texts())
    }
}
