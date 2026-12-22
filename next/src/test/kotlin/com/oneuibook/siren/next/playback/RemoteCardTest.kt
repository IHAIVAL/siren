package com.oneuibook.siren.next.playback

import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** User 12-23 "리모컨 띄우면 위에 알림 안오나? 나우바랑": when the remote's card is there, what it says and what it asks. */
class RemoteCardTest {
    private var now = 1_000_000L
    private var on = true
    private var free = true
    private val covers = HashSet<TrackId>()
    private val timers = ArrayList<Pair<Long, Runnable>>()
    private val drawn = ArrayList<RemoteCard.Card?>()
    private val asks = ArrayList<Long>()
    private val card = RemoteCard({ on }, { now }, { ms, r -> timers += now + ms to r }, { r -> timers.removeAll { it.second === r } },
        { it in covers }, { free }, { asks += now }, object : RemoteCard.Face {
            override fun show(c: RemoteCard.Card) { drawn += c }
            override fun hide() { drawn += null }
        })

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
    private fun song(id: String, ms: Long = 200_000) = Track(TrackId("spotify:$id"), "Song $id", "Artist", "Album", ms).also { covers += it.id }
    private fun state(t: Track = song("a"), out: OutputDevice = tab, playing: Boolean = true, at: Long = 0) =
        PlayerState(track = t, output = out, playback = Playback(playing, at, now, 1f, t.durationMs))
    private fun follow(s: PlayerState, barred: Boolean = false, told: Boolean = s.output.kind == OutputDevice.Kind.SIREN) = card.follow(s, barred, told)

    @Test fun aDeviceFoundPlayingGetsOneAndThisPhonesOwnSoundOrASessionNone() {
        follow(state(at = 5_000))
        val c = card.shown!!
        assertEquals("Song a", c.title); assertEquals("Tab S10+", c.device); assertTrue(c.playing)
        assertEquals(now - 5_000, c.startedAt)
        // the media session's own notification is there: never two
        follow(state(), barred = true)
        assertNull(card.shown); assertNull(drawn.last())
        follow(state())
        assertNotNull(card.shown)
        follow(state(out = OutputDevice.THIS_PHONE))
        assertNull(card.shown)
        assertTrue("nothing waits", timers.isEmpty())
    }

    @Test fun switchedOffThereIsNone() {
        follow(state())
        on = false
        card.look()
        assertNull(card.shown)
        on = true
        card.look()
        assertNotNull(card.shown)
    }

    @Test fun aDeviceFoundPausedGetsNoneAndAPauseKeepsItTenMinutes() {
        follow(state(playing = false))
        assertNull(card.shown)
        follow(state())
        follow(state(playing = false, at = 30_000))
        assertFalse(card.shown!!.playing)
        pass(RemoteCard.PAUSED_MS - 1_000)
        assertNotNull(card.shown)
        pass(1_000)
        assertNull(card.shown)
        // it plays on there: back
        follow(state(at = 30_000))
        assertNotNull(card.shown)
    }

    @Test fun drawnOnlyWhenSomethingChanged() {
        follow(state())
        repeat(20) { now += 10_000; follow(state(at = (it + 1) * 10_000L)) }   // (another Siren says where it is every 10 s)
        assertEquals(1, drawn.size)
        follow(state(at = 50_000))
        assertEquals("a seek", 2, drawn.size)
    }

    @Test fun aNewSongWaitsAMomentForItsCover() {
        follow(state(out = siren))
        val b = song("b"); covers -= b.id
        follow(state(b, siren))
        assertEquals("a", card.shown!!.id.local)
        covers += b.id
        card.look()
        assertEquals("b", card.shown!!.id.local); assertTrue(card.shown!!.cover)
        val c = song("c"); covers -= c.id
        follow(state(c, siren))
        pass(RemoteCard.COVER_MS)
        assertEquals("no cover comes: the song all the same", "c", card.shown!!.id.local)
    }

    @Test fun aConnectDeviceIsAskedOnceAsItsSongEnds() {
        follow(state())
        card.app(false)
        pass(200_000 + RemoteCard.ASK_MARGIN_MS - 1)
        assertTrue(asks.isEmpty())
        pass(1)
        assertEquals(1, asks.size)
        follow(state(song("b", 180_000), at = 2_000))
        assertEquals("b", card.shown!!.id.local)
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
        assertNull("nothing left over", card.shown)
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
        assertTrue(asks.isEmpty()); assertNotNull(card.shown)
        card.screen(true)
        assertEquals("one look, as the screen comes on", 1, asks.size)
        card.screen(false)
        follow(state())
        pass(RemoteCard.UNSEEN_MS + 200_000)
        assertNull(card.shown); assertEquals(1, asks.size)
        // another Siren tells by itself
        follow(state(out = siren))
        card.screen(true)
        pass(60 * 60_000L)
        assertEquals(1, asks.size); assertNotNull(card.shown)
        // Spotify asked for fewer requests
        free = false
        follow(state())
        pass(200_000 + RemoteCard.STALE_MS)
        assertEquals(1, asks.size); assertNull(card.shown)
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

    @Test fun swipedAwayItStaysAwayForThatDevice() {
        follow(state())
        card.dismiss()
        assertNull(card.shown)
        follow(state(song("b")))
        assertNull(card.shown)
        follow(state(song("b"), siren))
        assertNotNull(card.shown)
        card.dismiss()
        follow(state(out = OutputDevice.THIS_PHONE))
        follow(state(out = siren))
        assertNotNull("played here in between: a new time", card.shown)
    }
}
