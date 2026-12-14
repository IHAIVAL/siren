package com.oneuibook.siren.next.playlist

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.RepeatMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/** A shared playlist playing its songs one at a time on their own sources (PORT_PLAN 3.2, old UnifiedPlaylist queue). */
class MixedQueueTest {
    private val s1 = Entry(UnifiedPlaylists.SRC_SPOTIFY, "sp1", "spotify:track:sp1", "One", "A", isrc = "X1", durationMs = 200_000)
    private val l2 = Entry(UnifiedPlaylists.SRC_LOCAL, "22", "content://media/22", "Two", "B")
    private val s3 = Entry(UnifiedPlaylists.SRC_SPOTIFY, "sp3", "spotify:track:sp3", "Three", "C", durationMs = 180_000)
    private val pl = UnifiedPlaylists.Playlist("p1", "Mix", tracks = listOf(s1, l2, s3))

    private inner class Fake : MixedQueue.Backend {
        val log = ArrayList<String>()
        val said = ArrayList<Int>()
        var gone = setOf<String>()
        var signedIn = true
        var localSame: Entry? = null
        var spotifySame: Entry? = null
        var pos = 0L
        var rep = RepeatMode.OFF
        var stops = 0
        var changes = 0
        /** What the router does on any play: turns the queue off (ignored while it hands a song over). */
        var router: (() -> Unit)? = null
        override fun localPlayable(e: Entry) = e.id !in gone
        override fun playLocal(e: Entry, sourceUri: String, title: String) { router?.invoke(); log += "local:${e.id}@$sourceUri/$title" }
        override fun playSpotify(uri: String, positionMs: Long) { router?.invoke(); log += if (positionMs > 0) "$uri@$positionMs" else uri }
        override fun playYtm(e: Entry, sourceUri: String, title: String) { router?.invoke(); log += "ytm:${e.id}@$sourceUri" }
        override fun loggedIn() = signedIn
        override fun findLocal(e: Entry) = localSame
        /** When set, Spotify's answer to a search waits here until the test runs it. */
        var held: ArrayList<() -> Unit>? = null
        override fun findOnSpotify(e: Entry, done: (Entry?) -> Unit) { val answer = spotifySame; held?.add { done(answer) } ?: done(answer) }
        override fun say(res: Int) { said += res }
        override fun position() = pos
        override fun seek(ms: Long) { log += "seek:$ms" }
        override fun repeat() = rep
        override fun stopped() { stops++ }
        override fun changed() { changes++ }
        /** Name-only stand-ins asked about; with [holdAsk] the answer waits here, else it is yes at once. */
        val asks = ArrayList<(Boolean) -> Unit>()
        var asked = 0
        var holdAsk = false
        override fun confirm(e: Entry, same: Entry, answer: (Boolean) -> Unit) { asked++; if (holdAsk) asks += answer else answer(true) }
        /** The queue last kept for the next start, and the songs shown paused after one. */
        var kept: MixedQueue.Saved? = null
        val shown = ArrayList<Entry>()
        override fun keep(saved: MixedQueue.Saved?) { kept = saved }
        override fun showPaused(e: Entry) { shown += e }
    }

    private var now = 10_000L
    private val b = Fake()
    private val q = MixedQueue(b, { now }, { Random(7) })
    private val runNow: (() -> Unit) -> Unit = { it() }

    @Test fun eachSongGoesToItsOwnSourceInOrder() {
        q.play(pl, 0, false)
        assertTrue(q.isActive)
        assertEquals("upl:p1", q.sourceUri)
        q.next(); q.next()
        assertEquals(listOf("spotify:track:sp1", "local:22@upl:p1/Mix", "spotify:track:sp3"), b.log)
        q.next()   // (⏭ at the end goes round, as old next did)
        assertEquals("spotify:track:sp1", b.log.last())
    }

