package androidx.compose.foundation

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates

/** Keeps a phone's own edge swipes off a place; a PC window has none. */
fun Modifier.systemGestureExclusion(): Modifier = this
fun Modifier.systemGestureExclusion(@Suppress("UNUSED_PARAMETER") exclusion: (LayoutCoordinates) -> Rect): Modifier = this
