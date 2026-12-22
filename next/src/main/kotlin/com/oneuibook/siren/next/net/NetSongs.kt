package com.oneuibook.siren.next.net

import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalSong
import java.util.Locale

/**
 * A server's scanned files as 내 기기 음악's songs (plan 4.2, 4.3): no new source, ids "local:net.<server>.<key>",
 * albums "lalbumn:<server>:<hash>" (an album key, so every page treats them as the phone's albums).
 *
 * What a file's tags lack comes from its names: the title from the file name ("01 - Title"), the album from its folder
 * (a "CD 2" folder: the one above it), the artist from the folder above the album's.
 */
object NetSongs {
    /** An album's picture: the folder's own [cover] picture, else the one in its first song ([song]). */
    data class AlbumArt(val server: String, val cover: String?, val song: String)

    class Result(val songs: List<LocalSong>, val art: Map<String, AlbumArt>)

    const val ALBUM_PREFIX = "lalbumn:"

    /** [s]'s songs from [index]; [artKey]: an album key's picture key ([NetArt.key]). */
    fun of(s: NetServer, index: NetIndex, merge: Boolean, unknownArtist: String, artKey: (String) -> String): Result {
        val out = ArrayList<LocalSong>(index.files.size)
        val art = HashMap<String, AlbumArt>()
        val reps = HashMap<String, LocalSong>()
        val repFile = HashMap<String, NetFile>()
        for (f in index.files) {
            val dir = netParent(f.path)
            val dirName = dir.substringAfterLast('/')
            val discDir = NetNames.discDir(dirName)
            val albumDir = if (discDir > 0 && merge) netParent(dir) else dir
            val albumDirName = NetText.shown(albumDir.substringAfterLast('/')).ifEmpty { s.label() }
            val named = NetNames.fromName(f.path.substringAfterLast('/'))
            val albumName = f.album.ifBlank { albumDirName }
            val split = if (merge) LocalLibrary.splitDisc(albumName) else null
            val base = split?.first ?: albumName
            val who = f.albumArtist.ifBlank { "" }
            val identity = base.lowercase(Locale.ROOT) + "\u0001" + (if (who.isNotEmpty()) who.lowercase(Locale.ROOT) else "dir:$albumDir")
            val albumKey = ALBUM_PREFIX + s.id + ":" + NetNames.hash(identity)
            val folderArtist = NetText.shown(netParent(albumDir).substringAfterLast('/')).takeIf { it.isNotEmpty() && albumDir !in s.folders && netParent(albumDir) !in s.folders }
            val disc = when {
                f.disc > 0 -> f.disc
                named.disc > 0 -> named.disc
                discDir > 0 -> discDir
                else -> split?.second ?: 0
            }
            val song = LocalSong(
                id = 0, uri = "net:${s.id}.${f.key}", title = f.title.ifBlank { named.title },
                artist = f.artist.ifBlank { f.albumArtist }.ifBlank { folderArtist ?: unknownArtist },
                album = albumName, albumId = 0, durationMs = f.durationMs, added = f.added, disc = disc,
                trackNo = if (f.track > 0) f.track else named.track, albumKey = albumKey,
                albumGroup = if (split != null) base else null, art = artKey(albumKey), net = "${s.id}.${f.key}",
            )
            out += song
            val r = reps[albumKey]
            if (r == null || LocalLibrary.order(song) < LocalLibrary.order(r)) { reps[albumKey] = song; repFile[albumKey] = f }
        }
        for ((k, f) in repFile) {
            val dir = netParent(f.path)
            art[k] = AlbumArt(s.id, index.covers[dir] ?: index.covers[netParent(dir)].takeIf { NetNames.discDir(dir.substringAfterLast('/')) > 0 }, f.path)
        }
        return Result(out, art)
    }

    /** "<server>.<key>" of a song's [LocalSong.net] into its parts; null when it is not one. */
    fun split(net: String): Pair<String, String>? {
        val i = net.indexOf('.')
        if (i <= 0 || i == net.length - 1) return null
        return net.substring(0, i) to net.substring(i + 1)
    }
}
