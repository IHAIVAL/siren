package com.oneuibook.siren.next.desktop.design

import android.provider.Settings
import androidx.compose.ui.MotionDurationScale

/**
 * Whether things move in the window: Windows' own switch (Settings > Accessibility > Visual effects > Animation effects), read at
 * the start and heard while the app runs ([com.oneuibook.siren.next.desktop.frame.WindowFrame]). The window's compositions carry
 * it, so that with it off every animation is at its end in the frame it begins, whoever wrote it, as on a phone.
 */
internal object Motion : MotionDurationScale {
    var on: Boolean
        get() = Settings.Global.animations
        set(v) { Settings.Global.animations = v }

    override val scaleFactor: Float get() = if (on) 1f else 0f
}
