package com.oneuibook.siren.next.link

import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.playlist.MixedQueue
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
import org.robolectric.shadows.ShadowLooper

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

    private val queue = ArrayDeque<() -> Unit>()
    private fun pump() {
        repeat(20) {
            while (queue.isNotEmpty()) queue.removeFirst()()
            ShadowLooper.idleMainLooper()
            if (queue.isEmpty()) return
        }
    }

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
        assertTrue(app.mixed.restore(MixedQueue.Saved("p1", pl.tracks.map { it.uri }, listOf(0, 1), 0, false), pl, null))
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

    @Test fun noAnswerChangesNothingHere() {
        val a = app
        val mine = hub(me)
        a.link.hubForTest(mine)
        val (tab, heard) = other("tabtabtab1", "탭 S10+", "TABLET")
        wire(mine, tab)
        sharedPlaylistHere()
        a.link.hand(mine.peer("tabtabtab1")!!)
        pump()
        tab.got(me, "someotherhandover")
        pump()
        ShadowLooper.idleMainLooper(Link.GOT_MS + 100, java.util.concurrent.TimeUnit.MILLISECONDS)
        assertTrue("it plays on here", a.mixed.isActive)
        assertFalse(a.link.remote.on)
        // (a late "got" after the wait is over moves nothing either)
        tab.got(me, heard.lastHid)
        pump()
        assertTrue(a.mixed.isActive)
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
}
