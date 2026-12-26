package com.oneuibook.siren.next.desktop.app

import com.oneuibook.siren.next.lyrics.LyricsEdit
import java.io.File

/** The words that lie beside one of the user's own songs: "01 - Song.lrc" beside "01 - Song.flac", in whatever letters the file is written. */
internal object OwnWords {
    fun beside(song: File): String? = runCatching {
        val name = song.nameWithoutExtension
        // (most often it is written like this; Windows does not mind which case, another system does)
        val f = File(song.parentFile, "$name.lrc").takeIf { it.isFile }
            ?: song.parentFile?.listFiles { f -> f.extension.equals("lrc", true) && f.nameWithoutExtension.equals(name, true) && f.isFile }?.firstOrNull()
        // (one too large for a text is left alone)
        f?.takeIf { it.length() in 1..LyricsEdit.MAX_FILE_BYTES }?.let { LyricsEdit.decode(it.readBytes()) }
    }.getOrNull()?.takeIf { it.isNotBlank() }
}
