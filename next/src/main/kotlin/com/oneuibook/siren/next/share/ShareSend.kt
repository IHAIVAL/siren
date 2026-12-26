package com.oneuibook.siren.next.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import com.oneuibook.siren.next.ShareProvider
import java.io.File
import java.io.FileOutputStream

// Handing a picture or a film over to another app, the phone's way (the PC's is desktop/…/share/ShareOut.kt).

/** Writes [b] into the share folder (cache/share/[name].png); null when it can't be written. Off the main thread. */
fun ShareCard.write(c: Context, b: Bitmap, name: String): File? = runCatching {
    File(ShareProvider.dir(c), "$name.png").also { f -> FileOutputStream(f).use { check(b.compress(Bitmap.CompressFormat.PNG, 100, it)) } }
}.getOrNull()

/** The share sheet for a picture or film in the share folder (read grant on the one file only), [text] with it. */
fun ShareCard.intent(c: Context, f: File, text: String, title: String): Intent {
    val u = ShareProvider.uriFor(c, f.name)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = ShareProvider.typeOf(f.name)
        putExtra(Intent.EXTRA_STREAM, u)
        putExtra(Intent.EXTRA_TEXT, text)
        clipData = ClipData.newRawUri("", u)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return Intent.createChooser(send, title)
}
