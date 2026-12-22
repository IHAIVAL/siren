package com.oneuibook.siren.next.link

import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.state.OutputDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * 2.11.0, Prism's handoff (user 12-15 "넘기기 그냥 개좆강네… 프리즘꺼 넘기기 좀 봐야할거같은데", "안 쓰는 기기 리모컨으로 쓰고
 * 싶을 뿐인데", "ㅇ"): the device that gets a song answers "got" at once; the one that had it stops and empties only
 * then (no queue, no stand-in left to start a next song: "둘이 동시에 뜸"); a remote plays nothing itself and moves the
 * song by asking the device that plays it ("s20에서 s10 재생중인걸 리모컨으로 넘길때, 폴드6는 안넘어감").
 * This app (the whole app, no network) against other devices' bare hubs over an in-memory way.
 */
@RunWith(RobolectricTestRunner::class)
class LinkHandOverTest {
    private val app get() = RuntimeEnvironment.getApplication() as SirenApp
    private val code = "23456789ABCDEFGHJKLM"
    private fun hub(id: String) = LinkHub(id, LinkCrypto(LinkCode.key(code), LinkCode.group(code)), System::currentTimeMillis)

    /**
     * Frames wait here until [pump]. (The main looper is not run: the whole app's start-up work waiting there needs
     * services Robolectric doesn't have; the hand-over itself answers and acts at once, on the frame.)
     */
    private val queue = ArrayDeque<() -> Unit>()
    private fun pump() { while (queue.isNotEmpty()) queue.removeFirst()() }

    private inner class End(val hub: LinkHub) : LinkHub.Conn {
        lateinit var other: End
        override fun send(frame: ByteArray) { queue += { other.hub.received(other, frame) } }
        override fun close() {}
    }

    private fun wire(a: LinkHub, b: LinkHub) {
        val x = End(a); val y = End(b)
        x.other = y; y.other = x
        a.opened(x); b.opened(y)
        pump()
    }

    /** What another device heard, in order. */
    private class Heard : LinkHub.Listener {
        val log = ArrayList<String>()
        var lastHid = ""
        var lastTake: LinkSession? = null
        override fun onHandOver(from: Peer, s: LinkSession, back: Boolean, hid: String, watch: Boolean) {
            lastHid = hid; lastTake = s
            log += "take ${s.current.title} back=$back watch=$watch"
        }
        override fun onGot(from: Peer, hid: String) { log += "got" }
        override fun onHand(from: Peer, to: String, done: Boolean) { log += "hand $to done=$done" }
        override fun onWatch(from: Peer, on: Boolean) { log += "watch $on" }
        override fun onCmd(from: Peer, cmd: String, arg: Long) { log += "cmd $cmd" }
    }

    private val me get() = app.link.myId
    private fun other(id: String, name: String, form: String, title: String = ""): Pair<LinkHub, Heard> {
        val h = hub(id)
        h.me = Peer(id, name, form, title = title, playing = title.isNotEmpty())
        val heard = Heard().also { h.listener = it }
        return h to heard
    }

    /** A shared playlist (two YouTube Music songs) loaded here, as the one playing. */
    private fun sharedPlaylistHere() {
        val e = UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_YTM, "abcdefghijk", "ytm:abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)
        val pl = UnifiedPlaylists.Playlist("p1", "괴꽃", tracks = listOf(e, e.copy(id = "bbcdefghijk", uri = "ytm:bbcdefghijk", title = "群青")))
        assertTrue(app.mixed.restore((listOf("1", "p1", "0", "0", "0,1") + pl.tracks.map { it.uri }).joinToString("\n"), pl))
        assertTrue(app.mixed.isActive)
    }

    @Test fun theSenderStopsOnlyOnceTheOtherSaysItHasTheSongAndThenIsItsRemote() {
        val a = app
        val mine = hub(me)
        a.link.hubForTest(mine)
        val (tab, heard) = other("tabtabtab1", "탭 S10+", "TABLET")
        wire(mine, tab)
        sharedPlaylistHere()

        a.link.hand(mine.peer("tabtabtab1")!!)
        pump()
        assertEquals(listOf("take Idol back=false watch=true"), heard.log)
        assertTrue("nothing stops here before the other device answers", a.mixed.isActive)
        assertFalse(a.link.remote.on)

        tab.got(me, heard.lastHid)
        pump()
        assertFalse("the queue here is put away: it never starts a next song here", a.mixed.isActive)
        assertTrue(a.link.remote.on)
        assertEquals("탭 S10+", a.link.remote.peer!!.name)
        assertEquals(OutputDevice.Kind.SIREN, a.store.value.output.kind)
        assertEquals("shown at once from what was sent", "Idol", a.store.value.track!!.title)
        assertTrue(heard.log.contains("watch true"))
        // (an answer that comes again changes nothing)
        tab.got(me, heard.lastHid)
        pump()
        assertTrue(a.link.remote.on)
        a.link.remote.end(false)
    }

