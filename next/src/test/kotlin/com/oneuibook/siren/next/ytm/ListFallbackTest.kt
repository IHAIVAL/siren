package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.ytm.ListFallback.Act
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 폴백 모드 inside a Spotify list. The list is the playlist of the user's recordings (12-12 and 12-13, "JOJO's Bizarre
 * Adventure"): SPIN, 死ぬか生きるか, Dance with STEEL BALL RUN, Theme of Stone Ocean, il vento d'oro, BLOODY STREAM,
 * Heaven's falling down, STONE OCEAN, Distant Dreamer.
 */
class ListFallbackTest {
    private val titles = listOf("SPIN", "死ぬか生きるか", "Dance with STEEL BALL RUN", "Theme of Stone Ocean", "il vento d'oro", "BLOODY STREAM",
        "Heaven's falling down", "STONE OCEAN", "Distant Dreamer")
    private val uris = titles.indices.map { "spotify:track:jojo$it" }
    private val ctx = "spotify:playlist:jojo"
    private var now = 0L
    private val names: (String) -> YtmFallback.Want? = { u -> uris.indexOf(u).takeIf { it >= 0 }?.let { YtmFallback.Want(u, titles[it], "Artist $it", DUR) } }
    private fun list() = ListFallback({ now }, names)

    /** Spotify names the [i]-th song on this phone. */
    private fun ListFallback.on(i: Int, heard: Long = 0, pos: Long = heard, playing: Boolean = true, shuffle: Boolean = false) =
        this@ListFallbackTest.uris.let { all -> spotify(all[i], titles[i], "Artist $i", playing, pos, DUR, heard, shuffle, false, ctx, all.drop(i + 1)) }

    /** The [i]-th song plays on Spotify for a while. */
    private fun ListFallback.plays(i: Int) { assertNull(on(i)); now += 2000; assertNull(on(i, heard = 2000)); now += 28_000; assertNull(on(i, heard = 30_000)) }

    /**
     * User 12-13 "풀백 안하고 스킵됨" (recording 09:48): Theme of Stone Ocean played, ⏭, and Spotify showed Heaven's falling
     * down at once: il vento d'oro and BLOODY STREAM were never shown, and neither went to YouTube Music.
     */
    @Test fun aSkipThatLandsPastSongsPlaysTheFirstOfThemFromYouTubeMusicAndGoesOnInOrder() {
        val lf = list()
        lf.asked(ctx, uris, 3)
        lf.plays(3)
        lf.moved(1)
        now += 600
        assertEquals("il vento d'oro stands in; Spotify, on another song by itself, lets go", Act.StandIn(4, 1, parked = true), lf.on(6))
        lf.standingIn(4)
        assertEquals(4, lf.standIn)
        // (its end, or ⏭: BLOODY STREAM was passed over too, so it stands in without asking Spotify again)
        assertEquals(Act.StandIn(5, 1), lf.from(4, 1, repeatAll = false))
        lf.standingIn(5)
        // (then the list is Spotify's again, from the song it had gone to)
        assertEquals(Act.Spotify(6, 1), lf.from(5, 1, repeatAll = false))
        assertTrue(lf.cant(uris[4]) && lf.cant(uris[5]))
        assertFalse(lf.cant(uris[6]))
    }

    /** The same at a song's own end: the next song is passed over and the one after it starts. */
    @Test fun aSongsEndThatLandsPastTheNextSongPlaysItFromYouTubeMusic() {
        val lf = list()
        lf.asked(ctx, uris, 3)
        lf.plays(3)
        now += DUR - 32_000
        assertNull(lf.on(3, heard = DUR - 2000))
        now += 2500
        assertEquals(Act.StandIn(4, 1, parked = true), lf.on(6))
    }

