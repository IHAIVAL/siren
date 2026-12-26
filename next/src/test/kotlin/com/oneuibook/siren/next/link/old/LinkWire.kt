package com.oneuibook.siren.next.link.old

import com.oneuibook.siren.next.state.Quality
import org.json.JSONArray
import org.json.JSONObject

/**
 * What Sirens say to each other (docs/SIREN_LINK_PLAN.md §4), inside the sealed box: JSON, no Android types, so a
 * later PC Siren can speak it too.
 *
 *  - `here`  who this device is and what it plays now ([Peer]); sent on connecting and when it changes.
 *  - `take`  "play this here": a [LinkSession]; `back` true when it is the answer to a give-back; `hid` the hand-over's
 *            id, `watch` whether the sender becomes this device's remote (2.11.0).
 *  - `got`   (2.11.0, Prism's ack) "I have hand-over `hid`": the sender stops at once.
 *  - `hand`  (2.11.0) a remote to the device it controls: "hand your song to `to`"; with `done`, that device to its
 *            remotes: "it went to `to`".
 *  - `watch` "I am your remote now" (on) / no longer (off): the device playing sends `state` to its watchers.
 *  - `state` the playing device's [LinkSession] as it is now (the next songs, the place, its time), with `q`, the playing
 *            song's quality, once it is known: `{"codec": "FLAC", "kbps": 1411, "bits": 24, "khz": 44.1}` (a figure it
 *            does not know: 0 or left out). Only `state` carries it.
 *  - `cmd`   a remote's button: toggle, next, prev, seek (ms), shuffle, repeat, jump (index in 이어서 재생), back.
 *  - `dig`   (L3) every synced document's name and hash; sent when a device is found.
 *  - `doc`   (L3) one synced document, gzipped: a shared playlist, the app's likes, a song's lyric link and timing.
 */
object LinkWire {
    const val HERE = "here"
    const val TAKE = "take"
    const val WATCH = "watch"
    const val STATE = "state"
    const val CMD = "cmd"
    const val GOT = "got"
    const val HAND = "hand"
    const val DIG = "dig"
    const val DOC = "doc"

    /** Most songs a session carries: the playing one and those around it. */
    const val MAX_SONGS = 200
    /** Songs after the playing one a `state` carries (이어서 재생 on the remote). */
    const val STATE_NEXT = 50

    fun song(o: JSONObject?): LinkSong? {
        if (o == null) return null
        val src = o.optString("src")
        val id = o.optString("id")
        if (src !in LinkSong.SOURCES || id.isEmpty()) return null
        return LinkSong(src, id, o.optString("title"), o.optString("artist"), o.optString("album"), o.optLong("ms"), o.optString("art"),
            o.optString("isrc"), o.optString("albumId"), o.optString("artistId"), o.optString("uri"))
    }

    fun json(s: LinkSong): JSONObject = JSONObject().put("src", s.src).put("id", s.id).put("title", s.title).put("artist", s.artist)
        .put("album", s.album).put("ms", s.durationMs).put("art", s.art).put("isrc", s.isrc).put("albumId", s.albumId)
        .put("artistId", s.artistId).put("uri", s.uri)

    fun json(s: LinkSession): JSONObject {
        val a = JSONArray()
        s.songs.forEach { a.put(json(it)) }
        return JSONObject().put("owner", s.owner).put("ctxKind", s.contextKind).put("ctxName", s.contextName).put("ctxUri", s.contextUri)
            .put("ctxArt", s.contextArt).put("plId", s.playlistId).put("songs", a).put("index", s.index).put("pos", s.positionMs)
            .put("playing", s.playing).put("shuffle", s.shuffle).put("repeat", s.repeat).put("at", s.atMs).put("radio", s.radio)
            .put("device", s.device).also { o -> s.quality?.let { o.put("q", json(it)) } }
    }

    fun json(q: Quality): JSONObject = JSONObject().put("codec", q.codec).put("kbps", q.kbps).put("bits", q.bits)
        // (44.1, not the Double nearest to the Float)
        .put("khz", Math.round(q.khz * 1000.0) / 1000.0)

    /** The playing song's quality; null when it is not said, or names no codec. A figure out of any reason is 0, not known. */
    fun quality(o: JSONObject?): Quality? {
        val codec = o?.optString("codec")?.trim()?.take(12).orEmpty()
        if (o == null || codec.isEmpty()) return null
        return Quality(codec, o.optInt("kbps").takeIf { it in 0..100_000 } ?: 0, o.optInt("bits").takeIf { it in 0..64 } ?: 0,
            o.optDouble("khz", 0.0).takeIf { it in 0.0..10_000.0 }?.toFloat() ?: 0f)
    }

