package com.oneuibook.siren.next.desktop.app

import com.oneuibook.siren.next.core.ffi.KeptFile
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.ffi.musicFolder
import com.oneuibook.siren.next.desktop.ffi.songPictured
import com.oneuibook.siren.next.keep.swapIn
import java.io.File

/**
 * Song files another of the user's devices sent here, put among this PC's for good (docs/SIREN_LINK_PLAN.md L4): in
 * <the user's Music>\Siren\<artist>\<album>\, which is one of the library's folders from then on.
 */
internal class KeptSongs(private val app: PcApp) {
    /** The folder they are put in; a test has its own. */
    var place: () -> File = { File(runCatching { musicFolder() }.getOrElse { File(System.getProperty("user.home"), "Music").path }, "Siren") }

    /** Bytes free where [keep] puts songs. */
    val room: Long get() = generateSequence(place()) { it.parentFile }.firstOrNull { it.isDirectory }?.usableSpace ?: 0

    /** [song]'s file, moved here; false: it could not be. Not on the window's thread. */
    fun keep(song: KeptFile): Boolean = runCatching {
        val folder = song.folders.fold(place(), ::File)
        check(folder.isDirectory || folder.mkdirs())
        val name = song.name.substringBeforeLast('.')
        val ext = song.name.substringAfterLast('.')
        // (another song of that name stays)
        val to = generateSequence(1) { it + 1 }.map { File(folder, if (it == 1) "$name.$ext" else "$name ($it).$ext") }.first { !it.exists() }
        // (its name is there only once all of it is: Music may be on another disk)
        val part = File(folder, "${to.name}.part")
        try { File(song.file).swapIn(part); part.swapIn(to) } finally { part.delete() }
        runCatching {
            song.words?.let { w -> File(folder, "${to.nameWithoutExtension}.lrc").takeIf { !it.exists() }?.writeText(w) }
            val cover = File(folder, "cover.jpg")
            song.art?.let { if (!cover.exists() && !songPictured(to.path)) cover.writeBytes(it) }
        }
        true
    }.getOrDefault(false)

    /** What was kept is to be among the library's songs. */
    fun read() {
        val root = place().toPath()
        val l = app.folders.scan.value.folders
        if (l.any { f -> runCatching { root.startsWith(File(f).toPath()) }.getOrDefault(false) }) app.folders.reload() else app.folders.useFolders(l + root.toString())
    }
}
