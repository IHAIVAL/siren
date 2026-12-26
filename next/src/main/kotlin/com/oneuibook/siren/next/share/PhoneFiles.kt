package com.oneuibook.siren.next.share

import android.net.Uri
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.core.ffi.SoundFile
import com.oneuibook.siren.next.local.LocalSong
import java.io.File
import java.io.FileInputStream
import java.io.IOException

/** The phone's own songs and its music servers', opened as the player opens them ([com.oneuibook.siren.next.local.SongVoice]). */
internal class PhoneFiles(private val app: SirenApp) : ServerFiles() {
    override val net get() = app.net

    override fun ownSound(song: LocalSong): SoundFile {
        val uri = Uri.parse(song.uri)
        uri.path?.takeIf { uri.scheme == "file" }?.let { return SoundFile.ofPath(it) }
        val f = open(uri)
        // (the core's from here on: it closes it)
        return SoundFile.ofDescriptor(f.parcelFileDescriptor.detachFd(), f.startOffset.toULong(), f.declaredLength.takeIf { it >= 0 }?.toULong())
    }

    override fun ownBytes(song: LocalSong): SongBytes {
        val uri = Uri.parse(song.uri)
        uri.path?.takeIf { uri.scheme == "file" }?.let { return FileBytes.of(File(it)) }
        val f = open(uri)
        val c = FileInputStream(f.fileDescriptor).channel
        return FileBytes(c, f.startOffset, f.declaredLength.takeIf { it >= 0 } ?: (c.size() - f.startOffset), f)
    }

    private fun open(uri: Uri) = app.contentResolver.openAssetFileDescriptor(uri, "r") ?: throw IOException("no file")
}
