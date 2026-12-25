package com.mocharealm.accompanist.lyrics.ui.internal.text

import com.oneuibook.siren.next.ui.LineWrap

/** Locale-aware legal line breaks supplied by the current platform's Unicode engine. */

internal fun lineBreakBoundaries(text: String, localeTag: String?): IntArray {
    if (text.isEmpty()) return intArrayOf(0)
    return (platformLineBreakBoundaries(text, localeTag).asSequence() + sequenceOf(0, text.length))
        .filter { boundary ->
            boundary in 0..text.length &&
                !(
                    boundary > 0 && boundary < text.length &&
                        text[boundary - 1].isHighSurrogate() && text[boundary].isLowSurrogate()
                )
        }
        .distinct()
        .sorted()
        .toList()
        .toIntArray()
}

/** A place a row may end at, with how well it reads ended there (Siren: a rank of [LineWrap]). */
internal data class LineBreakCandidate(val offset: Int, val rank: Int)

/** Selects the rows' ends among [candidates] (Siren: by the app's one rule, [LineWrap.rows]). */
internal fun balancedLineBreaks(
    textLength: Int,
    candidates: List<LineBreakCandidate>,
    maxWidth: Float,
    width: (start: Int, end: Int) -> Float,
): IntArray? {
    val ranks = IntArray(textLength.coerceAtLeast(0) + 1) { Int.MAX_VALUE }
    for (candidate in candidates) {
        if (candidate.offset in 1 until textLength)
            ranks[candidate.offset] = minOf(ranks[candidate.offset], candidate.rank)
    }
    return LineWrap.rows(textLength, ranks, maxWidth, width)
}
