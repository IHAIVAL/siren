package com.oneuibook.siren.next.link

import com.oneuibook.siren.next.net.NetServer
import org.json.JSONObject

/**
 * The user's music servers on all their Sirens (docs/NETWORK_SOURCES_PLAN.md Q8): each server as a document
 * `ns_<id>`, so a server's songs have the same ids everywhere (liked songs, playlists, handing over). The password never
 * goes along, nor does the trust in a certificate: both are given once on each device. The change made last holds,
 * taking a server away included.
 */
class NetDocs(private val here: Here) : SyncDocs {
    /** The servers of this device, and when each was last changed (0: never, or gone and forgotten). */
    interface Here {
        fun servers(): List<NetServer>
        fun changedAt(id: String): Long
        /** The ones taken away on some device. */
        fun gone(): Collection<String>
        /** [s] from another device: as it is there; this device's password and trusted certificate stay when the place is the same. */
        fun put(s: NetServer, at: Long)
        fun drop(id: String, at: Long)
    }

    private val dirty = LinkedHashSet<String>()

    fun changed(id: String) { synchronized(dirty) { dirty += id } }

    override val prefix = "ns_"
    override fun name(key: String) = prefix + key
    override fun keyOf(doc: JSONObject): String? = doc.optString("key").takeIf { ID.matches(it) }

    override fun candidates(all: Boolean): Collection<String> =
        if (all) (here.servers().map { it.id } + here.gone()).distinct().filter { ID.matches(it) } else synchronized(dirty) { dirty.toList() }

    override fun done() { synchronized(dirty) { dirty.clear() } }

    override fun local(key: String): JSONObject? {
        val at = here.changedAt(key)
        val s = here.servers().firstOrNull { it.id == key }
        if (s == null && key !in here.gone()) return null
        return JSONObject().put("key", key).put("at", at).also { if (s != null) it.put("s", s.copy(pin = "").toJson()) }
    }

    override fun merge(a: JSONObject, b: JSONObject): JSONObject {
        val x = a.optLong("at"); val y = b.optLong("at")
        return if (x != y) { if (x > y) a else b } else if (a.toString() >= b.toString()) a else b
    }

    override fun apply(key: String, doc: JSONObject) {
        val at = doc.optLong("at")
        val o = doc.optJSONObject("s") ?: return here.drop(key, at)
        // (a kind this Siren doesn't know, or not a server: not taken in)
        val s = NetServer.of(o)?.takeIf { it.id == key && it.kind in NetServer.KINDS && it.host.isNotEmpty() } ?: return
        here.put(s.copy(pin = ""), at)
    }

    private companion object { val ID = Regex("[0-9a-f]{8}") }
}
