package androidx.activity.result

import androidx.activity.result.contract.ActivityResultContracts

/** What a picture picker is asked for. */
class PickVisualMediaRequest internal constructor(val mediaType: ActivityResultContracts.PickVisualMedia.VisualMediaType)

fun PickVisualMediaRequest(mediaType: ActivityResultContracts.PickVisualMedia.VisualMediaType, @Suppress("UNUSED_PARAMETER") maxItems: Int = 1): PickVisualMediaRequest =
    PickVisualMediaRequest(mediaType)
