package com.oneuibook.siren.next.golden

import com.oneuibook.siren.next.link.old.LinkCode
import com.oneuibook.siren.next.link.old.LinkCrypto
import com.oneuibook.siren.next.link.old.LinkHub
import com.oneuibook.siren.next.link.old.LinkPair
import com.oneuibook.siren.next.link.old.LinkSession
import com.oneuibook.siren.next.link.old.Peer
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom

/**
 * Siren 링크's talk itself (docs/RUST_PC_PLAN.md RC6), written down before it moved: who is there, what is said and heard,
 * the seal around it and the pairing's sums. What the devices do with it is in LinkHandOverTest and LinkRemoteTest.
 */
internal val linkTalkTopics = listOf(
    Steps("link/hub", "LinkHub (what is sent to each way without its number and time; what the app is told; the devices there)", start = ::Talk),
    Calls("link/seal", "LinkCrypto.seal (a nonce given), open") {
        val c = LinkCrypto(unhex(it.getString("key")), it.getString("group"), Bytes(unhex(it.getString("nonce"))))
        val box = c.seal(it.getString("from"), unhex(it.getString("plain")))
        val opened = LinkCrypto(unhex(it.text("openKey") ?: it.getString("key")), it.text("openGroup") ?: it.getString("group"))
            .open(it.text("openFrom") ?: it.getString("from"), it.text("box")?.let(::unhex) ?: box)
        mapOf("box" to hex(box), "opened" to opened?.let(::hex))
    },
    Calls("link/pair", "LinkPair.normalize, format, bits, commit (H and J over a bit)") {
        val code = LinkPair.normalize(it.getString("typed"))
        mapOf("code" to code, "shown" to code?.let(LinkPair::format), "bits" to code?.let { c -> LinkPair.bits(c).joinToString("") },
            "commits" to code?.let { _ ->
                val n = unhex(it.getString("nonce")); val a = unhex(it.getString("own")); val b = unhex(it.getString("other"))
                listOf("H" to 0, "H" to 1, "J" to 0, "J" to 1).map { (role, bit) -> hex(LinkPair.commit(n, role, a, b, bit)) }
            })
    },
)

/** Gives [bytes] whatever is asked. */
private class Bytes(private val bytes: ByteArray) : SecureRandom() {
    override fun nextBytes(b: ByteArray) { bytes.copyInto(b, 0, 0, b.size) }
}

/**
 * One device's hub. `in`: `id`, `code`, `now`. Steps: `open` / `closed` / `hear` name a way (`way`); `hear` has the message
 * (`say`, its `mid` and `ts` in it) of device `from`, sealed with the group's code unless `code` names another, or cut
 * short (`cut`), or as raw bytes (`raw`); `me`, `send`, `take`, `got`, `hand`, `state`, `watch`, `cmd`, `pass` (ms),
 * `tick`, `check`, `closeAll`.
 */
private class Talk(o: JSONObject) : Steps.Player {
    private var now = o.getLong("now")
    private val id = o.getString("id")
    private val code = o.getString("code")
    private fun crypto(c: String) = LinkCrypto(LinkCode.key(c), LinkCode.group(c))
    private val hub = LinkHub(id, crypto(code), { now })
    private val ways = LinkedHashMap<String, Way>()
    private val did = ArrayList<List<Any>>()
    private fun note(vararg what: Any) { did.add(what.toList()) }

    private inner class Way(val name: String) : LinkHub.Conn {
        override fun send(frame: ByteArray) {
            val n = frame[0].toInt()
            val from = String(frame, 1, n)
            val m = JSONObject(String(crypto(code).open(from, frame.copyOfRange(1 + n, frame.size))!!))
            check(from == id && m.getLong("ts") == now)
            m.remove("ts"); m.remove("mid")
            note("sent", name, m)
        }
        override fun close() { note("close", name) }
    }

    init {
        hub.listener = object : LinkHub.Listener {
            override fun onHandOver(from: Peer, s: LinkSession, back: Boolean, hid: String, watch: Boolean) { note("take", from.id, s, back, hid, watch) }
            override fun onGot(from: Peer, hid: String) { note("got", from.id, hid) }
            override fun onHand(from: Peer, to: String, done: Boolean) { note("hand", from.id, to, done) }
            override fun onState(from: Peer, s: LinkSession) { note("state", from.id, s) }
            override fun onWatch(from: Peer, on: Boolean) { note("watch", from.id, on) }
            override fun onCmd(from: Peer, cmd: String, arg: Long) { note("cmd", from.id, cmd, arg) }
            override fun onGone(p: Peer) { note("gone", p.id) }
            override fun onSync(p: Peer, kind: String, body: JSONObject) { note("sync", p.id, kind, body) }
        }
    }

    override fun step(s: JSONObject): Map<String, Any?> {
        did.clear()
        val to = s.text("to").orEmpty()
        var ok: Boolean? = null
        when (s.getString("do")) {
            "open" -> hub.opened(Way(s.getString("way")).also { ways[it.name] = it })
            "closed" -> hub.closed(ways.getValue(s.getString("way")))
            "hear" -> hub.received(ways.getValue(s.getString("way")), s.text("raw")?.let(::unhex) ?: frame(s))
            "me" -> hub.me = s.one("me")
            "send" -> ok = hub.send(to, s.getString("kind"), JSONObject(s.getJSONObject("body").toString()))
            "take" -> ok = hub.take(to, s.one("s"), s.optBoolean("back"), s.optString("hid"), s.optBoolean("watch", true))
            "got" -> ok = hub.got(to, s.getString("hid"))
            "hand" -> ok = hub.handTo(to, s.getString("target"), s.optBoolean("done"))
            "state" -> ok = hub.state(to, s.one("s"))
            "watch" -> ok = hub.watch(to, s.getBoolean("on"))
            "cmd" -> ok = hub.cmd(to, s.getString("cmd"), s.optLong("arg"))
            "pass" -> now += s.getLong("ms")
            "tick" -> hub.tick()
            "check" -> hub.check(s.getString("id"), s.getLong("ms"))
            "closeAll" -> hub.closeAll()
            else -> error("no such step")
        }
        return linkedMapOf<String, Any?>("did" to JSONArray().also { a -> did.forEach { a.put(GoldenJson.encode(it)) } }, "peers" to hub.peers.value).also { m -> ok?.let { m["ok"] = it } }
    }

    private fun frame(s: JSONObject): ByteArray {
        val from = s.getString("from")
        val box = crypto(s.text("code") ?: code).seal(s.text("sealedAs") ?: from, (s.text("text") ?: s.getJSONObject("say").toString()).toByteArray())
        val f = byteArrayOf(from.length.toByte()) + from.toByteArray() + box
        return if (s.has("cut")) f.copyOf(f.size - s.getInt("cut")) else f
    }
}
