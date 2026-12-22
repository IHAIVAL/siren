package android.widget

import android.content.Context

/** Android's short message at the foot of the screen; the PC app shows it ([shown]). */
class Toast private constructor(private val text: String) {
    fun show() = shown(text)

    companion object {
        const val LENGTH_SHORT = 0
        const val LENGTH_LONG = 1
        /** Puts a message on the window; set by the PC app. */
        @Volatile var shown: (String) -> Unit = {}
        fun makeText(c: Context, id: Int, @Suppress("UNUSED_PARAMETER") length: Int): Toast = Toast(c.getString(id))
        fun makeText(@Suppress("UNUSED_PARAMETER") c: Context, text: CharSequence, @Suppress("UNUSED_PARAMETER") length: Int): Toast = Toast(text.toString())
    }
}
