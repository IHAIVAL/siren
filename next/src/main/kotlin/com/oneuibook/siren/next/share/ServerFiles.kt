package com.oneuibook.siren.next.share

import com.oneuibook.siren.next.core.ffi.SoundFile
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.net.NetMusic
import java.io.IOException

/** The songs of the user's music servers, the same way on the phone and on the PC; this device's own are opened as each does ([ownSound], [ownBytes]). */
internal abstract class ServerFiles : ShareFiles {
    protected abstract val net: NetMusic
    protected abstract fun ownSound(song: LocalSong): SoundFile
    protected abstract fun ownBytes(song: LocalSong): SongBytes

    override fun barred(song: LocalSong): ShareFiles.Barred? {
        val at = song.server ?: return null
        return if (net.playable(at)) null else if (net.reachable()) ShareFiles.Barred.AWAY else ShareFiles.Barred.WIFI
    }

    override fun sound(song: LocalSong): ShareFiles.Sounding {
        val at = song.server ?: return ShareFiles.Sounding(ownSound(song)) {}
        val s = net.stream(at)
        return try { ShareFiles.Sounding(SoundFile.ofServer(s)) { s.shut() } } catch (e: Exception) { s.shut(); throw e }
    }

    override fun bytes(song: LocalSong): SongBytes {
        val at = song.server ?: return ownBytes(song)
        val d = net.dataSource(at) ?: throw IOException("no server")
        return object : SongBytes {
            override val size get() = d.getSize()
            override fun read(at: Long, n: Int): ByteArray { val b = ByteArray(n); return b.copyOf(d.readAt(at, b, 0, n).coerceAtLeast(0)) }
            override fun close() = d.close()
        }
    }
}
