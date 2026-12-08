package com.oneuibook.siren.next.ci

import androidx.compose.runtime.mutableIntStateOf
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks

/**
 * 2.0.1 b69 item 8 T1 ("번역 단어추종 미작동": the b68 K2 switch "가사창 측정: 번역 채움" was still on from a measurement):
 * the lyrics page's measurement switch, held where the screen can see it. It never stays on unnoticed: while it is on
 * the lyrics page says so in its corner ([LyricsPage]), sharing the frame report turns it off ([reset]), and so does
 * the automatic measurement when it ends.
 */
object LyricsProbe {
    /** What is switched off now ([LyricsHooks.probe]), as Compose state for the lyrics page's note. */
    val state = mutableIntStateOf(LyricsHooks.probe)

    val now: Int get() = state.intValue

    fun set(p: Int) {
        LyricsHooks.probe = p
        state.intValue = p
        // (the lyrics page's frames from now on are recorded under the new switch)
        FrameStats.probeChanged()
    }

    /** Back to nothing switched off (as published). */
    fun reset() { if (now != LyricsHooks.PROBE_NONE || LyricsHooks.probe != LyricsHooks.PROBE_NONE) set(LyricsHooks.PROBE_NONE) }
}
