package android.content

import android.content.res.AssetFileDescriptor
import android.net.Uri
import java.io.File
import java.io.InputStream

/** Android's ContentResolver for what a file window gave: files. */
class ContentResolver internal constructor() {
    fun openInputStream(uri: Uri): InputStream? = uri.takeIf { it.scheme == "file" }?.let { File(java.net.URI(it.toString())).inputStream() }
    fun openAssetFileDescriptor(uri: Uri, @Suppress("UNUSED_PARAMETER") mode: String): AssetFileDescriptor? =
        uri.takeIf { it.scheme == "file" }?.let { AssetFileDescriptor(File(java.net.URI(it.toString())).length()) }
}
