package com.oneuibook.siren.next.link

import com.oneuibook.siren.next.lyrics.LyricOffsets
import com.oneuibook.siren.next.lyrics.LyricsPins
import com.oneuibook.siren.next.state.TrackId
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/**
 * Siren 링크 L3b (user card 12-14 00:28 KST "가사 연결·보정까지"): each song's lyrics linked by hand ([LyricsPins], with "no
 * lyrics") and its timing ([LyricOffsets]: the shift, "가사 여기서 시작") as documents `ly_<hash>` for the
 * user's other Sirens ([LinkSync]). Settings stay on
 * each device.
 *
 * The two parts go apart: each is the one set last ([pinAt], [offAt]). A link taken back, or a timing put back, is a
 * change too, so the times of those are kept here in [stampFile] (the link file holds its own time).
 *
 * [onMain]: the shown timing is Compose state; [shown]: a song's link came from another device (its lyrics are read
 * again when it is the one playing).
 */
class LyricDocs(
    private val pins: LyricsPins,
    private val offsets: LyricOffsets,
    private val stampFile: File,
    private val onMain: (Runnable) -> Unit,
    private val shown: (TrackId) -> Unit = {},
    private val now: () -> Long = System::currentTimeMillis,
) : SyncDocs {
    companion object {
        const val PREFIX = "ly_"
        const val FORMAT = 1

        private fun later(at1: Long, v1: String, at2: Long, v2: String) = if (at1 != at2) at1 > at2 else v1 >= v2
    }

    private val lock = Any()
    /** key → when the link was taken back here / elsewhere. */
    private val pinGone = HashMap<String, Long>()
    /** key → when the timing was last set. */
    private val offAt = HashMap<String, Long>()
    private val dirty = LinkedHashSet<String>()
    private var loaded = false

    /** Called by [LyricsPins.changed] / [LyricOffsets.changed]: the song goes to the others. */
    fun pinChanged(key: String) = synchronized(lock) {
        load()
        if (pins.raw(key) == null) pinGone[key] = now() else pinGone.remove(key)
        dirty += key; save()
    }

    fun offsetChanged(id: TrackId) = synchronized(lock) {
        load()
        offAt[id.value] = now()
        dirty += id.value; save()
    }

    override val prefix = PREFIX
    override fun name(key: String): String =
        PREFIX + MessageDigest.getInstance("SHA-1").digest(key.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }.take(24)

    override fun keyOf(doc: JSONObject): String? = doc.optString("key").takeIf { runCatching { TrackId(it) }.isSuccess }

    override fun candidates(all: Boolean): Collection<String> = synchronized(lock) {
        load()
        val s = LinkedHashSet(dirty)
        if (all) { s += pins.keys(); offsets.keptIds().forEach { s += it.value }; s += pinGone.keys; s += offAt.keys }
        s.filter { runCatching { TrackId(it) }.isSuccess }
    }

    override fun done() = synchronized(lock) { dirty.clear(); save() }

    override fun local(key: String): JSONObject? = synchronized(lock) {
        load()
        val id = runCatching { TrackId(key) }.getOrNull() ?: return null
        val pin = pins.raw(key)
        val pinAt = pin?.optJSONObject("pin")?.optLong("at") ?: (pinGone[key] ?: 0L)
        val (shift, start) = offsets.kept(id)
        val oAt = offAt[key] ?: if (shift != 0L || start >= 0) 1L else 0L
        if (pin == null && pinAt == 0L && oAt == 0L) return null
        doc(key, pin, pinAt, shift, start, oAt)
    }

    private fun doc(key: String, pin: JSONObject?, pinAt: Long, shift: Long, start: Long, oAt: Long): JSONObject =
        JSONObject().put("v", FORMAT).put("key", key).put("pinAt", pinAt).also { o -> pin?.let { o.put("pin", it) } }
            .put("offAt", oAt).put("shift", shift).put("start", start)

    override fun merge(a: JSONObject, b: JSONObject): JSONObject {
        val key = a.optString("key")
        if (key != b.optString("key")) return a
        val p = if (later(a.optLong("pinAt"), a.optJSONObject("pin")?.toString().orEmpty(), b.optLong("pinAt"), b.optJSONObject("pin")?.toString().orEmpty())) a else b
        val o = if (later(a.optLong("offAt"), "${a.optLong("shift")}/${a.optLong("start", -1)}", b.optLong("offAt"), "${b.optLong("shift")}/${b.optLong("start", -1)}")) a else b
        return doc(key, p.optJSONObject("pin"), p.optLong("pinAt"), o.optLong("shift"), o.optLong("start", -1), o.optLong("offAt"))
    }

    override fun apply(key: String, doc: JSONObject) {
        val id = runCatching { TrackId(key) }.getOrNull() ?: return
        var pinMoved = false
        synchronized(lock) {
            load()
            val pin = doc.optJSONObject("pin")
            val had = pins.raw(key)
            if (pin?.toString() != had?.toString()) { pins.putRaw(key, pin); pinMoved = true }
            if (pin == null && doc.optLong("pinAt") > 0) pinGone[key] = doc.optLong("pinAt") else pinGone.remove(key)
            val oAt = doc.optLong("offAt")
            if (oAt > 1) offAt[key] = oAt else offAt.remove(key)
            val (s0, st0) = offsets.kept(id)
            val s = doc.optLong("shift"); val st = doc.optLong("start", -1)
            if (s != s0 || st != st0) offsets.putKept(id, s, st, onMain)
            save()
        }
        if (pinMoved) shown(id)
    }

    private fun load() {
        if (loaded) return
        loaded = true
        runCatching {
            if (!stampFile.isFile) return
            val o = JSONObject(stampFile.readText(StandardCharsets.UTF_8))
            o.optJSONObject("pinGone")?.let { g -> for (k in g.keys()) pinGone[k] = g.optLong(k) }
            o.optJSONObject("offAt")?.let { g -> for (k in g.keys()) offAt[k] = g.optLong(k) }
            o.optJSONArray("dirty")?.let { a -> for (i in 0 until a.length()) dirty += a.optString(i) }
        }
    }

    private fun save() {
        runCatching {
            val o = JSONObject()
                .put("pinGone", JSONObject().also { g -> pinGone.toSortedMap().forEach { (k, v) -> g.put(k, v) } })
                .put("offAt", JSONObject().also { g -> offAt.toSortedMap().forEach { (k, v) -> g.put(k, v) } })
                .put("dirty", org.json.JSONArray(dirty.toList()))
            stampFile.parentFile?.mkdirs()
            stampFile.writeText(o.toString(), StandardCharsets.UTF_8)
        }
    }
}
