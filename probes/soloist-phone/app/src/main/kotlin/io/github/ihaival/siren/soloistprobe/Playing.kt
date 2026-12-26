package io.github.ihaival.siren.soloistprobe

import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min

/**
 * What Soloist says over its control port (Spotify's WebSocket document), as far as the probe needs it. Names are for the
 * screen only; [counts] is for the report and holds none.
 */
class Playing(private val clock: () -> Long = System::currentTimeMillis) {
    var loggedIn = false; private set
    var active = false; private set
    var status = "idle"; private set
    var title = ""; private set
    var artist = ""; private set
    var album = ""; private set
    var cover = ""; private set
    var volume: Int? = null; private set
    var tier = ""; private set
    var bits: Int? = null; private set
    /** Every name seen, so that the report can be checked for them (Lines.sealed). In memory only. */
    val names = mutableSetOf<String>()

    private var uri = ""
    private var length = 0L
    private var at = 0L
    private var atTime = 0L
    private var speed = 0.0
    private var jumpedFrom = 0L
    private var jumpedAt = 0L
    private var started = 0
    private var whole = 0
    private val tiers = linkedSetOf<String>()
    private var errors = 0

    val quality get() = if (tier.isEmpty()) "" else tier + (bits?.let { " ${it}비트" } ?: "")

    fun take(json: String) {
        val m = JSONObject(json)
        when (m.optString("type")) {
            "auth_state" -> { loggedIn = loggedIn or m.optBoolean("logged_in"); active = m.optBoolean("is_active") }
            "playback_state" -> {
                m.optJSONObject("item")?.let(::item)
                status = m.optString("status", status)
                m.optJSONObject("audio_quality")?.let { q ->
                    tier = q.optString("tier")
                    bits = if (q.isNull("source_bit_depth")) null else q.optInt("source_bit_depth")
                    if (tier !in listOf("", "unknown")) tiers += quality
                }
                if (m.has("volume")) volume = m.optInt("volume")
                active = m.optBoolean("is_active", active)
                m.optJSONObject("position")?.let(::position)
            }
            "track_changed" -> m.optJSONObject("item")?.let(::item)
            "playback_changed" -> status = m.optString("status", status)
            "volume_changed" -> volume = m.optInt("volume")
            "device_changed" -> active = m.optBoolean("is_active")
            "position_sync" -> m.optJSONObject("position")?.let(::position)
            "error" -> errors++
        }
    }

    private fun now() = at + ((clock() - atTime) * speed).toLong()

    private fun position(p: JSONObject) {
        val to = p.optLong("position_ms")
        // (the next song's start may be told before its name)
        if (to < now() - 3000) {
            jumpedFrom = now()
            jumpedAt = clock()
        }
        at = to
        atTime = clock()
        speed = p.optDouble("speed", 0.0)
    }

    private fun item(e: JSONObject) {
        val u = e.optString("uri")
        val d = e.optJSONObject("decorations") ?: JSONObject()
        if (u != uri) {
            // a song that was followed by the next one near its end was heard through
            val reached = if (clock() - jumpedAt < 3000) max(now(), jumpedFrom) else now()
            if (uri.isNotEmpty() && length > 0 && reached >= length - min(5000, length / 2)) whole++
            uri = u
            if (u.isNotEmpty()) started++
            at = 0
            atTime = clock()
            speed = 1.0
        }
        length = d.optJSONObject("playback")?.optLong("duration_ms") ?: length
        title = name(d)
        artist = (0 until (d.optJSONArray("creators")?.length() ?: 0)).joinToString(", ") { i ->
            name(d.getJSONArray("creators").optJSONObject(i)?.optJSONObject("entity")?.optJSONObject("decorations"))
        }
        album = name(d.optJSONObject("parent")?.optJSONObject("entity")?.optJSONObject("decorations"))
        val covers = d.optJSONObject("visual_identity")?.optJSONArray("cover")
        cover = (0 until (covers?.length() ?: 0)).mapNotNull { covers!!.optJSONObject(it) }.let { all ->
            (all.firstOrNull { it.optString("size") == "large" } ?: all.lastOrNull())?.optString("url").orEmpty()
        }
        listOf(title, artist, album).filterTo(names) { it.isNotBlank() }
    }
    private fun name(d: JSONObject?) = d?.optJSONObject("identity")?.optString("name").orEmpty()

    fun counts(): List<String> = listOf(
        "페어링: ${if (loggedIn) "됨" else "아직"}",
        "시작한 곡 ${started}개, 끝까지 나오고 넘어간 곡 ${whole}개",
        "Soloist가 말한 등급: ${tiers.joinToString(", ").ifEmpty { "아직 없음" }}",
    ) + if (errors > 0) listOf("조종 오류 ${errors}번") else emptyList()
}
