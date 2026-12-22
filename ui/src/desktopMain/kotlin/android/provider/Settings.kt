package android.provider

import android.content.ContentResolver

/** Android's Settings: a PC has no system-wide speed for animations, so the asker's own default stands. */
object Settings {
    object Global {
        const val ANIMATOR_DURATION_SCALE = "animator_duration_scale"
        fun getFloat(@Suppress("UNUSED_PARAMETER") r: ContentResolver, @Suppress("UNUSED_PARAMETER") name: String, default: Float): Float = default
    }
}
