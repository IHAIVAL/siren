package android.view

/** Android's View, for the two things shared screens ask of it: a short buzz under the finger (a PC has none) and the screen's rate. */
open class View internal constructor() {
    fun performHapticFeedback(@Suppress("UNUSED_PARAMETER") constant: Int): Boolean = false
    val display: Display? get() = Display
}

/** The screen the app's windows stand on. */
object Display {
    val refreshRate: Float get() = runCatching {
        java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.displayMode.refreshRate.toFloat()
    }.getOrDefault(0f)
}

object HapticFeedbackConstants {
    const val VIRTUAL_KEY = 1
    const val KEYBOARD_TAP = 3
    const val CLOCK_TICK = 4
    const val GESTURE_END = 13
    const val CONFIRM = 16
}
