package com.oneuibook.siren.next.browse

import android.content.Context
import android.net.Uri
import android.util.JsonReader
import android.util.JsonToken
import java.io.FilterInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipInputStream

/**
 * Spotify's own data files, read on the phone only (2.0.0 b68 item 10 T2, item 9 F7): nothing is sent anywhere.
 *
 * - Extended streaming history (`Streaming_History_Audio_*.json`, older `endsong_*.json`): every play since the account
 *   began, with when it ended (`ts`, UTC), how long it played (`ms_played`), the song's uri and names.
 * - `YourLibrary.json` (the account data): the saved songs (`tracks[].uri`), for the ✓ at once (2.0.0 item 9 F7). Its
 *   playlist files are not used: they carry no playlist id to match Spotify's own lists with.
 * - The account data's short history (`StreamingHistory_music_*.json` / `StreamingHistory*.json`): a year of plays with
 *   `endTime`, `msPlayed`, `artistName`, `trackName` (no uri: matched by name to a song the other files name).
 *
 * A ZIP as Spotify mails it, or the JSON files in it, picked together. Video history and other files are left alone.
 * The field names are those Spotify's "Read Me First" files and its help page describe; files of another shape add
 * nothing.
 */
object SpotifyHistory {
    /** A play counts from this long (Spotify's own count of a stream); every play's time adds to the time listened. */
    const val MIN_PLAY_MS = 30_000L
    /** Ids of songs only known by name (the short history, nothing else naming them): "spotifyname:artist — title". */
    const val NAME_PREFIX = "spotifyname:"

    class Play(val id: String, val uri: String, val name: String, val artist: String, val album: String, val at: Long, val ms: Long)

    /** What the files held: the plays, the saved songs' track ids, and how many files were read. */
    class Read(val plays: List<Play>, val liked: List<String>, val files: Int)

    private fun utc(p: String) = SimpleDateFormat(p, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

    /** Reads every picked document (a ZIP or a JSON file). Off the main thread. */
    fun read(c: Context, uris: List<Uri>): Read {
        val parts = ArrayList<Read>()
        for (u in uris) runCatching {
            c.contentResolver.openInputStream(u)?.use { ins ->
                val name = nameOf(c, u)
                val buf = java.io.BufferedInputStream(ins)
                buf.mark(4)
                val zip = buf.read() == 'P'.code && buf.read() == 'K'.code
                buf.reset()
                parts += if (zip) readZip(buf) else readJson(name, buf)
            }
        }
        return merge(parts)
    }

    private fun nameOf(c: Context, u: Uri): String = runCatching {
        c.contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cur ->
            if (cur.moveToFirst()) cur.getString(0) else null
        }
    }.getOrNull() ?: u.lastPathSegment.orEmpty()

    /** The JSON files of a ZIP. */
    fun readZip(ins: InputStream): Read {
        val parts = ArrayList<Read>()
        val z = ZipInputStream(ins)
        while (true) {
            val e = z.nextEntry ?: break
            if (!e.isDirectory && e.name.endsWith(".json", true)) {
                // (the reader must not close the ZIP's stream)
                val keep = object : FilterInputStream(z) { override fun close() {} }
                runCatching { parts += readJson(e.name.substringAfterLast('/'), keep) }
            }
            z.closeEntry()
        }
        return merge(parts)
    }

    /** One JSON file, by its shape: a list of plays, or the library (F7). [name] leaves video history out. */
    fun readJson(name: String, ins: InputStream): Read {
        if (name.contains("Video", true)) return Read(emptyList(), emptyList(), 0)
        val r = JsonReader(InputStreamReader(ins, Charsets.UTF_8))
        return when (r.peek()) {
            JsonToken.BEGIN_ARRAY -> Read(plays(r), emptyList(), 1)
            JsonToken.BEGIN_OBJECT -> Read(emptyList(), library(r), 1)
            else -> Read(emptyList(), emptyList(), 0)
        }
    }

