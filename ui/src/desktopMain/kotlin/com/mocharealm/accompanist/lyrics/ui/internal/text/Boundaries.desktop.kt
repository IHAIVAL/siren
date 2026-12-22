package com.mocharealm.accompanist.lyrics.ui.internal.text

import org.jetbrains.skia.BreakIterator

// The PC's half of the vendored lyrics-ui (next/vendor/lyrics-ui, its *.android.kt files): Android asks its ICU where
// words, lines and letters may be parted, Skia brings the same ICU.

private fun boundaries(it: BreakIterator, text: String): IntArray = it.use { b ->
    b.setText(text)
    val out = ArrayList<Int>()
    var at = b.first()
    while (at != BreakIterator.DONE) { out += at; at = b.next() }
    out.toIntArray()
}

internal fun platformWordBreakBoundaries(text: String, localeTag: String?): IntArray =
    boundaries(BreakIterator.makeWordInstance(localeTag ?: "root"), text)

internal fun platformLineBreakBoundaries(text: String, localeTag: String?): IntArray =
    boundaries(BreakIterator.makeLineInstance(localeTag ?: java.util.Locale.getDefault().toLanguageTag()), text)

internal fun graphemeBoundaries(text: String): BooleanArray = BooleanArray(text.length + 1).also { out ->
    boundaries(BreakIterator.makeCharacterInstance("root"), text).forEach { out[it] = true }
}
