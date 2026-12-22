package com.oneuibook.siren.next.link.old

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Siren 링크 §4: two devices' hubs over an in-memory way: who is there, each kind delivered, strangers and replays dropped. */
@RunWith(RobolectricTestRunner::class)
class LinkHubTest {
    private var now = 5_000_000L
    private val code = "23456789ABCDEFGHJKLM"
    private fun hub(id: String, c: String = code) = LinkHub(id, LinkCrypto(LinkCode.key(c), LinkCode.group(c)), { now })

    /** Frames wait in a queue until [pump]. */
    private val queue = ArrayDeque<() -> Unit>()
    private fun pump() { while (queue.isNotEmpty()) queue.removeFirst()() }

    private inner class End(val hub: LinkHub) : LinkHub.Conn {
        lateinit var other: End
        var closed = false
        val sent = ArrayList<ByteArray>()
        override fun send(frame: ByteArray) { sent += frame; if (!closed) queue += { if (!other.closed) other.hub.received(other, frame) } }
        override fun close() { closed = true }
    }

    private fun wire(a: LinkHub, b: LinkHub): Pair<End, End> {
        val x = End(a); val y = End(b)
        x.other = y; y.other = x
        a.opened(x); b.opened(y)
        pump()
        return x to y
    }

    private class Heard : LinkHub.Listener {
        val log = ArrayList<String>()
        override fun onTake(from: Peer, s: LinkSession, back: Boolean) { log += "take ${from.id} ${s.current.title} back=$back" }
        override fun onState(from: Peer, s: LinkSession) { log += "state ${from.id} ${s.playing}" }
        override fun onWatch(from: Peer, on: Boolean) { log += "watch ${from.id} $on" }
        override fun onCmd(from: Peer, cmd: String, arg: Long) { log += "cmd ${from.id} $cmd $arg" }
        override fun onGone(p: Peer) { log += "gone ${p.id}" }
    }