    @Test fun aYouTubeMusicSongPlaysOnThePhoneAndSpotifysStateIsNotItsEnd() {
        val y = Entry(UnifiedPlaylists.SRC_YTM, "ABCDEFGHIJ1", "ytm:ABCDEFGHIJ1", "Y", "D")
        q.play(UnifiedPlaylists.Playlist("p2", "Mix", tracks = listOf(y, s3)), 0, false)
        assertEquals(listOf("ytm:ABCDEFGHIJ1@upl:p2"), b.log)
        // (a signed-out Spotify doesn't matter to it)
        b.signedIn = false
        now += 10_000
        q.onSpotifyState("sp3", true, 0L, 180_000L, runNow)
        assertEquals(1, b.log.size)
        assertTrue(q.onEnded())
        assertEquals(R.string.login_needed, b.said.lastOrNull())
    }

    @Test fun prevPastThreeSecondsGoesBackToTheStart() {
        q.play(pl, 1, false)
        b.pos = 5_000
        q.prev()
        assertEquals("seek:0", b.log.last())
        b.pos = 1_000
        q.prev()
        assertEquals("spotify:track:sp1", b.log.last())
    }

    @Test fun theEndOfTheListStopsWithRepeatOffAndGoesRoundWithRepeatAll() {
        q.play(pl, 2, false)
        assertTrue(q.onEnded())
        assertEquals(1, b.stops)
        b.rep = RepeatMode.ALL
        q.onEnded()
        assertEquals(0, q.index)
        b.rep = RepeatMode.ONE
        val n = b.log.size
        q.onEnded()
        assertEquals("repeat one plays the same song again", 0, q.index)
        assertEquals(n + 1, b.log.size)
    }

    @Test fun anotherPlayTurnsItOffButHandingASongOverDoesNot() {
        b.router = { q.clearActive() }
        q.play(pl, 0, false)
        assertTrue("the queue's own play does not turn it off", q.isActive)
        q.next()
        assertTrue(q.isActive)
        q.clearActive()
        assertFalse(q.isActive)
        assertFalse(q.onEnded())
    }

    @Test fun aSpotifySongEndsWhenPausedAtTheEndAfterPlaying() {
        val later = ArrayList<() -> Unit>()
        q.play(pl, 0, false)
        q.onSpotifyState("sp1", true, 0, 200_000) { later += it }
        now += 1_000
        q.onSpotifyState("sp1", true, 0, 200_000) { later += it }
        assertTrue("nothing read in the first 1.5 s, nor before it was seen playing", later.isEmpty())
        now += 1_000
        q.onSpotifyState("sp1", false, 60_000, 200_000) { later += it }
        q.onSpotifyState("sp1", true, 120_000, 200_000) { later += it }
        assertTrue("a pause in the middle is a pause", later.isEmpty())
        q.onSpotifyState("sp1", true, 199_000, 200_000) { later += it }
        assertEquals(1, later.size)
        later.single()()
        assertEquals("local:22@upl:p1/Mix", b.log.last())
    }

    @Test fun aSpotifySongEndsWhenItStartsOverOrSpotifyMovesOn() {
        q.play(pl, 0, false)
        now += 2_000
        q.onSpotifyState("sp1", false, 10_000, 200_000, runNow)
        q.onSpotifyState("sp1", false, 198_000, 200_000, runNow)
        q.onSpotifyState("sp1", false, 300, 200_000, runNow)
        assertEquals("started over by itself = the end", 1, q.index)

        q.play(pl, 2, false)
        now += 2_000
        q.onSpotifyState("sp3", false, 10_000, 180_000, runNow)
        q.onSpotifyState("other", false, 1_000, 150_000, runNow)
        assertEquals("Spotify's autoplay moved on = the end (repeat off stops)", 1, b.stops)
    }

    @Test fun withRepeatOneSpotifysOwnLoopIsLeftAlone() {
        b.rep = RepeatMode.ONE
        q.play(pl, 0, false)
        now += 2_000
        val n = b.log.size
        q.onSpotifyState("sp1", false, 10_000, 200_000, runNow)
        q.onSpotifyState("sp1", false, 198_000, 200_000, runNow)
        q.onSpotifyState("sp1", false, 300, 200_000, runNow)
        q.onSpotifyState("sp1", true, 0, 200_000, runNow)
        assertEquals(n, b.log.size)
    }

