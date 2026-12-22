package com.oneuibook.siren.next.link

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.security.SecureRandom

/**
 * The group's talk, whatever carries it (on the same Wi-Fi: [LinkNet]'s sockets): who is there, sealing and opening
 * every message, dropping what is not the group's or comes again, and handing each kind to [Listener]. Everything runs
 * on one thread (the app's main thread); the carrier posts to it.
 *
 * A frame is the sender's device id (one byte of length, then the id) and the sealed box ([LinkCrypto]).
 */
class LinkHub(
    private val myId: String,
    private val crypto: LinkCrypto,
    /** Wall clock, ms: messages are stamped with it and checked against it. */
    private val clock: () -> Long,
    private val random: SecureRandom = SecureRandom(),
) {
    /** One way to one other device. */
    interface Conn {
        fun send(frame: ByteArray)
        fun close()
    }

    interface Listener {
        fun onTake(from: Peer, s: LinkSession, back: Boolean) {}
        /**
         * 2.11.0: a `take` with its hand-over id [hid] (answer it with [got]; "" from a remote's own new play) and whether
         * the sender becomes this device's remote ([watch]). By default the plain [onTake].
         */
        fun onHandOver(from: Peer, s: LinkSession, back: Boolean, hid: String, watch: Boolean) = onTake(from, s, back)
        /** 2.11.0: [from] has the hand-over [hid] (Prism's ack): the sender stops now. */
        fun onGot(from: Peer, hid: String) {}
        /**
         * 2.11.0: a remote asks the device it controls to hand its song to [to]; [done]: that device says it did (sent to
         * its remotes, which follow the song).
         */
        fun onHand(from: Peer, to: String, done: Boolean) {}
        fun onState(from: Peer, s: LinkSession) {}
        fun onWatch(from: Peer, on: Boolean) {}
        fun onCmd(from: Peer, cmd: String, arg: Long) {}
        /** [p] is no longer reachable. */
        fun onGone(p: Peer) {}
        /** L3: [p]'s sync message ([LinkWire.DIG] / [LinkWire.DOC]) for [LinkSync]. */
        fun onSync(p: Peer, kind: String, body: JSONObject) {}
    }

    var listener: Listener = object : Listener {}

    private class Link(val conn: Conn, var peer: Peer? = null, var heard: Long)

    private val links = ArrayList<Link>()
    private val replay = LinkCrypto.Replay(clock)
    private val flow = MutableStateFlow<List<Peer>>(emptyList())

    /** The other devices of the group reachable now, by name. */
    val peers: StateFlow<List<Peer>> = flow

    /** This device as it tells the others (set by [Link]); a change goes to everyone. */
    var me: Peer = Peer(myId, "")
        set(v) {
            val changed = v != field
            field = v
            if (changed) links.filter { it.peer != null }.forEach { sendTo(it, LinkWire.HERE, JSONObject().put("p", LinkWire.json(v))) }
        }

    fun peer(id: String): Peer? = flow.value.firstOrNull { it.id == id }

    /** A new way to a device (dialled or taken): it is told who this one is at once. */
    fun opened(c: Conn) {
        val l = Link(c, null, clock())
        links += l
        sendTo(l, LinkWire.HERE, JSONObject().put("p", LinkWire.json(me)))
    }

    fun closed(c: Conn) {
        val l = links.firstOrNull { it.conn === c } ?: return
        links.remove(l)
        val p = l.peer ?: return
        if (links.none { it.peer?.id == p.id }) { publish(); listener.onGone(p) }
    }

    /** A frame from [c]. */
    fun received(c: Conn, frame: ByteArray) {
        val l = links.firstOrNull { it.conn === c } ?: return
        if (frame.isEmpty()) return
        val n = frame[0].toInt() and 0xff
        if (frame.size < 1 + n) return
        val from = String(frame, 1, n, Charsets.US_ASCII)
        if (!Peer.validId(from) || from == myId) return
        val plain = crypto.open(from, frame.copyOfRange(1 + n, frame.size)) ?: return
        val o = runCatching { JSONObject(String(plain, Charsets.UTF_8)) }.getOrNull() ?: return
        if (!replay.fresh(o.optLong("mid"), o.optLong("ts"))) return
        val kind = o.optString("k")
        if (kind == LinkWire.HERE) {
            val p = LinkWire.peer(o.optJSONObject("p"))?.takeIf { it.id == from } ?: return
            val first = l.peer == null
            l.peer = p
            l.heard = clock()
            // (one way per device: an older one to the same device goes)
            if (first) links.filter { it !== l && it.peer?.id == from }.forEach { links.remove(it); it.conn.close() }
            publish()
            return
        }
        val p = l.peer?.takeIf { it.id == from } ?: return
        l.heard = clock()
        when (kind) {
            LinkWire.TAKE -> LinkWire.session(o.optJSONObject("s"))?.let {
                listener.onHandOver(p, it, o.optBoolean("back"), o.optString("hid").take(32), o.optBoolean("watch", true))
            }
            LinkWire.GOT -> o.optString("hid").takeIf { it.isNotEmpty() }?.let { listener.onGot(p, it.take(32)) }
            LinkWire.HAND -> o.optString("to").takeIf { Peer.validId(it) }?.let { listener.onHand(p, it, o.optBoolean("done")) }
            LinkWire.STATE -> LinkWire.session(o.optJSONObject("s"))?.let { listener.onState(p, it) }
            LinkWire.WATCH -> listener.onWatch(p, o.optBoolean("on"))
            LinkWire.CMD -> listener.onCmd(p, o.optString("c"), o.optLong("arg"))
            LinkWire.DIG, LinkWire.DOC -> listener.onSync(p, kind, o)
        }
    }

    fun take(to: String, s: LinkSession, back: Boolean = false, hid: String = "", watch: Boolean = true) =
        send(to, LinkWire.TAKE, JSONObject().put("s", LinkWire.json(s)).put("back", back).put("hid", hid).put("watch", watch))
    fun got(to: String, hid: String) = send(to, LinkWire.GOT, JSONObject().put("hid", hid))
    fun handTo(to: String, target: String, done: Boolean = false) = send(to, LinkWire.HAND, JSONObject().put("to", target).put("done", done))
    fun state(to: String, s: LinkSession) = send(to, LinkWire.STATE, JSONObject().put("s", LinkWire.json(s)))
    fun watch(to: String, on: Boolean) = send(to, LinkWire.WATCH, JSONObject().put("on", on))
    fun cmd(to: String, cmd: String, arg: Long = 0) = send(to, LinkWire.CMD, JSONObject().put("c", cmd).put("arg", arg))

    /** False when [to] is not reachable now. */
    fun send(to: String, kind: String, body: JSONObject): Boolean {
        val l = links.lastOrNull { it.peer?.id == to } ?: return false
        sendTo(l, kind, body)
        return true
    }

    /**
     * Every [TICK_MS]: a word to each device so a way that died without closing is found; one not heard from for
     * [SILENT_MS] is closed.
     */
    fun tick() {
        val now = clock()
        links.filter { now - it.heard > SILENT_MS }.forEach { it.conn.close(); closed(it.conn) }
        links.filter { it.peer != null }.forEach { sendTo(it, PING, JSONObject()) }
    }

    /**
     * The way to [id] is closed when nothing came on it for [ms]: the device a remote shows as playing sends its state
     * every few seconds, so its silence says much sooner than [SILENT_MS] that it left the Wi-Fi without a word.
     */
    fun check(id: String, ms: Long) {
        val now = clock()
        links.filter { it.peer?.id == id && now - it.heard > ms }.forEach { it.conn.close(); closed(it.conn) }
    }

    /** Every way closed (the link switched off, the Wi-Fi gone). */
    fun closeAll() {
        val all = ArrayList(links)
        all.forEach { it.conn.close(); closed(it.conn) }
    }

    private fun sendTo(l: Link, kind: String, body: JSONObject) {
        body.put("k", kind).put("ts", clock()).put("mid", random.nextLong())
        val box = crypto.seal(myId, body.toString().toByteArray(Charsets.UTF_8))
        val id = myId.toByteArray(Charsets.US_ASCII)
        runCatching { l.conn.send(byteArrayOf(id.size.toByte()) + id + box) }
    }

    private fun publish() {
        flow.value = links.mapNotNull { it.peer }.distinctBy { it.id }.sortedBy { it.name.lowercase() }
    }

    companion object {
        const val PING = "ping"
        const val TICK_MS = 15_000L
        const val SILENT_MS = 50_000L
    }
}
