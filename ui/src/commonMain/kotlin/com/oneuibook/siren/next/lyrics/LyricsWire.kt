package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.core.ffi.Backing as CoreBacking
import com.oneuibook.siren.next.core.ffi.Line as CoreLine
import com.oneuibook.siren.next.core.ffi.Lyrics as CoreLyrics
import com.oneuibook.siren.next.core.ffi.PageLine as CorePageLine
import com.oneuibook.siren.next.core.ffi.Word as CoreWord

/* The app's lyrics as the core takes and gives them (core/siren-lyrics). */

internal fun Lyrics.wire() = CoreLyrics(lines.map { it.wire() }, synced, source.wire(), srcDurationMs, page?.wire(), loose, srcBpm, transBy?.wire())

private fun Word.wire() = CoreWord(startMs, durMs, text.wire())

private fun Backing.wire() = CoreBacking(startMs, endMs, text.wire(), words.map { it.wire() }, trans?.wire(), pron?.wire(), pronMade?.wire())

private fun Line.wire() = CoreLine(startMs, endMs, text.wire(), words?.map { it.wire() }, trans?.wire(), pron?.wire(), pronMade?.wire(), explicitEnd, note, voice, backing?.wire())

internal fun CoreLyrics.app() = Lyrics(lines.map { it.app() }, synced, source, srcDurationMs, page, loose, srcBpm, transBy)

private fun CoreWord.app() = Word(startMs, durMs, text)

private fun CoreBacking.app() = Backing(startMs, endMs, text, words.map { it.app() }, trans, pron, pronMade)

private fun CoreLine.app() = Line(startMs, endMs, text, words?.map { it.app() }, trans, pron, explicitEnd, note, voice, backing?.app(), pronMade)

internal fun List<PageLine>.wire() = map { CorePageLine(it.orig.wire(), it.ko?.wire(), it.pron?.wire()) }

internal fun List<CorePageLine>.app() = map { PageLine(it.orig, it.ko, it.pron) }
