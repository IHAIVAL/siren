package com.mocharealm.accompanist.lyrics.ui.internal.playback

import androidx.compose.runtime.mutableStateOf
import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.ui.internal.rendering.captionStart
import com.mocharealm.accompanist.lyrics.ui.preparation.PreparedLine
import com.mocharealm.accompanist.lyrics.ui.preparation.PreparedLyrics
import com.mocharealm.accompanist.lyrics.ui.preparation.PreparedRow

/** Sorted boundary cursor: constant work between events, binary search on seeks. */
internal class BoundaryCursor(private val times: IntArray) {
    var index = -1
        private set

    private var previous = Int.MIN_VALUE

    fun advance(time: Int): Boolean {
        val old = index
        if (time < previous || time.toLong() - previous > 1000L) {
            var low = 0
            var high = times.size
            while (low < high) {
                val mid = (low + high) ushr 1
                if (times[mid] <= time) low = mid + 1 else high = mid
            }
            index = low - 1
        } else {
            while (index + 1 < times.size && times[index + 1] <= time) index++
        }
        previous = time
        return old != index
    }
}

private class TimelineBoundary {
    val startingLines = mutableListOf<Int>()
    val endingLines = mutableListOf<Int>()
    val startingRows = mutableListOf<PreparedRow>()
    val endingRows = mutableListOf<PreparedRow>()
    val staticRows = mutableListOf<PreparedRow>()
    val startingInterludes = mutableListOf<Int>()
    val endingInterludes = mutableListOf<Int>()
}

internal class LyricsPlaybackTimeline(lyrics: SyncedLyrics, prepared: PreparedLyrics) {
    val state = LyricsPlaybackState(prepared)
    private val boundaries: IntArray
    private val focusStates: List<FocusState>
    private val activeRows: List<List<PreparedRow>>
    private val endingRows: List<List<PreparedRow>>
    private val staticRows: List<List<PreparedRow>>
    private val allLines = prepared.allLines
    private val allRows = prepared.allLines.flatMap { it.rows }
    private var previousRows: List<PreparedRow> = emptyList()
    private val cursor: BoundaryCursor
    // (Siren, 2.0.1 b69 item 2 L1) the lines being sung between caption boundaries, for [LinePlaybackState.captionSung]
    private val captionBoundaries: IntArray
    private val captionLines: List<List<PreparedLine>>
    private val captionCursor: BoundaryCursor
    private var sungCaptions: List<PreparedLine> = emptyList()
    private var previousTime = Int.MIN_VALUE
    private var initialized = false
    val focus = mutableStateOf(FocusState(0, emptyList(), null, false))
    val introEnd: Int
    val interludeEnds: IntArray
    val interludeStarts: IntArray

