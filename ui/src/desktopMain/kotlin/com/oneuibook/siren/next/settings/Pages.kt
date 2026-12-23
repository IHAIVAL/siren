package com.oneuibook.siren.next.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseModel

/** The settings' pages: the PC app puts its own in ([page]) until the phone's come over. */
object PcSettings { @Volatile var page: @Composable (m: BrowseModel, page: String, padding: PaddingValues, root: Boolean) -> Unit = { _, _, _, _ -> } }

@Suppress("UNUSED_PARAMETER")
@Composable
fun SettingsPage(m: BrowseModel, a: BrowseActions, page: String, padding: PaddingValues, root: Boolean = false) = PcSettings.page(m, page, padding, root)

@Composable
internal fun netMusic(): com.oneuibook.siren.next.net.NetMusic? = null

@Suppress("UNUSED_PARAMETER")
internal fun statusText(s: com.oneuibook.siren.next.net.NetMusic.Status?): String? = null

/** The name of a lyrics measurement switch: none is ever on. */
internal fun probeLabel(p: Int): String = p.toString()

internal fun withoutLabel(w: com.oneuibook.siren.next.look.Without): String = w.note
