package com.mocharealm.accompanist.lyrics.ui.internal.playback

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import com.mocharealm.accompanist.lyrics.ui.preparation.PreparedLine
import com.mocharealm.accompanist.lyrics.ui.preparation.PreparedLyrics
import com.mocharealm.accompanist.lyrics.ui.preparation.PreparedRow

/** One playback owner per view; prepared geometry may be shared by independent clocks. */
internal class LyricsPlaybackState(prepared: PreparedLyrics) {
    private val rows = prepared.allLines.flatMap { it.rows }.associateWith { RowPlaybackState() }
    // (Siren, duet: background vocals always show, dim until they are sung; as published they opened with their line and
    // closed after it, and the lines under it moved each time)
    private val lines = prepared.allLines.associateWith { LinePlaybackState(true) }

    fun row(row: PreparedRow): RowPlaybackState = rows.getValue(row)
    fun line(line: PreparedLine): LinePlaybackState = lines.getValue(line)
}

internal class RowPlaybackState {
    val time = mutableIntStateOf(Int.MIN_VALUE)
    val isAnimating = mutableStateOf(false)
}

internal class LinePlaybackState(visible: Boolean) {
    val visible = mutableStateOf(visible)
    /**
     * (Siren, 2.0.1 b69 item 2 L1) Whether the line is being sung now (its first syllable's start to its last one's end):
     * only then does its caption read the clock, as [RowPlaybackState.isAnimating] does for rows.
     */
    val captionSung = mutableStateOf(false)
    /** (Siren, user 12-29 14:14 KST) The line is still to be sung: its caption is as dim as its letters are until then. */
    val captionDue = mutableStateOf(true)
}
