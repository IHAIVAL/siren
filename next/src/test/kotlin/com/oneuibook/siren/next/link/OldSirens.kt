package com.oneuibook.siren.next.link

import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.core.ffi.LinkCarrier
import com.oneuibook.siren.next.core.ffi.Peer
import com.oneuibook.siren.next.link.old.LinkCode
import com.oneuibook.siren.next.link.old.LinkCrypto
import com.oneuibook.siren.next.link.old.LinkHub
import com.oneuibook.siren.next.link.old.LinkSession
import org.json.JSONObject
import com.oneuibook.siren.next.link.old.Peer as OldPeer

/**
 * The user's other devices in a test of the whole app: Sirens of a version before the link moved to the core, their talk the
 * Kotlin it was (link/old), on ways of the test's own to this app's link. No network.
 *
 * Frames wait until [pump]. (The main looper is not run: the whole app's start-up work waiting there needs services
 * Robolectric doesn't have; the hand-over itself answers and acts at once, on the frame.)
 */
internal class OldSirens(private val app: SirenApp, private val wall: () -> Long = System::currentTimeMillis) : LinkCarrier {
    private val queue = ArrayDeque<() -> Unit>()
    private val there = HashMap<ULong, Device>()
    private var ways = 0uL
    val me: String get() = app.link.myId

    init {
        app.link.wall = wall
        app.link.core.carry(this, CODE.toByteArray())
    }

    fun pump() { while (queue.isNotEmpty()) queue.removeFirst()() }
    override fun frame(way: ULong, frame: ByteArray) { there[way]?.let { d -> queue += { d.hub.received(d, frame) } } }
    override fun close(way: ULong) {}

    /** A device in reach, playing [title] when there is one. [connect]: what its players are called on Spotify Connect. */
    fun device(id: String, name: String, form: String, title: String = "", connect: String = ""): Device =
        Device(id).also { d -> d.hub.me = OldPeer(id, name, form, title = title, playing = title.isNotEmpty(), spotifyName = connect); d.connect() }

    inner class Device(private val id: String) : LinkHub.Conn, LinkHub.Listener {
        val hub = LinkHub(id, LinkCrypto(LinkCode.key(CODE), LinkCode.group(CODE)), wall).also { it.listener = this }
        private var way = 0uL
        /** What it heard, in order. */
        val log = ArrayList<String>()
        var lastHid = ""
        var lastTake: LinkSession? = null
        var lastArg = 0L
        var sync: (kind: String, body: JSONObject) -> Unit = { _, _ -> }

        fun connect() {
            way = ++ways
            there[way] = this
            hub.opened(this)
            app.link.core.opened(way)
            pump()
        }
        /** It closes the way to this device. */
        fun leave() { app.link.core.closed(way) }
        /** It as this app lists it. */
        val row: Peer get() = app.link.peers.value.first { it.id == id }
        /** This app is its remote and is told that it plays [s]. */
        fun shows(s: LinkSession) {
            app.link.attach(row)
            pump()
            says(s)
        }
        fun says(s: LinkSession) { hub.state(me, s); pump() }

        override fun send(frame: ByteArray) { queue += { app.link.core.received(way, frame) } }
        override fun close() {}
        override fun onHandOver(from: OldPeer, s: LinkSession, back: Boolean, hid: String, watch: Boolean) {
            lastHid = hid; lastTake = s
            log += "take ${s.current.title} back=$back watch=$watch"
        }
        override fun onGot(from: OldPeer, hid: String) { log += "got" }
        override fun onHand(from: OldPeer, to: String, done: Boolean) { log += "hand $to done=$done" }
        override fun onWatch(from: OldPeer, on: Boolean) { log += "watch $on" }
        override fun onCmd(from: OldPeer, cmd: String, arg: Long) { log += "cmd $cmd"; lastArg = arg }
        override fun onSync(p: OldPeer, kind: String, body: JSONObject) { sync(kind, body) }
    }

    private companion object { const val CODE = "23456789ABCDEFGHJKLM" }
}
