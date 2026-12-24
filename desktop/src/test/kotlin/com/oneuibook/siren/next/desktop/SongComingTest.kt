package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.core.CoreNet
import com.oneuibook.siren.next.core.ffi.NetAnswer
import com.oneuibook.siren.next.desktop.shell.PcActions
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmStream
import java.awt.EventQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A YouTube Music song that takes its time or never comes says so and why, instead of a pause button at 0:00 (user 12-24). */
class SongComingTest {
    private var now = 1000L
    private var why = SongWhy.NO_ANSWER
    private val coming = SongComing({ now }) { why }

    @Test fun aSongIsFetchedUntilItCame() {
        coming.told("a", PcVoices.Way.Asked)
        assertEquals(SongComing.At.Fetched(1000), coming.of("a"))
        assertNull(coming.of("b"))
        assertNull(coming.of(null))
        coming.told("a", PcVoices.Way.Came)
        assertNull(coming.of("a"))
    }

    @Test fun aSongLeftForAnotherSaysNothing() {
        coming.told("a", PcVoices.Way.Asked)
        coming.told("b", PcVoices.Way.Asked)
        coming.told("a", PcVoices.Way.Left)
        assertNull(coming.of("a"))
        assertEquals(SongComing.At.Fetched(1000), coming.of("b"))
    }

    @Test fun aLostSongStaysTillItIsAskedForAgainAnotherIsOrItIsClosed() {
        coming.told("a", PcVoices.Way.Asked)
        coming.told("a", PcVoices.Way.Lost("no source"))
        assertEquals(SongComing.At.Lost(SongWhy.NO_ANSWER), coming.of("a"))
        assertEquals("no source", coming.lastLost)
        now = 5000
        coming.told("a", PcVoices.Way.Asked)
        assertEquals(SongComing.At.Fetched(5000), coming.of("a"))
        why = SongWhy.REFUSED
        coming.told("a", PcVoices.Way.Lost("x"))
        coming.told("b", PcVoices.Way.Asked)
        assertNull(coming.of("a"))
        coming.told("b", PcVoices.Way.Lost("x"))
        coming.close("b")
        assertNull(coming.of("b"))
    }

    @Test fun whyItDidNotCome() {
        // (as the status text of the user's PC had it, 12-24)
        val waited = "InnerTubeX: video x: none (no answer in 30 s), signed in\nANDROID_VR 1.43.32: LOGIN_REQUIRED: Sign in to confirm you're not a bot"
        val refused = "InnerTubeX: video x: none (every client refused), signed in\nANDROID_VR 1.43.32: LOGIN_REQUIRED"
        fun of(miss: String?, came: Boolean = false, signedIn: Boolean = true, over: Boolean = false) = SongWhy.of(miss, came, signedIn, over)
        assertEquals(SongWhy.NO_ANSWER, of(waited))
        assertEquals(SongWhy.NO_ANSWER, of(null))
        assertEquals(SongWhy.REFUSED, of(refused))
        assertEquals(SongWhy.SIGN_IN, of("ANDROID_VR 1.43.32: LOGIN_REQUIRED", signedIn = false))
        assertEquals(SongWhy.SIGN_IN_AGAIN, of(waited, over = true))
        assertEquals(SongWhy.UNPLAYABLE, of("ANDROID_VR 1.43.32: UNPLAYABLE: gone"))
        assertEquals(SongWhy.UNREAD, of(null, came = true))
    }
}

/** The same in the window, with a YouTube that is slow and then refuses. */
class SongNoteTest : PcWindowRig() {
    private val gate = CountDownLatch(1)

    @After fun back() { gate.countDown(); YtmStream.startOver() }

    @Test fun theWindowSaysThatASongIsComingAndWhyItDidNot() {
        YtmStream.startOver(CoreNet.madeUp { r ->
            fun json(s: String) = NetAnswer(200, emptyList(), s.toByteArray())
            if (r.url.contains("/visitor_id")) return@madeUp json("""{"responseContext":{"visitorData":"VD"}}""")
            gate.await(20, TimeUnit.SECONDS)
            json(JSONObject().put("playabilityStatus", JSONObject().put("status", "UNPLAYABLE").put("reason", "")).toString())
        }, beside = false, premium = false)
        val song = BrowseItem(type = Ytm.TYPE_SONG, id = "abcdefghijk", uri = "ytm:abcdefghijk", title = "느린 노래", subtitle = "가수")
        EventQueue.invokeAndWait { PcActions(app, {}, {}).playYtm(listOf(Ytm.ytmItem(song)), 0, null, null) }
        val before = shot("song-coming-0", 0.3f)
        assertTrue(app.google.coming.of("abcdefghijk") is SongComing.At.Fetched)
        Thread.sleep(SongComing.QUIET_MS)
        val slow = shot("song-coming", 0.8f)
        assertTrue(changed(before, slow))
        gate.countDown()
        val until = System.nanoTime() + 15_000_000_000
        while (app.google.coming.of("abcdefghijk") !is SongComing.At.Lost) { check(System.nanoTime() < until) { "not lost" }; shot("song-lost", 0.1f) }
        assertEquals(SongComing.At.Lost(SongWhy.UNPLAYABLE), app.google.coming.of("abcdefghijk"))
        val lost = shot("song-lost")
        assertFalse(app.store.value.playback.playing)
        assertTrue(changed(slow, lost))
        // (it stays: it is no passing note)
        Thread.sleep(3500)
        shot("song-lost-later", 0.3f)
        EventQueue.invokeAndWait { app.google.coming.close("abcdefghijk") }
        assertTrue(changed(lost, shot("song-note-closed", 0.5f)))
    }

    /** Something else in the strip where the note stands. */
    private fun changed(a: org.jetbrains.skia.Bitmap, b: org.jetbrains.skia.Bitmap): Boolean =
        (420..860 step 4).sumOf { x -> (560..624 step 4).count { y -> a.getColor(x, y) != b.getColor(x, y) } } > 60
}
