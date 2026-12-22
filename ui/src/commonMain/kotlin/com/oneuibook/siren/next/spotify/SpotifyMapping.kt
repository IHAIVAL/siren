package com.oneuibook.siren.next.spotify

import com.oneuibook.siren.next.core.ffi.Device as CoreDevice
import com.oneuibook.siren.next.core.ffi.spotifyDevices
import com.oneuibook.siren.next.core.ffi.spotifyHeard
import com.oneuibook.siren.next.core.ffi.spotifyPlayerSong
import com.oneuibook.siren.next.core.ffi.spotifyQueue
import com.oneuibook.siren.next.core.ffi.spotifyShownDevices
import com.oneuibook.siren.next.core.ffi.spotifyTrack
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.app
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

/** Read by the core (core/siren-play, spotify_answers). */
object SpotifyMapping {
    fun repeatOf(s: String?) = when (s) { "context" -> RepeatMode.ALL; "track" -> RepeatMode.ONE; else -> RepeatMode.OFF }
    fun repeatName(r: RepeatMode) = when (r) { RepeatMode.ALL -> "context"; RepeatMode.ONE -> "track"; RepeatMode.OFF -> "off" }

    /** A Web API track (or episode) object. */
    fun track(o: JSONObject?): Track? = o?.let { spotifyTrack(it.toString().wire()) }?.app()

    /** A `/me/player` answer; empty = no session anywhere. */
    fun fromPlayer(o: JSONObject?): SpotifySnapshot? = o?.let { spotifyHeard(it.toString().wire(), DeviceNames.korean()) }?.let { h ->
        SpotifySnapshot(h.track?.app(), h.playing, h.positionMs, h.shuffle, RepeatMode.entries[h.repeat.ordinal], h.contextUri, h.device?.app())
    }

    /** The songs of a `/me/player/queue` answer. */
    fun queue(o: JSONObject): List<Track> = spotifyQueue(o.toString().wire()).map { it.app() }

    /** The SDK state's song as a [Track], or null when it names none. */
    fun trackOf(s: SdkState): Track? = spotifyPlayerSong(s.core())?.app()

    /**
     * The Connect list without the official Spotify app on phones and tablets (user 12-03): a phone or tablet that is not
     * a Siren player is left out unless it is the one playing, so where the sound is stays visible. (b84: the other Siren
     * app on this phone is not a place to send music to; shown only while it is the one playing.)
     */
    fun visibleDevices(all: List<Device>, ownId: String? = null, ownName: String? = null): List<Device> =
        spotifyShownDevices(all.map { it.core() }, ownId?.wire(), ownName.wire()).map { it.app() }

    /** (C6: model codes as official names, "SM-F956N" → "Galaxy Z Fold6"; Siren's own devices kept) */
    fun devices(o: JSONObject?): List<Device> = o?.let { spotifyDevices(it.toString().wire(), DeviceNames.korean()) }.orEmpty().map { it.app() }
}

fun Device.core() = CoreDevice(id.wire(), name.wire(), type.wire(), active, restricted, volume)
private fun CoreDevice.app() = Device(id, name, kind, active, restricted, volume)