    fun session(o: JSONObject?): LinkSession? {
        if (o == null) return null
        val owner = o.optString("owner")
        if (owner !in LinkSession.OWNERS) return null
        val arr = o.optJSONArray("songs") ?: return null
        val songs = (0 until minOf(arr.length(), MAX_SONGS)).mapNotNull { song(arr.optJSONObject(it)) }
        if (songs.isEmpty()) return null
        return LinkSession(owner, o.optString("ctxKind"), o.optString("ctxName"), o.optString("ctxUri"), o.optString("ctxArt"),
            o.optString("plId"), songs, o.optInt("index").coerceIn(0, songs.size - 1), o.optLong("pos").coerceAtLeast(0),
            o.optBoolean("playing"), o.optBoolean("shuffle"), o.optString("repeat", "off"), o.optLong("at"), o.optBoolean("radio"),
            o.optString("device"), quality(o.optJSONObject("q")))
    }

    fun json(p: Peer): JSONObject = JSONObject().put("id", p.id).put("name", p.name).put("form", p.form).put("app", p.app)
        .put("spotifyDevice", p.spotifyDevice).put("title", p.title).put("artist", p.artist).put("playing", p.playing)
        .apply { if (p.spotifyName.isNotEmpty()) put("spotifyName", p.spotifyName) }

    fun peer(o: JSONObject?): Peer? {
        if (o == null) return null
        val id = o.optString("id")
        if (!Peer.validId(id)) return null
        return Peer(id, o.optString("name").take(60), o.optString("form", "PHONE"), o.optString("app").take(32), o.optString("spotifyDevice").take(80),
            o.optString("title").take(200), o.optString("artist").take(200), o.optBoolean("playing"),
            o.optString("spotifyName").take(80))
    }
}

/** One song as another Siren must find it: its source and that source's id, and what it is (for a song file: by name). */
data class LinkSong(
    /** "spotify", "ytm" or "local". */
    val src: String,
    /** The Spotify track id, the YouTube video id, or the sending device's MediaStore number. */
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0,
    val art: String = "",
    val isrc: String = "",
    val albumId: String = "",
    val artistId: String = "",
    /** A song file's content uri on the sending device ("" otherwise): only that device can open it. */
    val uri: String = "",
) {
    companion object {
        val SOURCES = setOf("spotify", "ytm", "local")
    }
}

/**
 * A playback that any Siren can start again (plan §4): whose queue it is ([owner]: Spotify's list, this phone's own
 * player, or a shared playlist), where it plays from, its songs and the playing one, the time, play / pause, shuffle
 * and repeat. [atMs]: the sender's wall clock when [positionMs] was read. [device]: the id of the device whose song
 * files the "local" songs are.
 */
data class LinkSession(
    val owner: String,
    val contextKind: String = "",
    val contextName: String = "",
    val contextUri: String = "",
    val contextArt: String = "",
    val playlistId: String = "",
    val songs: List<LinkSong>,
    val index: Int = 0,
    val positionMs: Long = 0,
    val playing: Boolean = true,
    val shuffle: Boolean = false,
    val repeat: String = "off",
    val atMs: Long = 0,
    /** A YouTube Music song's radio: the receiver starts the playing song's radio. */
    val radio: Boolean = false,
    val device: String = "",
    /** The playing song's quality as the device playing knows it, only in its `state`; null until then. */
    val quality: Quality? = null,
) {
    val current: LinkSong get() = songs[index]

    /** Where the playing song is at [nowMs] (wall clock) on this device. */
    fun positionAt(nowMs: Long): Long {
        val p = if (playing && atMs > 0) positionMs + (nowMs - atMs).coerceIn(0, 6 * 3600_000L) else positionMs
        val d = current.durationMs
        return if (d > 0) p.coerceIn(0, d) else p
    }

    companion object {
        const val SPOTIFY = "spotify"
        const val DEVICE = "device"
        const val MIXED = "mixed"
        val OWNERS = setOf(SPOTIFY, DEVICE, MIXED)
    }
}

/** Another Siren of the group as it said itself in `here`: who it is and what it plays. */
data class Peer(
    val id: String,
    val name: String,
    /** [com.oneuibook.siren.next.output.DeviceForm.Form] name: PHONE, FOLDABLE or TABLET. */
    val form: String = "PHONE",
    val app: String = "",
    /** Its own Spotify Connect device id, when it has one: that row is not listed twice. */
    val spotifyDevice: String = "",
    val title: String = "",
    val artist: String = "",
    val playing: Boolean = false,
    /** What its players are called on Spotify Connect (after 3.20.0). */
    val spotifyName: String = "",
) {
    companion object {
        fun validId(id: String) = id.length in 8..32 && id.all { it.isLetterOrDigit() }
    }
}
