package org.robolectric

import android.os.Looper
import javax.swing.SwingUtilities

/** What the phone's tests ask of the main thread: here it is the window's own, which runs by itself. */
object Shadows {
    fun shadowOf(@Suppress("UNUSED_PARAMETER") looper: Looper) = MainLoop

    object MainLoop {
        /** Back when all that was handed to it before now is done. */
        fun idle() = SwingUtilities.invokeAndWait {}
    }
}
