package com.oneuibook.siren.next.playback

import android.content.Context
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.layout.VideoPlace
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** When a song's own video is shown (docs/VIDEO_PLAN.md 5): off at first, and never on mobile data unless asked for. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class SongVideosTest {
    private val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("videos", Context.MODE_PRIVATE)
    private val said = ArrayList<Int>()
    private fun videos() = SongVideos(prefs, { it.id.value.startsWith("ytm:v") }, { error("nothing is played here") }, { null }, { said += it })
    private fun track(id: String) = Track(TrackId(id), id, "", "", 200_000)
    private val video = track("ytm:v1")
    private val song = track("ytm:s1")

    @Test fun offAtFirstAndKept() {
        val v = videos().apply { metered = false }
        assertEquals(SongVideos.Mode.WIFI, v.mode)
        assertTrue("the button is there", v.has(video))
        assertFalse("off", v.wanted(video))
        v.press(video, shown = false, awake = true)
        assertTrue(v.wanted(video))
        assertTrue("kept", videos().apply { metered = false }.wanted(video))
        v.press(video, shown = true, awake = true)
        assertFalse(videos().apply { metered = false }.on)
    }

    @Test fun onlySongsThatAreVideos() {
        val v = videos().apply { metered = false; show(true) }
        assertFalse(v.has(song)); assertFalse(v.wanted(song))
        assertFalse(v.has(null)); assertFalse(v.wanted(null))
    }

    @Test fun nothingOnMobileDataUnlessAskedFor() {
        val v = videos().apply { show(true) }
        assertTrue("not known yet: as if it cost money", v.metered)
        assertFalse(v.wanted(video))
        v.metered = false
        assertTrue(v.wanted(video))
        v.metered = true
        assertFalse("the Wi-Fi is gone", v.wanted(video))
        v.choose(SongVideos.Mode.ALWAYS)
        assertTrue(v.wanted(video))
        v.choose(SongVideos.Mode.OFF)
        assertFalse("no button either", v.has(video))
        assertEquals("kept", SongVideos.Mode.OFF, videos().mode)
    }

    @Test fun whatKeepsThePictureAwayIsSaid() {
        val v = videos()
        v.press(video, shown = false, awake = true)
        assertEquals(listOf(R.string.video_metered), said)
        assertTrue("on all the same, for the next Wi-Fi", v.on)
        said.clear(); v.metered = false
        v.press(video, shown = false, awake = false)
        assertEquals(listOf(R.string.video_saving), said)
    }

    @Test fun aPictureThatDoesNotComeGivesTheCoverBack() {
        val v = videos().apply { metered = false }
        v.press(video, shown = false, awake = true)
        v.lost(video.id)
        assertFalse("not asked for over and over", v.wanted(video))
        assertEquals("said once, where it was asked for", listOf(R.string.video_failed), said)
        assertTrue("the next one is tried", v.wanted(track("ytm:v2")))
        v.lost(TrackId("ytm:v2"))
        assertEquals("a song that came by itself: nothing said", 1, said.size)
        v.press(video, shown = false, awake = true)
        assertTrue("pressed again: tried again", v.wanted(video))
    }

    /** It came and broke off later: nothing is said about a button pressed long ago. */
    @Test fun brokenOffLaterIsNotSaid() {
        val v = videos().apply { metered = false }
        v.press(video, shown = false, awake = true)
        v.clip(video).there()
        v.lost(video.id)
        assertTrue(said.isEmpty())
        assertFalse(v.wanted(video))
    }

    @Test fun aSongKeepsItsClipAndItsShape() {
        val v = videos()
        assertEquals("until the picture says otherwise", VideoPlace.WIDE, v.shape(video), 0f)
        val c = v.clip(video)
        c.shape = 4f / 3f
        assertSame(c, v.clip(video))
        assertEquals(4f / 3f, v.shape(video), 0f)
    }

    @Test fun noneIsNone() {
        val v = SongVideos.none().apply { metered = false; show(true) }
        assertFalse(v.has(video)); assertFalse(v.wanted(video))
    }
}
