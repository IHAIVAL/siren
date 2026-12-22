package com.oneuibook.siren.next.settings

import com.oneuibook.siren.next.layout.WindowSpec

/**
 * What the settings' player preview needs from the shell: the app's window, as the player is laid out for it, and
 * whether the real player stands beside the pages now (a split), where the preview is not shown: the player itself
 * changes there (docs/SETTINGS_REGROUP_PLAN.md §5).
 */
class PreviewHost(val win: WindowSpec, val beside: Boolean)

val LocalPreviewHost = androidx.compose.runtime.compositionLocalOf<PreviewHost?> { null }