    @Test fun aFileGoneIsPlayedFromSpotifyAndSignedOutFromThePhone() {
        b.gone = setOf("22")
        b.spotifySame = s3.copy(id = "sp2", uri = "spotify:track:sp2")
        q.play(pl, 1, false)
        assertEquals("spotify:track:sp2", b.log.last())
        // (no ISRC on either: a name match, said as one; roadmap P3)
        assertEquals(R.string.upl_fallback_spotify_name, b.said.last())
        assertTrue("the player is on the stand-in", q.playing(b.spotifySame!!.trackId()))

        b.spotifySame = null
        q.jumpTo(1)
        assertEquals(R.string.upl_not_found, b.said.last())

        b.signedIn = false
        b.localSame = l2.copy(id = "99")
        q.jumpTo(0)
        assertEquals("local:99@upl:p1/Mix", b.log.last())
        assertEquals(R.string.upl_fallback_local_name, b.said.last())
        b.localSame = null
        q.jumpTo(2)
        assertEquals(R.string.login_needed, b.said.last())
    }

    @Test fun shuffleKeepsThisSongFirstAndOffGoesBackToTheListOrder() {
        val big = pl.copy(tracks = (1..20).map { Entry(UnifiedPlaylists.SRC_SPOTIFY, "t$it", "spotify:track:t$it", "T$it", "A") })
        q.play(big, 4, true)
        assertEquals("t5", q.fullQueue()[0].id)
        assertEquals(0, q.index)
        assertEquals(big.tracks.toSet(), q.fullQueue().toSet())
        assertTrue(q.fullQueue() != big.tracks)
        q.next()
        val cur = q.fullQueue()[q.index]
        q.setShuffle(false)
        assertEquals(big.tracks, q.fullQueue())
        assertEquals(cur, q.fullQueue()[q.index])
    }

    @Test fun thePlayerStateShowsThePlaylistAndTheSongsAfter() {
        q.play(pl, 0, false)
        val s = PlayerState(track = s1.toTrack())
        val o = q.overlay(s)
        assertEquals(ContextKind.PLAYLIST, o.context.kind)
        assertEquals("Mix", o.context.name)
        assertEquals("upl:p1", o.context.uri)
        assertEquals(3, o.context.count)
        assertEquals(listOf(l2.trackId(), s3.trackId()), o.upNext.map { it.id })
        assertEquals("not on the queue's song yet: unchanged", PlayerState(track = s3.toTrack()), q.overlay(PlayerState(track = s3.toTrack())))
        q.clearActive()
        assertEquals(s, q.overlay(s))
        assertNull(q.overlay(PlayerState()).track)
    }

    // ------------------------------------------------------------------ 2.5.0 P0: handing over between sources (roadmap 10 P0)

    @Test fun spotifyThenAFileThenSpotifyHandOverAtEachEnd() {
        q.play(pl, 0, false)
        now += 2_000
        q.onSpotifyState("sp1", false, 10_000, 200_000, runNow)
        // (2.10.5: the song played on to its end by the clock before the player said paused at 0)
        now += 190_000
        q.onSpotifyState("sp1", true, 0, 200_000, runNow)
        assertEquals("local:22@upl:p1/Mix", b.log.last())
        // Spotify's last word on the song before, while the file plays, is left alone
        q.onSpotifyState("sp1", true, 0, 200_000, runNow)
        assertEquals(1, q.index)
        assertTrue(q.onEnded())
        assertEquals("spotify:track:sp3", b.log.last())
        // the song before, still reported once Spotify starts this one, is not this song's end
        now += 2_000
        q.onSpotifyState("sp1", true, 0, 200_000, runNow)
        assertEquals(2, q.index)
        assertEquals(3, b.log.size)
    }

    /**
     * 2.10.5 (user 12-14 "가끔 하나는 유튜브 폴백되면서 둘이 동시에 뜸", "폴드6는 안넘어감"; self tests 23:19: the Tab, the S20
     * and the Fold each started the playlist's next song, a YouTube Music one): a pause at 0 in the middle of the song is
     * another device taking the account's playback, not its end; the next song does not start here.
     */
    @Test fun aPauseAtZeroMidSongIsAnotherDeviceTakingItNotTheEnd() {
        q.play(pl, 0, false)
        now += 2_000
        q.onSpotifyState("sp1", false, 30_000, 200_000, runNow)
        now += 20_000
        q.onSpotifyState("sp1", true, 0, 200_000, runNow)
        assertEquals(0, q.index)
        assertEquals(listOf("spotify:track:sp1"), b.log)
        // paused by the user at 120 s, a long while ago: the clock does not run on while paused
        q.onSpotifyState("sp1", false, 120_000, 200_000, runNow)
        q.onSpotifyState("sp1", true, 120_000, 200_000, runNow)
        now += 600_000
        q.onSpotifyState("sp1", true, 0, 200_000, runNow)
        assertEquals(0, q.index)
    }

