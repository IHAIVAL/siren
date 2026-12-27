package com.oneuibook.siren.next.desktop.share

import android.graphics.Bitmap
import com.oneuibook.siren.next.share.SongBytes
import com.oneuibook.siren.next.share.SongKind
import com.oneuibook.siren.next.share.into
import java.awt.Image
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.awt.image.BufferedImage
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Where what is shared goes on the PC: a file the user names, the clipboard, or another window it is dragged into. The files
 * made for the last two lie in [dir], each in a folder of its own, for as long as a day: another program may still read them.
 */
internal class ShareOut(private val dir: File) {
    /** Something of ours is being dragged: not for this window. */
    @Volatile var dragging = false
    /** For the report: what went wrong last. */
    @Volatile var says = ""
    /** Nothing was changed for this long, ms: the pictures' files are made, for dragging. A test has its own. */
    var settled = 300L
    /** The clipboard; a test has its own. */
    var clipboard: (Transferable) -> Unit = { Toolkit.getDefaultToolkit().systemClipboard.setContents(it, null) }

    /** An empty place for a file called [name], which other programs show. */
    @Synchronized fun place(name: String): File {
        val old = System.currentTimeMillis() - DAY_MS
        dir.listFiles()?.forEach { if (it.lastModified() < old) it.deleteRecursively() }
        dir.mkdirs()
        return File(Files.createTempDirectory(dir.toPath(), "").toFile(), name)
    }

    /** [b] as a PNG called [name]. Off the window's thread. */
    fun picture(b: Bitmap, name: String): File = place(name).also { f -> f.outputStream().use { if (!b.compress(Bitmap.CompressFormat.PNG, 100, it)) throw IOException("no picture") } }

    /** The user's own song [from] copied under [name]: what is handed on is never their own file. [done]: 0..1; may throw to stop. Off the window's thread. */
    fun song(from: SongBytes, name: String, done: (Float) -> Unit): File = place(name).also { from.into(it, done = done) }

    /** [f] at the user's own place [to]: whole, or what was there stays. */
    fun save(f: File, to: File) {
        val part = File(to.path + ".part")
        try {
            f.copyTo(part, overwrite = true)
            Files.move(part.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } finally { part.delete() }
    }

    /**
     * Files as another program takes them: the picture or the film, the song's own file with it where that goes along, and a
     * picture ([picture]) as such too, for those that take no files. Nothing of it is see-through, and it is given without that: Windows' older way of pictures would show it black.
     */
    class Parcel(val files: List<File>, private val picture: Bitmap?) : Transferable {
        private val all = if (picture == null) arrayOf(DataFlavor.javaFileListFlavor) else arrayOf(DataFlavor.javaFileListFlavor, DataFlavor.imageFlavor)
        override fun getTransferDataFlavors(): Array<DataFlavor> = all.clone()
        override fun isDataFlavorSupported(f: DataFlavor): Boolean = f in all
        override fun getTransferData(f: DataFlavor): Any = when {
            f == DataFlavor.javaFileListFlavor -> files
            f == DataFlavor.imageFlavor && picture != null -> image(picture)
            else -> throw UnsupportedFlavorException(f)
        }

        private fun image(b: Bitmap): Image = BufferedImage(b.width, b.height, BufferedImage.TYPE_INT_RGB).also { i ->
            val px = IntArray(b.width * b.height)
            b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
            i.setRGB(0, 0, b.width, b.height, px, 0, b.width)
        }
    }

    companion object {
        private const val DAY_MS = 24 * 60 * 60 * 1000L
        /** "Artist - Title", without what Windows has no room for in a file's name. */
        fun name(title: String, artist: String): String = SongKind.name(title, artist)
    }
}
