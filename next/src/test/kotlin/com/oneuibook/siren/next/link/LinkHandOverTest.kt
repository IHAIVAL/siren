package com.oneuibook.siren.next.link

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.link.old.LinkSession
import com.oneuibook.siren.next.link.old.LinkSong
import com.oneuibook.siren.next.link.old.LinkWire
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.state.OutputDevice
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowToast

/**
 * 2.11.0, Prism's handoff (user 12-15 "넘기기 그냥 개좆강네… 프리즘꺼 넘기기 좀 봐야할거같은데", "안 쓰는 기기 리모컨으로 쓰고
 * 싶을 뿐인데", "ㅇ"): the device that gets a song answers "got" at once; the one that had it stops and empties only
 * then (no queue, no stand-in left to start a next song: "둘이 동시에 뜸"); a remote plays nothing itself and moves the
 * song by asking the device that plays it ("s20에서 s10 재생중인걸 리모컨으로 넘길때, 폴드6는 안넘어감").
 * This app (the whole app, no network) against [OldSirens]: other devices of a version before the core had the link.
 */
@RunWith(RobolectricTestRunner::class)
class LinkHandOverTest {
    private companion object {
        const val STATE_EVERY_MS = 10_000L
        const val QUIET_MS = 25_000L
    }

    private val app get() = RuntimeEnvironment.getApplication() as SirenApp

    /** A shared playlist (two YouTube Music songs) loaded here, as the one playing. */
    private fun sharedPlaylistHere() {
        val e = UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_YTM, "abcdefghijk", "ytm:abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)
        val pl = UnifiedPlaylists.Playlist("p1", "괴꽃", tracks = listOf(e, e.copy(id = "bbcdefghijk", uri = "ytm:bbcdefghijk", title = "群青")))
        assertTrue(app.mixed.restore((listOf("1", "p1", "0", "0", "0,1") + pl.tracks.map { it.uri }).joinToString("\n"), pl))
        assertTrue(app.mixed.isActive)
    }

    @Test fun theSenderStopsOnlyOnceTheOtherSaysItHasTheSongAndThenIsItsRemote() {
        val a = app
        val others = OldSirens(a)
        val tab = others.device("tabtabtab1", "탭 S10+", "TABLET")
        sharedPlaylistHere()

        a.link.hand(tab.row)
        others.pump()
        assertEquals(listOf("take Idol back=false watch=true"), tab.log)
        assertTrue("nothing stops here before the other device answers", a.mixed.isActive)
        assertFalse(a.link.remote.on)

        tab.hub.got(others.me, tab.lastHid)
        others.pump()
        assertFalse("the queue here is put away: it never starts a next song here", a.mixed.isActive)
        assertTrue(a.link.remote.on)
        assertEquals("탭 S10+", a.link.remote.peer!!.name)
        assertEquals(OutputDevice.Kind.SIREN, a.store.value.output.kind)
        assertEquals("shown at once from what was sent", "Idol", a.store.value.track!!.title)
        assertTrue(tab.log.contains("watch true"))
        // (an answer that comes again changes nothing)
        tab.hub.got(others.me, tab.lastHid)
        others.pump()
        assertTrue(a.link.remote.on)
        a.link.remote.end(false)
    }

    /** A Siren of now: it says of itself that it tells whether a song handed over to it started there. */
    private fun tells(d: OldSirens.Device, others: OldSirens) {
        d.hub.send(others.me, LinkWire.HERE, JSONObject().put("p", LinkWire.json(d.hub.me).put("went", true)))
        others.pump()
    }

    /** 01-02 (the spec's 13.1): a device that took the song and could not play it left silence, with this one showing it as playing there. */
    @Test fun aSongThatDoesNotStartOnTheOtherDeviceGoesOnHereAndThatIsSaid() {
        val a = app
        val others = OldSirens(a)
        val tab = others.device("tabtabtab1", "탭 S10+", "TABLET")
        tells(tab, others)
        sharedPlaylistHere()
        a.link.hand(tab.row)
        others.pump()
        tab.hub.got(others.me, tab.lastHid)
        others.pump()
        assertTrue(a.link.remote.on && !a.mixed.isActive)

        tab.hub.send(others.me, "went", JSONObject().put("hid", tab.lastHid).put("ok", false))
        others.pump()
        assertFalse("no longer the remote of a silent device", a.link.remote.on)
        assertEquals(a.getString(R.string.link_came_back, "탭 S10+"), ShadowToast.getTextOfLatestToast())
    }

