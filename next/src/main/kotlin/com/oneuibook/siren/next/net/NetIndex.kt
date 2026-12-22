package com.oneuibook.siren.next.net

import com.oneuibook.siren.next.core.ffi.ServerFile
import com.oneuibook.siren.next.core.ffi.ServerIndex
import com.oneuibook.siren.next.core.ffi.serverIndexRead
import com.oneuibook.siren.next.core.ffi.serverIndexRemove
import com.oneuibook.siren.next.core.ffi.serverIndexWrite
import com.oneuibook.siren.next.core.wire
import java.io.File

/**
 * One music file of a server as the scan found it (plan 5.1). [key] is the song's lasting id on that server (16 hex
 * digits; it stays when the file is moved, [NetScanner]); [path] where it is now. The tag fields are "" / 0 until the
 * tags were read ([tagged]); the shown values fall back to what the file and folder names say ([NetSongs]).
 * [added]: when the scan first saw it (s since 1970, as MediaStore's DATE_ADDED).
 */
data class NetFile(
    val key: String,
    val path: String,
    val size: Long,
    val modified: Long,
    val added: Long,
    val tagged: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val albumArtist: String = "",
    val track: Int = 0,
    val disc: Int = 0,
    val durationMs: Long = 0,
    /** The path of the words beside it ("01 - Song.lrc" for "01 - Song.flac"), "" none. */
    val lrc: String = "",
    /** How many times the phone's reader failed on it so far ([NetScanner.READ_MAX]). */
    val failed: Int = 0,
) {
    internal fun core() = ServerFile(key.wire(), path.wire(), size, modified, added, tagged, title.wire(), artist.wire(), album.wire(), albumArtist.wire(),
        track, disc, durationMs, lrc.wire(), failed)

    fun withTags(t: NetTags?): NetFile = if (t == null) copy(tagged = true, failed = 0) else copy(tagged = true, failed = 0, title = t.title.trim(),
        artist = t.artist.trim(), album = t.album.trim(), albumArtist = t.albumArtist.trim(), track = t.track, disc = t.disc,
        durationMs = t.durationMs)

    companion object {
        internal fun of(f: ServerFile) = NetFile(f.key, f.path, f.size, f.modified, f.added, f.tagged, f.title, f.artist, f.album, f.albumArtist,
            f.track, f.disc, f.durationMs, f.lrc, f.failed)
    }
}

/** A file's tags as read from its first bytes (plan 5.1 step 2). Blank / 0: not in the tags. */
data class NetTags(
    val title: String = "", val artist: String = "", val album: String = "", val albumArtist: String = "",
    val track: Int = 0, val disc: Int = 0, val durationMs: Long = 0,
)

/**
 * What one scan of a server found (plan 5.1): its music files, and each folder's cover picture (folder path → the
 * picture's path). [scanned]: when the listing ended (ms), 0 never.
 */
data class NetIndex(val files: List<NetFile> = emptyList(), val covers: Map<String, String> = emptyMap(), val scanned: Long = 0) {
    /** [files] by their keys. */
    val byKey: Map<String, NetFile> by lazy { files.associateBy { it.key } }

    companion object {
        /** The index kept in [f] (the core's); empty when there is none, what can still be read of it when it is broken. */
        fun load(f: File): NetIndex = serverIndexRead(f.path).let { i -> NetIndex(i.files.map(NetFile::of), i.covers, i.scanned) }

        /** Writes [i] to [f] whole or not at all; false when it could not be. */
        fun save(f: File, i: NetIndex): Boolean =
            serverIndexWrite(f.path, ServerIndex(i.files.map { it.core() }, i.covers.entries.associate { (k, v) -> k.wire() to v.wire() }, i.scanned))

        /** The index in [f] goes, and what a write cut short left beside it. */
        fun remove(f: File) = serverIndexRemove(f.path)
    }
}