    /** The recording's second half: ⏮ from Heaven's falling down landed on Theme of Stone Ocean. */
    @Test fun aSkipBackThatLandsPastSongsPlaysTheOneBeforeAndGoesOnBackwards() {
        val lf = list()
        lf.asked(ctx, uris, 6)
        assertNull(lf.on(6)); now += 2000; assertNull(lf.on(6, heard = 2000))
        lf.moved(-1)
        now += 600
        assertEquals("BLOODY STREAM, the song before", Act.StandIn(5, -1, parked = true), lf.on(3))
        lf.standingIn(5)
        assertEquals("⏮ again: il vento d'oro, known not to play", Act.StandIn(4, -1), lf.from(5, -1, repeatAll = false))
        assertEquals("⏭ instead: Heaven's falling down on Spotify", Act.Spotify(6, 1), lf.from(5, 1, repeatAll = false))
        lf.standingIn(4)
        assertEquals(Act.Spotify(3, -1), lf.from(4, -1, repeatAll = false))
    }

    /**
     * User 12-13 "곡 누르면 정식곡 안나오고 다른거 나옴" (recording 09:50: BLOODY STREAM tapped, "JoJo Sonochino Kioku"
     * played): the tapped song is the one that stands in, never a later one; when YouTube Music has it neither, nothing
     * else plays in its place.
     */
    @Test fun aTappedSongSpotifyRefusesIsTheOneLookedUpAndNothingElsePlaysInItsPlace() {
        val lf = list()
        lf.asked(ctx, uris, 2)
        lf.plays(2)
        lf.asked(ctx, uris, 5)
        now += 800
        val act = lf.refused()
        assertEquals(Act.StandIn(5, 0, parked = false), act)
        assertNull("one problem, one stand-in", lf.refused())
        assertNull("not on YouTube Music either: things stay as they are", lf.notFound(act!!, repeatAll = false))
        // (found: its end goes on with the list's next song, on Spotify)
        lf.standingIn(5)
        assertEquals(Act.Spotify(6, 1), lf.from(5, 1, repeatAll = false))
    }

    /** Spotify may also start another song of the list instead of the tapped one, without a word. */
    @Test fun aTappedSongSpotifyAnswersWithAnotherSongStandsIn() {
        val lf = list()
        lf.asked(ctx, uris, 2)
        lf.plays(2)
        lf.asked(ctx, uris, 4)
        now += 300
        assertNull("the song before the tap still shows: nothing yet", lf.on(2, heard = 30_000))
        now += 700
        val act = lf.on(6)
        assertEquals(Act.StandIn(4, 0, parked = true), act)
        assertTrue("the one between was passed over too", lf.cant(uris[5]))
        // (on neither: the list goes on as Spotify itself did, through the other passed-over song)
        assertEquals(Act.StandIn(5, 1), lf.notFound(act!!, repeatAll = false))
    }

    /** A late problem of a play whose song already plays starts nothing (b97). */
    @Test fun aProblemAfterTheAskedSongPlaysIsNotARefusal() {
        val lf = list()
        lf.asked(ctx, uris, 3)
        lf.plays(3)
        assertNull(lf.refused())
        // (nor one that comes long after the ask)
        lf.asked(ctx, uris, 5)
        now += ListFallback.ASK_MS + 1
        assertNull(lf.refused())
    }

    /**
     * User 12-13 "플리에서 풀백곡 누르면 다음재생이 플리가 아님": the list and its place stay; the songs after the stand-in are
     * the playlist's own.
     */
    @Test fun whileAStandInPlaysTheListIsStillThePlaylist() {
        val lf = list()
        lf.asked(ctx, uris, 5)
        lf.refused()
        lf.standingIn(5)
        assertEquals(ctx, lf.contextUri)
        assertEquals(uris.drop(6), lf.after(5))
        // (a row of 이어서 재생 tapped: that song, from Spotify)
        assertEquals(Act.Spotify(7, 1), lf.at(7, 1))
        // (the list's end: over with repeat off, back to its first song with repeat all)
        assertNull(lf.from(uris.size - 1, 1, repeatAll = false))
        assertEquals(Act.Spotify(0, 1), lf.from(uris.size - 1, 1, repeatAll = true))
        assertNull("⏮ at the first song", lf.from(0, -1, repeatAll = true))
    }