    @Test fun noAnswerOrAnotherDevicesAnswerChangesNothingHere() {
        val a = app
        val mine = hub(me)
        a.link.hubForTest(mine)
        val (tab, heard) = other("tabtabtab1", "탭 S10+", "TABLET")
        val (fold, _) = other("foldfold01", "Z Fold6", "FOLDABLE")
        wire(mine, tab); wire(mine, fold)
        sharedPlaylistHere()
        a.link.hand(mine.peer("tabtabtab1")!!)
        pump()
        tab.got(me, "someotherhandover")
        // (the right id from a device it was not sent to)
        fold.got(me, heard.lastHid)
        pump()
        assertTrue("it plays on here", a.mixed.isActive)
        assertFalse(a.link.remote.on)
        a.mixed.clearActive()
    }

    @Test fun aHandOverHereIsAnsweredAtOnceAndPlayedOnce() {
        val a = app
        val mine = hub(me)
        a.link.hubForTest(mine)
        val (s20, heard) = other("s20s20s20s", "S20", "PHONE")
        wire(mine, s20)
        // (a list this device can't play: nothing starts, no network asked; the answer comes all the same)
        val s = LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("spotify", "4uLU6hMCjMI75M1A2tKUQC", "Idol", "YOASOBI", durationMs = 213_000)),
            positionMs = 61_000, atMs = System.currentTimeMillis())
        s20.take(me, s, hid = "hand00001", watch = true)
        s20.take(me, s, hid = "hand00001", watch = true)
        pump()
        assertEquals("answered once for each time it came", listOf("got", "got"), heard.log.filter { it == "got" })
    }

    @Test fun aRemoteMovesTheSongByAskingTheDeviceThatPlaysItAndFollowsIt() {
        val a = app
        val mine = hub(me)
        a.link.hubForTest(mine)
        val (tab, tabHeard) = other("tabtabtab1", "탭 S10+", "TABLET", title = "Idol")
        val (fold, foldHeard) = other("foldfold01", "Z Fold6", "FOLDABLE")
        wire(mine, tab); wire(mine, fold)
        val playing = LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("ytm", "abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)),
            positionMs = 30_000, atMs = System.currentTimeMillis())
        // (this phone, nothing of its own playing, is the tablet's remote)
        sharedPlaylistHere()
        a.link.attach(mine.peer("tabtabtab1")!!)
        pump()
        assertFalse("a remote has nothing of its own waiting to play", a.mixed.isActive)
        tab.state(me, playing)
        pump()
        assertEquals("Idol", a.store.value.track!!.title)

        a.link.hand(mine.peer("foldfold01")!!)
        pump()
        assertTrue("the tablet is asked to hand it to the Fold: " + tabHeard.log, tabHeard.log.contains("hand foldfold01 done=false"))
        assertTrue("nothing is sent to the Fold from here", foldHeard.log.none { it.startsWith("take") })
        assertEquals("still the tablet's remote until it says it went", "탭 S10+", a.link.remote.peer!!.name)

        tab.handTo(me, "foldfold01", done = true)
        pump()
        assertEquals("Z Fold6", a.link.remote.peer!!.name)
        assertTrue("this remote watches the Fold now", foldHeard.log.contains("watch true"))
        assertEquals("the song shown meanwhile", "Idol", a.store.value.track!!.title)
        a.link.remote.end(false)
    }

    @Test fun backHandsItHereAndTheOtherStopsOnlyOnTheAnswer() {
        val a = app
        val mine = hub(me)
        a.link.hubForTest(mine)
        val (s20, heard) = other("s20s20s20s", "S20", "PHONE")
        wire(mine, s20)
        sharedPlaylistHere()
        s20.watch(me, true)
        s20.cmd(me, "back")
        pump()
        assertEquals("take Idol back=true watch=false", heard.log.firstOrNull { it.startsWith("take") })
        assertTrue(a.mixed.isActive)
        s20.got(me, heard.lastHid)
        pump()
        assertFalse("empty here once the S20 has it", a.mixed.isActive)
        assertFalse("not the S20's remote: it asked for the song back", a.link.remote.on)
        assertNull(heard.log.firstOrNull { it.startsWith("hand") })
    }

    /**
     * User 12-23, tablet to phone and then the phone's Wi-Fi off: "재생은 잘 넘어감. 근데 탭이 안꺼짐?", "화면만", "뒤로가기하니까
     * 꺼진다". The phone's connection is not closed, it only goes quiet: the tablet (this app) showed the song playing for
     * up to a minute, and its open player stayed after that.
     */
    @Test fun thePhoneThatTookTheSongLeavesTheWifiWithoutAWordAndTheTabletStopsShowingItPlaying() {
        val a = app
        var now = System.currentTimeMillis()
        fun timed(id: String) = LinkHub(id, LinkCrypto(LinkCode.key(code), LinkCode.group(code)), { now })
        fun pass(ms: Long) { now += ms; org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(ms)) }
        val mine = timed(me)
        a.link.hubForTest(mine)
        val fold = timed("foldfold01").also { it.me = Peer("foldfold01", "Z Fold6", "FOLDABLE") }
        val heard = Heard().also { fold.listener = it }
        wire(mine, fold)
        sharedPlaylistHere()
        a.link.hand(mine.peer("foldfold01")!!)
        pump()
        fold.got(me, heard.lastHid)
        pump()
        val playing = heard.lastTake!!.copy(playing = true, atMs = System.currentTimeMillis())
        fold.state(me, playing)
        pump()
        val remote = a.link.remote
        assertTrue(a.store.value.playback.playing)

        // (the phone says its state every ten seconds: nothing changes, one late or lost)
        repeat(6) { pass(Link.STATE_EVERY_MS); fold.state(me, playing); pump(); remote.hear() }
        pass(Link.STATE_EVERY_MS + 5_000); remote.hear()
        assertTrue("one state missed is not gone", a.store.value.playback.playing)
        fold.state(me, playing); pump()

        // the phone's Wi-Fi goes off: no word any more, and no close either
        pass(Link.QUIET_MS); remote.hear()
        assertTrue(a.store.value.playback.playing)
        assertFalse(remote.left.value)
        pass(1); remote.hear()
        assertFalse("no longer shown playing", a.store.value.playback.playing)
        assertTrue("the open player is told to close", remote.left.value)
        assertEquals("the song stays, to go on with here by hand", "Idol", a.store.value.track!!.title)
        assertNull("the phone is no longer offered", mine.peer("foldfold01"))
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
        fun timed(id: String) = LinkHub(id, LinkCrypto(LinkCode.key(code), LinkCode.group(code)), { now })
        fun pass(ms: Long) { now += ms; org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(ms)) }
        val mine = timed(me)
        a.link.hubForTest(mine)
        val tab = timed("tabtabtab1").also { it.me = Peer("tabtabtab1", "탭 S10+", "TABLET") }
        val heard = Heard().also { tab.listener = it }
        wire(mine, tab)
        val s = LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("ytm", "abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)),
            positionMs = 30_000, playing = false, atMs = System.currentTimeMillis())
        a.link.attach(mine.peer("tabtabtab1")!!)
        tab.state(me, s)
        pump()
        pass(45_000); a.link.remote.hear()
        assertFalse(a.link.remote.left.value)
        a.play.toggle()
        pump()
        assertTrue(heard.log.contains("cmd toggle"))
        pass(5_000); a.link.remote.hear()
        assertTrue("shown playing while the tablet answers", a.store.value.playback.playing)
        assertFalse(a.link.remote.left.value)
        a.link.remote.end(false)
    }

    /** 12-23: the phone comes back after it was lost: nothing changes here by itself; picked in the list, it is controlled again. */
    @Test fun aLostDevicePickedAgainInTheListIsControlledAgain() {
        val a = app
        val mine = hub(me)
        a.link.hubForTest(mine)
        val playing = LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("ytm", "abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)),
            positionMs = 30_000, playing = true, atMs = System.currentTimeMillis())
        val remote = a.link.remote
        val fold = Peer("foldfold01", "Z Fold6", "FOLDABLE")
        remote.begin(fold, playing)
        a.link.listener.onGone(fold)
        assertTrue(remote.lost)

        val (back, heard) = other("foldfold01", "Z Fold6", "FOLDABLE", title = "群青")
        wire(mine, back)
        assertTrue("not by itself", remote.lost)
        assertFalse(a.store.value.playback.playing)
        assertFalse(heard.log.contains("watch true"))

        // (as a tap on its row does)
        val pick = com.oneuibook.siren.next.output.OutputPick(a)
        val row = com.oneuibook.siren.next.output.Outputs.rows(a.store.value.output, emptyList(), null, null, null, spotify = false,
            sirens = mine.peers.value, sirenLost = remote.lost).first { it is com.oneuibook.siren.next.output.Outputs.Row.Siren }
        pick.pick(row, null)
        pump()
        assertFalse(remote.lost)
        assertTrue("it is asked what it plays: " + heard.log, heard.log.contains("watch true"))
        assertTrue("no song is sent to it", heard.log.none { it.startsWith("take") })
        back.state(me, playing.copy(songs = listOf(LinkSong("ytm", "bbcdefghijk", "群青", "YOASOBI", durationMs = 248_000))))
        pump()
        assertEquals("群青", a.store.value.track!!.title)
        assertTrue(a.store.value.playback.playing)
        a.play.toggle()
        pump()
        assertTrue("its buttons go there again", heard.log.contains("cmd toggle"))
        remote.end(false)
    }

    /** A remote's buttons do here what the same buttons here do. */
    @Test fun aRemotesButtonsWorkThePlayerHere() {
        val a = app
        val mine = hub(me)
        a.link.hubForTest(mine)
        val (tab, _) = other("tabtabtab1", "탭 S10+", "TABLET")
        wire(mine, tab)
        sharedPlaylistHere()
        tab.watch(me, true)
        val shuffled = a.store.value.shuffle
        tab.cmd(me, "shuffle"); pump()
        assertEquals(!shuffled, a.store.value.shuffle)
        tab.cmd(me, "shuffle"); pump()
        assertEquals(shuffled, a.store.value.shuffle)
        val repeat = a.store.value.repeat
        tab.cmd(me, "repeat"); pump()
        assertEquals(com.oneuibook.siren.next.playback.PlayRouter.nextRepeat(repeat), a.store.value.repeat)
        tab.cmd(me, "jump", 0); pump()
        assertEquals("the first of the songs after it", 1, a.mixed.index)
        tab.cmd(me, "nonsense", 1); pump()
        assertEquals(1, a.mixed.index)
        a.mixed.clearActive()
    }

    /** What is asked to play on a remote is sent to the device that plays; nothing of it plays here. */
    @Test fun whatIsPlayedOnARemotePlaysOverThere() {
        val a = app
        val mine = hub(me)
        a.link.hubForTest(mine)
        val (tab, heard) = other("tabtabtab1", "탭 S10+", "TABLET", title = "Idol")
        wire(mine, tab)
        a.link.attach(mine.peer("tabtabtab1")!!)
        pump()
        fun sent(what: () -> Unit): LinkSession { heard.lastTake = null; what(); pump(); return heard.lastTake!! }

        var s = sent { a.play.playContext("spotify:album:x", "spotify:track:b", listOf("spotify:track:a", "spotify:track:b"), 0) }
        assertEquals(listOf(LinkSession.SPOTIFY, "ALBUM", "spotify:album:x", 1), listOf(s.owner, s.contextKind, s.contextUri, s.index))
        assertEquals(listOf("a", "b"), s.songs.map { it.id })
        assertTrue(s.playing)
        assertEquals("a remote's own play waits for no answer", "", heard.lastHid)

        val ytm = com.oneuibook.siren.next.local.LocalSong.ofYtm("abcdefghijk", "Idol", "YOASOBI", "", 213_000, "")
        s = sent { a.play.playLocal(listOf(ytm, ytm.copy(ytm = "bbcdefghijk", title = "群青")), 1, "albumkey", "Mix") }
        assertEquals(listOf(LinkSession.DEVICE, "albumkey", "Mix", 1, false), listOf(s.owner, s.contextUri, s.contextName, s.index, s.radio))
        assertEquals("群青", s.current.title)

        s = sent { a.play.playYtmRadio(ytm, "Idol 라디오") }
        assertEquals(listOf(LinkSession.DEVICE, "ytmradio:abcdefghijk", "Idol 라디오", "PLAYLIST", true), listOf(s.owner, s.contextUri, s.contextName, s.contextKind, s.radio))

        val e = UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_YTM, "abcdefghijk", "ytm:abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)
        s = sent { a.link.remote.playMixed(UnifiedPlaylists.Playlist("p1", "괴꽃", tracks = listOf(e, e.copy(source = UnifiedPlaylists.SRC_SPOTIFY,
            id = "4uLU6hMCjMI75M1A2tKUQC", uri = "spotify:track:4uLU6hMCjMI75M1A2tKUQC", title = "群青"))), 1, true) }
        assertEquals(listOf(LinkSession.MIXED, "p1", "괴꽃", 1, true), listOf(s.owner, s.playlistId, s.contextName, s.index, s.shuffle))
        assertEquals(listOf("ytm", "spotify"), s.songs.map { it.src })

        a.link.remote.jump(3); pump()
        assertEquals("cmd jump", heard.log.last())
        assertFalse(a.mixed.isActive || a.local.owns)
        a.link.remote.end(true); pump()
        assertEquals("watch false", heard.log.last())
    }

    /** "이 휴대폰" on a remote: the other device is asked for it, and answers with a hand-over of its own; the remote is over with that. */
    @Test fun aRemoteTakesTheSongBack() {
        val a = app
        val mine = hub(me)
        a.link.hubForTest(mine)
        val (tab, heard) = other("tabtabtab1", "탭 S10+", "TABLET", title = "Idol")
        wire(mine, tab)
        a.link.attach(mine.peer("tabtabtab1")!!)
        pump()
        a.link.giveBack(); pump()
        assertEquals("cmd back", heard.log.last())
        assertTrue("a remote until it comes", a.link.remote.on)
        val s = LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("spotify", "4uLU6hMCjMI75M1A2tKUQC", "Idol", "YOASOBI")), atMs = System.currentTimeMillis())
        tab.take(me, s, back = true, hid = "hand00001", watch = false); pump()
        assertFalse(a.link.remote.on)
        assertEquals("got", heard.log.last())
        assertEquals(OutputDevice.Kind.THIS_PHONE, a.store.value.output.kind)
    }

    /** A song that comes to a device that is another's remote: it is that one's remote no more, and says so. */
    @Test fun aSongHandedToARemoteEndsIt() {
        val a = app
        val mine = hub(me)
        a.link.hubForTest(mine)
        val (tab, tabHeard) = other("tabtabtab1", "탭 S10+", "TABLET", title = "Idol")
        val (fold, foldHeard) = other("foldfold01", "Z Fold6", "FOLDABLE")
        wire(mine, tab); wire(mine, fold)
        a.link.attach(mine.peer("tabtabtab1")!!); pump()
        val s = LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("spotify", "4uLU6hMCjMI75M1A2tKUQC", "Idol", "YOASOBI")), atMs = System.currentTimeMillis())
        fold.take(me, s, hid = "hand00001", watch = true); pump()
        assertFalse(a.link.remote.on)
        assertEquals("watch false", tabHeard.log.last())
        assertEquals("got", foldHeard.log.last())
    }

    /** A remote of this device sends the song on: it goes there, this device is empty after the answer and nobody's remote. */
    @Test fun aRemoteOfThisDeviceSendsTheSongOn() {
        val a = app
        val mine = hub(me)
        a.link.hubForTest(mine)
        val (tab, tabHeard) = other("tabtabtab1", "탭 S10+", "TABLET")
        val (fold, foldHeard) = other("foldfold01", "Z Fold6", "FOLDABLE")
        wire(mine, tab); wire(mine, fold)
        sharedPlaylistHere()
        tab.handTo(me, "foldfold01", done = false); pump()
        assertTrue("not of a device that does not watch this one", foldHeard.log.none { it.startsWith("take") })
        tab.watch(me, true)
        tab.handTo(me, "foldfold01", done = false); pump()
        assertEquals("take Idol back=false watch=false", foldHeard.log.last())
        assertTrue(a.mixed.isActive)
        fold.got(me, foldHeard.lastHid); pump()
        assertFalse(a.mixed.isActive)
        assertFalse(a.link.remote.on)
        assertEquals("hand foldfold01 done=true", tabHeard.log.last())
    }

    /** The device that played is gone; another one picked gets the song as it was last heard. */
    @Test fun aLostSongGoesOnOnAnotherDevice() {
        val a = app
        val mine = hub(me)
        a.link.hubForTest(mine)
        val (fold, heard) = other("foldfold01", "Z Fold6", "FOLDABLE")
        wire(mine, fold)
        val tab = Peer("tabtabtab1", "탭 S10+", "TABLET")
        a.link.remote.begin(tab, LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("ytm", "abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)),
            positionMs = 30_000, playing = true, atMs = System.currentTimeMillis()))
        a.link.listener.onGone(tab)
        a.link.hand(mine.peer("foldfold01")!!); pump()
        assertEquals("take Idol back=false watch=true", heard.log.last())
        assertTrue(heard.lastTake!!.positionMs >= 30_000)
        assertFalse(a.link.remote.on)
        fold.got(me, heard.lastHid); pump()
        assertEquals("Z Fold6", a.link.remote.peer!!.name)
        a.link.remote.end(false)
    }
}
