package com.mocharealm.accompanist.lyrics.ui.internal.diagnostics

import android.os.Trace

// (Siren: android.os.Trace, API 29+, under the app's minSdk 31; was androidx.tracing)
internal fun lyricsTraceEnabled(): Boolean = Trace.isEnabled()

internal fun beginLyricsTrace(name: String) = Trace.beginSection(name)

internal fun endLyricsTrace() = Trace.endSection()

// (android.os.Trace.setCounter takes a long since API 29)
internal fun setLyricsTraceCounter(name: String, value: Long) =
    Trace.setCounter(name, value)
