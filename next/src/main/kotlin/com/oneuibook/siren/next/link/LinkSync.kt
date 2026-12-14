package com.oneuibook.siren.next.link

import android.util.Base64
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Siren 링크 L3 / L3b over the same link as the hand-over (user 12-14 "근데 너무 복잡한디" → "1": no Google sign-in, no
 * Drive; the paired Sirens put their things together whenever they see each other on the same Wi-Fi). No server: a
 * device that was away catches up the next time both are on.
 *
 *  - When a device is found ([hello]): each tells the other a digest (`dig`: every document's name and hash). A device
 *    sends back each document of its own whose hash differs or that the other lacks (`doc`).
 *  - A change here ([push]): the changed documents go to every device found.
 *  - A document received ([doc]): put together with this device's ([SyncDocs.merge], the same in any order), kept; when
 *    the result differs from what came, it goes back, so the sender gets this side's changes too. Both end the same.
 *
 * A document travels gzipped (the liked songs can be thousands of rows) inside the sealed frame; one bigger than
 * [MAX_DOC] is not sent. Not thread-safe: the glue runs it on one thread of its own; [send] may post to the hub's.
 */
class LinkSync(
    private val kinds: List<SyncDocs>,
    /** To one device: false when it is not reachable. */
    private val send: (to: String, kind: String, body: JSONObject) -> Unit,
) {
    /** How many documents came and changed something here, and from which device last ([lastFrom]). */
    var got = 0
        private set
    var lastFrom = ""
        private set

    /** Every document here, by name: its hash. */
    fun digest(): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (k in kinds) {
            k.prepare()
            for (key in k.candidates(true)) k.local(key)?.let { out[k.name(key)] = hash(it.toString()) }
        }
        return out
    }

    /** A device was found: it gets this one's digest. */
    fun hello(peer: String) {
        val d = JSONObject()
        digest().forEach { (n, h) -> d.put(n, h) }
        send(peer, LinkWire.DIG, JSONObject().put("d", d))
    }

    /** [from]'s digest: what it lacks or holds otherwise goes to it. */
    fun digest(from: String, theirs: JSONObject?) {
        if (theirs == null) return
        for (k in kinds) {
            k.prepare()
            for (key in k.candidates(true)) {
                val l = k.local(key) ?: continue
                val text = l.toString()
                val n = k.name(key)
                if (theirs.optString(n) != hash(text)) sendDoc(from, n, text)
            }
        }
    }

    /** What changed here goes to [peers] (and is forgotten: a device not found now gets it from the digest later). */
    fun push(peers: Collection<String>) {
        for (k in kinds) {
            val keys = k.candidates(false)
            k.done()
            if (peers.isEmpty()) continue
            for (key in keys) {
                val text = k.local(key)?.toString() ?: continue
                for (p in peers) sendDoc(p, k.name(key), text)
            }
        }
    }

    /** A document from [from]. */
    fun doc(from: String, body: JSONObject) {
        val name = body.optString("n")
        val kind = kinds.firstOrNull { name.startsWith(it.prefix) } ?: return
        val r = unzip(body.optString("z")) ?: return
        val key = kind.keyOf(r) ?: return
        if (kind.name(key) != name) return
        val l = kind.local(key)
        val m = if (l == null) r else kind.merge(l, r)
        val text = m.toString()
        if (l == null || l.toString() != text) { kind.apply(key, m); got++; lastFrom = from }
        if (text != r.toString()) sendDoc(from, name, text)
    }

    private fun sendDoc(to: String, name: String, text: String) {
        val z = zip(text)
        if (z.length > MAX_DOC) return
        send(to, LinkWire.DOC, JSONObject().put("n", name).put("z", z))
    }

    companion object {
        /** Most characters of one gzipped document (the link's frames are at most 1 MiB, LinkNet.MAX_FRAME). */
        const val MAX_DOC = 700_000

        fun hash(s: String): String = MessageDigest.getInstance("SHA-1").digest(s.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

        fun zip(s: String): String {
            val b = ByteArrayOutputStream()
            GZIPOutputStream(b).use { it.write(s.toByteArray(Charsets.UTF_8)) }
            return Base64.encodeToString(b.toByteArray(), Base64.NO_WRAP)
        }

        /** At most 16 MB unpacked (a bad or hostile document is dropped). */
        fun unzip(z: String): JSONObject? = runCatching {
            val bytes = Base64.decode(z, Base64.NO_WRAP)
            GZIPInputStream(ByteArrayInputStream(bytes)).use { inp ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = inp.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > 16 * 1024 * 1024) return null
                }
                JSONObject(out.toString("UTF-8"))
            }
        }.getOrNull()
    }
}
