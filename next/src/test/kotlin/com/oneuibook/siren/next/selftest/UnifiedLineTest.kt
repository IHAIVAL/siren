package com.oneuibook.siren.next.selftest

import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.playback.EventLogs
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.state.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The self test's line on 통합 모드 (UNIFIED_MODE_PLAN U8), on the whole app without a network. */
@RunWith(RobolectricTestRunner::class)
class UnifiedLineTest {
    private val app get() = RuntimeEnvironment.getApplication() as SirenApp

    @Test fun itSaysTheQueueByPlayerAndNeverThePlaylistsName() {
        val a = app
        assertTrue(SelfTest.unifiedLines(a).first, "queue: off" in SelfTest.unifiedLines(a).first)
        fun song(source: String, id: String) = UnifiedPlaylists.Entry(source, id, if (source == UnifiedPlaylists.SRC_SPOTIFY) "spotify:track:$id" else "$source:$id", id, "YOASOBI", durationMs = 200_000)
        val pl = UnifiedPlaylists.Playlist("p1", "괴꽃", tracks = listOf(song("spotify", "s1"), song("spotify", "s2"), song("ytm", "y1"), song("local", "7"), song("spotify", "s3")))
        assertTrue(a.mixed.restore((listOf("1", "p1", "0", "1", "0,1,2,3,4") + pl.tracks.map { it.uri }).joinToString("\n"), pl))
        try {
            val (short, all) = SelfTest.unifiedLines(a)
            assertTrue(short, "queue: song 2 of 5, waiting for play" in short)
            assertTrue("a file and a YouTube Music song are one player's: $all", "spotify 3, ytm 1, local 1; 3 runs" in all)
            assertTrue(all, "play order: spotify (can't now) > ytm (can't now) > local (can't now)" in all)
            assertFalse(all, "괴꽃" in all)
        } finally { a.mixed.clearActive() }
    }

    /** A song looked for on another source from its menu, and one that was not there. */
    @Test fun itSaysWhatWasLookedForElsewhere() {
        val a = app
        assertEquals(null, a.sameSong.find(BrowseItem("track", "s9", "spotify:track:s9", "夜に駆ける", "YOASOBI", null, durationMs = 261_000), Source.LOCAL))
        assertTrue(EventLogs.elsewhere.lines().toString(), EventLogs.elsewhere.lines().last().endsWith("'夜に駆ける' (spotify) on local: not there"))
        assertTrue("on local: not there" in SelfTest.unifiedLines(a).second)
    }
}
