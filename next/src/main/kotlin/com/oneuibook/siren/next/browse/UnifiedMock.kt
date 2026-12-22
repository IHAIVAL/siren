package com.oneuibook.siren.next.browse

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * MOCK ONLY (unified-mode screens rig, docs/UNIFIED_MODE_PLAN.md U4–U5; never to main): lets the rig's test-only pages
 * stand where a tab's first page or a list page is drawn, and switches the account popup and the pages' account button
 * to their 통합 pictures. Off, the app draws as it does.
 */
object UnifiedMock {
    /** The account popup's toggle has the 통합 place and it is the chosen one. */
    var on by mutableStateOf(false)
    /** The pages' account button in 통합: 0 the first signed-in account in the play order with the 통합 mark, 1 two pictures. */
    var avatar by mutableStateOf(0)
    /** The rig's page for a tab's first page; null: the app's own. */
    var root: (@Composable (BrowseModel, BrowseActions, Tab, PaddingValues) -> Unit)? by mutableStateOf(null)
    var roots: Set<Tab> by mutableStateOf(emptySet())
    /** The rig's page for a [Route.Listing] whose kind starts with [KIND]. */
    var listing: (@Composable (BrowseModel, BrowseActions, Route.Listing, PaddingValues) -> Unit)? by mutableStateOf(null)
    const val KIND = "unified:"
    /** The YouTube Music account the popup and the button show (the rig has no signed-in cookie). */
    var ytm: Profile? by mutableStateOf(null)
    /** How many songs the device has, for the popup's card. */
    var localSongs by mutableStateOf(0)
}
