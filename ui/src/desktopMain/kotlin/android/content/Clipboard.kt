package android.content

import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection

/** Android's ClipData, as far as words go. */
class ClipData private constructor(private val text: String) {
    class Item internal constructor(private val text: String) { fun coerceToText(@Suppress("UNUSED_PARAMETER") c: Context): CharSequence? = text }

    val itemCount: Int get() = 1
    fun getItemAt(@Suppress("UNUSED_PARAMETER") i: Int): Item? = Item(text)
    internal fun words() = text

    companion object { fun newPlainText(@Suppress("UNUSED_PARAMETER") label: CharSequence?, text: CharSequence): ClipData = ClipData(text.toString()) }
}

/** The computer's clipboard. What is put there is told on the screen ([Context.shared]), as Android itself does. */
class ClipboardManager internal constructor(private val of: Context) {
    val primaryClip: ClipData?
        get() = runCatching { Toolkit.getDefaultToolkit().systemClipboard.getData(DataFlavor.stringFlavor) as? String }.getOrNull()?.let { ClipData.newPlainText(null, it) }

    // (another program may hold it for a moment: then nothing is said, and the user presses again)
    fun setPrimaryClip(clip: ClipData) { runCatching { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(clip.words()), null) }.onSuccess { of.shared() } }
}
