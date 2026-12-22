package com.oneuibook.siren.next.browse

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.spotify.SpotifySync
import com.oneuibook.siren.next.ui.Frames
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File

/**
 * User 12-13 17:36 KST "풀백모드 개선-spotify모드에서 spotify만 띄우지 말고 유튜브도 같이 띄우게", "이런 이야기야" (two
 * pictures of the shared playlist 괴: "Spotify 3 · YouTube Music 5" under YouTube Music, and under Spotify its Spotify
 * copy with "3곡"): Spotify's copy of a shared playlist holds the Spotify songs only. Opened, it shows the shared
 * playlist's own page, the YouTube Music songs with the others.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-mdpi")
class SharedCopyPageTest {
    // (given at once, the frames of a cover's shimmer never end where its picture can't be had)
    @Before fun frames() { Frames.pace(); Frames.fresh() }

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

    private fun copy(id: String) = Items.item(Fixtures.playlist(id, "괴"))!!

    @Test fun onlyASharedPlaylistsOwnCopyStandsForIt() {
        val links = mapOf("SPCOPY" to "upl1", "SPGONE" to "upl2")
        val has = { id: String -> id == "upl1" }
        assertEquals("upl1", SharedPages.sharedOf(copy("SPCOPY"), links::get, has))
        assertNull("another Spotify playlist is itself", SharedPages.sharedOf(copy("SPOTHER"), links::get, has))
        assertNull("the shared playlist was deleted: its copy is a Spotify playlist again", SharedPages.sharedOf(copy("SPGONE"), links::get, has))
        assertNull("an album is never a copy", SharedPages.sharedOf(BrowseItem("album", "SPCOPY", "spotify:album:SPCOPY", "괴"), links::get, has))
    }

    @Test fun theCopyOpensTheSharedPlaylistWithItsYouTubeMusicSongs() {
        val nodes = page(null)
        val texts = nodes.flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }
        assertEquals("the shared playlist's page", 1, nodes.count { it.config.getOrNull(SemanticsProperties.TestTag) == SharedPages.TAG_DETAIL })
        assertTrue("the YouTube Music song is listed: $texts", "怪獣の花唄 (cover)" in texts)
        assertTrue("with the Spotify one", "怪獣の花唄 - replica -" in texts)
        assertTrue("and the count of each source", texts.any { it.contains("Spotify 1") && it.contains("YouTube Music 1") })
        // (2.10.5, user 12-14 "커버 보여주는 UI가 구버전": the album page's head, its cover across the top, play and shuffle)
        val tags = nodes.mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }
        assertTrue("the album page's cover head: $tags", TAG_ALBUM_HERO in tags && TAG_ALBUM_PLAY in tags && TAG_ALBUM_SHUFFLE in tags)
        assertEquals("nothing playing: no playing mark", 0, nodes.count { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_PLAYING_BARS })
    }

    /** 2.10.5, user 12-14 "공용 플리에 재생중 표기 없음": the player's song wears the playing mark here as in the other lists. */
    @Test fun theSongPlayingWearsThePlayingMark() {
        val bars = { now: NowPlaying -> page(now).count { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_PLAYING_BARS } }
        assertEquals("the Spotify song playing", 1, bars(NowPlaying("spotify:sp1", true)))
        assertEquals("the YouTube Music song paused", 1, bars(NowPlaying("copyvideo01", false)))
        assertEquals("a song not in the list", 0, bars(NowPlaying("spotify:other", true)))
    }

    private fun page(now: NowPlaying?): List<SemanticsNode> {
        val f = Fixtures("shared_copy_page")
        val m = f.model
        val dir = File(f.ctx.filesDir, "shared_copy_page").also { it.deleteRecursively(); it.mkdirs() }
        val pls = UnifiedPlaylists(dir, { "Liked" })
        val api = object : SpotifySync.Api {
            override fun call(method: String, path: String, body: String?): JSONObject = if (method == "POST" && path == "/me/playlists") JSONObject().put("id", "SPCOPY") else JSONObject()
        }
        val sync = SpotifySync(dir, f.ctx.getSharedPreferences("shared_copy_page", android.content.Context.MODE_PRIVATE).also { it.edit().clear().commit() }, pls, api)
        pls.sync = sync
        m.playlists = pls
        m.sync = sync
        val p = pls.create("괴", "")!!
        pls.addEntries(p.id, listOf(
            UnifiedPlaylists.Entry.fromItem(Items.item(Fixtures.track("sp1", "怪獣の花唄 - replica -", "Vaundy")))!!,
            UnifiedPlaylists.Entry.fromItem(BrowseItem(YTM_ROW, "copyvideo01", "ytm:copyvideo01", "怪獣の花唄 (cover)", "아이리 칸나", artistName = "아이리 칸나"))!!))
        sync.flush()
        assertEquals("the copy was made", p.id, sync.appPlaylistOf("SPCOPY"))

        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            CompositionLocalProvider(LocalLook provides Look(dark = false), LocalNowPlaying provides now) { Page(m, actions, Route.Detail(copy("SPCOPY")), PaddingValues()) }
        }
        repeat(20) { Thread.sleep(10); ShadowLooper.idleMainLooper(30, java.util.concurrent.TimeUnit.MILLISECONDS) }
        val r = root(act.window.decorView)!!
        r.measureAndLayoutForTest()
        return all(r.semanticsOwner.unmergedRootSemanticsNode)
    }
}
