package com.oneuibook.siren.next.spotify.soloist

import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.state.Quality
import org.json.JSONArray
import org.json.JSONObject

/**
 * What Soloist has said so far (developer.spotify.com, "WebSocket API"), put together: an event names only what changed.
 * [state] is that in the words of Spotify's web player, for Spotify's rules here.
 */
data class SoloistNow(
    /** null: not said yet. */
    val loggedIn: Boolean? = null,
    /** The account's playback is on this device. */
    val active: Boolean = false,
    val status: Status = Status.IDLE,
    /** The song now, or the one that was there last: at a list's end Soloist names none. */
    val song: SdkState? = null,
    val contextUri: String = "",
    val placeMs: Long = 0,
    /** When it was there, by this device's clock, and how fast it moves on. */
    val placed: Long = 0,
    val speed: Float = 0f,
    val shuffle: Boolean = false,
    /** 0 off, 1 the place, 2 the song. */
    val repeat: Int = 0,
    val next: List<SdkState> = emptyList(),
    val tier: String = UNKNOWN,
    val bits: Int = 0,
    /** What can be asked of it now, in Spotify's words ([ACTIONS]). */
    val actions: List<String> = emptyList(),
    /** Its own level, 0–100; -1: not said. */
    val volume: Int = -1,
) {
    enum class Status { IDLE, PLAYING, PAUSED, BUFFERING }

    /** With one more message at [now]; the same object when it says nothing this asks about. */
    fun hears(text: String, now: Long): SoloistNow {
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return this
        return when (o.optString("type")) {
            "auth_state" -> copy(loggedIn = o.optBoolean("logged_in"), active = o.optBoolean("logged_in") && o.optBoolean("is_active"))
            "device_changed" -> copy(active = o.optBoolean("is_active"))
            "playback_state" -> of(o.optJSONObject("item"), now).status(o.optString("status"), now)
                .let { if (uri(o.optJSONObject("item")).isEmpty()) it else it.place(o.optJSONObject("position"), now) }.options(o.optJSONObject("options"))
                .copy(loggedIn = true, active = o.optBoolean("is_active"), contextUri = uri(o.optJSONObject("context")))
                .quality(o.optJSONObject("audio_quality"))
                .copy(actions = o.optJSONObject("available_actions").let { a -> ACTIONS.filter { a?.has(it) == true } }, volume = o.optInt("volume", volume))
            "volume_changed" -> o.optInt("volume", volume).let { if (it == volume) this else copy(volume = it) }
            "track_changed" -> of(o.optJSONObject("item"), now)
            "playback_changed" -> status(o.optString("status"), now)
            "context_changed" -> copy(contextUri = uri(o.optJSONObject("context")))
            "options_changed" -> options(o.optJSONObject("options"))
            "position_sync" -> place(o.optJSONObject("position"), now)
            "queue_changed" -> copy(next = o.optJSONArray("upcoming").objects().mapNotNull { song(it.optJSONObject("item")) }.take(NEXT))
            else -> this
        }
    }

    // (another song starts at its top, and its quality is not the last one's; what follows says better)
    private fun of(item: JSONObject?, now: Long): SoloistNow {
        val s = song(item)?.let { it.with(song).with(next.firstOrNull { n -> n.trackUri == it.trackUri }) } ?: return this
        return if (s.trackUri == song?.trackUri) copy(song = s) else copy(song = s, placeMs = 0, placed = now, tier = UNKNOWN, bits = 0)
    }

    // (it stands where it had come to)
    private fun status(word: String, now: Long): SoloistNow {
        val to = Status.entries.firstOrNull { it.name.equals(word, true) } ?: return this
        return if (to == status) this else copy(status = to, placeMs = placeAt(now), placed = now, speed = if (to == Status.PLAYING) 1f else 0f)
    }

    private fun place(p: JSONObject?, now: Long): SoloistNow =
        if (p == null || !p.has("position_ms")) this
        else copy(placeMs = p.optLong("position_ms").coerceAtLeast(0), placed = p.optLong("timestamp_ms").takeIf { it > 0 } ?: now, speed = p.optDouble("speed", 0.0).toFloat())

    private fun options(o: JSONObject?): SoloistNow =
        if (o == null) this else copy(shuffle = o.optBoolean("shuffle"), repeat = when (o.optString("repeat")) { "context" -> 1; "track" -> 2; else -> 0 })

    private fun quality(q: JSONObject?): SoloistNow =
        copy(tier = q?.optString("tier").orEmpty().ifEmpty { UNKNOWN }, bits = q?.optInt("source_bit_depth") ?: 0)

    /** Where the song is at [now]. */
    fun placeAt(now: Long): Long {
        val p = placeMs + if (status == Status.PLAYING) ((now - placed).coerceAtLeast(0) * speed).toLong() else 0
        val long = song?.durationMs ?: 0
        return if (long > 0) p.coerceAtMost(long) else p
    }

    /** null: the account plays elsewhere, or nothing was ever there. */
    fun state(now: Long): SdkState? = if (!active) null else song?.copy(paused = status == Status.IDLE || status == Status.PAUSED,
        positionMs = placeAt(now), shuffle = shuffle, repeatMode = repeat, contextUri = contextUri, next = next)

    /** What the playing song comes in; null: not said (yet). Only [LOSSLESS] says its own figures, the rest are Spotify's names for theirs. */
    fun quality(): Quality? = when (tier) {
        LOSSLESS -> Quality("FLAC", 0, bits.coerceIn(0, 32), 44.1f)
        "very_high" -> Quality("Vorbis", 320)
        "high" -> Quality("Vorbis", 160)
        "normal" -> Quality("Vorbis", 96)
        "low" -> Quality("Vorbis", 24)
        else -> null
    }

    /** The word of [quality] for a report. */
    val tierWord: String get() = if (tier in TIERS) tier else "other"

    companion object {
        const val LOSSLESS = "lossless"
        private val ACTIONS = listOf("play", "pause", "seek", "seek_forward", "seek_backward", "skip_next", "skip_prev", "add_to_queue", "shuffle", "set_repeat")
        private const val UNKNOWN = "unknown"
        private val TIERS = setOf("low", "normal", "high", "very_high", LOSSLESS, UNKNOWN)
        /** As many of the songs to come as the web player tells. */
        private const val NEXT = 2
        private val WIDTHS = mapOf("small" to 64, "default" to 300, "large" to 640, "xlarge" to 1000)

        /** What an earlier word of the same song told more of ("decorations" are there when known). */
        private fun SdkState.with(o: SdkState?): SdkState = if (o == null || o.trackUri != trackUri) this else copy(
            durationMs = if (durationMs > 0) durationMs else o.durationMs, name = name.ifEmpty { o.name }, album = album.ifEmpty { o.album }, albumUri = albumUri.ifEmpty { o.albumUri },
            artists = artists.ifEmpty { o.artists }, artistUris = if (artists.isEmpty()) o.artistUris else artistUris, images = images.ifEmpty { o.images })

        private fun JSONArray?.objects(): List<JSONObject> = this?.let { a -> (0 until a.length()).mapNotNull(a::optJSONObject) }.orEmpty()
        private fun uri(e: JSONObject?) = e?.optString("uri").orEmpty()

        /** A song of theirs, standing at its top; null: none, or nothing that has a name on Spotify. */
        private fun song(e: JSONObject?): SdkState? {
            val uri = uri(e).ifEmpty { return null }
            val d = e?.optJSONObject("decorations")
            fun name(x: JSONObject?) = x?.optJSONObject("decorations")?.optJSONObject("identity")?.optString("name").orEmpty()
            val album = d?.optJSONObject("parent")?.optJSONObject("entity")
            val artists = d?.optJSONArray("creators").objects().mapNotNull { it.optJSONObject("entity") }
            fun covers(x: JSONObject?) = x?.optJSONObject("visual_identity")?.optJSONArray("cover").objects()
                .filter { it.optString("url").startsWith("https://") }.map { it.optString("url") to (WIDTHS[it.optString("size")] ?: 0) }.sortedByDescending { it.second }
            return SdkState(paused = true, positionMs = 0, durationMs = d?.optJSONObject("playback")?.optLong("duration_ms") ?: 0, shuffle = false, repeatMode = 0, contextUri = "",
                trackId = uri.substringAfterLast(':'), trackUri = uri, name = name(e), album = name(album), albumUri = uri(album),
                artists = artists.map(::name), artistUris = artists.map(::uri),
                images = covers(d).ifEmpty { covers(album?.optJSONObject("decorations")) })
        }
    }
}
