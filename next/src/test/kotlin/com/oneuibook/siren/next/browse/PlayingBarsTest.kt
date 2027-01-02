package com.oneuibook.siren.next.browse

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.ui.Frames
import org.junit.Assert.assertArrayEquals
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
import org.robolectric.shadows.ShadowLooper

/**
 * 12-12 item 2 (upstream Prism A1B8): the player's song wears four bars in its row — in a list, numbered or with its
 * picture, and on an album page — moving while it plays, at rest while paused; no other row does.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-mdpi")
class PlayingBarsTest {
    /** (an earlier test may have left the main thread's Compose waiting: no bar would come) */
    @Before fun fresh() = Frames.fresh()

    private fun song(i: Int) = BrowseItem("track", "t$i", "spotify:track:t$i", "Song $i", "Artist")

    @Test fun theRowIsThePlayersSongBySourceAndId() {
        val sp = NowPlaying("spotify:t1", true)
        assertTrue(sp.matches(song(1)))
        assertFalse(sp.matches(song(2)))
        assertFalse("another source's id that happens to be the same", sp.matches(BrowseItem("ysong", "t1", "ytm:t1", "x")))
        val ytm = NowPlaying("ytm:dQw4w9WgXcQ", false)
        assertTrue("a YouTube Music row", ytm.matches(BrowseItem("ysong", "dQw4w9WgXcQ", "ytm:dQw4w9WgXcQ", "x")))
        assertTrue("a YouTube Music song kept on the phone's list", ytm.matches(BrowseItem("ltrack", "ytm:dQw4w9WgXcQ", "ytm:dQw4w9WgXcQ", "x")))
        // (b106, user 12-13 "풀백 재생중에 현재 재생중 표기 안해줌": 폴백 모드's stand-in is a YouTube Music song; the
        // list's row of the Spotify song it plays for wears the mark)
        val stand = NowPlaying("ytm:uz9NT98_ulk", true, standsFor = song(1).uri)
        assertTrue(stand.matches(song(1)))
        assertFalse(stand.matches(song(2)))
        com.oneuibook.siren.next.ytm.YtmFallback.stoodFor("ytm:uz9NT98_ulk", song(1).uri)
        assertEquals(song(1).uri, com.oneuibook.siren.next.ytm.YtmFallback.standsFor("ytm:uz9NT98_ulk"))
        assertNull("another song playing: no row for the old stand-in", com.oneuibook.siren.next.ytm.YtmFallback.standsFor("ytm:other"))
        val local = NowPlaying("local:42", true)
        assertTrue(local.matches(BrowseItem("ltrack", "local:42", "content://media/external/audio/media/42", "x")))
        assertFalse(local.matches(BrowseItem("ltrack", "local:43", "content://media/external/audio/media/43", "x")))
        assertFalse(NowPlaying("", true).matches(BrowseItem("track", "", "", "x")))
    }

    /** User 12-27: a file played from another of the user's devices is its row's song in a shared playlist, not this device's file of the same number. */
    @Test fun aSongLentByAnotherDeviceIsItsRowsSong() {
        fun row(id: String, uri: String) = BrowseItem("ltrack", "local:$id", uri, "x")
        val phones = nowPlaying(null, "local:net.link.0000abcdef.42", true, null, "file://p")!!
        assertEquals("file://p", phones.lentArt)
        assertTrue(phones.matches(row("net.link.0000abcdef.42", "net:link.0000abcdef.42")))
        assertFalse(phones.matches(row("net.link.0000abcdef.43", "net:link.0000abcdef.43")))
        assertFalse("another device's", phones.matches(row("net.link.1111abcdef.42", "net:link.1111abcdef.42")))
        assertFalse("this device's own", phones.matches(row("42", "content://media/external/audio/media/42")))
        val pcs = NowPlaying("local:net.link.0000abcdef.net.00000000.0123456789abcdef", true)
        assertTrue(pcs.matches(row("net.00000000.0123456789abcdef", "net:00000000.0123456789abcdef")))
        assertFalse(pcs.matches(row("net.00000000.0123456789abcdee", "net:00000000.0123456789abcdee")))
        assertNull("its own songs' pictures are the rows'", nowPlaying(null, "local:42", true, null, "file://p")!!.lentArt)
    }

    @Test fun barsMoveWhilePlayingAndRestWhilePaused() {
        assertArrayEquals(IDLE, FloatArray(4) { height(it, 1.0, false) }, 0f)
        assertArrayEquals("paused: the same at any time", IDLE, FloatArray(4) { height(it, 7.3, false) }, 0f)
        val a = FloatArray(4) { height(it, 1.0, true) }
        val b = FloatArray(4) { height(it, 1.2, true) }
        assertFalse("playing: they move", a.contentEquals(b))
        for (t in 0..200) for (i in 0..3) assertTrue(height(i, t / 37.0, true) in 0f..1f)
    }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }

    @Test fun onlyThePlayersSongsRowWearsTheBars() {
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        var now by mutableStateOf<NowPlaying?>(null)
        act.setContent {
            CompositionLocalProvider(LocalLook provides Look(dark = false), LocalNowPlaying provides now) {
                Column(Modifier.width(411.dp)) {
                    TrackRow(song(1), false, {})
                    TrackRow(song(2), false, {}, number = 2)
                    TrackRow(song(3), false, {}, lead = "3")
                    AlbumHead.Song(song(4), 4, false, "Artist", false) {}
                }
            }
        }
        fun bars(): Int {
            ShadowLooper.idleMainLooper()
            val r = root(act.window.decorView)!!
            r.measureAndLayoutForTest()
            return all(r.semanticsOwner.unmergedRootSemanticsNode).count { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_PLAYING_BARS }
        }
        assertEquals("nothing playing: no bars", 0, bars())
        for (i in 1..4) {
            now = NowPlaying("spotify:t$i", false)
            assertEquals("song $i paused", 1, bars())
        }
        now = NowPlaying("spotify:t9", false)
        assertEquals("a song not in the list", 0, bars())
    }
}