    private fun plays(r: JsonReader): List<Play> {
        val out = ArrayList<Play>()
        val ext = utc("yyyy-MM-dd'T'HH:mm:ss'Z'")
        val short = utc("yyyy-MM-dd HH:mm")
        r.beginArray()
        while (r.hasNext()) {
            if (r.peek() != JsonToken.BEGIN_OBJECT) { r.skipValue(); continue }
            var ts: String? = null; var end: String? = null; var ms = -1L
            var uri = ""; var name = ""; var artist = ""; var album = ""
            r.beginObject()
            while (r.hasNext()) {
                val k = r.nextName()
                if (r.peek() == JsonToken.NULL) { r.nextNull(); continue }
                when (k) {
                    "ts" -> ts = r.nextString()
                    "endTime" -> end = r.nextString()
                    "ms_played", "msPlayed" -> ms = runCatching { r.nextLong() }.getOrElse { r.skipValue(); -1L }
                    "spotify_track_uri" -> uri = r.nextString()
                    "master_metadata_track_name", "trackName" -> name = r.nextString()
                    "master_metadata_album_artist_name", "artistName" -> artist = r.nextString()
                    "master_metadata_album_album_name" -> album = r.nextString()
                    else -> r.skipValue()
                }
            }
            r.endObject()
            // (podcast episodes and plays whose song Spotify did not name are left out)
            if (ms < 0 || name.isEmpty()) continue
            val at = runCatching { if (ts != null) ext.parse(ts)!!.time else short.parse(end!!)!!.time }.getOrNull() ?: continue
            val id = when {
                uri.startsWith("spotify:track:") -> "spotify:" + uri.removePrefix("spotify:track:")
                uri.isEmpty() -> NAME_PREFIX + artist + " — " + name
                else -> continue
            }
            out += Play(id, if (uri.startsWith("spotify:track:")) uri else "", name, artist, album, at, ms)
        }
        r.endArray()
        return out
    }

    /** YourLibrary.json: the saved songs' track ids ("tracks": [{ "uri": "spotify:track:…" }]). */
    private fun library(r: JsonReader): List<String> {
        val out = ArrayList<String>()
        r.beginObject()
        while (r.hasNext()) {
            if (r.nextName() != "tracks" || r.peek() != JsonToken.BEGIN_ARRAY) { r.skipValue(); continue }
            r.beginArray()
            while (r.hasNext()) {
                if (r.peek() != JsonToken.BEGIN_OBJECT) { r.skipValue(); continue }
                r.beginObject()
                while (r.hasNext()) {
                    val k = r.nextName()
                    if (k == "uri" && r.peek() == JsonToken.STRING) r.nextString().takeIf { it.startsWith("spotify:track:") }?.let { out += it.removePrefix("spotify:track:") }
                    else r.skipValue()
                }
                r.endObject()
            }
            r.endArray()
        }
        r.endObject()
        return out
    }

    /**
     * The parts together: a play of a song only known by name takes the id another file gives the same artist and title;
     * the same play read twice (a file picked twice, or in the ZIP and loose) counts once.
     */
    fun merge(parts: List<Read>): Read {
        val all = parts.flatMap { it.plays }
        val byName = HashMap<String, Play>()
        for (p in all) if (!p.id.startsWith(NAME_PREFIX)) byName.putIfAbsent(p.artist.lowercase() + "\u0000" + p.name.lowercase(), p)
        val seen = HashSet<String>()
        val plays = ArrayList<Play>()
        for (p in all) {
            val q = if (!p.id.startsWith(NAME_PREFIX)) p
                else byName[p.artist.lowercase() + "\u0000" + p.name.lowercase()]?.let { Play(it.id, it.uri, p.name, p.artist, it.album, p.at, p.ms) } ?: p
            // (the short history's minute-precise end time: the same play in both files is one)
            if (seen.add(q.id + "@" + q.at / 60_000)) plays += q
        }
        return Read(plays, parts.flatMap { it.liked }.distinct(), parts.sumOf { it.files })
    }
}