    @Test fun aSongPickedOnTheRemoteThatTheOtherDeviceCanNotPlayIsSaidHereAndItStaysTheRemote() {
        val a = app
        val others = OldSirens(a)
        val tab = others.device("tabtabtab1", "탭 S10+", "TABLET", title = "Idol")
        tells(tab, others)
        a.link.attach(tab.row)
        others.pump()
        a.play.playContext("spotify:album:x", "spotify:track:b", listOf("spotify:track:a", "spotify:track:b"), 0)
        others.pump()
        tab.hub.got(others.me, tab.lastHid)
        tab.hub.send(others.me, "went", JSONObject().put("hid", tab.lastHid).put("ok", false))
        others.pump()
        assertTrue(a.link.remote.on)
        assertEquals(a.getString(R.string.link_not_there, "탭 S10+"), ShadowToast.getTextOfLatestToast())
        a.link.remote.end(false)
    }

    @Test fun noAnswerOrAnotherDevicesAnswerChangesNothingHere() {
        val a = app
        val others = OldSirens(a)
        val tab = others.device("tabtabtab1", "탭 S10+", "TABLET")
        val fold = others.device("foldfold01", "Z Fold6", "FOLDABLE")
        sharedPlaylistHere()
        a.link.hand(tab.row)
        others.pump()
        tab.hub.got(others.me, "someotherhandover")
        // (the right id from a device it was not sent to)
        fold.hub.got(others.me, tab.lastHid)
        others.pump()
        assertTrue("it plays on here", a.mixed.isActive)
        assertFalse(a.link.remote.on)
        a.mixed.clearActive()
    }

