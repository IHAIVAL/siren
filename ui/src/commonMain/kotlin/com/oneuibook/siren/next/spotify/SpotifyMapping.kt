package com.oneuibook.siren.next.spotify

import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.json.JSONArray
import org.json.JSONObject

/** What Spotify says is playing, from `/me/player` or the in-app device: pure, the controller merges it into the state. */
data class SpotifySnapshot(
    val track: Track?,
    val playing: Boolean,
    val positionMs: Long,
    val shuffle: Boolean,
    val repeat: RepeatMode,
    val contextUri: String?,
    val device: Device?,
)

/** [volume]: the device's volume_percent, 0–100, or -1 where it has none (3.6.4, the player's volume bar). */
data class Device(val id: String, val name: String, val type: String, val active: Boolean = false, val restricted: Boolean = false,
                  val volume: Int = -1)

object SpotifyMapping {
    /** Cover size asked for the player (px wide). */
    const val ART_PX = 640

    fun repeatOf(s: String?) = when (s) { "context" -> RepeatMode.ALL; "track" -> RepeatMode.ONE; else -> RepeatMode.OFF }
    fun repeatName(r: RepeatMode) = when (r) { RepeatMode.ALL -> "context"; RepeatMode.ONE -> "track"; RepeatMode.OFF -> "off" }

    fun image(images: JSONArray?, px: Int = ART_PX): String? {
        if (images == null || images.length() == 0) return null
        val l = (0 until images.length()).mapNotNull { images.optJSONObject(it) }.map { it.optString("url") to it.optInt("width") }
            .filter { it.first.isNotEmpty() }.sortedBy { it.second }
        return (l.firstOrNull { it.second >= px } ?: l.lastOrNull())?.first
    }

    /** A Web API track (or episode) object. */
    fun track(o: JSONObject?): Track? {
        val id = o?.optString("id")?.ifEmpty { null } ?: return null
        val artists = o.optJSONArray("artists")
        val album = o.optJSONObject("album")
        return Track(
            id = TrackId.of(Source.SPOTIFY, id),
            title = o.optString("name"),
            artist = (0 until (artists?.length() ?: 0)).joinToString(", ") { artists!!.optJSONObject(it)?.optString("name").orEmpty() },
            album = album?.optString("name").orEmpty(),
            durationMs = o.optLong("duration_ms"),
            artUrl = image(album?.optJSONArray("images") ?: o.optJSONArray("images")),
            albumId = album?.optString("id").orEmpty(),
            artistId = artists?.optJSONObject(0)?.optString("id").orEmpty(),
        )
    }

    fun device(o: JSONObject?): Device? = o?.optString("id")?.ifEmpty { null }?.let {
        // (C6: model codes as official names, "SM-F956N" → "Galaxy Z Fold6"; Siren's own devices kept)
        Device(it, DeviceNames.connectName(o.optString("name")), o.optString("type"), o.optBoolean("is_active"), o.optBoolean("is_restricted"),
            if (o.isNull("volume_percent")) -1 else o.optInt("volume_percent", -1).coerceIn(-1, 100))
    }

    /** A `/me/player` answer; empty = no session anywhere. */
    fun fromPlayer(o: JSONObject?): SpotifySnapshot? {
        if (o == null || o.length() == 0) return null
        return SpotifySnapshot(
            track = track(o.optJSONObject("item")),
            playing = o.optBoolean("is_playing"),
            positionMs = o.optLong("progress_ms"),
            shuffle = o.optBoolean("shuffle_state"),
            repeat = repeatOf(o.optString("repeat_state", "off")),
            contextUri = o.optJSONObject("context")?.optString("uri")?.ifEmpty { null },
            device = device(o.optJSONObject("device")),
        )
    }

    /** The SDK state's song as a [Track], or null when it names none. */
    fun trackOf(s: SdkState): Track? = s.trackId.ifEmpty { null }?.let {
        Track(TrackId.of(Source.SPOTIFY, it), s.name, s.artists.joinToString(", "), s.album, s.durationMs, s.image(ART_PX),
            albumId = s.albumUri.substringAfter("spotify:album:", ""), artistId = s.artistUris.firstOrNull()?.substringAfter("spotify:artist:", "").orEmpty())
    }

    fun fromSdk(s: SdkState, deviceId: String, deviceName: String): SpotifySnapshot = SpotifySnapshot(
        track = trackOf(s),
        playing = !s.paused,
        positionMs = s.positionMs,
        shuffle = s.shuffle,
        repeat = when (s.repeatMode) { 1 -> RepeatMode.ALL; 2 -> RepeatMode.ONE; else -> RepeatMode.OFF },
        contextUri = s.contextUri.ifEmpty { null },
        device = Device(deviceId, deviceName, "Smartphone", active = true),
    )

    fun contextOf(uri: String?): PlayContext = when {
        uri == null -> PlayContext(ContextKind.NONE)
        uri.startsWith("spotify:album:") -> PlayContext(ContextKind.ALBUM, uri = uri)
        uri.startsWith("spotify:playlist:") || uri.contains(":collection") -> PlayContext(ContextKind.PLAYLIST, uri = uri)
        uri.startsWith("spotify:artist:") -> PlayContext(ContextKind.ARTIST, uri = uri)
        else -> PlayContext(ContextKind.NONE, uri = uri)
    }

    /**
     * The Connect list without the official Spotify app on phones and tablets (user 12-03): a phone or tablet that is not
     * a Siren player is left out unless it is the one playing, so where the sound is stays visible.
     */
    fun visibleDevices(all: List<Device>, ownId: String? = null, ownName: String? = null): List<Device> = all.filter { d ->
        val handheld = d.type.equals("Smartphone", true) || d.type.equals("Tablet", true)
        // (b84: the other Siren app on this phone is not a place to send music to; shown only while it is the one playing)
        if (DeviceNames.isSibling(d.id, d.name, ownId, ownName)) return@filter d.active
        !handheld || d.name.startsWith("Siren") || d.active
    }

    fun devices(o: JSONObject?): List<Device> {
        val a = o?.optJSONArray("devices") ?: return emptyList()
        return (0 until a.length()).mapNotNull { device(a.optJSONObject(it)) }
    }

    fun output(d: Device?, inAppId: String?): OutputDevice = when {
        d == null || d.id == inAppId -> OutputDevice.THIS_PHONE
        else -> OutputDevice(d.id, d.name, OutputDevice.Kind.CONNECT, d.type)
    }
}
