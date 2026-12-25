package com.oneuibook.siren.next.playback

import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** User 12-23 "리모컨 띄우면 위에 알림 안오나? 나우바랑", 12-25 "위에게 나오고": how long a found remote is live, and what is asked for it. */
class RemoteCardTest {
    private var now = 1_000_000L
    private var on = true
    private var free = true
    private val timers = ArrayList<Pair<Long, Runnable>>()
    private var told = 0
    private val asks = ArrayList<Long>()
    private val card = RemoteCard({ on }, { now }, { ms, r -> timers += now + ms to r }, { r -> timers.removeAll { it.second === r } },
        { free }, { asks += now }, { told++ })

    private fun pass(ms: Long) {
        val until = now + ms
        while (true) {
            val t = timers.filter { it.first <= until }.minByOrNull { it.first } ?: break
            timers.remove(t); now = maxOf(now, t.first); t.second.run()
        }
        now = until
    }

    private val tab = OutputDevice("tab", "Tab S10+", OutputDevice.Kind.CONNECT, "tablet")
    private val siren = OutputDevice("s1", "RogAlly", OutputDevice.Kind.SIREN, "PC")
    private fun song(id: String, ms: Long = 200_000) = Track(TrackId("spotify:$id"), "Song $id", "Artist", "Album", ms)
    private fun state(t: Track = song("a"), out: OutputDevice = tab, playing: Boolean = true, at: Long = 0) =
        PlayerState(track = t, output = out, playback = Playback(playing, at, now, 1f, t.durationMs))
    private fun follow(s: PlayerState, barred: Boolean = false, told: Boolean = s.output.kind == OutputDevice.Kind.SIREN) = card.follow(s, barred, told)

    @Test fun aDeviceFoundPlayingGetsOneAndThisPhonesOwnSoundOrASessionNone() {
        follow(state(at = 5_000))
        assertTrue(card.live); assertEquals("said once", 1, told)
        // the next song is no news of it
        follow(state(song("b")))
        assertTrue(card.live); assertEquals(1, told)
        // the session is this phone's own
        follow(state(), barred = true)
        assertFalse(card.live); assertEquals(2, told)
        follow(state())
        assertTrue(card.live)
        follow(state(out = OutputDevice.THIS_PHONE))
        assertFalse(card.live)
        assertTrue("nothing waits", timers.isEmpty())
    }

    @Test fun switchedOffThereIsNone() {
        follow(state())
        on = false
        card.look()
        assertFalse(card.live)
        on = true
        card.look()
        assertTrue(card.live)
    }

    @Test fun aDeviceFoundPausedGetsNoneAndAPauseKeepsItTenMinutes() {
        follow(state(playing = false))
        assertFalse(card.live)
        follow(state())
        follow(state(playing = false, at = 30_000))
        assertTrue(card.live)
        pass(RemoteCard.PAUSED_MS - 1_000)
        assertTrue(card.live); assertEquals(1, told)
        // (no news from there: its own time is over, and the app hears of it)
        pass(1_000)
        assertFalse(card.live); assertEquals(2, told)
        // it plays on there: back
        follow(state(at = 30_000))
        assertTrue(card.live)
    }

    @Test fun aConnectDeviceIsAskedOnceAsItsSongEnds() {
        follow(state())
        card.app(false)
        pass(200_000 + RemoteCard.ASK_MARGIN_MS - 1)
        assertTrue(asks.isEmpty())
        pass(1)
        assertEquals(1, asks.size)
        follow(state(song("b", 180_000), at = 2_000))
        assertTrue(card.live)
        pass(178_000)
        assertEquals("not before its end", 1, asks.size)
        pass(RemoteCard.ASK_MARGIN_MS)
        assertEquals(2, asks.size)
    }

    @Test fun noAnswerIsNotAskedAgainAndTheCardGoes() {
        follow(state())
        card.app(false)
        pass(200_000 + RemoteCard.STALE_MS)
        assertEquals(1, asks.size)
        assertFalse("nothing left over", card.live)
        pass(3 * 60 * 60_000L)
        assertEquals(1, asks.size)
    }

    @Test fun nothingIsAskedOnScreenWithTheScreenOffWhenToldOrBackedOff() {
        // the app on screen: the activity's own poll
        follow(state())
        pass(205_000)
        assertTrue(asks.isEmpty())
        // the phone's screen off: nothing, and the card is kept for the next look at it, not for ever
        card.screen(false); card.app(false)
        follow(state())
        pass(20 * 60_000L)
        assertTrue(asks.isEmpty()); assertTrue(card.live)
        card.screen(true)
        assertEquals("one look, as the screen comes on", 1, asks.size)
        card.screen(false)
        follow(state())
        pass(RemoteCard.UNSEEN_MS + 200_000)
        assertFalse(card.live); assertEquals(1, asks.size)
        // another Siren tells by itself
        follow(state(out = siren))
        card.screen(true)
        pass(60 * 60_000L)
        assertEquals(1, asks.size); assertTrue(card.live)
        // Spotify asked for fewer requests
        free = false
        follow(state())
        pass(200_000 + RemoteCard.STALE_MS)
        assertEquals(1, asks.size); assertFalse(card.live)
    }

    @Test fun twoQuestionsAreNeverClose() {
        follow(state(at = 199_000))
        card.app(false)
        pass(10_000)
        assertEquals(1, asks.size)
        // the answer still names the song's last second
        follow(state(at = 199_500))
        pass(20_000)
        assertEquals(1, asks.size)
        pass(20_000)
        assertEquals(2, asks.size)
        assertTrue(asks[1] - asks[0] >= RemoteCard.ASK_GAP_MS)
    }

    /** The app looks again as it hears of a change ([SirenApp.gate]): the same answer, nothing asked twice, no second timer. */
    @Test fun lookedAtAgainFromItsOwnNews() {
        val seen = ArrayList<Boolean>()
        lateinit var c: RemoteCard
        c = RemoteCard({ on }, { now }, { ms, r -> timers += now + ms to r }, { r -> timers.removeAll { it.second === r } }, { free }, { asks += now }, { seen += c.live; c.look() })
        c.app(false)
        c.follow(state(), barred = false, told = false)
        assertEquals(1, timers.size)
        pass(200_000 + RemoteCard.STALE_MS)
        assertEquals(listOf(true, false), seen); assertEquals(1, asks.size); assertTrue(timers.isEmpty())
    }
}
