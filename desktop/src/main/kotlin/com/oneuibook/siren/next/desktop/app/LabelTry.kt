package com.oneuibook.siren.next.desktop.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.desktop.ffi.SpotifyLabel
import com.oneuibook.siren.next.desktop.ffi.spotifyLabel
import kotlin.concurrent.thread

/** A try the user starts in the settings: can Siren read off the screen what Spotify's own app says of a song's quality? */
class LabelTry {
    /** What the try with Spotify's own app said last ([spotifyLabel]); "": it is being asked. */
    var said by mutableStateOf<String?>(null)
        private set

    /** Can the "Lossless" label of Spotify's own app be read off the screen, as a screen reader would? */
    fun go() {
        if (said == "") return
        said = ""
        thread(name = "siren-label", isDaemon = true) {
            said = runCatching { words(spotifyLabel(8_000u)) }.getOrElse { it.message ?: "$it" }
        }
    }

    companion object {
        /** Where the label's word was seen (hundredths of the window), and nothing else of what the window says. */
        internal fun words(l: SpotifyLabel): String = when {
            !l.window -> "no Spotify window"
            else -> "${l.elements} elements, ${l.waitedMs} ms" + (if (l.minimized) ", minimized" else "") + ", found ${l.found.size}" +
                l.found.take(8).joinToString("") { " [${it.word}${if (it.exact) "" else " in ${it.letters} letters"}, ${it.kind}, ${(it.across * 100).toInt()}:${(it.down * 100).toInt()}]" }
        }
    }
}