    /**
     * User 12-12 "넘기기 했을때 폴백이 안되고 걍 건너뛰어버림" (recording: ⏭ from SPIN onto 死ぬか生きるか; Spotify showed it at
     * 0:00 for ~3 s and passed over it by itself): that song stands in, and only that one.
     */
    @Test fun aSongSpotifyShowsAndLeavesWithoutPlayingStandsIn() {
        val lf = list()
        lf.asked(ctx, uris, 0)
        lf.plays(0)
        lf.moved(1)
        now += 500
        assertNull(lf.on(1))
        now += 1000
        assertNull(lf.on(1))
        now += 2000
        assertEquals(Act.StandIn(1, 1, parked = true), lf.on(2))
        lf.standingIn(1)
        assertEquals("the song Spotify went on to is asked of Spotify after it", Act.Spotify(2, 1), lf.from(1, 1, repeatAll = false))
    }

    @Test fun theUsersOwnSkipsAndSongsThatPlayedAreLeftAlone() {
        val lf = list()
        lf.asked(ctx, uris, 1)
        assertNull(lf.on(1))
        // ⏭ twice, quickly: both changes are the user's, each onto the next song
        lf.moved(1); now += 300; assertNull(lf.on(2))
        lf.moved(1); now += 300; assertNull(lf.on(3))
        // a song that played goes on to the next at its end
        now += 1000; assertNull(lf.on(3, heard = 1500))
        now += DUR; assertNull(lf.on(3, heard = DUR - 500))
        now += 1000; assertNull(lf.on(4))
        // paused at its start: never a stand-in, however long
        val p = list()
        p.asked(ctx, uris, 1)
        assertNull(p.on(1, playing = false))
        now += 60_000
        assertNull(p.on(1, playing = false))
        now += 1000
        assertNull(p.on(2))
    }

    /** A jump the app did not make (another device's remote, the Spotify app) is not a song passed over. */
    @Test fun aJumpFromOutsideIsNotAPassedOverSong() {
        val lf = list()
        lf.asked(ctx, uris, 2)
        lf.plays(2)
        now += 5000
        assertNull(lf.on(7))
        // (a ⏭ long ago does not make a later jump its own)
        lf.plays(7)
        lf.moved(1)
        now += ListFallback.MOVE_MS + 1
        assertNull(lf.on(3))
    }

    @Test fun aSongStuckAtItsStartWhilePlayingStandsIn() {
        val lf = list()
        lf.asked(ctx, uris, 1)
        assertNull(lf.on(1))
        now += ListFallback.STALL_MS - 1
        assertNull(lf.on(1))
        now += 1
        assertEquals(Act.StandIn(1, 1, parked = true), lf.on(1))
        now += 5000
        assertNull("once", lf.on(1))
    }

    /**
     * 2.11.1, user 12-15 "strobo의 괴꽃을 넘겨줄때 풀백 넘어가려던거" (self test of the Tab S10+): the song handed over
     * played (Spotify's answers: 1.4 s, then 11.8 s), but the page's reports for it stopped at "playing 0.8s", then
     * "0.1s". Before a song is taken for stuck, the player is asked where it is; its answer keeps the song on Spotify.
     */
    @Test fun aSongWhoseReportsStopInItsFirstSecondIsAskedWhereItIsAndPlaysOn() {
        var asks = 0
        val lf = ListFallback({ now }, names, check = { asks++ })
        lf.asked(null, listOf(uris[1]), 0)
        assertNull(lf.on(1, heard = 800))
        now += ListFallback.CHECK_MS - 1
        assertNull(lf.on(1, heard = 800))
        assertEquals("not asked in its first seconds", 0, asks)
        now += 1
        assertNull(lf.on(1, heard = 800))
        assertEquals(1, asks)
        now += 1000
        assertNull(lf.on(1, heard = 800))
        assertEquals("every 2 s, not every state", 1, asks)
        now += 1000
        assertNull(lf.on(1, heard = 800))
        assertEquals(2, asks)
        // (the page's answer: it is 5 s in)
        assertNull(lf.on(1, heard = 5_100))
        now += ListFallback.STALL_MS
        assertNull("heard: never stuck", lf.on(1, heard = 5_100))
        assertEquals(2, asks)
        assertFalse(lf.cant(uris[1]))
    }

