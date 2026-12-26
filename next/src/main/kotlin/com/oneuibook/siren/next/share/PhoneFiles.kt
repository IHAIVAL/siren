package com.oneuibook.siren.next.share

import android.net.Uri
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.core.ffi.SoundFile
import com.oneuibook.siren.next.local.LocalSong
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/** The phone's own songs and its music servers', opened as the player opens them ([com.oneuibook.siren.next.local.SongVoice]). */
internal class PhoneFiles(private val app: SirenApp) : ShareFiles {
    override fun barred(song: LocalSong): ShareFiles.Barred? {
        val net = song.net ?: return null
        return if (app.net.playable(net)) null else if (app.net.reachable()) ShareFiles.Barred.AWAY else ShareFiles.Barred.WIFI
    }

    override fun sound(song: LocalSong): ShareFiles.Sounding {
        song.net?.let { net ->
            val s = app.net.stream(net)
            return try { ShareFiles.Sounding(SoundFile.ofServer(s)) { s.shut() } } catch (e: Exception) { s.shut(); throw e }
        }
        val uri = Uri.parse(song.uri)
        uri.path?.takeIf { uri.scheme == "file" }?.let { return ShareFiles.Sounding(SoundFile.ofPath(it)) {} }
        val f = open(uri)
        // (the core's from here on: it closes it)
        return ShareFiles.Sounding(SoundFile.ofDescriptor(f.parcelFileDescriptor.detachFd(), f.startOffset.toULong(), f.declaredLength.takeIf { it >= 0 }?.toULong())) {}
    }

    override fun bytes(song: LocalSong): SongBytes {
        song.net?.let { net ->
            val d = app.net.dataSource(net) ?: throw IOException("no server")
            return object : SongBytes {
                override val size get() = d.size
                override fun read(at: Long, n: Int): ByteArray { val b = ByteArray(n); return b.copyOf(d.readAt(at, b, 0, n).coerceAtLeast(0)) }
                override fun close() = d.close()
            }
        }
        val uri = Uri.parse(song.uri)
        uri.path?.takeIf { uri.scheme == "file" }?.let { p -> return FileInputStream(File(p)).let { Bytes(it.channel, 0, it.channel.size(), it) } }
        val f = open(uri)
        val c = FileInputStream(f.fileDescriptor).channel
        return Bytes(c, f.startOffset, f.declaredLength.takeIf { it >= 0 } ?: (c.size() - f.startOffset), f)
    }

    private fun open(uri: Uri) = app.contentResolver.openAssetFileDescriptor(uri, "r") ?: throw IOException("no file")

    private class Bytes(private val c: FileChannel, private val from: Long, override val size: Long, private val file: AutoCloseable) : SongBytes {
        override fun read(at: Long, n: Int): ByteArray {
            val b = ByteBuffer.allocate(minOf(n.toLong(), size - at).coerceAtLeast(0).toInt())
            while (b.hasRemaining()) if (c.read(b, from + at + b.position()) < 0) break
            return b.array().copyOf(b.position())
        }
        override fun close() = file.close()
    }
}
