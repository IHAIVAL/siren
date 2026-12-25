package com.oneuibook.siren.next.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseModel

/** Never shown: the PC app has settings of its own, and its shell shows them before a shared page is asked for (desktop/…/screens/settings). */
@Suppress("UNUSED_PARAMETER")
@Composable
fun SettingsPage(m: BrowseModel, a: BrowseActions, page: String, padding: PaddingValues, root: Boolean = false) {}

@Composable
internal fun netMusic(): com.oneuibook.siren.next.net.NetMusic? = null

@Suppress("UNUSED_PARAMETER")
internal fun statusText(s: com.oneuibook.siren.next.net.NetMusic.Status?): String? = null

/** The name of a lyrics measurement switch: none is ever on. */
internal fun probeLabel(p: Int): String = p.toString()

internal fun withoutLabel(w: com.oneuibook.siren.next.look.Without): String = w.note