    /** A song that is really stuck is still stood in for at 8 s, the player asked on the way. */
    @Test fun aSongStillAtItsStartAfterThePlayerWasAskedStandsIn() {
        var asks = 0
        val lf = ListFallback({ now }, names, check = { asks++ })
        lf.asked(ctx, uris, 1)
        assertNull(lf.on(1))
        while (now < ListFallback.STALL_MS - 1000) { now += 1000; assertNull(lf.on(1)) }
        assertEquals("asked at 3, 5 and 7 s", 3, asks)
        now += 1000
        assertEquals(Act.StandIn(1, 1, parked = true), lf.on(1))
        assertEquals(3, asks)
        assertTrue(lf.cant(uris[1]))
    }

    /** With shuffle on the order is Spotify's own: only what the order does not need is read. */
    @Test fun withShuffleOnOnlyTheTappedSongAndASongLeftUnplayedAreRead() {
        val lf = list()
        lf.asked(ctx, uris, 3)
        lf.plays(3)
        lf.moved(1)
        now += 500
        assertNull(lf.on(7, shuffle = true))
        lf.asked(ctx, uris, 5)
        now += 800
        assertEquals(Act.StandIn(5, 0, parked = true), lf.on(1, shuffle = true))
    }

    /** Spotify plays a song under another id where it has two of it: the same song by its name, no stand-in. */
    @Test fun theSameSongUnderAnotherIdIsTheSongAskedFor() {
        val lf = list()
        lf.asked(ctx, uris, 5)
        now += 800
        assertNull(lf.spotify("spotify:track:relinked", "BLOODY STREAM", "Artist 5", true, 0, DUR, 0, false, false, ctx))
        now += 2000
        assertNull(lf.spotify("spotify:track:relinked", "BLOODY STREAM", "Artist 5", true, 2000, DUR, 2000, false, false, ctx))
        // (and the list goes on from its place)
        now += DUR - 4000
        lf.spotify("spotify:track:relinked", "BLOODY STREAM", "Artist 5", true, DUR - 1000, DUR, DUR - 1000, false, false, ctx)
        now += 1500
        assertEquals("the next song passed over is still seen", Act.StandIn(6, 1, parked = true), lf.on(8))
    }

    /** A list the app did not start (Spotify's own, another app's): the song left unplayed, then Spotify's own next songs. */
    @Test fun aSongOfNoKnownListStandsInWithSpotifysOwnNextSongsAfterIt() {
        val lf = list()
        lf.plays(0)
        lf.moved(1)
        now += 500
        assertNull(lf.on(1))
        now += 3000
        assertEquals(Act.StandIn(0, 1, parked = true), lf.on(2))
        assertEquals(ctx, lf.contextUri)
        assertEquals(listOf(uris[1], uris[2]) + uris.drop(3), lf.uris)
        lf.standingIn(0)
        assertEquals(Act.Spotify(1, 1), lf.from(0, 1, repeatAll = false))
    }

    /** The list's own play button with shuffle on: Spotify starts with any song, and none was passed over. */
    @Test fun aShuffledListStartedWithNoSongNamedStartsAnywhere() {
        val lf = list()
        lf.asked(ctx, uris, 0, exact = false)
        now += 700
        assertNull(lf.on(6, shuffle = true))
        // (a named song is the first one played even with shuffle on)
        lf.asked(ctx, uris, 4)
        now += 700
        assertEquals(Act.StandIn(4, 0, parked = true), lf.on(2, shuffle = true))
    }

    /**
     * After a stand-in the list is Spotify's again: the song Spotify was left on, paused, shows first. That is not its
     * answer to the ask; the song it then starts is.
     */
    @Test fun theSongSpotifyWasLeftOnIsNotItsAnswerToTheNextAsk() {
        val lf = list()
        lf.asked(ctx, uris, 2)
        lf.plays(2)
        lf.asked(ctx, uris, 4)
        now += 500
        assertEquals(Act.StandIn(4, 0), lf.refused())
        lf.standingIn(4)
        now += 200_000
        assertEquals(Act.Spotify(5, 1), lf.from(4, 1, repeatAll = false))
        lf.asked(ctx, uris, 5, 1)
        now += 150
        assertNull("the old song, paused where it was left", lf.on(2, heard = 30_000, playing = false))
        now += 600
        assertEquals("then Spotify starts the one after the song asked: that one stands in", Act.StandIn(5, 1, parked = true), lf.on(6))
        // (and when it starts the song asked, nothing is done)
        lf.standingIn(5)
        lf.asked(ctx, uris, 6, 1)
        now += 150
        assertNull(lf.on(2, heard = 30_000, playing = false))
        now += 600
        assertNull(lf.on(6))
        now += 2000
        assertNull(lf.on(6, heard = 2000))
    }