    /** 2.10.5: a shared playlist handed over from another Siren starts its Spotify song at the place it was at, in the play itself. */
    @Test fun aHandedOverSpotifySongStartsAtItsPlace() {
        q.play(pl, 2, false, startMs = 42_000)
        assertEquals(listOf("spotify:track:sp3@42000"), b.log)
        // started at 42 s and played on to its end: the pause at 0 is its end (the list's last song: it stops)
        now += 2_000
        q.onSpotifyState("sp3", false, 43_000, 180_000, runNow)
        now += 140_000
        q.onSpotifyState("sp3", true, 0, 180_000, runNow)
        assertEquals(1, b.stops)
        q.jumpTo(2)
        assertEquals("played again later: from its beginning", "spotify:track:sp3", b.log.last())
    }

    @Test fun anEndSeenBeforeTheUserSkippedDoesNotSkipAgain() {
        val later = ArrayList<() -> Unit>()
        q.play(pl, 0, false)
        now += 2_000
        q.onSpotifyState("sp1", false, 10_000, 200_000) { later += it }
        q.onSpotifyState("sp1", true, 199_500, 200_000) { later += it }
        assertEquals(1, later.size)
        q.next()
        later.single()()
        assertEquals(1, q.index)
        assertEquals("local:22@upl:p1/Mix", b.log.last())
    }

    @Test fun spotifysLateAnswerForAGoneFileIsDroppedAfterAJump() {
        b.gone = setOf("22")
        b.held = ArrayList()
        b.spotifySame = s3.copy(id = "sp2", uri = "spotify:track:sp2")
        q.play(pl, 1, false)
        q.jumpTo(2)
        b.held!!.forEach { it() }
        assertEquals("spotify:track:sp3", b.log.last())
        assertFalse(b.log.contains("spotify:track:sp2"))
        assertTrue(b.said.isEmpty())
        assertTrue(q.playing(s3.trackId()))
    }

    @Test fun prevAtTheFirstSongGoesToTheLast() {
        q.play(pl, 0, false)
        b.pos = 0
        q.prev()
        assertEquals(2, q.index)
        assertEquals("spotify:track:sp3", b.log.last())
    }

    @Test fun nextAndPrevFollowTheShuffledOrderAndItsEndStops() {
        val big = pl.copy(tracks = (1..6).map { Entry(UnifiedPlaylists.SRC_SPOTIFY, "t$it", "spotify:track:t$it", "T$it", "A") })
        q.play(big, 2, true)
        val order = q.fullQueue().map { it.uri }
        q.next(); q.next()
        assertEquals(order.take(3), b.log)
        q.prev()
        assertEquals(order[1], b.log.last())
        q.jumpTo(order.size - 1)
        assertTrue(q.onEnded())
        assertEquals("repeat off: the shuffled list's end stops", 1, b.stops)
    }

    // P0 bug B (roadmap 10 P0): with a song listed twice, shuffle off went back to its first place
    @Test fun shuffleOffKeepsTheSecondPlaceOfASongListedTwice() {
        val twice = UnifiedPlaylists.Playlist("p2", "Twice", tracks = listOf(s1, l2, s3, s1))
        q.play(twice, 3, true)
        q.setShuffle(false)
        assertEquals(3, q.index)
        assertTrue(q.onEnded())
        assertEquals("the list ends there (repeat off), it does not go on from the first place", 1, b.stops)
    }

    @Test fun shuffleOnAndOffAgainKeepsTheSamePlace() {
        val twice = UnifiedPlaylists.Playlist("p2", "Twice", tracks = listOf(s1, l2, s1, s3))
        q.play(twice, 2, false)
        q.setShuffle(true)
        assertEquals(0, q.index)
        q.setShuffle(false)
        assertEquals(2, q.index)
        q.next()
        assertEquals("spotify:track:sp3", b.log.last())
    }

