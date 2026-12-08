package com.mocharealm.accompanist.lyrics.ui.internal.diagnostics

import com.mocharealm.accompanist.lyrics.ui.LyricsHooks

internal inline fun <T> traceLyrics(name: String, block: () -> T): T {
    // (Siren, b68 K1: the app's frame record takes these as named sections; it opens the systrace section itself)
    val b = LyricsHooks.begin
    if (b != null) {
        val t = b(name)
        try {
            return block()
        } finally {
            LyricsHooks.end?.invoke(name, t)
        }
    }
    if (!lyricsTraceEnabled()) return block()
    beginLyricsTrace(name)
    try {
        return block()
    } finally {
        endLyricsTrace()
    }
}
