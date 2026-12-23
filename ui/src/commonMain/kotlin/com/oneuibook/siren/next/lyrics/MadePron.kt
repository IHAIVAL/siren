package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.CoreNet
import com.oneuibook.siren.next.core.ffi.TranslationFile
import com.oneuibook.siren.next.core.ffi.lyricsLaySound
import com.oneuibook.siren.next.core.ffi.lyricsWantsSound
import com.oneuibook.siren.next.state.Track
import java.util.concurrent.ExecutorService

/**
 * Sing on the songs no source gives a pronunciation for (user 12-23 "싱도 무료번역으로 자동으로 붙일수 있지 않나?"): Google's
 * keyless endpoint reads the Japanese lines and the core writes that in Hangul (core/siren-lyrics, reading.rs). A kanji's
 * reading is a guess, so it goes into [Line.pronMade], beside the pronunciations people wrote, which are always shown
 * before it. The lyrics are up already: the Sing button comes when the answer does.
 */
class MadePron(
    private val lyrics: LyricsStore,
    /** Its own thread: a slow answer holds no lookup up. */
    private val io: ExecutorService,
    /** What it said before ([TransMemory]). */
    private val kept: () -> TranslationFile,
    /** Whether lyrics may be looked for online, in an app that reads Hangul. */
    private val wanted: () -> Boolean,
) {
    /** [r] of [t] were found ([LyricsStore.onFound]); the songs made ahead of time are read when they play. */
    fun add(t: Track, r: Lyrics) {
        if (!wanted()) return
        io.execute {
            runCatching {
                val l = r.wire()
                if (t.id !in lyrics.lyrics.value || !lyricsWantsSound(l)) return@execute
                val said = CoreNet.sources.sounds(l, kept())
                if (said.isNotEmpty()) lyrics.amend(t.id) { now -> lyricsLaySound(now.wire(), said)?.app() }
            }
        }
    }
}