    @Test fun shuffleOffAfterMovingOnFindsThatSongsOwnPlace() {
        val twice = UnifiedPlaylists.Playlist("p2", "Twice", tracks = listOf(s1, l2, s3, s1))
        q.play(twice, 0, true)
        val order = q.fullQueue()
        // move to the other s1 in the shuffled order
        val other = (1 until order.size).first { order[it] == s1 }
        q.jumpTo(other)
        q.setShuffle(false)
        assertEquals(3, q.index)
    }

    // ------------------------------------------------------------------ roadmap P3: how sure a stand-in is

    @Test fun aStandInWithTheSameIsrcIsSaidAsTheSameSong() {
        val gone = l2.copy(isrc = "KRA401234567")
        b.gone = setOf(gone.id)
        b.spotifySame = s3.copy(id = "sp2", uri = "spotify:track:sp2", isrc = "kra401234567")
        q.play(pl.copy(tracks = listOf(s1, gone, s3)), 1, false)
        assertEquals("spotify:track:sp2", b.log.last())
        assertEquals(R.string.upl_fallback_spotify, b.said.last())

        b.signedIn = false
        b.localSame = l2.copy(id = "99", isrc = "USX9P1234567")
        q.jumpTo(0)
        assertEquals("another ISRC: a name match", R.string.upl_fallback_local_name, b.said.last())
    }

    @Test fun aNameOnlyStandInPlaysOnlyAfterYesAndALateAnswerIsDropped() {
        b.holdAsk = true
        b.gone = setOf("22")
        b.spotifySame = s3.copy(id = "sp2", uri = "spotify:track:sp2")
        q.play(pl, 1, false)
        assertEquals(1, b.asked)
        assertFalse("nothing plays before the answer", "spotify:track:sp2" in b.log)
        b.asks.removeAt(0)(true)
        assertEquals("spotify:track:sp2", b.log.last())
        assertEquals(R.string.upl_fallback_spotify_name, b.said.last())

        val n = b.log.size
        q.jumpTo(1)
        b.asks.removeAt(0)(false)
        assertEquals("no: nothing plays", n, b.log.size)

        q.jumpTo(1)
        q.jumpTo(2)
        assertEquals("spotify:track:sp3", b.log.last())
        b.asks.removeAt(0)(true)
        assertEquals("a yes after moving on does nothing", "spotify:track:sp3", b.log.last())

        b.signedIn = false
        b.localSame = Entry(UnifiedPlaylists.SRC_LOCAL, "77", "content://media/77", "One", "A", isrc = "x1")
        val asked = b.asked
        q.jumpTo(0)
        assertEquals("the same ISRC is not asked", asked, b.asked)
        assertEquals("local:77@upl:p1/Mix", b.log.last())
    }

    @Test fun theKeptQueueReadsBackAndBadTextIsNothing() {
        val a = MixedQueue.Saved("p1", listOf("spotify:track:a", "content://media/2", "spotify:track:a"), listOf(2, 0, 1), 1, true)
        assertEquals(a, MixedQueue.Saved.decode(a.encode()))
        assertNull(MixedQueue.Saved.decode(null))
        assertNull(MixedQueue.Saved.decode(""))
        assertNull(MixedQueue.Saved.decode("2\np1\n0\n0\n0\nspotify:track:a"))
        assertNull("an index past the queue", MixedQueue.Saved.decode("1\np1\n0\n3\n0\nspotify:track:a"))
        assertNull("a place past the list", MixedQueue.Saved.decode("1\np1\n0\n0\n4\nspotify:track:a"))
    }

    @Test fun theQueueIsKeptAtEverySongAndForgottenWhenItStops() {
        q.play(pl, 1, false)
        assertEquals(MixedQueue.Saved("p1", pl.tracks.map { it.uri }, listOf(0, 1, 2), 1, false), b.kept)
        q.next()
        assertEquals(2, b.kept!!.index)
        q.setShuffle(true)
        assertTrue(b.kept!!.shuffle)
        q.clearActive()
        assertNull(b.kept)
    }

