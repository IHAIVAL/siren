package com.oneuibook.siren.next.wear

import android.graphics.Bitmap
import android.os.Looper
import com.oneuibook.siren.next.watch.WatchAsk
import com.oneuibook.siren.next.watch.WatchLyrics
import com.oneuibook.siren.next.watch.WatchNow
import com.oneuibook.siren.next.watch.WatchOutputs
import com.oneuibook.siren.next.watch.WatchPicture
import com.oneuibook.siren.next.watch.WatchWire
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.TimeUnit

/** 워치용 토대: what the watch shows and asks, with a made-up phone. */
@RunWith(RobolectricTestRunner::class)
class WatchModelTest {
    private class Made : Phone {
        val asked = ArrayList<WatchAsk>()
        var on: ((String, ByteArray) -> Unit)? = null
        var lost: Phone.Lost? = null
        override fun listen(on: (String, ByteArray) -> Unit) { this.on = on }
        override fun unlisten() { on = null }
        override fun send(ask: WatchAsk, failed: (Phone.Lost) -> Unit) { asked += ask; lost?.let(failed) }
    }
    private val phone = Made()
    private val m = WatchModel(phone, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), android.os.SystemClock::elapsedRealtime) { Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888) }
    private val song = WatchNow("a", "A", "x", playing = false, positionMs = 1000, durationMs = 60_000, volume = 50)

    private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)
    private fun tell(n: WatchNow) = phone.on!!(WatchWire.NOW, n.copy(clock = android.os.SystemClock.elapsedRealtime()).bytes())
    private fun art(k: String) = phone.on!!(WatchWire.ART, WatchPicture(k, byteArrayOf(1)).bytes())

    @Test fun onScreenItAsksAndOffScreenNothingRuns() {
        m.show(450)
        assertEquals(listOf(WatchAsk.OPEN), phone.asked.map { it.what }); assertEquals(450, phone.asked[0].px)
        tell(song); assertEquals(WatchModel.Link.OK, m.link)
        pass(WatchWire.RENEW_MS + 1)
        assertEquals(2, phone.asked.size)
        tell(song)
        m.hide()
        assertEquals(WatchAsk.CLOSE, phone.asked.last().what); assertNull(phone.on)
        val n = phone.asked.size
        pass(3 * WatchWire.RENEW_MS)
        assertEquals(n, phone.asked.size)
    }

    @Test fun itSaysWhyThereIsNoSong() {
        phone.lost = Phone.Lost.NO_PHONE; m.show(450); assertEquals(WatchModel.Link.NO_PHONE, m.link)
        phone.lost = Phone.Lost.NO_SIREN; m.retry(); assertEquals(WatchModel.Link.NO_SIREN, m.link)
        phone.lost = null; m.retry(); assertEquals(WatchModel.Link.CONNECTING, m.link)
        pass(WatchModel.ANSWER_MS + 1); assertEquals(WatchModel.Link.NO_ANSWER, m.link)
        tell(song); assertEquals(WatchModel.Link.OK, m.link)
    }

    @Test fun aPressShowsAtOnceAndAnOlderWordDoesNotUndoIt() {
        pass(1000); m.show(450); tell(song)
        m.toggle(); assertTrue(m.now.playing); assertEquals(WatchAsk.TOGGLE, phone.asked.last().what)
        tell(song); assertTrue(m.now.playing)
        tell(song.copy(echo = phone.asked.last().at)); assertFalse(m.now.playing)
        m.like(); assertTrue(m.now.liked)
        pass(WatchModel.HOLD_MS + 1); tell(song); assertFalse(m.now.liked)
    }

    @Test fun theNextSongsPictureWaitsForItsName() {
        m.show(450); tell(song); art("a"); assertEquals("a", m.picture!!.first)
        phone.on!!(WatchWire.LYRICS, WatchLyrics("a", true, listOf(WatchLyrics.Line(0, 1, "l"))).bytes())
        art("b"); assertEquals("a", m.picture!!.first)
        tell(song.copy(key = "b")); assertEquals("b", m.picture!!.first); assertNull(m.lyrics)
    }

    @Test fun theCrownSetsTheVolumeWithoutAFlood() {
        m.show(450); tell(song); phone.asked.clear()
        repeat(10) { assertTrue(m.turn(4)); pass(10) }
        assertEquals(90, m.volume)
        pass(1000)
        val v = phone.asked.filter { it.what == WatchAsk.VOLUME }.map { it.arg }
        assertEquals(90L, v.last()); assertTrue("$v", v.size <= 3)
        tell(song.copy(volume = -1)); assertFalse(m.turn(4))
    }

    private fun list(at: String) = phone.on!!(WatchWire.OUTPUTS, WatchOutputs(listOf("local", "buds", "tv").map { WatchOutputs.Row(it, it, "SPEAKER", it == at, it != "tv") }, "").bytes())
    private fun picks() = phone.asked.filter { it.what == WatchAsk.PICK }.map { it.have }

    @Test fun aPickedDeviceTurnsUntilTheSoundIsThereOrSaysItIsNot() {
        m.show(450); tell(song); list("local"); assertNull(m.outputs)
        m.openOutputs(); assertEquals(1L, phone.asked.last().arg); list("local"); assertEquals(3, m.outputs!!.rows.size)
        m.pick("local"); m.pick("tv"); m.pick("gone"); assertTrue(picks().isEmpty())
        m.pick("buds"); m.pick("buds"); assertEquals(listOf("buds"), picks()); assertEquals("buds", m.going)
        tell(song); list("buds"); assertNull(m.going); pass(WatchModel.MOVE_MS + 1); assertNull(m.stuck)
        m.pick("local"); tell(song); pass(WatchModel.MOVE_MS + 1); assertNull(m.going); assertEquals("local", m.stuck)
        // (it got there late after all)
        list("local"); assertNull(m.stuck)
        m.closeOutputs(); assertEquals(0L, phone.asked.last().arg); list("buds"); assertEquals("local", m.outputs!!.rows.single { it.current }.key)
    }

    @Test fun theOpenListIsAskedForAgainWhenTheWatchWakes() {
        m.show(450); tell(song); m.openOutputs(); m.hide(); phone.asked.clear(); m.show(450)
        assertEquals(listOf(WatchAsk.OPEN, WatchAsk.OUTPUTS), phone.asked.map { it.what })
    }

    @Test fun theLettersSungSoFar() {
        val l = WatchLyrics.Line(0, 3000, "abcdef", "", listOf(WatchLyrics.Span(4, 1000, 2000), WatchLyrics.Span(6, 2500, 3000)))
        assertEquals(listOf(0, 0, 2, 4, 4, 6), listOf(0L, 1000L, 1500L, 2000L, 2400L, 3000L).map { sungTo(l, it) })
    }
}