    private val song = LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("ytm", "abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)))

    @Test fun bothSeeEachOtherAndEveryKindArrives() {
        val a = hub("aaaaaaaa1"); val b = hub("bbbbbbbb2")
        a.me = Peer("aaaaaaaa1", "폴드 울트라", "FOLDABLE")
        b.me = Peer("bbbbbbbb2", "탭 S10+", "TABLET", title = "Idol", playing = true)
        val heardB = Heard().also { b.listener = it }
        val heardA = Heard().also { a.listener = it }
        wire(a, b)
        assertEquals(listOf("탭 S10+"), a.peers.value.map { it.name })
        assertTrue(a.peers.value.single().playing)
        assertEquals(listOf("폴드 울트라"), b.peers.value.map { it.name })

        a.take("bbbbbbbb2", song); a.watch("bbbbbbbb2", true); a.cmd("bbbbbbbb2", "seek", 42_000)
        b.state("aaaaaaaa1", song.copy(playing = false))
        pump()
        assertEquals(listOf("take aaaaaaaa1 Idol back=false", "watch aaaaaaaa1 true", "cmd aaaaaaaa1 seek 42000"), heardB.log)
        assertEquals(listOf("state bbbbbbbb2 false"), heardA.log)

        // (a change of what plays reaches the other side)
        b.me = b.me.copy(title = "Racing Into The Night")
        pump()
        assertEquals("Racing Into The Night", a.peers.value.single().title)
    }

    /** 2.11.0 (Prism's handoff): a hand-over's id and whether the sender watches, its answer, and a remote's "hand there". */
    @Test fun aHandOverItsAnswerAndARemotesAskArrive() {
        val a = hub("aaaaaaaa1"); val b = hub("bbbbbbbb2")
        a.me = Peer("aaaaaaaa1", "S20"); b.me = Peer("bbbbbbbb2", "탭 S10+", "TABLET")
        val logA = ArrayList<String>(); val logB = ArrayList<String>()
        b.listener = object : LinkHub.Listener {
            override fun onHandOver(from: Peer, s: LinkSession, back: Boolean, hid: String, watch: Boolean) { logB += "take ${s.current.title} $back $hid $watch" }
            override fun onHand(from: Peer, to: String, done: Boolean) { logB += "hand $to $done" }
        }
        a.listener = object : LinkHub.Listener {
            override fun onGot(from: Peer, hid: String) { logA += "got ${from.id} $hid" }
            override fun onHand(from: Peer, to: String, done: Boolean) { logA += "hand $to $done" }
        }
        wire(a, b)
        a.take("bbbbbbbb2", song, back = true, hid = "h1234", watch = false)
        a.handTo("bbbbbbbb2", "cccccccc3")
        b.got("aaaaaaaa1", "h1234")
        b.handTo("aaaaaaaa1", "cccccccc3", done = true)
        // (not a device id: dropped)
        b.handTo("aaaaaaaa1", "../x")
        pump()
        assertEquals(listOf("take Idol true h1234 false", "hand cccccccc3 false"), logB)
        assertEquals(listOf("got bbbbbbbb2 h1234", "hand cccccccc3 true"), logA)
    }

    @Test fun aDeviceWithAnotherCodeIsNeverListed() {
        val a = hub("aaaaaaaa1"); val stranger = hub("cccccccc3", "23456789ABCDEFGHJKLN")
        val heard = Heard().also { a.listener = it }
        val (_, y) = wire(a, stranger)
        stranger.take("aaaaaaaa1", song)
        stranger.send("aaaaaaaa1", LinkWire.CMD, org.json.JSONObject().put("c", "toggle"))
        pump()
        assertTrue(a.peers.value.isEmpty())
        assertTrue(stranger.peers.value.isEmpty())
        assertTrue(heard.log.isEmpty())
        assertTrue(y.sent.isNotEmpty())
    }

    @Test fun aFrameSentAgainIsDropped() {
        val a = hub("aaaaaaaa1"); val b = hub("bbbbbbbb2")
        val heard = Heard().also { b.listener = it }
        val (x, y) = wire(a, b)
        a.cmd("bbbbbbbb2", "next")
        pump()
        val frame = x.sent.last()
        b.received(y, frame)
        b.received(y, frame)
        assertEquals(listOf("cmd aaaaaaaa1 next 0"), heard.log)
    }

    @Test fun aSilentWayIsClosedAndTheDeviceGone() {
        val a = hub("aaaaaaaa1"); val b = hub("bbbbbbbb2")
        val heard = Heard().also { a.listener = it }
        val (x, _) = wire(a, b)
        assertEquals(1, a.peers.value.size)
        now += LinkHub.SILENT_MS + 1
        a.tick()
        assertTrue(x.closed)
        assertTrue(a.peers.value.isEmpty())
        assertEquals(listOf("gone bbbbbbbb2"), heard.log)
        assertFalse(a.send("bbbbbbbb2", LinkWire.CMD, org.json.JSONObject()))
    }

    @Test fun aSecondWayToTheSameDeviceReplacesTheFirst() {
        val a = hub("aaaaaaaa1"); val b = hub("bbbbbbbb2")
        val (x1, _) = wire(a, b)
        val (x2, _) = wire(a, b)
        assertTrue(x1.closed)
        assertFalse(x2.closed)
        assertEquals(1, a.peers.value.size)
    }

    @Test fun sessionsSurviveTheWire() {
        val s = LinkSession(LinkSession.MIXED, "PLAYLIST", "드라이브", "upl:p1", "", "p1",
            listOf(LinkSong("spotify", "4uLU6hMC", "A", "B", "C", 1000, "https://i/x.jpg", "USX1", "al1", "ar1"),
                LinkSong("local", "42", "D", "E", uri = "content://media/external/audio/media/42")),
            1, 33_000, true, true, "all", 123, false, "aaaaaaaa1")
        assertEquals(s, LinkWire.session(org.json.JSONObject(LinkWire.json(s).toString())))
        // (unknown owners, sources and empty lists are not sessions)
        assertEquals(null, LinkWire.session(LinkWire.json(s).put("owner", "x")))
        assertEquals(null, LinkWire.session(LinkWire.json(s.copy(songs = listOf(LinkSong("apple", "1", "", ""))))))
    }
}