    /**
     * Two songs in a row that Spotify has not here (the user's playlist: il vento d'oro, BLOODY STREAM) are two songs:
     * the one after them is asked of Spotify as ever.
     */
    @Test fun twoSongsRefusedInARowSayNothingOfTheNext() {
        val lf = list()
        lf.asked(ctx, uris, 4)
        assertEquals(Act.StandIn(4, 0), lf.refused())
        lf.standingIn(4)
        assertEquals(Act.Spotify(5, 1), lf.from(4, 1, repeatAll = false))
        lf.asked(ctx, uris, 5, 1)
        assertEquals(Act.StandIn(5, 1), lf.refused())
        assertFalse(lf.down)
        lf.standingIn(5)
        assertEquals(Act.Spotify(6, 1), lf.from(5, 1, repeatAll = false))
        // (and both are remembered: ⏮ from the second goes to the first without asking Spotify)
        assertEquals(Act.StandIn(4, -1), lf.from(5, -1, repeatAll = false))
    }

    /** A refusal that is not the song's (the request limit, no Premium, no player): no more asks for a while; a song that plays ends that. */
    @Test fun aRefusalOfEverythingAndSpotifyIsNotAskedForAWhile() {
        val lf = list()
        lf.asked(ctx, uris, 0)
        assertEquals(Act.StandIn(0, 0), lf.refused(wholesale = true))
        assertTrue(lf.down)
        lf.standingIn(0)
        assertEquals(Act.StandIn(1, 1), lf.from(0, 1, repeatAll = false))
        // (it was not about the song)
        assertFalse(lf.cant(uris[0]))
        now += ListFallback.DOWN_MS + 1
        assertFalse(lf.down)
        assertEquals(Act.Spotify(1, 1), lf.from(0, 1, repeatAll = false))
        // (a song that plays on Spotify ends it at once)
        lf.asked(ctx, uris, 1, 1)
        assertEquals(Act.StandIn(1, 1), lf.refused(wholesale = true))
        assertTrue(lf.down)
        lf.asked(ctx, uris, 2)
        lf.plays(2)
        assertFalse(lf.down)
        // an account that can't play through Spotify: always
        assertEquals(Act.StandIn(3, 1), lf.from(2, 1, repeatAll = false, always = true))
    }

    /** Spotify on another device, or another source playing: nothing is read from the song changes there. */
    @Test fun anotherDeviceOrAnotherSourceIsNotWatched() {
        val lf = list()
        lf.asked(ctx, uris, 1)
        assertNull(lf.on(1))
        lf.away()
        now += 60_000
        assertNull(lf.on(3))
        lf.clear()
        assertTrue(lf.uris.isEmpty())
        assertNull(lf.from(0, 1, repeatAll = true))
    }

    // ---- 2.8.2 (b105): songs the list itself says can't play, looked up ahead ----

    /** il vento d'oro and BLOODY STREAM as the user's playlist has them: marked unplayable by Spotify's own list. */
    private val marked: (String) -> YtmFallback.Want? = { u -> names(u)?.let { w -> if (u == uris[4] || u == uris[5]) w.copy(playable = false) else w } }
    private val found = HashMap<String, Boolean>()
    private val noted = ArrayList<String>()
    private fun markedList() = ListFallback({ now }, marked, known = { found[it] }, noted = { noted += it })

