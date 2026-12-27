package android.provider

import android.content.ContentResolver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Android's Settings: of all of them a PC has the word whether things may move at all, which the window sets ([Global.animations]). */
object Settings {
    object Global {
        const val ANIMATOR_DURATION_SCALE = "animator_duration_scale"
        /** Windows' switch for animations; it can be turned while the app runs. */
        var animations by mutableStateOf(true)

        fun getFloat(@Suppress("UNUSED_PARAMETER") r: ContentResolver, name: String, default: Float): Float =
            if (name == ANIMATOR_DURATION_SCALE && !animations) 0f else default
    }
}
