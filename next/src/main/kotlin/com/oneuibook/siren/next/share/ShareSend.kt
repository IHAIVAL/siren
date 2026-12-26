package com.oneuibook.siren.next.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import com.oneuibook.siren.next.ShareProvider
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

// Handing a picture or a film over to another app, the phone's way (the PC's is desktop/…/share/ShareOut.kt).

/** Writes [b] into the share folder (cache/share/[name].png); null when it can't be written. Off the main thread. */
fun ShareCard.write(c: Context, b: Bitmap, name: String): File? = runCatching {
    File(ShareProvider.dir(c), "$name.png").also { f -> FileOutputStream(f).use { check(b.compress(Bitmap.CompressFormat.PNG, 100, it)) } }
}.getOrNull()

/** The phone has no room for a copy of the song. */
internal class NoRoom : IOException()

/** What stays free on the phone. */
private const val SPARE = 50_000_000L

/**
 * The user's own song [from] whole in the share folder, called [name] where it goes: a copy, as the other app may read it
 * when Siren is long gone. [done]: how far it is, 0..1; it may throw to stop. Off the main thread.
 */
internal fun ShareCard.song(c: Context, from: SongBytes, kind: SongKind, name: String, room: (File) -> Long = File::getUsableSpace, done: (Float) -> Unit = {}): File {
    val dir = ShareProvider.dir(c)
    // (one at a time: the last one shared goes)
    dir.listFiles { f -> f.nameWithoutExtension == ShareProvider.SONG }?.forEach { it.delete() }
    val size = from.size
    if (room(dir) < size + SPARE) throw NoRoom()
    val part = File(dir, "${ShareProvider.SONG}.part")
    try {
        part.outputStream().use { out ->
            var at = 0L
            while (at < size) {
                val b = from.read(at, 256 * 1024)
                if (b.isEmpty()) throw IOException("ended at $at of $size")
                out.write(b)
                at += b.size
                done((at.toFloat() / size).coerceAtMost(1f))
            }
        }
        File(dir, ShareProvider.SONG_NAME).writeText(name)
        return File(dir, "${ShareProvider.SONG}.${kind.ext}").also { if (!part.renameTo(it)) throw IOException("no name") }
    } finally { part.delete() }
}

/** [files] of the share folder on their way to another app (read grant on these only), [text] with them. */
internal fun ShareCard.sending(c: Context, files: List<File>, text: String): Intent {
    val at = files.map { ShareProvider.uriFor(c, it.name) }
    return Intent(if (at.size > 1) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND).apply {
        type = if (at.size > 1) "*/*" else ShareProvider.typeOf(files[0].name)
        if (at.size > 1) putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(at)) else putExtra(Intent.EXTRA_STREAM, at[0])
        if (text.isNotEmpty()) putExtra(Intent.EXTRA_TEXT, text)
        clipData = ClipData.newRawUri("", at[0]).apply { for (u in at.drop(1)) addItem(ClipData.Item(u)) }
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}

/** Some app here takes [sending]'s two files at once. */
internal fun ShareCard.taken(c: Context, i: Intent): Boolean = c.packageManager.queryIntentActivities(i, 0).isNotEmpty()

/** The share sheet for a picture or film in the share folder (read grant on the one file only), [text] with it. */
fun ShareCard.intent(c: Context, f: File, text: String, title: String): Intent = Intent.createChooser(sending(c, listOf(f), text), title)
