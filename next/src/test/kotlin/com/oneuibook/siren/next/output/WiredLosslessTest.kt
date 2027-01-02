package com.oneuibook.siren.next.output

import android.media.AudioFormat.ENCODING_PCM_16BIT
import android.media.AudioFormat.ENCODING_PCM_24BIT_PACKED
import android.media.AudioFormat.ENCODING_PCM_32BIT
import com.oneuibook.siren.next.output.SignalFacts.Offer
import com.oneuibook.siren.next.output.SignalFacts.Opened
import com.oneuibook.siren.next.output.WiredLossless.State
import com.oneuibook.siren.next.output.WiredLossless.Want
import com.oneuibook.siren.next.output.WiredLossless.Why
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

/** docs/WIRED_LOSSLESS_PLAN.md 13.3: when 유선 무손실 acts, what it asks for, and when the badge may be shown. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WiredLosslessTest {
    @After fun end() = FakeWired.end()

    /** What was handed to the asking thread is done. */
    private fun done() = repeat(3) { HardwareOut.io.submit {}.get(5, TimeUnit.SECONDS) }
    private val now get() = WiredLossless.state.value
    private fun ask(hz: Int = 44_100, routed: Int = 7, wired: Boolean = true) = HardwareOut.Ask(1, hz, 5, routed = routed, wired = wired)

    @Test fun theSongsOwnRateInTheWidestContainer() {
        val all = FakeWired.RHODIUM
        assertEquals(Offer(44_100, ENCODING_PCM_32BIT, 2, false), WiredLossless.pick(44_100, all))
        assertEquals(Offer(96_000, ENCODING_PCM_32BIT, 2, false), WiredLossless.pick(96_000, all))
        assertEquals("24 where there is no 32", ENCODING_PCM_24BIT_PACKED, WiredLossless.pick(48_000, all.filter { it.encoding != ENCODING_PCM_32BIT })?.encoding)
        assertEquals(ENCODING_PCM_16BIT, WiredLossless.pick(48_000, all.filter { it.encoding == ENCODING_PCM_16BIT })?.encoding)
        assertNull("never another rate", WiredLossless.pick(88_200, all))
        assertNull("two channels only", WiredLossless.pick(44_100, listOf(Offer(44_100, ENCODING_PCM_32BIT, 8, false))))
        assertNull("bit-perfect is another mode's", WiredLossless.pick(44_100, listOf(Offer(44_100, ENCODING_PCM_16BIT, 2, true))))
        assertNull("a format without a name here", WiredLossless.pick(44_100, listOf(Offer(44_100, 13, 2, false))))
        assertNull(WiredLossless.pick(44_100, emptyList()))
    }

    @Test fun itActsOnlyWithAllOfIt() {
        val o = Offer(44_100, ENCODING_PCM_32BIT, 2, false)
        assertNull(WiredLossless.why(android14 = true, own = true, usb = true, offer = o, failed = false))
        assertEquals(Why.OLD, WiredLossless.why(false, true, true, o, false))
        assertEquals(Why.SONG, WiredLossless.why(true, false, true, o, false))
        assertEquals(Why.OUTPUT, WiredLossless.why(true, true, false, null, false))
        assertEquals(Why.RATE, WiredLossless.why(true, true, true, null, false))
        assertEquals(Why.FAILED, WiredLossless.why(true, true, true, o, true))
    }

    @Test fun theBadgeNeedsEveryPartMeasured() {
        val cd = Quality("FLAC", 0, 16, 44.1f)
        val good = State(on = true, usb = true, acting = true, want = Want(7, Offer(44_100, ENCODING_PCM_32BIT, 2, false)), opened = Opened(44_100, ENCODING_PCM_32BIT, 2, 7), there = true, plain = true)
        assertTrue(WiredLossless.badge(good, cd))
        assertFalse("it does not act", WiredLossless.badge(good.copy(acting = false), cd))
        assertFalse("nothing was asked for", WiredLossless.badge(good.copy(want = null), cd))
        assertFalse("not measured", WiredLossless.badge(good.copy(opened = null), cd))
        assertFalse("another rate", WiredLossless.badge(good.copy(opened = Opened(384_000, ENCODING_PCM_32BIT, 2, 7)), cd))
        assertFalse("goes elsewhere", WiredLossless.badge(good.copy(there = false), cd))
        assertFalse("Siren changed it", WiredLossless.badge(good.copy(plain = false), cd))
        assertFalse("another app's output", WiredLossless.badge(good.copy(taken = true), cd))
        assertFalse("a lossy file", WiredLossless.badge(good, Quality("MP3", 320, 0, 44.1f)))
        assertFalse("not known what it is", WiredLossless.badge(good, null))
        assertFalse("the song after it, at another rate", WiredLossless.badge(good, Quality("FLAC", 0, 24, 96f)))
        // the bits: all of the song's, of which nothing holds more than 24
        fun opened(encoding: Int) = good.copy(opened = Opened(44_100, encoding, 2, 7))
        assertTrue(WiredLossless.badge(opened(ENCODING_PCM_16BIT), cd))
        assertFalse(WiredLossless.badge(opened(ENCODING_PCM_16BIT), Quality("FLAC", 0, 24, 44.1f)))
        assertTrue(WiredLossless.badge(opened(ENCODING_PCM_24BIT_PACKED), Quality("PCM", 0, 32, 44.1f)))
        assertFalse("a file that does not say its bits", WiredLossless.badge(opened(ENCODING_PCM_16BIT), Quality("ALAC", 0, 0, 44.1f)))
        assertFalse("a format it has no name for", WiredLossless.badge(opened(0), cd))
    }

    @Test fun onlyTheUsersOwnSongsHere() {
        fun s(source: Source, out: OutputDevice = OutputDevice.THIS_PHONE) = PlayerState(track = Track(TrackId.of(source, "a"), "a", "b"), output = out)
        assertTrue(WiredLossless.own(s(Source.LOCAL)))
        for (x in listOf(Source.SPOTIFY, Source.YTM)) assertFalse("$x", WiredLossless.own(s(x)))
        assertFalse("the remote of another device", WiredLossless.own(s(Source.LOCAL, OutputDevice("tab", "Tab", OutputDevice.Kind.SIREN))))
        assertFalse(WiredLossless.own(PlayerState()))
    }

    /** docs/SOLOIST_PHONE_SIREN_PLAN.md 4.5: with nothing coming through the pipe Spotify's songs are the web player's; see [com.oneuibook.siren.next.local.PipeVoiceTest]. */
    @Test fun spotifysLosslessSoundGetsTheBadgeByWhatSpotifySaysOfIt() {
        val good = State(on = true, usb = true, acting = true, want = Want(7, Offer(44_100, ENCODING_PCM_32BIT, 2, false)), opened = Opened(44_100, ENCODING_PCM_32BIT, 2, 7), there = true, plain = true)
        assertTrue(WiredLossless.badge(good, Quality("FLAC", 0, 24, 44.1f)))
        assertTrue(WiredLossless.badge(good, Quality("FLAC", 0, 16, 44.1f)))
        assertFalse("a song without it", WiredLossless.badge(good, Quality("OGG", 320, 0, 44.1f)))
        assertFalse("the web player's", WiredLossless.badge(good, Quality.SPOTIFY_WEB))
        assertFalse("16 bits do not hold it", WiredLossless.badge(good.copy(opened = Opened(44_100, ENCODING_PCM_16BIT, 2, 7)), Quality("FLAC", 0, 24, 44.1f)))
        assertFalse("evened out by Spotify", WiredLossless.badge(good.copy(evened = true), Quality("FLAC", 0, 24, 44.1f), spotifys = true))
        assertTrue("the user's own are not touched by that", WiredLossless.badge(good.copy(evened = true), Quality("FLAC", 0, 24, 44.1f)))
        WiredLossless.spotify(true)
        assertTrue(now.spotify)
        FakeWired.start(FakeWired())
        assertFalse("said anew when the app starts", now.spotify)
    }

    @Test fun theSwitchIsOffAtFirstAndThenNothingIsAsked() {
        val p = FakeWired()
        FakeWired.prefs.edit().clear().commit()
        WiredLossless.start(p, FakeWired.prefs, { true }, {})
        done()
        assertNull(WiredLossless.wanted(true, 44_100))
        assertFalse(WiredLossless.take(null))
        assertEquals(State(), now)
        assertEquals("$p", emptyList<String>(), p.log)
    }

    @Test fun whatWasLeftByASirenThatWasEndedIsTakenBack() {
        val p = FakeWired().apply { held = FakeWired.RHODIUM[2] }
        FakeWired.start(p, on = false)
        done()
        assertNull(p.held)
        assertEquals(listOf("clear"), p.log.toList())
    }

    @Test fun askedForOnceAndTakenBack() {
        var told = 0
        val p = FakeWired()
        FakeWired.start(p) { told++ }
        done()
        assertTrue("a USB device is there", now.usb && WiredLossless.near)
        val w = WiredLossless.wanted(true, 44_100)!!
        assertFalse("not as it is", WiredLossless.settled(w))
        assertTrue(WiredLossless.take(w))
        assertTrue(WiredLossless.acting && now.acting && WiredLossless.settled(w))
        assertEquals("the player's rules changed", 1, told)
        assertTrue("the same again is not asked for", WiredLossless.take(w))
        assertEquals(listOf("choose 44100"), p.log.toList())
        assertEquals("nor told", 1, told)
        // a song at another rate
        val next = WiredLossless.wanted(true, 96_000)!!
        assertFalse(WiredLossless.settled(next))
        assertTrue(WiredLossless.take(next))
        assertEquals(listOf("choose 44100", "choose 96000"), p.log.toList())
        // a rate that is not offered: as ever, and Android's own again
        assertNull(WiredLossless.wanted(true, 88_200))
        assertEquals(Why.RATE, now.why)
        assertFalse(WiredLossless.take(null))
        assertNull(p.held)
        assertFalse(WiredLossless.acting)
        assertEquals(2, told)
        assertTrue("just after it a pulled plug still pauses", WiredLossless.pausesUnplugged)
    }

    @Test fun aRefusalIsOrdinaryPlaybackAndNotAskedAgain() {
        val p = FakeWired().apply { takes = false }
        FakeWired.start(p)
        val w = WiredLossless.wanted(true, 44_100)!!
        assertFalse(WiredLossless.take(w))
        assertFalse(WiredLossless.acting)
        assertEquals(Why.FAILED, now.why)
        assertEquals(WiredLossless.Failed(w, null), now.failed)
        val asked = p.log.size
        assertNull(WiredLossless.wanted(true, 44_100))
        assertEquals("the page still says what was asked", w, now.want)
        assertEquals(asked, p.log.size)
        assertEquals("another rate may do", 48_000, WiredLossless.wanted(true, 48_000)?.offer?.hz)
        assertNull("and says nothing of the one that failed", now.failed)
        // the switch touched anew asks again
        WiredLossless.set(false); WiredLossless.set(true)
        assertEquals(w, WiredLossless.wanted(true, 44_100))
    }

    @Test fun anotherRateThanAskedIsAFailureWhenSeenTwice() {
        val p = FakeWired()
        FakeWired.start(p)
        val w = WiredLossless.wanted(true, 44_100)!!
        WiredLossless.take(w)
        val wrong = Opened(384_000, ENCODING_PCM_32BIT, 2, 7)
        WiredLossless.measured(ask(), wrong)
        assertTrue("the output may be the one before still", WiredLossless.wanted(true, 44_100) == w)
        WiredLossless.measured(ask(), Opened(44_100, ENCODING_PCM_32BIT, 2, 7))
        assertEquals(44_100, now.opened?.hz)
        WiredLossless.measured(ask(), wrong)
        assertEquals("once again only once", w, WiredLossless.wanted(true, 44_100))
        WiredLossless.measured(ask(), wrong)
        assertNull(WiredLossless.wanted(true, 44_100))
        assertEquals(WiredLossless.Failed(w, wrong), now.failed)
        WiredLossless.take(null)
        assertEquals("the page still says it", WiredLossless.Failed(w, wrong), now.failed)
        assertNull(p.held)
    }

    @Test fun whatIsMeasuredElsewhereOrNotAtAllFailsNothing() {
        FakeWired.start(FakeWired())
        val w = WiredLossless.wanted(true, 44_100)!!
        WiredLossless.take(w)
        repeat(4) { WiredLossless.measured(ask(routed = 2), Opened(48_000, ENCODING_PCM_16BIT, 2, 2)); assertFalse(now.there) }
        repeat(4) { WiredLossless.measured(ask(), null); assertNull(now.opened) }
        WiredLossless.measured(ask(wired = false), Opened(48_000, ENCODING_PCM_16BIT, 2, 7))
        assertNull("a track of before", now.opened)
        assertEquals(w, WiredLossless.wanted(true, 44_100))
        assertFalse("and no badge without a figure", WiredLossless.badge(now.copy(plain = true), Quality("FLAC", 0, 16, 44.1f)))
    }

    @Test fun anotherAppsChoiceStandsUntilTheNextSong() {
        val p = FakeWired()
        FakeWired.start(p)
        done()
        val w = WiredLossless.wanted(true, 44_100)!!
        WiredLossless.take(w)
        p.another(Offer(48_000, ENCODING_PCM_16BIT, 2, false))
        done()
        assertTrue(now.taken)
        assertTrue("the song goes on as it is", WiredLossless.settled(w))
        assertEquals(listOf("choose 44100"), p.log.toList())
        assertTrue("the next song asks", WiredLossless.next())
        assertFalse(WiredLossless.settled(w))
        WiredLossless.take(w)
        assertEquals(44_100, p.held?.hz)
        assertFalse(now.taken)
        // its own change is no other app's
        p.another(w.offer)
        done()
        assertFalse(now.taken)
    }

    @Test fun theUnplugAndTheSwitchTakeItBack() {
        val p = FakeWired()
        FakeWired.start(p)
        done()
        WiredLossless.take(WiredLossless.wanted(true, 44_100))
        p.usb = null
        p.moved()
        done()
        assertFalse(now.usb || WiredLossless.near)
        assertNull(WiredLossless.wanted(true, 44_100))
        assertEquals(Why.OUTPUT, now.why)
        p.usb = 7
        p.moved()
        done()
        assertTrue(now.usb)
        WiredLossless.set(false)
        done()
        assertFalse(now.on || now.usb)
        assertFalse(FakeWired.prefs.getBoolean(WiredLossless.PREF, true))
        assertNull(WiredLossless.wanted(true, 44_100))
    }

    @Test fun beforeAndroid14ItSaysSo() {
        FakeWired.start(null)
        assertNull(WiredLossless.wanted(true, 44_100))
        assertEquals(Why.OLD, now.why)
        assertFalse(WiredLossless.take(null))
    }
}
