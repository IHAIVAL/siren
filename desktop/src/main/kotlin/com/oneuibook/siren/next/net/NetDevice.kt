package com.oneuibook.siren.next.net

import android.content.Context
import android.media.MediaDataSource
import com.oneuibook.siren.next.desktop.ffi.SongBytes
import com.oneuibook.siren.next.desktop.ffi.SongReadException
import com.oneuibook.siren.next.desktop.ffi.songPictureOf
import com.oneuibook.siren.next.desktop.ffi.songQualityOf
import com.oneuibook.siren.next.desktop.ffi.songTagsOf
import com.oneuibook.siren.next.state.Quality

/** What [NetMusic] needs of the device it runs on: the PC's (the phone's: next/…/net/NetDevice.kt). Songs are read as those in the PC's folders are. */
internal object NetDevice {
    /** The kinds of server there can be here, the first being what a new one starts as (SMB only when it is built in: build.gradle.kts). */
    val KINDS = NetServer.KINDS.filter { it != NetServer.SMB || SmbFs.HERE }

    /** Windows asks nobody before an app speaks to the home network. */
    fun permitted(@Suppress("UNUSED_PARAMETER") app: Context): Boolean = true

    fun tags(s: MediaDataSource): NetTags? = songTagsOf(Pieces(s))?.run { NetTags(title, artist, album, albumArtist, track, disc, durationMs) }

    /** The picture inside a song file, or null. */
    fun picture(s: MediaDataSource): ByteArray? = songPictureOf(Pieces(s))

    /** What the song is made of; null: not known. */
    fun quality(s: MediaDataSource): Quality? = songQualityOf(Pieces(s))?.let { Quality(it.codec, it.kbps.toInt(), it.bits.toInt(), it.hz.toInt() / 1000f) }

    private class Pieces(private val from: MediaDataSource) : SongBytes {
        override fun size(): ULong = from.getSize().coerceAtLeast(0).toULong()
        override fun read(at: ULong, len: UInt): ByteArray {
            val b = ByteArray(len.toInt())
            val n = try { from.readAt(at.toLong(), b, 0, b.size) } catch (e: Exception) { throw SongReadException.Failed(e.toString()) }
            return if (n == b.size) b else b.copyOf(n.coerceAtLeast(0))
        }
    }
}
