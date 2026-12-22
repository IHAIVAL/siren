package androidx.activity.result.contract

import android.net.Uri
import androidx.activity.result.PickVisualMediaRequest

/** What a phone screen asks another app for; on a PC, a file window ([androidx.activity.compose.rememberLauncherForActivityResult]). */
abstract class ActivityResultContract<I, O> {
    /** The endings the file window shows for [input]; empty: every file. */
    internal abstract fun endings(input: I): List<String>
    internal abstract fun result(file: Uri?): O
}

object ActivityResultContracts {
    internal val PICTURES = listOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
    internal val VIDEOS = listOf("mp4", "m4v", "mov", "webm")

    class OpenDocument : ActivityResultContract<Array<String>, Uri?>() {
        override fun endings(input: Array<String>): List<String> =
            input.flatMap { if (it.startsWith("image/")) PICTURES else if (it.startsWith("video/")) VIDEOS else emptyList() }
        override fun result(file: Uri?): Uri? = file
    }

    class PickVisualMedia : ActivityResultContract<PickVisualMediaRequest, Uri?>() {
        sealed interface VisualMediaType
        data object ImageOnly : VisualMediaType
        data object VideoOnly : VisualMediaType
        override fun endings(input: PickVisualMediaRequest): List<String> = if (input.mediaType == VideoOnly) VIDEOS else PICTURES
        override fun result(file: Uri?): Uri? = file
    }
}
