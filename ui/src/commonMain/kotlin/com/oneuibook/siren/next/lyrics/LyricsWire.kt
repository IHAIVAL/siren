package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.core.ffi.Line as CoreLine
import com.oneuibook.siren.next.core.ffi.Lyrics as CoreLyrics
import com.oneuibook.siren.next.core.ffi.PageLine as CorePageLine
import com.oneuibook.siren.next.core.ffi.Word as CoreWord

/* The app's lyrics as the core takes and gives them (core/siren-lyrics). */

internal fun Lyrics.wire() = CoreLyrics(lines.map { it.wire() }, synced, source.wire(), srcDurationMs, page?.wire(), loose, srcBpm, transBy?.wire())

private fun Line.wire() = CoreLine(startMs, endMs, text.wire(), words?.map { CoreWord(it.startMs, it.durMs, it.text.wire()) }, trans?.wire(), pron?.wire(), explicitEnd, note)

internal fun CoreLyrics.app() = Lyrics(lines.map { it.app() }, synced, source, srcDurationMs, page, loose, srcBpm, transBy)

private fun CoreLine.app() = Line(startMs, endMs, text, words?.map { Word(it.startMs, it.durMs, it.text) }, trans, pron, explicitEnd, note)

internal fun List<PageLine>.wire() = map { CorePageLine(it.orig.wire(), it.ko?.wire(), it.pron?.wire()) }

internal fun List<CorePageLine>.app() = map { PageLine(it.orig, it.ko, it.pron) }