    init {
        val lines = lyrics.lines
        val starts =
            IntArray(lines.size) { index ->
                val line = lines[index]
                minOf(
                    line.start,
                    (line as? KaraokeLine.MainKaraokeLine)?.accompanimentLines?.minOfOrNull {
                        it.start
                    } ?: line.start,
                )
            }
        val ends =
            IntArray(lines.size) { index ->
                val line = lines[index]
                maxOf(
                    line.end,
                    (line as? KaraokeLine.MainKaraokeLine)?.accompanimentLines?.maxOfOrNull {
                        it.end
                    } ?: line.end,
                )
            }
        interludeEnds = starts
        introEnd = starts.firstOrNull() ?: 0
        interludeStarts = IntArray(lines.size) { if (it > 0) ends[it - 1] else 0 }
        val events = mutableMapOf<Int, TimelineBoundary>()
        fun at(time: Int) = events.getOrPut(time) { TimelineBoundary() }
        at(Int.MIN_VALUE)
        at(0)
        val embedded = BooleanArray(lines.size) { prepared.lines[it] in prepared.embeddedLines }
        for (index in lines.indices) {
            // Nested vocals share the owner's focus lifetime and list item. Their own end
            // must not change the list's focus range or restart automatic scrolling.
            if (embedded[index]) continue
            at(starts[index])
            if (ends[index] > starts[index]) {
                at(starts[index]).startingLines.add(index)
                at(ends[index]).endingLines.add(index)
                // (Siren, duet: the line itself ends before its background vocals: the follow may move on, see [first])
                if (lines[index].end < ends[index]) at(lines[index].end)
            }
            if (index > 0 && starts[index].toLong() - ends[index - 1] > 5000) {
                at(ends[index - 1]).startingInterludes.add(index)
                at(starts[index]).endingInterludes.add(index)
            }
        }
        for (row in allRows) {
            if (!row.animated) {
                at(row.start).staticRows.add(row)
                at(row.end).staticRows.add(row)
                continue
            }
            for (window in row.windows) {
                at(window.start).startingRows.add(row)
                at(window.end).endingRows.add(row)
            }
        }

        // Resolve accompaniment anchors once; nested lines already extend their parent's interval.
        val mainIndices =
            lines.indices
                .filter { lines[it] !is KaraokeLine.AccompanimentKaraokeLine }
                .sortedBy { lines[it].start }
        val anchors = IntArray(lines.size) { it }
        for (index in lines.indices) if (
            lines[index] is KaraokeLine.AccompanimentKaraokeLine && mainIndices.isNotEmpty()
        ) {
            var low = 0
            var high = mainIndices.size
            while (low < high) {
                val middle = (low + high) ushr 1
                if (lines[mainIndices[middle]].start < lines[index].start) low = middle + 1
                else high = middle
            }
            val before = mainIndices[(low - 1).coerceAtLeast(0)]
            val after = mainIndices[low.coerceAtMost(mainIndices.lastIndex)]
            anchors[index] =
                if (
                    kotlin.math.abs(lines[before].start.toLong() - lines[index].start) <=
                        kotlin.math.abs(lines[after].start.toLong() - lines[index].start)
                )
                    before
                else after
        }
        val future = lines.indices.filter { !embedded[it] }.sortedBy { starts[it] }
        var next = 0
        val focused = mutableSetOf<Int>()
        val counts = IntArray(lines.size)
        fun changeFocus(index: Int, delta: Int) {
            counts[index] += delta
            if (counts[index] > 0) focused.add(index) else focused.remove(index)
        }
        val rows = linkedSetOf<PreparedRow>()
        val interludes = mutableSetOf<Int>()
        val focusIntervals = mutableListOf<FocusState>()
        val rowIntervals = mutableListOf<List<PreparedRow>>()
        var focusedIndices: List<Int> = emptyList()
        var rowSnapshot: List<PreparedRow> = emptyList()
        val orderedEvents = events.entries.sortedBy { it.key }
        for ((time, event) in orderedEvents) {
            for (index in event.endingLines) {
                changeFocus(index, -1)
                if (anchors[index] != index) changeFocus(anchors[index], -1)
            }
            for (index in event.startingLines) {
                changeFocus(index, 1)
                if (anchors[index] != index) changeFocus(anchors[index], 1)
            }
            if (event.endingLines.isNotEmpty() || event.startingLines.isNotEmpty())
                focusedIndices = focused.sorted()
            while (next < future.size && starts[future[next]] <= time) next++
            interludes.removeAll(event.endingInterludes.toSet())
            interludes.addAll(event.startingInterludes)
            // (Siren, duet: a line whose background vocals run on into the next line gives the follow to that line when
            // it starts, and stays lit itself; as published the list stood on it until its last background vocal)
            val first =
                focusedIndices.firstOrNull { time >= lines[it].start && time < lines[it].end }
                    ?: focusedIndices.firstOrNull() ?: future.getOrNull(next) ?: lines.lastIndex.coerceAtLeast(0)
            focusIntervals.add(
                FocusState(
                    first,
                    focusedIndices,
                    interludes.minOrNull(),
                    introEnd > 5000 && time >= 0 && time < introEnd,
                )
            )
            if (event.startingRows.isNotEmpty() || event.endingRows.isNotEmpty()) {
                rows.removeAll(event.endingRows.toSet())
                rows.addAll(event.startingRows)
                rowSnapshot = rows.toList()
            }
            rowIntervals.add(rowSnapshot)
        }
        boundaries = orderedEvents.map { it.key }.toIntArray()
        focusStates = focusIntervals
        activeRows = rowIntervals
        endingRows = orderedEvents.map { it.value.endingRows }
        staticRows = orderedEvents.map { it.value.staticRows }
        cursor = BoundaryCursor(boundaries)
        val sung = captionWindows(prepared.allLines)
        captionBoundaries = sung.first
        captionLines = sung.second
        captionCursor = BoundaryCursor(captionBoundaries)
    }

    fun update(time: Int) {
        val seek = !initialized || time < previousTime || time.toLong() - previousTime > 1000L
        val previousIndex = cursor.index
        if (cursor.advance(time)) {
            val index = cursor.index.coerceAtLeast(0)
            if (seek) {
                // Seeking changes static rows too, including rows skipped entirely.
                for (row in allRows) {
                    state.row(row).time.intValue = staticTime(row, time)
                    state.row(row).isAnimating.value = false
                }
            } else {
                for (boundary in previousIndex + 1..index) {
                    for (row in staticRows[boundary]) state.row(row).time.intValue = staticTime(row, time)
                    for (row in endingRows[boundary]) {
                        state.row(row).time.intValue = staticTime(row, time)
                        state.row(row).isAnimating.value = false
                    }
                }
            }
            previousRows = activeRows[index]
            for (row in previousRows) state.row(row).isAnimating.value = true
            focus.value = focusStates[index]
        }
        for (index in previousRows.indices) state.row(previousRows[index]).time.intValue = time
        if (captionCursor.advance(time)) {
            val now = captionLines.getOrNull(captionCursor.index) ?: emptyList()
            for (line in sungCaptions) if (line !in now) state.line(line).captionSung.value = false
            for (line in now) state.line(line).captionSung.value = true
            sungCaptions = now
            // (every line: a short one may begin and end between two of these)
            for (line in allLines) state.line(line).captionDue.value = time < captionStart(line.source)
        }
        previousTime = time
        initialized = true
    }

    private fun staticTime(row: PreparedRow, time: Int): Int =
        when {
            time < row.start -> Int.MIN_VALUE
            time >= row.end -> Int.MAX_VALUE
            else -> time
        }
}

/**
 * (Siren, 2.0.1 b69 item 2 L1) Boundaries where a line starts or stops being sung (its first syllable's start, its last
 * one's end + 1: [com.mocharealm.accompanist.lyrics.ui.internal.rendering.captionProgress] is 0 outside that), and for
 * each interval from a boundary to the next the lines sung in it. Before the first boundary none is.
 */
internal fun captionWindows(lines: List<PreparedLine>): Pair<IntArray, List<List<PreparedLine>>> {
    val windows = lines.mapNotNull { line ->
        val ys = line.source.syllables
        if (ys.isEmpty()) null else Triple(line, ys.first().start, (ys.last().end.toLong() + 1).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
    }.filter { it.third > it.second }
    val times = (windows.map { it.second } + windows.map { it.third }).distinct().sorted().toIntArray()
    val sets = times.map { t -> windows.filter { t >= it.second && t < it.third }.map { it.first } }
    return times to sets
}
