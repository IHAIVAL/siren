package androidx.compose.ui.platform

import android.content.Context
import android.view.View
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf

// What Compose has on Android to reach the app from a screen, under the same names, for the PC's stand-ins.

/** The app (its texts, folders and settings): the PC shell provides it round the whole window. */
val LocalContext: ProvidableCompositionLocal<Context> = staticCompositionLocalOf { error("LocalContext is not set: the window provides the app") }

val LocalView: ProvidableCompositionLocal<View> = staticCompositionLocalOf { View() }

val LocalConfiguration: ProvidableCompositionLocal<android.content.res.Configuration> = staticCompositionLocalOf { android.content.res.Configuration() }