    /**
     * User 12-13 "넘겨놓고 찾는건 어색하잖아" (recording 12:39: ⏭ from Theme of Stone Ocean, Spotify went on to STONE OCEAN
     * and played it while il vento d'oro was looked for). A song the list says can't play is never asked of Spotify:
     * ⏭ onto it is its stand-in at once, and Spotify is not told to move.
     */
    @Test fun aSkipOntoASongTheListSaysCantPlayIsItsStandInWithoutAskingSpotify() {
        val lf = markedList()
        assertTrue(lf.cant(uris[4]) && lf.cant(uris[5]))
        assertFalse(lf.cant(uris[3]))
        lf.asked(ctx, uris, 3)
        lf.plays(3)
        assertEquals(Act.StandIn(4, 1, parked = true), lf.step(1, shuffle = false))
        // (a song Spotify plays: it moves by itself)
        lf.asked(ctx, uris, 2)
        lf.plays(2)
        assertNull(lf.step(1, shuffle = false))
        assertNull("shuffle: the next song is Spotify's to pick", lf.also { it.asked(ctx, uris, 3); it.plays(3) }.step(1, shuffle = true))
        // (⏮ from Heaven's falling down: BLOODY STREAM)
        lf.asked(ctx, uris, 6)
        lf.plays(6)
        assertEquals(Act.StandIn(5, -1, parked = true), lf.step(-1, shuffle = false))
        // (tapped: its stand-in, and the list's own play goes to YouTube Music for it)
        assertEquals(Act.StandIn(4, 0), lf.at(4, 0))
    }

    /** The same recording's second half: both were on YouTube Music neither, and STONE OCEAN was started again from 0. */
    @Test fun songsKnownToBeOnNeitherArePassedAsSpotifyPassesThem() {
        val lf = markedList()
        found[uris[4]] = false
        lf.asked(ctx, uris, 3)
        lf.plays(3)
        assertEquals("il vento d'oro is on neither: BLOODY STREAM", Act.StandIn(5, 1, parked = true), lf.step(1, shuffle = false))
        found[uris[5]] = false
        assertNull("both on neither: Spotify moves by itself", lf.step(1, shuffle = false))
        // (and when Spotify lands past them, nothing is looked for and its song plays on)
        lf.moved(1)
        now += 600
        assertNull(lf.on(6))
        // (after a stand-in, the list goes on past a song on neither)
        found[uris[4]] = true
        lf.standingIn(4)
        assertEquals(Act.Spotify(6, 1), lf.from(4, 1, repeatAll = false))
    }

    /** A song found ahead of its turn takes over as the song before it ends: Spotify never goes on to a song further on. */
    @Test fun aSongFoundAheadTakesOverAsTheSongBeforeItEnds() {
        val lf = markedList()
        lf.asked(ctx, uris, 3)
        lf.plays(3)
        assertEquals("looked up while the song before plays", listOf(uris[4], uris[5]), lf.ahead(3))
        found[uris[4]] = true
        assertEquals(listOf(uris[5]), lf.ahead(3))
        assertTrue(lf.ahead(0).isEmpty())
        now += DUR - 40_000
        assertNull("not yet", lf.on(3, heard = DUR - 10_000))
        now += 9000
        assertEquals(Act.StandIn(4, 1, parked = true), lf.on(3, heard = DUR - 1000))
        assertNull("said once", lf.on(3, heard = DUR - 500))
    }

    /** Not looked up yet at the song's end: Spotify goes on by itself, and the song it passed is found then, as before. */
    @Test fun aSongNotLookedUpYetIsFoundWhenSpotifyPassesIt() {
        val lf = markedList()
        lf.asked(ctx, uris, 3)
        lf.plays(3)
        now += DUR - 31_000
        assertNull(lf.on(3, heard = DUR - 1000))
        now += 1500
        assertEquals(Act.StandIn(4, 1, parked = true), lf.on(6))
        // (the songs Spotify passed over are told, for the lists' rows: "재생 불가" or YouTube Music's logo)
        assertEquals(listOf(uris[4], uris[5]), noted)
    }

