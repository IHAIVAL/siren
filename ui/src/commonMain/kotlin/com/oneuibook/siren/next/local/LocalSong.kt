package com.oneuibook.siren.next.local

import com.oneuibook.siren.next.core.ffi.PhoneSong
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId

/**
 * A song file on the device, as MediaStore lists it (old Player.Track of LocalMusic). [id] is MediaStore's number;
 * [albumKey] groups it ("lalbum:<album id>", or one key for every disc of a merged album); [art] the picture key of
 * its album (local/LocalArt).
 */
data class LocalSong(
    val id: Long, val uri: String, val title: String, val artist: String, val album: String, val albumId: Long,
    val durationMs: Long, val added: Long, val disc: Int, val trackNo: Int,
    val albumKey: String, val albumGroup: String? = null, val art: String = "",
    /**
     * A YouTube Music song played by this phone's player from YouTube's stream (user 12-12 "직접받기"): its video id.
     * Null for a song file. Its [id] is 0, its [uri] "ytm:" + the id (no file, no tags).
     */
    val ytm: String? = null,
    /** A YouTube Music song's album (browse id) and first artist (channel id), "" unknown: the player's album and artist taps. */
    val ytmAlbum: String = "",
    val ytmArtist: String = "",
    /**
     * A song file on one of the user's music servers (docs/NETWORK_SOURCES_PLAN.md): "<server id>.<key>"
     * (`folders` in core/siren-sources). Null for a file on the phone. Its [id] is 0, its [uri] "net:" + this.
     */
    val net: String? = null,
    /**
     * A music server's song that is on the phone too (same title, artist and length, plan Q7): the lists of every song
     * show the phone's only; its own album stays whole.
     */
    val twin: Boolean = false,
) {
    val trackId: TrackId get() = when {
        ytm != null -> TrackId("ytm:$ytm")
        net != null -> TrackId("local:net.$net")
        else -> TrackId("local:$id")
    }
    /** Played from a stream (YouTube Music) or over the network (a music server), not from a file on the phone. */
    val streamed: Boolean get() = ytm != null || net != null
    val artistKey: String get() = ARTIST_PREFIX + artist

    /** The player's track for it. */
    fun track(): Track = Track(trackId, title, artist, albumGroup ?: album, durationMs, art.ifEmpty { null }, albumId = ytmAlbum, artistId = ytmArtist)

    internal fun core() = PhoneSong(id, uri, title, artist, album, albumId, durationMs, added, disc, trackNo, albumKey, albumGroup, art, ytm, ytmAlbum, ytmArtist, net)

    companion object {
        internal fun of(s: PhoneSong) = LocalSong(s.id, s.uri, s.title, s.artist, s.album, s.albumId, s.durationMs, s.added, s.disc, s.trackNo, s.albumKey,
            s.albumGroup, s.art, s.ytm, s.ytmAlbum, s.ytmArtist, s.net)

        const val ARTIST_PREFIX = "lartist:"

        /** A YouTube Music song to play from its stream ([ytm]). */
        fun ofYtm(videoId: String, title: String, artist: String, album: String, durationMs: Long, art: String,
                  albumId: String = "", artistId: String = ""): LocalSong =
            LocalSong(0, "ytm:$videoId", title, artist, album, 0, durationMs, 0, 0, 0, "", null, art, videoId, albumId, artistId)
    }
}
