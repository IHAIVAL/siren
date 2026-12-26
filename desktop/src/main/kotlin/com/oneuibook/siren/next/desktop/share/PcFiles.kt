package com.oneuibook.siren.next.desktop.share

import com.oneuibook.siren.next.core.ffi.SoundFile
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.share.FileBytes
import com.oneuibook.siren.next.share.ServerFiles
import com.oneuibook.siren.next.share.SongBytes
import java.io.File
import java.io.IOException

/** The songs in the user's folders on this PC and on their music servers, opened to be shared. */
internal class PcFiles(private val app: PcApp) : ServerFiles() {
    override val net get() = app.net
    override fun ownSound(song: LocalSong): SoundFile = SoundFile.ofPath(path(song))
    override fun ownBytes(song: LocalSong): SongBytes = FileBytes.of(File(path(song)))
    private fun path(song: LocalSong) = app.folders.file(song.trackId.value)?.file ?: throw IOException("no file")
}