    @Test fun afterARestartTheSameOrderComesBackAndPlaysOnlyOnPlay() {
        val big = pl.copy(tracks = (1..12).map { Entry(UnifiedPlaylists.SRC_SPOTIFY, "t$it", "spotify:track:t$it", "T$it", "A") } + l2)
        q.play(big, 3, true)
        q.next(); q.next()
        val order = q.fullQueue()
        val saved = MixedQueue.Saved.decode(b.kept!!.encode())!!

        val b2 = Fake()
        val q2 = MixedQueue(b2, { now }, { Random(99) })
        assertTrue(q2.restore(saved, big, null))
        assertTrue(q2.isActive)
        assertEquals(order, q2.fullQueue())
        assertEquals(2, q2.index)
        assertTrue(q2.shuffle)
        assertTrue("nothing plays at start", b2.log.isEmpty())
        assertEquals(listOf(order[2]), b2.shown)
        assertTrue(q2.waiting)
        assertTrue(q2.resume())
        assertEquals(order[2].uri, b2.log.single())
        assertFalse("once only", q2.resume())
        q2.setShuffle(false)
        assertEquals(big.tracks, q2.fullQueue())
    }

    @Test fun aFileThePhoneBroughtBackGoesOnInPlaceAndAnEditedListFromTheSameSong() {
        q.play(pl, 1, false)
        val saved = b.kept!!
        val b2 = Fake()
        val q2 = MixedQueue(b2, { now }, { Random(1) })
        assertTrue(q2.restore(saved, pl, l2.trackId()))
        assertFalse("the phone's player has the song: ▶ is its own", q2.waiting)
        assertFalse(q2.resume())
        assertTrue(b2.shown.isEmpty())
        assertTrue(q2.playing(l2.trackId()))

        val extra = Entry(UnifiedPlaylists.SRC_SPOTIFY, "new", "spotify:track:new", "New", "N")
        val q3 = MixedQueue(Fake(), { now }, { Random(1) })
        assertTrue(q3.restore(saved, pl.copy(tracks = listOf(extra, s1, l2, s3)), null))
        assertEquals(2, q3.index)
        assertEquals(l2, q3.fullQueue()[q3.index])

        val q4 = MixedQueue(Fake(), { now }, { Random(1) })
        assertFalse("the song is gone from the list", q4.restore(saved, pl.copy(tracks = listOf(s1, s3)), null))
        assertFalse(q4.isActive)
        assertFalse("another playlist", q4.restore(saved, pl.copy(id = "p2"), null))
    }

    /**
     * 2.5.2 review R3: the queue brought back after a restart waits for ▶; another song playing (a Connect device's
     * state, a play from outside the router) or another song shown puts it away, so ⏸ / ▶ never starts it on the phone.
     */
    @Test fun aWaitingQueueIsPutAwayWhenAnotherSongPlaysAndPlayThenDoesNotStartIt() {
        q.play(pl, 0, false)
        val saved = b.kept!!
        val b2 = Fake()
        val q2 = MixedQueue(b2, { now }, { Random(1) })
        assertTrue(q2.restore(saved, pl, null))
        q2.follow(s1.trackId(), false)
        assertTrue("its own song shown paused: still waits", q2.waiting && q2.isActive)
        val other = Entry(UnifiedPlaylists.SRC_SPOTIFY, "x", "spotify:track:x", "Other", "O").trackId()
        q2.follow(other, true)
        assertFalse("another song plays: put away", q2.isActive)
        assertFalse(q2.waiting)
        assertFalse("▶ / ⏸ is that song's", q2.resume())
        assertTrue(b2.log.isEmpty())
        assertNull("forgotten for the next start", b2.kept)

        val b3 = Fake()
        val q3 = MixedQueue(b3, { now }, { Random(1) })
        assertTrue(q3.restore(saved, pl, other))
        q3.follow(other, false)
        assertTrue("the paused song it came back over: ▶ still plays the queue", q3.waiting)
        val third = Entry(UnifiedPlaylists.SRC_SPOTIFY, "y", "spotify:track:y", "Third", "O").trackId()
        q3.follow(third, false)
        assertFalse("another song shown paused (a Connect device's): put away", q3.isActive)
        assertFalse(q3.resume())
        assertTrue(b3.log.isEmpty())
    }
}
