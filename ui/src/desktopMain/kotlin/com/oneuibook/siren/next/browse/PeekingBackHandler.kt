package com.oneuibook.siren.next.browse

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

/** The PC has no finger swiping back: Esc and the mouse's back button go back at once, so [peek] is never told anything. */
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun PeekingBackHandler(peek: BackPeek, enabled: Boolean, onBack: () -> Unit) = BackHandler(enabled, onBack)