    /**
     * User b106 "풀백에서 재생목록 이름 안뜨는 문제": Spotify's player gives the place it plays from without its name, so a
     * stand-in that starts before the name was asked plays from a place known by its address alone. That place's name
     * still has to be asked (it was only asked when the place was not known at all).
     */
    @Test fun aPlaceKnownWithoutItsNameStillHasItsNameAsked() {
        val bare = com.oneuibook.siren.next.state.PlayContext(com.oneuibook.siren.next.state.ContextKind.PLAYLIST, uri = ctx)
        val named = bare.copy(name = "JOJO")
        val other = com.oneuibook.siren.next.state.PlayContext(com.oneuibook.siren.next.state.ContextKind.ALBUM, name = "Other", uri = "spotify:album:x")
        StandInPlace.of(ctx, 9, listOf(bare, other)).let { assertEquals(bare, it); assertTrue(StandInPlace.nameless(it)) }
        // (a named one, wherever the player has it, is the place)
        StandInPlace.of(ctx, 9, listOf(bare, named)).let { assertEquals("JOJO", it.name); assertFalse(StandInPlace.nameless(it)) }
        // (not known at all: made from the address, its name asked)
        StandInPlace.of(ctx, 9, listOf(other)).let {
            assertEquals(com.oneuibook.siren.next.state.ContextKind.PLAYLIST, it.kind); assertEquals(ctx, it.uri); assertEquals(9, it.count)
            assertTrue(StandInPlace.nameless(it))
        }
        assertEquals(com.oneuibook.siren.next.state.ContextKind.ALBUM, StandInPlace.of("spotify:album:a", 3, emptyList()).kind)
        // (songs played by themselves: no place, nothing to ask)
        StandInPlace.of(null, 4, listOf(named)).let { assertEquals(com.oneuibook.siren.next.state.ContextKind.NONE, it.kind); assertFalse(StandInPlace.nameless(it)) }
    }

    // ---- 2.10.2: songs the list says Spotify plays are not passed over by the order alone ----

    /**
     * User 12-14 "스포티파이 재생되는걸 갑자기 넘겨버림" (screenshot: LOOM, every song of it on Spotify here; rows 2 to 9
     * marked and Nice to Meet You playing from YouTube Music). The list says every song plays ([YtmFallback.Want.listed]).
     */
    private val listedPlay: (String) -> YtmFallback.Want? = { u -> names(u)?.copy(playable = u != uris[4], listed = true) }
    private val said = ArrayList<String>()
    private fun listedList() = ListFallback({ now }, listedPlay, known = { found[it] }, noted = { noted += it }, say = { said += it })

    @Test fun spotifyLandingFarOnPlayableSongsTakesNothingToYouTubeMusic() {
        val lf = listedList()
        // (⏭ from the 2nd song and Spotify shows the 9th: a song added by hand, Spotify's own shuffle, a stray state)
        lf.asked(ctx, uris, 1)
        lf.plays(1)
        lf.moved(1)
        now += 600
        assertNull(lf.on(8))
        // (the 3rd song's end and Spotify goes on to the 8th, past the 5th, which the list says can't play, among others that do)
        lf.asked(ctx, uris, 2)
        lf.plays(2)
        assertNull(lf.on(2, heard = DUR - 2000, pos = DUR - 2000))
        now += 3000
        assertNull(lf.on(7))
        // (a tapped song and Spotify starts another one)
        lf.asked(ctx, uris, 1)
        now += 800
        assertNull(lf.on(8))
        lf.asked(ctx, uris, 6)
        now += 800
        assertNull(lf.on(2))
        // (a song shown "playing" and left at once by Spotify)
        lf.plays(2)
        assertNull(lf.on(3))
        now += 500
        assertNull(lf.on(6))
        assertTrue("nothing is marked: $noted", noted.isEmpty())
        assertEquals("only the song its list says can't play", listOf(4), (0 until 9).filter { lf.cant(uris[it]) })
        assertTrue("why is said: $said", said.any { it.contains("left alone") })
    }

    /** What 2.8.1 was for still holds: Spotify jumping over a song its list says can't play, and a playable song stuck at its start. */
    @Test fun aSongTheListSaysCantPlayOrThatSticksIsStillStoodInFor() {
        val lf = listedList()
        lf.asked(ctx, uris, 3)
        lf.plays(3)
        lf.moved(1)
        now += 600
        assertEquals(Act.StandIn(4, 1, parked = true), lf.on(5))
        assertEquals(listOf(uris[4]), noted)
        // (a playable song "playing" at its start for 8 s: Spotify can't play it here after all)
        lf.asked(ctx, uris, 6)
        assertNull(lf.on(6))
        now += ListFallback.STALL_MS
        assertEquals(Act.StandIn(6, 1, parked = true), lf.on(6))
        assertTrue(lf.cant(uris[6]))
    }

    private companion object { const val DUR = 200_000L }
}
