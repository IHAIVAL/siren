package com.oneuibook.siren.next.link

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowToast

/** User 01-02 "파일이 없는 기기에서": a shared playlist's row whose file is on another device, on the phone (two whole apps: the PC's LinkBorrowTest). */
@RunWith(RobolectricTestRunner::class)
class LinkBorrowTest {
    private val app get() = RuntimeEnvironment.getApplication() as SirenApp

    /** The row as a Siren up to 27.0102.2 kept it. */
    private val old = JSONObject().put("source", "local").put("id", "xtabtabta_12").put("uri", "sirenlink://tabtabtab1/12").put("title", "괴수의 꽃노래")
        .put("artist", "가수").put("durationMs", 200_000).put("dev", "tabtabtab1").put("oid", "12").put("ouri", "content://media/external/audio/media/12")

    @Test fun aRowNothingCouldPlayIsTheOtherDevicesSong() {
        val e = Entry.fromJson(old)!!
        assertEquals("local:net.link.tabtabtab1.12", e.trackId()!!.value)
        assertEquals("tabtabtab1", LocalSong.lender(e.toItem().id))
        assertEquals("not grey for having no file here", emptySet<Int>(), UnifiedPlaylists.unplayable(listOf(e), true, true, setOf("12"), emptySet()))
    }

    @Test fun pressedWhileItsDeviceIsAwayItIsSaidAndKnownByItsName() {
        val a = app
        val e = Entry.fromJson(old)!!
        a.mixed.play(UnifiedPlaylists.Playlist("p1", "괴꽃", tracks = listOf(e)), 0, false)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals(a.getString(R.string.link_song_away, a.getString(R.string.sig_away_other)), ShadowToast.getTextOfLatestToast())
        assertFalse(a.store.value.playback.playing)
        val s = a.library.song(e.trackId()!!.value)
        assertNotNull("the song info finds it", s)
        assertTrue(s!!.title == e.title && s.durationMs == e.durationMs && s.art.startsWith("file://"))
    }
}
