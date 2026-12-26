package com.oneuibook.siren.next.settings

import androidx.compose.runtime.Composable
import com.oneuibook.siren.next.net.NetMusic

// ui/'s own build has no music servers; the PC app takes the phone's file of this name instead (desktop/build.gradle.kts).

@Composable
internal fun netMusic(): NetMusic? = null

@Suppress("UNUSED_PARAMETER")
@Composable
internal fun statusText(s: NetMusic.Status?): String? = null