    @Test fun aHandOverHereIsAnsweredAtOnceAndPlayedOnce() {
        val a = app
        val others = OldSirens(a)
        val s20 = others.device("s20s20s20s", "S20", "PHONE")
        // (a list this device can't play: nothing starts, no network asked; the answer comes all the same)
        val s = LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("spotify", "4uLU6hMCjMI75M1A2tKUQC", "Idol", "YOASOBI", durationMs = 213_000)),
            positionMs = 61_000, atMs = System.currentTimeMillis())
        s20.hub.take(others.me, s, hid = "hand00001", watch = true)
        s20.hub.take(others.me, s, hid = "hand00001", watch = true)
        others.pump()
        assertEquals("answered once for each time it came", listOf("got", "got"), s20.log.filter { it == "got" })
    }

    @Test fun aRemoteMovesTheSongByAskingTheDeviceThatPlaysItAndFollowsIt() {
        val a = app
        val others = OldSirens(a)
        val tab = others.device("tabtabtab1", "탭 S10+", "TABLET", title = "Idol")
        val fold = others.device("foldfold01", "Z Fold6", "FOLDABLE")
        val playing = LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("ytm", "abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)),
            positionMs = 30_000, atMs = System.currentTimeMillis())
        // (this phone, nothing of its own playing, is the tablet's remote)
        sharedPlaylistHere()
        a.link.attach(tab.row)
        others.pump()
        assertFalse("a remote has nothing of its own waiting to play", a.mixed.isActive)
        tab.hub.state(others.me, playing)
        others.pump()
        assertEquals("Idol", a.store.value.track!!.title)

        a.link.hand(fold.row)
        others.pump()
        assertTrue("the tablet is asked to hand it to the Fold: " + tab.log, tab.log.contains("hand foldfold01 done=false"))
        assertTrue("nothing is sent to the Fold from here", fold.log.none { it.startsWith("take") })
        assertEquals("still the tablet's remote until it says it went", "탭 S10+", a.link.remote.peer!!.name)

        tab.hub.handTo(others.me, "foldfold01", done = true)
        others.pump()
        assertEquals("Z Fold6", a.link.remote.peer!!.name)
        assertTrue("this remote watches the Fold now", fold.log.contains("watch true"))
        assertEquals("the song shown meanwhile", "Idol", a.store.value.track!!.title)
        a.link.remote.end(false)
    }

    @Test fun backHandsItHereAndTheOtherStopsOnlyOnTheAnswer() {
        val a = app
        val others = OldSirens(a)
        val s20 = others.device("s20s20s20s", "S20", "PHONE")
        sharedPlaylistHere()
        s20.hub.watch(others.me, true)
        s20.hub.cmd(others.me, "back")
        others.pump()
        assertEquals("take Idol back=true watch=false", s20.log.firstOrNull { it.startsWith("take") })
        assertTrue(a.mixed.isActive)
        s20.hub.got(others.me, s20.lastHid)
        others.pump()
        assertFalse("empty here once the S20 has it", a.mixed.isActive)
        assertFalse("not the S20's remote: it asked for the song back", a.link.remote.on)
        assertNull(s20.log.firstOrNull { it.startsWith("hand") })
    }

    /**
     * User 12-23, tablet to phone and then the phone's Wi-Fi off: "재생은 잘 넘어감. 근데 탭이 안꺼짐?", "화면만", "뒤로가기하니까
     * 꺼진다". The phone's connection is not closed, it only goes quiet: the tablet (this app) showed the song playing for
     * up to a minute, and its open player stayed after that.
     */
    @Test fun thePhoneThatTookTheSongLeavesTheWifiWithoutAWordAndTheTabletStopsShowingItPlaying() {
        val a = app
        var now = System.currentTimeMillis()
        fun pass(ms: Long) { now += ms; org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(ms)) }
        val others = OldSirens(a) { now }
        val fold = others.device("foldfold01", "Z Fold6", "FOLDABLE")
        sharedPlaylistHere()
        a.link.hand(fold.row)
        others.pump()
        fold.hub.got(others.me, fold.lastHid)
        others.pump()
        val playing = fold.lastTake!!.copy(playing = true, atMs = System.currentTimeMillis())
        fold.hub.state(others.me, playing)
        others.pump()
        val remote = a.link.remote
        assertTrue(a.store.value.playback.playing)

        // (the phone says its state every ten seconds: nothing changes, one late or lost)
        repeat(6) { pass(STATE_EVERY_MS); fold.hub.state(others.me, playing); others.pump(); a.link.core.hear() }
        pass(STATE_EVERY_MS + 5_000); a.link.core.hear()
        assertTrue("one state missed is not gone", a.store.value.playback.playing)
        fold.hub.state(others.me, playing); others.pump()

        // the phone's Wi-Fi goes off: no word any more, and no close either
        pass(QUIET_MS); a.link.core.hear()
        assertTrue(a.store.value.playback.playing)
        assertFalse(remote.left.value)
        pass(1); a.link.core.hear()
        assertFalse("no longer shown playing", a.store.value.playback.playing)
        assertTrue("the open player is told to close", remote.left.value)
        assertEquals("the song stays, to go on with here by hand", "Idol", a.store.value.track!!.title)
        assertNull("the phone is no longer offered", a.link.peers.value.firstOrNull { it.id == "foldfold01" })
        assertFalse("nothing starts here by itself", a.mixed.isActive || a.local.owns)
        // (this device's own player reporting something later does not bring it back)
        a.store.update { it.copy(playback = it.playback.copy(playing = true)) }
        assertFalse(a.store.value.playback.playing)
        remote.end(false)
        assertFalse("nothing left to close for the next player", remote.left.value)
    }

    /** ▶ pressed on the remote after a long quiet pause: the other device gets its time to answer before it counts as gone. */
    @Test fun aPausedDeviceIsNotGoneForBeingQuiet() {
        val a = app
        var now = System.currentTimeMillis()
        fun pass(ms: Long) { now += ms; org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(ms)) }
        val others = OldSirens(a) { now }
        val tab = others.device("tabtabtab1", "탭 S10+", "TABLET")
        val s = LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("ytm", "abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)),
            positionMs = 30_000, playing = false, atMs = System.currentTimeMillis())
        a.link.attach(tab.row)
        tab.hub.state(others.me, s)
        others.pump()
        pass(45_000); a.link.core.hear()
        assertFalse(a.link.remote.left.value)
        a.play.toggle()
        others.pump()
        assertTrue(tab.log.contains("cmd toggle"))
        pass(5_000); a.link.core.hear()
        assertTrue("shown playing while the tablet answers", a.store.value.playback.playing)
        assertFalse(a.link.remote.left.value)
        a.link.remote.end(false)
    }

    /**
     * 01-02 (the spec's 8.1, 13.1): the phone's Wi-Fi was away for half a minute while it played on. Back in reach it is controlled
     * again without a touch: until now this device showed the song of then for ever, and ▶ played it here beside the phone's.
     */
    @Test fun aLostDeviceThatComesBackWithASongIsControlledAgainByItself() {
        val a = app
        val others = OldSirens(a)
        val playing = LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("ytm", "abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)),
            positionMs = 30_000, playing = true, atMs = System.currentTimeMillis())
        val remote = a.link.remote
        others.device("foldfold01", "Z Fold6", "FOLDABLE", title = "Idol").apply { shows(playing); leave() }
        assertTrue(remote.lost)
        remote.leftSeen()

        val back = others.device("foldfold01", "Z Fold6", "FOLDABLE", title = "群青")
        assertFalse(remote.lost)
        assertTrue(remote.on)
        assertFalse("its player is not told to close again", remote.left.value)
        assertTrue("it is asked what it plays: " + back.log, back.log.contains("watch true"))
        back.says(playing.copy(songs = listOf(LinkSong("ytm", "bbcdefghijk", "群青", "YOASOBI", durationMs = 248_000))))
        assertEquals("群青", a.store.value.track!!.title)
        assertTrue(a.store.value.playback.playing)
        a.play.toggle()
        others.pump()
        assertEquals("▶ goes there", "cmd toggle", back.log.last())
        assertTrue("and plays nothing here", remote.on && !a.mixed.isActive && !a.local.owns)
        assertTrue("no song is sent to it", back.log.none { it.startsWith("take") })
        remote.end(false)
    }

    /**
     * 12-23: the phone comes back after it was lost. Without a song (the app was closed there), nothing changes here by itself;
     * picked in the list, it is controlled again.
     */
    @Test fun aLostDevicePickedAgainInTheListIsControlledAgain() {
        val a = app
        val others = OldSirens(a)
        val playing = LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("ytm", "abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)),
            positionMs = 30_000, playing = true, atMs = System.currentTimeMillis())
        val remote = a.link.remote
        val fold = others.device("foldfold01", "Z Fold6", "FOLDABLE", title = "Idol")
        fold.shows(playing)
        fold.leave()
        assertTrue(remote.lost)

        val back = others.device("foldfold01", "Z Fold6", "FOLDABLE")
        assertTrue("not by itself", remote.lost)
        assertFalse(a.store.value.playback.playing)
        assertFalse(back.log.contains("watch true"))

        // (as a tap on its row does)
        val pick = com.oneuibook.siren.next.output.OutputPick(a)
        val row = com.oneuibook.siren.next.output.Outputs.rows(a.store.value.output, emptyList(), null, null, null, spotify = false,
            sirens = a.link.peers.value, sirenLost = remote.lost).first { it is com.oneuibook.siren.next.output.Outputs.Row.Siren }
        pick.pick(row, null)
        // (01-02: the record says whose wish a move was, and a device by its form only)
        val said = com.oneuibook.siren.next.playback.EventLogs.buds.lines()
        assertTrue(said.toString(), said.last().endsWith("song move asked in the watch: to a Siren (FOLDABLE)"))
        assertTrue(said.none { "Z Fold6" in it })
        others.pump()
        assertFalse(remote.lost)
        assertTrue("it is asked what it plays: " + back.log, back.log.contains("watch true"))
        assertTrue("no song is sent to it", back.log.none { it.startsWith("take") })
        back.hub.state(others.me, playing.copy(songs = listOf(LinkSong("ytm", "bbcdefghijk", "群青", "YOASOBI", durationMs = 248_000))))
        others.pump()
        assertEquals("群青", a.store.value.track!!.title)
        assertTrue(a.store.value.playback.playing)
        a.play.toggle()
        others.pump()
        assertTrue("its buttons go there again", back.log.contains("cmd toggle"))
        remote.end(false)
    }

    /** A remote's buttons do here what the same buttons here do. */
    @Test fun aRemotesButtonsWorkThePlayerHere() {
        val a = app
        val others = OldSirens(a)
        val tab = others.device("tabtabtab1", "탭 S10+", "TABLET")
        sharedPlaylistHere()
        tab.hub.watch(others.me, true)
        val shuffled = a.store.value.shuffle
        tab.hub.cmd(others.me, "shuffle"); others.pump()
        assertEquals(!shuffled, a.store.value.shuffle)
        tab.hub.cmd(others.me, "shuffle"); others.pump()
        assertEquals(shuffled, a.store.value.shuffle)
        val repeat = a.store.value.repeat
        tab.hub.cmd(others.me, "repeat"); others.pump()
        assertEquals(com.oneuibook.siren.next.playback.PlayRouter.nextRepeat(repeat), a.store.value.repeat)
        tab.hub.cmd(others.me, "jump", 0); others.pump()
        assertEquals("the first of the songs after it", 1, a.mixed.index)
        tab.hub.cmd(others.me, "nonsense", 1); others.pump()
        assertEquals(1, a.mixed.index)
        a.mixed.clearActive()
    }

    /** What is asked to play on a remote is sent to the device that plays; nothing of it plays here. */
    @Test fun whatIsPlayedOnARemotePlaysOverThere() {
        val a = app
        val others = OldSirens(a)
        val tab = others.device("tabtabtab1", "탭 S10+", "TABLET", title = "Idol")
        a.link.attach(tab.row)
        others.pump()
        fun sent(what: () -> Unit): LinkSession { tab.lastTake = null; what(); others.pump(); return tab.lastTake!! }

        var s = sent { a.play.playContext("spotify:album:x", "spotify:track:b", listOf("spotify:track:a", "spotify:track:b"), 0) }
        assertEquals(listOf(LinkSession.SPOTIFY, "ALBUM", "spotify:album:x", 1), listOf(s.owner, s.contextKind, s.contextUri, s.index))
        assertEquals(listOf("a", "b"), s.songs.map { it.id })
        assertTrue(s.playing)
        assertEquals("a remote's own play waits for no answer", "", tab.lastHid)

        val ytm = com.oneuibook.siren.next.local.LocalSong.ofYtm("abcdefghijk", "Idol", "YOASOBI", "", 213_000, "")
        s = sent { a.play.playLocal(listOf(ytm, ytm.copy(ytm = "bbcdefghijk", title = "群青")), 1, "albumkey", "Mix") }
        assertEquals(listOf(LinkSession.DEVICE, "albumkey", "Mix", 1, false), listOf(s.owner, s.contextUri, s.contextName, s.index, s.radio))
        assertEquals("群青", s.current.title)

        s = sent { a.play.playYtmRadio(ytm, "Idol 라디오") }
        assertEquals(listOf(LinkSession.DEVICE, "ytmradio:abcdefghijk", "Idol 라디오", "PLAYLIST", true), listOf(s.owner, s.contextUri, s.contextName, s.contextKind, s.radio))

        val e = UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_YTM, "abcdefghijk", "ytm:abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)
        s = sent { a.link.remote.playMixed(UnifiedPlaylists.Playlist("p1", "괴꽃", tracks = listOf(e, e.copy(source = UnifiedPlaylists.SRC_SPOTIFY,
            id = "4uLU6hMCjMI75M1A2tKUQC", uri = "spotify:track:4uLU6hMCjMI75M1A2tKUQC", title = "群青"))), 1, true) }
        // (asked for shuffled: the song tapped plays first, the others in a random order after it, as on this phone; it went over in
        // the list's own order before RC6)
        assertEquals(listOf(LinkSession.MIXED, "p1", "괴꽃", 0, true), listOf(s.owner, s.playlistId, s.contextName, s.index, s.shuffle))
        assertEquals(listOf("spotify", "ytm"), s.songs.map { it.src })

        a.link.jump(3); others.pump()
        assertEquals("cmd jump", tab.log.last())
        assertFalse(a.mixed.isActive || a.local.owns)
        a.link.remote.end(true); others.pump()
        assertEquals("watch false", tab.log.last())
    }

    /** "이 휴대폰" on a remote: the other device is asked for it, and answers with a hand-over of its own; the remote is over with that. */
    @Test fun aRemoteTakesTheSongBack() {
        val a = app
        val others = OldSirens(a)
        val tab = others.device("tabtabtab1", "탭 S10+", "TABLET", title = "Idol")
        a.link.attach(tab.row)
        others.pump()
        a.link.giveBack(); others.pump()
        assertEquals("cmd back", tab.log.last())
        assertTrue("a remote until it comes", a.link.remote.on)
        val s = LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("spotify", "4uLU6hMCjMI75M1A2tKUQC", "Idol", "YOASOBI")), atMs = System.currentTimeMillis())
        tab.hub.take(others.me, s, back = true, hid = "hand00001", watch = false); others.pump()
        assertFalse(a.link.remote.on)
        assertEquals("got", tab.log.last())
        assertEquals(OutputDevice.Kind.THIS_PHONE, a.store.value.output.kind)
    }

    /** A song that comes to a device that is another's remote: it is that one's remote no more, and says so. */
    @Test fun aSongHandedToARemoteEndsIt() {
        val a = app
        val others = OldSirens(a)
        val tab = others.device("tabtabtab1", "탭 S10+", "TABLET", title = "Idol")
        val fold = others.device("foldfold01", "Z Fold6", "FOLDABLE")
        a.link.attach(tab.row); others.pump()
        val s = LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("spotify", "4uLU6hMCjMI75M1A2tKUQC", "Idol", "YOASOBI")), atMs = System.currentTimeMillis())
        fold.hub.take(others.me, s, hid = "hand00001", watch = true); others.pump()
        assertFalse(a.link.remote.on)
        assertEquals("watch false", tab.log.last())
        assertEquals("got", fold.log.last())
    }

    /** A remote of this device sends the song on: it goes there, this device is empty after the answer and nobody's remote. */
    @Test fun aRemoteOfThisDeviceSendsTheSongOn() {
        val a = app
        val others = OldSirens(a)
        val tab = others.device("tabtabtab1", "탭 S10+", "TABLET")
        val fold = others.device("foldfold01", "Z Fold6", "FOLDABLE")
        sharedPlaylistHere()
        tab.hub.handTo(others.me, "foldfold01", done = false); others.pump()
        assertTrue("not of a device that does not watch this one", fold.log.none { it.startsWith("take") })
        tab.hub.watch(others.me, true)
        tab.hub.handTo(others.me, "foldfold01", done = false); others.pump()
        assertEquals("take Idol back=false watch=false", fold.log.last())
        assertTrue(a.mixed.isActive)
        fold.hub.got(others.me, fold.lastHid); others.pump()
        assertFalse(a.mixed.isActive)
        assertFalse(a.link.remote.on)
        assertEquals("hand foldfold01 done=true", tab.log.last())
    }

    /** The device that played is gone; another one picked gets the song as it was last tab. */
    @Test fun aLostSongGoesOnOnAnotherDevice() {
        val a = app
        val others = OldSirens(a)
        val fold = others.device("foldfold01", "Z Fold6", "FOLDABLE")
        val tab = others.device("tabtabtab1", "탭 S10+", "TABLET", title = "Idol")
        tab.shows(LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("ytm", "abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)),
            positionMs = 30_000, playing = true, atMs = System.currentTimeMillis()))
        tab.leave()
        a.link.hand(fold.row); others.pump()
        assertEquals("take Idol back=false watch=true", fold.log.last())
        assertTrue(fold.lastTake!!.positionMs >= 30_000)
        assertFalse(a.link.remote.on)
        fold.hub.got(others.me, fold.lastHid); others.pump()
        assertEquals("Z Fold6", a.link.remote.peer!!.name)
        a.link.remote.end(false)
    }
}
