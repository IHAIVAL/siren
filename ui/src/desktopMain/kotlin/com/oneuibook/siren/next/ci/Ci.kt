package com.oneuibook.siren.next.ci

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

/** The phone emulator script's hooks (next/…/ci/Ci.kt): never on here. */
object Ci {
    const val on = false
    @Volatile var state: () -> String = { "" }
    @Volatile var reset: (Boolean) -> Unit = {}
    @Suppress("UNUSED_PARAMETER") fun note(msg: String) {}
}

val LocalCiQuiet = staticCompositionLocalOf { false }

@Suppress("UNUSED_PARAMETER") fun Modifier.ciMark(name: String): Modifier = this

/** The phone's start-up times: not measured here. */
object Startup { @Suppress("UNUSED_PARAMETER") fun homeRow(fresh: Boolean) {} }

/** The lyrics' measurement switches: never on here. */
object LyricsProbe { val state = androidx.compose.runtime.mutableIntStateOf(com.mocharealm.accompanist.lyrics.ui.LyricsHooks.PROBE_NONE) }
