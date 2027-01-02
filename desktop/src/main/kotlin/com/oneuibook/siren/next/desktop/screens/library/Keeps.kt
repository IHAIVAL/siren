package com.oneuibook.siren.next.desktop.screens.library

import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.Keeps
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.desktop.PcApp

internal fun Keeps.route(app: PcApp, kind: String): Route.Listing = route(app.browse, kind, app::getString)

internal fun Keeps.more(app: PcApp, mode: BrowseMode): List<Route.Listing> = more(app.browse, mode, app::getString)

internal fun Keeps.open(app: PcApp, kind: String) { app.shell.leave(); app.browse.show(Tab.LIBRARY, listOf(route(app, kind))) }
