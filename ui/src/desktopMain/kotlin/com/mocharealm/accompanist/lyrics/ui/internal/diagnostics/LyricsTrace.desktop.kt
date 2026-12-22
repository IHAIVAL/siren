package com.mocharealm.accompanist.lyrics.ui.internal.diagnostics

// (Android's system trace: the PC has none)
internal fun lyricsTraceEnabled(): Boolean = false

internal fun beginLyricsTrace(name: String) {}

internal fun endLyricsTrace() {}

internal fun setLyricsTraceCounter(name: String, value: Long) {}
